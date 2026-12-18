<template>
  <UiModal
    :open="open"
    :title="t('trackArt.title') || 'Choose Track Artwork'"
    :description="modalDescription"
    width="sm:max-w-4xl"
    @close="handleClose"
  >
    <div class="flex flex-col gap-4">
      <!-- Search and Custom Input -->
      <form class="flex gap-2" @submit.prevent="search">
        <label
          class="flex h-11 min-w-0 flex-1 items-center gap-2.5 rounded-control border border-line-3 bg-bg px-3.5 focus-within:border-accent"
        >
          <AppIcon
            :name="isUrlQuery ? 'link' : 'search'"
            :size="16"
            class="text-faint"
          />
          <input
            v-model="query"
            type="text"
            autocomplete="off"
            :placeholder="
              t('trackArt.searchPlaceholder') ||
              'Search song or paste image URL...'
            "
            class="h-full min-w-0 flex-1 bg-transparent text-sm outline-none placeholder:text-faint"
          />
        </label>
        <UiButton
          type="submit"
          variant="primary"
          icon="search"
          :loading="loading"
        >
          {{ t('search.searchButton') || 'Search' }}
        </UiButton>
      </form>

      <!-- Lock Setting & Status Banner -->
      <div
        class="flex flex-wrap items-center justify-between gap-3 rounded-control border border-line-2 bg-surface-2 p-3 text-sm"
      >
        <div class="flex items-center gap-2.5">
          <AppIcon
            :name="isLocked ? 'lock' : 'unlock'"
            :size="18"
            :class="isLocked ? 'text-accent' : 'text-muted'"
          />
          <div>
            <p class="font-medium text-fg">
              {{ t('trackArt.lockLabel') || 'Lock Artwork Against Upgrades' }}
            </p>
            <p class="text-xs text-muted">
              {{
                t('trackArt.lockHint') ||
                'Library Upgrade will never overwrite or change this track artwork.'
              }}
            </p>
          </div>
        </div>
        <div class="flex items-center gap-3">
          <UiSwitch
            v-model="shouldLock"
            :aria-label="t('trackArt.lockLabel') || 'Lock artwork'"
          />
          <UiButton
            v-if="isLocked"
            size="sm"
            variant="ghost"
            icon="unlock"
            :loading="unlocking"
            @click="unlock"
          >
            {{ t('trackArt.unlock') || 'Unlock' }}
          </UiButton>
        </div>
      </div>

      <!-- Error alert -->
      <p v-if="error" class="text-sm text-danger" role="alert">
        {{ error }}
      </p>

      <!-- Loading skeleton -->
      <div
        v-if="loading"
        class="grid grid-cols-2 gap-3.5 sm:grid-cols-3 md:grid-cols-4"
      >
        <div v-for="n in 8" :key="n" class="flex flex-col gap-2">
          <UiSkeleton class="aspect-square !rounded-cover" />
          <UiSkeleton class="h-4 w-2/3" />
        </div>
      </div>

      <!-- Empty state -->
      <div
        v-else-if="!candidates.length"
        class="flex flex-col items-center justify-center py-12 text-center text-muted"
      >
        <AppIcon name="disc" :size="36" class="mb-2 text-faint" />
        <p class="font-medium text-fg">
          {{ t('trackArt.noResults') || 'No track cover options found' }}
        </p>
        <p class="mt-1 max-w-sm text-xs text-muted">
          {{
            t('trackArt.noResultsHint') ||
            'Try searching for artist and title above, or paste an image URL directly.'
          }}
        </p>
      </div>

      <div v-else class="flex flex-col gap-4">
        <!-- Selected Artwork Large Preview & Inspection Card -->
        <div
          v-if="selectedCandidate"
          class="flex flex-col sm:flex-row items-center gap-4 rounded-control border border-accent/40 bg-accent/5 p-3.5 shadow-sm"
        >
          <!-- Large Image with Click-to-Zoom -->
          <div
            class="group relative aspect-square w-36 sm:w-44 shrink-0 cursor-pointer overflow-hidden rounded-cover border-2 border-accent/40 bg-black/40 shadow-md"
            :title="t('trackArt.viewFullSize') || 'Click to view full size'"
            @click="showZoomModal = true"
          >
            <img
              :src="selectedPreviewSrc"
              :alt="selectedCandidate.title || 'Selected artwork'"
              referrerpolicy="no-referrer"
              decoding="async"
              class="size-full object-cover transition-transform duration-200 group-hover:scale-105"
              @error="onPreviewImgError"
            />
            <div
              class="absolute inset-0 flex items-center justify-center bg-black/30 opacity-0 transition-opacity duration-150 group-hover:opacity-100"
            >
              <div
                class="flex items-center gap-1.5 rounded-full bg-black/75 px-2.5 py-1 text-xs font-medium text-white shadow backdrop-blur-xs"
              >
                <AppIcon name="search" :size="13" />
                <span>{{ t('trackArt.viewFullSize') || 'Zoom' }}</span>
              </div>
            </div>
            <div
              class="absolute top-2 left-2 rounded bg-black/70 px-1.5 py-0.5 text-[10px] font-semibold text-white uppercase backdrop-blur-xs shadow"
            >
              {{ selectedCandidate.source_label || selectedCandidate.source }}
            </div>
          </div>

          <!-- Selection details & Comparison -->
          <div class="flex min-w-0 flex-1 flex-col justify-between gap-3 self-stretch">
            <div>
              <div class="flex flex-wrap items-center gap-2">
                <span
                  class="rounded px-2 py-0.5 text-[11px] font-semibold uppercase tracking-wider"
                  :class="sourceBadgeClass(selectedCandidate.source)"
                >
                  {{ selectedCandidate.source_label || selectedCandidate.source }}
                </span>
                <span
                  v-if="selectedCandidate.width"
                  class="rounded bg-surface-3 px-2 py-0.5 font-mono text-xs font-medium text-fg"
                >
                  {{ selectedCandidate.width }} × {{ selectedCandidate.height || selectedCandidate.width }} px
                </span>
                <span
                  v-if="resolutionDiff > 0"
                  class="rounded-full bg-accent/15 px-2 py-0.5 text-[11px] font-semibold text-accent"
                >
                  +{{ resolutionDiff }} px Upgrade
                </span>
              </div>
              <h4 class="mt-2 truncate text-base font-semibold text-fg">
                {{ selectedCandidate.title || track?.title }}
              </h4>
              <p class="truncate text-xs text-muted">
                {{ selectedCandidate.artist || track?.artist }}
              </p>
            </div>

            <!-- Side-by-side comparison with current track artwork -->
            <div
              v-if="currentCandidate && currentCandidate.url !== selectedCandidate.url"
              class="flex flex-wrap items-center gap-3 rounded-control border border-line-2 bg-surface-2 p-2.5 text-xs"
            >
              <div class="flex items-center gap-2">
                <div
                  class="size-11 shrink-0 overflow-hidden rounded-md border border-line-3 bg-black/30"
                >
                  <img
                    :src="currentCandidate.preview_url || currentCandidate.url"
                    referrerpolicy="no-referrer"
                    decoding="async"
                    class="size-full object-cover"
                    alt="Current"
                  />
                </div>
                <div class="flex flex-col">
                  <span class="text-[10px] uppercase font-semibold text-muted">
                    {{ t('trackArt.currentArt') || 'Current' }}
                  </span>
                  <span class="font-mono text-xs text-fg">
                    {{ currentCandidate.width ? `${currentCandidate.width}×${currentCandidate.height || currentCandidate.width}` : 'Existing' }}
                  </span>
                </div>
              </div>

              <AppIcon name="chevron-right" :size="16" class="text-muted" />

              <div class="flex flex-col">
                <span class="text-[10px] uppercase font-semibold text-accent">
                  {{ t('trackArt.newArt') || 'New Selection' }}
                </span>
                <span class="font-mono text-xs font-semibold text-fg">
                  {{ selectedCandidate.width ? `${selectedCandidate.width}×${selectedCandidate.height || selectedCandidate.width} px` : '' }}
                </span>
              </div>

              <UiButton
                size="xs"
                variant="ghost"
                class="ml-auto"
                @click="selectedUrl = currentCandidate.url"
              >
                Keep Current
              </UiButton>
            </div>
          </div>
        </div>

        <!-- Candidate cover grid -->
        <div class="flex flex-col gap-2">
          <div class="flex items-center justify-between text-xs text-muted">
            <span class="font-medium uppercase tracking-wider text-[11px]">
              Available Artwork Options ({{ candidates.length }})
            </span>
            <span class="text-[11px]">Select to preview & compare</span>
          </div>

          <div class="max-h-[46vh] overflow-y-auto pr-1">
            <div class="grid grid-cols-2 gap-3.5 sm:grid-cols-3">
              <button
                v-for="(cand, idx) in candidates"
                :key="`${cand.source}-${cand.url}-${idx}`"
                type="button"
                class="group flex flex-col rounded-xl border-2 p-2 text-left transition-all"
                :class="
                  selectedUrl === cand.url
                    ? 'border-accent bg-accent/10 shadow-md ring-2 ring-accent/30'
                    : 'border-line-2 bg-surface hover:border-line-3 hover:bg-surface-2/60'
                "
                @click="selectedUrl = cand.url"
              >
                <div
                  class="relative w-full shrink-0 overflow-hidden rounded-[10px] bg-surface-3 pb-[100%]"
                >
                  <img
                    v-if="!brokenThumbs[cand.url]"
                    :src="cand.preview_url || cand.url"
                    :alt="cand.title || 'Cover candidate'"
                    referrerpolicy="no-referrer"
                    decoding="async"
                    class="absolute inset-0 h-full w-full object-cover transition-transform duration-200 group-hover:scale-[1.03]"
                    @load="onThumbLoad($event, cand)"
                    @error="onThumbError($event, cand)"
                  />
                  <div
                    v-else
                    class="absolute inset-0 flex flex-col items-center justify-center gap-1 text-xs text-muted"
                  >
                    <AppIcon name="image" :size="24" class="opacity-50" />
                    <span>Preview unavailable</span>
                  </div>
                  <div
                    v-if="selectedUrl === cand.url"
                    class="absolute top-2 right-2 flex size-6 items-center justify-center rounded-full bg-accent text-white shadow-md ring-1 ring-white/30"
                  >
                    <AppIcon name="check" :size="14" />
                  </div>
                  <span
                    class="absolute top-2 left-2 rounded-md bg-black/75 px-2 py-0.5 text-[11px] font-semibold text-white shadow backdrop-blur-xs"
                  >
                    {{ cand.source_label || cand.source }}
                  </span>
                  <span
                    v-if="candidateResolution(cand)"
                    class="absolute bottom-2 left-2 rounded-md bg-black/75 px-2 py-0.5 font-mono text-[11px] font-semibold text-white shadow backdrop-blur-xs"
                  >
                    {{ candidateResolution(cand) }}
                  </span>
                </div>

                <div class="mt-2.5 flex w-full min-w-0 flex-col gap-1 px-0.5">
                  <p
                    class="truncate text-xs font-semibold text-fg"
                    :title="cand.title || track?.title"
                  >
                    {{ cand.title || track?.title || 'Artwork option' }}
                  </p>
                  <div
                    class="flex items-center justify-between gap-2 text-[11px]"
                  >
                    <span
                      class="truncate rounded px-1.5 py-0.5 text-[10px] font-semibold uppercase tracking-wider"
                      :class="sourceBadgeClass(cand.source)"
                    >
                      {{ cand.source_label || cand.source }}
                    </span>
                    <span class="shrink-0 font-mono text-muted">
                      {{ candidateResolution(cand) }}
                    </span>
                  </div>
                </div>
              </button>
            </div>
          </div>
        </div>
      </div>
    </div>

    <template #footer>
      <div class="flex w-full items-center justify-between gap-3">
        <p class="truncate text-xs text-muted">
          <span v-if="selectedCandidate">
            {{ selectedCandidate.source_label }} •
            {{ selectedCandidate.width }}×{{
              selectedCandidate.height || selectedCandidate.width
            }}px
          </span>
        </p>
        <div class="flex items-center gap-2">
          <UiButton variant="ghost" type="button" @click="handleClose">
            {{ t('common.cancel') || 'Cancel' }}
          </UiButton>
          <UiButton
            variant="primary"
            icon="image"
            :loading="saving"
            :disabled="!selectedUrl"
            @click="applyCover"
          >
            {{ t('trackArt.apply') || 'Set Track Art & Lock' }}
          </UiButton>
        </div>
      </div>
    </template>
  </UiModal>

  <!-- Full-size Zoom Modal -->
  <UiModal
    :open="showZoomModal"
    :title="selectedCandidate?.title || t('trackArt.zoomTitle') || 'Artwork Preview'"
    :description="`${selectedCandidate?.source_label || ''} • ${selectedCandidate?.width || ''} × ${selectedCandidate?.height || selectedCandidate?.width || ''} px`"
    width="sm:max-w-2xl"
    @close="showZoomModal = false"
  >
    <div class="flex flex-col items-center justify-center p-2">
      <div
        class="relative max-h-[65vh] max-w-full overflow-hidden rounded-cover border border-line-2 bg-black/40 shadow-xl"
      >
        <img
          :src="selectedPreviewSrc"
          :alt="selectedCandidate?.title || 'Full artwork'"
          referrerpolicy="no-referrer"
          decoding="async"
          class="max-h-[65vh] w-auto max-w-full object-contain"
        />
      </div>
      <div class="mt-4 flex w-full items-center justify-between text-xs text-muted">
        <span>{{ selectedCandidate?.artist }} — {{ selectedCandidate?.title }}</span>
        <span class="font-mono font-medium text-fg">
          {{ selectedCandidate?.width }} × {{ selectedCandidate?.height || selectedCandidate?.width }} px
        </span>
      </div>
    </div>
    <template #footer>
      <div class="flex w-full justify-end">
        <UiButton variant="primary" @click="showZoomModal = false">
          {{ t('common.close') || 'Close' }}
        </UiButton>
      </div>
    </template>
  </UiModal>
</template>

<script setup>
import { computed, ref, watch } from 'vue'
import AppIcon from '../ui/AppIcon.vue'
import UiButton from '../ui/UiButton.vue'
import UiModal from '../ui/UiModal.vue'
import UiSkeleton from '../ui/UiSkeleton.vue'
import UiSwitch from '../ui/UiSwitch.vue'
import API from '/src/model/api'
import { useUi } from '/src/model/ui'
import { useLibrary } from '/src/model/library'
import { useTrackArt } from '/src/model/trackArt'
import { usePlayer } from '/src/model/player'
import { coverURL } from '/src/lib/paths'
import { useI18n } from '/src/i18n'

const { t } = useI18n()
const ui = useUi()
const library = useLibrary()
const { track, close } = useTrackArt()

const open = computed(() => !!track.value)

const query = ref('')
const candidates = ref([])
const selectedUrl = ref('')
const loading = ref(false)
const saving = ref(false)
const unlocking = ref(false)
const isLocked = ref(false)
const shouldLock = ref(true)
const error = ref('')
const showZoomModal = ref(false)
const brokenThumbs = ref({})

const modalDescription = computed(() => {
  const tr = track.value
  if (!tr) return ''
  const parts = [tr.artist, tr.title].filter(Boolean).join(' — ')
  return tr.album ? `${parts} (from ${tr.album})` : parts
})

const isUrlQuery = computed(() => {
  const q = query.value.trim()
  return q.startsWith('http://') || q.startsWith('https://')
})

const currentCandidate = computed(() =>
  candidates.value.find((c) => c.source === 'current')
)

const selectedCandidate = computed(() =>
  candidates.value.find((c) => c.url === selectedUrl.value) ||
  candidates.value[0] ||
  null
)

const selectedPreviewSrc = computed(() => {
  if (!selectedCandidate.value) return ''
  return selectedCandidate.value.preview_url || selectedCandidate.value.url
})

const resolutionDiff = computed(() => {
  if (!selectedCandidate.value || !currentCandidate.value) return 0
  const selW = Number(selectedCandidate.value.width) || 0
  const curW = Number(currentCandidate.value.width) || 0
  return selW > curW ? selW - curW : 0
})

function candidateResolution(cand) {
  const w = Number(cand?.width) || 0
  const h = Number(cand?.height) || w
  return w ? `${w}×${h}` : ''
}

function onThumbLoad(e, cand) {
  const nw = e.target?.naturalWidth || 0
  const nh = e.target?.naturalHeight || 0
  if (nw > 0 && (!cand.width || cand.source === 'custom')) {
    cand.width = nw
    cand.height = nh || nw
  }
}

function onThumbError(e, cand) {
  if (
    cand.preview_url &&
    cand.url &&
    e.target.dataset.fallbackTried !== '1'
  ) {
    e.target.dataset.fallbackTried = '1'
    e.target.src = cand.url
    return
  }
  brokenThumbs.value = { ...brokenThumbs.value, [cand.url]: true }
}

function onPreviewImgError(e) {
  if (
    selectedCandidate.value?.url &&
    e.target.src !== selectedCandidate.value.url
  ) {
    e.target.src = selectedCandidate.value.url
  }
}

function sourceBadgeClass(source) {
  switch (source) {
    case 'itunes':
      return 'bg-purple-500/15 text-purple-400 border border-purple-500/20'
    case 'deezer':
      return 'bg-orange-500/15 text-orange-400 border border-orange-500/20'
    case 'spotify':
      return 'bg-green-500/15 text-green-400 border border-green-500/20'
    case 'youtube-music':
      return 'bg-red-500/15 text-red-400 border border-red-500/20'
    case 'current':
      return 'bg-blue-500/15 text-blue-400 border border-blue-500/20'
    default:
      return 'bg-surface-3 text-muted'
  }
}

function extractErrorMessage(err, fallback = 'Something went wrong') {
  const d = err?.response?.data?.detail
  if (typeof d === 'string' && d.trim()) return d
  if (Array.isArray(d) && d.length > 0) {
    return d.map((e) => e.msg || e.detail || JSON.stringify(e)).join('; ')
  }
  if (typeof err?.message === 'string' && err.message.trim()) return err.message
  return fallback
}

async function loadCovers(overrideQuery = '') {
  const tr = track.value
  if (!tr) return
  loading.value = true
  error.value = ''
  brokenThumbs.value = {}
  try {
    const res = await API.getTrackCoverCandidates(
      tr.file,
      tr.artist,
      tr.album || tr.title,
      overrideQuery,
      tr.title
    )
    candidates.value = res.data?.candidates || []
    isLocked.value = Boolean(res.data?.locked)
    shouldLock.value = true
    if (candidates.value.length && !selectedUrl.value) {
      selectedUrl.value = candidates.value[0].url
    }
  } catch (err) {
    console.error('Failed to search track artwork:', err)
    error.value = extractErrorMessage(
      err,
      t('toast.actionFailed') || 'Failed to search track artwork'
    )
  } finally {
    loading.value = false
  }
}

watch(
  () => track.value,
  (tr) => {
    if (tr) {
      query.value = `${tr.artist || ''} ${tr.title || ''}`.trim()
      selectedUrl.value = ''
      loadCovers()
    } else {
      candidates.value = []
      selectedUrl.value = ''
      error.value = ''
      showZoomModal.value = false
      brokenThumbs.value = {}
    }
  },
  { immediate: true }
)

function handleClose() {
  showZoomModal.value = false
  close()
}

async function search() {
  const q = query.value.trim()
  if (!q) return
  if (isUrlQuery.value) {
    const existing = candidates.value.find((c) => c.url === q)
    if (!existing) {
      candidates.value.unshift({
        source: 'custom',
        source_label: 'Custom URL',
        url: q,
        preview_url: `/api/cover/proxy?url=${encodeURIComponent(q)}`,
        width: 0,
        height: 0,
        title: track.value?.title || '',
        artist: track.value?.artist || '',
      })
    }
    selectedUrl.value = q
    return
  }
  await loadCovers(q)
}

async function applyCover() {
  const tr = track.value
  if (!tr || !selectedUrl.value || saving.value) return
  saving.value = true
  error.value = ''
  try {
    const res = await API.setTrackCover(
      tr.file,
      selectedUrl.value,
      shouldLock.value
    )
    isLocked.value = Boolean(res.data?.locked)
    const newVersion = res.data?.mtime || Date.now()
    const newCover = coverURL(tr.file, newVersion)

    // Instantly update target track in-place
    tr.cover = newCover
    tr.hasCover = true
    tr.artwork_locked = shouldLock.value

    // Invalidate across reactive store, collections, and active player
    library.bustTrackCover(tr.file, newVersion)
    usePlayer().updateTrackCover(tr.file, newCover)

    ui.toast(
      shouldLock.value
        ? t('trackArt.appliedAndLocked') ||
            'Track artwork updated and locked against upgrades.'
        : t('trackArt.applied') || 'Track artwork updated.',
      { kind: 'success' }
    )
    await library.load({ force: true })
    handleClose()
  } catch (err) {
    console.error('Failed to apply track cover:', err)
    error.value = extractErrorMessage(
      err,
      t('toast.actionFailed') || 'Failed to apply track artwork'
    )
  } finally {
    saving.value = false
  }
}

async function unlock() {
  const tr = track.value
  if (!tr || unlocking.value) return
  unlocking.value = true
  try {
    await API.unlockTrackCover(tr.file)
    isLocked.value = false
    ui.toast(
      t('trackArt.unlocked') ||
        'Track artwork unlocked. Future Library Upgrades may replace it.',
      { kind: 'neutral' }
    )
    await library.load({ force: true })
  } catch (err) {
    console.error('Failed to unlock track cover:', err)
    error.value = extractErrorMessage(
      err,
      t('toast.actionFailed') || 'Failed to unlock track artwork'
    )
  } finally {
    unlocking.value = false
  }
}
</script>
