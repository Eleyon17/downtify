<template>
  <div class="flex min-w-0 flex-col gap-8">
    <SettingGroup :title="t('users.title')" :description="t('users.hint')">
      <div class="flex flex-wrap items-center justify-between gap-3 px-5 py-4">
        <div class="flex flex-wrap items-center gap-x-4 gap-y-1 text-sm text-muted">
          <span class="font-medium text-fg">
            {{ t('users.count', { count: users.length }) }}
          </span>
          <span v-if="stats?.totals" class="text-xs tabular">
            {{ formatGb(stats.totals.bytes) }} total music · {{ stats.totals.playlists || 0 }} playlists
          </span>
        </div>
        <UiButton variant="primary" icon="plus" @click="openCreate">
          {{ t('users.add') }}
        </UiButton>
      </div>
      <ul class="flex flex-col divide-y divide-line-2">
        <li
          v-for="user in users"
          :key="user.id"
          class="flex flex-col gap-3 px-5 py-4"
        >
          <div class="flex items-center gap-3">
            <span
              class="flex size-10 shrink-0 items-center justify-center rounded-full bg-accent/12 text-sm font-bold text-accent uppercase"
              aria-hidden="true"
            >
              {{ (user.display_name || user.username).slice(0, 1) }}
            </span>
            <div class="flex min-w-0 flex-1 flex-wrap items-center gap-2">
              <span class="truncate text-sm font-semibold text-fg">{{
                user.display_name || user.username
              }}</span>
              <span
                v-if="user.display_name"
                class="truncate text-xs text-muted"
                >@{{ user.username }}</span
              >
              <UiBadge
                v-if="user.role === 'admin'"
                tone="accent"
                icon="shield"
                >{{ t('account.roleAdmin') }}</UiBadge
              >
              <UiBadge v-if="user.id === me?.id">{{ t('users.you') }}</UiBadge>
              <UiBadge v-if="user.default_password" tone="warn">
                {{ t('users.defaultPassword') }}
              </UiBadge>
            </div>
            <div class="flex shrink-0 items-center gap-1">
              <UiIconButton
                icon="pencil"
                :label="t('users.edit', { name: user.username })"
                @click="openEdit(user)"
              />
              <UiIconButton
                v-if="user.id !== me?.id"
                icon="trash"
                :label="t('users.delete', { name: user.username })"
                @click="remove(user)"
              />
            </div>
          </div>

          <div class="grid grid-cols-2 gap-2.5 sm:grid-cols-4">
            <div class="flex flex-col gap-0.5 rounded-[12px] border border-line-2/80 bg-surface-2/45 px-3 py-2">
              <span class="text-[11px] font-medium text-muted">Sign-up date</span>
              <span
                class="truncate text-xs font-semibold text-fg tabular"
                :title="user.created_at || ''"
              >
                {{ formatDate(user.created_at) }}
              </span>
            </div>
            <div class="flex flex-col gap-0.5 rounded-[12px] border border-line-2/80 bg-surface-2/45 px-3 py-2">
              <span class="text-[11px] font-medium text-muted">Last login</span>
              <span
                class="truncate text-xs font-semibold text-fg tabular"
                :title="user.last_login_at ? formatDateTime(user.last_login_at) : ''"
              >
                {{
                  user.last_login_at
                    ? timeAgo(user.last_login_at, locale)
                    : 'Never'
                }}
              </span>
            </div>
            <div class="flex flex-col gap-0.5 rounded-[12px] border border-line-2/80 bg-surface-2/45 px-3 py-2">
              <span class="text-[11px] font-medium text-muted">Requested music</span>
              <span class="truncate text-xs font-semibold text-accent tabular">
                {{ formatGb(userStatsOf(user)?.bytes) }}
              </span>
            </div>
            <div class="flex flex-col gap-0.5 rounded-[12px] border border-line-2/80 bg-surface-2/45 px-3 py-2">
              <span class="text-[11px] font-medium text-muted">Playlists</span>
              <span class="truncate text-xs font-semibold text-fg tabular">
                {{ userStatsOf(user)?.playlists ?? 0 }}
              </span>
            </div>
          </div>
        </li>
      </ul>
    </SettingGroup>

    <SettingGroup :title="t('users.everyoneGroup')">
      <SettingRow
        :label="t('users.signOutAll')"
        :description="t('users.signOutAllHint')"
      >
        <UiButton variant="danger" icon="lock" @click="signOutAll">
          {{ t('users.signOutAll') }}
        </UiButton>
      </SettingRow>
    </SettingGroup>

    <SettingGroup :title="t('users.googleGroup')" :description="t('users.googleHint')">
      <div class="flex flex-col gap-4 px-5 py-4">
        <UiInput
          v-model="googleClientId"
          :label="t('users.googleClientId')"
          placeholder="your-app-id.apps.googleusercontent.com"
        />
        <UiInput
          v-model="googleClientSecret"
          type="password"
          :label="t('users.googleClientSecret')"
          :placeholder="hasGoogleSecret ? '••••••••••••••••' : 'Optional client secret'"
        />
        <UiInput
          v-model="googleCustomRedirectUri"
          :label="t('users.googleCustomRedirectUri')"
          placeholder="https://your-domain.com/api/auth/google/callback"
        />
        <SettingRow
          :label="t('users.googleRedirectUri')"
          description="Must match exactly in Google Cloud Console > APIs & Services > Credentials > OAuth 2.0 Client ID > Authorized redirect URIs."
        >
          <div class="flex items-center gap-2">
            <span class="font-mono text-xs select-all text-fg break-all">{{ googleRedirectUri }}</span>
            <UiButton size="sm" variant="ghost" @click="copyRedirectUri">
              {{ copied ? 'Copied!' : 'Copy' }}
            </UiButton>
          </div>
        </SettingRow>
        <div class="flex justify-end">
          <UiButton
            variant="primary"
            :loading="savingGoogle"
            @click="saveGoogleConfig"
          >
            {{ t('apps.save') }}
          </UiButton>
        </div>
      </div>
    </SettingGroup>

    <!-- Add or edit a user -->
    <UiModal
      :open="editing !== null"
      :title="
        editing?.id
          ? t('users.editTitle', { name: editing.original })
          : t('users.addTitle')
      "
      @close="editing = null"
    >
      <form
        v-if="editing"
        id="user-form"
        class="flex flex-col gap-4"
        @submit.prevent="submit"
      >
        <UiInput
          v-model="editing.username"
          :label="t('account.username')"
          icon="user"
          autocomplete="off"
        />
        <UiInput
          v-model="editing.password"
          type="password"
          :label="editing.id ? t('users.newPassword') : t('account.password')"
          :hint="
            editing.id
              ? t('users.newPasswordHint')
              : t('account.passwordHint', { count: minLength })
          "
          autocomplete="new-password"
        />
        <div class="flex flex-col gap-1.5">
          <span class="text-[13px] font-semibold text-fg-3">{{
            t('users.role')
          }}</span>
          <UiSegmented
            v-model="editing.role"
            show-labels
            :options="[
              { value: 'user', icon: 'user', label: t('account.roleUser') },
              { value: 'admin', icon: 'shield', label: t('account.roleAdmin') },
            ]"
          />
          <span class="text-xs text-muted">{{
            editing.role === 'admin'
              ? t('users.roleAdminHint')
              : t('users.roleUserHint')
          }}</span>
        </div>
        <p v-if="formError" class="text-xs text-danger" role="alert">
          {{ formError }}
        </p>
      </form>
      <template #footer>
        <UiButton variant="ghost" @click="editing = null">
          {{ t('common.cancel') }}
        </UiButton>
        <UiButton
          type="submit"
          form="user-form"
          variant="primary"
          :loading="saving"
          :disabled="
            !editing?.username.trim() || (!editing?.id && !editing?.password)
          "
        >
          {{ editing?.id ? t('apps.save') : t('users.add') }}
        </UiButton>
      </template>
    </UiModal>
  </div>
</template>

<script setup>
// Settings > Users (admins): add, change and delete accounts, and sign
// everyone out. See downtify/users.py.
import { computed, onMounted, ref } from 'vue'
import UiBadge from '../ui/UiBadge.vue'
import UiButton from '../ui/UiButton.vue'
import UiIconButton from '../ui/UiIconButton.vue'
import UiInput from '../ui/UiInput.vue'
import UiModal from '../ui/UiModal.vue'
import UiSegmented from '../ui/UiSegmented.vue'
import SettingGroup from './SettingGroup.vue'
import SettingRow from './SettingRow.vue'
import API from '/src/model/api'
import { useAuth } from '/src/model/auth'
import { useUi } from '/src/model/ui'
import { timeAgo } from '/src/lib/format'
import { useI18n } from '/src/i18n'

const { t, locale } = useI18n()
const ui = useUi()
const auth = useAuth()
const me = auth.user
const minLength = computed(() => auth.status.value?.min_password_length || 8)

const users = ref([])
const stats = ref(null)
const editing = ref(null)
const saving = ref(false)
const formError = ref('')

function errorOf(err) {
  return err?.response?.data?.detail || t('toast.actionFailed')
}

async function load() {
  try {
    users.value = (await API.listUsers()).data || []
  } catch (err) {
    ui.toast(errorOf(err), { kind: 'error' })
  }
  try {
    stats.value = (await API.getUserStats()).data || null
  } catch {
    stats.value = null
  }
}

function userStatsOf(user) {
  return stats.value?.users?.find((entry) => entry.id === user.id) || null
}

function formatGb(bytes) {
  const gb = (Number(bytes) || 0) / (1024 * 1024 * 1024)
  return `${gb.toFixed(2)} GB`
}

function formatDate(iso) {
  if (!iso) return '—'
  try {
    return new Date(iso).toLocaleDateString(undefined, {
      year: 'numeric',
      month: 'short',
      day: 'numeric',
    })
  } catch {
    return String(iso).slice(0, 10)
  }
}

function formatDateTime(iso) {
  if (!iso) return ''
  try {
    return new Date(iso).toLocaleString()
  } catch {
    return String(iso)
  }
}

function openCreate() {
  formError.value = ''
  editing.value = { id: 0, username: '', password: '', role: 'user' }
}

function openEdit(user) {
  formError.value = ''
  editing.value = {
    id: user.id,
    original: user.username,
    username: user.username,
    password: '',
    role: user.role,
  }
}

async function submit() {
  const form = editing.value
  if (!form) return
  saving.value = true
  formError.value = ''
  try {
    if (form.id) {
      const changes = { username: form.username.trim(), role: form.role }
      if (form.password) changes.password = form.password
      const res = await API.updateUser(form.id, changes)
      if (form.id === me.value?.id) {
        // Your own role may have changed what this page may show.
        if (res.data.role !== me.value.role) window.location.reload()
        auth.setUser({ ...me.value, ...res.data })
      }
    } else {
      await API.createUser({
        username: form.username.trim(),
        password: form.password,
        role: form.role,
      })
    }
    editing.value = null
    ui.toast(t('account.saved'), { kind: 'success' })
    load()
  } catch (err) {
    formError.value = errorOf(err)
  } finally {
    saving.value = false
  }
}

async function remove(user) {
  const ok = await ui.confirm({
    title: t('users.deleteTitle', { name: user.username }),
    body: t('users.deleteBody'),
    confirmLabel: t('users.deleteConfirm'),
    danger: true,
  })
  if (!ok) return
  try {
    await API.deleteUser(user.id)
    users.value = users.value.filter((u) => u.id !== user.id)
  } catch (err) {
    ui.toast(errorOf(err), { kind: 'error' })
  }
}

async function signOutAll() {
  const ok = await ui.confirm({
    title: t('users.signOutAllTitle'),
    body: t('users.signOutAllBody'),
    confirmLabel: t('users.signOutAll'),
    danger: true,
  })
  if (!ok) return
  try {
    await API.revokeAll()
    window.location.reload()
  } catch (err) {
    ui.toast(errorOf(err), { kind: 'error' })
  }
}

const googleClientId = ref('')
const googleClientSecret = ref('')
const googleCustomRedirectUri = ref('')
const hasGoogleSecret = ref(false)
const googleRedirectUri = ref('')
const savingGoogle = ref(false)
const copied = ref(false)

function copyRedirectUri() {
  if (navigator?.clipboard?.writeText) {
    navigator.clipboard.writeText(googleRedirectUri.value)
    copied.value = true
    setTimeout(() => {
      copied.value = false
    }, 2000)
  }
}

async function loadGoogleConfig() {
  try {
    const res = await API.getGoogleOAuthConfig()
    googleClientId.value = res.data.client_id || ''
    hasGoogleSecret.value = Boolean(res.data.has_secret)
    googleRedirectUri.value = res.data.redirect_uri || ''
    googleCustomRedirectUri.value = res.data.custom_redirect_uri || ''
  } catch {
    // ignore
  }
}

async function saveGoogleConfig() {
  savingGoogle.value = true
  try {
    const payload = {
      client_id: googleClientId.value.trim(),
      redirect_uri: googleCustomRedirectUri.value.trim(),
    }
    if (googleClientSecret.value) {
      payload.client_secret = googleClientSecret.value.trim()
    }
    await API.setGoogleOAuthConfig(payload)
    googleClientSecret.value = ''
    await loadGoogleConfig()
    ui.toast(t('account.saved'), { kind: 'success' })
  } catch (err) {
    ui.toast(errorOf(err), { kind: 'error' })
  } finally {
    savingGoogle.value = false
  }
}

onMounted(() => {
  load()
  loadGoogleConfig()
})
</script>
