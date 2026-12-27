"""User-to-user invites and notification state (Blend & shared playlists).

Stored alongside user accounts in ``downtify_auth.db`` so sender and
recipient profile summaries (display name, username, profile photo) can be
loaded in a single query.
"""

from __future__ import annotations

import json
import sqlite3
import threading
from datetime import datetime, timezone
from pathlib import Path
from typing import Any, Optional

from .sqlite_utils import connect_sqlite
from .users import clean_preferences

INVITE_KIND_BLEND = 'blend'
INVITE_KINDS = (INVITE_KIND_BLEND,)

STATUS_PENDING = 'pending'
STATUS_ACCEPTED = 'accepted'
STATUS_DECLINED = 'declined'
STATUS_CANCELLED = 'cancelled'

MAX_TITLE_LENGTH = 80
MAX_MESSAGE_LENGTH = 200


class InviteError(ValueError):
    """An invite operation that cannot be completed."""

    def __init__(self, message: str, status_code: int = 400) -> None:
        super().__init__(message)
        self.status_code = status_code


def _now() -> str:
    return datetime.now(timezone.utc).isoformat()


def _user_summary(
    user_id: int,
    username: str,
    display_name: str,
    avatar_ext: str,
    avatar_url: str,
    avatar_ver: str,
) -> dict[str, Any]:
    has_avatar = bool(avatar_ext or avatar_url)
    if has_avatar and avatar_ver:
        served = f'/api/users/{user_id}/avatar?v={avatar_ver}'
    elif has_avatar:
        served = f'/api/users/{user_id}/avatar'
    else:
        served = ''
    return {
        'id': int(user_id),
        'username': username or '',
        'display_name': display_name or '',
        'has_avatar': has_avatar,
        'avatar_version': avatar_ver or '',
        'avatar_url': served,
    }


def _accepts_invites(prefs_json: str) -> bool:
    try:
        prefs = clean_preferences(json.loads(prefs_json or '{}'))
    except ValueError:
        prefs = {}
    return prefs.get('allow_blend_invites', 'everyone') != 'nobody'


class InviteStore:
    """Persistent store for Blend and user invites + unread notifications."""

    def __init__(self, db_path: Path) -> None:
        self._path = str(db_path)
        self._lock = threading.RLock()
        self._init_db()

    def _connect(self) -> sqlite3.Connection:
        return connect_sqlite(self._path, row_factory=True)

    def _init_db(self) -> None:
        with self._connect() as conn:
            conn.execute("""
                CREATE TABLE IF NOT EXISTS user_invites (
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    kind TEXT NOT NULL DEFAULT 'blend',
                    sender_id INTEGER NOT NULL,
                    recipient_id INTEGER NOT NULL,
                    blend_id TEXT NOT NULL DEFAULT '',
                    title TEXT NOT NULL DEFAULT '',
                    message TEXT NOT NULL DEFAULT '',
                    status TEXT NOT NULL DEFAULT 'pending',
                    read_at TEXT,
                    created_at TEXT NOT NULL,
                    responded_at TEXT
                )
            """)
            conn.execute("""
                CREATE INDEX IF NOT EXISTS idx_invites_recipient
                ON user_invites(recipient_id, status, id DESC)
            """)
            conn.execute("""
                CREATE INDEX IF NOT EXISTS idx_invites_sender
                ON user_invites(sender_id, status, id DESC)
            """)

    @staticmethod
    def _format_row(row: sqlite3.Row) -> dict[str, Any]:
        sender = _user_summary(
            int(row['sender_id']),
            str(row['s_username'] or ''),
            str(row['s_display_name'] or ''),
            str(row['s_avatar_ext'] or ''),
            str(row['s_avatar_url'] or ''),
            str(row['s_avatar_ver'] or ''),
        )
        recipient = _user_summary(
            int(row['recipient_id']),
            str(row['r_username'] or ''),
            str(row['r_display_name'] or ''),
            str(row['r_avatar_ext'] or ''),
            str(row['r_avatar_url'] or ''),
            str(row['r_avatar_ver'] or ''),
        )
        return {
            'id': int(row['id']),
            'kind': str(row['kind'] or INVITE_KIND_BLEND),
            'blend_id': str(row['blend_id'] or ''),
            'title': str(row['title'] or ''),
            'message': str(row['message'] or ''),
            'status': str(row['status'] or STATUS_PENDING),
            'unread': row['read_at'] is None,
            'read_at': row['read_at'],
            'created_at': str(row['created_at'] or ''),
            'responded_at': row['responded_at'],
            'sender': sender,
            'recipient': recipient,
        }

    _SELECT_INVITES = """
        SELECT
            i.*,
            s.username AS s_username,
            s.display_name AS s_display_name,
            s.avatar_ext AS s_avatar_ext,
            s.avatar_url AS s_avatar_url,
            s.avatar_updated_at AS s_avatar_ver,
            r.username AS r_username,
            r.display_name AS r_display_name,
            r.avatar_ext AS r_avatar_ext,
            r.avatar_url AS r_avatar_url,
            r.avatar_updated_at AS r_avatar_ver
        FROM user_invites i
        LEFT JOIN users s ON s.id = i.sender_id
        LEFT JOIN users r ON r.id = i.recipient_id
    """

    def get(self, invite_id: int) -> Optional[dict[str, Any]]:
        with self._connect() as conn:
            row = conn.execute(
                f'{self._SELECT_INVITES} WHERE i.id = ?',
                (int(invite_id),),
            ).fetchone()
        return self._format_row(row) if row else None

    def list_for_user(self, user_id: int) -> dict[str, Any]:
        """Incoming and outgoing invites for *user_id*, plus badge counts."""

        uid = int(user_id)
        with self._connect() as conn:
            in_rows = conn.execute(
                f'{self._SELECT_INVITES} '
                'WHERE i.recipient_id = ? AND i.status != ? '
                'ORDER BY CASE WHEN i.status = ? THEN 0 ELSE 1 END, '
                'i.id DESC LIMIT 100',
                (uid, STATUS_CANCELLED, STATUS_PENDING),
            ).fetchall()
            out_rows = conn.execute(
                f'{self._SELECT_INVITES} '
                'WHERE i.sender_id = ? AND i.status != ? '
                'ORDER BY i.id DESC LIMIT 100',
                (uid, STATUS_CANCELLED),
            ).fetchall()
        incoming = [self._format_row(r) for r in in_rows]
        outgoing = [self._format_row(r) for r in out_rows]
        unread_count = sum(1 for inv in incoming if inv['unread'])
        pending_count = sum(
            1 for inv in incoming if inv['status'] == STATUS_PENDING
        )
        return {
            'incoming': incoming,
            'outgoing': outgoing,
            'unread_count': unread_count,
            'pending_count': pending_count,
        }

    def search_peers(
        self, user_id: int, query: str = '', limit: int = 8
    ) -> list[dict[str, Any]]:
        """Search other users by username without exposing the full user directory."""

        uid = int(user_id)
        clean = str(query or '').strip().lstrip('@').strip().lower()
        alnum_count = sum(1 for ch in clean if ch.isalnum())
        if len(clean) < 2 or alnum_count < 2:
            return []
        escaped = (
            clean.replace('\\', '\\\\')
            .replace('%', '\\%')
            .replace('_', '\\_')
        )
        max_rows = max(1, min(int(limit or 8), 15))
        with self._connect() as conn:
            rows = conn.execute(
                'SELECT id, username, display_name, prefs_json, '
                'avatar_ext, avatar_url, avatar_updated_at '
                'FROM users '
                "WHERE id != ? AND LOWER(username) LIKE ? ESCAPE '\\' "
                'ORDER BY CASE '
                'WHEN LOWER(username) = ? THEN 0 '
                "WHEN LOWER(username) LIKE ? ESCAPE '\\' THEN 1 "
                'ELSE 2 END, username COLLATE NOCASE '
                'LIMIT ?',
                (uid, f'%{escaped}%', clean, f'{escaped}%', max_rows),
            ).fetchall()
        peers: list[dict[str, Any]] = []
        for row in rows:
            summary = _user_summary(
                int(row['id']),
                str(row['username'] or ''),
                str(row['display_name'] or ''),
                str(row['avatar_ext'] or ''),
                str(row['avatar_url'] or ''),
                str(row['avatar_updated_at'] or ''),
            )
            summary['accepts_invites'] = _accepts_invites(
                str(row['prefs_json'] or '{}')
            )
            peers.append(summary)
        return peers

    def list_peers(
        self, user_id: int, query: str = ''
    ) -> list[dict[str, Any]]:
        """Search invite peers by username query (never enumerates all users)."""

        return self.search_peers(user_id, query)

    def create_invite(
        self,
        sender_id: int,
        *,
        recipient_id: Optional[int] = None,
        recipient_username: str = '',
        kind: str = INVITE_KIND_BLEND,
        title: str = '',
        message: str = '',
        blend_id: str = '',
    ) -> dict[str, Any]:
        """Send an invite from *sender_id* to another user on the server."""

        clean_kind = str(kind or INVITE_KIND_BLEND).strip().lower()
        if clean_kind not in INVITE_KINDS:
            raise InviteError('Unknown invite type', 400)
        clean_title = ' '.join(str(title or '').split())[:MAX_TITLE_LENGTH]
        clean_msg = ' '.join(str(message or '').split())[:MAX_MESSAGE_LENGTH]
        clean_blend = str(blend_id or '').strip()[:64]
        uname = str(recipient_username or '').strip().lstrip('@')

        with self._lock, self._connect() as conn:
            sender = conn.execute(
                'SELECT id, username, display_name FROM users WHERE id = ?',
                (int(sender_id),),
            ).fetchone()
            if sender is None:
                raise InviteError('Sender account not found', 404)

            target = None
            if recipient_id is not None and int(recipient_id) > 0:
                target = conn.execute(
                    'SELECT id, username, display_name, prefs_json '
                    'FROM users WHERE id = ?',
                    (int(recipient_id),),
                ).fetchone()
            elif uname:
                target = conn.execute(
                    'SELECT id, username, display_name, prefs_json '
                    'FROM users WHERE username = ? COLLATE NOCASE',
                    (uname,),
                ).fetchone()
            if target is None:
                raise InviteError('User not found', 404)

            target_id = int(target['id'])
            if target_id == int(sender_id):
                raise InviteError('You cannot send an invite to yourself', 400)
            if not _accepts_invites(str(target['prefs_json'] or '{}')):
                raise InviteError(
                    'This user is not accepting Blend invites right now',
                    403,
                )

            if clean_blend:
                blend_table = conn.execute(
                    "SELECT 1 FROM sqlite_master WHERE type = 'table' AND name = 'blends'"
                ).fetchone()
                if blend_table is not None:
                    blend_row = conn.execute(
                        'SELECT name FROM blends WHERE id = ?',
                        (clean_blend,),
                    ).fetchone()
                    if blend_row is None:
                        raise InviteError('Blend not found', 404)
                    member_rows = conn.execute(
                        'SELECT user_id FROM blend_members WHERE blend_id = ?',
                        (clean_blend,),
                    ).fetchall()
                    member_ids = {int(r['user_id']) for r in member_rows}
                    if int(sender_id) not in member_ids:
                        raise InviteError(
                            'Only Blend members can invite others', 403
                        )
                    if target_id in member_ids:
                        raise InviteError(
                            'This user is already in the Blend', 409
                        )
                    if len(member_ids) >= 10:
                        raise InviteError(
                            'A Blend can have at most 10 participants', 409
                        )
                    if not clean_title:
                        clean_title = str(blend_row['name'] or '')[
                            :MAX_TITLE_LENGTH
                        ]

            existing = conn.execute(
                'SELECT id FROM user_invites '
                'WHERE sender_id = ? AND recipient_id = ? '
                'AND kind = ? AND blend_id = ? AND status = ?',
                (
                    int(sender_id),
                    target_id,
                    clean_kind,
                    clean_blend,
                    STATUS_PENDING,
                ),
            ).fetchone()
            if existing is not None:
                raise InviteError(
                    'An invite is already pending for this user', 409
                )

            if not clean_title:
                s_name = str(sender['display_name'] or sender['username'])
                r_name = str(target['display_name'] or target['username'])
                clean_title = f'{s_name} + {r_name}'[:MAX_TITLE_LENGTH]

            cur = conn.execute(
                """INSERT INTO user_invites
                   (kind, sender_id, recipient_id, blend_id, title, message,
                    status, read_at, created_at)
                   VALUES (?, ?, ?, ?, ?, ?, ?, NULL, ?)""",
                (
                    clean_kind,
                    int(sender_id),
                    target_id,
                    clean_blend,
                    clean_title,
                    clean_msg,
                    STATUS_PENDING,
                    _now(),
                ),
            )
            invite_id = int(cur.lastrowid or 0)
        created = self.get(invite_id)
        if created is None:
            raise InviteError('Could not create invite', 500)
        return created

    def mark_read(
        self, user_id: int, invite_ids: Optional[list[int]] = None
    ) -> int:
        """Mark unread incoming invites as read; return remaining unread count."""

        uid = int(user_id)
        stamp = _now()
        with self._lock, self._connect() as conn:
            if invite_ids:
                clean_ids = [int(i) for i in invite_ids if int(i) > 0]
                if clean_ids:
                    placeholders = ','.join('?' for _ in clean_ids)
                    conn.execute(
                        f'UPDATE user_invites SET read_at = ? '
                        f'WHERE recipient_id = ? AND read_at IS NULL '
                        f'AND id IN ({placeholders})',
                        (stamp, uid, *clean_ids),
                    )
            else:
                conn.execute(
                    'UPDATE user_invites SET read_at = ? '
                    'WHERE recipient_id = ? AND read_at IS NULL',
                    (stamp, uid),
                )
            row = conn.execute(
                'SELECT COUNT(*) AS n FROM user_invites '
                'WHERE recipient_id = ? AND status != ? AND read_at IS NULL',
                (uid, STATUS_CANCELLED),
            ).fetchone()
        return int(row['n']) if row else 0

    def respond(
        self, user_id: int, invite_id: int, action: str
    ) -> dict[str, Any]:
        """Accept or decline a pending incoming invite."""

        clean_action = str(action or '').strip().lower()
        if clean_action not in {'accept', 'decline'}:
            raise InviteError("Action must be 'accept' or 'decline'", 400)
        new_status = (
            STATUS_ACCEPTED if clean_action == 'accept' else STATUS_DECLINED
        )
        uid = int(user_id)
        stamp = _now()

        with self._lock, self._connect() as conn:
            row = conn.execute(
                'SELECT * FROM user_invites WHERE id = ?',
                (int(invite_id),),
            ).fetchone()
            if row is None or int(row['recipient_id']) != uid:
                raise InviteError('Invite not found', 404)
            if row['status'] == STATUS_CANCELLED:
                raise InviteError('Invite was cancelled', 409)
            if row['status'] != STATUS_PENDING:
                raise InviteError('Invite has already been answered', 409)
            conn.execute(
                'UPDATE user_invites '
                'SET status = ?, responded_at = ?, '
                'read_at = COALESCE(read_at, ?) '
                'WHERE id = ?',
                (new_status, stamp, stamp, int(invite_id)),
            )
        updated = self.get(int(invite_id))
        if updated is None:
            raise InviteError('Invite not found', 404)
        return updated

    def delete_or_cancel(
        self, user_id: int, invite_id: int
    ) -> dict[str, Any]:
        """Cancel a pending outgoing invite, or dismiss a finished invite."""

        uid = int(user_id)
        with self._lock, self._connect() as conn:
            row = conn.execute(
                'SELECT * FROM user_invites WHERE id = ?',
                (int(invite_id),),
            ).fetchone()
            if row is None:
                raise InviteError('Invite not found', 404)
            is_sender = int(row['sender_id']) == uid
            is_recipient = int(row['recipient_id']) == uid
            if not (is_sender or is_recipient):
                raise InviteError('Invite not found', 404)
            conn.execute(
                'DELETE FROM user_invites WHERE id = ?',
                (int(invite_id),),
            )
        return {'id': int(invite_id), 'deleted': True}

    def remove_user(self, user_id: int) -> None:
        uid = int(user_id)
        with self._lock, self._connect() as conn:
            conn.execute(
                'DELETE FROM user_invites '
                'WHERE sender_id = ? OR recipient_id = ?',
                (uid, uid),
            )
