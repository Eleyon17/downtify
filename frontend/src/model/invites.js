// Reactive store for Blend & user invites and unread notification badges.
import { computed, ref } from 'vue'

import API from '/src/model/api'
import { t } from '/src/i18n'
import { computeInviteBadgeCount, userDisplayLabel } from '/src/lib/invites'
import { useAccount } from '/src/model/account'
import { useAuth } from '/src/model/auth'
import { useBlends } from '/src/model/blends'
import { useLibrary } from '/src/model/library'
import { useUi } from '/src/model/ui'

const incoming = ref([])
const outgoing = ref([])
const peers = ref([])
const searchingPeers = ref(false)
const unreadCount = ref(0)
const pendingCount = ref(0)
const loading = ref(false)
const loaded = ref(false)

let started = false

async function load() {
  loading.value = true
  try {
    const { data } = await API.getMyInvites()
    incoming.value = Array.isArray(data?.incoming) ? data.incoming : []
    outgoing.value = Array.isArray(data?.outgoing) ? data.outgoing : []
    unreadCount.value = Number(data?.unread_count) || 0
    pendingCount.value = Number(data?.pending_count) || 0
    loaded.value = true
  } catch {
    // Keep existing state if server is temporarily unreachable.
  } finally {
    loading.value = false
  }
}

async function searchPeers(query = '') {
  const clean = String(query || '')
    .trim()
    .replace(/^@+/, '')
    .trim()
  if (clean.length < 2) {
    peers.value = []
    searchingPeers.value = false
    return []
  }
  searchingPeers.value = true
  try {
    const { data } = await API.getInvitePeers(clean)
    peers.value = Array.isArray(data?.peers) ? data.peers : []
  } catch {
    peers.value = []
  } finally {
    searchingPeers.value = false
  }
  return peers.value
}

function clearPeers() {
  peers.value = []
  searchingPeers.value = false
}

async function markAllRead() {
  if (!unreadCount.value) return
  try {
    const { data } = await API.markInvitesRead()
    unreadCount.value = Number(data?.unread_count) || 0
    incoming.value = incoming.value.map((inv) => ({ ...inv, unread: false }))
  } catch {
    // Ignore transient failure; retried on next view.
  }
}

async function send({
  recipientId,
  username = '',
  title = '',
  message = '',
  blendId = '',
}) {
  const cleanUsername = String(username || '')
    .trim()
    .replace(/^@+/, '')
    .trim()
  const { data } = await API.sendInvite({
    recipient_id: recipientId || undefined,
    username: cleanUsername || undefined,
    kind: 'blend',
    title,
    message,
    blend_id: blendId || undefined,
  })
  await load()
  return data?.invite
}

async function respond(inviteId, action) {
  const { data } = await API.respondInvite(inviteId, action)
  await load()
  if (action === 'accept') {
    await Promise.all([
      useBlends().load(),
      useLibrary().load({ force: true }),
    ])
  }
  return { invite: data?.invite || null, blend: data?.blend || null }
}

async function remove(inviteId) {
  await API.deleteInvite(inviteId)
  await load()
}

function start() {
  if (started) return
  started = true
  load()
  API.onMessage((msg) => {
    if (!msg || typeof msg !== 'object') return
    const account = useAccount()
    const auth = useAuth()
    const ui = useUi()
    if (msg.type === 'invite_received') {
      load()
      if (account.inviteNotifications.value && msg.invite?.sender) {
        const name = userDisplayLabel(msg.invite.sender)
        ui.toast(t('invites.toastReceived', { name }), { kind: 'info' })
      }
    } else if (msg.type === 'invite_updated') {
      load()
      const inv = msg.invite
      const meId = auth.user.value?.id
      if (
        account.inviteNotifications.value &&
        inv &&
        meId &&
        inv.sender?.id === meId &&
        inv.status === 'accepted'
      ) {
        const name = userDisplayLabel(inv.recipient)
        ui.toast(t('invites.toastAccepted', { name }), { kind: 'success' })
        useBlends().load()
        useLibrary().load({ force: true })
      }
    }
  })
}

export function useInvites() {
  const account = useAccount()
  const badgeCount = computed(() =>
    computeInviteBadgeCount({
      unreadCount: unreadCount.value,
      pendingCount: pendingCount.value,
      notificationsEnabled: account.inviteNotifications.value,
    })
  )
  return {
    incoming,
    outgoing,
    peers,
    searchingPeers,
    unreadCount,
    pendingCount,
    badgeCount,
    loading,
    loaded,
    load,
    loadPeers: searchPeers,
    searchPeers,
    clearPeers,
    markAllRead,
    send,
    respond,
    remove,
    start,
  }
}
