import { describe, expect, it } from 'vitest'
import {
  blendMemberNames,
  buildAttributionLookup,
  buildBlendInviteUrl,
  extractBlendJoinToken,
  formatShareableStoryText,
  resolveTrackAttribution,
  tasteVibeTranslationKey,
} from '../lib/blends'

describe('blend helpers', () => {
  it('resolves per-track attributions by exact path, normalized slash, and upgraded stem', () => {
    const lookup = buildAttributionLookup({
      'Electronic/Daft Punk - One More Time.mp3': {
        category: 'overlap',
        user_ids: [1, 2],
        users: [
          { id: 1, username: 'alex', display_name: 'Alex' },
          { id: 2, username: 'sam', display_name: 'Sam' },
        ],
      },
    })

    expect(
      resolveTrackAttribution(lookup, {
        file: 'Electronic/Daft Punk - One More Time.mp3',
      })?.category
    ).toBe('overlap')

    expect(
      resolveTrackAttribution(lookup, {
        file: 'Electronic\\Daft Punk - One More Time.flac',
      })?.user_ids
    ).toEqual([1, 2])

    expect(
      resolveTrackAttribution(lookup, { file: 'Unknown/Song.mp3' })
    ).toBeNull()
  })

  it('formats Duo and Group participant names with overflow counter', () => {
    const members = [
      { id: 1, username: 'alex', display_name: 'Alex' },
      { id: 2, username: 'sam', display_name: '' },
      { id: 3, username: 'riley', display_name: 'Riley' },
      { id: 4, username: 'jordan', display_name: 'Jordan' },
    ]
    expect(blendMemberNames(members.slice(0, 2))).toBe('Alex + sam')
    expect(blendMemberNames(members, 3)).toBe('Alex + sam + Riley +1')
  })

  it('maps Taste Match scores and vibe identifiers to translation keys', () => {
    expect(tasteVibeTranslationKey('cosmic_wavelength', 91)).toBe(
      'blend.vibeCosmic'
    )
    expect(tasteVibeTranslationKey('', 72)).toBe('blend.vibeKindred')
    expect(tasteVibeTranslationKey('', 54)).toBe('blend.vibeContrast')
    expect(tasteVibeTranslationKey('', 31)).toBe('blend.vibeOpposites')
  })

  it('formats shareable Taste Match story card text', () => {
    const fakeT = (key, params) => {
      if (key === 'blend.tasteMatchPct') return `${params.score}% Taste Match`
      if (key === 'blend.unitingSongLabel') return 'Song That Unites You'
      if (key === 'blend.sharedGenresLabel') return 'Shared genres'
      if (key === 'blend.sharedArtistsLabel') return 'Shared artists'
      return key
    }
    const text = formatShareableStoryText(
      {
        name: 'Alex + Sam',
        taste_match: 88,
        members: [
          { id: 1, username: 'alex', display_name: 'Alex' },
          { id: 2, username: 'sam', display_name: 'Sam' },
        ],
        story: {
          taste_match: 88,
          uniting_track: { title: 'One More Time', artist: 'Daft Punk' },
          shared_genres: ['Electronic', 'Indie'],
          shared_artists: ['Daft Punk'],
        },
      },
      fakeT
    )
    expect(text).toContain('Alex + Sam · 88% Taste Match')
    expect(text).toContain('Song That Unites You: Daft Punk — One More Time')
    expect(text).toContain('Shared genres: Electronic, Indie')
    expect(text).toContain('Shared artists: Daft Punk')
  })

  it('extracts and formats shareable Blend join link tokens', () => {
    expect(
      extractBlendJoinToken(
        'https://music.example.com/?blend_join=blj_AbCdEf123456#top'
      )
    ).toBe('blj_AbCdEf123456')
    expect(extractBlendJoinToken('  blj_XyZ987654321  ')).toBe(
      'blj_XyZ987654321'
    )
    expect(
      buildBlendInviteUrl('blj_AbCdEf123456', 'https://music.example.com/')
    ).toBe('https://music.example.com/?blend_join=blj_AbCdEf123456')
  })
})
