<template>
  <SettingGroup :title="t('account.title')" :description="t('account.hint')">
    <div class="flex flex-wrap items-center gap-3 px-5 py-4">
      <UserAvatar :user="user" :size="48" />
      <span class="flex min-w-0 flex-1 flex-col">
        <span class="truncate text-sm font-semibold">{{
          user?.display_name || user?.username
        }}</span>
        <span
          v-if="user?.display_name"
          class="truncate text-xs text-muted"
          >@{{ user?.username }}</span
        >
        <span class="text-[12px] text-muted">
          {{
            user?.role === 'admin'
              ? t('account.roleAdmin')
              : t('account.roleUser')
          }}
        </span>
      </span>
      <div class="flex flex-wrap items-center gap-2">
        <input
          ref="avatarInput"
          type="file"
          accept="image/png,image/jpeg,image/webp,image/gif"
          class="hidden"
          @change="uploadAvatar"
        />
        <UiButton
          variant="secondary"
          icon="camera"
          :loading="savingAvatar"
          @click="avatarInput?.click()"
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
          :disabled="savingAvatar"
          @click="removeAvatar"
        >
          {{ t('invites.removePhoto') }}
        </UiButton>
        <UiButton
          v-if="!auth.authDisabled.value"
          variant="secondary"
          icon="repeat"
          @click="auth.openSwitcher()"
        >
          {{ t('auth.switchAccount') }}
        </UiButton>
        <UiButton variant="ghost" icon="log-out" @click="auth.signOut">
          {{ t('account.signOut') }}
        </UiButton>
      </div>
    </div>

    <div
      v-if="user?.default_password"
      class="flex items-start gap-3 bg-warn/10 px-5 py-3 text-[13px] text-pretty text-warn"
      role="status"
    >
      <AppIcon name="alert" :size="17" class="mt-0.5 shrink-0" />
      <span>{{ t('account.defaultPasswordWarning') }}</span>
    </div>

    <SettingRow
      :label="t('account.username')"
      :description="t('account.usernameHint')"
      stacked
    >
      <form
        class="flex w-full flex-col gap-2 sm:flex-row sm:items-end"
        @submit.prevent="saveUsername"
      >
        <UiInput
          v-model="username"
          class="min-w-0 flex-1"
          :label="t('account.username')"
          icon="user"
          autocomplete="username"
          :error="usernameError"
        />
        <UiButton
          type="submit"
          :loading="savingUsername"
          :disabled="!username.trim() || username.trim() === user?.username"
        >
          {{ t('apps.save') }}
        </UiButton>
      </form>
    </SettingRow>

    <SettingRow
      label="Profile Information"
      description="Update your display name and email address."
      stacked
    >
      <form
        class="grid w-full gap-3 sm:grid-cols-[1fr_1fr_auto] sm:items-end"
        @submit.prevent="saveProfile"
      >
        <UiInput
          v-model="displayName"
          label="Display Name"
          icon="user"
          autocomplete="name"
          placeholder="e.g. Alex"
        />
        <UiInput
          v-model="email"
          type="email"
          label="Email Address"
          icon="mail"
          autocomplete="email"
          placeholder="alex@example.com"
          :error="profileError"
        />
        <UiButton
          type="submit"
          :loading="savingProfile"
          :disabled="displayName === (user?.display_name || '') && email === (user?.email || '')"
        >
          {{ t('apps.save') }}
        </UiButton>
      </form>
    </SettingRow>

    <SettingRow
      :label="t('account.password')"
      :description="t('account.passwordHint', { count: minLength })"
      stacked
    >
      <form
        class="grid w-full gap-2 sm:grid-cols-[1fr_1fr_1fr_auto] sm:items-end"
        @submit.prevent="savePassword"
      >
        <UiInput
          v-model="currentPassword"
          type="password"
          :label="t('account.currentPassword')"
          autocomplete="current-password"
        />
        <UiInput
          v-model="newPassword"
          type="password"
          :label="t('account.newPassword')"
          autocomplete="new-password"
        />
        <UiInput
          v-model="confirmPassword"
          type="password"
          :label="t('account.confirmPassword')"
          autocomplete="new-password"
        />
        <UiButton
          type="submit"
          :loading="savingPassword"
          :disabled="!currentPassword || !newPassword || !confirmPassword"
        >
          {{ t('apps.save') }}
        </UiButton>
        <p
          v-if="passwordError"
          class="text-xs text-danger sm:col-span-4"
          role="alert"
        >
          {{ passwordError }}
        </p>
      </form>
    </SettingRow>
  </SettingGroup>
</template>

<script setup>
// Settings > General > Account: who is signed in, their username and
// password, and signing out. Everyone manages their own here; admins
// manage the others in Settings > Users.
import { computed, ref, watch } from 'vue'
import AppIcon from '../ui/AppIcon.vue'
import UiButton from '../ui/UiButton.vue'
import UiInput from '../ui/UiInput.vue'
import UserAvatar from '../ui/UserAvatar.vue'
import SettingGroup from './SettingGroup.vue'
import SettingRow from './SettingRow.vue'
import API from '/src/model/api'
import { useAuth } from '/src/model/auth'
import { useUi } from '/src/model/ui'
import { useI18n } from '/src/i18n'

const { t } = useI18n()
const ui = useUi()
const auth = useAuth()
const user = auth.user
const minLength = computed(() => auth.status.value?.min_password_length || 8)

function errorOf(err) {
  return err?.response?.data?.detail || t('toast.actionFailed')
}

const username = ref(user.value?.username || '')
const usernameError = ref('')
const savingUsername = ref(false)

const displayName = ref(user.value?.display_name || '')
const email = ref(user.value?.email || '')
const profileError = ref('')
const savingProfile = ref(false)
const avatarInput = ref(null)
const savingAvatar = ref(false)

async function uploadAvatar(event) {
  const file = event.target?.files?.[0]
  if (event.target) event.target.value = ''
  if (!file) return
  savingAvatar.value = true
  try {
    const res = await API.uploadMyAvatar(file)
    auth.setUser(res.data.user)
    ui.toast(t('invites.photoSaved'), { kind: 'success' })
  } catch (err) {
    ui.toast(errorOf(err), { kind: 'error' })
  } finally {
    savingAvatar.value = false
  }
}

async function removeAvatar() {
  savingAvatar.value = true
  try {
    const res = await API.deleteMyAvatar()
    auth.setUser(res.data.user)
    ui.toast(t('invites.photoRemoved'), { kind: 'success' })
  } catch (err) {
    ui.toast(errorOf(err), { kind: 'error' })
  } finally {
    savingAvatar.value = false
  }
}

watch(user, (value) => {
  if (value) {
    username.value = value.username
    displayName.value = value.display_name || ''
    email.value = value.email || ''
  }
})

async function saveProfile() {
  savingProfile.value = true
  profileError.value = ''
  try {
    const res = await API.renameMe({
      display_name: displayName.value.trim(),
      email: email.value.trim() || null,
    })
    auth.setUser(res.data.user)
    ui.toast(t('account.saved'), { kind: 'success' })
  } catch (err) {
    profileError.value = errorOf(err)
  } finally {
    savingProfile.value = false
  }
}

async function saveUsername() {
  savingUsername.value = true
  usernameError.value = ''
  try {
    const res = await API.renameMe(username.value.trim())
    auth.setUser(res.data.user)
    ui.toast(t('account.saved'), { kind: 'success' })
  } catch (err) {
    usernameError.value = errorOf(err)
  } finally {
    savingUsername.value = false
  }
}

const currentPassword = ref('')
const newPassword = ref('')
const confirmPassword = ref('')
const passwordError = ref('')
const savingPassword = ref(false)

async function savePassword() {
  passwordError.value = ''
  if (newPassword.value !== confirmPassword.value) {
    passwordError.value = t('account.passwordsDiffer')
    return
  }
  savingPassword.value = true
  try {
    const res = await API.changeMyPassword(
      currentPassword.value,
      newPassword.value
    )
    auth.setUser(res.data.user)
    currentPassword.value = ''
    newPassword.value = ''
    confirmPassword.value = ''
    ui.toast(t('account.passwordSaved'), { kind: 'success' })
  } catch (err) {
    passwordError.value =
      err?.response?.status === 403
        ? t('account.wrongCurrentPassword')
        : errorOf(err)
  } finally {
    savingPassword.value = false
  }
}
</script>
