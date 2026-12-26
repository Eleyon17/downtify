<template>
  <div class="flex min-w-0 flex-col gap-8">
    <!-- Profile photo & Blend identity -->
    <SettingGroup
      :title="t('invites.profileTitle')"
      :description="t('invites.profileHint')"
    >
      <div class="flex flex-wrap items-center gap-4 px-5 py-4">
        <UserAvatar :user="user" :size="64" />
        <div class="flex min-w-0 flex-1 flex-col gap-0.5">
          <span class="truncate text-base font-semibold text-fg">{{
            userDisplayLabel(user)
          }}</span>
          <span v-if="user?.username" class="truncate text-xs text-muted"
            >@{{ user.username }}</span
          >
          <span class="text-xs text-faint">{{
            t('invites.photoFormatHint')
          }}</span>
        </div>
        <div class="flex flex-wrap items-center gap-2">
          <input
            ref="fileInput"
            type="file"
            accept="image/png,image/jpeg,image/webp,image/gif"
            class="hidden"
            @change="onFileSelected"
          />
          <UiButton
            variant="secondary"
            icon="camera"
            :loading="uploadingPhoto"
            @click="fileInput?.click()"
          >
            {{
              user?.has_avatar
                ? t('invites.changePhoto')
                : t('invites.uploadPhoto')
            }}
          </UiButton>
          <UiButton
            v-if="user?.has_avatar"
            variant="ghost"
            icon="trash"
            :loading="removingPhoto"
            @click="removePhoto"
          >
            {{ t('invites.removePhoto') }}
          </UiButton>
        </div>
      </div>
    </SettingGroup>

    <!-- Active Duo & Group Blends -->
    <SettingGroup
      :title="t('blend.activeGroupTitle')"
      :description="t('blend.activeGroupHint')"
    >
      <div
        v-if="!blends.blends.value.length"
        class="flex flex-col items-center gap-1.5 px-5 py-8 text-center"
      >
        <AppIcon name="users" :size="24" class="text-faint" />
        <p class="text-sm font-semibold text-fg">
          {{ t('blend.emptyActiveTitle') }}
        </p>
        <p class="max-w-md text-xs text-muted">
          {{ t('blend.emptyActiveBody') }}
        </p>
      </div>

      <ul v-else class="flex flex-col divide-y divide-line-2">
        <li
          v-for="b in blends.blends.value"
          :key="b.id"
          class="flex flex-wrap items-center gap-3.5 px-5 py-4"
        >
          <div class="flex shrink-0 items-center -space-x-2">
            <UserAvatar
              v-for="m in (b.members || []).slice(0, 4)"
              :key="m.id"
              :user="m"
              :size="38"
              class="ring-2 ring-surface"
            />
          </div>
          <div class="flex min-w-0 flex-1 flex-col gap-0.5">
            <div class="flex flex-wrap items-center gap-2">
              <RouterLink
                :to="{
                  name: 'Playlist',
                  query: { name: b.playlist_name || b.name },
                }"
                class="truncate text-sm font-semibold text-fg hover:text-accent hover:underline"
              >
                {{ b.name }}
              </RouterLink>
              <UiBadge tone="accent">
                {{ t('blend.tasteMatchPct', { score: b.taste_match || 0 }) }}
              </UiBadge>
            </div>
            <span class="truncate text-xs text-muted">
              {{ blendMemberNames(b.members, 4) }} ·
              {{ t('common.tracks', { count: b.track_count || 0 }) }} ·
              {{ t('blend.updatesDaily') }}
            </span>
          </div>
          <div class="flex flex-wrap items-center gap-1.5">
            <UiButton
              size="sm"
              variant="secondary"
              icon="sparkle"
              @click="blends.openStory(b)"
            >
              {{ t('blend.viewStory') }}
            </UiButton>
            <UiButton
              size="sm"
              variant="ghost"
              icon="playlist"
              @click="
                router.push({
                  name: 'Playlist',
                  query: { name: b.playlist_name || b.name },
                })
              "
            >
              {{ t('blend.openPlaylist') }}
            </UiButton>
            <UiButton
              v-if="b.can_invite_more"
              size="sm"
              variant="ghost"
              icon="users"
              @click="blends.openInviteMember(b)"
            >
              {{ t('blend.inviteMore') }}
            </UiButton>
            <UiButton
              size="sm"
              variant="ghost"
              icon="log-out"
              :loading="leavingBlendId === b.id"
              @click="handleLeaveBlend(b)"
            >
              {{ t('blend.leave') }}
            </UiButton>
          </div>
        </li>
      </ul>
    </SettingGroup>

    <!-- Incoming Blend invites -->
    <SettingGroup
      :title="t('invites.incomingTitle')"
      :description="t('invites.incomingHint')"
    >
      <div
        v-if="invites.unreadCount.value > 0"
        class="flex items-center justify-between gap-3 border-b border-line-2 bg-accent/8 px-5 py-2.5 text-xs"
      >
        <span class="font-semibold text-accent">
          {{ t('invites.unreadBanner', { count: invites.unreadCount.value }) }}
        </span>
        <UiButton size="sm" variant="ghost" @click="invites.markAllRead()">
          {{ t('invites.markAllRead') }}
        </UiButton>
      </div>

      <div
        v-if="!invites.incoming.value.length"
        class="flex flex-col items-center gap-1.5 px-5 py-8 text-center"
      >
        <AppIcon name="bell" :size="24" class="text-faint" />
        <p class="text-sm font-semibold text-fg">
          {{ t('invites.emptyIncomingTitle') }}
        </p>
        <p class="max-w-md text-xs text-muted">
          {{ t('invites.emptyIncomingBody') }}
        </p>
      </div>

      <ul v-else class="flex flex-col divide-y divide-line-2">
        <li
          v-for="inv in invites.incoming.value"
          :key="inv.id"
          class="flex flex-wrap items-center gap-3 px-5 py-4"
          :class="inv.unread ? 'bg-accent/5' : ''"
        >
          <UserAvatar :user="inv.sender" :size="40" />
          <div class="flex min-w-0 flex-1 flex-col gap-0.5">
            <div class="flex flex-wrap items-center gap-2">
              <span class="truncate text-sm font-semibold text-fg">
                {{ inv.title || userDisplayLabel(inv.sender) }}
              </span>
              <UiBadge v-if="inv.status === 'pending'" tone="accent">
                {{ t('invites.statusPending') }}
              </UiBadge>
              <UiBadge v-else-if="inv.status === 'accepted'">
                {{ t('invites.statusAccepted') }}
              </UiBadge>
              <UiBadge v-else tone="warn">
                {{ t('invites.statusDeclined') }}
              </UiBadge>
            </div>
            <span class="text-xs text-muted">
              {{
                t('invites.fromUser', {
                  name: userDisplayLabel(inv.sender),
                  username: inv.sender?.username || '',
                })
              }}
              <template v-if="inv.created_at">
                · {{ timeAgo(inv.created_at, locale) }}
              </template>
            </span>
            <p v-if="inv.message" class="mt-0.5 text-xs text-fg-2">
              “{{ inv.message }}”
            </p>
          </div>
          <div
            v-if="inv.status === 'pending'"
            class="flex shrink-0 items-center gap-2"
          >
            <UiButton
              size="sm"
              variant="primary"
              icon="check"
              :loading="busyInviteId === inv.id"
              @click="handleRespond(inv.id, 'accept')"
            >
              {{ t('invites.accept') }}
            </UiButton>
            <UiButton
              size="sm"
              variant="ghost"
              icon="close"
              :disabled="busyInviteId === inv.id"
              @click="handleRespond(inv.id, 'decline')"
            >
              {{ t('invites.decline') }}
            </UiButton>
          </div>
          <UiButton
            v-else
            size="sm"
            variant="ghost"
            icon="trash"
            :disabled="busyInviteId === inv.id"
            @click="handleDelete(inv.id)"
          >
            {{ t('common.clear') }}
          </UiButton>
        </li>
      </ul>
    </SettingGroup>

    <!-- Send a Blend invite & Sent invites -->
    <SettingGroup
      v-if="!auth.authDisabled.value"
      :title="t('invites.sendTitle')"
      :description="t('invites.sendHint')"
    >
      <form
        class="grid gap-3 px-5 py-4 sm:grid-cols-2"
        @submit.prevent="handleSend"
      >
        <div class="flex flex-col gap-1.5">
          <label class="text-[13px] font-semibold text-fg-3">
            {{ t('invites.recipientLabel') }}
          </label>
          <UiSelect
            v-model="selectedPeerId"
            :options="peerOptions"
            :label="t('invites.recipientLabel')"
            icon="users"
          />
        </div>
        <UiInput
          v-model.trim="blendTitle"
          :label="t('invites.blendNameLabel')"
          :placeholder="t('invites.blendNamePlaceholder')"
          icon="music"
        />
        <UiInput
          v-model.trim="inviteMessage"
          class="sm:col-span-2"
          :label="t('invites.noteLabel')"
          :placeholder="t('invites.notePlaceholder')"
        />
        <p
          v-if="sendError"
          class="text-xs text-danger sm:col-span-2"
          role="alert"
        >
          {{ sendError }}
        </p>
        <div class="flex flex-wrap justify-end gap-2 sm:col-span-2">
          <UiButton
            type="button"
            variant="secondary"
            icon="link"
            :loading="creatingLink"
            @click="handleCopyInviteLink"
          >
            {{ t('blend.copyInviteLink') }}
          </UiButton>
          <UiButton
            type="submit"
            variant="primary"
            icon="plus"
            :loading="sending"
            :disabled="!selectedPeerId"
          >
            {{ t('invites.sendButton') }}
          </UiButton>
        </div>
      </form>

      <!-- Join via shareable Blend link or token -->
      <form
        class="flex flex-wrap items-end gap-2.5 border-t border-line-2 px-5 py-4"
        @submit.prevent="handleJoinLink"
      >
        <UiInput
          v-model.trim="joinLinkInput"
          class="min-w-56 flex-1"
          :label="t('blend.joinLinkLabel')"
          :placeholder="t('blend.joinLinkPlaceholder')"
          icon="link"
        />
        <UiButton
          type="submit"
          variant="secondary"
          icon="check"
          :loading="joiningLink"
          :disabled="!joinLinkInput"
        >
          {{ t('blend.joinLinkButton') }}
        </UiButton>
      </form>

      <ul
        v-if="invites.outgoing.value.length"
        class="flex flex-col divide-y divide-line-2 border-t border-line-2"
      >
        <li
          v-for="inv in invites.outgoing.value"
          :key="inv.id"
          class="flex flex-wrap items-center gap-3 px-5 py-3.5"
        >
          <UserAvatar :user="inv.recipient" :size="34" />
          <div class="flex min-w-0 flex-1 flex-col">
            <div class="flex flex-wrap items-center gap-2">
              <span class="truncate text-sm font-medium text-fg">
                {{ inv.title || userDisplayLabel(inv.recipient) }}
              </span>
              <UiBadge v-if="inv.status === 'pending'" tone="accent">
                {{ t('invites.statusPending') }}
              </UiBadge>
              <UiBadge v-else-if="inv.status === 'accepted'">
                {{ t('invites.statusAccepted') }}
              </UiBadge>
              <UiBadge v-else tone="warn">
                {{ t('invites.statusDeclined') }}
              </UiBadge>
            </div>
            <span class="text-xs text-muted">
              {{
                t('invites.toUser', {
                  name: userDisplayLabel(inv.recipient),
                  username: inv.recipient?.username || '',
                })
              }}
            </span>
          </div>
          <UiButton
            size="sm"
            variant="ghost"
            icon="close"
            :disabled="busyInviteId === inv.id"
            @click="handleDelete(inv.id)"
          >
            {{
              inv.status === 'pending'
                ? t('common.cancel')
                : t('common.clear')
            }}
          </UiButton>
        </li>
      </ul>
    </SettingGroup>

    <!-- Invite & notification preferences -->
    <SettingGroup
      :title="t('invites.prefsTitle')"
      :description="t('invites.prefsHint')"
    >
      <SettingRow
        :label="t('invites.allowInvites')"
        :description="t('invites.allowInvitesHint')"
      >
        <UiSegmented
          v-model="account.allowBlendInvites.value"
          show-labels
          :options="[
            {
              value: 'everyone',
              icon: 'users',
              label: t('invites.allowEveryone'),
            },
            {
              value: 'nobody',
              icon: 'lock',
              label: t('invites.allowNobody'),
            },
          ]"
        />
      </SettingRow>
      <SettingRow
        :label="t('invites.notificationsToggle')"
        :description="t('invites.notificationsToggleHint')"
      >
        <UiSwitch
          v-model="account.inviteNotifications.value"
          :aria-label="t('invites.notificationsToggle')"
        />
      </SettingRow>
      <SettingRow
        :label="t('invites.autoAddLibrary')"
        :description="t('invites.autoAddLibraryHint')"
      >
        <UiSwitch
          v-model="account.blendAutoAddLibrary.value"
          :aria-label="t('invites.autoAddLibrary')"
        />
      </SettingRow>
      <SettingRow
        :label="t('invites.shareListening')"
        :description="t('invites.shareListeningHint')"
      >
        <UiSwitch
          v-model="account.blendShareListeningActivity.value"
          :aria-label="t('invites.shareListening')"
        />
      </SettingRow>
    </SettingGroup>
  </div>
</template>

<script setup>
import { computed, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import AppIcon from '../ui/AppIcon.vue'
import UiBadge from '../ui/UiBadge.vue'
import UiButton from '../ui/UiButton.vue'
import UiInput from '../ui/UiInput.vue'
import UiSegmented from '../ui/UiSegmented.vue'
import UiSelect from '../ui/UiSelect.vue'
import UiSwitch from '../ui/UiSwitch.vue'
import UserAvatar from '../ui/UserAvatar.vue'
import SettingGroup from './SettingGroup.vue'
import SettingRow from './SettingRow.vue'
import API from '/src/model/api'
import { useI18n } from '/src/i18n'
import { blendMemberNames } from '/src/lib/blends'
import { timeAgo } from '/src/lib/format'
import { userDisplayLabel } from '/src/lib/invites'
import { useAccount } from '/src/model/account'
import { useAuth } from '/src/model/auth'
import { useBlends } from '/src/model/blends'
import { useInvites } from '/src/model/invites'
import { useUi } from '/src/model/ui'

const { t, locale } = useI18n()
const router = useRouter()
const auth = useAuth()
const account = useAccount()
const blends = useBlends()
const invites = useInvites()
const ui = useUi()

const user = auth.user
const fileInput = ref(null)
const uploadingPhoto = ref(false)
const removingPhoto = ref(false)

const selectedPeerId = ref('')
const blendTitle = ref('')
const inviteMessage = ref('')
const sending = ref(false)
const sendError = ref('')
const busyInviteId = ref(0)
const leavingBlendId = ref('')
const creatingLink = ref(false)
const joinLinkInput = ref('')
const joiningLink = ref(false)

const peerOptions = computed(() => {
  const available = invites.peers.value.filter((p) => p.accepts_invites)
  if (!available.length) {
    return [{ value: '', label: t('invites.noPeersAvailable') }]
  }
  return [
    { value: '', label: t('invites.selectRecipient') },
    ...available.map((peer) => ({
      value: String(peer.id),
      label: peer.display_name
        ? `${peer.display_name} (@${peer.username})`
        : `@${peer.username}`,
    })),
  ]
})

onMounted(async () => {
  await Promise.all([invites.load(), blends.load()])
  if (!auth.authDisabled.value) {
    await invites.loadPeers()
  }
  if (invites.unreadCount.value > 0) {
    invites.markAllRead()
  }
})

function errorMessage(err) {
  return err?.response?.data?.detail || t('toast.actionFailed')
}

async function onFileSelected(event) {
  const file = event.target?.files?.[0]
  if (event.target) event.target.value = ''
  if (!file) return
  uploadingPhoto.value = true
  try {
    const { data } = await API.uploadMyAvatar(file)
    if (data?.user) auth.setUser(data.user)
    ui.toast(t('invites.photoSaved'), { kind: 'success' })
  } catch (err) {
    ui.toast(errorMessage(err), { kind: 'error' })
  } finally {
    uploadingPhoto.value = false
  }
}

async function removePhoto() {
  removingPhoto.value = true
  try {
    const { data } = await API.deleteMyAvatar()
    if (data?.user) auth.setUser(data.user)
    ui.toast(t('invites.photoRemoved'), { kind: 'success' })
  } catch (err) {
    ui.toast(errorMessage(err), { kind: 'error' })
  } finally {
    removingPhoto.value = false
  }
}

async function handleSend() {
  if (!selectedPeerId.value) return
  sending.value = true
  sendError.value = ''
  try {
    await invites.send({
      recipientId: Number(selectedPeerId.value),
      title: blendTitle.value,
      message: inviteMessage.value,
    })
    blendTitle.value = ''
    inviteMessage.value = ''
    selectedPeerId.value = ''
    ui.toast(t('invites.sentToast'), { kind: 'success' })
  } catch (err) {
    sendError.value = errorMessage(err)
  } finally {
    sending.value = false
  }
}

async function handleRespond(inviteId, action) {
  busyInviteId.value = inviteId
  try {
    const res = await invites.respond(inviteId, action)
    if (action === 'accept' && res?.blend) {
      ui.toast(t('blend.createdToast', { name: res.blend.name }), {
        kind: 'success',
        action: {
          label: t('blend.openPlaylist'),
          run: () =>
            router.push({
              name: 'Playlist',
              query: { name: res.blend.playlist_name || res.blend.name },
            }),
        },
      })
      blends.openStory(res.blend)
    } else {
      ui.toast(
        action === 'accept'
          ? t('invites.acceptedToast')
          : t('invites.declinedToast'),
        { kind: 'success' }
      )
    }
  } catch (err) {
    ui.toast(errorMessage(err), { kind: 'error' })
  } finally {
    busyInviteId.value = 0
  }
}

async function handleLeaveBlend(blend) {
  const ok = await ui.confirm({
    title: t('blend.leaveConfirmTitle', { name: blend.name }),
    body: t('blend.leaveConfirmBody'),
    confirmLabel: t('blend.leave'),
    danger: true,
  })
  if (!ok) return
  leavingBlendId.value = blend.id
  try {
    await blends.leave(blend.id)
    ui.toast(t('blend.leftToast', { name: blend.name }), { kind: 'success' })
  } catch (err) {
    ui.toast(errorMessage(err), { kind: 'error' })
  } finally {
    leavingBlendId.value = ''
  }
}

async function handleCopyInviteLink() {
  creatingLink.value = true
  sendError.value = ''
  try {
    const link = await blends.createInviteLink({ title: blendTitle.value })
    if (link?.url) {
      await navigator.clipboard.writeText(link.url)
      ui.toast(t('blend.inviteLinkCopiedToast'), { kind: 'success' })
    }
  } catch (err) {
    sendError.value = errorMessage(err)
  } finally {
    creatingLink.value = false
  }
}

async function handleJoinLink() {
  if (!joinLinkInput.value) return
  joiningLink.value = true
  sendError.value = ''
  try {
    const joined = await blends.joinByLink(joinLinkInput.value)
    joinLinkInput.value = ''
    if (joined) {
      ui.toast(t('blend.createdToast', { name: joined.name }), {
        kind: 'success',
      })
      blends.openStory(joined)
    }
  } catch (err) {
    ui.toast(errorMessage(err), { kind: 'error' })
  } finally {
    joiningLink.value = false
  }
}

async function handleDelete(inviteId) {
  busyInviteId.value = inviteId
  try {
    await invites.remove(inviteId)
  } catch (err) {
    ui.toast(errorMessage(err), { kind: 'error' })
  } finally {
    busyInviteId.value = 0
  }
}
</script>
