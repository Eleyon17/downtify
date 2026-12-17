"""Shared SQLite connection tuning."""

from __future__ import annotations

import os
import sqlite3
import threading
from typing import Any

_BUSY_TIMEOUT_MS = 30_000
_MAX_WAL_CACHE = 256
_WAL_LOCK = threading.Lock()
_WAL_READY: dict[str, tuple[int, int]] = {}


class _ClosingConnection(sqlite3.Connection):
    """``sqlite3.Connection`` that also closes itself on ``with`` exit."""

    def __exit__(
        self,
        exc_type: Any,
        exc_val: Any,
        exc_tb: Any,
    ) -> bool:
        try:
            return super().__exit__(exc_type, exc_val, exc_tb)
        finally:
            self.close()


def _needs_wal_pragma(db_path: str) -> bool:
    if not db_path or db_path == ':memory:' or db_path.startswith('file:'):
        return True
    try:
        st = os.stat(db_path)
    except OSError:
        return True
    ident = (int(st.st_ctime_ns), int(st.st_ino))
    with _WAL_LOCK:
        return _WAL_READY.get(db_path) != ident


def _mark_wal_ready(db_path: str) -> None:
    if not db_path or db_path == ':memory:' or db_path.startswith('file:'):
        return
    try:
        st = os.stat(db_path)
    except OSError:
        return
    ident = (int(st.st_ctime_ns), int(st.st_ino))
    with _WAL_LOCK:
        if len(_WAL_READY) >= _MAX_WAL_CACHE and db_path not in _WAL_READY:
            _WAL_READY.clear()
        _WAL_READY[db_path] = ident


def connect_sqlite(
    path: str | os.PathLike[str],
    *,
    row_factory: bool = False,
) -> sqlite3.Connection:
    db_path = os.fspath(path)
    need_wal = _needs_wal_pragma(db_path)
    conn = sqlite3.connect(
        db_path,
        check_same_thread=False,
        factory=_ClosingConnection,
    )
    if row_factory:
        conn.row_factory = sqlite3.Row
    conn.execute(f'PRAGMA busy_timeout={_BUSY_TIMEOUT_MS}')
    if need_wal:
        conn.execute('PRAGMA journal_mode=WAL')
        _mark_wal_ready(db_path)
    return conn
