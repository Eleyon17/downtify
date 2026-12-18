import { afterEach, describe, expect, it } from 'vitest'

const KEY = 'downtify-recent-contexts'
const store = {}
globalThis.localStorage = {
  getItem: (key) => (key in store ? store[key] : null),
  setItem: (key, value) => {
    store[key] = String(value)
  },
  removeItem: (key) => {
    delete store[key]
  },
}

const { useHistory } = await import('../model/history')

describe('history', () => {
  afterEach(() => {
    localStorage.removeItem(KEY)
    useHistory().recent.value = []
  })

  it('rewrites a renamed playlist in Jump back in', () => {
    const history = useHistory()
    history.remember({
      type: 'playlist',
      title: 'tesdte',
      route: { name: 'Playlist', query: { name: 'tesdte' } },
      cover: '/cover?file=a.mp3',
    })
    history.retitlePlaylist('tesdte', 'Late night')
    expect(history.recent.value).toHaveLength(1)
    expect(history.recent.value[0]).toMatchObject({
      title: 'Late night',
      route: { name: 'Playlist', query: { name: 'Late night' } },
    })
    const stored = JSON.parse(localStorage.getItem(KEY))
    expect(stored[0].title).toBe('Late night')
  })

  it('remembers album contexts with covers', () => {
    const history = useHistory()
    history.remember({
      type: 'album',
      title: '1989',
      subtitle: 'Taylor Swift',
      cover: '/cover?file=1989.mp3',
      route: { name: 'Album', query: { artist: 'Taylor Swift', title: '1989' } },
    })
    expect(history.recent.value).toHaveLength(1)
    expect(history.recent.value[0]).toMatchObject({
      type: 'album',
      title: '1989',
      subtitle: 'Taylor Swift',
      cover: '/cover?file=1989.mp3',
    })
  })

  it('retains the last 100 played library tracks with most recent first', () => {
    const history = useHistory()
    history.recentTracks.value = []
    for (let i = 1; i <= 115; i += 1) {
      history.rememberTrack({
        file: `artist/track-${i}.flac`,
        title: `Track ${i}`,
        artist: 'Artist',
      })
    }
    expect(history.recentTracks.value).toHaveLength(100)
    expect(history.recentTracks.value[0].title).toBe('Track 115')
    expect(history.recentTracks.value[99].title).toBe('Track 16')
  })
})
