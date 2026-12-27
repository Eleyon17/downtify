<template>
  <!-- Thin trigger zone at top of viewport so hovering or tapping top edge reveals the header -->
  <div
    v-if="!isAlwaysVisible && !isRevealed"
    class="fixed top-0 inset-x-0 h-3 z-40 pointer-events-auto"
    @mouseenter="isHovered = true"
    @touchstart.passive="isHovered = true"
    @click="isHovered = true"
  />

  <header
    class="sticky top-0 z-30 transition-[height,max-height,opacity,background-color,border-color] duration-300 ease-in-out border-b"
    :class="
      isRevealed
        ? 'h-16 md:h-[72px] max-h-20 border-line bg-bg/85 backdrop-blur-xl supports-[backdrop-filter]:bg-bg/70 opacity-100 pointer-events-auto'
        : 'h-0 max-h-0 border-transparent bg-transparent opacity-0 overflow-hidden pointer-events-none'
    "
    @mouseenter="isHovered = true"
    @mouseleave="isHovered = false"
    @focusin="isFocusedWithin = true"
    @focusout="handleFocusOut"
  >
    <div
      class="mx-auto flex h-16 max-w-[1680px] items-center gap-2 px-4 sm:gap-3 sm:px-6 md:h-[72px] lg:px-10 transition-transform duration-300"
      :class="isRevealed ? 'translate-y-0' : '-translate-y-2'"
    >
      <div class="flex shrink-0 items-center gap-1.5 md:hidden">
        <RouterLink
          :to="{ name: 'Settings', params: { section: 'invites' } }"
          class="flex shrink-0 items-center gap-2"
          :title="t('invites.openSettings')"
        >
          <UserAvatar
            :user="auth.user.value"
            :size="30"
            :badge="invites.badgeCount.value"
          />
          <span
            class="max-w-[84px] truncate text-sm font-bold text-fg sm:max-w-[132px]"
            >{{ userDisplayLabel(auth.user.value) }}</span
          >
        </RouterLink>
        <button
          v-if="!auth.authDisabled.value"
          type="button"
          class="relative flex h-7 min-w-7 items-center justify-center rounded-full border border-line-2 bg-surface-2/80 px-1.5 text-muted transition-colors hover:bg-surface-2 hover:text-fg"
          :title="t('auth.switchAccount')"
          :aria-label="t('auth.switchAccount')"
          @click="auth.openSwitcher()"
        >
          <AppIcon name="repeat" :size="13" />
          <span
            v-if="auth.accounts.value.length > 1"
            class="tabular ml-1 text-[10px] font-bold text-accent"
            >{{ auth.accounts.value.length }}</span
          >
        </button>
      </div>
      <div class="hidden items-center gap-1 md:flex">
        <UiIconButton
          icon="chevron-left"
          :label="t('nav.back')"
          size="sm"
          :disabled="!canGoBack"
          @click="router.back()"
        />
        <UiIconButton
          icon="chevron-right"
          :label="t('nav.forward')"
          size="sm"
          :disabled="!canGoForward"
          @click="router.forward()"
        />
      </div>
      <GlobalSearch
        class="min-w-0 flex-1 md:max-w-xl"
        :is-hovered="isHovered"
        @focus="isSearchFocused = true"
        @blur="isSearchFocused = false"
      />
      <div class="ml-auto hidden items-center gap-1 sm:flex">
        <UiIconButton
          icon="keyboard"
          :label="t('shortcuts.title')"
          class="hidden lg:inline-flex"
          @click="openShortcuts"
        />
        <UiIconButton
          :icon="theme.resolved.value === 'dark' ? 'sun' : 'moon'"
          :label="
            theme.resolved.value === 'dark'
              ? t('settings.themeLight')
              : t('settings.themeDark')
          "
          @click="theme.toggle()"
        />
      </div>
    </div>
  </header>
</template>

<script setup>
import { computed, onBeforeUnmount, onMounted, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import AppIcon from '../ui/AppIcon.vue'
import UiIconButton from '../ui/UiIconButton.vue'
import UserAvatar from '../ui/UserAvatar.vue'
import GlobalSearch from './GlobalSearch.vue'
import { userDisplayLabel } from '/src/lib/invites'
import { useAuth } from '/src/model/auth'
import { useInvites } from '/src/model/invites'
import { useTheme } from '/src/model/theme'
import { useI18n } from '/src/i18n'

const { t } = useI18n()
const router = useRouter()
const route = useRoute()
const auth = useAuth()
const invites = useInvites()
const theme = useTheme()
const isHovered = ref(false)
const isSearchFocused = ref(false)
const isFocusedWithin = ref(false)
const isTouchDevice = ref(false)

let touchMediaQuery = null

function syncTouchMode() {
  isTouchDevice.value = Boolean(touchMediaQuery?.matches)
}

function handleFocusOut(e) {
  if (!e.currentTarget?.contains(e.relatedTarget)) {
    isFocusedWithin.value = false
  }
}

const isAlwaysVisible = computed(
  () =>
    isTouchDevice.value ||
    route.name === 'Search' ||
    String(route.path || '').startsWith('/search')
)

const isRevealed = computed(
  () =>
    isAlwaysVisible.value ||
    isHovered.value ||
    isSearchFocused.value ||
    isFocusedWithin.value
)

function handleGlobalKeydown(e) {
  if ((e.ctrlKey || e.metaKey) && e.key.toLowerCase() === 'k') {
    isSearchFocused.value = true
  }
}

onMounted(() => {
  window.addEventListener('keydown', handleGlobalKeydown)
  if (typeof window.matchMedia === 'function') {
    touchMediaQuery = window.matchMedia('(hover: none), (pointer: coarse)')
    syncTouchMode()
    touchMediaQuery.addEventListener?.('change', syncTouchMode)
  }
})

onBeforeUnmount(() => {
  window.removeEventListener('keydown', handleGlobalKeydown)
  touchMediaQuery?.removeEventListener?.('change', syncTouchMode)
})

// vue-router records where history can go in history.state.
const canGoBack = computed(() => {
  route.fullPath
  return !!window.history.state?.back
})
const canGoForward = computed(() => {
  route.fullPath
  return !!window.history.state?.forward
})

function openShortcuts() {
  window.dispatchEvent(new KeyboardEvent('keydown', { key: '?' }))
}
</script>
