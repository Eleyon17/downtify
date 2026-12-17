"""Playlist membership catalog (tracks per playlist, survives path moves)."""

from __future__ import annotations

import sqlite3
from datetime import datetime, timezone
from pathlib import Path
from typing import Any, Optional

from .library_cache_keys import file_content_key
from .library_paths import locate_library_file
from .sqlite_utils import connect_sqlite
from .track_index import normalize_spotify_track_id


def _now_iso() -> str:
    return datetime.now(timezone.utc).isoformat()


def _norm_path(filename: str) -> str:
    return str(filename or '').strip().replace('\\', '/')


def _chunked(values: list[str], size: int):
    for index in range(0, len(values), size):
        chunk = values[index : index + size]
        if chunk:
            yield chunk


class PlaylistCatalog:
    """Maps playlist names to ordered Spotify tracks and library paths."""

    def __init__(self, db_path: Path) -> None:
        self._path = str(db_path)
        self._init_db()

    def _connect(self) -> sqlite3.Connection:
        return connect_sqlite(self._path, row_factory=True)

    def _init_db(self) -> None:
        with self._connect() as conn:
            conn.execute("""
                CREATE TABLE IF NOT EXISTS playlists (
                    name TEXT PRIMARY KEY,
                    spotify_id TEXT,
                    updated_at TEXT NOT NULL
                )
            """)
            columns = {
                row[1] for row in conn.execute('PRAGMA table_info(playlists)')
            }
            if 'user_id' not in columns:
                # Who downloaded it (``0``: before accounts could own
                # anything - admins only, like everywhere else).
                conn.execute(
                    'ALTER TABLE playlists ADD COLUMN user_id INTEGER '
                    'NOT NULL DEFAULT 0'
                )
            conn.execute("""
                CREATE TABLE IF NOT EXISTS manual_playlist_owners (
                    name_key TEXT PRIMARY KEY,
                    name TEXT NOT NULL,
                    user_id INTEGER NOT NULL
                )
            """)
            conn.execute("""
                CREATE TABLE IF NOT EXISTS playlist_visibility (
                    name_key TEXT PRIMARY KEY,
                    name TEXT NOT NULL,
                    is_public INTEGER NOT NULL DEFAULT 0
                )
            """)
            conn.execute("""
                CREATE TABLE IF NOT EXISTS playlist_hidden (
                    user_id INTEGER NOT NULL,
                    name_key TEXT NOT NULL,
                    PRIMARY KEY (user_id, name_key)
                )
            """)
            conn.execute("""
                CREATE TABLE IF NOT EXISTS playlist_tracks (
                    playlist_name TEXT NOT NULL,
                    track_spotify_id TEXT NOT NULL,
                    content_key TEXT,
                    filename TEXT NOT NULL,
                    track_order INTEGER NOT NULL DEFAULT 0,
                    PRIMARY KEY (playlist_name, track_spotify_id),
                    FOREIGN KEY (playlist_name) REFERENCES playlists(name)
                        ON DELETE CASCADE
                )
            """)
            conn.execute("""
                DELETE FROM playlist_tracks
                WHERE rowid NOT IN (
                    SELECT MAX(rowid)
                    FROM playlist_tracks
                    GROUP BY playlist_name, filename
                )
            """)
            conn.execute("""
                CREATE INDEX IF NOT EXISTS idx_playlist_tracks_content_key
                ON playlist_tracks (content_key)
                WHERE content_key IS NOT NULL
            """)

    def ensure_playlist(
        self,
        name: str,
        *,
        spotify_id: Optional[str] = None,
        user_id: Optional[int] = None,
    ) -> None:
        """Make sure the playlist row exists. *user_id* claims ownership
        when the row is created - or when nobody claimed it yet
        (``0``); re-saving someone else's playlist never steals it."""

        pl_name = str(name or '').strip()
        if not pl_name:
            return
        sid = str(spotify_id or '').strip() or None
        owner = int(user_id or 0)
        with self._connect() as conn:
            conn.execute(
                """INSERT INTO playlists (name, spotify_id, updated_at,
                                          user_id)
                   VALUES (?, ?, ?, ?)
                   ON CONFLICT(name) DO UPDATE SET
                   spotify_id=COALESCE(excluded.spotify_id,
                                       playlists.spotify_id),
                   updated_at=excluded.updated_at,
                   user_id=CASE WHEN playlists.user_id = 0
                       THEN excluded.user_id ELSE playlists.user_id END""",
                (pl_name, sid, _now_iso(), owner),
            )

    def set_owner(self, name: str, user_id: int) -> None:
        """Assign or reassign playlist owner."""

        pl_name = str(name or '').strip()
        if not pl_name:
            return
        with self._connect() as conn:
            conn.execute(
                'UPDATE playlists SET user_id = ? WHERE name = ? COLLATE NOCASE',
                (int(user_id or 0), pl_name),
            )

    def upsert_track(
        self,
        playlist_name: str,
        song: dict[str, Any],
        filename: str,
        full_path: Path,
        *,
        track_order: int = 0,
    ) -> None:
        pl_name = str(playlist_name or '').strip()
        explicit_tid = normalize_spotify_track_id(song) or str(
            song.get('song_id')
            or song.get('youtube_id')
            or song.get('id')
            or ''
        ).strip()
        fallback_tid = str(
            Path(filename).name or f'track_{track_order}'
        ).strip()
        tid = explicit_tid or fallback_tid
        name = _norm_path(filename)
        if not pl_name or not tid or not name:
            return
        ck = file_content_key(full_path)
        self.ensure_playlist(pl_name, spotify_id=None)
        with self._connect() as conn:
            existing_for_file = conn.execute(
                """SELECT track_spotify_id, track_order FROM playlist_tracks
                   WHERE playlist_name = ?
                     AND (track_spotify_id = ? OR filename = ? OR (? IS NOT NULL AND ? != '' AND content_key = ?))
                   ORDER BY track_order ASC LIMIT 1""",
                (pl_name, tid, name, ck, ck, ck),
            ).fetchone()
            if not explicit_tid and existing_for_file is not None and existing_for_file['track_spotify_id']:
                tid = str(existing_for_file['track_spotify_id'])

            # Remove any duplicate row for the same file under a different synthetic ID
            conn.execute(
                """DELETE FROM playlist_tracks
                   WHERE playlist_name = ?
                     AND track_spotify_id != ?
                     AND (filename = ? OR (? IS NOT NULL AND ? != '' AND content_key = ?))""",
                (pl_name, tid, name, ck, ck, ck),
            )

            effective_order = int(track_order)
            if effective_order <= 0:
                if existing_for_file is not None:
                    effective_order = int(existing_for_file['track_order'])
                else:
                    max_row = conn.execute(
                        """SELECT MAX(track_order) AS max_order, COUNT(*) AS cnt
                           FROM playlist_tracks WHERE playlist_name = ?""",
                        (pl_name,),
                    ).fetchone()
                    if max_row is not None and int(max_row['cnt'] or 0) > 0:
                        effective_order = int(max_row['max_order'] or 0) + 1

            conn.execute(
                """INSERT INTO playlist_tracks
                   (playlist_name, track_spotify_id, content_key, filename, track_order)
                   VALUES (?, ?, ?, ?, ?)
                   ON CONFLICT(playlist_name, track_spotify_id) DO UPDATE SET
                   content_key=excluded.content_key,
                   filename=excluded.filename,
                   track_order=excluded.track_order""",
                (pl_name, tid, ck, name, effective_order),
            )

    def replace_playlist_tracks(
        self,
        playlist_name: str,
        rows: list[tuple[dict[str, Any], str, Path]],
        *,
        spotify_id: Optional[str] = None,
        user_id: Optional[int] = None,
    ) -> None:
        """Replace all tracks for a playlist (batch download).

        *user_id* claims the playlist when the row is created; sweeps
        re-saving someone else's playlist never steal it.
        """

        pl_name = str(playlist_name or '').strip()
        if not pl_name:
            return
        self.ensure_playlist(pl_name, spotify_id=spotify_id, user_id=user_id)
        with self._connect() as conn:
            conn.execute(
                'DELETE FROM playlist_tracks WHERE playlist_name = ?',
                (pl_name,),
            )
        for index, (song, filename, full_path) in enumerate(rows):
            self.upsert_track(
                pl_name, song, filename, full_path, track_order=index
            )

    def backfill_from_monitor_db(
        self,
        monitor_db_path: Path,
        *,
        download_dir: Path,
        slskd_dir: Optional[Path] = None,
    ) -> int:
        """Import playlist membership from monitor history (older downloads)."""

        path = Path(monitor_db_path)
        if not path.is_file():
            return 0
        try:
            with sqlite3.connect(str(path)) as src:
                rows = src.execute(
                    """SELECT p.name, p.spotify_id, dt.track_spotify_id, dt.filename
                       FROM downloaded_tracks dt
                       JOIN monitored_playlists p ON p.id = dt.playlist_id
                       WHERE dt.filename IS NOT NULL AND dt.filename != ''"""
                ).fetchall()
        except sqlite3.Error:
            return 0

        linked = 0
        for row in rows:
            pl_name = str(row[0] or '').strip()
            spotify_id = str(row[1] or '').strip() or None
            tid = str(row[2] or '').strip()
            filename = _norm_path(str(row[3] or ''))
            if not pl_name or not tid or not filename:
                continue
            full = locate_library_file(filename, download_dir, slskd_dir)
            if full is None:
                continue
            self.ensure_playlist(pl_name, spotify_id=spotify_id)
            self.upsert_track(pl_name, {'song_id': tid}, filename, full)
            linked += 1
        return linked

    def list_playlist_names(self) -> list[str]:
        with self._connect() as conn:
            rows = conn.execute(
                'SELECT name FROM playlists ORDER BY name'
            ).fetchall()
        return [str(row['name']) for row in rows]

    def playlist_owner_map(self) -> dict[str, int]:
        """``{name: user_id}`` for downloaded playlists (one query)."""

        with self._connect() as conn:
            rows = conn.execute(
                'SELECT name, user_id FROM playlists'
            ).fetchall()
        return {str(row['name']): int(row['user_id'] or 0) for row in rows}

    def list_playlists_with_spotify_id(self) -> list[dict[str, Any]]:
        """Playlists in the catalog that have a linked Spotify playlist id."""

        with self._connect() as conn:
            rows = conn.execute(
                """SELECT p.name, p.spotify_id,
                          (SELECT COUNT(*) FROM playlist_tracks pt
                           WHERE pt.playlist_name = p.name) AS track_count
                   FROM playlists p
                   WHERE p.spotify_id IS NOT NULL AND TRIM(p.spotify_id) != ''
                   ORDER BY p.name"""
            ).fetchall()
        return [
            {
                'name': str(row['name']),
                'spotify_id': str(row['spotify_id']),
                'track_count': int(row['track_count'] or 0),
            }
            for row in rows
        ]

    def list_tracks(self, playlist_name: str) -> list[dict[str, Any]]:
        pl_name = str(playlist_name or '').strip()
        if not pl_name:
            return []
        with self._connect() as conn:
            rows = conn.execute(
                """SELECT track_spotify_id, content_key, filename, track_order
                   FROM playlist_tracks
                   WHERE playlist_name = ?
                   ORDER BY track_order ASC, track_spotify_id ASC""",
                (pl_name,),
            ).fetchall()
        result: list[dict[str, Any]] = []
        seen_files: set[str] = set()
        for row in rows:
            fn = _norm_path(str(row['filename']))
            if fn in seen_files:
                continue
            seen_files.add(fn)
            result.append({
                'track_spotify_id': str(row['track_spotify_id']),
                'content_key': row['content_key'],
                'filename': fn,
                'track_order': int(row['track_order']),
            })
        return result

    def playlists_for_track(self, spotify_track_id: str) -> list[str]:
        """Playlist names that catalog this Spotify track ID."""

        tid = str(spotify_track_id or '').strip()
        if not tid:
            return []
        with self._connect() as conn:
            rows = conn.execute(
                """SELECT DISTINCT playlist_name FROM playlist_tracks
                   WHERE track_spotify_id = ?
                   ORDER BY playlist_name""",
                (tid,),
            ).fetchall()
        return [str(row['playlist_name']) for row in rows]

    def spotify_id_for_playlist(self, playlist_name: str) -> Optional[str]:
        pl_name = str(playlist_name or '').strip()
        if not pl_name:
            return None
        with self._connect() as conn:
            row = conn.execute(
                'SELECT spotify_id FROM playlists WHERE name = ?',
                (pl_name,),
            ).fetchone()
        if row is None or not row['spotify_id']:
            return None
        return str(row['spotify_id'])

    def update_filename_by_content_key(
        self, content_key: str, filename: str
    ) -> list[str]:
        """Update rows for *content_key*; return affected playlist names."""

        ck = str(content_key or '').strip()
        name = _norm_path(filename)
        if not ck or not name:
            return []
        with self._connect() as conn:
            conn.execute(
                """UPDATE playlist_tracks SET filename = ?
                   WHERE content_key = ? AND filename != ?""",
                (name, ck, name),
            )
            rows = conn.execute(
                """SELECT DISTINCT playlist_name FROM playlist_tracks
                   WHERE content_key = ?""",
                (ck,),
            ).fetchall()
        return [str(row['playlist_name']) for row in rows]

    def update_filename(
        self,
        old_filename: str,
        new_filename: str,
        *,
        content_key: Optional[str] = None,
    ) -> list[str]:
        """Update rows from old_filename to new_filename; return affected playlist names."""
        old = _norm_path(old_filename)
        new = _norm_path(new_filename)
        if not old or not new:
            return []
        ck = str(content_key or '').strip() or None
        old_stem = Path(old).stem
        with self._connect() as conn:
            if ck:
                conn.execute(
                    """UPDATE playlist_tracks
                       SET filename = ?, content_key = ?
                       WHERE filename = ? OR filename = ?""",
                    (new, ck, old, old.replace('/', '\\')),
                )
            elif old != new:
                conn.execute(
                    """UPDATE playlist_tracks SET filename = ?
                       WHERE filename = ? OR filename = ?""",
                    (new, old, old.replace('/', '\\')),
                )
            rows = conn.execute(
                """SELECT DISTINCT playlist_name FROM playlist_tracks
                   WHERE filename = ?""",
                (new,),
            ).fetchall()
            if not rows and old_stem and old != new:
                esc = (
                    old_stem.replace('\\', '\\\\')
                    .replace('%', '\\%')
                    .replace('_', '\\_')
                )
                candidates = conn.execute(
                    """SELECT rowid, filename FROM playlist_tracks
                       WHERE filename LIKE ? ESCAPE '\\'
                          OR filename LIKE ? ESCAPE '\\'
                          OR filename LIKE ? ESCAPE '\\'""",
                    (f'{esc}.%', f'%/{esc}.%', f'%\\{esc}.%'),
                ).fetchall()
                old_rel_stem = str(Path(old).with_suffix('')).replace(
                    '\\', '/'
                ).casefold()
                old_parent = old.rpartition('/')[0].casefold()
                old_stem_cf = old_stem.casefold()
                has_artist_prefix = ' - ' in old_stem

                exact_rel_ids: list[int] = []
                basename_ids: list[int] = []
                for cand in candidates:
                    c_norm = _norm_path(str(cand['filename'] or ''))
                    if Path(c_norm).stem.casefold() != old_stem_cf:
                        continue
                    c_rel_stem = str(Path(c_norm).with_suffix('')).replace(
                        '\\', '/'
                    ).casefold()
                    rid = int(cand['rowid'])
                    if c_rel_stem == old_rel_stem:
                        exact_rel_ids.append(rid)
                    else:
                        c_parent = c_norm.rpartition('/')[0].casefold()
                        if (
                            has_artist_prefix
                            or not old_parent
                            or not c_parent
                            or old_parent == c_parent
                        ):
                            basename_ids.append(rid)

                target_ids = exact_rel_ids or basename_ids
                if target_ids:
                    marks = ','.join('?' * len(target_ids))
                    if ck:
                        conn.execute(
                            f'UPDATE playlist_tracks '
                            f'SET filename = ?, content_key = ? '
                            f'WHERE rowid IN ({marks})',
                            (new, ck, *target_ids),
                        )
                    else:
                        conn.execute(
                            f'UPDATE playlist_tracks SET filename = ? '
                            f'WHERE rowid IN ({marks})',
                            (new, *target_ids),
                        )
                    rows = conn.execute(
                        """SELECT DISTINCT playlist_name FROM playlist_tracks
                           WHERE filename = ?""",
                        (new,),
                    ).fetchall()
        return [str(row['playlist_name']) for row in rows]

    def playlists_by_content_keys(
        self, content_keys: list[str]
    ) -> dict[str, list[str]]:
        keys = [str(k).strip() for k in content_keys if str(k).strip()]
        if not keys:
            return {}
        result: dict[str, list[str]] = {k: [] for k in keys}
        with self._connect() as conn:
            for chunk in _chunked(keys, 400):
                placeholders = ','.join('?' * len(chunk))
                rows = conn.execute(
                    f"""SELECT content_key, playlist_name FROM playlist_tracks
                        WHERE content_key IN ({placeholders})
                        ORDER BY playlist_name""",
                    chunk,
                ).fetchall()
                for row in rows:
                    ck = str(row['content_key'])
                    pl = str(row['playlist_name'])
                    if pl not in result[ck]:
                        result[ck].append(pl)
        return result

    def playlists_by_filenames(
        self, filenames: list[str]
    ) -> dict[str, list[str]]:
        names = [_norm_path(n) for n in filenames if _norm_path(n)]
        if not names:
            return {}
        result: dict[str, list[str]] = {n: [] for n in names}
        with self._connect() as conn:
            for chunk in _chunked(names, 400):
                placeholders = ','.join('?' * len(chunk))
                rows = conn.execute(
                    f"""SELECT filename, playlist_name FROM playlist_tracks
                        WHERE filename IN ({placeholders})
                        ORDER BY playlist_name""",
                    chunk,
                ).fetchall()
                for row in rows:
                    fn = _norm_path(str(row['filename']))
                    pl = str(row['playlist_name'])
                    if pl not in result[fn]:
                        result[fn].append(pl)
        return result

    def set_content_key(
        self,
        playlist_name: str,
        track_spotify_id: str,
        content_key: str,
    ) -> None:
        pl_name = str(playlist_name or '').strip()
        tid = str(track_spotify_id or '').strip()
        ck = str(content_key or '').strip()
        if not pl_name or not tid or not ck:
            return
        with self._connect() as conn:
            conn.execute(
                """UPDATE playlist_tracks SET content_key = ?
                   WHERE playlist_name = ? AND track_spotify_id = ?""",
                (ck, pl_name, tid),
            )

    def remove_track(self, playlist_name: str, track_spotify_id: str) -> bool:
        pl_name = str(playlist_name or '').strip()
        tid = str(track_spotify_id or '').strip()
        if not pl_name or not tid:
            return False
        with self._connect() as conn:
            cur = conn.execute(
                """DELETE FROM playlist_tracks
                   WHERE playlist_name = ? AND track_spotify_id = ?""",
                (pl_name, tid),
            )
            return cur.rowcount > 0

    def remove_track_by_filename(
        self, playlist_name: str, filename: str
    ) -> bool:
        pl_name = str(playlist_name or '').strip()
        name = _norm_path(filename)
        if not pl_name or not name:
            return False
        with self._connect() as conn:
            cur = conn.execute(
                """DELETE FROM playlist_tracks
                   WHERE playlist_name = ? AND filename = ?""",
                (pl_name, name),
            )
            return cur.rowcount > 0

    def reassign_legacy(self, user_id: int) -> int:
        """Give pre-feature playlists (``user_id`` ``0``) to *user_id*.

        Runs once on the first start with ownership; later system rows
        keep ``0`` (admins-only), so this must not run again.
        """

        if not user_id:
            return 0
        with self._connect() as conn:
            cur = conn.execute(
                'UPDATE playlists SET user_id = ? WHERE user_id = 0',
                (int(user_id),),
            )
            return cur.rowcount

    def delete_playlist(self, playlist_name: str) -> list[str]:
        """Remove playlist and all track rows; return registered filenames."""

        pl_name = str(playlist_name or '').strip()
        if not pl_name:
            return []
        key = pl_name.casefold()
        with self._connect() as conn:
            rows = conn.execute(
                """SELECT filename FROM playlist_tracks
                   WHERE playlist_name = ?""",
                (pl_name,),
            ).fetchall()
            filenames = list(
                dict.fromkeys(
                    _norm_path(str(row['filename']))
                    for row in rows
                    if row['filename']
                )
            )
            conn.execute('DELETE FROM playlists WHERE name = ?', (pl_name,))
            conn.execute(
                'DELETE FROM playlist_visibility WHERE name_key = ?', (key,)
            )
            conn.execute(
                'DELETE FROM playlist_hidden WHERE name_key = ?', (key,)
            )
        return filenames

    def remove_tracks_for_filename(self, filename: str) -> list[str]:
        """Delete rows pointing at *filename*; return affected playlist names."""

        name = _norm_path(filename)
        if not name:
            return []
        with self._connect() as conn:
            rows = conn.execute(
                """SELECT DISTINCT playlist_name FROM playlist_tracks
                   WHERE filename = ?""",
                (name,),
            ).fetchall()
            conn.execute(
                'DELETE FROM playlist_tracks WHERE filename = ?', (name,)
            )
        return [str(row['playlist_name']) for row in rows]

    def all_track_rows(self) -> list[dict[str, Any]]:
        with self._connect() as conn:
            rows = conn.execute(
                """SELECT playlist_name, track_spotify_id, content_key, filename
                   FROM playlist_tracks"""
            ).fetchall()
        return [
            {
                'playlist_name': str(row['playlist_name']),
                'track_spotify_id': str(row['track_spotify_id']),
                'content_key': row['content_key'],
                'filename': _norm_path(str(row['filename'])),
            }
            for row in rows
        ]

    def rename_playlist(self, old_name: str, new_name: str) -> None:
        """Rename a playlist across playlists and playlist_tracks tables."""

        old_clean = str(old_name or '').strip()
        new_clean = str(new_name or '').strip()
        if not old_clean or not new_clean or old_clean == new_clean:
            return
        with self._connect() as conn:
            old_row = conn.execute(
                'SELECT spotify_id, updated_at, user_id '
                'FROM playlists WHERE name = ?',
                (old_clean,),
            ).fetchone()
            track_count = conn.execute(
                'SELECT COUNT(*) FROM playlist_tracks WHERE playlist_name = ?',
                (old_clean,),
            ).fetchone()[0]
            if old_row is not None or track_count:
                sid = old_row['spotify_id'] if old_row is not None else None
                updated = (
                    old_row['updated_at']
                    if old_row is not None
                    else _now_iso()
                )
                uid = int(old_row['user_id'] or 0) if old_row is not None else 0
                conn.execute(
                    """INSERT INTO playlists (name, spotify_id, updated_at, user_id)
                       VALUES (?, ?, ?, ?)
                       ON CONFLICT(name) DO UPDATE SET
                       spotify_id=COALESCE(playlists.spotify_id, excluded.spotify_id),
                       updated_at=excluded.updated_at,
                       user_id=CASE WHEN playlists.user_id = 0
                           THEN excluded.user_id ELSE playlists.user_id END""",
                    (new_clean, sid, updated, uid),
                )
            conn.execute(
                'UPDATE OR REPLACE playlist_tracks '
                'SET playlist_name = ? WHERE playlist_name = ?',
                (new_clean, old_clean),
            )
            conn.execute(
                'DELETE FROM playlists WHERE name = ?',
                (old_clean,),
            )


class ManualPlaylistOwners:
    """Who created each Library playlist (M3U files carry no owner).

    A user opens their own manual playlists only; unclaimed
    (pre-feature) ones are admins-only, like everywhere else.
    """

    def __init__(self, db_path: Path) -> None:
        self._path = str(db_path)
        self._init_db()

    def _connect(self) -> sqlite3.Connection:
        return connect_sqlite(self._path, row_factory=True)

    def _init_db(self) -> None:
        with self._connect() as conn:
            conn.execute("""
                CREATE TABLE IF NOT EXISTS manual_playlist_owners (
                    name_key TEXT PRIMARY KEY,
                    name TEXT NOT NULL,
                    user_id INTEGER NOT NULL
                )
            """)
            conn.execute("""
                CREATE TABLE IF NOT EXISTS playlist_visibility (
                    name_key TEXT PRIMARY KEY,
                    name TEXT NOT NULL,
                    is_public INTEGER NOT NULL DEFAULT 0
                )
            """)
            conn.execute("""
                CREATE TABLE IF NOT EXISTS playlist_hidden (
                    user_id INTEGER NOT NULL,
                    name_key TEXT NOT NULL,
                    PRIMARY KEY (user_id, name_key)
                )
            """)

    @staticmethod
    def _key(name: str) -> str:
        return str(name or '').strip().casefold()

    def set_owner(self, name: str, user_id: int) -> None:
        """Claim a Library-created playlist for *user_id*."""

        key = self._key(name)
        if not key or user_id is None:
            return
        with self._connect() as conn:
            conn.execute(
                """INSERT INTO manual_playlist_owners
                   (name_key, name, user_id)
                   VALUES (?, ?, ?)
                   ON CONFLICT(name_key) DO UPDATE SET
                   name=excluded.name, user_id=excluded.user_id""",
                (key, str(name or '').strip(), int(user_id or 0)),
            )

    def owner(self, name: str) -> Optional[int]:
        """The owner's user id, or ``None`` when nobody claimed it."""

        key = self._key(name)
        if not key:
            return None
        with self._connect() as conn:
            row = conn.execute(
                'SELECT user_id FROM manual_playlist_owners WHERE name_key '
                '= ?',
                (key,),
            ).fetchone()
        if row is None:
            return None
        return int(row['user_id'] or 0) or None

    def forget_owner(self, name: str) -> None:
        key = self._key(name)
        with self._connect() as conn:
            conn.execute(
                'DELETE FROM manual_playlist_owners WHERE name_key = ?',
                (key,),
            )
            conn.execute(
                'DELETE FROM playlist_visibility WHERE name_key = ?',
                (key,),
            )
            conn.execute(
                'DELETE FROM playlist_hidden WHERE name_key = ?',
                (key,),
            )

    def rename_owner(self, name: str, new_name: str) -> None:
        """Move a manual playlist's owner to its new name (if any)."""

        old_key = self._key(name)
        new_key = self._key(new_name)
        owner = self.owner(name)
        pub = self.is_public(name)
        with self._connect() as conn:
            hidden_users = [
                int(row['user_id'])
                for row in conn.execute(
                    'SELECT user_id FROM playlist_hidden WHERE name_key = ?',
                    (old_key,),
                ).fetchall()
            ]
        self.forget_owner(name)
        if owner is not None:
            self.set_owner(new_name, owner)
        if pub is not None:
            self.set_public(new_name, pub)
        for uid in hidden_users:
            if new_key:
                self.set_hidden(uid, new_name, True)

    def owner_map(self) -> dict[str, int]:
        """``{casefolded name: user_id}`` (one query)."""

        with self._connect() as conn:
            rows = conn.execute(
                'SELECT name_key, user_id FROM manual_playlist_owners'
            ).fetchall()
        return {str(row['name_key']): int(row['user_id'] or 0) for row in rows}

    def set_public(self, name: str, is_public: bool) -> None:
        """Set whether *name* is visible to all users on the server."""

        key = self._key(name)
        if not key:
            return
        with self._connect() as conn:
            conn.execute(
                """INSERT INTO playlist_visibility (name_key, name, is_public)
                   VALUES (?, ?, ?)
                   ON CONFLICT(name_key) DO UPDATE SET
                   name=excluded.name, is_public=excluded.is_public""",
                (key, str(name or '').strip(), 1 if is_public else 0),
            )

    def is_public(self, name: str) -> Optional[bool]:
        """Explicit visibility for *name*, or ``None`` if not set."""

        key = self._key(name)
        if not key:
            return None
        with self._connect() as conn:
            row = conn.execute(
                'SELECT is_public FROM playlist_visibility WHERE name_key = ?',
                (key,),
            ).fetchone()
        if row is None:
            return None
        return bool(int(row['is_public'] or 0))

    def visibility_map(self) -> dict[str, bool]:
        """``{casefolded name: is_public}`` for explicitly configured playlists."""

        with self._connect() as conn:
            rows = conn.execute(
                'SELECT name_key, is_public FROM playlist_visibility'
            ).fetchall()
        return {
            str(row['name_key']): bool(int(row['is_public'] or 0))
            for row in rows
        }

    def set_hidden(self, user_id: int, name: str, hidden: bool) -> None:
        """Hide or unhide a playlist for *user_id*."""

        key = self._key(name)
        if not key or not user_id:
            return
        with self._connect() as conn:
            if hidden:
                conn.execute(
                    """INSERT OR IGNORE INTO playlist_hidden (user_id, name_key)
                       VALUES (?, ?)""",
                    (int(user_id), key),
                )
            else:
                conn.execute(
                    'DELETE FROM playlist_hidden WHERE user_id = ? AND name_key = ?',
                    (int(user_id), key),
                )

    def hidden_set(self, user_id: int) -> set[str]:
        """Casefolded names hidden by *user_id*."""

        if not user_id:
            return set()
        with self._connect() as conn:
            rows = conn.execute(
                'SELECT name_key FROM playlist_hidden WHERE user_id = ?',
                (int(user_id),),
            ).fetchall()
        return {str(row['name_key']) for row in rows}

    def hide_all_non_owned_for_user(
        self, user_id: int, non_owned_keys: set[str]
    ) -> None:
        """Add all non-owned playlist keys to playlist_hidden for user_id."""
        if not user_id or not non_owned_keys:
            return
        with self._connect() as conn:
            conn.executemany(
                """INSERT OR IGNORE INTO playlist_hidden (user_id, name_key)
                   VALUES (?, ?)""",
                [(int(user_id), self._key(key)) for key in non_owned_keys if self._key(key)],
            )

    def remove_user(self, user_id: int) -> None:
        """Release a deleted account's playlists (files stay put)."""

        with self._connect() as conn:
            conn.execute(
                'DELETE FROM manual_playlist_owners WHERE user_id = ?',
                (int(user_id),),
            )
            conn.execute(
                'DELETE FROM playlist_hidden WHERE user_id = ?',
                (int(user_id),),
            )
