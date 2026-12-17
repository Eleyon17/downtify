"""Everything the Now Playing "flip" tile shows about an artist, in one call.

The tile on the back of the Now Playing cover art shows the playing
artist's biography, popular songs and popular albums. Each already has its
own YouTube Music route (``/api/artists/info``, ``/api/artists/top_songs``,
``/api/artists/top_albums``) - but those all take a channel id, while the
player only knows the artist's *name*. :func:`artist_overview` resolves the
name once and fetches the three in parallel.

The bio comes from the artist's YouTube Music page (its "About" text). When
that page has none, the saved profile bio (Apple Music / Deezer, see
:mod:`downtify.artist_profile`) is used instead, so the tile isn't blank for
artists the Artist page already knows.

Results are kept in memory for :data:`CACHE_TTL_SECONDS`: flipping back and
forth, or skipping between songs by the same artist, must not cost three
YouTube Music round-trips every time.
"""

from __future__ import annotations

import re
import threading
import time
from concurrent.futures import ThreadPoolExecutor
from pathlib import Path
from typing import Any, Callable, Optional
from urllib.parse import quote

from loguru import logger

from downtify import artist_profile, providers

def _normalize_title(text: str) -> str:
    if not text:
        return ''
    s = text.strip().lower()
    s = re.sub(
        r'\s*[\(\[][^\)\]]*(edition|deluxe|version|bonus|remaster|anniversary|revisited|expanded|explicit|single|ep)[^\)\]]*[\)\]]',
        ' ',
        s,
        flags=re.IGNORECASE,
    )
    s = re.sub(
        r'\b(deluxe|edition|version|remastered|remaster|anniversary|revisited|expanded|explicit|single|ep)\b',
        ' ',
        s,
        flags=re.IGNORECASE,
    )
    return ' '.join(re.sub(r'[^\w\s]', '', s).split())

#: How long one artist's overview is served from memory.
CACHE_TTL_SECONDS = 6 * 60 * 60
#: Artists kept in memory at most (oldest dropped first).
CACHE_MAX_ENTRIES = 256
#: Popular songs / albums returned at most.
TOP_SONGS_LIMIT = 10
TOP_ALBUMS_LIMIT = 10

BIO_SOURCE_YOUTUBE = 'youtubemusic'
BIO_SOURCE_PROFILE = 'profile'

_cache: dict[str, tuple[float, dict[str, Any]]] = {}
_cache_lock = threading.Lock()


def _cache_key(name: str) -> str:
    return ' '.join(name.casefold().split())


def clear_cache() -> None:
    """Forget every cached overview (tests, or a settings change)."""
    with _cache_lock:
        _cache.clear()


def _cached(key: str, now: float) -> Optional[dict[str, Any]]:
    with _cache_lock:
        hit = _cache.get(key)
        if hit is None:
            return None
        stored_at, value = hit
        if now - stored_at > CACHE_TTL_SECONDS:
            _cache.pop(key, None)
            return None
        return value


def _store(key: str, value: dict[str, Any], now: float) -> None:
    with _cache_lock:
        _cache[key] = (now, value)
        while len(_cache) > CACHE_MAX_ENTRIES:
            oldest = min(_cache, key=lambda k: _cache[k][0])
            _cache.pop(oldest, None)


def _saved_profile(download_dir: Path, name: str) -> dict[str, Any]:
    try:
        return artist_profile.load_profile(download_dir, name)
    except Exception:
        logger.opt(exception=True).debug(
            'Could not read the saved profile for {!r}', name
        )
        return {}


def _channel_id(profile: dict[str, Any], name: str) -> str:
    """The artist's YouTube Music channel: the one their saved profile
    already pinned, else a strict exact-name lookup (never a loose first
    search hit - that would show a different artist's page)."""
    platforms = profile.get('platforms_id') or {}
    saved = str(platforms.get('youtubemusic') or '').strip()
    if saved:
        return saved
    try:
        cid = providers.resolve_artist_id(name)
        if cid:
            return cid
    except Exception:
        logger.opt(exception=True).debug(
            'YouTube Music artist lookup failed for {!r}', name
        )

    # For collaboration or featured artist tags like "Artist A; Artist B" or
    # "Artist A feat. Artist B", try the primary artist name.
    for delim in (';', '/', ' feat. ', ' feat ', ' ft. ', ' ft ', ' & ', ', '):
        if delim in name:
            primary = name.split(delim)[0].strip()
            if primary and primary != name:
                try:
                    cid = providers.resolve_artist_id(primary)
                    if cid:
                        return cid
                except Exception:
                    pass
    return ''


def _safe(fn: Callable[[str], Any], channel_id: str, empty: Any) -> Any:
    try:
        return fn(channel_id) or empty
    except Exception:
        logger.opt(exception=True).debug(
            '{} failed for {}', getattr(fn, '__name__', 'fetch'), channel_id
        )
        return empty


def artist_overview(
    name: str, download_dir: Path, *, now: Optional[float] = None
) -> dict[str, Any]:
    """``{name, channel_id, url, cover_url, bio, bio_source, top_songs,
    top_albums}`` for the artist called *name*.

    ``top_songs`` is shaped like ``/api/songs/search`` rows and
    ``top_albums`` like ``/api/albums/search`` rows. ``bio_source`` is
    ``'youtubemusic'``, ``'profile'`` (the saved Apple Music/Deezer bio) or
    ``''`` when there is no bio at all. Never raises for a lookup failure -
    the missing parts are just empty.
    """

    clean = name.strip()
    key = _cache_key(clean)
    stamp = time.time() if now is None else now
    if not key:
        return _empty(clean)
    hit = _cached(key, stamp)
    if hit is not None:
        return hit

    profile = _saved_profile(download_dir, clean)
    channel_id = _channel_id(profile, clean)

    info: dict[str, Any] = {}
    songs: list[dict[str, Any]] = []
    albums: list[dict[str, Any]] = []
    if channel_id:
        with ThreadPoolExecutor(max_workers=3) as pool:
            info_f = pool.submit(
                _safe, providers.artist_info_from_channel_id, channel_id, {}
            )
            songs_f = pool.submit(
                _safe,
                providers.artist_top_songs_from_channel_id,
                channel_id,
                [],
            )
            albums_f = pool.submit(
                _safe,
                providers.artist_top_albums_from_channel_id,
                channel_id,
                [],
            )
            info, songs, albums = (
                info_f.result(),
                songs_f.result(),
                albums_f.result(),
            )

    bio = str(info.get('description') or '').strip()
    bio_source = BIO_SOURCE_YOUTUBE if bio else ''
    if not bio:
        bio = str(profile.get('bio') or '').strip()
        bio_source = BIO_SOURCE_PROFILE if bio else ''

    artist_cover = str(info.get('cover_url') or profile.get('cover_url') or '')
    top_songs = [dict(s) for s in songs[:TOP_SONGS_LIMIT]]
    top_albums = [dict(a) for a in albums[:TOP_ALBUMS_LIMIT]]

    album_cover_by_name = {
        _normalize_title(a['name']): a['cover_url']
        for a in top_albums
        if a.get('name') and a.get('cover_url')
    }

    for s in top_songs:
        if not s.get('cover_url'):
            alb = _normalize_title(s.get('album_name', ''))
            if alb and alb in album_cover_by_name:
                s['cover_url'] = album_cover_by_name[alb]
            elif s.get('song_id'):
                s['cover_url'] = f"https://i.ytimg.com/vi/{s['song_id']}/hqdefault.jpg"
            elif artist_cover:
                s['cover_url'] = artist_cover

    # Rebuild song_cover_by_album AFTER resolving top_songs covers,
    # so video thumbnails and filled covers propagate to top_albums!
    song_cover_by_album = {
        _normalize_title(s['album_name']): s['cover_url']
        for s in top_songs
        if s.get('album_name') and s.get('cover_url')
    }

    # Find any local covers and tracks from download_dir for this artist
    local_covers: dict[str, str] = {}
    local_tracks: dict[str, str] = {}
    local_albums: set[str] = set()
    if download_dir and download_dir.exists():
        try:
            artist_folder = None
            for d in download_dir.iterdir():
                if d.is_dir() and d.name.strip().lower() == clean.lower():
                    artist_folder = d
                    break
            if artist_folder:
                for alb_dir in artist_folder.iterdir():
                    if alb_dir.is_dir():
                        alb_norm = _normalize_title(alb_dir.name)
                        local_albums.add(alb_norm)
                        audio_file = None
                        for f in alb_dir.iterdir():
                            if f.is_file() and f.suffix.lower() in {'.flac', '.mp3', '.m4a', '.ogg', '.opus', '.wav'}:
                                if audio_file is None:
                                    audio_file = f
                                rel = f.relative_to(download_dir).as_posix()
                                local_tracks[_normalize_title(f.stem)] = rel
                        if audio_file:
                            rel = audio_file.relative_to(download_dir).as_posix()
                            local_covers[alb_norm] = f'/cover?file={quote(rel)}'
                        elif (alb_dir / 'cover.jpg').exists():
                            rel = (alb_dir / 'cover.jpg').relative_to(download_dir).as_posix()
                            local_covers[alb_norm] = f'/cover?file={quote(rel)}'
        except Exception:
            logger.opt(exception=True).debug(
                'Failed scanning local covers for {!r}', clean
            )

    for a in top_albums:
        if not a.get('cover_url'):
            alb_name = _normalize_title(a.get('name', ''))
            if alb_name and alb_name in song_cover_by_album:
                a['cover_url'] = song_cover_by_album[alb_name]
            elif alb_name and alb_name in local_covers:
                a['cover_url'] = local_covers[alb_name]
            elif artist_cover:
                a['cover_url'] = artist_cover

    resolved_cover = artist_cover
    if not resolved_cover:
        for item in top_albums + top_songs:
            if item.get('cover_url'):
                resolved_cover = item['cover_url']
                break
    if not resolved_cover and local_covers:
        resolved_cover = next(iter(local_covers.values()))

    # Guarantee no album is left with an empty cover_url when an artist/local cover is known
    for a in top_albums:
        if not a.get('cover_url') and resolved_cover:
            a['cover_url'] = resolved_cover
        alb_norm = _normalize_title(a.get('name') or a.get('title') or '')
        a['in_library'] = alb_norm in local_albums
        a['title'] = a.get('name') or a.get('title') or ''
        a['cover'] = a.get('cover_url') or ''
        b_id = str(a.get('browse_id') or a.get('browseId') or a.get('album_id') or '').strip()
        a['browse_id'] = b_id
        a['album_id'] = b_id
        a['url'] = a.get('url') or (f'https://music.youtube.com/browse/{b_id}' if b_id else '')

    # Normalize fields on top_songs for both web and mobile client models
    artist_display = str(info.get('name') or clean)
    for s in top_songs:
        s_norm = _normalize_title(s.get('name') or s.get('title') or '')
        s_match = local_tracks.get(s_norm)
        s['in_library'] = bool(s_match)
        s['local_file'] = s_match
        s['title'] = s.get('name') or s.get('title') or ''
        if not s.get('artist'):
            s_artists = s.get('artists') or []
            s['artist'] = str(s_artists[0] if s_artists else artist_display)
        s['album'] = s.get('album_name') or s.get('album') or ''
        s['cover'] = s.get('cover_url') or ''
        s['video_id'] = s.get('song_id') or s.get('video_id') or ''
        s['song_id'] = s['video_id']

    result = {
        'artist': str(info.get('name') or clean),
        'name': str(info.get('name') or clean),
        'channel_id': channel_id,
        'url': (
            f'https://music.youtube.com/channel/{channel_id}'
            if channel_id
            else ''
        ),
        'image': resolved_cover,
        'cover_url': resolved_cover,
        'bio': bio,
        'bio_source': bio_source,
        'top_songs': top_songs,
        'popular_songs': top_songs,
        'top_albums': top_albums,
    }
    # A failed lookup isn't cached: the next flip tries again.
    if channel_id and (bio or top_songs or top_albums):
        _store(key, result, stamp)
    return result


def _empty(name: str) -> dict[str, Any]:
    return {
        'name': name,
        'channel_id': '',
        'url': '',
        'cover_url': '',
        'bio': '',
        'bio_source': '',
        'top_songs': [],
        'top_albums': [],
    }
