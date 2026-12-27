// Who is signed in to this browser. Until someone is, the app shows the
// sign-in page instead of itself (see AppShell); any request refused
// with a 401 gets it there too.
import { computed, ref } from 'vue'

import API from '/src/model/api'
import { ROLE_ADMIN, needsSignIn } from '/src/lib/auth'

const status = ref(null)
const mustSignIn = ref(false)
const loaded = ref(false)
const switcherOpen = ref(false)

const user = computed(() => status.value?.user || null)
const accounts = computed(() =>
  Array.isArray(status.value?.accounts) ? status.value.accounts : []
)
const isAdmin = computed(() => user.value?.role === ROLE_ADMIN)
// KORD_DISABLE_AUTH / DOWNTIFY_DISABLE_AUTH: nobody signs in, so there is
// nothing to sign out of and no accounts to manage.
const authDisabled = computed(() => Boolean(status.value?.auth_disabled))

async function load() {
  try {
    const res = await API.getAuthStatus()
    status.value = res.data
    mustSignIn.value = needsSignIn(res.data)
  } catch {
    // An unreachable server is shown elsewhere; don't block the app on it.
  } finally {
    loaded.value = true
  }
  return status.value
}

API.onUnauthorized(() => {
  mustSignIn.value = true
})

/** Sign in; resolves `true`, or the error's message. */
async function signIn(username, password) {
  try {
    await API.login(username, password)
  } catch (err) {
    if (err?.response?.status === 429) return 'tooMany'
    return err?.response?.data?.detail || err?.message || 'failed'
  }
  // Every model and the WebSocket start over, now signed in.
  window.location.reload()
  return true
}

async function signUp(data) {
  try {
    await API.signup(data)
  } catch (err) {
    if (err?.response?.status === 429) return 'tooMany'
    return err?.response?.data?.detail || err?.message || 'failed'
  }
  window.location.reload()
  return true
}

async function signInWithGoogle(data) {
  try {
    await API.googleAuth(data)
  } catch (err) {
    if (err?.response?.status === 429) return 'tooMany'
    return err?.response?.data?.detail || err?.message || 'failed'
  }
  window.location.reload()
  return true
}

async function signOut() {
  try {
    await API.logout()
  } finally {
    window.location.reload()
  }
}

async function switchAccount(userId) {
  try {
    await API.switchAuthAccount(userId)
  } catch (err) {
    return err?.response?.data?.detail || err?.message || 'failed'
  }
  window.location.reload()
  return true
}

async function removeSavedAccount(userId) {
  try {
    const { data } = await API.removeAuthAccount(userId)
    if (data?.switched) {
      window.location.reload()
      return true
    }
    await load()
    return true
  } catch (err) {
    return err?.response?.data?.detail || err?.message || 'failed'
  }
}

function openSwitcher() {
  switcherOpen.value = true
}

function closeSwitcher() {
  switcherOpen.value = false
}

/** Replace what's known about the signed-in user (after a change). */
function setUser(next) {
  if (status.value && next) {
    const nextAccounts = accounts.value.map((acct) =>
      Number(acct.id) === Number(next.id)
        ? {
            ...acct,
            username: next.username || acct.username,
            display_name: next.display_name ?? acct.display_name,
            has_avatar: Boolean(next.has_avatar),
            avatar_version: next.avatar_version || '',
            avatar_url: next.avatar_url || '',
          }
        : acct
    )
    status.value = { ...status.value, user: next, accounts: nextAccounts }
  }
}

export function useAuth() {
  return {
    status,
    loaded,
    mustSignIn,
    user,
    accounts,
    isAdmin,
    authDisabled,
    switcherOpen,
    openSwitcher,
    closeSwitcher,
    load,
    signIn,
    signUp,
    signInWithGoogle,
    signOut,
    switchAccount,
    removeSavedAccount,
    setUser,
  }
}

load()
