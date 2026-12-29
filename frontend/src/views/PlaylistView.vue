<template>
  <div>
    <DetailState
      :loaded="library.loaded.value"
      :found="!!playlist"
      icon="playlist"
      :missing="t('playlists.notFound')"
    >
      <CollectionHero
        :title="playlist.title"
        :kicker="playlist.blend ? t('blend.kicker') : t('playlists.kicker')"
        :covers="playlist.covers"
        :cover="playlist.cover"
        :name="playlist.title"
        :icon="
          playlist.liked ? 'heart' : playlist.blend ? 'users' : 'playlist'
        "
        :symbol="playlist.liked"
      >
        <template #subtitle>
          <span
            v-if="playlist.blend && activeMembers.length"
            class="mr-2 inline-flex translate-y-1 items-center -space-x-1.5"
          >
            <UserAvatar
              v-for="m in activeMembers.slice(0, 6)"
              :key="m.id"
              :user="m"
              :size="22"
              class="ring-2 ring-surface"
            />
          </span>
          <span
            v-if="playlist.blend"
            class="mr-1.5 inline-flex translate-y-0.5 items-center gap-1 rounded-full border border-accent/40 bg-accent/12 px-2.5 py-0.5 text-[11px] font-bold text-accent"
          >
            <AppIcon name="sparkle" :size="12" />
            {{ t('blend.tasteMatchPct', { score: activeTasteMatch }) }}
          </span>
          <span
            v-if="playlist.blend"
            class="mr-1.5 text-xs font-medium text-muted"
          >
            {{ t('blend.updatesDaily') }} ·
          </span>
          <span
            v-if="batch && !playlist.blend"
            class="mr-1 inline-flex translate-y-0.5 items-center gap-1.5 font-semibold text-spotify"
          >
            <AppIcon name="spotify" :size="14" />Spotify
          </span>
          <span
            v-if="!playlist.liked && !playlist.blend"
            class="mr-1.5 inline-flex translate-y-0.5 items-center gap-1 rounded-full border border-line-3 px-2 py-0.5 text-[11px] font-semibold"
            :class="
              playlist.monitored || playlist.public
                ? 'border-accent/40 bg-accent/10 text-accent'
                : 'text-muted'
            "
          >
            <AppIcon
              :name="
                playlist.monitored
                  ? 'radar'
                  : playlist.public
                    ? 'globe'
                    : 'lock'
              "
              :size="12"
            />
            {{
              playlist.monitored
                ? t('playlists.monitoredBadge')
                : playlist.public
                  ? t('playlists.publicBadge')
                  : t('playlists.privateBadge')
            }}
          </span>
          <span
            v-if="playlist.owner && !playlist.liked"
            class="mr-1.5 font-medium text-fg-2"
          >
            {{
              playlist.blend
                ? `${playlist.owner} ·`
                : `${t('playlists.byOwner', { owner: playlist.owner })} ·`
            }}
          </span>
          {{ facts }}
        </template>
        <template #actions>
          <PlaylistStatus
            v-if="batch?.expected_count && !playlist.blend"
            :playlist="playlist"
            class="w-full max-w-sm basis-full"
          />
          <PlayButton
            :label="t('actions.playItem', { name: playlist.title })"
            :playing="isThisPlaying"
            :disabled="!playlist.tracks.length"
            @click="togglePlay"
          />
          <UiIconButton
            icon="shuffle"
            :label="t('actions.shuffle')"
            size="lg"
            round
            :disabled="!playlist.tracks.length"
            @click="playlistActions.play(playlist, { shuffled: true })"
          />
          <template v-if="playlist.blend">
            <UiButton
              variant="secondary"
              icon="sparkle"
              @click="blends.openStory(activeBlend || playlist)"
            >
              {{ t('blend.viewStory') }}
            </UiButton>
            <UiButton
              v-if="activeMembers.length < MAX_BLEND_MEMBERS"
              variant="ghost"
              icon="users"
              @click="blends.openInviteMember(activeBlend || playlist)"
            >
              {{ t('blend.inviteMore') }}
            </UiButton>
            <UiButton
              v-if="auth.isAdmin.value"
              variant="ghost"
              icon="refresh"
              :loading="refreshingBlend"
              @click="handleRefreshBlend"
            >
              {{ t('blend.refreshMix') }}
            </UiButton>
            <UiButton
              variant="ghost"
              icon="pencil"
              @click="playlistActions.rename(playlist)"
            >
              {{ t('playlists.rename') }}
            </UiButton>
            <UiButton
              variant="ghost"
              icon="log-out"
              @click="handleLeaveBlend"
            >
              {{ t('blend.leave') }}
            </UiButton>
          </template>
          <template v-else>
            <UiButton
              v-if="playlist.isOwner && batch?.missing_count"
              variant="primary"
              icon="download"
              @click="playlistActions.downloadMissing(playlist)"
            >
              {{
                t('playlists.downloadMissing', { count: batch.missing_count })
              }}
            </UiButton>
            <UiButton
              v-if="playlist.canEdit && !playlist.blend"
              variant="secondary"
              icon="plus"
              @click="playlistActions.openAddSongs(playlist)"
            >
              {{ t('playlists.addSongs') }}
            </UiButton>
            <UiButton
              v-if="playlist.isOwner && !playlist.liked && !playlist.monitored"
              variant="ghost"
              :icon="playlist.public ? 'lock' : 'globe'"
              @click="playlistActions.toggleVisibility(playlist)"
            >
              {{
                playlist.public
                  ? t('playlists.makePrivate')
                  : t('playlists.makePublic')
              }}
            </UiButton>
            <UiButton
              v-if="playlist.isOwner && !playlist.liked"
              variant="ghost"
              icon="pencil"
              @click="playlistActions.rename(playlist)"
            >
              {{ t('playlists.rename') }}
            </UiButton>
            <UiButton
              v-if="auth.isAdmin.value && !playlist.liked"
              variant="ghost"
              icon="user"
              @click="playlistActions.openChangeOwner(playlist)"
            >
              {{ t('playlists.changeOwner') }}
            </UiButton>
            <UiButton
              v-if="!playlist.isOwner && !playlist.liked"
              variant="secondary"
              icon="copy"
              @click="playlistActions.clone(playlist)"
            >
              {{ t('playlists.clone') }}
            </UiButton>
            <UiButton
              v-if="!playlist.isOwner && !playlist.liked"
              variant="ghost"
              icon="eye"
              @click="playlistActions.toggleHidden(playlist)"
            >
              {{
                playlist.hidden ? t('playlists.unhide') : t('playlists.hide')
              }}
            </UiButton>
          </template>
          <UiButton
            v-if="playlist.tracks.length"
            variant="ghost"
            icon="zip"
            class="max-sm:hidden"
            @click="actions.downloadZip(playlist.tracks)"
          >
            {{ t('library.downloadZip') }}
          </UiButton>
          <UiMenu :items="menu" :label="t('common.more')" size="lg" />
        </template>
      </CollectionHero>

      <div
        class="mx-auto flex max-w-[1680px] flex-col gap-10 px-4 sm:px-6 lg:px-10"
      >
        <TrackList
          v-if="playlist.tracks.length"
          :tracks="playlist.tracks"
          :context="playlistActions.contextFor(playlist)"
          :attributions="activeAttributions"
        />
        <UiEmpty
          v-else
          icon="download"
          :title="t('playlists.nothingYet')"
          :body="
            playlist.canEdit
              ? t('playlists.nothingYetManualHint')
              : t('playlists.nothingYetHint')
          "
        />

        <UiPanel
          v-if="playlist.isOwner && batch?.missing_count"
          :title="t('playlists.missingTitle', { count: batch.missing_count })"
          :description="t('playlists.missingHint')"
        >
          <template #actions>
            <UiButton
              v-if="!missing.length"
              variant="ghost"
              size="sm"
              :loading="loadingMissing"
              @click="loadMissing"
            >
              {{ t('playlists.showMissing') }}
            </UiButton>
          </template>
          <ul v-if="missing.length" class="-mx-2 flex flex-col">
            <li
              v-for="song in missing"
              :key="song.song_id"
              class="flex h-14 items-center gap-3 rounded-[10px] px-2 hover:bg-surface-2"
            >
              <CoverArt
                :src="song.cover_url"
                :name="song.album_name || song.name"
                rounded="rounded-[6px]"
                :letter-size="12"
                class="size-10"
              />
              <div class="min-w-0 flex-1">
                <p class="truncate text-sm font-semibold">{{ song.name }}</p>
                <p class="truncate text-[13px] text-muted">
                  {{ (song.artists || []).join(', ') || song.artist }}
                </p>
              </div>
              <DownloadState
                :song="song"
                :origin="`Playlist: ${playlist.title || playlist.name}`"
              />
            </li>
          </ul>
        </UiPanel>

        <PlaylistSuggestions
          v-if="playlist && playlist.canEdit && !playlist.blend"
          :playlist="playlist"
        />
      </div>
    </DetailState>
  </div>
</template>

<script setup>
import { computed, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import AppIcon from '/src/components/ui/AppIcon.vue'
import CoverArt from '/src/components/ui/CoverArt.vue'
import UiButton from '/src/components/ui/UiButton.vue'
import UiEmpty from '/src/components/ui/UiEmpty.vue'
import UiIconButton from '/src/components/ui/UiIconButton.vue'
import UiMenu from '/src/components/ui/UiMenu.vue'
import UiPanel from '/src/components/ui/UiPanel.vue'
import UserAvatar from '/src/components/ui/UserAvatar.vue'
import CollectionHero from '/src/components/library/CollectionHero.vue'
import DetailState from '/src/components/library/DetailState.vue'
import PlayButton from '/src/components/library/PlayButton.vue'
import PlaylistStatus from '/src/components/library/PlaylistStatus.vue'
import PlaylistSuggestions from '/src/components/library/PlaylistSuggestions.vue'
import TrackList from '/src/components/library/TrackList.vue'
import DownloadState from '/src/components/search/DownloadState.vue'
import API from '/src/model/api'
import { useLibrary } from '/src/model/library'
import { usePlayer } from '/src/model/player'
import { usePlaylistActions } from '/src/model/playlistActions'
import { useTrackActions } from '/src/model/trackActions'
import { useAuth } from '/src/model/auth'
import { useBlends } from '/src/model/blends'
import { useUi } from '/src/model/ui'
import { MAX_BLEND_MEMBERS } from '/src/lib/blends'
import { splitLength } from '/src/lib/format'
import { useI18n } from '/src/i18n'

const { t } = useI18n()
const route = useRoute()
const router = useRouter()
const library = useLibrary()
const player = usePlayer()
const auth = useAuth()
const blends = useBlends()
const ui = useUi()
const actions = useTrackActions()
const playlistActions = usePlaylistActions()

const playlist = computed(() =>
  library.findPlaylist(String(route.query.name || ''))
)
const batch = computed(() => playlist.value?.batch || null)
const refreshingBlend = ref(false)

const activeBlend = computed(() => {
  const p = playlist.value
  if (!p?.blend) return null
  if (p.blendId && blends.detailsById.value[p.blendId]) {
    return blends.detailsById.value[p.blendId]
  }
  return blends.findByPlaylistName(p.name)
})

const activeMembers = computed(
  () => activeBlend.value?.members || playlist.value?.members || []
)
const activeTasteMatch = computed(() =>
  Number(activeBlend.value?.taste_match ?? playlist.value?.tasteMatch ?? 0)
)
const activeAttributions = computed(() => {
  if (!playlist.value?.blend) return null
  return (
    activeBlend.value?.attributions || playlist.value?.attributions || null
  )
})

watch(
  () => playlist.value?.blendId,
  (id) => {
    if (id) blends.loadDetail(id)
  },
  { immediate: true }
)

async function handleRefreshBlend() {
  const id = playlist.value?.blendId || activeBlend.value?.id
  if (!id) return
  refreshingBlend.value = true
  try {
    await blends.refreshMix(id)
    ui.toast(t('blend.refreshedToast'), { kind: 'success' })
  } catch (err) {
    ui.toast(err?.response?.data?.detail || t('toast.actionFailed'), {
      kind: 'error',
    })
  } finally {
    refreshingBlend.value = false
  }
}

async function handleLeaveBlend() {
  if (!playlist.value) return
  if (await playlistActions.remove(playlist.value)) {
    router.push({ name: 'Library', params: { tab: 'playlists' } })
  }
}

const facts = computed(() => {
  const p = playlist.value
  const { hours, minutes } = splitLength(p.duration)
  return [
    t('common.tracks', { count: p.tracks.length || p.fileCount || 0 }),
    p.duration
      ? hours
        ? t('common.lengthHours', { hours, minutes })
        : t('common.lengthMinutes', { minutes })
      : '',
  ]
    .filter(Boolean)
    .join(' · ')
})

const isThisPlaying = computed(
  () =>
    player.isPlaying.value &&
    player.context.value?.type === 'playlist' &&
    player.context.value?.title === playlist.value?.title
)

function togglePlay() {
  if (isThisPlaying.value) player.pause()
  else playlistActions.play(playlist.value)
}

const menu = computed(() =>
  playlistActions.menuFor(playlist.value).map((item) =>
    item.icon === 'trash' || item.icon === 'log-out'
      ? {
          ...item,
          action: async () => {
            if (await playlistActions.remove(playlist.value)) {
              router.push({ name: 'Library', params: { tab: 'playlists' } })
            }
          },
        }
      : item
  )
)

const missing = ref([])
const loadingMissing = ref(false)

async function loadMissing() {
  if (!batch.value) return
  loadingMissing.value = true
  try {
    const res = await API.getPlaylistBatchDetails(
      batch.value.spotify_playlist_id
    )
    missing.value = (res.data?.missing_tracks || []).map((song) => ({
      ...song,
      downtify_playlist_url: batch.value.playlist_url,
    }))
  } finally {
    loadingMissing.value = false
  }
}

watch(
  [() => String(route.query.name || ''), () => library.loaded.value],
  ([name]) => {
    missing.value = []
    library.loadPlaylistTracks(name)
  },
  { immediate: true }
)

// The liked songs playlist goes when the last heart is removed: leave the
// page rather than show "not found" for something that was just here.
watch(playlist, (now, before) => {
  if (before?.liked && !now && library.loaded.value) {
    router.replace({ name: 'Library', params: { tab: 'playlists' } })
  }
})
</script>
