// Pure helpers for profile avatars and Blend/user invites.

/** Display name shown in headers and invite cards, falling back to username. */
export function userDisplayLabel(user) {
  const display = String(user?.display_name || '').trim()
  if (display) return display
  const username = String(user?.username || '').trim()
  return username || 'Downtify'
}

/** Single uppercase initial for accounts without a profile photo. */
export function userInitial(user) {
  const label = String(user?.display_name || user?.username || '').trim()
  return label ? label.slice(0, 1).toUpperCase() : '?'
}

/** Server-relative avatar path (with cache-busting `?v=`), or `''` if unset. */
export function userAvatarPath(user) {
  if (!user?.id || !user?.has_avatar) return ''
  if (user.avatar_url) return String(user.avatar_url)
  const base = `/api/users/${encodeURIComponent(user.id)}/avatar`
  return user.avatar_version
    ? `${base}?v=${encodeURIComponent(user.avatar_version)}`
    : base
}

/**
 * Unread/pending notification count shown on the profile photo badge.
 * Hidden when the user has turned off invite notifications.
 */
export function computeInviteBadgeCount({
  unreadCount = 0,
  pendingCount = 0,
  notificationsEnabled = true,
} = {}) {
  if (!notificationsEnabled) return 0
  const unread = Math.max(0, Number(unreadCount) || 0)
  const pending = Math.max(0, Number(pendingCount) || 0)
  return unread > 0 ? unread : pending
}
