// Renders a shareable 1080x1920 Spotify Wrapped-style PNG data card for a
// Duo or Group Blend using HTML5 Canvas (zero external dependencies).
import API from '/src/model/api'
import { blendMemberNames, tasteVibeTranslationKey } from './blends'
import { userInitial } from './invites'

function loadImage(url) {
  return new Promise((resolve) => {
    if (!url) {
      resolve(null)
      return
    }
    const img = new Image()
    img.crossOrigin = 'anonymous'
    img.onload = () => resolve(img)
    img.onerror = () => resolve(null)
    img.src = url
  })
}

function roundRect(ctx, x, y, w, h, r) {
  ctx.beginPath()
  ctx.moveTo(x + r, y)
  ctx.arcTo(x + w, y, x + w, y + h, r)
  ctx.arcTo(x + w, y + h, x, y + h, r)
  ctx.arcTo(x, y + h, x, y, r)
  ctx.arcTo(x, y, x + w, y, r)
  ctx.closePath()
}

function truncateText(ctx, text, maxWidth) {
  const raw = String(text || '')
  if (!raw || ctx.measureText(raw).width <= maxWidth) return raw
  let out = raw
  while (out.length > 1 && ctx.measureText(`${out}…`).width > maxWidth) {
    out = out.slice(0, -1)
  }
  return `${out}…`
}

export async function downloadBlendStoryPng(blend, t) {
  if (!blend || typeof document === 'undefined') return false
  const width = 1080
  const height = 1920
  const canvas = document.createElement('canvas')
  canvas.width = width
  canvas.height = height
  const ctx = canvas.getContext('2d')
  if (!ctx) return false

  const story = blend.story || {}
  const score = Number(story.taste_match ?? blend.taste_match ?? 0)
  const vibeText = t(tasteVibeTranslationKey(story.vibe, score))
  const members = Array.isArray(blend.members) ? blend.members.slice(0, 6) : []
  const uniting = story.uniting_track || blend.uniting_track || null
  const genres = Array.isArray(story.shared_genres)
    ? story.shared_genres.slice(0, 4)
    : []
  const artists = Array.isArray(story.shared_artists)
    ? story.shared_artists.slice(0, 4)
    : []

  // Rich dark atmospheric backdrop
  const bgGrad = ctx.createLinearGradient(0, 0, width, height)
  bgGrad.addColorStop(0, '#0d1117')
  bgGrad.addColorStop(0.5, '#131b2e')
  bgGrad.addColorStop(1, '#0b0f17')
  ctx.fillStyle = bgGrad
  ctx.fillRect(0, 0, width, height)

  // Ambient glow orbs
  const glowA = ctx.createRadialGradient(240, 340, 40, 240, 340, 520)
  glowA.addColorStop(0, 'rgba(29, 185, 84, 0.34)')
  glowA.addColorStop(1, 'rgba(29, 185, 84, 0)')
  ctx.fillStyle = glowA
  ctx.fillRect(0, 0, width, height)

  const glowB = ctx.createRadialGradient(860, 1460, 40, 860, 1460, 560)
  glowB.addColorStop(0, 'rgba(99, 102, 241, 0.28)')
  glowB.addColorStop(1, 'rgba(99, 102, 241, 0)')
  ctx.fillStyle = glowB
  ctx.fillRect(0, 0, width, height)

  // Card frame
  roundRect(ctx, 72, 96, width - 144, height - 192, 56)
  ctx.fillStyle = 'rgba(255, 255, 255, 0.045)'
  ctx.fill()
  ctx.lineWidth = 2
  ctx.strokeStyle = 'rgba(255, 255, 255, 0.12)'
  ctx.stroke()

  // Header kicker
  ctx.textAlign = 'center'
  ctx.fillStyle = '#1ed760'
  ctx.font = '700 28px system-ui, -apple-system, sans-serif'
  ctx.fillText('DOWNTIFY BLEND', width / 2, 210)

  ctx.fillStyle = '#f8fafc'
  ctx.font = '800 54px system-ui, -apple-system, sans-serif'
  ctx.fillText(truncateText(ctx, blend.name, width - 260), width / 2, 290)

  // Overlapping member avatars
  const avatarImages = await Promise.all(
    members.map((m) => loadImage(m.has_avatar ? API.userAvatarURL(m) : ''))
  )
  const avatarRadius = 74
  const step = 112
  const startX =
    members.length > 0
      ? width / 2 - ((members.length - 1) * step) / 2
      : width / 2
  const avatarY = 445

  members.forEach((member, idx) => {
    const cx = startX + idx * step
    ctx.save()
    ctx.beginPath()
    ctx.arc(cx, avatarY, avatarRadius + 6, 0, Math.PI * 2)
    ctx.fillStyle = '#111827'
    ctx.fill()

    ctx.beginPath()
    ctx.arc(cx, avatarY, avatarRadius, 0, Math.PI * 2)
    ctx.clip()
    const img = avatarImages[idx]
    if (img) {
      ctx.drawImage(
        img,
        cx - avatarRadius,
        avatarY - avatarRadius,
        avatarRadius * 2,
        avatarRadius * 2
      )
    } else {
      const avGrad = ctx.createLinearGradient(
        cx - avatarRadius,
        avatarY - avatarRadius,
        cx + avatarRadius,
        avatarY + avatarRadius
      )
      avGrad.addColorStop(0, '#1ed760')
      avGrad.addColorStop(1, '#0ea5e9')
      ctx.fillStyle = avGrad
      ctx.fillRect(
        cx - avatarRadius,
        avatarY - avatarRadius,
        avatarRadius * 2,
        avatarRadius * 2
      )
      ctx.fillStyle = '#0b0f17'
      ctx.font = '800 62px system-ui, -apple-system, sans-serif'
      ctx.textBaseline = 'middle'
      ctx.fillText(userInitial(member), cx, avatarY + 3)
    }
    ctx.restore()
  })

  // Big Taste Match Score
  ctx.textBaseline = 'alphabetic'
  ctx.fillStyle = '#94a3b8'
  ctx.font = '700 28px system-ui, -apple-system, sans-serif'
  ctx.fillText(
    String(t('blend.tasteMatchHeading') || 'TASTE MATCH').toUpperCase(),
    width / 2,
    625
  )

  ctx.fillStyle = '#ffffff'
  ctx.font = '900 210px system-ui, -apple-system, sans-serif'
  ctx.fillText(`${score}%`, width / 2, 835)

  ctx.fillStyle = '#e2e8f0'
  ctx.font = '600 34px system-ui, -apple-system, sans-serif'
  ctx.fillText(truncateText(ctx, vibeText, width - 240), width / 2, 915)

  ctx.fillStyle = '#94a3b8'
  ctx.font = '500 30px system-ui, -apple-system, sans-serif'
  ctx.fillText(
    truncateText(ctx, blendMemberNames(blend.members, 5), width - 260),
    width / 2,
    972
  )

  // Uniting Song Box
  if (uniting?.title) {
    const boxX = 136
    const boxY = 1060
    const boxW = width - 272
    const boxH = 250
    roundRect(ctx, boxX, boxY, boxW, boxH, 34)
    ctx.fillStyle = 'rgba(15, 23, 42, 0.78)'
    ctx.fill()
    ctx.strokeStyle = 'rgba(30, 215, 96, 0.35)'
    ctx.lineWidth = 2
    ctx.stroke()

    ctx.fillStyle = '#1ed760'
    ctx.font = '700 25px system-ui, -apple-system, sans-serif'
    ctx.fillText(
      String(t('blend.unitingSongLabel') || 'SONG THAT UNITES YOU').toUpperCase(),
      width / 2,
      boxY + 66
    )
    ctx.fillStyle = '#ffffff'
    ctx.font = '800 46px system-ui, -apple-system, sans-serif'
    ctx.fillText(
      truncateText(ctx, uniting.title, boxW - 96),
      width / 2,
      boxY + 138
    )
    if (uniting.artist) {
      ctx.fillStyle = '#cbd5e1'
      ctx.font = '500 34px system-ui, -apple-system, sans-serif'
      ctx.fillText(
        truncateText(ctx, uniting.artist, boxW - 96),
        width / 2,
        boxY + 196
      )
    }
  }

  // Shared Genres & Artists pills summary
  const tags = [...genres, ...artists].slice(0, 5)
  if (tags.length) {
    ctx.fillStyle = '#cbd5e1'
    ctx.font = '600 30px system-ui, -apple-system, sans-serif'
    ctx.fillText(
      truncateText(ctx, tags.join('  ·  '), width - 240),
      width / 2,
      1430
    )
  }

  // Footer watermark
  ctx.fillStyle = 'rgba(148, 163, 184, 0.75)'
  ctx.font = '600 26px system-ui, -apple-system, sans-serif'
  ctx.fillText(
    `${t('blend.updatesDaily')} · Downtify`,
    width / 2,
    height - 156
  )

  const blob = await new Promise((resolve) =>
    canvas.toBlob((b) => resolve(b), 'image/png')
  )
  if (!blob) return false
  const safeSlug =
    String(blend.name || 'blend')
      .toLowerCase()
      .replace(/[^a-z0-9]+/g, '-')
      .replace(/^-+|-+$/g, '') || 'blend'
  const url = URL.createObjectURL(blob)
  const link = document.createElement('a')
  link.href = url
  link.download = `${safeSlug}-taste-match.png`
  document.body.appendChild(link)
  link.click()
  link.remove()
  setTimeout(() => URL.revokeObjectURL(url), 2000)
  return true
}
