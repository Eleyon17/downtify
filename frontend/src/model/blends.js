// Reactive store for Duo & Group Blends, Taste Match Story modal, and
// inviting additional participants (up to 10) to an active Blend.
import { computed, ref } from 'vue'

import API from '/src/model/api'
import {
  buildBlendInviteUrl,
  extractBlendJoinToken,
} from '/src/lib/blends'
import { useLibrary } from '/src/model/library'

const blends = ref([])
const detailsById = ref({})
const loading = ref(false)
const loaded = ref(false)
const storyOpen = ref(false)
const storyBlendId = ref('')
const inviteOpen = ref(false)
const inviteTargetBlend = ref(null)

let started = false

async function load() {
  loading.value = true
  try {
    const { data } = await API.listBlends()
    const list = Array.isArray(data?.blends) ? data.blends : []
    blends.value = list
    const nextMap = { ...detailsById.value }
    for (const item of list) {
      if (item?.id) {
        nextMap[item.id] = { ...(nextMap[item.id] || {}), ...item }
      }
    }
    detailsById.value = nextMap
    loaded.value = true
  } catch {
    // Keep existing cached Blends when offline.
  } finally {
    loading.value = false
  }
  return blends.value
}

async function loadDetail(blendId) {
  const id = String(blendId || '').trim()
  if (!id) return null
  try {
    const { data } = await API.getBlend(id)
    if (data?.blend) {
      detailsById.value = { ...detailsById.value, [id]: data.blend }
      return data.blend
    }
  } catch {
    // Fall back to summary if detail fetch fails.
  }
  return detailsById.value[id] || null
}

async function refreshMix(blendId) {
  const id = String(blendId || '').trim()
  if (!id) return null
  const { data } = await API.refreshBlend(id)
  if (data?.blend) {
    detailsById.value = { ...detailsById.value, [id]: data.blend }
  }
  await Promise.all([load(), useLibrary().load({ force: true })])
  if (data?.blend?.playlist_name) {
    await useLibrary().loadPlaylistTracks(data.blend.playlist_name)
  }
  return data?.blend || null
}

async function rename(blendId, name) {
  const { data } = await API.renameBlend(blendId, name)
  if (data?.blend?.id) {
    detailsById.value = { ...detailsById.value, [data.blend.id]: data.blend }
  }
  await Promise.all([load(), useLibrary().load({ force: true })])
  return data?.blend || null
}

async function leave(blendId) {
  const id = String(blendId || '').trim()
  const { data } = await API.leaveBlend(id)
  const next = { ...detailsById.value }
  delete next[id]
  detailsById.value = next
  if (storyBlendId.value === id) {
    storyOpen.value = false
    storyBlendId.value = ''
  }
  await Promise.all([load(), useLibrary().load({ force: true })])
  return data
}

async function createInviteLink({ blendId = '', title = '' } = {}) {
  const { data } = await API.createBlendInviteLink({
    blend_id: blendId || undefined,
    title: title || undefined,
  })
  const link = data?.link || null
  if (!link?.token) return null
  return {
    ...link,
    url: buildBlendInviteUrl(link.token),
  }
}

async function joinByLink(rawTokenOrUrl) {
  const token = extractBlendJoinToken(rawTokenOrUrl)
  if (!token) throw new Error('Invalid invite link')
  const { data } = await API.joinBlendInviteLink(token)
  const joined = data?.blend || null
  if (joined?.id) {
    detailsById.value = { ...detailsById.value, [joined.id]: joined }
  }
  await Promise.all([load(), useLibrary().load({ force: true })])
  return joined
}

async function openStory(blendOrId) {
  const id =
    typeof blendOrId === 'string'
      ? blendOrId
      : String(blendOrId?.blendId || blendOrId?.id || '')
  if (!id) return
  if (typeof blendOrId === 'object' && blendOrId?.id) {
    detailsById.value = {
      ...detailsById.value,
      [id]: { ...(detailsById.value[id] || {}), ...blendOrId },
    }
  }
  storyBlendId.value = id
  storyOpen.value = true
  await loadDetail(id)
}

function closeStory() {
  storyOpen.value = false
}

function openInviteMember(blend) {
  if (!blend) return
  const id = String(blend.blendId || blend.id || '')
  inviteTargetBlend.value =
    detailsById.value[id] ||
    blends.value.find((b) => b.id === id) || {
      id,
      name: blend.title || blend.name || '',
      members: blend.members || [],
    }
  inviteOpen.value = true
}

function closeInviteMember() {
  inviteOpen.value = false
}

function findByPlaylistName(name) {
  const wanted = String(name || '').trim().toLowerCase()
  if (!wanted) return null
  return (
    blends.value.find(
      (b) =>
        String(b.playlist_name || b.name || '').trim().toLowerCase() === wanted
    ) || null
  )
}

function start() {
  if (started) return
  started = true
  load()
  API.onMessage((msg) => {
    if (!msg || typeof msg !== 'object') return
    if (msg.type === 'blend_updated') {
      load()
      if (msg.blend_id && detailsById.value[msg.blend_id] && !msg.deleted_id) {
        loadDetail(msg.blend_id)
      }
      useLibrary().load({ force: true })
    }
  })
}

export function useBlends() {
  const activeStoryBlend = computed(
    () =>
      detailsById.value[storyBlendId.value] ||
      blends.value.find((b) => b.id === storyBlendId.value) ||
      null
  )
  return {
    blends,
    detailsById,
    loading,
    loaded,
    storyOpen,
    storyBlend: activeStoryBlend,
    inviteOpen,
    inviteTargetBlend,
    start,
    load,
    loadDetail,
    refreshMix,
    rename,
    leave,
    createInviteLink,
    joinByLink,
    openStory,
    closeStory,
    openInviteMember,
    closeInviteMember,
    findByPlaylistName,
  }
}
