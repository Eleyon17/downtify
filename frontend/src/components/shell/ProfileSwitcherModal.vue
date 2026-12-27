<template>
  <UiModal
    :open="auth.switcherOpen.value"
    :title="t('auth.switchTitle')"
    :description="t('auth.switchHint')"
    width="sm:max-w-md"
    @close="closeModal"
  >
    <div class="flex flex-col gap-4">
      <div
        v-if="auth.accounts.value.length"
        class="flex flex-col divide-y divide-line-2 overflow-hidden rounded-control border border-line-2 bg-surface-2/40"
      >
        <div
          v-for="acct in auth.accounts.value"
          :key="acct.id"
          class="flex items-center gap-3 px-3.5 py-3 transition-colors"
          :class="
            acct.active
              ? 'bg-accent/8'
              : 'hover:bg-surface-2 cursor-pointer'
          "
          @click="!acct.active && handleSwitch(acct)"
        >
          <button
            type="button"
            class="flex min-w-0 flex-1 items-center gap-3 text-left"
            :disabled="busyId !== null"
            @click.stop="acct.active ? openProfileSettings() : handleSwitch(acct)"
          >
            <UserAvatar :user="acct" :size="38" />
            <div class="flex min-w-0 flex-1 flex-col">
              <div class="flex items-center gap-2">
                <span class="truncate text-sm font-semibold text-fg">
                  {{ userDisplayLabel(acct) }}
                </span>
                <UiBadge v-if="acct.active" tone="accent">
                  {{ t('auth.activeBadge') }}
                </UiBadge>
              </div>
              <span class="truncate text-xs text-muted">
                @{{ acct.username }}
              </span>
            </div>
          </button>
          <UiIconButton
            icon="close"
            size="sm"
            :label="
              t('auth.removeSavedAccount', { name: userDisplayLabel(acct) })
            "
            :disabled="busyId !== null"
            @click.stop="handleRemove(acct)"
          />
        </div>
      </div>

      <div v-if="!addingAccount" class="flex flex-col gap-2">
        <UiButton
          variant="secondary"
          icon="plus"
          class="w-full justify-center"
          @click="openAddForm"
        >
          {{ t('auth.addAnotherAccount') }}
        </UiButton>
      </div>

      <form
        v-else
        class="flex flex-col gap-3 rounded-control border border-line-2 bg-surface-2/40 p-3.5"
        @submit.prevent="submitAddAccount"
      >
        <div class="flex items-center justify-between">
          <span class="text-xs font-semibold uppercase tracking-wider text-muted">
            {{ t('auth.addAnotherAccount') }}
          </span>
          <button
            type="button"
            class="text-xs font-medium text-muted hover:text-fg"
            @click="addingAccount = false; error = ''"
          >
            {{ t('common.cancel') }}
          </button>
        </div>
        <UiInput
          v-model="username"
          :label="t('auth.username')"
          icon="user"
          autocomplete="username"
        />
        <UiInput
          v-model="password"
          type="password"
          :label="t('auth.password')"
          icon="lock"
          autocomplete="current-password"
        />
        <div class="flex flex-wrap items-center justify-end gap-2">
          <UiButton
            v-if="auth.status.value?.google_auth_enabled"
            type="button"
            variant="secondary"
            size="sm"
            :disabled="addingBusy"
            @click="addWithGoogle"
          >
            {{ t('auth.signInWithGoogle') }}
          </UiButton>
          <UiButton
            type="submit"
            variant="primary"
            size="sm"
            icon="log-in"
            :loading="addingBusy"
            :disabled="!username.trim() || !password"
          >
            {{ t('auth.signIn') }}
          </UiButton>
        </div>
      </form>

      <p v-if="error" class="text-xs text-danger" role="alert">
        {{ error }}
      </p>
    </div>

    <template #footer>
      <UiButton variant="ghost" icon="settings" @click="openProfileSettings">
        {{ t('invites.openSettings') }}
      </UiButton>
      <UiButton variant="ghost" @click="closeModal">
        {{ t('common.close') }}
      </UiButton>
    </template>
  </UiModal>
</template>

<script setup>
import { ref, watch } from 'vue'
import { useRouter } from 'vue-router'
import UiBadge from '../ui/UiBadge.vue'
import UiButton from '../ui/UiButton.vue'
import UiIconButton from '../ui/UiIconButton.vue'
import UiInput from '../ui/UiInput.vue'
import UiModal from '../ui/UiModal.vue'
import UserAvatar from '../ui/UserAvatar.vue'
import { useI18n } from '/src/i18n'
import { userDisplayLabel } from '/src/lib/invites'
import { useAuth } from '/src/model/auth'

const { t } = useI18n()
const router = useRouter()
const auth = useAuth()

const busyId = ref(null)
const addingAccount = ref(false)
const addingBusy = ref(false)
const username = ref('')
const password = ref('')
const error = ref('')

watch(
  () => auth.switcherOpen.value,
  (open) => {
    if (open) {
      auth.load()
      error.value = ''
      addingAccount.value = false
      username.value = ''
      password.value = ''
    }
  }
)

function closeModal() {
  auth.closeSwitcher()
}

function openAddForm() {
  addingAccount.value = true
  error.value = ''
  username.value = ''
  password.value = ''
}

function openProfileSettings() {
  auth.closeSwitcher()
  router.push({ name: 'Settings', params: { section: 'invites' } })
}

async function handleSwitch(acct) {
  if (!acct?.id || busyId.value !== null) return
  busyId.value = acct.id
  error.value = ''
  const res = await auth.switchAccount(acct.id)
  if (res !== true) {
    error.value = String(res)
    busyId.value = null
  }
}

async function handleRemove(acct) {
  if (!acct?.id || busyId.value !== null) return
  busyId.value = acct.id
  error.value = ''
  const res = await auth.removeSavedAccount(acct.id)
  busyId.value = null
  if (res !== true) {
    error.value = String(res)
  }
}

async function submitAddAccount() {
  if (!username.value.trim() || !password.value) return
  addingBusy.value = true
  error.value = ''
  const res = await auth.signIn(username.value.trim(), password.value)
  if (res !== true) {
    error.value =
      res === 'tooMany'
        ? t('auth.tooMany')
        : res === 'failed'
          ? t('auth.wrongPassword')
          : String(res)
    addingBusy.value = false
  }
}

function addWithGoogle() {
  const redirectUri =
    auth.status.value?.google_redirect_uri ||
    `${window.location.origin}/api/auth/google/callback`
  window.location.href = `/api/auth/google/login?redirect_uri=${encodeURIComponent(redirectUri)}`
}
</script>
