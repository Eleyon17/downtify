"""Duo & Group Blends (2-10 participants), algorithmic curation, attribution,
Taste Match story cards, daily refresh checks, and Web + Mobile Blend routes."""

from __future__ import annotations

from pathlib import Path

import pytest
from starlette.testclient import TestClient

import main
from downtify import api
from downtify.activity import NowPlaying
from downtify.auth import AuthStore
from downtify.blends import (
    CATEGORY_BRIDGE,
    CATEGORY_DISCOVERY,
    CATEGORY_OVERLAP,
    MAX_BLEND_MEMBERS,
    curate_blend,
)
from downtify.invites import InviteError
from downtify.users import DEFAULT_PASSWORD

PASSWORD = 'correct horse battery'


def _sample_catalog() -> list[dict]:
    return [
        {
            'file': 'Daft Punk - One More Time.mp3',
            'title': 'One More Time',
            'artist': 'Daft Punk',
            'album': 'Discovery',
            'genre': 'Electronic',
            'duration': 320.0,
        },
        {
            'file': 'Daft Punk - Digital Love.mp3',
            'title': 'Digital Love',
            'artist': 'Daft Punk',
            'album': 'Discovery',
            'genre': 'Electronic',
            'duration': 301.0,
        },
        {
            'file': 'Justice - D.A.N.C.E.mp3',
            'title': 'D.A.N.C.E.',
            'artist': 'Justice',
            'album': 'Cross',
            'genre': 'Electronic',
            'duration': 242.0,
        },
        {
            'file': 'Fleetwood Mac - Dreams.mp3',
            'title': 'Dreams',
            'artist': 'Fleetwood Mac',
            'album': 'Rumours',
            'genre': 'Classic Rock',
            'duration': 257.0,
        },
        {
            'file': 'Tame Impala - Let It Happen.mp3',
            'title': 'Let It Happen',
            'artist': 'Tame Impala',
            'album': 'Currents',
            'genre': 'Electronic / Psych Rock',
            'duration': 467.0,
        },
        {
            'file': 'Air - La Femme dArgent.mp3',
            'title': "La Femme d'Argent",
            'artist': 'Air',
            'album': 'Moon Safari',
            'genre': 'Electronic',
            'duration': 430.0,
        },
        {
            'file': 'Khruangbin - Time (You and I).mp3',
            'title': 'Time (You and I)',
            'artist': 'Khruangbin',
            'album': 'Con Todo El Mundo',
            'genre': 'Funk / Soul',
            'duration': 342.0,
        },
    ]


def test_curation_overlap_bridge_discovery_and_privacy(tmp_path: Path) -> None:
    store = AuthStore(tmp_path / 'auth.db', tmp_path / '.secret')
    alex = store.users.create('alex', PASSWORD)
    sam = store.users.create('sam', PASSWORD)

    inv = store.invites.create_invite(
        alex['id'], recipient_id=sam['id'], title='Alex + Sam'
    )
    accepted = store.invites.respond(sam['id'], inv['id'], 'accept')
    blend = store.blends.create_or_join_from_invite(accepted)
    members = store.blends.load_curation_members(blend['id'])

    curated = curate_blend(
        blend['id'],
        blend['name'],
        members,
        _sample_catalog(),
        likes_by_user={
            alex['id']: {
                'Daft Punk - One More Time.mp3',
                'Justice - D.A.N.C.E.mp3',
            },
            sam['id']: {
                'Daft Punk - One More Time.mp3',
                'Fleetwood Mac - Dreams.mp3',
            },
        },
        playback_by_user={
            alex['id']: [
                {
                    'at': '2026-12-20T12:00:00+00:00',
                    'file': 'Justice - D.A.N.C.E.mp3',
                    'artist': 'Justice',
                    'title': 'D.A.N.C.E.',
                }
            ],
            sam['id']: [
                {
                    'at': '2026-12-21T15:00:00+00:00',
                    'file': 'Daft Punk - Digital Love.mp3',
                    'artist': 'Daft Punk',
                    'title': 'Digital Love',
                }
            ],
        },
    )

    saved = store.blends.save_curation(
        blend['id'], curated, refreshed_day='2026-12-25'
    )
    assert saved is not None
    assert saved['taste_match'] >= 55
    assert saved['track_count'] == len(_sample_catalog())

    attrs = saved['attributions']
    # Shared liked song is categorized as overlap and attributed to both users.
    overlap_song = attrs['Daft Punk - One More Time.mp3']
    assert overlap_song['category'] == CATEGORY_OVERLAP
    assert set(overlap_song['user_ids']) == {alex['id'], sam['id']}

    # Shared artist (Daft Punk) also pulls Digital Love into overlap.
    assert attrs['Daft Punk - Digital Love.mp3']['category'] == CATEGORY_OVERLAP

    # Single-member favorites become Bridge tracks attributed to that member.
    assert attrs['Justice - D.A.N.C.E.mp3']['category'] == CATEGORY_BRIDGE
    assert attrs['Justice - D.A.N.C.E.mp3']['user_ids'] == [alex['id']]
    assert attrs['Fleetwood Mac - Dreams.mp3']['category'] == CATEGORY_BRIDGE
    assert attrs['Fleetwood Mac - Dreams.mp3']['user_ids'] == [sam['id']]

    # Unplayed library tracks in shared genres become Discovery tracks.
    assert attrs['Air - La Femme dArgent.mp3']['category'] == CATEGORY_DISCOVERY
    assert saved['uniting_track']['file'] == 'Daft Punk - One More Time.mp3'

    # Turning off blend_share_listening_activity stops private play history from pulling tracks.
    store.users.set_preferences(
        sam['id'], {'blend_share_listening_activity': False}
    )
    members_priv = store.blends.load_curation_members(blend['id'])
    curated_priv = curate_blend(
        blend['id'],
        blend['name'],
        members_priv,
        _sample_catalog(),
        likes_by_user={alex['id']: {'Justice - D.A.N.C.E.mp3'}, sam['id']: set()},
        playback_by_user={
            sam['id']: [
                {
                    'at': '2026-12-22T10:00:00+00:00',
                    'file': 'Fleetwood Mac - Dreams.mp3',
                    'artist': 'Fleetwood Mac',
                    'title': 'Dreams',
                }
            ]
        },
    )
    by_file = {t['filename']: t for t in curated_priv['tracks']}
    assert not (
        by_file['Fleetwood Mac - Dreams.mp3']['category'] == CATEGORY_BRIDGE
        and by_file['Fleetwood Mac - Dreams.mp3']['user_ids'] == [sam['id']]
    )


def test_group_blend_cap_daily_staleness_rename_and_leave(
    tmp_path: Path,
) -> None:
    store = AuthStore(tmp_path / 'auth.db', tmp_path / '.secret')
    users = [
        store.users.create(f'listener{i}', PASSWORD)
        for i in range(1, MAX_BLEND_MEMBERS + 2)
    ]

    first_inv = store.invites.create_invite(
        users[0]['id'], recipient_id=users[1]['id'], title='Crew Blend'
    )
    acc = store.invites.respond(users[1]['id'], first_inv['id'], 'accept')
    blend = store.blends.create_or_join_from_invite(acc)
    blend_id = blend['id']

    # Grow the Group Blend up to 10 participants.
    for extra in users[2:MAX_BLEND_MEMBERS]:
        inv = store.invites.create_invite(
            users[0]['id'], recipient_id=extra['id'], blend_id=blend_id
        )
        ans = store.invites.respond(extra['id'], inv['id'], 'accept')
        blend = store.blends.create_or_join_from_invite(ans)

    assert blend['member_count'] == MAX_BLEND_MEMBERS
    assert blend['can_invite_more'] is False

    # 11th participant invite is rejected with 409.
    with pytest.raises(InviteError) as cap_err:
        store.invites.create_invite(
            users[0]['id'],
            recipient_id=users[MAX_BLEND_MEMBERS]['id'],
            blend_id=blend_id,
        )
    assert cap_err.value.status_code == 409

    # Daily refresh detection identifies Blends not yet refreshed today.
    assert blend_id in store.blends.stale_blend_ids('2026-12-25')
    store.blends.save_curation(
        blend_id,
        {'taste_match': 82, 'story': {'taste_match': 82}, 'tracks': []},
        refreshed_day='2026-12-25',
    )
    assert blend_id not in store.blends.stale_blend_ids('2026-12-25')
    assert blend_id in store.blends.stale_blend_ids('2026-12-26')

    # Any participant can rename the Blend.
    renamed = store.blends.rename(blend_id, users[5]['id'], 'Night Shift 10')
    assert renamed['name'] == 'Night Shift 10'

    # Leaving revokes access only for the leaver while >=2 participants remain.
    left = store.blends.leave(blend_id, users[0]['id'])
    assert left['deleted'] is False
    assert store.blends.get_for_user(blend_id, users[0]['id']) is None
    assert store.blends.get_for_user(blend_id, users[1]['id']) is not None

    # Shareable 7-day invite link creates a new Blend on first join and grows to a Group Blend.
    link = store.blends.create_invite_link(users[0]['id'], title='Link Blend')
    assert link['token'].startswith('blj_')
    joined_duo = store.blends.accept_invite_link(
        f"https://downtify.local/?blend_join={link['token']}",
        users[1]['id'],
    )
    assert joined_duo['member_count'] == 2
    assert joined_duo['name'] == 'Link Blend'

    joined_trio = store.blends.accept_invite_link(link['token'], users[2]['id'])
    assert joined_trio['id'] == joined_duo['id']
    assert joined_trio['member_count'] == 3


@pytest.fixture
def client(tmp_path: Path, monkeypatch: pytest.MonkeyPatch) -> TestClient:
    web = tmp_path / 'web'
    web.mkdir()
    (web / 'index.html').write_text('<html>Downtify</html>')
    dl_dir = tmp_path / 'downloads'
    dl_dir.mkdir()
    monkeypatch.setattr(main, 'DOWNLOAD_DIR', dl_dir)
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


def test_http_and_mobile_blend_lifecycle(client: TestClient) -> None:
    assert api.state.auth is not None
    sam = api.state.auth.users.create('sam', PASSWORD)
    riley = api.state.auth.users.create('riley', PASSWORD)
    _sign_in(client)

    sent = client.post(
        '/api/me/invites',
        json={'recipient_id': sam['id'], 'title': 'Studio Blend'},
    )
    assert sent.status_code == 200
    invite_id = sent.json()['invite']['id']

    _sam_dev, sam_token = api.state.auth.create_device(
        'Sam Pixel', 'android', user_id=sam['id']
    )
    sam_headers = {'Authorization': f'Bearer {sam_token}'}

    # Accepting on mobile creates & curates the Blend immediately.
    acc = client.post(
        f'/api/v1/me/invites/{invite_id}/respond',
        json={'action': 'accept'},
        headers=sam_headers,
    )
    assert acc.status_code == 200
    created_blend = acc.json()['blend']
    assert created_blend is not None
    blend_id = created_blend['id']
    assert created_blend['name'] == 'Studio Blend'

    # Blend appears in both Web GET /playlists and Mobile GET /api/v1/playlists.
    web_pls = client.get('/playlists').json()
    assert any(p.get('blend') and p.get('blend_id') == blend_id for p in web_pls)

    mob_pls = client.get('/api/v1/playlists', headers=sam_headers).json()
    assert any(p.get('blend') and p.get('blend_id') == blend_id for p in mob_pls)

    # Non-member cannot open or list the private Blend.
    _riley_dev, riley_token = api.state.auth.create_device(
        'Riley Phone', 'android', user_id=riley['id']
    )
    riley_headers = {'Authorization': f'Bearer {riley_token}'}
    assert (
        client.get(
            f'/api/v1/blends/{blend_id}', headers=riley_headers
        ).status_code
        == 404
    )

    # Sam renames and refreshes the Blend on mobile.
    ren = client.patch(
        f'/api/v1/blends/{blend_id}',
        json={'name': 'Late Night Duo'},
        headers=sam_headers,
    )
    assert ren.status_code == 200
    assert ren.json()['blend']['name'] == 'Late Night Duo'

    ref = client.post(
        f'/api/v1/blends/{blend_id}/refresh', headers=sam_headers
    )
    assert ref.status_code == 200

    # Sam leaves the Duo Blend -> cleaned up for both.
    left = client.post(
        f'/api/v1/blends/{blend_id}/leave', headers=sam_headers
    )
    assert left.status_code == 200
    assert left.json()['deleted'] is True
    assert client.get('/api/blends').json()['blends'] == []
