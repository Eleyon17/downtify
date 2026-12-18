import { describe, expect, it } from 'vitest'
import {
  computeInviteBadgeCount,
  userAvatarPath,
  userDisplayLabel,
  userInitial,
} from '../lib/invites'

describe('invites & avatar helpers', () => {
  it('prefers display_name over username and falls back cleanly', () => {
    expect(
      userDisplayLabel({ username: 'alex', display_name: 'Alex Rivera' })
    ).toBe('Alex Rivera')
    expect(userDisplayLabel({ username: 'alex', display_name: '  ' })).toBe(
      'alex'
    )
    expect(userDisplayLabel(null)).toBe('Downtify')
  })

  it('extracts uppercase initial', () => {
    expect(userInitial({ username: 'sam', display_name: '' })).toBe('S')
    expect(userInitial({ username: 'sam', display_name: 'mira' })).toBe('M')
    expect(userInitial({})).toBe('?')
  })

  it('builds cache-busted avatar path only when has_avatar is true', () => {
    expect(userAvatarPath({ id: 4, has_avatar: false })).toBe('')
    expect(
      userAvatarPath({
        id: 4,
        has_avatar: true,
        avatar_version: '1700000000',
      })
    ).toBe('/api/users/4/avatar?v=1700000000')
    expect(
      userAvatarPath({
        id: 4,
        has_avatar: true,
        avatar_url: '/api/users/4/avatar?v=99',
      })
    ).toBe('/api/users/4/avatar?v=99')
  })

  it('computes notification badge count respecting preferences', () => {
    expect(
      computeInviteBadgeCount({
        unreadCount: 2,
        pendingCount: 3,
        notificationsEnabled: true,
      })
    ).toBe(2)
    expect(
      computeInviteBadgeCount({
        unreadCount: 0,
        pendingCount: 1,
        notificationsEnabled: true,
      })
    ).toBe(1)
    expect(
      computeInviteBadgeCount({
        unreadCount: 4,
        pendingCount: 4,
        notificationsEnabled: false,
      })
    ).toBe(0)
  })
})
