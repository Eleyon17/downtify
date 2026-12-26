// Pure helpers for Blend track attribution, Taste Match story formatting,
// and participant labels.
import { userDisplayLabel } from './invites'

export const MAX_BLEND_MEMBERS = 10

export function extractBlendJoinToken(raw) {
  const text = String(raw || '').trim()
  if (!text) return ''
  const match = text.match(/(blj_[A-Za-z0-9_-]{8,64})/)
  if (match) return match[1]
  if (text.includes('blend_join=')) {
    return text.split('blend_join=')[1].split(/[&#\s]/)[0].trim()
  }
  return text
}

export function buildBlendInviteUrl(token, origin = '') {
  const clean = extractBlendJoinToken(token)
  if (!clean) return ''
  const base =
    origin ||
    (typeof window !== 'undefined' && window.location?.origin
      ? window.location.origin
      : '')
  return `${String(base).replace(/\/+$/, '')}/?blend_join=${encodeURIComponent(clean)}`
}

function stripExt(path) {
  return String(path || '')
    .replace(/\\/g, '/')
    .replace(/\.[^./\\]+$/, '')
}

export function buildAttributionLookup(attributions) {
  const exact = new Map()
  const byStem = new Map()
  if (!attributions || typeof attributions !== 'object') {
    return { exact, byStem }
  }
  for (const [rawPath, attr] of Object.entries(attributions)) {
    if (!attr || typeof attr !== 'object') continue
    const norm = String(rawPath || '').replace(/\\/g, '/')
    if (!norm) continue
    exact.set(rawPath, attr)
    exact.set(norm, attr)
    const stem = stripExt(norm).toLowerCase()
    if (stem && !byStem.has(stem)) byStem.set(stem, attr)
  }
  return { exact, byStem }
}

export function resolveTrackAttribution(lookup, track) {
  if (!lookup || !track) return null
  const file = String(track.file || '')
  if (!file) return null
  const norm = file.replace(/\\/g, '/')
  return (
    lookup.exact.get(file) ||
    lookup.exact.get(norm) ||
    lookup.byStem.get(stripExt(norm).toLowerCase()) ||
    null
  )
}

export function blendMemberNames(members, maxShown = 3) {
  const list = Array.isArray(members) ? members : []
  const labels = list
    .map((m) => userDisplayLabel(m))
    .filter(Boolean)
  if (!labels.length) return ''
  if (labels.length <= maxShown) return labels.join(' + ')
  return `${labels.slice(0, maxShown).join(' + ')} +${labels.length - maxShown}`
}

export function tasteVibeTranslationKey(vibe, score = 0) {
  if (vibe === 'cosmic_wavelength' || score >= 85) {
    return 'blend.vibeCosmic'
  }
  if (vibe === 'kindred_rotation' || score >= 68) {
    return 'blend.vibeKindred'
  }
  if (vibe === 'sweet_spot_contrast' || score >= 48) {
    return 'blend.vibeContrast'
  }
  return 'blend.vibeOpposites'
}

export function formatShareableStoryText(blend, t) {
  if (!blend) return ''
  const story = blend.story || {}
  const score = Number(story.taste_match ?? blend.taste_match ?? 0)
  const names = blendMemberNames(blend.members, 5) || blend.name
  const lines = [
    `${blend.name} · ${t('blend.tasteMatchPct', { score })}`,
    names,
  ]
  const uniting = story.uniting_track || blend.uniting_track
  if (uniting?.title) {
    const song = uniting.artist
      ? `${uniting.artist} — ${uniting.title}`
      : uniting.title
    lines.push(`${t('blend.unitingSongLabel')}: ${song}`)
  }
  if (Array.isArray(story.shared_genres) && story.shared_genres.length) {
    lines.push(
      `${t('blend.sharedGenresLabel')}: ${story.shared_genres.join(', ')}`
    )
  }
  if (Array.isArray(story.shared_artists) && story.shared_artists.length) {
    lines.push(
      `${t('blend.sharedArtistsLabel')}: ${story.shared_artists.join(', ')}`
    )
  }
  return lines.join('\n')
}
