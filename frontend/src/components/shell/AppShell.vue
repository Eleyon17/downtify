<template>
  <div v-if="isShareRoute" class="min-h-dvh bg-bg text-fg">
    <RouterView />
    <UiToasts />
  </div>
  <SignIn v-else-if="auth.mustSignIn.value" />
  <div v-else-if="!auth.loaded.value" class="min-h-dvh bg-bg" />
  <div v-else class="flex min-h-dvh bg-bg text-fg">
    <SideNav class="hidden md:flex" />
    <div class="flex min-w-0 flex-1 flex-col">
      <TopBar />
      <main class="flex-1 pb-8">
        <RouterView v-slot="{ Component, route: viewRoute }">
          <Transition name="page" mode="out-in">
            <component :is="Component" :key="viewKey(viewRoute)" />
          </Transition>
        </RouterView>
      </main>
      <!-- Sticky at the end of the content column, so it floats over the
           page yet lines up with the content next to the sidebar. -->
      <MiniPlayer
        class="sticky bottom-[calc(5.25rem+env(safe-area-inset-bottom))] z-40 mx-2 mb-2 md:bottom-5 md:mx-6 md:mb-5"
      />
      <div class="h-[calc(4.75rem+env(safe-area-inset-bottom))] md:hidden" />
    </div>
    <BottomNav class="md:hidden" />
    <NowPlaying />
    <ShortcutsDialog v-model:open="shortcutsOpen" />
    <UiToasts />
    <UiDialog />
    <CreatePlaylistModal />
    <RenamePlaylistModal />
    <ChangePlaylistOwnerModal v-if="auth.isAdmin.value" />
    <AddTracksToPlaylistModal />
    <ShareModal />
    <BlendStoryModal />
    <BlendInviteModal />
    <ProfileSwitcherModal v-if="!auth.authDisabled.value" />
    <DefaultPasswordPrompt />
    <ReplaceAudioDialog v-if="auth.isAdmin.value" />
    <TrackArtModal v-if="auth.isAdmin.value" />
  </div>
</template>

<script setup>
import { computed, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import SideNav from './SideNav.vue'
import TopBar from './TopBar.vue'
import BottomNav from './BottomNav.vue'
import MiniPlayer from './MiniPlayer.vue'
import NowPlaying from './NowPlaying.vue'
import ShortcutsDialog from './ShortcutsDialog.vue'
import UiToasts from '../ui/UiToasts.vue'
import UiDialog from '../ui/UiDialog.vue'
import CreatePlaylistModal from '../library/CreatePlaylistModal.vue'
import RenamePlaylistModal from '../library/RenamePlaylistModal.vue'
import ChangePlaylistOwnerModal from '../library/ChangePlaylistOwnerModal.vue'
import AddTracksToPlaylistModal from '../library/AddTracksToPlaylistModal.vue'
import ShareModal from '../library/ShareModal.vue'
import BlendStoryModal from '../library/BlendStoryModal.vue'
import BlendInviteModal from '../library/BlendInviteModal.vue'
import ProfileSwitcherModal from './ProfileSwitcherModal.vue'
import SignIn from './SignIn.vue'
import DefaultPasswordPrompt from './DefaultPasswordPrompt.vue'
import ReplaceAudioDialog from '../library/ReplaceAudioDialog.vue'
import TrackArtModal from '../library/TrackArtModal.vue'
import API from '/src/model/api'
import { useAccount } from '/src/model/account'
import { useAuth } from '/src/model/auth'
import { useBlends } from '/src/model/blends'
import { useInvites } from '/src/model/invites'
import { useI18n } from '/src/i18n'
import { usePlayer } from '/src/model/player'
import { usePlayerPrefs } from '/src/model/playerPrefs'
import { useLibrary } from '/src/model/library'
import { useDiscover } from '/src/model/discover'
import { useHistory } from '/src/model/history'
import { useNowPlaying, useUi } from '/src/model/ui'
import { useShortcuts } from './shortcuts'

const auth = useAuth()
const account = useAccount()
const blends = useBlends()
const invites = useInvites()
const { t } = useI18n()
const player = usePlayer()
const { showLyrics } = usePlayerPrefs()
const route = useRoute()
const router = useRouter()
const ui = useUi()
const nowPlaying = useNowPlaying()
const shortcutsOpen = ref(false)

const isShareRoute = computed(
  () => route.name === 'Share' || route.path.startsWith('/share/')
)

// The Now playing overlay lives in the query string (?np=1); it must not
// remount the page underneath it.
function viewKey(viewRoute) {
  return viewRoute.meta.viewKey || viewRoute.path
}

watch(
  () => [auth.loaded.value, auth.mustSignIn.value],
  ([loaded, mustSignIn]) => {
    if (loaded && !mustSignIn && !route.path.startsWith('/share/')) {
      useLibrary().load()
    }
  },
  { immediate: true }
)
// The account's own preferences (theme, language...) and telling the
// server what plays here, once someone is signed in.
watch(
  () => auth.user.value?.id,
  (id) => {
    if (!id) return
    account.start()
    account.startPlaybackReports()
    invites.start()
    blends.start()
  },
  { immediate: true }
)

let consumedJoinToken = ''
watch(
  () => [auth.user.value?.id, route.query.blend_join],
  async ([uid, rawToken]) => {
    const token = String(rawToken || '').trim()
    if (!uid || !token || token === consumedJoinToken) return
    consumedJoinToken = token
    const nextQuery = { ...route.query }
    delete nextQuery.blend_join
    router.replace({ query: nextQuery }).catch(() => {})
    try {
      const joined = await blends.joinByLink(token)
      if (joined) {
        ui.toast(t('blend.createdToast', { name: joined.name }), {
          kind: 'success',
        })
        blends.openStory(joined)
      }
    } catch (err) {
      ui.toast(err?.response?.data?.detail || t('toast.actionFailed'), {
        kind: 'error',
      })
    }
  },
  { immediate: true }
)
API.onForbidden(() => {
  ui.toast(t('account.needsAdmin'), { kind: 'error' })
})
// Count listens for Discover, whichever page the music is playing on.
useDiscover().startListenTracking()
const history = useHistory()
watch(
  () => player.currentTrack.value,
  (track) => {
    if (track) history.rememberTrack(track)
  },
  { immediate: true }
)

useShortcuts({
  player,
  nowPlaying,
  // "L" opens the lyrics panel, which isn't there when they're hidden.
  lyricsEnabled: () => showLyrics.value,
  focusSearch: ui.focusSearch,
  openHelp: () => (shortcutsOpen.value = true),
  goTo: (name) => router.push({ name }),
  // A modal on top swallows every shortcut; Escape closes it.
  closeModal: () => {
    if (ui.closeTopModal()) return true
    if (ui.dialog.value) {
      ui.closeDialog(false)
      return true
    }
    if (shortcutsOpen.value) {
      shortcutsOpen.value = false
      return true
    }
    return false
  },
  hasModal: () =>
    Boolean(ui.dialog.value) ||
    shortcutsOpen.value ||
    ui.modals.value.length > 0,
})
</script>
