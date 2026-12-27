<template>
  <UiModal
    :open="blends.inviteOpen.value"
    :title="t('blend.inviteModalTitle')"
    :description="
      t('blend.inviteModalSubtitle', {
        name: target?.name || '',
        max: MAX_BLEND_MEMBERS,
      })
    "
    width="sm:max-w-md"
    @close="blends.closeInviteMember()"
  >
    <form class="flex flex-col gap-4" @submit.prevent="submitInvite">
      <div v-if="target?.members?.length" class="flex items-center gap-2">
        <div class="flex -space-x-2">
          <UserAvatar
            v-for="m in target.members"
            :key="m.id"
            :user="m"
            :size="28"
            class="ring-2 ring-surface"
          />
        </div>
        <span class="text-xs text-muted">
          {{
            t('blend.participantsCount', {
              count: target.members.length,
              max: MAX_BLEND_MEMBERS,
            })
          }}
        </span>
      </div>

      <div class="flex flex-col gap-1.5">
        <UiInput
          v-model="recipientQuery"
          :label="t('invites.recipientLabel')"
          :placeholder="t('invites.searchUsernamePlaceholder')"
          icon="search"
          autocomplete="off"
          @input="onRecipientInput"
        />
        <div
          v-if="selectedPeer"
          class="flex items-center gap-2 rounded-control border border-accent/40 bg-accent/10 px-3 py-1.5 text-xs"
        >
          <UserAvatar :user="selectedPeer" :size="22" />
          <span class="min-w-0 flex-1 truncate font-semibold text-fg">
            {{ userDisplayLabel(selectedPeer) }}
            <span class="font-normal text-muted"
              >(@{{ selectedPeer.username }})</span
            >
          </span>
          <button
            type="button"
            class="text-muted hover:text-fg"
            :aria-label="t('common.clear')"
            @click="clearSelectedPeer"
          >
            <AppIcon name="close" :size="14" />
          </button>
        </div>
        <ul
          v-else-if="showPeerDropdown && availableMatches.length"
          class="flex max-h-44 flex-col divide-y divide-line-2 overflow-y-auto rounded-control border border-line-2 bg-surface-2 shadow-md"
        >
          <li v-for="peer in availableMatches" :key="peer.id">
            <button
              type="button"
              class="flex w-full items-center gap-2.5 px-3 py-2 text-left text-xs transition-colors"
              :class="
                peer.accepts_invites
                  ? 'hover:bg-surface cursor-pointer'
                  : 'opacity-55 cursor-not-allowed'
              "
              :disabled="!peer.accepts_invites"
              @click="choosePeer(peer)"
            >
              <UserAvatar :user="peer" :size="26" />
              <span class="flex min-w-0 flex-1 flex-col">
                <span class="truncate font-semibold text-fg">{{
                  userDisplayLabel(peer)
                }}</span>
                <span class="truncate text-[11px] text-muted"
                  >@{{ peer.username }}</span
                >
              </span>
              <UiBadge v-if="!peer.accepts_invites" tone="warn">
                {{ t('invites.invitesBlockedTag') }}
              </UiBadge>
            </button>
          </li>
        </ul>
        <p
          v-else-if="
            showPeerDropdown &&
            !invites.searchingPeers.value &&
            cleanUsername.length >= 2
          "
          class="text-[11px] text-muted"
        >
          {{ t('invites.noUsernameMatches') }}
        </p>
        <p v-else class="text-[11px] text-faint">
          {{ t('invites.searchUsernameHint') }}
        </p>
      </div>

      <UiInput
        v-model.trim="message"
        :label="t('invites.noteLabel')"
        :placeholder="t('invites.notePlaceholder')"
      />

      <p v-if="error" class="text-xs text-danger" role="alert">
        {{ error }}
      </p>
    </form>

    <template #footer>
      <UiButton variant="ghost" @click="blends.closeInviteMember()">
        {{ t('common.cancel') }}
      </UiButton>
      <UiButton
        variant="secondary"
        icon="link"
        :loading="copyingLink"
        @click="copyInviteLink"
      >
        {{ t('blend.copyInviteLink') }}
      </UiButton>
      <UiButton
        variant="primary"
        icon="plus"
        :loading="sending"
        :disabled="!canSend"
        @click="submitInvite"
      >
        {{ t('invites.sendButton') }}
      </UiButton>
    </template>
  </UiModal>
</template>

<script setup>
import { computed, onBeforeUnmount, ref, watch } from 'vue'
import AppIcon from '../ui/AppIcon.vue'
import UiBadge from '../ui/UiBadge.vue'
import UiButton from '../ui/UiButton.vue'
import UiInput from '../ui/UiInput.vue'
import UiModal from '../ui/UiModal.vue'
import UserAvatar from '../ui/UserAvatar.vue'
import { useI18n } from '/src/i18n'
import { MAX_BLEND_MEMBERS } from '/src/lib/blends'
import { userDisplayLabel } from '/src/lib/invites'
import { useBlends } from '/src/model/blends'
import { useInvites } from '/src/model/invites'
import { useUi } from '/src/model/ui'

const { t } = useI18n()
const blends = useBlends()
const invites = useInvites()
const ui = useUi()

const recipientQuery = ref('')
const selectedPeer = ref(null)
const showPeerDropdown = ref(false)
const message = ref('')
const sending = ref(false)
const copyingLink = ref(false)
const error = ref('')

let searchTimer = null

const target = computed(() => blends.inviteTargetBlend.value)

const cleanUsername = computed(() =>
  String(recipientQuery.value || '')
    .trim()
    .replace(/^@+/, '')
    .trim()
)

const availableMatches = computed(() => {
  const existingIds = new Set(
    (target.value?.members || []).map((m) => Number(m.id))
  )
  return invites.peers.value.filter((p) => !existingIds.has(Number(p.id)))
})

const canSend = computed(
  () => Boolean(selectedPeer.value?.id) || cleanUsername.value.length >= 2
)

function onRecipientInput() {
  if (
    selectedPeer.value &&
    cleanUsername.value.toLowerCase() !==
      String(selectedPeer.value.username || '').toLowerCase()
  ) {
    selectedPeer.value = null
  }
  if (searchTimer) clearTimeout(searchTimer)
  const q = cleanUsername.value
  if (q.length < 2) {
    showPeerDropdown.value = false
    invites.clearPeers()
    return
  }
  showPeerDropdown.value = true
  searchTimer = setTimeout(() => {
    invites.searchPeers(q)
  }, 200)
}

function choosePeer(peer) {
  if (!peer?.accepts_invites) return
  selectedPeer.value = peer
  recipientQuery.value = `@${peer.username}`
  showPeerDropdown.value = false
  invites.clearPeers()
}

function clearSelectedPeer() {
  selectedPeer.value = null
  recipientQuery.value = ''
  showPeerDropdown.value = false
  invites.clearPeers()
}

onBeforeUnmount(() => {
  if (searchTimer) clearTimeout(searchTimer)
})

watch(
  () => blends.inviteOpen.value,
  (open) => {
    if (open) {
      clearSelectedPeer()
      message.value = ''
      error.value = ''
    } else {
      invites.clearPeers()
    }
  }
)

async function submitInvite() {
  if (!canSend.value || !target.value?.id) return
  sending.value = true
  error.value = ''
  try {
    await invites.send({
      recipientId: selectedPeer.value ? Number(selectedPeer.value.id) : undefined,
      username: selectedPeer.value ? '' : cleanUsername.value,
      title: target.value.name || '',
      message: message.value,
      blendId: target.value.id,
    })
    ui.toast(t('invites.sentToast'), { kind: 'success' })
    blends.closeInviteMember()
  } catch (err) {
    error.value = err?.response?.data?.detail || t('toast.actionFailed')
  } finally {
    sending.value = false
  }
}

async function copyInviteLink() {
  if (!target.value?.id) return
  copyingLink.value = true
  error.value = ''
  try {
    const link = await blends.createInviteLink({
      blendId: target.value.id,
      title: target.value.name || '',
    })
    if (link?.url) {
      await navigator.clipboard.writeText(link.url)
      ui.toast(t('blend.inviteLinkCopiedToast'), { kind: 'success' })
    }
  } catch (err) {
    error.value = err?.response?.data?.detail || t('toast.actionFailed')
  } finally {
    copyingLink.value = false
  }
}
</script>
