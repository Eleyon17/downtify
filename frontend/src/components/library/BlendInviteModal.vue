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
        :disabled="!selectedPeerId"
        @click="submitInvite"
      >
        {{ t('invites.sendButton') }}
      </UiButton>
    </template>
  </UiModal>
</template>

<script setup>
import { computed, ref, watch } from 'vue'
import UiButton from '../ui/UiButton.vue'
import UiInput from '../ui/UiInput.vue'
import UiModal from '../ui/UiModal.vue'
import UiSelect from '../ui/UiSelect.vue'
import UserAvatar from '../ui/UserAvatar.vue'
import { useI18n } from '/src/i18n'
import { MAX_BLEND_MEMBERS } from '/src/lib/blends'
import { useBlends } from '/src/model/blends'
import { useInvites } from '/src/model/invites'
import { useUi } from '/src/model/ui'

const { t } = useI18n()
const blends = useBlends()
const invites = useInvites()
const ui = useUi()

const selectedPeerId = ref('')
const message = ref('')
const sending = ref(false)
const copyingLink = ref(false)
const error = ref('')

const target = computed(() => blends.inviteTargetBlend.value)

const peerOptions = computed(() => {
  const existingIds = new Set(
    (target.value?.members || []).map((m) => Number(m.id))
  )
  const available = invites.peers.value.filter(
    (p) => p.accepts_invites && !existingIds.has(Number(p.id))
  )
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

watch(
  () => blends.inviteOpen.value,
  (open) => {
    if (open) {
      selectedPeerId.value = ''
      message.value = ''
      error.value = ''
      invites.loadPeers()
    }
  }
)

async function submitInvite() {
  if (!selectedPeerId.value || !target.value?.id) return
  sending.value = true
  error.value = ''
  try {
    await invites.send({
      recipientId: Number(selectedPeerId.value),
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
