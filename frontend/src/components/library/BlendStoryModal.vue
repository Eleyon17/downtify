<template>
  <UiModal
    :open="blends.storyOpen.value"
    :title="t('blend.storyModalTitle')"
    :description="t('blend.storyModalSubtitle')"
    width="sm:max-w-xl"
    @close="blends.closeStory()"
  >
    <div v-if="blend" class="flex flex-col gap-5">
      <!-- Shareable Wrapped-style Data Card -->
      <div
        class="relative overflow-hidden rounded-panel border border-accent/30 bg-gradient-to-br from-accent/20 via-surface-2 to-surface p-6 shadow-xl"
      >
        <div
          class="pointer-events-none absolute -top-20 -right-16 size-56 rounded-full bg-accent/20 blur-3xl"
          aria-hidden="true"
        />
        <div
          class="pointer-events-none absolute -bottom-20 -left-16 size-56 rounded-full bg-accent-2/15 blur-3xl"
          aria-hidden="true"
        />

        <div class="relative flex flex-col items-center gap-4 text-center">
          <!-- Overlapping participant avatars -->
          <div class="flex items-center justify-center -space-x-3">
            <UserAvatar
              v-for="member in blend.members"
              :key="member.id"
              :user="member"
              :size="48"
              class="ring-2 ring-surface"
            />
          </div>

          <div class="flex flex-col gap-1">
            <span
              class="text-[11px] font-bold tracking-[0.14em] text-accent uppercase"
            >
              {{ t('blend.tasteMatchHeading') }}
            </span>
            <p
              class="text-display text-5xl font-extrabold tracking-tight text-fg sm:text-6xl"
            >
              {{ tasteScore }}%
            </p>
            <p class="text-sm font-semibold text-fg-2">
              {{ t(vibeKey) }}
            </p>
            <p class="text-xs text-muted">
              {{ memberNames }}
            </p>
          </div>

          <!-- The Song That Unites You -->
          <div
            v-if="unitingTrack"
            class="mt-1 flex w-full items-center gap-3 rounded-[14px] border border-line-2 bg-surface/85 p-3 text-left backdrop-blur"
          >
            <CoverArt
              :src="unitingCover"
              :name="unitingTrack.album || unitingTrack.title"
              rounded="rounded-[10px]"
              :letter-size="14"
              class="size-13 shrink-0"
            />
            <div class="min-w-0 flex-1">
              <p
                class="text-[10px] font-bold tracking-[0.1em] text-accent uppercase"
              >
                {{ t('blend.unitingSongLabel') }}
              </p>
              <p class="truncate text-sm font-bold text-fg">
                {{ unitingTrack.title }}
              </p>
              <p class="truncate text-xs text-muted">
                {{ unitingTrack.artist }}
              </p>
            </div>
            <div
              v-if="unitingTrack.users?.length"
              class="flex shrink-0 items-center -space-x-1.5"
            >
              <UserAvatar
                v-for="u in unitingTrack.users.slice(0, 3)"
                :key="u.id"
                :user="u"
                :size="22"
                class="ring-2 ring-surface"
              />
            </div>
            <UiIconButton
              icon="play"
              :label="t('actions.playItem', { name: unitingTrack.title })"
              size="md"
              round
              @click="playUnitingTrack"
            />
          </div>

          <!-- Shared genres & artists -->
          <div
            v-if="sharedGenres.length || sharedArtists.length"
            class="flex w-full flex-wrap justify-center gap-1.5 pt-1"
          >
            <span
              v-for="genre in sharedGenres"
              :key="`g-${genre}`"
              class="rounded-full border border-accent/30 bg-accent/12 px-2.5 py-0.5 text-xs font-semibold text-accent"
            >
              {{ genre }}
            </span>
            <span
              v-for="artist in sharedArtists"
              :key="`a-${artist}`"
              class="rounded-full border border-line-3 bg-surface/80 px-2.5 py-0.5 text-xs font-medium text-fg-2"
            >
              {{ artist }}
            </span>
          </div>
        </div>
      </div>

      <!-- Group Blend pairwise compatibility breakdown (3+ participants) -->
      <div
        v-if="pairScores.length > 1"
        class="flex flex-col gap-2 rounded-panel border border-line-2 bg-surface-2/60 p-4"
      >
        <h3 class="text-xs font-bold tracking-[0.08em] text-muted uppercase">
          {{ t('blend.pairBreakdownTitle') }}
        </h3>
        <ul class="grid gap-2 sm:grid-cols-2">
          <li
            v-for="(pair, idx) in pairScores.slice(0, 6)"
            :key="idx"
            class="flex items-center justify-between gap-2 rounded-[10px] border border-line-2 bg-surface px-3 py-2"
          >
            <div class="flex min-w-0 items-center gap-2">
              <div class="flex shrink-0 -space-x-1.5">
                <UserAvatar :user="pair.user_a" :size="22" />
                <UserAvatar :user="pair.user_b" :size="22" />
              </div>
              <span class="truncate text-xs font-medium text-fg">
                {{ userDisplayLabel(pair.user_a) }} &
                {{ userDisplayLabel(pair.user_b) }}
              </span>
            </div>
            <span class="tabular shrink-0 text-xs font-bold text-accent">
              {{ pair.taste_match }}%
            </span>
          </li>
        </ul>
      </div>

      <!-- Per-member flavor & curation mix summary -->
      <div
        v-if="memberFlavors.length"
        class="flex flex-col gap-2 rounded-panel border border-line-2 bg-surface-2/60 p-4"
      >
        <div class="flex flex-wrap items-center justify-between gap-2">
          <h3 class="text-xs font-bold tracking-[0.08em] text-muted uppercase">
            {{ t('blend.memberContributionsTitle') }}
          </h3>
          <div class="flex flex-wrap items-center gap-2 text-[11px] text-muted">
            <span v-if="categoryCounts.overlap">
              {{
                t('blend.categoryCountOverlap', {
                  count: categoryCounts.overlap,
                })
              }}
            </span>
            <span v-if="categoryCounts.bridge">
              ·
              {{
                t('blend.categoryCountBridge', {
                  count: categoryCounts.bridge,
                })
              }}
            </span>
            <span v-if="categoryCounts.discovery">
              ·
              {{
                t('blend.categoryCountDiscovery', {
                  count: categoryCounts.discovery,
                })
              }}
            </span>
          </div>
        </div>
        <ul class="flex flex-col divide-y divide-line-2">
          <li
            v-for="flavor in memberFlavors"
            :key="flavor.user.id"
            class="flex items-center justify-between gap-3 py-2 first:pt-0 last:pb-0"
          >
            <div class="flex min-w-0 items-center gap-2.5">
              <UserAvatar :user="flavor.user" :size="28" />
              <div class="min-w-0">
                <p class="truncate text-xs font-semibold text-fg">
                  {{ userDisplayLabel(flavor.user) }}
                </p>
                <p
                  v-if="flavor.top_genre || flavor.top_artist"
                  class="truncate text-[11px] text-muted"
                >
                  {{
                    [flavor.top_genre, flavor.top_artist]
                      .filter(Boolean)
                      .join(' · ')
                  }}
                </p>
              </div>
            </div>
            <span class="tabular shrink-0 text-xs font-medium text-fg-2">
              {{
                t('common.tracks', { count: flavor.tracks_contributed || 0 })
              }}
            </span>
          </li>
        </ul>
      </div>
    </div>

    <template #footer>
      <UiButton variant="ghost" @click="blends.closeStory()">
        {{ t('common.close') }}
      </UiButton>
      <UiButton variant="secondary" icon="copy" @click="copyStoryCard">
        {{ t('blend.copyStoryCard') }}
      </UiButton>
      <UiButton
        variant="secondary"
        icon="download"
        :loading="savingImage"
        @click="saveStoryImage"
      >
        {{ t('blend.downloadStoryImage') }}
      </UiButton>
      <UiButton
        v-if="blend"
        variant="primary"
        icon="playlist"
        @click="openBlendPlaylist"
      >
        {{ t('blend.openPlaylist') }}
      </UiButton>
    </template>
  </UiModal>
</template>

<script setup>
import { computed, ref } from 'vue'
import { useRouter } from 'vue-router'
import CoverArt from '../ui/CoverArt.vue'
import UiButton from '../ui/UiButton.vue'
import UiIconButton from '../ui/UiIconButton.vue'
import UiModal from '../ui/UiModal.vue'
import UserAvatar from '../ui/UserAvatar.vue'
import { useI18n } from '/src/i18n'
import { downloadBlendStoryPng } from '/src/lib/blendCardCanvas'
import {
  blendMemberNames,
  formatShareableStoryText,
  tasteVibeTranslationKey,
} from '/src/lib/blends'
import { userDisplayLabel } from '/src/lib/invites'
import { coverURL } from '/src/lib/paths'
import { useBlends } from '/src/model/blends'
import { useLibrary } from '/src/model/library'
import { usePlaylistActions } from '/src/model/playlistActions'
import { useTrackActions } from '/src/model/trackActions'
import { useUi } from '/src/model/ui'

const { t } = useI18n()
const router = useRouter()
const blends = useBlends()
const library = useLibrary()
const playlistActions = usePlaylistActions()
const trackActions = useTrackActions()
const ui = useUi()

const blend = blends.storyBlend
const savingImage = ref(false)
const story = computed(() => blend.value?.story || {})
const tasteScore = computed(() =>
  Number(story.value.taste_match ?? blend.value?.taste_match ?? 0)
)
const vibeKey = computed(() =>
  tasteVibeTranslationKey(story.value.vibe, tasteScore.value)
)
const memberNames = computed(() => blendMemberNames(blend.value?.members, 5))
const unitingTrack = computed(
  () => story.value.uniting_track || blend.value?.uniting_track || null
)
const unitingCover = computed(() =>
  unitingTrack.value?.file ? coverURL(unitingTrack.value.file) : ''
)
const sharedGenres = computed(() =>
  Array.isArray(story.value.shared_genres) ? story.value.shared_genres : []
)
const sharedArtists = computed(() =>
  Array.isArray(story.value.shared_artists) ? story.value.shared_artists : []
)
const pairScores = computed(() =>
  Array.isArray(story.value.pair_scores) ? story.value.pair_scores : []
)
const memberFlavors = computed(() =>
  Array.isArray(story.value.member_flavors) ? story.value.member_flavors : []
)
const categoryCounts = computed(() => story.value.category_counts || {})

async function playUnitingTrack() {
  const target = unitingTrack.value
  const b = blend.value
  if (!target?.file || !b) return
  const plName = b.playlist_name || b.name
  await library.loadPlaylistTracks(plName)
  const pl = library.findPlaylist(plName)
  if (pl?.tracks?.length) {
    const idx = pl.tracks.findIndex((tr) => tr.file === target.file)
    trackActions.play(
      pl.tracks,
      idx >= 0 ? idx : 0,
      playlistActions.contextFor(pl)
    )
  }
}

async function copyStoryCard() {
  const text = formatShareableStoryText(blend.value, t)
  if (!text) return
  try {
    await navigator.clipboard.writeText(text)
    ui.toast(t('blend.storyCopiedToast'), { kind: 'success' })
  } catch {
    ui.toast(t('toast.actionFailed'), { kind: 'error' })
  }
}

async function saveStoryImage() {
  if (!blend.value) return
  savingImage.value = true
  try {
    const ok = await downloadBlendStoryPng(blend.value, t)
    if (ok) {
      ui.toast(t('blend.storyImageSavedToast'), { kind: 'success' })
    } else {
      ui.toast(t('toast.actionFailed'), { kind: 'error' })
    }
  } catch {
    ui.toast(t('toast.actionFailed'), { kind: 'error' })
  } finally {
    savingImage.value = false
  }
}

function openBlendPlaylist() {
  const b = blend.value
  if (!b) return
  blends.closeStory()
  router.push({
    name: 'Playlist',
    query: { name: b.playlist_name || b.name },
  })
}
</script>
