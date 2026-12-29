"""HTTP routes for accounts: your own, everyone's (admins), and activity.

* ``/api/me...`` - the signed-in user: who they are, their username,
  password, preferences (Settings > General) and signing out everywhere.
* ``/api/users...`` - admins manage every account.
* ``/api/activity...`` - admins read the activity log and see what is
  playing; every player reports what it plays to
  ``POST /api/activity/playback``.

Who may call what is in :data:`downtify.auth.RULES`; the routes here
only check *whose* data it is. Stores: :mod:`downtify.users`,
:mod:`downtify.activity`.
"""

from __future__ import annotations

import asyncio
import base64
import json
import threading
import time
from collections import OrderedDict
from typing import Any, Optional

import httpx
from fastapi import APIRouter, HTTPException, Query, Request, Response
from loguru import logger

from . import api, artist_profile
from .activity import KINDS, clean_track, track_label
from .auth import SESSION_COOKIE, AuthStore, Principal, session_cookie
from .blends import BlendError, BlendStore
from .invites import INVITE_KIND_BLEND, InviteError, InviteStore
from .library_catalog import (
    entry_content_key,
    list_entries_for_stored_paths,
    listing_for_request,
)
from .manual_playlists import existing_playlist_names
from .monitor import delete_user_watches
from .users import (
    MAX_AVATAR_BYTES,
    ROLE_USER,
    UserError,
    UserStore,
    detect_avatar_format,
)

router = APIRouter()

_PROFILE_GENRE_TTL = 60.0
_PROFILE_GENRE_MAX = 2048
_PROFILE_GENRE_LOCK = threading.Lock()
_PROFILE_GENRE_CACHE: OrderedDict[tuple[str, str], tuple[float, str]] = (
    OrderedDict()
)


def _cached_artist_profile_genre(download_dir: Any, artist_name: str) -> str:
    key = (str(download_dir), artist_name.strip().lower())
    now = time.monotonic()
    with _PROFILE_GENRE_LOCK:
        hit = _PROFILE_GENRE_CACHE.get(key)
        if hit is not None:
            ts, genre = hit
            if now - ts < _PROFILE_GENRE_TTL:
                _PROFILE_GENRE_CACHE.move_to_end(key)
                return genre
            del _PROFILE_GENRE_CACHE[key]
    genre = ''
    try:
        prof = artist_profile.load_profile(download_dir, artist_name)
        pg = str(prof.get('genre') or '').strip()
        if pg and pg.lower() != 'unknown':
            genre = pg
    except Exception:
        genre = ''
    with _PROFILE_GENRE_LOCK:
        _PROFILE_GENRE_CACHE[key] = (now, genre)
        _PROFILE_GENRE_CACHE.move_to_end(key)
        while len(_PROFILE_GENRE_CACHE) > _PROFILE_GENRE_MAX:
            _PROFILE_GENRE_CACHE.popitem(last=False)
    return genre


def _store() -> AuthStore:
    if api.state.auth is None:
        raise HTTPException(status_code=500, detail='Sign-in is not ready')
    return api.state.auth


def _users() -> UserStore:
    return _store().users


def _invites() -> InviteStore:
    return _store().invites


def _blends() -> BlendStore:
    return _store().blends


def _with_default_preferences(prefs: dict[str, Any]) -> dict[str, Any]:
    out = dict(prefs)
    out.setdefault('hide_public_playlists_by_default', True)
    out.setdefault('allow_blend_invites', 'everyone')
    out.setdefault('invite_notifications', True)
    out.setdefault('blend_auto_add_library', True)
    out.setdefault('blend_share_listening_activity', True)
    return out


def _accounts_on() -> None:
    """409 when accounts are turned off (``DOWNTIFY_DISABLE_AUTH``):
    there is one user and no password to manage."""

    if _store().auth_disabled:
        raise HTTPException(
            status_code=409,
            detail='Accounts are turned off (DOWNTIFY_DISABLE_AUTH)',
        )


def _me(request: Request) -> Principal:
    principal = api.principal_of(request)
    if principal is None or not principal.user_id:
        raise HTTPException(status_code=401, detail='Sign in required')
    return principal


async def _json(request: Request) -> dict[str, Any]:
    try:
        payload = await request.json()
    except Exception:
        return {}
    return payload if isinstance(payload, dict) else {}


def _bad(exc: UserError) -> HTTPException:
    return HTTPException(status_code=400, detail=str(exc))


async def _sign_out_user(user_id: int, keep_session: str = '') -> None:
    """Unpair *user_id*'s devices and end their sessions but
    *keep_session*, closing their sockets."""

    devices = await asyncio.to_thread(
        _store().revoke_user, user_id, keep_session
    )
    for device_id in devices:
        await api.state.connections.close_device(device_id)
    if not keep_session:
        await api.state.connections.close_user(user_id)


# ── You ─────────────────────────────────────────────────────────────────


@router.get('/api/me')
def get_me(request: Request) -> dict[str, Any]:
    """``{user, preferences}`` for whoever is signed in (a browser or a
    paired app)."""

    me = _me(request)
    user = _users().get(me.user_id)
    if user is None:
        raise HTTPException(status_code=401, detail='Sign in required')
    prefs = _with_default_preferences(_users().preferences(me.user_id))
    unread_invites = _invites().list_for_user(me.user_id)['unread_count']
    return {
        'user': user,
        'preferences': prefs,
        'unread_invites': unread_invites,
    }


@router.patch('/api/me')
async def update_me(request: Request) -> dict[str, Any]:
    """Change your own username, email, or display name: ``{username, email, display_name}``."""

    _accounts_on()
    me = _me(request)
    payload = await _json(request)
    try:
        user = await asyncio.to_thread(
            _users().update,
            me.user_id,
            username=payload.get('username'),
            email=payload.get('email'),
            display_name=payload.get('display_name'),
        )
    except UserError as exc:
        raise _bad(exc) from exc
    if user['username'] != me.username:
        await api.log_activity(
            request,
            'user_updated',
            user['username'],
            {'from': me.username, 'to': user['username']},
        )
    return {'user': user}


@router.put('/api/me/password')
async def change_my_password(request: Request) -> dict[str, Any]:
    """Change your password: ``{current_password, new_password}``. Every
    other browser and app of yours stays signed in; use
    ``POST /api/me/sign-out-everywhere`` for that."""

    _accounts_on()
    me = _me(request)
    ip = api.request_ip(request)
    limiter = api.state.login_limiter
    wait = limiter.retry_after(ip)
    if wait:
        raise HTTPException(
            status_code=429,
            detail='Too many attempts. Try again later.',
            headers={'Retry-After': str(wait)},
        )
    payload = await _json(request)
    current = str(payload.get('current_password') or '')
    if not await asyncio.to_thread(
        _users().check_password, me.user_id, current
    ):
        limiter.fail(ip)
        raise HTTPException(
            status_code=403, detail='The current password is wrong'
        )
    try:
        await asyncio.to_thread(
            _users().set_password,
            me.user_id,
            payload.get('new_password'),
        )
    except UserError as exc:
        raise _bad(exc) from exc
    await api.log_activity(request, 'password_changed', me.username)
    return {'user': _users().get(me.user_id)}


@router.get('/api/me/preferences')
def get_my_preferences(request: Request) -> dict[str, Any]:
    return _with_default_preferences(
        _users().preferences(_me(request).user_id)
    )


@router.put('/api/me/preferences')
async def set_my_preferences(request: Request) -> dict[str, Any]:
    """Merge ``{theme, locale, show_lyrics, search_albums, hide_public_playlists_by_default}`` (any of them)
    into your preferences; the result. Yours only - nobody else's
    Downtify changes."""

    me = _me(request)
    payload = await _json(request)
    result = await asyncio.to_thread(
        _users().set_preferences, me.user_id, payload
    )
    if payload.get('hide_public_playlists_by_default') is True:
        await asyncio.to_thread(api.apply_hide_public_playlists, me.user_id)
    return result


@router.post('/api/me/sign-out-everywhere')
async def sign_out_everywhere(
    request: Request, response: Response
) -> dict[str, Any]:
    """Unpair every app of yours and sign out every browser of yours,
    this one included."""

    _accounts_on()
    me = _me(request)
    await _sign_out_user(me.user_id)
    api.state.now_playing.forget_user(me.user_id)
    response.delete_cookie(SESSION_COOKIE, path='/')
    logger.info('User {} signed out everywhere', me.username)
    return {'revoked': True}


# ── Profile photos & Blend invites ──────────────────────────────────────


def _decode_avatar_body(raw: bytes, content_type: str) -> bytes:
    if content_type.startswith('application/json'):
        try:
            payload = json.loads(raw.decode('utf-8'))
        except (UnicodeDecodeError, ValueError) as exc:
            raise UserError('Invalid JSON payload') from exc
        data_url = str((payload or {}).get('data_url') or '').strip()
        if ',' in data_url and ';base64' in data_url.split(',', 1)[0]:
            b64_part = data_url.split(',', 1)[1]
            try:
                return base64.b64decode(b64_part, validate=True)
            except ValueError as exc:
                raise UserError('Invalid base64 image') from exc
        raise UserError('Expected raw image bytes or data_url')
    return raw


@router.get('/api/users/{user_id}/avatar')
async def get_user_avatar(user_id: int, request: Request) -> Response:
    """Serve *user_id*'s profile photo."""

    _me(request)
    try:
        local_bytes, mime, ext_url = await asyncio.to_thread(
            _users().avatar_payload, user_id
        )
    except UserError as exc:
        raise HTTPException(status_code=404, detail=str(exc)) from exc

    if local_bytes is not None and mime:
        return Response(
            content=local_bytes,
            media_type=mime,
            headers={'Cache-Control': 'private, max-age=86400'},
        )
    if ext_url:
        try:
            async with httpx.AsyncClient(
                timeout=8.0, follow_redirects=True
            ) as client:
                resp = await client.get(ext_url)
            if (
                resp.status_code == 200
                and 0 < len(resp.content) <= MAX_AVATAR_BYTES
            ):
                _ext, detected_mime = detect_avatar_format(resp.content)
                return Response(
                    content=resp.content,
                    media_type=detected_mime,
                    headers={'Cache-Control': 'private, max-age=3600'},
                )
        except Exception:
            logger.debug('Could not fetch external avatar for user {}', user_id)
    raise HTTPException(status_code=404, detail='No profile photo')


@router.post('/api/me/avatar')
async def upload_my_avatar(request: Request) -> dict[str, Any]:
    """Upload a PNG, JPEG, WebP or GIF profile photo as raw bytes (or JSON
    ``{data_url}``)."""

    me = _me(request)
    raw = await request.body()
    if len(raw) > MAX_AVATAR_BYTES + 1024 * 1024:
        raise HTTPException(
            status_code=413, detail='Profile photo must be 5 MB or smaller'
        )
    ctype = (request.headers.get('content-type') or '').lower()
    try:
        image_bytes = _decode_avatar_body(raw, ctype)
        if len(image_bytes) > MAX_AVATAR_BYTES:
            raise HTTPException(
                status_code=413, detail='Profile photo must be 5 MB or smaller'
            )
        user = await asyncio.to_thread(
            _users().set_avatar_bytes, me.user_id, image_bytes
        )
    except UserError as exc:
        raise _bad(exc) from exc
    return {'user': user}


@router.delete('/api/me/avatar')
async def delete_my_avatar(request: Request) -> dict[str, Any]:
    """Remove the signed-in user's profile photo."""

    me = _me(request)
    try:
        user = await asyncio.to_thread(_users().clear_avatar, me.user_id)
    except UserError as exc:
        raise _bad(exc) from exc
    return {'user': user}


@router.get('/api/me/invites')
async def list_my_invites(request: Request) -> dict[str, Any]:
    """Incoming and outgoing Blend/user invites for the signed-in user."""

    me = _me(request)
    return await asyncio.to_thread(_invites().list_for_user, me.user_id)


@router.get('/api/me/invites/peers')
async def list_invite_peers(request: Request) -> dict[str, Any]:
    """Search users by username query (``?q=...``) for Blend invitations."""

    me = _me(request)
    query = str(request.query_params.get('q') or '')
    peers = await asyncio.to_thread(_invites().search_peers, me.user_id, query)
    return {'peers': peers}


@router.post('/api/me/invites')
async def send_my_invite(request: Request) -> dict[str, Any]:
    """Send a Blend invite to another user on this server."""

    me = _me(request)
    payload = await _json(request)
    raw_recipient = payload.get('recipient_id')
    rec_id: Optional[int] = None
    if raw_recipient is not None and str(raw_recipient).strip() != '':
        try:
            rec_id = int(raw_recipient)
        except (TypeError, ValueError) as exc:
            raise HTTPException(
                status_code=400, detail='Invalid recipient_id'
            ) from exc
    try:
        invite = await asyncio.to_thread(
            _invites().create_invite,
            me.user_id,
            recipient_id=rec_id,
            recipient_username=str(payload.get('username') or ''),
            kind=str(payload.get('kind') or INVITE_KIND_BLEND),
            title=str(payload.get('title') or ''),
            message=str(payload.get('message') or ''),
            blend_id=str(payload.get('blend_id') or ''),
        )
    except InviteError as exc:
        raise HTTPException(
            status_code=exc.status_code, detail=str(exc)
        ) from exc
    await api.state.connections.send_user(
        int(invite['recipient']['id']),
        {'type': 'invite_received', 'invite': invite},
    )
    await api.state.connections.send_user(
        me.user_id,
        {'type': 'invite_updated', 'invite': invite},
    )
    return {'invite': invite}


@router.post('/api/me/invites/read')
async def mark_my_invites_read(request: Request) -> dict[str, Any]:
    """Mark unread incoming invites as read."""

    me = _me(request)
    payload = await _json(request)
    raw_ids = payload.get('invite_ids')
    clean_ids: Optional[list[int]] = None
    if isinstance(raw_ids, list):
        clean_ids = []
        for item in raw_ids:
            try:
                clean_ids.append(int(item))
            except (TypeError, ValueError):
                continue
    unread = await asyncio.to_thread(
        _invites().mark_read, me.user_id, clean_ids
    )
    await api.state.connections.send_user(
        me.user_id,
        {'type': 'invite_updated', 'unread_count': unread},
    )
    return {'unread_count': unread}


@router.post('/api/me/invites/{invite_id}/respond')
async def respond_to_my_invite(
    invite_id: int, request: Request
) -> dict[str, Any]:
    """Accept or decline a pending incoming invite."""

    me = _me(request)
    payload = await _json(request)
    try:
        invite = await asyncio.to_thread(
            _invites().respond,
            me.user_id,
            invite_id,
            str(payload.get('action') or ''),
        )
    except InviteError as exc:
        raise HTTPException(
            status_code=exc.status_code, detail=str(exc)
        ) from exc

    blend: Optional[dict[str, Any]] = None
    if (
        invite.get('status') == 'accepted'
        and invite.get('kind') == INVITE_KIND_BLEND
    ):
        ctx = api.library_context()
        taken = await asyncio.to_thread(
            existing_playlist_names, ctx.download_dir
        )
        try:
            created_blend = await asyncio.to_thread(
                _blends().create_or_join_from_invite,
                invite,
                taken_playlist_names=taken,
            )
            api.remember_main_loop()
            blend = (
                await asyncio.to_thread(
                    api.refresh_blend_curation_sync,
                    str(created_blend['id']),
                )
                or created_blend
            )
            refreshed_invite = await asyncio.to_thread(
                _invites().get, invite_id
            )
            if refreshed_invite is not None:
                invite = refreshed_invite
        except Exception as exc:
            logger.opt(exception=True).warning(
                'Could not build Blend for accepted invite {}: {}',
                invite_id,
                exc,
            )

    for uid in {int(invite['sender']['id']), int(invite['recipient']['id'])}:
        await api.state.connections.send_user(
            uid, {'type': 'invite_updated', 'invite': invite}
        )
    if blend is not None:
        await api.notify_blend_members(blend)
    return {'invite': invite, 'blend': blend}


@router.delete('/api/me/invites/{invite_id}')
async def delete_my_invite(invite_id: int, request: Request) -> dict[str, Any]:
    """Cancel a pending outgoing invite or remove a completed invite."""

    me = _me(request)
    before = await asyncio.to_thread(_invites().get, invite_id)
    try:
        result = await asyncio.to_thread(
            _invites().delete_or_cancel, me.user_id, invite_id
        )
    except InviteError as exc:
        raise HTTPException(
            status_code=exc.status_code, detail=str(exc)
        ) from exc
    if before is not None:
        for uid in {
            int(before['sender']['id']),
            int(before['recipient']['id']),
        }:
            await api.state.connections.send_user(
                uid,
                {'type': 'invite_updated', 'deleted_id': invite_id},
            )
    return result


# ── Blends (Duo & Group Smart Playlists) ────────────────────────────────


def _enrich_blend_detail(blend: dict[str, Any]) -> dict[str, Any]:
    ctx = api.library_context()
    files = list(blend.get('files') or [])
    try:
        catalog_rows = list_entries_for_stored_paths(ctx, files)
    except Exception:
        catalog_rows = []
    by_file = {
        str(r.get('file') or '').replace('\\', '/'): r for r in catalog_rows
    }
    attributions = blend.get('attributions') or {}
    enriched_tracks: list[dict[str, Any]] = []
    for tr in blend.get('tracks') or []:
        fpath = str(tr.get('file') or '').replace('\\', '/')
        cat_row = by_file.get(fpath) or {}
        attr = attributions.get(fpath) or {}
        enriched_tracks.append({
            **cat_row,
            'file': fpath,
            'title': str(cat_row.get('title') or tr.get('title') or ''),
            'artist': str(cat_row.get('artist') or tr.get('artist') or ''),
            'album': str(cat_row.get('album') or tr.get('album') or ''),
            'genre': str(cat_row.get('genre') or tr.get('genre') or ''),
            'duration': float(
                cat_row.get('duration') or tr.get('duration') or 0.0
            ),
            'has_cover': bool(cat_row.get('has_cover')),
            'position': int(tr.get('position') or 0),
            'category': str(attr.get('category') or tr.get('category') or 'overlap'),
            'user_ids': attr.get('user_ids') or tr.get('user_ids') or [],
            'users': attr.get('users') or tr.get('users') or [],
        })
    return {**blend, 'tracks': enriched_tracks}


@router.get('/api/blends')
async def list_my_blends(request: Request) -> dict[str, Any]:
    """Active Duo & Group Blends the signed-in user belongs to."""

    me = _me(request)
    blends = await asyncio.to_thread(_blends().list_for_user, me.user_id)
    return {'blends': blends}


@router.post('/api/blends/invite-links')
async def create_blend_invite_link(request: Request) -> dict[str, Any]:
    """Create a 7-day shareable Blend invite link for Duo or Group Blends."""

    me = _me(request)
    payload = await _json(request)
    try:
        link = await asyncio.to_thread(
            _blends().create_invite_link,
            me.user_id,
            blend_id=str(payload.get('blend_id') or ''),
            title=str(payload.get('title') or ''),
        )
    except BlendError as exc:
        raise HTTPException(
            status_code=exc.status_code, detail=str(exc)
        ) from exc
    return {'link': link}


@router.post('/api/blends/invite-links/join')
async def join_blend_via_invite_link(request: Request) -> dict[str, Any]:
    """Join or initialize a Blend using a shareable link or ``blj_…`` token."""

    me = _me(request)
    payload = await _json(request)
    token = str(payload.get('token') or payload.get('url') or '').strip()
    ctx = api.library_context()
    taken = await asyncio.to_thread(existing_playlist_names, ctx.download_dir)
    try:
        joined = await asyncio.to_thread(
            _blends().accept_invite_link,
            token,
            me.user_id,
            taken_playlist_names=taken,
        )
    except BlendError as exc:
        raise HTTPException(
            status_code=exc.status_code, detail=str(exc)
        ) from exc
    api.remember_main_loop()
    curated = (
        await asyncio.to_thread(
            api.refresh_blend_curation_sync, str(joined['id'])
        )
        or joined
    )
    await api.notify_blend_members(curated)
    enriched = await asyncio.to_thread(_enrich_blend_detail, curated)
    return {'blend': enriched}


@router.get('/api/blends/{blend_id}')
async def get_my_blend(blend_id: str, request: Request) -> dict[str, Any]:
    """Full Blend detail, track attributions, and Taste Match story card."""

    me = _me(request)
    blend = await asyncio.to_thread(
        _blends().get_for_user, blend_id, me.user_id
    )
    if blend is None:
        raise HTTPException(status_code=404, detail='Blend not found')
    enriched = await asyncio.to_thread(_enrich_blend_detail, blend)
    return {'blend': enriched}


@router.post('/api/blends/{blend_id}/refresh')
async def refresh_my_blend(blend_id: str, request: Request) -> dict[str, Any]:
    """Re-curate a Blend immediately from latest listening activity & likes (admin only)."""

    me = _me(request)
    if not me.is_admin:
        raise HTTPException(
            status_code=403,
            detail='Only an admin can manually refresh a Blend',
        )
    existing = await asyncio.to_thread(
        _blends().get_for_user, blend_id, me.user_id
    )
    if existing is None:
        existing = await asyncio.to_thread(_blends().get, blend_id)
    if existing is None:
        raise HTTPException(status_code=404, detail='Blend not found')
    api.remember_main_loop()
    seed = f'{blend_id}:{time.time_ns()}'
    refreshed = await asyncio.to_thread(
        api.refresh_blend_curation_sync, blend_id, seed_override=seed
    )
    if refreshed is None:
        raise HTTPException(status_code=404, detail='Blend not found')
    await api.notify_blend_members(refreshed)
    enriched = await asyncio.to_thread(_enrich_blend_detail, refreshed)
    return {'blend': enriched}


@router.patch('/api/blends/{blend_id}')
async def rename_my_blend(blend_id: str, request: Request) -> dict[str, Any]:
    """Rename a Blend for all participants."""

    me = _me(request)
    payload = await _json(request)
    new_name = str(payload.get('name') or '').strip()
    renamed = await api.rename_blend_playlist(blend_id, new_name, me.user_id)
    detail = renamed.get('blend_detail') or await asyncio.to_thread(
        _blends().get_for_user, blend_id, me.user_id
    )
    if detail is None:
        raise HTTPException(status_code=404, detail='Blend not found')
    enriched = await asyncio.to_thread(_enrich_blend_detail, detail)
    return {'blend': enriched}


@router.post('/api/blends/{blend_id}/leave')
async def leave_my_blend(blend_id: str, request: Request) -> dict[str, Any]:
    """Leave a Blend, revoking your access and re-curating for remaining members."""

    me = _me(request)
    return await api.leave_blend_playlist(blend_id, me.user_id)


# ── Everyone (admins) ───────────────────────────────────────────────────


def _with_devices(users: list[dict[str, Any]]) -> list[dict[str, Any]]:
    counts: dict[int, int] = {}
    for device in _store().list_devices():
        uid = int(device['user_id'])
        counts[uid] = counts.get(uid, 0) + 1
    return [{**u, 'devices': counts.get(u['id'], 0)} for u in users]


@router.get('/api/users')
def list_users() -> list[dict[str, Any]]:
    """Every account, with how many apps each has paired."""

    _accounts_on()
    return _with_devices(_users().list())


@router.post('/api/users')
async def create_user(request: Request) -> dict[str, Any]:
    """Add an account: ``{username, password, role}`` (``admin`` or
    ``user``, default ``user``)."""

    _accounts_on()
    payload = await _json(request)
    try:
        user = await asyncio.to_thread(
            _users().create,
            payload.get('username'),
            payload.get('password'),
            str(payload.get('role') or ROLE_USER),
        )
    except UserError as exc:
        raise _bad(exc) from exc
    await api.log_activity(
        request, 'user_created', user['username'], {'role': user['role']}
    )
    logger.info('Created user {} ({})', user['username'], user['role'])
    await asyncio.to_thread(api.apply_hide_public_playlists, user['id'])
    return user


@router.patch('/api/users/{user_id}')
async def update_user(user_id: int, request: Request) -> dict[str, Any]:
    """Change an account: any of ``{username, role, password}``. A new
    password signs that user out of every browser (but this one, when
    it's your own) - their paired apps stay paired."""

    _accounts_on()
    me = _me(request)
    payload = await _json(request)
    before = _users().get(user_id)
    if before is None:
        raise HTTPException(status_code=404, detail='User not found')
    try:
        user = await asyncio.to_thread(
            _users().update,
            user_id,
            username=payload.get('username'),
            email=payload.get('email'),
            display_name=payload.get('display_name'),
            role=payload.get('role'),
        )
        if payload.get('password'):
            await asyncio.to_thread(
                _users().set_password, user_id, payload.get('password')
            )
            keep = (
                session_cookie(request.scope) if user_id == me.user_id else ''
            )
            await asyncio.to_thread(_store().end_user_sessions, user_id, keep)
            await api.log_activity(
                request, 'password_changed', user['username']
            )
    except UserError as exc:
        raise _bad(exc) from exc
    changes = {
        key: {'from': before[key], 'to': user[key]}
        for key in ('username', 'role')
        if before[key] != user[key]
    }
    if changes:
        await api.log_activity(
            request, 'user_updated', user['username'], changes
        )
    return _users().get(user_id) or user


@router.delete('/api/users/{user_id}')
async def delete_user(user_id: int, request: Request) -> dict[str, Any]:
    """Delete an account: its apps are unpaired and its browsers signed
    out. Not your own, and not the last admin."""

    _accounts_on()
    me = _me(request)
    if user_id == me.user_id:
        raise HTTPException(
            status_code=400, detail='You cannot delete your own account'
        )
    try:
        user = await asyncio.to_thread(_users().delete, user_id)
    except UserError as exc:
        status = 404 if 'not found' in str(exc) else 400
        raise HTTPException(status_code=status, detail=str(exc)) from exc
    await asyncio.to_thread(_invites().remove_user, user_id)
    left_blends = await asyncio.to_thread(_blends().remove_user, user_id)
    for item in left_blends:
        rem = [int(u) for u in (item.get('remaining_member_ids') or [])]
        if not item.get('deleted') and len(rem) >= 2:
            updated = await asyncio.to_thread(
                api.refresh_blend_curation_sync, str(item['id'])
            )
            await api.notify_blend_members(updated)
        else:
            await api.notify_blend_members(
                None,
                extra_user_ids=rem,
                deleted_id=str(item.get('id') or ''),
            )
    await _sign_out_user(user_id)
    api.state.now_playing.forget_user(user_id)
    await asyncio.to_thread(_forget_user_library, user_id)
    await api.log_activity(request, 'user_deleted', user['username'])
    logger.info('Deleted user {}', user['username'])
    return {'id': user_id, 'deleted': True}


@router.get('/api/users/stats')
async def user_library_stats(request: Request) -> dict[str, Any]:
    """Per-account usage for Settings → Users (admins): tracks and bytes
    owned, likes, playlists, downloads ordered and traffic both ways,
    plus the totals across everyone."""

    _me(request)
    return await asyncio.to_thread(_build_user_stats)


def _build_user_stats() -> dict[str, Any]:
    users = _users().list()
    try:
        entries = listing_for_request(api.library_context())
    except Exception:
        entries = []
    live: dict[str, int] = {}
    for entry in entries:
        try:
            live[entry_content_key(entry)] = int(entry.get('size') or 0)
        except (TypeError, ValueError):
            continue
    live.pop('', None)
    owners = api.state.track_owners
    owned: dict[int, set[str]] = {}
    if owners is not None:
        for user in users:
            try:
                owned[user['id']] = owners.owned_keys(user['id'])
            except Exception:
                owned[user['id']] = set()
    likes = (
        api.state.likes.count_by_user() if api.state.likes is not None else {}
    )
    playlists: dict[int, int] = {}
    catalog = api.state.playlist_catalog
    if catalog is not None:
        try:
            for uid in catalog.playlist_owner_map().values():
                playlists[int(uid)] = playlists.get(int(uid), 0) + 1
        except Exception:
            logger.opt(exception=True).debug(
                'Could not count catalog playlists per user'
            )
    manual = api.state.manual_playlist_owners
    if manual is not None:
        try:
            for uid in manual.owner_map().values():
                playlists[int(uid)] = playlists.get(int(uid), 0) + 1
        except Exception:
            logger.opt(exception=True).debug(
                'Could not count manual playlists per user'
            )
    traffic = (
        api.state.traffic.totals() if api.state.traffic is not None else {}
    )
    rows = []
    for user in users:
        uid = user['id']
        keys = owned.get(uid, set()) & live.keys()
        flow = traffic.get(uid, {})
        rows.append({
            'id': uid,
            'username': user['username'],
            'role': user['role'],
            'tracks': len(keys),
            'bytes': sum(live[key] for key in keys),
            'likes': likes.get(uid, 0),
            'playlists': playlists.get(uid, 0),
            'downloads': len(owned.get(uid, set())),
            'traffic_in': flow.get('in', 0),
            'traffic_out': flow.get('out', 0),
        })
    return {
        'users': rows,
        'totals': {
            'users': len(rows),
            'tracks': len(live),
            'bytes': sum(live.values()),
            'likes': sum(likes.values()),
            'playlists': sum(playlists.values()),
            'downloads': sum(len(keys) for keys in owned.values()),
            'traffic_in': sum(flow.get('in', 0) for flow in traffic.values()),
            'traffic_out': sum(
                flow.get('out', 0) for flow in traffic.values()
            ),
        },
    }


def _forget_user_library(user_id: int) -> None:
    """Release a deleted account's library: track ownership, likes,
    manual playlists, podcast shows, watches, listens and traffic.
    Files stay on disk (now admin-visible)."""

    try:
        if api.state.track_owners is not None:
            api.state.track_owners.remove_user(user_id)
        if api.state.likes is not None:
            api.state.likes.remove_user(user_id)
        if api.state.manual_playlist_owners is not None:
            api.state.manual_playlist_owners.remove_user(user_id)
        if api.state.podcasts is not None:
            api.state.podcasts.remove_user(user_id)
        if api.state.discover is not None:
            api.state.discover.remove_user(user_id)
        if api.state.traffic is not None:
            api.state.traffic.remove_user(user_id)
        if api.state.monitor_db is not None:
            delete_user_watches(api.state.monitor_db, user_id)
    except Exception:
        logger.opt(exception=True).warning(
            'Could not release the library of deleted user {}', user_id
        )


# ── Activity ────────────────────────────────────────────────────────────


@router.get('/api/activity')
def get_activity(
    limit: int = Query(100, ge=1, le=200),
    before: int = Query(0, ge=0),
    user_id: int = Query(0, ge=0),
    kind: str = Query(''),
) -> dict[str, Any]:
    """The activity log, newest first: ``{entries, next}``. ``kind`` is
    one kind or several, comma-separated; ``next`` goes in ``before``
    for the next page (``0``: there is none)."""

    log = api.state.activity
    if log is None:
        raise HTTPException(status_code=503, detail='Starting up')
    kinds = [k for k in kind.split(',') if k in KINDS] if kind else None
    return log.entries(
        limit=limit, before=before, user_id=user_id, kinds=kinds
    )


@router.get('/api/activity/now')
def now_playing() -> list[dict[str, Any]]:
    """What every browser and app is playing now (heard from in the last
    90 seconds), playing ones first."""

    return api.state.now_playing.active()


@router.post('/api/activity/playback')
async def report_playback(request: Request) -> dict[str, Any]:
    """A player says what it's playing: ``{player, state, track,
    position, listened, skipped}`` - ``player`` any id stable for this player
    (a browser tab, an app install), ``state`` ``playing``, ``paused`` or
    ``stopped``, ``track`` ``{title, artist, album, file | track_id,
    duration, cover}``, ``listened`` real playback seconds accumulated on
    this play, ``skipped`` whether the song was skipped before reaching the
    minimum listen threshold."""

    me = _me(request)
    payload = await _json(request)
    state = str(payload.get('state') or 'playing')
    if state not in {'playing', 'paused', 'stopped'}:
        raise HTTPException(status_code=400, detail='Unknown state')
    track = clean_track(payload.get('track'))
    if state != 'stopped' and not (track.get('file') or track.get('track_id')):
        raise HTTPException(status_code=400, detail='track is required')
    try:
        position = float(payload.get('position') or 0)
    except (TypeError, ValueError):
        position = 0.0
    raw_listened = payload.get('listened')
    listened: Optional[float] = None
    if raw_listened is not None:
        try:
            listened = max(0.0, float(raw_listened))
        except (TypeError, ValueError):
            listened = None
    skipped = bool(payload.get('skipped'))

    client = await asyncio.to_thread(api.client_label, request, me)
    player = str(payload.get('player') or me.device_id or 'web')[:64]
    player_key = f'{me.device_id}:{player}'

    prev_session = api.state.now_playing.get_session(me.user_id, player_key)
    new_song = str(track.get('track_id') or track.get('file') or '')
    prev_song = str((prev_session or {}).get('song') or '')
    prev_act_id = int((prev_session or {}).get('activity_id') or 0)
    prev_listened = float((prev_session or {}).get('listened_seconds') or 0.0)
    prev_tracked = bool((prev_session or {}).get('has_listened_tracking'))
    prev_dur = float(((prev_session or {}).get('track') or {}).get('duration') or 0.0)
    min_req = min(15.0, max(5.0, prev_dur * 0.5)) if prev_dur > 0 else 15.0

    # If the report explicitly marks the current/outgoing track as skipped, or
    # switches to a new song before the previous song reached the 15s threshold,
    # remove the skipped song's playback entry so skipped songs never count!
    if api.state.activity is not None and prev_act_id:
        is_same_song = not new_song or new_song == prev_song
        if skipped and is_same_song:
            await asyncio.to_thread(api.state.activity.delete_entry, prev_act_id)
        elif (
            not is_same_song
            and prev_tracked
            and prev_listened < min_req
        ):
            await asyncio.to_thread(api.state.activity.delete_entry, prev_act_id)

    if skipped and state == 'stopped':
        api.state.now_playing.report(
            user_id=me.user_id,
            username=me.username,
            player=player_key,
            client=client,
            state='stopped',
            track={},
            position=0.0,
            ip=api.request_ip(request),
        )
        return {'ok': True}

    started = api.state.now_playing.report(
        user_id=me.user_id,
        username=me.username,
        player=player_key,
        client=client,
        state=state,
        track=track,
        position=position,
        listened=listened,
        ip=api.request_ip(request),
    )
    if started and not skipped:
        detail_payload: dict[str, Any] = {'track': track}
        if listened is not None:
            detail_payload['listened_seconds'] = round(listened, 1)
        act_id = await api.log_activity(
            request, 'playback', track_label(track), detail_payload
        )
        if act_id:
            api.state.now_playing.set_activity_id(
                me.user_id, player_key, act_id, listened_seconds=listened
            )
    elif not started and api.state.activity is not None:
        cur_session = api.state.now_playing.get_session(me.user_id, player_key)
        cur_act_id = int((cur_session or {}).get('activity_id') or prev_act_id or 0)
        if cur_act_id and (listened is not None or track):
            await asyncio.to_thread(
                api.state.activity.update_playback,
                cur_act_id,
                listened_seconds=listened,
                position=position,
                track=track,
                skipped=True if skipped else None,
            )
    return {'ok': True}


def _build_stats_context() -> dict[str, Any]:
    genre_map: dict[str, str] = {}
    artist_genre_map: dict[str, str] = {}
    track_meta_map: dict[str, dict[str, Any]] = {}
    artist_meta_map: dict[str, dict[str, Any]] = {}
    artist_dur_sums: dict[str, list[float]] = {}
    unique_lib_artists: set[str] = set()
    unique_lib_albums: set[str] = set()
    entries: list[dict[str, Any]] = []
    try:
        entries = listing_for_request(api.library_context())
        for e in entries:
            f = str(e.get('file') or '').strip()
            norm_f = f.replace('\\', '/')
            stem_f = norm_f.rsplit('.', 1)[0].lower() if '.' in norm_f else norm_f.lower()
            base_f = norm_f.rsplit('/', 1)[-1]
            base_stem = base_f.rsplit('.', 1)[0].lower() if '.' in base_f else base_f.lower()
            art_raw = str(e.get('artist') or '').strip()
            art = art_raw.lower()
            title_raw = str(e.get('title') or '').strip()
            album_raw = str(e.get('album') or '').strip()
            g = str(e.get('genre') or '').strip()
            dur = float(e.get('duration') or 0.0)

            if art:
                unique_lib_artists.add(art)
                if art not in artist_meta_map:
                    artist_meta_map[art] = {
                        'display_name': art_raw,
                        'avg_duration': 210.0,
                        'sample_file': norm_f,
                    }
                if dur > 0:
                    artist_dur_sums.setdefault(art, []).append(dur)
            if album_raw and album_raw.lower() not in {'unknown', 'unknown album'}:
                unique_lib_albums.add(f'{art}|{album_raw.lower()}')

            t_meta = {
                'file': norm_f,
                'title': title_raw,
                'artist': art_raw,
                'album': album_raw,
                'genre': g if g.lower() != 'unknown' else '',
                'duration': dur,
            }
            if f:
                track_meta_map[f] = t_meta
                track_meta_map[norm_f] = t_meta
                if stem_f:
                    track_meta_map.setdefault(f'stem:{stem_f}', t_meta)
                if base_stem:
                    track_meta_map.setdefault(f'base:{base_stem}', t_meta)
            if art and title_raw:
                track_meta_map.setdefault(f'song:{art}|{title_raw.lower()}', t_meta)

            if g and g.lower() != 'unknown':
                if f:
                    genre_map[f] = g
                    genre_map[norm_f] = g
                    if stem_f:
                        genre_map.setdefault(f'stem:{stem_f}', g)
                    if base_stem:
                        genre_map.setdefault(f'base:{base_stem}', g)
                if art and art not in artist_genre_map:
                    artist_genre_map[art] = g
        for art_key, durs in artist_dur_sums.items():
            if durs and art_key in artist_meta_map:
                artist_meta_map[art_key]['avg_duration'] = round(sum(durs) / len(durs), 1)
    except Exception:
        pass

    try:
        download_dir = api._artist_profile_download_dir()
        seen_artists: set[str] = set()
        for e in entries:
            art = str(e.get('artist') or '').strip()
            art_l = art.lower()
            if art and art_l not in seen_artists and art_l not in artist_genre_map:
                seen_artists.add(art_l)
                pg = _cached_artist_profile_genre(download_dir, art)
                if pg:
                    artist_genre_map[art_l] = pg
    except Exception:
        pass

    return {
        'genre_map': genre_map,
        'artist_genre_map': artist_genre_map,
        'track_meta_map': track_meta_map,
        'artist_meta_map': artist_meta_map,
        'library_totals': {
            'total_tracks': len(entries),
            'total_artists': len(unique_lib_artists),
            'total_albums': len(unique_lib_albums),
        },
    }


def _compute_full_stats(
    log: Any,
    *,
    user_id: int,
    days: int,
    include_legacy_unowned: bool = False,
) -> dict[str, Any]:
    ctx = _build_stats_context()
    discover_rows: list[dict[str, Any]] = []
    if api.state.discover is not None:
        try:
            discover_rows = api.state.discover.listens(user_id if user_id else None)
            if include_legacy_unowned and user_id:
                seen_names = {str(r.get('name') or '').lower() for r in discover_rows}
                for r0 in api.state.discover.listens(0):
                    if str(r0.get('name') or '').lower() not in seen_names:
                        discover_rows.append(r0)
        except Exception:
            discover_rows = []

    common_kwargs = {
        'user_id': user_id,
        'genre_map': ctx['genre_map'],
        'artist_genre_map': ctx['artist_genre_map'],
        'track_meta_map': ctx['track_meta_map'],
        'artist_meta_map': ctx['artist_meta_map'],
        'discover_listens': discover_rows,
        'library_totals': ctx['library_totals'],
        'include_legacy_unowned': include_legacy_unowned,
    }
    preloaded = (
        log.load_playback_rows(
            user_id=user_id,
            include_legacy_unowned=include_legacy_unowned,
        )
        if hasattr(log, 'load_playback_rows')
        else None
    )
    if preloaded is not None:
        common_kwargs['preloaded_rows'] = preloaded
    rolling_stats = log.stats(days=30, **common_kwargs)
    lifetime_stats = log.stats(days=0, **common_kwargs)
    if days == 30:
        primary = dict(rolling_stats)
    elif days == 0:
        primary = dict(lifetime_stats)
    else:
        primary = log.stats(days=days, **common_kwargs)
    primary['rolling'] = rolling_stats
    primary['lifetime'] = lifetime_stats
    return primary


@router.get('/api/me/stats')
async def my_listening_stats(
    request: Request, days: int = Query(30, ge=0, le=36500)
) -> dict[str, Any]:
    """Listening statistics for the signed-in user (both Rolling 30-day and Lifetime)."""
    me = _me(request)
    log = api.state.activity
    if log is None:
        return {'total_plays': 0, 'days': days, 'rolling': {'total_plays': 0, 'days': 30}, 'lifetime': {'total_plays': 0, 'days': 0}}
    include_legacy = bool(me.role == 'admin' or me.user_id in (0, 1))
    return await asyncio.to_thread(
        _compute_full_stats,
        log,
        user_id=me.user_id,
        days=days,
        include_legacy_unowned=include_legacy,
    )


@router.delete('/api/me/stats')
async def clear_my_listening_stats(request: Request) -> dict[str, Any]:
    """Clear all listening data (playback history and discover listens) for the signed-in user only."""
    me = _me(request)
    include_legacy = bool(me.role == 'admin' or me.user_id in (0, 1))
    cleared_plays = 0
    cleared_discover = 0
    if api.state.activity is not None:
        cleared_plays = await asyncio.to_thread(
            api.state.activity.clear_playback,
            me.user_id,
            include_legacy_unowned=include_legacy,
        )
    if api.state.discover is not None:
        try:
            cleared_discover = await asyncio.to_thread(
                api.state.discover.clear_listens, me.user_id
            )
            if include_legacy and me.user_id != 0:
                cleared_discover += await asyncio.to_thread(
                    api.state.discover.clear_listens, 0
                )
        except Exception:
            pass
    if api.state.now_playing is not None:
        api.state.now_playing.forget_user(me.user_id)
    return {
        'ok': True,
        'cleared_plays': cleared_plays,
        'cleared_discover': cleared_discover,
    }


@router.get('/api/activity/stats')
async def activity_listening_stats(
    request: Request,
    user_id: Optional[int] = Query(None),
    days: int = Query(30, ge=0, le=36500),
) -> dict[str, Any]:
    """Listening statistics for admins (across everyone or filtered by user_id)."""
    _me(request)
    log = api.state.activity
    if log is None:
        return {'total_plays': 0, 'days': days, 'rolling': {'total_plays': 0, 'days': 30}, 'lifetime': {'total_plays': 0, 'days': 0}}
    uid = user_id or 0
    return await asyncio.to_thread(
        _compute_full_stats,
        log,
        user_id=uid,
        days=days,
        include_legacy_unowned=uid in (0, 1),
    )
