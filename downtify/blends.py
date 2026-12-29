"""Spotify Blend-style automatic Duo & Group smart playlists (2-10 members).

Each Blend lives in ``downtify_auth.db`` alongside user accounts and invites so
participant profiles (display name, username, profile photo) and privacy
preferences (``blend_share_listening_activity``, ``blend_auto_add_library``)
resolve atomically.

Unlike manual playlists, a Blend curates itself automatically from every
participant's listening history, liked songs, and library tracks across three
tiers:

* **Overlap** - tracks or artists multiple participants already love.
* **Bridge** - tracks from one participant's rotation that connect to shared
  genres or musical neighborhoods of other members.
* **Discovery** - fresh tracks from the library tailored to expand the group's
  shared taste.

Every track records which participant(s) pulled it into the mix so Web and
Android clients can render overlapping profile avatars beside each song, plus a
shareable Wrapped-style Taste Match data card.
"""

from __future__ import annotations

import hashlib
import json
import math
import random
import re
import secrets
import sqlite3
import threading
from dataclasses import dataclass
from datetime import datetime, timedelta, timezone
from pathlib import Path
from typing import Any, Optional

from . import m3u
from .sqlite_utils import connect_sqlite
from .users import clean_preferences

MIN_BLEND_MEMBERS = 2
MAX_BLEND_MEMBERS = 10
DEFAULT_BLEND_TARGET_TRACKS = 40
MAX_BLEND_NAME_LENGTH = 80
MAX_TRACKS_PER_ARTIST = 3
INVITE_LINK_TTL_DAYS = 7

CATEGORY_OVERLAP = 'overlap'
CATEGORY_BRIDGE = 'bridge'
CATEGORY_DISCOVERY = 'discovery'
BLEND_CATEGORIES = (
    CATEGORY_OVERLAP,
    CATEGORY_BRIDGE,
    CATEGORY_DISCOVERY,
)


class BlendError(ValueError):
    """User-facing Blend validation or permission error."""

    def __init__(self, message: str, status_code: int = 400) -> None:
        super().__init__(message)
        self.status_code = status_code


def _now_iso() -> str:
    return datetime.now(timezone.utc).isoformat()


def today_utc_day() -> str:
    return datetime.now(timezone.utc).date().isoformat()


def extract_invite_token(raw: Any) -> str:
    """Extract a ``blj_…`` invite token from a bare code or full URL."""

    text = str(raw or '').strip()
    if not text:
        return ''
    match = re.search(r'(blj_[A-Za-z0-9_-]{8,64})', text)
    if match:
        return match.group(1)
    if 'blend_join=' in text:
        after = text.split('blend_join=', 1)[1]
        return re.split(r'[&#\s]', after, maxsplit=1)[0].strip()[:80]
    return text[:80]


def _norm_path(path: Any) -> str:
    return str(path or '').strip().replace('\\', '/')


def _strip_ext(path: str) -> str:
    return re.sub(r'\.[^./\\]+$', '', path)


def _split_genres(raw: Any) -> list[str]:
    text = str(raw or '').strip()
    if not text or text.lower() == 'unknown':
        return []
    out: list[str] = []
    for part in re.split(r'[/,;&|]', text):
        clean = ' '.join(part.split()).strip()
        if not clean or clean.lower() == 'unknown':
            continue
        titled = clean[:1].upper() + clean[1:] if len(clean) > 1 else clean.upper()
        if titled not in out:
            out.append(titled)
    return out


def _primary_artist(raw: Any) -> str:
    text = ' '.join(str(raw or '').split()).strip()
    if not text or text.lower() in {'unknown', 'unknown artist'}:
        return ''
    parts = re.split(r'\s*(?:,|;|&|\bfeat\.?\b|\bft\.?\b)\s*', text, maxsplit=1, flags=re.I)
    return (parts[0] if parts else text).strip()


def _member_label(user: dict[str, Any]) -> str:
    return str(user.get('display_name') or user.get('username') or f"User {user.get('id', '')}").strip()


def _user_summary_from_row(row: sqlite3.Row) -> dict[str, Any]:
    uid = int(row['id'])
    avatar_ext = str(row['avatar_ext'] or '')
    avatar_url = str(row['avatar_url'] or '')
    avatar_ver = str(row['avatar_updated_at'] or '')
    has_avatar = bool(avatar_ext or avatar_url)
    if has_avatar and avatar_ver:
        served = f'/api/users/{uid}/avatar?v={avatar_ver}'
    elif has_avatar:
        served = f'/api/users/{uid}/avatar'
    else:
        served = ''
    return {
        'id': uid,
        'username': str(row['username'] or ''),
        'display_name': str(row['display_name'] or ''),
        'has_avatar': has_avatar,
        'avatar_version': avatar_ver,
        'avatar_url': served,
    }


def _parse_user_prefs(prefs_json: str) -> dict[str, Any]:
    try:
        prefs = clean_preferences(json.loads(prefs_json or '{}'))
    except ValueError:
        prefs = {}
    prefs.setdefault('blend_auto_add_library', True)
    prefs.setdefault('blend_share_listening_activity', True)
    return prefs


def _seeded_rng(seed_text: str) -> random.Random:
    digest = hashlib.sha256(seed_text.encode('utf-8')).hexdigest()
    return random.Random(int(digest[:16], 16))


@dataclass
class _CatalogIndex:
    entries: list[dict[str, Any]]
    by_file: dict[str, dict[str, Any]]
    by_stem: dict[str, dict[str, Any]]
    by_song: dict[str, dict[str, Any]]
    artist_display: dict[str, str]
    artist_genres: dict[str, list[str]]


@dataclass
class _MemberProfile:
    user: dict[str, Any]
    user_id: int
    share_listening: bool
    tracks: dict[str, float]
    artists: dict[str, float]
    genres: dict[str, float]
    sparse: bool


def _normalize_catalog_entry(
    raw: dict[str, Any], extra_artist_genres: dict[str, str]
) -> Optional[dict[str, Any]]:
    stored = _norm_path(raw.get('file'))
    if not stored or stored.startswith('podcasts/'):
        return None
    if bool(raw.get('is_podcast')):
        return None
    title = str(raw.get('title') or '').strip() or Path(stored).stem
    artist = str(raw.get('artist') or raw.get('album_artist') or '').strip()
    album = str(raw.get('album') or '').strip()
    primary = _primary_artist(artist)
    genres = _split_genres(raw.get('genre'))
    if not genres and primary:
        genres = _split_genres(extra_artist_genres.get(primary.lower(), ''))
    return {
        'file': stored,
        'title': title,
        'artist': artist,
        'primary_artist': primary,
        'artist_key': primary.lower(),
        'album': album,
        'genres': genres,
        'genre': genres[0] if genres else '',
        'duration': float(raw.get('duration') or 0.0),
        'has_cover': bool(raw.get('has_cover')),
    }


def _build_catalog_index(
    library_entries: list[dict[str, Any]],
    artist_genres: Optional[dict[str, str]] = None,
) -> _CatalogIndex:
    extra_genres = {
        str(k or '').strip().lower(): str(v or '').strip()
        for k, v in (artist_genres or {}).items()
        if str(k or '').strip() and str(v or '').strip()
    }
    entries: list[dict[str, Any]] = []
    by_file: dict[str, dict[str, Any]] = {}
    by_stem: dict[str, dict[str, Any]] = {}
    by_song: dict[str, dict[str, Any]] = {}
    artist_display: dict[str, str] = {}
    inferred_genres: dict[str, list[str]] = {}

    for raw in library_entries:
        item = _normalize_catalog_entry(raw, extra_genres)
        if item is None or item['file'] in by_file:
            continue
        entries.append(item)
        by_file[item['file']] = item
        stem = _strip_ext(item['file']).lower()
        by_stem.setdefault(stem, item)
        by_stem.setdefault(Path(stem).name, item)
        akey = item['artist_key']
        if akey:
            artist_display.setdefault(akey, item['primary_artist'])
            if item['genres'] and akey not in inferred_genres:
                inferred_genres[akey] = list(item['genres'])
            song_key = f"{akey}|{item['title'].lower()}"
            by_song.setdefault(song_key, item)

    for item in entries:
        if not item['genres'] and item['artist_key'] in inferred_genres:
            item['genres'] = list(inferred_genres[item['artist_key']])
            item['genre'] = item['genres'][0]

    return _CatalogIndex(
        entries=entries,
        by_file=by_file,
        by_stem=by_stem,
        by_song=by_song,
        artist_display=artist_display,
        artist_genres=inferred_genres,
    )


def _match_catalog_track(
    index: _CatalogIndex,
    file_path: str,
    artist: str = '',
    title: str = '',
) -> Optional[dict[str, Any]]:
    norm = _norm_path(file_path)
    if norm and norm in index.by_file:
        return index.by_file[norm]
    if norm:
        stem = _strip_ext(norm).lower()
        found = index.by_stem.get(stem) or index.by_stem.get(Path(stem).name)
        if found is not None:
            return found
    primary = _primary_artist(artist).lower()
    clean_title = str(title or '').strip().lower()
    if primary and clean_title:
        return index.by_song.get(f'{primary}|{clean_title}')
    return None


def _add_entry_affinity(
    entry: dict[str, Any],
    weight: float,
    tracks: dict[str, float],
    artists: dict[str, float],
    genres: dict[str, float],
) -> None:
    tracks[entry['file']] = tracks.get(entry['file'], 0.0) + weight
    akey = entry['artist_key']
    if akey:
        artists[akey] = artists.get(akey, 0.0) + weight * 0.85
    for genre in entry['genres']:
        genres[genre] = genres.get(genre, 0.0) + weight * 0.65


def _apply_playback_affinity(
    playback_rows: list[dict[str, Any]],
    index: _CatalogIndex,
    tracks: dict[str, float],
    artists: dict[str, float],
    genres: dict[str, float],
) -> None:
    now_dt = datetime.now(timezone.utc)
    for row in playback_rows:
        if row.get('skipped'):
            continue
        age_days = 30.0
        at_raw = str(row.get('at') or '').strip()
        if at_raw:
            try:
                parsed = datetime.fromisoformat(at_raw)
                if parsed.tzinfo is None:
                    parsed = parsed.replace(tzinfo=timezone.utc)
                age_days = max(0.0, (now_dt - parsed).total_seconds() / 86400.0)
            except ValueError:
                age_days = 30.0
        recency = 1.35 if age_days <= 14 else (1.0 if age_days <= 45 else 0.7)
        matched = _match_catalog_track(
            index,
            str(row.get('file') or ''),
            str(row.get('artist') or ''),
            str(row.get('title') or ''),
        )
        if matched is not None:
            _add_entry_affinity(matched, 1.6 * recency, tracks, artists, genres)
            continue
        primary = _primary_artist(row.get('artist')).lower()
        if primary:
            artists[primary] = artists.get(primary, 0.0) + 1.1 * recency
            for genre in index.artist_genres.get(primary, ()):
                genres[genre] = genres.get(genre, 0.0) + 0.7 * recency


def _build_member_profile(
    member: dict[str, Any],
    index: _CatalogIndex,
    *,
    liked_paths: set[str],
    playback_rows: list[dict[str, Any]],
    discover_rows: list[dict[str, Any]],
    owned_paths: set[str],
    seed_key: str,
) -> _MemberProfile:
    uid = int(member['id'])
    share_listening = bool(member.get('share_listening', True))
    tracks: dict[str, float] = {}
    artists: dict[str, float] = {}
    genres: dict[str, float] = {}

    for path in liked_paths:
        matched = _match_catalog_track(index, path)
        if matched is not None:
            _add_entry_affinity(matched, 4.0, tracks, artists, genres)

    for path in owned_paths:
        matched = _match_catalog_track(index, path)
        if matched is not None:
            _add_entry_affinity(matched, 1.15, tracks, artists, genres)

    if share_listening:
        _apply_playback_affinity(playback_rows, index, tracks, artists, genres)
        for row in discover_rows:
            art_key = _primary_artist(row.get('name')).lower()
            plays = max(1, int(row.get('plays') or 1))
            if art_key:
                boost = 1.2 * math.log1p(plays)
                artists[art_key] = artists.get(art_key, 0.0) + boost
                for genre in index.artist_genres.get(art_key, ()):
                    genres[genre] = genres.get(genre, 0.0) + boost * 0.6

    sparse = not tracks and not artists
    if sparse and index.entries:
        rng = _seeded_rng(f'starter:{uid}:{seed_key}')
        sample_n = min(10, len(index.entries))
        for entry in rng.sample(index.entries, sample_n):
            _add_entry_affinity(entry, 0.75, tracks, artists, genres)

    return _MemberProfile(
        user={
            'id': uid,
            'username': str(member.get('username') or ''),
            'display_name': str(member.get('display_name') or ''),
            'has_avatar': bool(member.get('has_avatar')),
            'avatar_version': str(member.get('avatar_version') or ''),
            'avatar_url': str(member.get('avatar_url') or ''),
        },
        user_id=uid,
        share_listening=share_listening,
        tracks=tracks,
        artists=artists,
        genres=genres,
        sparse=sparse,
    )


def _cosine_similarity(vec_a: dict[str, float], vec_b: dict[str, float]) -> float:
    if not vec_a or not vec_b:
        return 0.0
    common = set(vec_a) & set(vec_b)
    if not common:
        return 0.0
    dot = sum(vec_a[k] * vec_b[k] for k in common)
    norm_a = math.sqrt(sum(v * v for v in vec_a.values()))
    norm_b = math.sqrt(sum(v * v for v in vec_b.values()))
    if norm_a <= 0.0 or norm_b <= 0.0:
        return 0.0
    return max(0.0, min(1.0, dot / (norm_a * norm_b)))


def _jaccard_keys(vec_a: dict[str, float], vec_b: dict[str, float]) -> float:
    if not vec_a or not vec_b:
        return 0.0
    keys_a, keys_b = set(vec_a), set(vec_b)
    union = len(keys_a | keys_b)
    return (len(keys_a & keys_b) / union) if union else 0.0


def _pair_taste_score(prof_a: _MemberProfile, prof_b: _MemberProfile) -> int:
    artist_sim = _cosine_similarity(prof_a.artists, prof_b.artists)
    genre_sim = _cosine_similarity(prof_a.genres, prof_b.genres)
    track_sim = max(
        _cosine_similarity(prof_a.tracks, prof_b.tracks),
        _jaccard_keys(prof_a.tracks, prof_b.tracks),
    )
    raw = 0.50 * artist_sim + 0.30 * genre_sim + 0.20 * track_sim
    if prof_a.sparse and prof_b.sparse:
        base = 52 + int(round(raw * 24))
        return max(35, min(76, base))
    if raw <= 0.001:
        pair_hash = int(
            hashlib.sha256(
                f'{min(prof_a.user_id, prof_b.user_id)}:{max(prof_a.user_id, prof_b.user_id)}'.encode()
            ).hexdigest()[:4],
            16,
        )
        return 28 + (pair_hash % 17)
    curved = 0.36 + 0.63 * (raw ** 0.45)
    if prof_a.sparse or prof_b.sparse:
        curved = min(curved, 0.82)
    return max(18, min(99, int(round(curved * 100))))


def _score_candidate_entry(
    entry: dict[str, Any],
    profiles: list[_MemberProfile],
    group_genres: dict[str, float],
    rng: random.Random,
) -> tuple[str, float, list[int]]:
    file_path = entry['file']
    akey = entry['artist_key']
    direct_hits = [
        (p.user_id, p.tracks.get(file_path, 0.0))
        for p in profiles
        if p.tracks.get(file_path, 0.0) > 0.0
    ]
    artist_hits = [
        (p.user_id, p.artists.get(akey, 0.0))
        for p in profiles
        if akey and p.artists.get(akey, 0.0) > 0.0
    ]
    jitter = rng.random() * 0.35

    if len(direct_hits) >= 2:
        ranked = sorted(direct_hits, key=lambda x: x[1], reverse=True)
        score = len(ranked) * 7.0 + sum(v for _, v in ranked) + jitter
        return CATEGORY_OVERLAP, score, [uid for uid, _ in ranked]

    if len(artist_hits) >= 2:
        ranked = sorted(artist_hits, key=lambda x: x[1], reverse=True)
        direct_bonus = sum(v for _, v in direct_hits)
        score = len(ranked) * 5.0 + sum(v for _, v in ranked) * 0.7 + direct_bonus + jitter
        return CATEGORY_OVERLAP, score, [uid for uid, _ in ranked]

    known = direct_hits or artist_hits
    if len(known) == 1:
        owner_id, owner_val = known[0]
        bridge_bonus = 0.0
        for prof in profiles:
            if prof.user_id == owner_id:
                continue
            for genre in entry['genres']:
                if genre in prof.genres:
                    bridge_bonus += min(2.5, prof.genres[genre] * 0.35)
        score = 3.0 + owner_val + bridge_bonus + jitter
        return CATEGORY_BRIDGE, score, [owner_id]

    genre_pull: list[tuple[int, float]] = []
    for prof in profiles:
        g_score = sum(prof.genres.get(g, 0.0) for g in entry['genres'])
        if g_score > 0.0:
            genre_pull.append((prof.user_id, g_score))
    genre_pull.sort(key=lambda x: x[1], reverse=True)
    if genre_pull:
        attributed = [uid for uid, _ in genre_pull[:2]]
        shared_g = sum(group_genres.get(g, 0.0) for g in entry['genres'])
        return CATEGORY_DISCOVERY, 1.5 + shared_g * 0.25 + jitter, attributed

    fallback_uids = [p.user_id for p in profiles[:2]]
    if len(fallback_uids) > 1 and rng.random() < 0.5:
        fallback_uids = list(reversed(fallback_uids))
    return CATEGORY_DISCOVERY, 0.5 + jitter, fallback_uids[:1] or [profiles[0].user_id]


def _pick_from_pool(
    pool: list[dict[str, Any]],
    limit: int,
    chosen_files: set[str],
    artist_counts: dict[str, int],
    *,
    max_per_artist: int = MAX_TRACKS_PER_ARTIST,
) -> list[dict[str, Any]]:
    picked: list[dict[str, Any]] = []
    for item in pool:
        if len(picked) >= limit:
            break
        fpath = item['entry']['file']
        akey = item['entry']['artist_key']
        if fpath in chosen_files:
            continue
        if akey and artist_counts.get(akey, 0) >= max_per_artist:
            continue
        chosen_files.add(fpath)
        if akey:
            artist_counts[akey] = artist_counts.get(akey, 0) + 1
        picked.append(item)
    return picked


def _pick_round_robin_bridges(
    bridge_pool: list[dict[str, Any]],
    member_ids: list[int],
    limit: int,
    chosen_files: set[str],
    artist_counts: dict[str, int],
) -> list[dict[str, Any]]:
    buckets: dict[int, list[dict[str, Any]]] = {uid: [] for uid in member_ids}
    for item in bridge_pool:
        owner = item['user_ids'][0] if item['user_ids'] else member_ids[0]
        buckets.setdefault(owner, []).append(item)

    picked: list[dict[str, Any]] = []
    cursors = {uid: 0 for uid in buckets}
    active = True
    while len(picked) < limit and active:
        active = False
        for uid in member_ids:
            items = buckets.get(uid) or []
            idx = cursors.get(uid, 0)
            while idx < len(items):
                cand = items[idx]
                idx += 1
                fpath = cand['entry']['file']
                akey = cand['entry']['artist_key']
                if fpath in chosen_files:
                    continue
                if akey and artist_counts.get(akey, 0) >= MAX_TRACKS_PER_ARTIST:
                    continue
                chosen_files.add(fpath)
                if akey:
                    artist_counts[akey] = artist_counts.get(akey, 0) + 1
                picked.append(cand)
                active = True
                break
            cursors[uid] = idx
            if len(picked) >= limit:
                break
    return picked


def _interleave_curated(
    overlaps: list[dict[str, Any]],
    bridges: list[dict[str, Any]],
    discoveries: list[dict[str, Any]],
) -> list[dict[str, Any]]:
    ordered: list[dict[str, Any]] = []
    i_ov, i_br, i_di = 0, 0, 0
    while i_ov < len(overlaps) or i_br < len(bridges) or i_di < len(discoveries):
        if i_ov < len(overlaps):
            ordered.append(overlaps[i_ov])
            i_ov += 1
        if i_br < len(bridges):
            ordered.append(bridges[i_br])
            i_br += 1
        if i_ov < len(overlaps):
            ordered.append(overlaps[i_ov])
            i_ov += 1
        if i_di < len(discoveries):
            ordered.append(discoveries[i_di])
            i_di += 1
    return ordered


def _shared_highlights(
    profiles: list[_MemberProfile], index: _CatalogIndex
) -> tuple[list[str], list[str]]:
    genre_members: dict[str, int] = {}
    genre_weight: dict[str, float] = {}
    artist_members: dict[str, int] = {}
    artist_weight: dict[str, float] = {}

    for prof in profiles:
        for genre, val in prof.genres.items():
            genre_members[genre] = genre_members.get(genre, 0) + 1
            genre_weight[genre] = genre_weight.get(genre, 0.0) + val
        for akey, val in prof.artists.items():
            artist_members[akey] = artist_members.get(akey, 0) + 1
            artist_weight[akey] = artist_weight.get(akey, 0.0) + val

    top_genres = [
        g
        for g, _ in sorted(
            genre_weight.items(),
            key=lambda kv: (genre_members.get(kv[0], 0), kv[1]),
            reverse=True,
        )[:4]
    ]
    top_artist_keys = [
        a
        for a, _ in sorted(
            artist_weight.items(),
            key=lambda kv: (artist_members.get(kv[0], 0), kv[1]),
            reverse=True,
        )[:4]
    ]
    top_artists = [
        index.artist_display.get(a) or a.title() for a in top_artist_keys
    ]
    return top_genres, top_artists


def _build_taste_story(
    blend_name: str,
    profiles: list[_MemberProfile],
    index: _CatalogIndex,
    selected: list[dict[str, Any]],
    overlaps: list[dict[str, Any]],
) -> tuple[int, dict[str, Any]]:
    pair_scores: list[dict[str, Any]] = []
    for idx, prof_a in enumerate(profiles):
        for prof_b in profiles[idx + 1 :]:
            score = _pair_taste_score(prof_a, prof_b)
            pair_scores.append({
                'user_a': prof_a.user,
                'user_b': prof_b.user,
                'taste_match': score,
            })
    pair_scores.sort(key=lambda p: p['taste_match'], reverse=True)
    taste_match = (
        int(round(sum(p['taste_match'] for p in pair_scores) / len(pair_scores)))
        if pair_scores
        else 75
    )

    user_by_id = {p.user_id: p.user for p in profiles}
    best_item = overlaps[0] if overlaps else (selected[0] if selected else None)
    uniting_track: Optional[dict[str, Any]] = None
    if best_item is not None:
        ent = best_item['entry']
        uniting_track = {
            'file': ent['file'],
            'title': ent['title'],
            'artist': ent['artist'],
            'album': ent['album'],
            'category': best_item['category'],
            'user_ids': best_item['user_ids'],
            'users': [
                user_by_id[uid]
                for uid in best_item['user_ids']
                if uid in user_by_id
            ],
        }

    shared_genres, shared_artists = _shared_highlights(profiles, index)
    contributed_counts: dict[int, int] = {p.user_id: 0 for p in profiles}
    category_counts = {cat: 0 for cat in BLEND_CATEGORIES}
    for item in selected:
        cat = item['category']
        category_counts[cat] = category_counts.get(cat, 0) + 1
        for uid in item['user_ids']:
            if uid in contributed_counts:
                contributed_counts[uid] += 1

    member_flavors: list[dict[str, Any]] = []
    for prof in profiles:
        top_g = max(prof.genres.items(), key=lambda kv: kv[1])[0] if prof.genres else ''
        top_a_key = max(prof.artists.items(), key=lambda kv: kv[1])[0] if prof.artists else ''
        top_a = index.artist_display.get(top_a_key, top_a_key.title()) if top_a_key else ''
        member_flavors.append({
            'user': prof.user,
            'top_genre': top_g,
            'top_artist': top_a,
            'tracks_contributed': contributed_counts.get(prof.user_id, 0),
        })

    if taste_match >= 85:
        vibe = 'cosmic_wavelength'
    elif taste_match >= 68:
        vibe = 'kindred_rotation'
    elif taste_match >= 48:
        vibe = 'sweet_spot_contrast'
    else:
        vibe = 'opposites_attract'

    story = {
        'blend_name': blend_name,
        'taste_match': taste_match,
        'vibe': vibe,
        'uniting_track': uniting_track,
        'shared_genres': shared_genres,
        'shared_artists': shared_artists,
        'pair_scores': pair_scores,
        'member_flavors': member_flavors,
        'category_counts': category_counts,
        'refreshed_at': _now_iso(),
    }
    return taste_match, story


def curate_blend(
    blend_id: str,
    blend_name: str,
    members: list[dict[str, Any]],
    library_entries: list[dict[str, Any]],
    *,
    likes_by_user: Optional[dict[int, set[str]]] = None,
    playback_by_user: Optional[dict[int, list[dict[str, Any]]]] = None,
    discover_by_user: Optional[dict[int, list[dict[str, Any]]]] = None,
    owned_by_user: Optional[dict[int, set[str]]] = None,
    artist_genres: Optional[dict[str, str]] = None,
    target_count: int = DEFAULT_BLEND_TARGET_TRACKS,
    seed_override: str = '',
) -> dict[str, Any]:
    """Curate Overlap, Bridge, and Discovery tracks + Taste Match card."""

    seed_key = seed_override or f'{blend_id}:{today_utc_day()}'
    rng = _seeded_rng(seed_key)
    index = _build_catalog_index(library_entries, artist_genres)

    likes_map = likes_by_user or {}
    plays_map = playback_by_user or {}
    disc_map = discover_by_user or {}
    owned_map = owned_by_user or {}

    profiles = [
        _build_member_profile(
            member,
            index,
            liked_paths={_norm_path(p) for p in likes_map.get(int(member['id']), set())},
            playback_rows=plays_map.get(int(member['id']), []),
            discover_rows=disc_map.get(int(member['id']), []),
            owned_paths={_norm_path(p) for p in owned_map.get(int(member['id']), set())},
            seed_key=seed_key,
        )
        for member in members
    ]

    if not profiles or not index.entries:
        taste_match, story = _build_taste_story(
            blend_name, profiles, index, [], []
        )
        return {'taste_match': taste_match, 'story': story, 'tracks': []}

    group_genres: dict[str, float] = {}
    for prof in profiles:
        for genre, val in prof.genres.items():
            group_genres[genre] = group_genres.get(genre, 0.0) + val

    pools: dict[str, list[dict[str, Any]]] = {cat: [] for cat in BLEND_CATEGORIES}
    for entry in index.entries:
        cat, score, uids = _score_candidate_entry(entry, profiles, group_genres, rng)
        pools[cat].append({
            'entry': entry,
            'category': cat,
            'score': score,
            'user_ids': uids,
        })

    for cat in BLEND_CATEGORIES:
        pools[cat].sort(key=lambda item: item['score'], reverse=True)

    wanted = min(max(10, target_count), len(index.entries))
    ov_target = max(1, round(wanted * 0.40))
    br_target = max(1, round(wanted * 0.35))
    di_target = max(1, wanted - ov_target - br_target)

    chosen_files: set[str] = set()
    artist_counts: dict[str, int] = {}
    member_ids = [p.user_id for p in profiles]

    overlaps = _pick_from_pool(pools[CATEGORY_OVERLAP], ov_target, chosen_files, artist_counts)
    bridges = _pick_round_robin_bridges(
        pools[CATEGORY_BRIDGE], member_ids, br_target, chosen_files, artist_counts
    )
    discoveries = _pick_from_pool(
        pools[CATEGORY_DISCOVERY], di_target, chosen_files, artist_counts
    )

    deficit = wanted - (len(overlaps) + len(bridges) + len(discoveries))
    if deficit > 0:
        remainder = (
            pools[CATEGORY_OVERLAP]
            + pools[CATEGORY_BRIDGE]
            + pools[CATEGORY_DISCOVERY]
        )
        remainder.sort(key=lambda item: item['score'], reverse=True)
        extra = _pick_from_pool(
            remainder, deficit, chosen_files, artist_counts, max_per_artist=6
        )
        for item in extra:
            if item['category'] == CATEGORY_OVERLAP:
                overlaps.append(item)
            elif item['category'] == CATEGORY_BRIDGE:
                bridges.append(item)
            else:
                discoveries.append(item)

    selected = _interleave_curated(overlaps, bridges, discoveries)
    taste_match, story = _build_taste_story(
        blend_name, profiles, index, selected, overlaps
    )

    tracks_out = [
        {
            'position': idx,
            'filename': item['entry']['file'],
            'title': item['entry']['title'],
            'artist': item['entry']['artist'],
            'album': item['entry']['album'],
            'genre': item['entry']['genre'],
            'duration': item['entry']['duration'],
            'category': item['category'],
            'user_ids': item['user_ids'],
        }
        for idx, item in enumerate(selected)
    ]
    return {
        'taste_match': taste_match,
        'story': story,
        'tracks': tracks_out,
    }


def _unique_blend_name(
    raw_title: str,
    fallback_names: list[str],
    taken_casefolded: set[str],
) -> str:
    base_raw = ' '.join(str(raw_title or '').split()).strip()
    if not base_raw:
        base_raw = ' + '.join(fallback_names[:3])
        if len(fallback_names) > 3:
            base_raw = f'{base_raw} +{len(fallback_names) - 3}'
    safe = m3u.sanitize_playlist_name(base_raw[:MAX_BLEND_NAME_LENGTH]).strip()
    if not safe or safe.casefold() in {'downtify liked songs', 'kord liked songs'}:
        safe = 'Kord Blend'
    if safe.casefold() not in taken_casefolded:
        return safe
    idx = 1
    while True:
        suffix = ' (Blend)' if idx == 1 else f' (Blend {idx})'
        trimmed = safe[: max(1, MAX_BLEND_NAME_LENGTH - len(suffix))].rstrip()
        cand = m3u.sanitize_playlist_name(f'{trimmed}{suffix}').strip()
        if cand and cand.casefold() not in taken_casefolded:
            return cand
        idx += 1


class BlendStore:
    """Persistent store for active Duo & Group Blends (2-10 participants)."""

    def __init__(self, db_path: Path) -> None:
        self._path = str(db_path)
        self._lock = threading.RLock()
        self._init_db()

    def _connect(self) -> sqlite3.Connection:
        return connect_sqlite(self._path, row_factory=True)

    def _init_db(self) -> None:
        with self._connect() as conn:
            conn.execute("""
                CREATE TABLE IF NOT EXISTS blends (
                    id TEXT PRIMARY KEY,
                    name TEXT NOT NULL,
                    created_by INTEGER NOT NULL,
                    taste_match INTEGER NOT NULL DEFAULT 0,
                    story_json TEXT NOT NULL DEFAULT '{}',
                    last_refreshed_day TEXT NOT NULL DEFAULT '',
                    created_at TEXT NOT NULL,
                    updated_at TEXT NOT NULL
                )
            """)
            conn.execute("""
                CREATE TABLE IF NOT EXISTS blend_members (
                    blend_id TEXT NOT NULL,
                    user_id INTEGER NOT NULL,
                    joined_at TEXT NOT NULL,
                    PRIMARY KEY (blend_id, user_id)
                )
            """)
            conn.execute("""
                CREATE INDEX IF NOT EXISTS idx_blend_members_user
                ON blend_members(user_id, blend_id)
            """)
            conn.execute("""
                CREATE TABLE IF NOT EXISTS blend_tracks (
                    blend_id TEXT NOT NULL,
                    position INTEGER NOT NULL,
                    filename TEXT NOT NULL,
                    title TEXT NOT NULL DEFAULT '',
                    artist TEXT NOT NULL DEFAULT '',
                    album TEXT NOT NULL DEFAULT '',
                    genre TEXT NOT NULL DEFAULT '',
                    duration REAL NOT NULL DEFAULT 0,
                    category TEXT NOT NULL DEFAULT 'overlap',
                    user_ids_json TEXT NOT NULL DEFAULT '[]',
                    PRIMARY KEY (blend_id, position)
                )
            """)
            conn.execute("""
                CREATE TABLE IF NOT EXISTS blend_invite_links (
                    token TEXT PRIMARY KEY,
                    creator_id INTEGER NOT NULL,
                    blend_id TEXT NOT NULL DEFAULT '',
                    title TEXT NOT NULL DEFAULT '',
                    created_at TEXT NOT NULL,
                    expires_at TEXT NOT NULL
                )
            """)

    @staticmethod
    def _load_blend_members_conn(
        conn: sqlite3.Connection, blend_id: str
    ) -> list[dict[str, Any]]:
        rows = conn.execute(
            """SELECT u.id, u.username, u.display_name, u.prefs_json,
                      u.avatar_ext, u.avatar_url, u.avatar_updated_at,
                      bm.joined_at
               FROM blend_members bm
               JOIN users u ON u.id = bm.user_id
               WHERE bm.blend_id = ?
               ORDER BY bm.joined_at ASC, u.id ASC""",
            (blend_id,),
        ).fetchall()
        members: list[dict[str, Any]] = []
        for row in rows:
            prefs = _parse_user_prefs(str(row['prefs_json'] or '{}'))
            summary = _user_summary_from_row(row)
            summary['joined_at'] = str(row['joined_at'] or '')
            summary['auto_add_library'] = bool(prefs.get('blend_auto_add_library', True))
            summary['share_listening'] = bool(
                prefs.get('blend_share_listening_activity', True)
            )
            members.append(summary)
        return members

    def _hydrate_conn(
        self,
        conn: sqlite3.Connection,
        row: sqlite3.Row,
        *,
        include_tracks: bool = True,
    ) -> dict[str, Any]:
        blend_id = str(row['id'])
        members = self._load_blend_members_conn(conn, blend_id)
        member_by_id = {int(m['id']): m for m in members}
        public_members = [
            {
                k: v
                for k, v in m.items()
                if k not in {'auto_add_library', 'share_listening'}
            }
            for m in members
        ]
        public_by_id = {int(m['id']): m for m in public_members}

        try:
            story = json.loads(str(row['story_json'] or '{}'))
            if not isinstance(story, dict):
                story = {}
        except ValueError:
            story = {}

        track_rows = conn.execute(
            """SELECT position, filename, title, artist, album, genre,
                      duration, category, user_ids_json
               FROM blend_tracks
               WHERE blend_id = ?
               ORDER BY position ASC""",
            (blend_id,),
        ).fetchall()

        files: list[str] = []
        tracks: list[dict[str, Any]] = []
        attributions: dict[str, dict[str, Any]] = {}
        for tr in track_rows:
            fname = _norm_path(tr['filename'])
            if not fname:
                continue
            files.append(fname)
            try:
                raw_uids = json.loads(str(tr['user_ids_json'] or '[]'))
                uids = [int(u) for u in raw_uids if int(u) in public_by_id]
            except (TypeError, ValueError):
                uids = []
            if not uids and public_members:
                uids = [int(public_members[0]['id'])]
            users = [public_by_id[u] for u in uids if u in public_by_id]
            cat = str(tr['category'] or CATEGORY_OVERLAP)
            attributions[fname] = {
                'category': cat,
                'user_ids': uids,
                'users': users,
            }
            if include_tracks:
                tracks.append({
                    'position': int(tr['position']),
                    'file': fname,
                    'title': str(tr['title'] or ''),
                    'artist': str(tr['artist'] or ''),
                    'album': str(tr['album'] or ''),
                    'genre': str(tr['genre'] or ''),
                    'duration': float(tr['duration'] or 0.0),
                    'category': cat,
                    'user_ids': uids,
                    'users': users,
                })

        return {
            'id': blend_id,
            'name': str(row['name']),
            'playlist_name': str(row['name']),
            'created_by': int(row['created_by'] or 0),
            'taste_match': int(row['taste_match'] or 0),
            'member_count': len(public_members),
            'max_members': MAX_BLEND_MEMBERS,
            'can_invite_more': len(public_members) < MAX_BLEND_MEMBERS,
            'members': public_members,
            '_member_prefs': member_by_id,
            'track_count': len(files),
            'files': files,
            'tracks': tracks if include_tracks else [],
            'attributions': attributions,
            'uniting_track': story.get('uniting_track'),
            'story': story,
            'last_refreshed_day': str(row['last_refreshed_day'] or ''),
            'created_at': str(row['created_at'] or ''),
            'updated_at': str(row['updated_at'] or ''),
        }

    @staticmethod
    def _strip_internal(blend: dict[str, Any]) -> dict[str, Any]:
        return {k: v for k, v in blend.items() if not k.startswith('_')}

    def get(self, blend_id: str) -> Optional[dict[str, Any]]:
        clean = str(blend_id or '').strip()
        if not clean:
            return None
        with self._connect() as conn:
            row = conn.execute(
                'SELECT * FROM blends WHERE id = ?', (clean,)
            ).fetchone()
            if row is None:
                return None
            return self._strip_internal(self._hydrate_conn(conn, row))

    def get_for_user(
        self, blend_id: str, user_id: int
    ) -> Optional[dict[str, Any]]:
        clean = str(blend_id or '').strip()
        uid = int(user_id)
        if not clean or uid <= 0:
            return None
        with self._connect() as conn:
            member = conn.execute(
                'SELECT 1 FROM blend_members WHERE blend_id = ? AND user_id = ?',
                (clean, uid),
            ).fetchone()
            if member is None:
                return None
            row = conn.execute(
                'SELECT * FROM blends WHERE id = ?', (clean,)
            ).fetchone()
            if row is None:
                return None
            return self._strip_internal(self._hydrate_conn(conn, row))

    def list_for_user(
        self, user_id: int, *, only_auto_library: bool = False
    ) -> list[dict[str, Any]]:
        uid = int(user_id)
        if uid <= 0:
            return []
        with self._connect() as conn:
            rows = conn.execute(
                """SELECT b.*
                   FROM blends b
                   JOIN blend_members bm ON bm.blend_id = b.id
                   WHERE bm.user_id = ?
                   ORDER BY b.updated_at DESC, b.name COLLATE NOCASE ASC""",
                (uid,),
            ).fetchall()
            out: list[dict[str, Any]] = []
            for row in rows:
                hydrated = self._hydrate_conn(conn, row, include_tracks=False)
                if len(hydrated['members']) < MIN_BLEND_MEMBERS:
                    continue
                if only_auto_library:
                    me_pref = hydrated['_member_prefs'].get(uid) or {}
                    if not me_pref.get('auto_add_library', True):
                        continue
                out.append(self._strip_internal(hydrated))
            return out

    def is_blend_name(self, playlist_name: str) -> bool:
        wanted = str(playlist_name or '').strip()
        if not wanted:
            return False
        wanted_safe = m3u.sanitize_playlist_name(wanted).strip()
        with self._connect() as conn:
            row = conn.execute(
                'SELECT 1 FROM blends WHERE lower(name) IN (lower(?), lower(?)) LIMIT 1',
                (wanted, wanted_safe or wanted),
            ).fetchone()
            return row is not None

    def find_by_playlist_name(
        self, playlist_name: str, user_id: int
    ) -> Optional[dict[str, Any]]:
        wanted = str(playlist_name or '').strip()
        if not wanted or int(user_id) <= 0:
            return None
        wanted_key = wanted.casefold()
        wanted_safe = m3u.sanitize_playlist_name(wanted).strip().casefold()
        for blend in self.list_for_user(int(user_id), only_auto_library=False):
            bname = str(blend['name'] or '').strip()
            if (
                bname.casefold() == wanted_key
                or m3u.sanitize_playlist_name(bname).strip().casefold()
                == wanted_safe
            ):
                return blend
        return None

    def load_curation_members(self, blend_id: str) -> list[dict[str, Any]]:
        clean = str(blend_id or '').strip()
        if not clean:
            return []
        with self._connect() as conn:
            return self._load_blend_members_conn(conn, clean)

    def validate_invite_target(
        self, blend_id: str, sender_id: int, recipient_id: int
    ) -> dict[str, Any]:
        clean = str(blend_id or '').strip()
        with self._connect() as conn:
            row = conn.execute(
                'SELECT * FROM blends WHERE id = ?', (clean,)
            ).fetchone()
            if row is None:
                raise BlendError('Blend not found', 404)
            members = self._load_blend_members_conn(conn, clean)
            member_ids = {int(m['id']) for m in members}
            if int(sender_id) not in member_ids:
                raise BlendError('Only Blend members can invite others', 403)
            if int(recipient_id) in member_ids:
                raise BlendError('This user is already in the Blend', 409)
            if len(member_ids) >= MAX_BLEND_MEMBERS:
                raise BlendError(
                    f'A Blend can have at most {MAX_BLEND_MEMBERS} participants',
                    409,
                )
            return self._strip_internal(
                self._hydrate_conn(conn, row, include_tracks=False)
            )

    def create_or_join_from_invite(
        self,
        invite: dict[str, Any],
        *,
        taken_playlist_names: Optional[set[str]] = None,
    ) -> dict[str, Any]:
        sender_id = int((invite.get('sender') or {}).get('id') or 0)
        recipient_id = int((invite.get('recipient') or {}).get('id') or 0)
        invite_id = int(invite.get('id') or 0)
        existing_id = str(invite.get('blend_id') or '').strip()
        stamp = _now_iso()

        with self._lock, self._connect() as conn:
            if existing_id:
                row = conn.execute(
                    'SELECT * FROM blends WHERE id = ?', (existing_id,)
                ).fetchone()
                if row is not None:
                    members = self._load_blend_members_conn(conn, existing_id)
                    member_ids = {int(m['id']) for m in members}
                    if (
                        recipient_id not in member_ids
                        and len(member_ids) >= MAX_BLEND_MEMBERS
                    ):
                        raise BlendError(
                            f'This Blend already has {MAX_BLEND_MEMBERS} participants',
                            409,
                        )
                    conn.execute(
                        """INSERT INTO blend_members (blend_id, user_id, joined_at)
                           VALUES (?, ?, ?)
                           ON CONFLICT(blend_id, user_id) DO NOTHING""",
                        (existing_id, recipient_id, stamp),
                    )
                    conn.execute(
                        'UPDATE blends SET updated_at = ? WHERE id = ?',
                        (stamp, existing_id),
                    )
                    refreshed = conn.execute(
                        'SELECT * FROM blends WHERE id = ?', (existing_id,)
                    ).fetchone()
                    assert refreshed is not None
                    return self._strip_internal(
                        self._hydrate_conn(conn, refreshed)
                    )

            taken = {
                str(r['name'] or '').strip().casefold()
                for r in conn.execute('SELECT name FROM blends').fetchall()
            }
            if taken_playlist_names:
                taken |= {n.strip().casefold() for n in taken_playlist_names}

            fallback_names = [
                _member_label(invite.get('sender') or {}),
                _member_label(invite.get('recipient') or {}),
            ]
            blend_name = _unique_blend_name(
                str(invite.get('title') or ''),
                fallback_names,
                taken,
            )
            blend_id = f'blend_{secrets.token_urlsafe(9)}'
            conn.execute(
                """INSERT INTO blends
                   (id, name, created_by, taste_match, story_json,
                    last_refreshed_day, created_at, updated_at)
                   VALUES (?, ?, ?, 0, '{}', '', ?, ?)""",
                (blend_id, blend_name, sender_id, stamp, stamp),
            )
            for uid in (sender_id, recipient_id):
                if uid > 0:
                    conn.execute(
                        """INSERT INTO blend_members (blend_id, user_id, joined_at)
                           VALUES (?, ?, ?)
                           ON CONFLICT(blend_id, user_id) DO NOTHING""",
                        (blend_id, uid, stamp),
                    )
            if invite_id > 0:
                conn.execute(
                    'UPDATE user_invites SET blend_id = ? WHERE id = ?',
                    (blend_id, invite_id),
                )
            created_row = conn.execute(
                'SELECT * FROM blends WHERE id = ?', (blend_id,)
            ).fetchone()
            assert created_row is not None
            return self._strip_internal(self._hydrate_conn(conn, created_row))

    def append_tracks(
        self, blend_id: str, tracks: list[dict[str, Any]]
    ) -> Optional[dict[str, Any]]:
        """Append freshly downloaded external tracks to a Blend and sync story counts."""

        clean = str(blend_id or '').strip()
        if not clean or not tracks:
            return self.get(clean) if clean else None
        with self._lock, self._connect() as conn:
            row = conn.execute(
                'SELECT * FROM blends WHERE id = ?', (clean,)
            ).fetchone()
            if row is None:
                return None
            existing = {
                str(r['filename'])
                for r in conn.execute(
                    'SELECT filename FROM blend_tracks WHERE blend_id = ?',
                    (clean,),
                ).fetchall()
            }
            top = conn.execute(
                'SELECT COALESCE(MAX(position), -1) AS p '
                'FROM blend_tracks WHERE blend_id = ?',
                (clean,),
            ).fetchone()
            pos = int(top['p']) + 1
            added_rows: list[dict[str, Any]] = []
            for tr in tracks:
                fname = _norm_path(tr.get('filename'))
                if not fname or fname in existing:
                    continue
                existing.add(fname)
                uids = [int(u) for u in (tr.get('user_ids') or [])]
                cat = str(tr.get('category') or CATEGORY_DISCOVERY)
                title = str(tr.get('title') or '')
                artist = str(tr.get('artist') or '')
                album = str(tr.get('album') or '')
                genre = str(tr.get('genre') or '')
                duration = float(tr.get('duration') or 0.0)
                conn.execute(
                    """INSERT INTO blend_tracks
                       (blend_id, position, filename, title, artist, album,
                        genre, duration, category, user_ids_json)
                       VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)""",
                    (
                        clean,
                        pos,
                        fname,
                        title,
                        artist,
                        album,
                        genre,
                        duration,
                        cat,
                        json.dumps(uids),
                    ),
                )
                added_rows.append({
                    'file': fname,
                    'title': title,
                    'artist': artist,
                    'album': album,
                    'category': cat,
                    'user_ids': uids,
                })
                pos += 1

            if added_rows:
                try:
                    story = json.loads(str(row['story_json'] or '{}'))
                    if not isinstance(story, dict):
                        story = {}
                except ValueError:
                    story = {}
                counts = dict(story.get('category_counts') or {})
                contrib_delta: dict[int, int] = {}
                for item in added_rows:
                    c = str(item['category'])
                    counts[c] = int(counts.get(c) or 0) + 1
                    for u in item['user_ids']:
                        contrib_delta[int(u)] = contrib_delta.get(int(u), 0) + 1
                story['category_counts'] = counts
                if isinstance(story.get('member_flavors'), list):
                    updated_flavors = []
                    for fl in story['member_flavors']:
                        if isinstance(fl, dict) and isinstance(fl.get('user'), dict):
                            f_uid = int(fl['user'].get('id') or 0)
                            extra = contrib_delta.get(f_uid, 0)
                            updated_flavors.append({
                                **fl,
                                'tracks_contributed': int(
                                    fl.get('tracks_contributed') or 0
                                ) + extra,
                            })
                        else:
                            updated_flavors.append(fl)
                    story['member_flavors'] = updated_flavors
                if not story.get('uniting_track') and added_rows:
                    first = added_rows[0]
                    members = self._load_blend_members_conn(conn, clean)
                    by_uid = {
                        int(m['id']): {
                            k: v
                            for k, v in m.items()
                            if k not in {'auto_add_library', 'share_listening'}
                        }
                        for m in members
                    }
                    story['uniting_track'] = {
                        'file': first['file'],
                        'title': first['title'],
                        'artist': first['artist'],
                        'album': first['album'],
                        'category': first['category'],
                        'users': [
                            by_uid[u]
                            for u in first['user_ids']
                            if u in by_uid
                        ],
                    }
                conn.execute(
                    'UPDATE blends SET story_json = ?, updated_at = ? WHERE id = ?',
                    (json.dumps(story), _now_iso(), clean),
                )
            else:
                conn.execute(
                    'UPDATE blends SET updated_at = ? WHERE id = ?',
                    (_now_iso(), clean),
                )
            updated = conn.execute(
                'SELECT * FROM blends WHERE id = ?', (clean,)
            ).fetchone()
            return (
                self._strip_internal(self._hydrate_conn(conn, updated))
                if updated is not None
                else None
            )

    def save_curation(
        self,
        blend_id: str,
        curated: dict[str, Any],
        *,
        refreshed_day: str,
    ) -> Optional[dict[str, Any]]:
        clean = str(blend_id or '').strip()
        if not clean:
            return None
        stamp = _now_iso()
        taste_match = int(curated.get('taste_match') or 0)
        story_json = json.dumps(curated.get('story') or {})
        tracks = list(curated.get('tracks') or [])

        with self._lock, self._connect() as conn:
            row = conn.execute(
                'SELECT * FROM blends WHERE id = ?', (clean,)
            ).fetchone()
            if row is None:
                return None
            conn.execute(
                'DELETE FROM blend_tracks WHERE blend_id = ?', (clean,)
            )
            for idx, tr in enumerate(tracks):
                conn.execute(
                    """INSERT INTO blend_tracks
                       (blend_id, position, filename, title, artist, album,
                        genre, duration, category, user_ids_json)
                       VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)""",
                    (
                        clean,
                        idx,
                        _norm_path(tr.get('filename')),
                        str(tr.get('title') or ''),
                        str(tr.get('artist') or ''),
                        str(tr.get('album') or ''),
                        str(tr.get('genre') or ''),
                        float(tr.get('duration') or 0.0),
                        str(tr.get('category') or CATEGORY_OVERLAP),
                        json.dumps([int(u) for u in (tr.get('user_ids') or [])]),
                    ),
                )
            conn.execute(
                """UPDATE blends
                   SET taste_match = ?, story_json = ?,
                       last_refreshed_day = ?, updated_at = ?
                   WHERE id = ?""",
                (taste_match, story_json, refreshed_day, stamp, clean),
            )
            updated = conn.execute(
                'SELECT * FROM blends WHERE id = ?', (clean,)
            ).fetchone()
            return (
                self._strip_internal(self._hydrate_conn(conn, updated))
                if updated is not None
                else None
            )

    def rename(
        self,
        blend_id: str,
        user_id: int,
        new_name: str,
        *,
        taken_playlist_names: Optional[set[str]] = None,
    ) -> dict[str, Any]:
        clean_id = str(blend_id or '').strip()
        uid = int(user_id)
        raw_name = ' '.join(str(new_name or '').split()).strip()
        if not raw_name:
            raise BlendError('Enter a Blend name', 400)
        safe = m3u.sanitize_playlist_name(raw_name[:MAX_BLEND_NAME_LENGTH]).strip()
        if not safe:
            raise BlendError('Enter a valid Blend name', 400)
        if safe.casefold() == 'downtify liked songs':
            raise BlendError('That name is reserved for liked songs', 409)

        stamp = _now_iso()
        with self._lock, self._connect() as conn:
            row = conn.execute(
                'SELECT * FROM blends WHERE id = ?', (clean_id,)
            ).fetchone()
            if row is None:
                raise BlendError('Blend not found', 404)
            member = conn.execute(
                'SELECT 1 FROM blend_members WHERE blend_id = ? AND user_id = ?',
                (clean_id, uid),
            ).fetchone()
            if member is None:
                raise BlendError('Blend not found', 404)

            old_name = str(row['name'] or '')
            conflict = conn.execute(
                'SELECT id FROM blends WHERE lower(name) = lower(?) AND id != ?',
                (safe, clean_id),
            ).fetchone()
            if conflict is not None:
                raise BlendError(f'A Blend named {safe!r} already exists', 409)
            if (
                taken_playlist_names
                and safe.casefold() != old_name.casefold()
                and safe.casefold() in {n.casefold() for n in taken_playlist_names}
            ):
                raise BlendError(
                    f'A playlist named {safe!r} already exists', 409
                )

            try:
                story = json.loads(str(row['story_json'] or '{}'))
                if isinstance(story, dict):
                    story['blend_name'] = safe
                else:
                    story = {'blend_name': safe}
            except ValueError:
                story = {'blend_name': safe}

            conn.execute(
                'UPDATE blends SET name = ?, story_json = ?, updated_at = ? '
                'WHERE id = ?',
                (safe, json.dumps(story), stamp, clean_id),
            )
            conn.execute(
                'UPDATE user_invites SET title = ? WHERE blend_id = ? AND status = ?',
                (safe, clean_id, 'pending'),
            )
            updated = conn.execute(
                'SELECT * FROM blends WHERE id = ?', (clean_id,)
            ).fetchone()
            assert updated is not None
            result = self._strip_internal(self._hydrate_conn(conn, updated))
            result['previous_name'] = old_name
            return result

    def leave(self, blend_id: str, user_id: int) -> dict[str, Any]:
        clean_id = str(blend_id or '').strip()
        uid = int(user_id)
        stamp = _now_iso()
        with self._lock, self._connect() as conn:
            row = conn.execute(
                'SELECT * FROM blends WHERE id = ?', (clean_id,)
            ).fetchone()
            if row is None:
                raise BlendError('Blend not found', 404)
            member = conn.execute(
                'SELECT 1 FROM blend_members WHERE blend_id = ? AND user_id = ?',
                (clean_id, uid),
            ).fetchone()
            if member is None:
                raise BlendError('Blend not found', 404)

            blend_name = str(row['name'] or '')
            conn.execute(
                'DELETE FROM blend_members WHERE blend_id = ? AND user_id = ?',
                (clean_id, uid),
            )
            rem_rows = conn.execute(
                'SELECT user_id FROM blend_members WHERE blend_id = ? '
                'ORDER BY joined_at ASC',
                (clean_id,),
            ).fetchall()
            remaining_ids = [int(r['user_id']) for r in rem_rows]
            if len(remaining_ids) < MIN_BLEND_MEMBERS:
                conn.execute(
                    'DELETE FROM blend_tracks WHERE blend_id = ?', (clean_id,)
                )
                conn.execute(
                    'DELETE FROM blend_members WHERE blend_id = ?', (clean_id,)
                )
                conn.execute('DELETE FROM blends WHERE id = ?', (clean_id,))
                conn.execute(
                    'DELETE FROM blend_invite_links WHERE blend_id = ?',
                    (clean_id,),
                )
                conn.execute(
                    "UPDATE user_invites SET status = 'cancelled' "
                    "WHERE blend_id = ? AND status = 'pending'",
                    (clean_id,),
                )
                return {
                    'id': clean_id,
                    'name': blend_name,
                    'left': True,
                    'deleted': True,
                    'remaining_member_ids': remaining_ids,
                }
            conn.execute(
                'UPDATE blends SET updated_at = ? WHERE id = ?',
                (stamp, clean_id),
            )
            return {
                'id': clean_id,
                'name': blend_name,
                'left': True,
                'deleted': False,
                'remaining_member_ids': remaining_ids,
            }

    def remove_user(self, user_id: int) -> list[dict[str, Any]]:
        uid = int(user_id)
        with self._connect() as conn:
            conn.execute(
                'DELETE FROM blend_invite_links WHERE creator_id = ?', (uid,)
            )
            rows = conn.execute(
                'SELECT blend_id FROM blend_members WHERE user_id = ?',
                (uid,),
            ).fetchall()
        results: list[dict[str, Any]] = []
        for row in rows:
            try:
                results.append(self.leave(str(row['blend_id']), uid))
            except BlendError:
                continue
        return results

    def create_invite_link(
        self,
        creator_id: int,
        *,
        blend_id: str = '',
        title: str = '',
    ) -> dict[str, Any]:
        """Create a 7-day shareable Blend join link token."""

        uid = int(creator_id)
        clean_blend = str(blend_id or '').strip()[:64]
        clean_title = ' '.join(str(title or '').split())[:MAX_BLEND_NAME_LENGTH]
        now_dt = datetime.now(timezone.utc)
        created_at = now_dt.isoformat()
        expires_at = (now_dt + timedelta(days=INVITE_LINK_TTL_DAYS)).isoformat()

        with self._lock, self._connect() as conn:
            creator = conn.execute(
                """SELECT id, username, display_name,
                          avatar_ext, avatar_url, avatar_updated_at
                   FROM users WHERE id = ?""",
                (uid,),
            ).fetchone()
            if creator is None:
                raise BlendError('Account not found', 404)

            if clean_blend:
                brow = conn.execute(
                    'SELECT name FROM blends WHERE id = ?', (clean_blend,)
                ).fetchone()
                if brow is None:
                    raise BlendError('Blend not found', 404)
                members = self._load_blend_members_conn(conn, clean_blend)
                member_ids = {int(m['id']) for m in members}
                if uid not in member_ids:
                    raise BlendError(
                        'Only Blend members can share an invite link', 403
                    )
                if len(member_ids) >= MAX_BLEND_MEMBERS:
                    raise BlendError(
                        f'A Blend can have at most {MAX_BLEND_MEMBERS} participants',
                        409,
                    )
                if not clean_title:
                    clean_title = str(brow['name'] or '')[:MAX_BLEND_NAME_LENGTH]

            token = f'blj_{secrets.token_urlsafe(14)}'
            conn.execute(
                """INSERT INTO blend_invite_links
                   (token, creator_id, blend_id, title, created_at, expires_at)
                   VALUES (?, ?, ?, ?, ?, ?)""",
                (token, uid, clean_blend, clean_title, created_at, expires_at),
            )
            return {
                'token': token,
                'blend_id': clean_blend,
                'title': clean_title,
                'creator': _user_summary_from_row(creator),
                'created_at': created_at,
                'expires_at': expires_at,
                'join_path': f'/?blend_join={token}',
            }

    def accept_invite_link(
        self,
        raw_token: str,
        user_id: int,
        *,
        taken_playlist_names: Optional[set[str]] = None,
    ) -> dict[str, Any]:
        """Join (or initialize) a Duo/Group Blend using a shareable link token."""

        token = extract_invite_token(raw_token)
        uid = int(user_id)
        if not token:
            raise BlendError('Enter a valid Blend invite link or code', 400)
        now_iso = _now_iso()

        with self._lock, self._connect() as conn:
            link = conn.execute(
                'SELECT * FROM blend_invite_links WHERE token = ?', (token,)
            ).fetchone()
            if link is None:
                raise BlendError('Invite link not found or expired', 404)
            if str(link['expires_at'] or '') < now_iso:
                raise BlendError('This Blend invite link has expired', 410)

            creator_id = int(link['creator_id'] or 0)
            existing_id = str(link['blend_id'] or '').strip()

            joiner = conn.execute(
                'SELECT id, username, display_name FROM users WHERE id = ?',
                (uid,),
            ).fetchone()
            creator = conn.execute(
                'SELECT id, username, display_name FROM users WHERE id = ?',
                (creator_id,),
            ).fetchone()
            if joiner is None or creator is None:
                raise BlendError('Account not found', 404)

            if existing_id:
                brow = conn.execute(
                    'SELECT * FROM blends WHERE id = ?', (existing_id,)
                ).fetchone()
                if brow is not None:
                    members = self._load_blend_members_conn(conn, existing_id)
                    member_ids = {int(m['id']) for m in members}
                    if uid not in member_ids and len(member_ids) >= MAX_BLEND_MEMBERS:
                        raise BlendError(
                            f'This Blend already has {MAX_BLEND_MEMBERS} participants',
                            409,
                        )
                    conn.execute(
                        """INSERT INTO blend_members (blend_id, user_id, joined_at)
                           VALUES (?, ?, ?)
                           ON CONFLICT(blend_id, user_id) DO NOTHING""",
                        (existing_id, uid, now_iso),
                    )
                    conn.execute(
                        'UPDATE blends SET updated_at = ? WHERE id = ?',
                        (now_iso, existing_id),
                    )
                    refreshed = conn.execute(
                        'SELECT * FROM blends WHERE id = ?', (existing_id,)
                    ).fetchone()
                    assert refreshed is not None
                    return self._strip_internal(
                        self._hydrate_conn(conn, refreshed)
                    )

            if uid == creator_id:
                raise BlendError(
                    'Share this invite link with another listener to start your Blend',
                    400,
                )

            taken = {
                str(r['name'] or '').strip().casefold()
                for r in conn.execute('SELECT name FROM blends').fetchall()
            }
            if taken_playlist_names:
                taken |= {n.strip().casefold() for n in taken_playlist_names}

            fallback_names = [
                str(creator['display_name'] or creator['username'] or ''),
                str(joiner['display_name'] or joiner['username'] or ''),
            ]
            blend_name = _unique_blend_name(
                str(link['title'] or ''),
                fallback_names,
                taken,
            )
            blend_id = f'blend_{secrets.token_urlsafe(9)}'
            conn.execute(
                """INSERT INTO blends
                   (id, name, created_by, taste_match, story_json,
                    last_refreshed_day, created_at, updated_at)
                   VALUES (?, ?, ?, 0, '{}', '', ?, ?)""",
                (blend_id, blend_name, creator_id, now_iso, now_iso),
            )
            for member_uid in (creator_id, uid):
                conn.execute(
                    """INSERT INTO blend_members (blend_id, user_id, joined_at)
                       VALUES (?, ?, ?)
                       ON CONFLICT(blend_id, user_id) DO NOTHING""",
                    (blend_id, member_uid, now_iso),
                )
            conn.execute(
                'UPDATE blend_invite_links SET blend_id = ? WHERE token = ?',
                (blend_id, token),
            )
            created_row = conn.execute(
                'SELECT * FROM blends WHERE id = ?', (blend_id,)
            ).fetchone()
            assert created_row is not None
            return self._strip_internal(self._hydrate_conn(conn, created_row))

    def stale_blend_ids(self, today_day: str) -> list[str]:
        with self._connect() as conn:
            rows = conn.execute(
                """SELECT b.id
                   FROM blends b
                   JOIN blend_members bm ON bm.blend_id = b.id
                   WHERE b.last_refreshed_day != ?
                   GROUP BY b.id
                   HAVING COUNT(bm.user_id) >= ?""",
                (today_day, MIN_BLEND_MEMBERS),
            ).fetchall()
        return [str(r['id']) for r in rows]
