"""Profile photos, invite preferences and user-to-user Blend invites."""

from __future__ import annotations

import base64
import struct
import zlib
from pathlib import Path

import pytest
from starlette.testclient import TestClient

import main
from downtify import api
from downtify.activity import NowPlaying
from downtify.invites import InviteError, InviteStore
from downtify.users import DEFAULT_PASSWORD, UserError, UserStore

PASSWORD = 'correct horse battery'


def _make_png(width: int = 24, height: int = 24) -> bytes:
    def chunk(tag: bytes, data: bytes) -> bytes:
        crc = zlib.crc32(tag + data) & 0xFFFFFFFF
        return (
            struct.pack('>I', len(data))
            + tag
            + data
            + struct.pack('>I', crc)
        )

    raw = b''.join(b'\x00' + b'\x22\x88\xcc' * width for _ in range(height))
    return (
        b'\x89PNG\r\n\x1a\n'
        + chunk(b'IHDR', struct.pack('>IIBBBBB', width, height, 8, 2, 0, 0, 0))
        + chunk(b'IDAT', zlib.compress(raw))
        + chunk(b'IEND', b'')
    )


def test_user_avatar_lifecycle_and_validation(tmp_path: Path) -> None:
    users = UserStore(tmp_path / 'auth.db')
    users.ensure_default_admin()
    alex = users.create('alex', PASSWORD)
    assert alex['has_avatar'] is False
    assert alex['avatar_url'] == ''

    with pytest.raises(UserError):
        users.set_avatar_bytes(alex['id'], b'not an image')

    png = _make_png()
    saved = users.set_avatar_bytes(alex['id'], png)
    assert saved['has_avatar'] is True
    assert saved['avatar_version']
    assert saved['avatar_url'].startswith(
        f'/api/users/{alex["id"]}/avatar?v='
    )

    body, mime, ext_url = users.avatar_payload(alex['id'])
    assert body == png
    assert mime == 'image/png'
    assert ext_url == ''

    # Google OAuth does not clobber a custom uploaded profile photo.
    users.update(alex['id'], email='alex@example.com')
    merged = users.authenticate_google(
        google_id='g_alex',
        email='alex@example.com',
        display_name='Alex',
        picture_url='https://example.com/photo.jpg',
    )
    assert merged['has_avatar'] is True
    body_after, mime_after, ext_after = users.avatar_payload(alex['id'])
    assert body_after == png
    assert mime_after == 'image/png'
    assert ext_after == ''

    cleared = users.clear_avatar(alex['id'])
    assert cleared['has_avatar'] is False
    assert cleared['avatar_url'] == ''


def test_invite_store_rules_and_preferences(tmp_path: Path) -> None:
    db = tmp_path / 'auth.db'
    users = UserStore(db)
    invites = InviteStore(db)
    users.ensure_default_admin()
    alex = users.create('alex', PASSWORD)
    sam = users.create('sam', PASSWORD)

    with pytest.raises(InviteError) as self_err:
        invites.create_invite(alex['id'], recipient_id=alex['id'])
    assert self_err.value.status_code == 400

    inv = invites.create_invite(
        alex['id'], recipient_id=sam['id'], message='Blend?'
    )
    assert inv['title'] == 'alex + sam'
    assert inv['status'] == 'pending'
    assert inv['unread'] is True

    with pytest.raises(InviteError) as dup_err:
        invites.create_invite(alex['id'], recipient_id=sam['id'])
    assert dup_err.value.status_code == 409

    listing = invites.list_for_user(sam['id'])
    assert listing['unread_count'] == 1
    assert listing['pending_count'] == 1

    assert invites.mark_read(sam['id']) == 0
    accepted = invites.respond(sam['id'], inv['id'], 'accept')
    assert accepted['status'] == 'accepted'
    assert accepted['unread'] is False

    # Blocking invites via preferences prevents further invites;
    # peer lookup requires a 2+ character username search query.
    users.set_preferences(sam['id'], {'allow_blend_invites': 'nobody'})
    assert invites.list_peers(alex['id']) == []
    assert invites.search_peers(alex['id'], 's') == []
    assert invites.search_peers(alex['id'], '%%') == []
    peers = invites.search_peers(alex['id'], '@sa')
    sam_peer = next(p for p in peers if p['id'] == sam['id'])
    assert sam_peer['accepts_invites'] is False

    with pytest.raises(InviteError) as blocked_err:
        invites.create_invite(alex['id'], recipient_id=sam['id'])
    assert blocked_err.value.status_code == 403


@pytest.fixture
def client(tmp_path: Path, monkeypatch: pytest.MonkeyPatch) -> TestClient:
    web = tmp_path / 'web'
    web.mkdir()
    (web / 'index.html').write_text('<html>Downtify</html>')
    monkeypatch.setattr(main, 'DOWNLOAD_DIR', tmp_path / 'downloads')
    monkeypatch.setattr(main, 'DATABASE_DIR', tmp_path / 'data')
    monkeypatch.setattr(main, 'WEB_GUI_LOCATION', str(web))
    for name in ('auth', 'activity', 'identity', 'downloader', 'settings'):
        monkeypatch.setattr(api.state, name, getattr(api.state, name))
    monkeypatch.setattr(api.state, 'now_playing', NowPlaying())
    return TestClient(main.build_app(), base_url='http://testserver')


def _sign_in(
    client: TestClient, username: str = 'admin', password: str = DEFAULT_PASSWORD
) -> dict:
    res = client.post(
        '/api/auth/login', json={'username': username, 'password': password}
    )
    assert res.status_code == 200, res.text
    return res.json()


def test_http_and_mobile_avatar_and_invite_endpoints(
    client: TestClient,
) -> None:
    assert api.state.auth is not None
    sam = api.state.auth.users.create('sam', PASSWORD)
    _sign_in(client)

    png = _make_png()
    admin_user = client.post(
        '/api/me/avatar',
        content=png,
        headers={'Content-Type': 'image/png'},
    ).json()['user']
    assert admin_user['has_avatar'] is True

    fetched = client.get(f'/api/users/{admin_user["id"]}/avatar')
    assert fetched.status_code == 200
    assert fetched.headers['content-type'] == 'image/png'
    assert fetched.content == png

    # Peers endpoint never lists everyone on empty query, only on 2+ char search.
    assert client.get('/api/me/invites/peers').json()['peers'] == []
    found_peers = client.get('/api/me/invites/peers?q=@sa').json()['peers']
    assert [p['username'] for p in found_peers] == ['sam']

    invite_id = client.post(
        '/api/me/invites',
        json={
            'recipient_id': sam['id'],
            'title': 'Road Trip Blend',
            'message': 'Join in!',
        },
    ).json()['invite']['id']

    mobile = TestClient(client.app, base_url='http://testserver')
    token = mobile.post(
        '/api/auth/token',
        json={
            'username': 'sam',
            'password': PASSWORD,
            'device_name': 'Pixel 9',
            'platform': 'android',
        },
    ).json()['token']
    headers = {'Authorization': f'Bearer {token}'}

    assert (
        mobile.get(
            f'/api/v1/users/{admin_user["id"]}/avatar', headers=headers
        ).status_code
        == 200
    )

    data_url = 'data:image/png;base64,' + base64.b64encode(png).decode()
    assert (
        mobile.post(
            '/api/v1/me/avatar', json={'data_url': data_url}, headers=headers
        ).json()['user']['has_avatar']
        is True
    )

    inbox = mobile.get('/api/v1/me/invites', headers=headers).json()
    assert inbox['unread_count'] == 1
    assert inbox['incoming'][0]['title'] == 'Road Trip Blend'

    accepted = mobile.post(
        f'/api/v1/me/invites/{invite_id}/respond',
        json={'action': 'accept'},
        headers=headers,
    )
    assert accepted.status_code == 200
    assert accepted.json()['invite']['status'] == 'accepted'

    pref_res = mobile.put(
        '/api/v1/me/preferences',
        json={'allow_blend_invites': 'nobody', 'invite_notifications': False},
        headers=headers,
    )
    assert pref_res.status_code == 200
    assert pref_res.json()['allow_blend_invites'] == 'nobody'
    assert (
        client.post(
            '/api/me/invites', json={'recipient_id': sam['id']}
        ).status_code
        == 403
    )
