"""Duo & Group Blends (2-10 participants), algorithmic curation, attribution,
Taste Match story cards, daily refresh checks, and Web + Mobile Blend routes."""

from __future__ import annotations

import asyncio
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
    blend = store.blends.create_or_join_from_invite(
        store.invites.respond(sam['id'], inv['id'], 'accept')
    )

    curated = curate_blend(
        blend['id'],
        blend['name'],
        store.blends.load_curation_members(blend['id']),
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
    assert attrs['Daft Punk - One More Time.mp3']['category'] == CATEGORY_OVERLAP
    assert set(attrs['Daft Punk - One More Time.mp3']['user_ids']) == {
        alex['id'],
        sam['id'],
    }
    assert attrs['Daft Punk - Digital Love.mp3']['category'] == CATEGORY_OVERLAP
    assert attrs['Justice - D.A.N.C.E.mp3']['category'] == CATEGORY_BRIDGE
    assert attrs['Justice - D.A.N.C.E.mp3']['user_ids'] == [alex['id']]
    assert attrs['Fleetwood Mac - Dreams.mp3']['category'] == CATEGORY_BRIDGE
    assert attrs['Fleetwood Mac - Dreams.mp3']['user_ids'] == [sam['id']]
    assert attrs['Air - La Femme dArgent.mp3']['category'] == CATEGORY_DISCOVERY
    assert saved['uniting_track']['file'] == 'Daft Punk - One More Time.mp3'

    store.users.set_preferences(
        sam['id'], {'blend_share_listening_activity': False}
    )
    curated_priv = curate_blend(
        blend['id'],
        blend['name'],
        store.blends.load_curation_members(blend['id']),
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
    blend = store.blends.create_or_join_from_invite(
        store.invites.respond(users[1]['id'], first_inv['id'], 'accept')
    )
    blend_id = blend['id']

    for extra in users[2:MAX_BLEND_MEMBERS]:
        inv = store.invites.create_invite(
            users[0]['id'], recipient_id=extra['id'], blend_id=blend_id
        )
        blend = store.blends.create_or_join_from_invite(
            store.invites.respond(extra['id'], inv['id'], 'accept')
        )

    assert blend['member_count'] == MAX_BLEND_MEMBERS
    assert blend['can_invite_more'] is False

    with pytest.raises(InviteError) as cap_err:
        store.invites.create_invite(
            users[0]['id'],
            recipient_id=users[MAX_BLEND_MEMBERS]['id'],
            blend_id=blend_id,
        )
    assert cap_err.value.status_code == 409

    assert blend_id in store.blends.stale_blend_ids('2026-12-25')
    store.blends.save_curation(
        blend_id,
        {'taste_match': 82, 'story': {'taste_match': 82}, 'tracks': []},
        refreshed_day='2026-12-25',
    )
    assert blend_id not in store.blends.stale_blend_ids('2026-12-25')
    assert blend_id in store.blends.stale_blend_ids('2026-12-26')

    assert (
        store.blends.rename(blend_id, users[5]['id'], 'Night Shift 10')['name']
        == 'Night Shift 10'
    )
    assert store.blends.leave(blend_id, users[0]['id'])['deleted'] is False
    assert store.blends.get_for_user(blend_id, users[0]['id']) is None
    assert store.blends.get_for_user(blend_id, users[1]['id']) is not None

    link = store.blends.create_invite_link(users[0]['id'], title='Link Blend')
    assert link['token'].startswith('blj_')
    join_url = 'https://downtify.local/?blend_join=' + link['token']
    joined_duo = store.blends.accept_invite_link(join_url, users[1]['id'])
    assert joined_duo['member_count'] == 2
    assert joined_duo['name'] == 'Link Blend'
    joined_trio = store.blends.accept_invite_link(link['token'], users[2]['id'])
    assert joined_trio['id'] == joined_duo['id']
    assert joined_trio['member_count'] == 3


@pytest.fixture
def client(tmp_path: Path, monkeypatch: pytest.MonkeyPatch) -> TestClient:
    monkeypatch.setenv('KORD_BLEND_EXTERNAL_DISCOVERY', '0')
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

    invite_id = client.post(
        '/api/me/invites',
        json={'recipient_id': sam['id'], 'title': 'Studio Blend'},
    ).json()['invite']['id']

    _sam_dev, sam_token = api.state.auth.create_device(
        'Sam Pixel', 'android', user_id=sam['id']
    )
    sam_headers = {'Authorization': f'Bearer {sam_token}'}

    created_blend = client.post(
        f'/api/v1/me/invites/{invite_id}/respond',
        json={'action': 'accept'},
        headers=sam_headers,
    ).json()['blend']
    assert created_blend is not None
    blend_id = created_blend['id']
    assert created_blend['name'] == 'Studio Blend'

    assert any(
        p.get('blend') and p.get('blend_id') == blend_id
        for p in client.get('/playlists').json()
    )
    assert any(
        p.get('blend') and p.get('blend_id') == blend_id
        for p in client.get('/api/v1/playlists', headers=sam_headers).json()
    )

    _riley_dev, riley_token = api.state.auth.create_device(
        'Riley Phone', 'android', user_id=riley['id']
    )
    assert (
        client.get(
            f'/api/v1/blends/{blend_id}',
            headers={'Authorization': f'Bearer {riley_token}'},
        ).status_code
        == 404
    )

    assert (
        client.patch(
            f'/api/v1/blends/{blend_id}',
            json={'name': 'Late Night Duo'},
            headers=sam_headers,
        ).json()['blend']['name']
        == 'Late Night Duo'
    )
    # Non-admin users cannot manually trigger Blend refreshes; admins can.
    assert (
        client.post(
            f'/api/v1/blends/{blend_id}/refresh', headers=sam_headers
        ).status_code
        == 403
    )
    assert (
        client.post(f'/api/blends/{blend_id}/refresh').status_code
        == 200
    )

    # Blend playlists never return manual suggestions and reject manual track edits.
    assert (
        client.get(
            '/api/playlists/suggestions',
            params={'name': 'Late Night Duo'},
        ).json()['suggestions']
        == []
    )
    assert (
        client.get(
            '/api/v1/playlists/Late Night Duo/suggestions',
            headers=sam_headers,
        ).json()['suggestions']
        == []
    )
    assert (
        client.post(
            '/api/playlists/tracks/add',
            json={
                'playlist_name': 'Late Night Duo',
                'file': 'Daft Punk - One More Time.mp3',
            },
        ).status_code
        == 403
    )
    assert (
        client.post(
            '/api/v1/playlists/Late Night Duo/tracks',
            json={'song_id': 'yt_demo_1', 'title': 'Demo', 'artist': 'Artist'},
            headers=sam_headers,
        ).status_code
        == 403
    )

    assert (
        client.post(
            f'/api/v1/blends/{blend_id}/leave', headers=sam_headers
        ).json()['deleted']
        is True
    )
    assert client.get('/api/blends').json()['blends'] == []


def test_blend_external_discovery_downloads_outside_library_songs(
    client: TestClient, monkeypatch: pytest.MonkeyPatch
) -> None:
    assert api.state.auth is not None
    sam = api.state.auth.users.create('sam', PASSWORD)
    _sign_in(client)

    inv = api.state.auth.invites.create_invite(
        1, recipient_id=sam['id'], title='Discovery Duo'
    )
    blend = api.state.auth.blends.create_or_join_from_invite(
        api.state.auth.invites.respond(sam['id'], inv['id'], 'accept')
    )
    blend_id = str(blend['id'])
    members = api.state.auth.blends.load_curation_members(blend_id)

    curated = curate_blend(
        blend_id,
        blend['name'],
        members,
        _sample_catalog()[:2],
        likes_by_user={
            1: {'Daft Punk - One More Time.mp3'},
            sam['id']: {'Daft Punk - Digital Love.mp3'},
        },
        playback_by_user={
            1: [
                {
                    'at': '2026-12-28T10:00:00+00:00',
                    'file': '',
                    'artist': 'Modjo',
                    'title': 'Lady (Hear Me Tonight)',
                }
            ],
            sam['id']: [
                {
                    'at': '2026-12-28T11:00:00+00:00',
                    'file': '',
                    'artist': 'Stardust',
                    'title': 'Music Sounds Better With You',
                }
            ],
        },
    )
    api.state.auth.blends.save_curation(
        blend_id, curated, refreshed_day='2026-12-29'
    )

    seed_tracks, seed_artists, member_artists, known, target_count = (
        api._build_blend_external_plan(
            members=members,
            curated=curated,
            entries=_sample_catalog()[:2],
            likes_by_user={
                1: {'Daft Punk - One More Time.mp3'},
                sam['id']: {'Daft Punk - Digital Love.mp3'},
            },
            playback_by_user={
                1: [{'artist': 'Modjo', 'title': 'Lady'}],
                sam['id']: [{'artist': 'Stardust', 'title': 'Music'}],
            },
            discover_by_user={},
            owned_by_user={},
        )
    )
    assert len(seed_tracks) >= 2
    assert target_count >= 6

    def _fake_similar(
        artist: str,
        title: str,
        *,
        limit: int = 14,
        use_cache: bool = True,
    ) -> list[dict]:
        _ = (title, limit, use_cache)
        if artist == 'Modjo':
            return [
                {
                    'song_id': 'yt_shared_1',
                    'name': 'Music Sounds Better With You',
                    'artists': ['Stardust'],
                    'album_name': 'Roule',
                    'url': 'https://music.youtube.com/watch?v=yt_shared_1',
                },
                {
                    'song_id': 'yt_disc_1',
                    'name': 'Chillin',
                    'artists': ['Modjo'],
                    'album_name': 'Modjo',
                    'url': 'https://music.youtube.com/watch?v=yt_disc_1',
                },
            ]
        return [
            {
                'song_id': 'yt_disc_2',
                'name': 'Voyager',
                'artists': ['Parcels'],
                'album_name': 'Day/Night',
                'url': 'https://music.youtube.com/watch?v=yt_disc_2',
            }
        ]

    dl_dir = api.library_context().download_dir

    async def _fake_run_download(
        song: dict, job_id: str, user_id: int = 0
    ) -> str:
        _ = (job_id, user_id)
        fname = f"{song.get('artist') or 'Artist'} - {song.get('name')}.mp3"
        (dl_dir / fname).write_bytes(b'ID3')
        return fname

    monkeypatch.setattr(api, 'fetch_seed_similar', _fake_similar)
    monkeypatch.setattr(
        api,
        '_song_from_download_request',
        lambda url, hints: {
            'name': hints.get('name'),
            'artist': hints.get('artist'),
            'artists': hints.get('artists') or [],
            'url': url,
        },
    )
    monkeypatch.setattr(api, '_register_job', lambda *a, **kw: 'job_test')
    monkeypatch.setattr(api, '_run_download', _fake_run_download)

    asyncio.run(
        api._discover_external_blend_tracks(
            blend_id=blend_id,
            blend_name=blend['name'],
            seed_tracks=seed_tracks,
            seed_artists=seed_artists,
            member_artists=member_artists,
            known=known,
            target_count=4,
        )
    )

    updated = api.state.auth.blends.get(blend_id)
    assert updated is not None
    assert updated['track_count'] == 5
    attrs = updated['attributions']
    assert (
        attrs['Stardust - Music Sounds Better With You.mp3']['category']
        == CATEGORY_OVERLAP
    )
    assert set(
        attrs['Stardust - Music Sounds Better With You.mp3']['user_ids']
    ) == {1, sam['id']}
    assert attrs['Parcels - Voyager.mp3']['category'] == CATEGORY_DISCOVERY
