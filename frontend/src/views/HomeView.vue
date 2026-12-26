<template>
  <div
    class="mx-auto flex max-w-[1680px] flex-col gap-10 px-4 pt-6 sm:px-6 md:pt-8 lg:px-10"
  >
    <!-- Active downloads (only when items are downloading) -->
    <section
      v-if="showActiveDownloads && displayActiveItems.length"
      class="flex flex-col gap-3 rounded-panel border border-line-2 bg-surface p-4 sm:p-5 animate-rise"
    >
      <div class="flex items-center justify-between">
        <div class="flex items-center gap-2">
          <AppIcon name="download" :size="18" class="text-accent animate-pulse" />
          <h2 class="text-sm font-semibold">{{ t('home.downloading') }}</h2>
        </div>
        <RouterLink
          :to="{ name: 'Queue' }"
          class="text-[13px] font-semibold text-accent hover:text-accent-hi"
        >
          {{ t('home.openQueue') }}
        </RouterLink>
      </div>

      <ul class="flex flex-col gap-2.5">
        <li
          v-for="item in displayActiveItems"
          :key="item.key"
          class="flex items-center gap-3"
        >
          <CoverArt
            :src="item.song.cover_url"
            :name="item.song.album_name || item.song.name"
            rounded="rounded-[8px]"
            :letter-size="13"
            class="size-10 shrink-0"
          />
          <div class="min-w-0 flex-1">
            <div class="flex items-center justify-between gap-2">
              <div class="flex min-w-0 flex-wrap items-center gap-1.5">
                <span class="truncate text-[13px] font-semibold">{{
                  item.song.name
                }}</span>
                <span
                  v-if="item.origin"
                  class="inline-flex max-w-[220px] shrink-0 items-center rounded-full bg-accent/12 px-2 py-0.5 text-[11px] font-medium text-accent"
                  :title="item.origin"
                >
                  <span class="truncate">{{ item.origin }}</span>
                </span>
              </div>
              <SourceBadge
                v-if="item.provider"
                :source="item.provider"
                compact
              />
            </div>
            <UiProgress
              class="mt-1.5"
              :value="item.progress"
              :indeterminate="!item.progress"
              color="bg-emerald-500"
              track="bg-emerald-500/20"
            />
          </div>
        </li>
      </ul>
      <p
        v-if="waiting"
        class="border-t border-line pt-2 text-xs text-muted"
      >
        {{ t('home.waiting', { count: waiting }) }}
      </p>
    </section>

    <!-- Daily Mix Hero -->
    <section
      v-if="suggestedMix && suggestedMix.tracks?.length"
      class="relative overflow-hidden rounded-panel border border-line-2 bg-gradient-to-br from-surface via-surface-2/60 to-surface p-6 sm:p-8 md:p-10 animate-rise shadow-lg"
    >
      <!-- Background ambient glow -->
      <div
        class="pointer-events-none absolute -top-24 -right-24 size-80 rounded-full bg-accent/15 blur-3xl"
        aria-hidden="true"
      />
      <div
        class="pointer-events-none absolute -bottom-24 -left-24 size-72 rounded-full bg-accent-2/10 blur-3xl"
        aria-hidden="true"
      />

      <div class="relative flex flex-col-reverse items-center justify-between gap-8 md:flex-row md:gap-12">
        <!-- Left: Text and Play Button -->
        <div class="flex flex-col items-center gap-4 text-center md:items-start md:text-left min-w-0">
          <div class="flex flex-col gap-1.5">
            <h1 class="text-display text-3xl font-extrabold tracking-tight sm:text-4xl lg:text-5xl text-fg">
              Daily Mix
            </h1>
            <p class="text-sm sm:text-base text-muted max-w-lg line-clamp-2">
              {{ mixSubtitle }}
            </p>
          </div>

          <div class="pt-2">
            <UiButton
              variant="primary"
              size="lg"
              icon="play"
              class="!h-13 !px-7 text-base font-semibold shadow-lg shadow-accent/25 hover:shadow-accent/40 hover:scale-[1.02] active:scale-[0.98] transition-all cursor-pointer"
              @click="playSuggestedMix()"
            >
              Play
            </UiButton>
          </div>
        </div>

        <!-- Right: Stylized Album Art Orbs -->
        <div class="relative flex items-center justify-center shrink-0 py-4 px-2">
          <!-- Central ambient glow behind orbs -->
          <div
            class="pointer-events-none absolute size-48 sm:size-64 rounded-full bg-gradient-to-tr from-accent/20 to-accent-2/20 blur-2xl"
            aria-hidden="true"
          />

          <!-- Orb cluster -->
          <div class="relative flex items-center -space-x-5 sm:-space-x-7 md:-space-x-8">
            <div
              v-for="(orb, idx) in orbs"
              :key="idx"
              :title="orb.artist"
              class="group relative shrink-0 overflow-hidden rounded-full bg-surface-3 shadow-xl ring-2 ring-surface border border-line-2 transition-all duration-200 hover:scale-110 hover:z-40 hover:ring-accent cursor-pointer select-none"
              :class="[orb.sizeClass, orb.zIndex]"
              @click="playSuggestedMix(orb.artist)"
            >
              <img
                :src="orb.photo"
                class="size-full object-cover transition-transform duration-300 group-hover:scale-105"
                :alt="orb.artist"
                loading="lazy"
                @error="onOrbImageError($event, orb.fallbackCover)"
              />
              <!-- Quick Fade-in Artist Name Overlay -->
              <div
                class="pointer-events-none absolute inset-0 flex items-center justify-center rounded-full bg-black/60 p-2 text-center opacity-0 transition-opacity duration-150 group-hover:opacity-100"
              >
                <span class="text-xs sm:text-sm font-bold text-white drop-shadow-md line-clamp-2 px-1 leading-snug">
                  {{ orb.artist }}
                </span>
              </div>
            </div>
          </div>
        </div>
      </div>
    </section>

    <!-- Made for Us (Spotify Blend Hub: Made for Two & Group Blends) -->
    <section
      v-if="blends.blends.value.length"
      class="flex flex-col gap-4 animate-rise [animation-delay:60ms]"
    >
      <div class="flex items-center justify-between gap-4">
        <div class="flex items-center gap-2.5">
          <span
            class="flex size-8 items-center justify-center rounded-[10px] bg-accent/12 text-accent"
          >
            <AppIcon name="users" :size="16" />
          </span>
          <h2 class="text-display text-xl font-bold tracking-tight sm:text-2xl">
            {{ t('blend.homeHubTitle') }}
          </h2>
        </div>
        <RouterLink
          :to="{ name: 'Settings', params: { section: 'invites' } }"
          class="inline-flex items-center gap-1 rounded-full border border-line-2 bg-surface px-3 py-1 text-xs font-semibold text-muted transition-colors hover:border-accent/40 hover:text-fg"
        >
          <span>{{ t('invites.navTitle') }}</span>
          <AppIcon name="chevron-right" :size="13" />
        </RouterLink>
      </div>

      <div class="grid gap-4 sm:grid-cols-2 xl:grid-cols-3">
        <article
          v-for="b in blends.blends.value.slice(0, 6)"
          :key="b.id"
          class="group relative flex flex-col justify-between gap-4 overflow-hidden rounded-panel border border-line-2 bg-gradient-to-br from-surface via-surface-2/70 to-surface p-4 shadow-md transition-all hover:border-accent/40 sm:p-5"
        >
          <div
            class="pointer-events-none absolute -top-16 -right-16 size-44 rounded-full bg-accent/12 blur-2xl"
            aria-hidden="true"
          />
          <div class="relative flex items-start justify-between gap-3">
            <div class="flex items-center -space-x-2.5">
              <UserAvatar
                v-for="m in (b.members || []).slice(0, 5)"
                :key="m.id"
                :user="m"
                :size="40"
                class="ring-2 ring-surface"
              />
            </div>
            <span
              class="inline-flex shrink-0 items-center gap-1 rounded-full border border-accent/35 bg-accent/12 px-2.5 py-0.5 text-[11px] font-bold text-accent"
            >
              <AppIcon name="sparkle" :size="11" />
              {{ t('blend.tasteMatchPct', { score: b.taste_match || 0 }) }}
            </span>
          </div>

          <div class="relative flex min-w-0 flex-col gap-1">
            <span
              class="text-[11px] font-bold tracking-[0.08em] text-accent uppercase"
            >
              {{
                (b.member_count || b.members?.length || 2) <= 2
                  ? t('blend.madeForTwoBadge')
                  : t('blend.groupBlendBadge', {
                      count: b.member_count || b.members?.length || 3,
                    })
              }}
            </span>
            <RouterLink
              :to="{
                name: 'Playlist',
                query: { name: b.playlist_name || b.name },
              }"
              class="truncate text-lg font-extrabold tracking-tight text-fg hover:text-accent"
            >
              {{ b.name }}
            </RouterLink>
            <p class="truncate text-xs text-muted">
              {{ blendMemberNames(b.members, 4) }} ·
              {{ t('common.tracks', { count: b.track_count || 0 }) }} ·
              {{ t('blend.updatesDaily') }}
            </p>
          </div>

          <div class="relative flex flex-wrap items-center gap-2 pt-1">
            <UiButton
              size="sm"
              variant="primary"
              icon="play"
              @click="playHomeBlend(b)"
            >
              {{ t('actions.play') }}
            </UiButton>
            <UiButton
              size="sm"
              variant="secondary"
              icon="sparkle"
              @click="blends.openStory(b)"
            >
              {{ t('blend.viewStory') }}
            </UiButton>
            <UiButton
              size="sm"
              variant="ghost"
              icon="playlist"
              :to="{
                name: 'Playlist',
                query: { name: b.playlist_name || b.name },
              }"
            >
              {{ t('blend.openPlaylist') }}
            </UiButton>
          </div>
        </article>
      </div>
    </section>

    <!-- Jump back in -->
    <section
      v-if="jumpSpotlight"
      class="flex flex-col gap-4 animate-rise [animation-delay:80ms]"
    >
      <div class="flex items-center justify-between gap-4">
        <div class="flex items-center gap-2.5">
          <span
            class="flex size-8 items-center justify-center rounded-[10px] bg-accent/12 text-accent"
          >
            <AppIcon name="clock" :size="16" />
          </span>
          <h2 class="text-display text-xl font-bold tracking-tight sm:text-2xl">
            {{ t('home.jumpBackIn') }}
          </h2>
        </div>
        <button
          type="button"
          class="inline-flex cursor-pointer items-center gap-1 rounded-full border border-line-2 bg-surface px-3 py-1 text-xs font-semibold text-muted transition-colors hover:border-accent/40 hover:text-fg lg:hidden"
          @click="openAllRecent"
        >
          <span>Show all</span>
          <AppIcon name="chevron-right" :size="13" />
        </button>
      </div>

      <div
        class="grid items-stretch gap-4"
        :class="
          jumpRail.length
            ? 'lg:grid-cols-[minmax(0,1.2fr)_minmax(0,1fr)]'
            : ''
        "
      >
        <!-- Large Spotlight Panel (desktop lg+ only) -->
        <article
          class="group relative hidden flex-col justify-center overflow-hidden rounded-panel border border-line-2 bg-surface p-4 shadow-lg transition-colors hover:border-line-3 sm:p-5 lg:flex"
        >
          <!-- Ambient blurred artwork glow -->
          <img
            v-if="jumpSpotlight.cover"
            :src="jumpSpotlight.cover"
            alt=""
            aria-hidden="true"
            class="pointer-events-none absolute inset-0 size-full scale-125 object-cover opacity-20 blur-3xl saturate-150 transition-opacity duration-300 group-hover:opacity-28"
          />
          <div
            class="pointer-events-none absolute -top-20 -right-20 size-56 rounded-full bg-accent/15 blur-3xl"
            aria-hidden="true"
          />
          <div
            class="pointer-events-none absolute inset-0 bg-gradient-to-br from-surface/75 via-surface/85 to-surface/95"
            aria-hidden="true"
          />

          <!-- Main aligned row: Large artwork + vertically centered metadata & buttons -->
          <div
            class="relative flex flex-col items-center gap-5 sm:flex-row sm:items-center sm:gap-6"
          >
            <button
              type="button"
              class="group/cover relative block size-56 shrink-0 cursor-pointer overflow-hidden rounded-[18px] leading-none shadow-2xl ring-1 ring-white/15 transition-transform duration-200 hover:scale-[1.02] sm:size-64 lg:size-[272px]"
              :aria-label="jumpSpotlight.title"
              @click="playJumpItem(jumpSpotlight)"
            >
              <CoverArt
                :src="jumpSpotlight.cover"
                :covers="jumpSpotlight.covers"
                :fallback="jumpSpotlight.fallback"
                :name="jumpSpotlight.title"
                :icon="jumpIcon(jumpSpotlight.type)"
                rounded="rounded-[16px]"
                :letter-size="48"
                :icon-size="40"
                class="size-full"
              />
              <span
                class="absolute inset-0 flex items-center justify-center bg-black/35 opacity-0 transition-opacity duration-150 group-hover/cover:opacity-100"
              >
                <span
                  class="flex size-13 items-center justify-center rounded-full bg-accent text-on-accent shadow-lg"
                >
                  <AppIcon
                    :name="isJumpItemPlaying(jumpSpotlight) ? 'pause' : 'play'"
                    :size="22"
                  />
                </span>
              </span>
            </button>

            <div
              class="flex min-w-0 flex-1 flex-col items-center justify-center gap-3 text-center sm:items-start sm:text-left"
            >
              <!-- Status + duration pill row -->
              <div
                class="flex flex-wrap items-center justify-center gap-2 sm:justify-start"
              >
                <span
                  v-if="isJumpItemPlaying(jumpSpotlight)"
                  class="inline-flex items-center gap-1.5 rounded-full bg-accent/15 px-3 py-1 text-[11px] font-semibold text-accent"
                >
                  <EqBars :size="10" />
                  {{ t('player.playing') }}
                </span>
                <span
                  v-else
                  class="inline-flex items-center gap-1.5 rounded-full border border-line-2 bg-surface-2/85 px-3 py-1 text-[11px] font-semibold text-muted"
                >
                  <AppIcon name="music" :size="12" class="text-accent" />
                  Just Played
                </span>

                <span
                  v-if="jumpSpotlight.duration"
                  class="tabular rounded-full bg-surface-2/80 px-2.5 py-1 text-[11px] font-medium text-muted"
                >
                  {{ formatDuration(jumpSpotlight.duration) }}
                </span>
                <span
                  v-else-if="jumpSpotlight.kindLabel"
                  class="rounded-full bg-surface-2/80 px-2.5 py-1 text-[11px] font-medium text-muted"
                >
                  {{ jumpSpotlight.kindLabel }}
                </span>
              </div>

              <!-- Title + Artist / Album -->
              <div class="w-full min-w-0">
                <h3
                  class="text-display line-clamp-2 text-2xl font-extrabold leading-tight tracking-tight text-fg sm:text-3xl"
                >
                  {{ jumpSpotlight.title }}
                </h3>
                <p class="mt-1 truncate text-sm font-medium text-muted">
                  {{ jumpSpotlight.subtitle }}
                  <template
                    v-if="jumpSpotlight.album && jumpSpotlight.type === 'track'"
                  >
                    · {{ jumpSpotlight.album }}
                  </template>
                </p>
              </div>

              <UiProgress
                v-if="isCurrentSpotlight(jumpSpotlight)"
                class="w-full"
                :value="player.progressPct.value"
                :height="3"
              />

              <div
                v-if="jumpSpotlight.route"
                class="flex flex-wrap items-center justify-center gap-2.5 pt-1 sm:justify-start"
              >
                <UiButton
                  variant="secondary"
                  size="sm"
                  :to="jumpSpotlight.route"
                  icon-right="arrow-up-right"
                >
                  {{
                    jumpSpotlight.type === 'track'
                      ? t('home.kind.album')
                      : t('search.open')
                  }}
                </UiButton>
              </div>
            </div>
          </div>
        </article>

        <!-- Mobile strip (< lg): newest recently played locked leftmost, expanding right off-screen -->
        <div
          v-if="mobileRecentItems.length"
          ref="mobileRecentRailRef"
          class="-mx-4 flex gap-3.5 overflow-x-auto px-4 pb-1 [scrollbar-width:none] sm:-mx-6 sm:px-6 lg:hidden"
        >
          <button
            v-for="(entry, idx) in mobileRecentItems"
            :key="`m-${entry.id}`"
            type="button"
            class="group flex w-32 shrink-0 cursor-pointer flex-col gap-1.5 text-left"
            @click="playJumpItem(entry)"
          >
            <div
              class="relative size-32 overflow-hidden rounded-[14px] bg-surface-3 shadow-md ring-1"
              :class="
                isJumpItemPlaying(entry) || idx === 0
                  ? 'ring-accent/60'
                  : 'ring-line-2/70'
              "
            >
              <CoverArt
                :src="entry.cover"
                :covers="entry.covers"
                :fallback="entry.fallback"
                :name="entry.title"
                :icon="jumpIcon(entry.type)"
                rounded="rounded-[14px]"
                :letter-size="28"
                :icon-size="30"
                class="size-32"
              />
              <span
                class="absolute right-2 bottom-2 flex size-8 items-center justify-center rounded-full shadow-md"
                :class="
                  isJumpItemPlaying(entry)
                    ? 'bg-accent text-on-accent'
                    : 'bg-black/65 text-white'
                "
              >
                <EqBars v-if="isJumpItemPlaying(entry)" :size="12" />
                <AppIcon v-else name="play" :size="14" />
              </span>
            </div>
            <span
              class="truncate text-xs font-semibold leading-tight"
              :class="isJumpItemPlaying(entry) ? 'text-accent' : 'text-fg'"
            >
              {{ entry.title }}
            </span>
            <span v-if="entry.subtitle" class="truncate text-[11px] text-muted">
              {{ entry.subtitle }}
            </span>
          </button>
        </div>

        <!-- Side Rail (desktop lg+): Recently played songs from library -->
        <div
          v-if="jumpRail.length"
          class="hidden flex-col rounded-panel border border-line-2 bg-surface/90 p-3.5 shadow-md sm:p-4 lg:flex"
        >
          <div
            class="flex items-center justify-between px-2 pb-2.5 text-[11px] font-semibold tracking-wider text-muted uppercase"
          >
            <span>Recently Played</span>
            <button
              type="button"
              class="inline-flex cursor-pointer items-center gap-1 rounded-full border border-line-2 bg-surface-2/80 px-2.5 py-0.5 text-[11px] font-semibold tracking-normal text-muted normal-case transition-colors hover:border-accent/40 hover:text-fg"
              @click="openAllRecent"
            >
              <span>Show all</span>
              <AppIcon name="chevron-right" :size="12" />
            </button>
          </div>
          <div class="flex flex-1 flex-col justify-center gap-1.5">
            <div
              v-for="entry in jumpRail"
              :key="entry.id"
              role="button"
              tabindex="0"
              class="group flex cursor-pointer items-center gap-3 rounded-[12px] border border-transparent p-2 transition-all hover:translate-x-0.5 hover:border-line-2 hover:bg-surface-2/85"
              @click="playJumpItem(entry)"
              @keydown.enter.prevent="playJumpItem(entry)"
            >
              <div
                class="relative size-12 shrink-0 overflow-hidden rounded-[9px] bg-surface-3 shadow-sm"
              >
                <CoverArt
                  :src="entry.cover"
                  :covers="entry.covers"
                  :fallback="entry.fallback"
                  :name="entry.title"
                  :icon="jumpIcon(entry.type)"
                  rounded="rounded-[9px]"
                  :letter-size="16"
                  :icon-size="18"
                  class="size-12"
                />
                <span
                  class="absolute inset-0 flex items-center justify-center bg-black/50 text-white opacity-0 transition-opacity duration-150 group-hover:opacity-100"
                >
                  <AppIcon
                    :name="isJumpItemPlaying(entry) ? 'pause' : 'play'"
                    :size="16"
                  />
                </span>
              </div>

              <div class="flex min-w-0 flex-1 flex-col">
                <span
                  class="truncate text-sm font-semibold text-fg transition-colors group-hover:text-accent"
                >
                  {{ entry.title }}
                </span>
                <span class="truncate text-xs text-muted">
                  <template v-if="entry.subtitle">{{ entry.subtitle }}</template>
                  <template v-if="entry.subtitle && entry.kindLabel"> · </template>
                  <template v-if="entry.kindLabel">{{ entry.kindLabel }}</template>
                </span>
              </div>

              <div class="flex shrink-0 items-center gap-2">
                <EqBars v-if="isJumpItemPlaying(entry)" :size="12" />
                <span
                  v-else-if="entry.duration"
                  class="tabular text-xs text-faint"
                >
                  {{ formatDuration(entry.duration) }}
                </span>
                <RouterLink
                  v-if="entry.route"
                  :to="entry.route"
                  class="flex size-7 items-center justify-center rounded-full text-faint transition-colors hover:bg-surface hover:text-fg"
                  :title="entry.title"
                  @click.stop
                >
                  <AppIcon name="chevron-right" :size="15" />
                </RouterLink>
              </div>
            </div>
          </div>
        </div>
      </div>
    </section>

    <!-- Playlists -->
    <section
      v-if="recentPlaylists.length"
      class="flex flex-col gap-4 animate-rise [animation-delay:160ms]"
    >
      <div class="flex items-center justify-between gap-4">
        <div class="flex items-center gap-2.5">
          <span
            class="flex size-8 items-center justify-center rounded-[10px] bg-accent/12 text-accent"
          >
            <AppIcon name="playlist" :size="16" />
          </span>
          <h2 class="text-display text-xl font-bold tracking-tight sm:text-2xl">
            {{ t('home.playlists') }}
          </h2>
        </div>
        <RouterLink
          :to="{ name: 'Library', params: { tab: 'playlists' } }"
          class="inline-flex items-center gap-1 rounded-full border border-line-2 bg-surface px-3.5 py-1.5 text-xs font-semibold text-muted transition-colors hover:border-accent/40 hover:text-fg"
        >
          <span>{{ t('common.seeAll') }}</span>
          <AppIcon name="chevron-right" :size="14" />
        </RouterLink>
      </div>

      <div class="grid gap-4 sm:grid-cols-2 lg:grid-cols-3">
        <article
          v-for="playlist in recentPlaylists"
          :key="playlist.key"
          class="group relative flex items-center gap-4 overflow-hidden rounded-[18px] border border-line-2 bg-surface p-3.5 shadow-sm transition-all duration-200 hover:-translate-y-0.5 hover:border-accent/40 hover:shadow-xl hover:shadow-black/20"
        >
          <!-- Ambient playlist artwork wash -->
          <img
            v-if="playlistBackdrop(playlist)"
            :src="playlistBackdrop(playlist)"
            alt=""
            aria-hidden="true"
            class="pointer-events-none absolute inset-0 size-full scale-125 object-cover opacity-15 blur-2xl saturate-150 transition-opacity duration-300 group-hover:opacity-25"
          />
          <div
            v-else-if="playlist.liked"
            class="pointer-events-none absolute -top-12 -right-12 size-44 rounded-full bg-rose-500/20 blur-3xl"
            aria-hidden="true"
          />
          <div
            class="pointer-events-none absolute inset-0 bg-gradient-to-r from-surface/90 via-surface/82 to-surface/70"
            aria-hidden="true"
          />

          <RouterLink
            :to="{ name: 'Playlist', query: { name: playlist.name } }"
            class="relative shrink-0 overflow-hidden rounded-[12px] shadow-lg ring-1 ring-white/10 transition-transform duration-200 group-hover:scale-[1.03]"
            :aria-label="playlist.title"
          >
            <CoverArt
              :src="playlist.cover"
              :covers="playlist.covers"
              :name="playlist.title"
              :icon="playlist.liked ? 'heart' : 'playlist'"
              :symbol="playlist.liked"
              rounded="rounded-[12px]"
              :letter-size="24"
              :icon-size="26"
              class="size-20"
            />
          </RouterLink>

          <RouterLink
            :to="{ name: 'Playlist', query: { name: playlist.name } }"
            class="relative flex min-w-0 flex-1 flex-col gap-1"
          >
            <span
              class="inline-flex w-fit items-center gap-1 text-[10px] font-semibold tracking-wider uppercase"
              :class="playlist.liked ? 'text-rose-400' : 'text-accent'"
            >
              <AppIcon
                :name="
                  playlist.liked
                    ? 'heart'
                    : playlist.monitored
                      ? 'radar'
                      : 'playlist'
                "
                :size="11"
              />
              <span>{{
                playlist.liked
                  ? 'Liked'
                  : playlist.monitored
                    ? 'Monitored'
                    : t('home.kind.playlist')
              }}</span>
            </span>
            <span
              class="text-display truncate text-base font-bold text-fg transition-colors group-hover:text-accent"
            >
              {{ playlist.title }}
            </span>
            <span class="truncate text-xs text-muted">
              {{ t('common.tracks', { count: itemTrackCount(playlist) }) }}
            </span>
          </RouterLink>

          <button
            type="button"
            class="relative flex size-11 shrink-0 cursor-pointer items-center justify-center rounded-full border border-line-2 bg-surface-2/90 text-fg shadow-md transition-all duration-200 group-hover:scale-105 group-hover:border-accent group-hover:bg-accent group-hover:text-on-accent"
            :aria-label="t('actions.playItem', { name: playlist.title })"
            @click.stop="playlistActions.play(playlist)"
          >
            <AppIcon name="play" :size="16" />
          </button>
        </article>
      </div>
    </section>

    <!-- Recently added -->
    <section
      v-if="recentAlbums.length"
      class="flex flex-col gap-4 animate-rise [animation-delay:240ms]"
    >
      <div class="flex items-center justify-between gap-4">
        <div class="flex items-center gap-2.5">
          <span
            class="flex size-8 items-center justify-center rounded-[10px] bg-accent/12 text-accent"
          >
            <AppIcon name="disc" :size="16" />
          </span>
          <h2 class="text-display text-xl font-bold tracking-tight sm:text-2xl">
            {{ t('home.recentlyAdded') }}
          </h2>
        </div>
        <RouterLink
          :to="{ name: 'Library', params: { tab: 'albums' } }"
          class="inline-flex items-center gap-1 rounded-full border border-line-2 bg-surface px-3.5 py-1.5 text-xs font-semibold text-muted transition-colors hover:border-accent/40 hover:text-fg"
        >
          <span>{{ t('common.seeAll') }}</span>
          <AppIcon name="chevron-right" :size="14" />
        </RouterLink>
      </div>

      <div
        class="grid grid-cols-2 gap-4 sm:grid-cols-3 md:grid-cols-4 lg:grid-cols-5 2xl:grid-cols-6"
      >
        <article
          v-for="album in recentAlbums"
          :key="album.key"
          class="group relative flex flex-col overflow-hidden rounded-[16px] border border-line-2/80 bg-surface p-2.5 shadow-sm transition-all duration-200 hover:-translate-y-1 hover:border-accent/40 hover:bg-surface-2/60 hover:shadow-xl hover:shadow-black/20"
        >
          <div
            class="relative aspect-square w-full overflow-hidden rounded-[11px] bg-surface-3 shadow-md"
          >
            <RouterLink
              :to="{
                name: 'Album',
                query: { artist: album.artist, title: album.title },
              }"
              class="block size-full"
              :aria-label="album.title"
            >
              <CoverArt
                :src="album.cover"
                :name="album.title"
                icon="disc"
                rounded="rounded-[11px]"
                :letter-size="48"
                class="size-full transition-transform duration-300 group-hover:scale-105"
              />
              <div
                class="pointer-events-none absolute inset-0 bg-gradient-to-t from-black/55 via-transparent to-transparent opacity-0 transition-opacity duration-200 group-hover:opacity-100"
              />
            </RouterLink>

            <button
              type="button"
              class="absolute right-2.5 bottom-2.5 flex size-10 translate-y-2 cursor-pointer items-center justify-center rounded-full bg-accent text-on-accent opacity-0 shadow-lg shadow-accent/35 transition-all duration-200 hover:scale-105 group-hover:translate-y-0 group-hover:opacity-100"
              :aria-label="t('actions.playItem', { name: album.title })"
              @click.stop="playAlbum(album)"
            >
              <AppIcon name="play" :size="16" />
            </button>
          </div>

          <RouterLink
            :to="{
              name: 'Album',
              query: { artist: album.artist, title: album.title },
            }"
            class="mt-2.5 flex min-w-0 flex-col gap-0.5 px-1 pb-0.5"
          >
            <span
              class="truncate text-sm font-semibold text-fg transition-colors group-hover:text-accent"
            >
              {{ album.title }}
            </span>
            <span class="truncate text-xs text-muted">
              {{ album.artist }}
              <template v-if="album.tracks?.length">
                · {{ t('common.tracks', { count: album.tracks.length }) }}
              </template>
            </span>
          </RouterLink>
        </article>
      </div>
    </section>

    <!-- First run -->
    <section
      v-if="library.loaded.value && !library.trackCount.value"
      class="grid gap-4 md:grid-cols-3"
    >
      <div
        v-for="(step, i) in onboarding"
        :key="step.title"
        class="flex flex-col gap-2 rounded-panel border border-dashed border-line-3 p-5"
      >
        <span class="text-display tabular text-sm font-semibold text-accent"
          >0{{ i + 1 }}</span
        >
        <p class="text-[15px] font-semibold">{{ step.title }}</p>
        <p class="text-[13px] text-pretty text-muted">{{ step.body }}</p>
      </div>
    </section>

    <!-- Recently Played: Last 100 Songs Modal -->
    <UiModal
      :open="showAllRecent"
      title="Recently Played"
      :description="
        allRecentTracks.length
          ? `Last ${allRecentTracks.length} songs played · most recent first`
          : 'Your last 100 played songs from your library'
      "
      width="max-w-2xl"
      @close="showAllRecent = false"
    >
      <div
        v-if="loadingAllRecent && !allRecentTracks.length"
        class="py-10 text-center text-sm text-muted"
      >
        Loading listening history…
      </div>
      <div
        v-else-if="!allRecentTracks.length"
        class="py-10 text-center text-sm text-muted"
      >
        No recently played songs recorded yet.
      </div>
      <ul v-else class="flex flex-col divide-y divide-line-2/70">
        <li
          v-for="(entry, idx) in allRecentTracks"
          :key="`${entry.id}-${entry.playedAt || idx}-${idx}`"
          role="button"
          tabindex="0"
          class="group flex cursor-pointer items-center gap-3 rounded-[10px] px-2 py-2.5 transition-colors hover:bg-surface-2/75"
          @click="playJumpItem(entry)"
          @keydown.enter.prevent="playJumpItem(entry)"
        >
          <span class="w-6 shrink-0 text-right text-xs font-semibold text-faint tabular">
            {{ idx + 1 }}
          </span>
          <div class="relative size-11 shrink-0 overflow-hidden rounded-[9px] bg-surface-3 shadow-sm">
            <CoverArt
              :src="entry.cover"
              :covers="entry.covers"
              :fallback="entry.fallback"
              :name="entry.title"
              :icon="jumpIcon(entry.type)"
              rounded="rounded-[9px]"
              :letter-size="16"
              :icon-size="18"
              class="size-11"
            />
            <span
              class="absolute inset-0 flex items-center justify-center bg-black/50 text-white opacity-0 transition-opacity duration-150 group-hover:opacity-100"
            >
              <AppIcon
                :name="isJumpItemPlaying(entry) ? 'pause' : 'play'"
                :size="15"
              />
            </span>
          </div>
          <div class="flex min-w-0 flex-1 flex-col">
            <span
              class="truncate text-sm font-semibold transition-colors"
              :class="
                isJumpItemPlaying(entry)
                  ? 'text-accent'
                  : 'text-fg group-hover:text-accent'
              "
            >
              {{ entry.title }}
            </span>
            <span class="truncate text-xs text-muted">
              <template v-if="entry.subtitle">{{ entry.subtitle }}</template>
              <template v-if="entry.subtitle && entry.album"> · </template>
              <template v-if="entry.album">{{ entry.album }}</template>
            </span>
          </div>
          <div class="flex shrink-0 items-center gap-2.5 text-xs text-faint tabular">
            <EqBars v-if="isJumpItemPlaying(entry)" :size="12" />
            <span v-else-if="entry.playedAt" class="hidden sm:inline">
              {{ timeAgo(entry.playedAt, locale) }}
            </span>
            <span v-if="entry.duration">
              {{ formatDuration(entry.duration) }}
            </span>
          </div>
        </li>
      </ul>
    </UiModal>
  </div>
</template>

<script setup>
import { computed, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import API from '/src/model/api'
import AppIcon from '/src/components/ui/AppIcon.vue'
import CoverArt from '/src/components/ui/CoverArt.vue'
import EqBars from '/src/components/ui/EqBars.vue'
import SourceBadge from '/src/components/ui/SourceBadge.vue'
import UiButton from '/src/components/ui/UiButton.vue'
import UiModal from '/src/components/ui/UiModal.vue'
import UiProgress from '/src/components/ui/UiProgress.vue'
import UserAvatar from '/src/components/ui/UserAvatar.vue'
import { useRouter } from 'vue-router'
import { blendMemberNames } from '/src/lib/blends'
import { useBlends } from '/src/model/blends'
import { useProgressTracker } from '/src/model/download'
import { formatDuration, timeAgo } from '/src/lib/format'
import { useHistory } from '/src/model/history'
import { useLibrary } from '/src/model/library'
import { usePlayer } from '/src/model/player'
import { usePlaylistActions } from '/src/model/playlistActions'
import { useTrackActions } from '/src/model/trackActions'
import { itemTrackCount, normalizeTrack } from '/src/lib/library'
import { coverURL } from '/src/lib/paths'
import { proxiedArtistPhotoUrl } from '/src/lib/artistPhotoProxy'
import { useI18n } from '/src/i18n'

const { t, locale } = useI18n()
const router = useRouter()
const blends = useBlends()
const library = useLibrary()
const history = useHistory()
const player = usePlayer()
const tracker = useProgressTracker()
const actions = useTrackActions()
const playlistActions = usePlaylistActions()

async function playHomeBlend(blend) {
  const plName = blend?.playlist_name || blend?.name
  if (!plName) return
  const existing = library.findPlaylist(plName)
  if (existing) {
    await playlistActions.play(existing)
    return
  }
  await library.loadPlaylistTracks(plName)
  const loaded = library.findPlaylist(plName)
  if (loaded) await playlistActions.play(loaded)
}

const queueItems = computed(() => {
  tracker.queueVersion.value
  return tracker.downloadQueue.value
})
const activeItems = computed(() =>
  queueItems.value.filter((item) => item.state === 'active').slice(0, 3)
)
const waiting = computed(
  () => queueItems.value.filter((item) => item.state === 'queued').length
)
const pending = computed(() => activeItems.value.length + waiting.value)
const showActiveDownloads = ref(false)
const lastActiveSnapshot = ref([])
let hideDownloadsTimer = null

watch(
  [pending, activeItems],
  ([count, active]) => {
    if (active.length) lastActiveSnapshot.value = active
    if (count > 0) {
      if (hideDownloadsTimer) {
        clearTimeout(hideDownloadsTimer)
        hideDownloadsTimer = null
      }
      showActiveDownloads.value = true
    } else if (showActiveDownloads.value) {
      if (hideDownloadsTimer) clearTimeout(hideDownloadsTimer)
      hideDownloadsTimer = setTimeout(() => {
        showActiveDownloads.value = false
        lastActiveSnapshot.value = []
        hideDownloadsTimer = null
      }, 650)
    }
  },
  { immediate: true }
)

onBeforeUnmount(() => {
  if (hideDownloadsTimer) clearTimeout(hideDownloadsTimer)
})

const displayActiveItems = computed(() =>
  activeItems.value.length ? activeItems.value : lastActiveSnapshot.value
)

const recentAlbums = computed(() =>
  [...library.albums.value].sort((a, b) => b.added - a.added).slice(0, 12)
)
const recentPlaylists = computed(() =>
  [...library.playlists.value]
    .filter((playlist) => itemTrackCount(playlist))
    .sort((a, b) => b.added - a.added)
    .slice(0, 6)
)

function normalizeCover(url) {
  if (!url) return ''
  const str = String(url).trim()
  if (!str) return ''
  if (
    str.startsWith('/') ||
    str.startsWith('http://') ||
    str.startsWith('https://') ||
    str.startsWith('data:')
  ) {
    return str
  }
  return coverURL(str)
}

function resolveJumpBackInEntry(entry) {
  if (!entry?.type || !entry?.title) return null

  if (entry.type === 'album') {
    const artistName = String(entry.subtitle || entry.artist || '')
    const albumTitle = String(entry.title || '')
    const live =
      library.findAlbum(artistName, albumTitle) ||
      library.findAlbum(albumTitle, artistName) ||
      library.albums.value.find(
        (a) =>
          a.title?.toLowerCase() === albumTitle.toLowerCase() &&
          (!artistName || a.artist?.toLowerCase() === artistName.toLowerCase())
      ) ||
      library.albums.value.find(
        (a) => a.title?.toLowerCase() === albumTitle.toLowerCase()
      )
    const liveTracks = live?.tracks || []
    const trackWithCover =
      liveTracks.find((t) => t.hasCover && t.cover) ||
      liveTracks.find((t) => t.cover)
    const trackCover =
      trackWithCover?.cover ||
      (trackWithCover?.file ? coverURL(trackWithCover.file) : '')
    const allTrackCovers = liveTracks
      .map((t) => t.cover || (t.file ? coverURL(t.file) : ''))
      .filter(Boolean)
    const rawCover = normalizeCover(entry.cover)
    const artistPhoto = artistName ? proxiedArtistPhotoUrl(artistName) : ''
    const liveCover = normalizeCover(live?.cover)
    const primaryCover =
      liveCover || trackCover || rawCover || artistPhoto || ''
    const fallback = [
      liveCover,
      trackCover,
      ...allTrackCovers,
      rawCover,
      artistPhoto,
    ].filter((url, idx, arr) => url && arr.indexOf(url) === idx)
    return {
      ...entry,
      title: live?.title || entry.title,
      subtitle: live?.artist || entry.subtitle,
      cover: primaryCover,
      covers: live?.covers?.length ? live.covers : allTrackCovers.slice(0, 4),
      fallback,
      route: live
        ? { name: 'Album', query: { artist: live.artist, title: live.title } }
        : entry.route,
    }
  }

  if (entry.type === 'artist') {
    const artistName = String(entry.title || '')
    const live =
      library.findArtist(artistName) ||
      library.artists.value.find(
        (a) => a.name?.toLowerCase() === artistName.toLowerCase()
      )
    const artistPhoto = proxiedArtistPhotoUrl(artistName)
    const liveTracks = live?.tracks || []
    const trackWithCover =
      liveTracks.find((t) => t.hasCover && t.cover) ||
      liveTracks.find((t) => t.cover)
    const trackCover =
      trackWithCover?.cover ||
      (trackWithCover?.file ? coverURL(trackWithCover.file) : '')
    const rawCover = normalizeCover(entry.cover)
    const liveCover = normalizeCover(live?.cover)
    const primaryCover =
      artistPhoto || liveCover || rawCover || trackCover || ''
    const fallback = [
      artistPhoto,
      liveCover,
      trackCover,
      rawCover,
    ].filter((url, idx, arr) => url && arr.indexOf(url) === idx)
    return {
      ...entry,
      title: live?.name || entry.title,
      cover: primaryCover,
      fallback,
      route: { name: 'Artist', query: { name: live?.name || entry.title } },
    }
  }

  if (entry.type === 'playlist') {
    const name = String(
      entry.route?.query?.name || entry.title || entry.playlistName || ''
    )
    const live = library.findPlaylist(name)
    const liveTracks = live?.tracks || []
    const trackCovers = liveTracks
      .map((t) => t.cover || (t.file ? coverURL(t.file) : ''))
      .filter(Boolean)
    const playlistCovers = (
      live?.covers?.length ? live.covers : trackCovers
    ).filter(Boolean)
    const liveCover = normalizeCover(live?.cover)
    const rawCover = normalizeCover(entry.cover)
    const primaryCover =
      liveCover || playlistCovers[0] || rawCover || ''
    const fallback = [
      liveCover,
      ...playlistCovers,
      rawCover,
    ].filter((url, idx, arr) => url && arr.indexOf(url) === idx)
    return {
      ...entry,
      title: live?.title || entry.title,
      cover: primaryCover,
      covers: playlistCovers,
      fallback,
      route: live
        ? { name: 'Playlist', query: { name: live.name } }
        : entry.route,
    }
  }

  const artistName = String(entry.subtitle || entry.artist || '')
  const trackTitle = String(entry.title || '')
  const liveTrack = library.findTrack(artistName, trackTitle)
  const liveTrackCover =
    liveTrack?.cover || (liveTrack?.file ? coverURL(liveTrack.file) : '')
  const rawCover = normalizeCover(entry.cover)
  const artistPhoto = artistName ? proxiedArtistPhotoUrl(artistName) : ''
  const primaryCover = liveTrackCover || rawCover || artistPhoto || ''
  const fallback = [liveTrackCover, rawCover, artistPhoto].filter(
    (url, idx, arr) => url && arr.indexOf(url) === idx
  )
  return {
    ...entry,
    title: liveTrack?.title || entry.title,
    subtitle: liveTrack?.artist || entry.subtitle,
    cover: primaryCover,
    fallback,
    route: liveTrack?.album
      ? {
          name: 'Album',
          query: { artist: liveTrack.artist, title: liveTrack.album },
        }
      : entry.route,
  }
}

const jumpBackIn = computed(() =>
  history.recent.value
    .map(resolveJumpBackInEntry)
    .filter(Boolean)
    .slice(0, 6)
)

function resolveRecentTrackItem(entry) {
  const file = String(entry?.file || '').trim()
  if (!file || entry?.stream || entry?.isStream) return null

  const liveTrack =
    library.tracksByFile.value.get(file) ||
    (entry.title ? library.findTrack(entry.artist, entry.title) : null) ||
    null
  if (library.tracksComplete.value && !liveTrack) return null

  const src = liveTrack || entry
  const title = String(src.title || src.name || '').trim()
  if (!title) return null

  const artist = String(src.artist || '').trim() || t('common.unknownArtist')
  const album = String(src.album || '').trim()
  const albumArtist = String(src.albumArtist || '').trim() || artist
  const cover =
    liveTrack?.cover ||
    coverURL(file) ||
    normalizeCover(entry.cover) ||
    (artist ? proxiedArtistPhotoUrl(artist) : '')
  const fallback = [
    liveTrack?.cover,
    coverURL(file),
    normalizeCover(entry.cover),
    artist ? proxiedArtistPhotoUrl(artist) : '',
  ].filter((url, idx, arr) => url && arr.indexOf(url) === idx)

  const checkIndex = library.albumsComplete.value || library.tracksComplete.value
  const albumExists = Boolean(
    album && (!checkIndex || library.findAlbum(albumArtist, album))
  )
  const artistExists = Boolean(
    src.artist && (!library.artistsComplete.value || library.findArtist(src.artist))
  )

  return {
    id: `track:${file}`,
    type: 'track',
    title,
    subtitle: artist,
    album,
    kindLabel: album || t('home.kind.track'),
    cover,
    covers: [],
    fallback,
    duration: Number(src.duration || 0),
    playedAt: entry.playedAt || entry.at || 0,
    file,
    track: liveTrack || normalizeTrack(src),
    route: albumExists
      ? { name: 'Album', query: { artist: albumArtist, title: album } }
      : artistExists
        ? { name: 'Artist', query: { name: src.artist } }
        : null,
  }
}

function isLibraryContext(entry) {
  if (!entry?.type || !entry?.title) return false
  if (entry.type === 'album') {
    const artistName = String(entry.subtitle || entry.artist || '')
    return Boolean(
      library.findAlbum(artistName, entry.title) ||
        library.albums.value.find(
          (a) => a.title?.toLowerCase() === entry.title.toLowerCase()
        )
    )
  }
  if (entry.type === 'artist') {
    return Boolean(library.findArtist(entry.title))
  }
  if (entry.type === 'playlist') {
    const name = String(entry.route?.query?.name || entry.title || '')
    return Boolean(library.findPlaylist(name))
  }
  return Boolean(library.findTrack(entry.subtitle, entry.title))
}

const jumpItems = computed(() => {
  const list = []
  const seen = new Set()

  const cur = player.currentTrack.value
  if (cur && !cur.isPodcast && !cur.podcast && !cur.stream && !cur.isStream) {
    const resolved = resolveRecentTrackItem({
      file: cur.file || '',
      title: cur.title || cur.name || '',
      artist: cur.artist || '',
      album: cur.album || '',
      albumArtist: cur.albumArtist || '',
      cover: cur.cover || '',
      duration: cur.duration || 0,
    })
    if (resolved) {
      seen.add(resolved.file)
      list.push(resolved)
    }
  }

  for (const tEntry of history.recentTracks.value) {
    const resolved = resolveRecentTrackItem(tEntry)
    if (!resolved) continue
    if (seen.has(resolved.file)) continue
    seen.add(resolved.file)
    list.push(resolved)
    if (list.length >= 15) break
  }

  if (list.length < 5) {
    for (const ctxEntry of jumpBackIn.value) {
      if (!isLibraryContext(ctxEntry)) continue
      const dedup = `${ctxEntry.type}:${ctxEntry.title.toLowerCase()}`
      if (seen.has(dedup)) continue
      seen.add(dedup)
      list.push({
        ...ctxEntry,
        kindLabel: t(`home.kind.${ctxEntry.type}`),
      })
      if (list.length >= 5) break
    }
  }
  return list
})

const jumpSpotlight = computed(() => jumpItems.value[0] || null)
const jumpRail = computed(() => jumpItems.value.slice(1, 5))
const mobileRecentItems = computed(() => jumpItems.value.slice(0, 15))
const mobileRecentRailRef = ref(null)

watch(
  () => mobileRecentItems.value[0]?.id,
  () => {
    mobileRecentRailRef.value?.scrollTo({ left: 0, behavior: 'smooth' })
  }
)

const showAllRecent = ref(false)
const loadingAllRecent = ref(false)
const serverRecentPlays = ref([])

async function openAllRecent() {
  showAllRecent.value = true
  loadingAllRecent.value = true
  try {
    const res = await API.getMyStats(0)
    const plays = res.data?.lifetime?.recent_plays || res.data?.recent_plays || []
    serverRecentPlays.value = Array.isArray(plays) ? plays : []
  } catch {
    // Keep local history when offline or unavailable.
  } finally {
    loadingAllRecent.value = false
  }
}

const allRecentTracks = computed(() => {
  const list = []
  const pushResolved = (raw) => {
    const resolved = resolveRecentTrackItem(raw)
    if (!resolved) return
    const prev = list[list.length - 1]
    if (prev && prev.file === resolved.file && prev.playedAt === resolved.playedAt) {
      return
    }
    list.push(resolved)
  }

  for (const tEntry of history.recentTracks.value) {
    pushResolved(tEntry)
    if (list.length >= 100) return list
  }

  // Fill with server-recorded plays if local browser history has fewer than 100
  const localKeys = new Set(
    list.map((it) => `${it.file}|${Math.floor(Number(it.playedAt || 0) / 60000)}`)
  )
  for (const rp of serverRecentPlays.value) {
    if (list.length >= 100) break
    const ts = rp.at ? Date.parse(rp.at) || 0 : 0
    const resolved = resolveRecentTrackItem({
      file: rp.file || '',
      title: rp.title || '',
      artist: rp.artist || '',
      album: rp.album || '',
      duration: rp.duration || 0,
      playedAt: ts,
    })
    if (!resolved) continue
    const key = `${resolved.file}|${Math.floor(ts / 60000)}`
    if (localKeys.has(key)) continue
    localKeys.add(key)
    list.push(resolved)
  }

  return list.slice(0, 100)
})

function jumpIcon(type) {
  if (type === 'artist') return 'user'
  if (type === 'playlist') return 'playlist'
  if (type === 'track') return 'music'
  return 'disc'
}

function isCurrentSpotlight(entry) {
  if (!entry) return false
  const cur = player.currentTrack.value
  if (entry.type === 'track' && cur) {
    return Boolean(
      (entry.file && cur.file === entry.file) ||
        (cur.title === entry.title && cur.artist === entry.subtitle)
    )
  }
  const ctx = player.context.value
  return Boolean(ctx?.type === entry.type && ctx?.title === entry.title)
}

function isJumpItemPlaying(entry) {
  return player.isPlaying.value && isCurrentSpotlight(entry)
}

async function playJumpItem(entry) {
  if (!entry) return
  if (isCurrentSpotlight(entry)) {
    player.toggle()
    return
  }
  if (entry.type === 'track') {
    const target =
      entry.track ||
      (entry.file && library.tracksByFile.value.get(entry.file)) ||
      (entry.file ? normalizeTrack(entry.file) : null)
    if (target) {
      actions.play([target], 0, {
        type: 'album',
        title: target.album || target.title,
        subtitle: target.artist,
        cover: target.cover || entry.cover,
        route: entry.route,
      })
      return
    }
  }
  if (entry.type === 'album') {
    const live = library.findAlbum(entry.subtitle, entry.title)
    if (live) {
      await playAlbum(live)
      return
    }
  }
  if (entry.type === 'playlist') {
    const name = String(entry.route?.query?.name || entry.title || '')
    const live = library.findPlaylist(name)
    if (live) {
      playlistActions.play(live)
      return
    }
  }
  if (entry.route) router.push(entry.route)
}

function playlistBackdrop(playlist) {
  return (
    normalizeCover(playlist?.cover) ||
    normalizeCover(playlist?.covers?.[0]) ||
    ''
  )
}

async function playAlbum(album) {
  await library.loadArtistTracks(album.artist)
  const live = library.findAlbum(album.artist, album.title) || album
  if (!live.tracks.length) return
  actions.play(live.tracks, 0, {
    type: 'album',
    title: live.title,
    subtitle: live.artist,
    cover: live.cover,
    route: {
      name: 'Album',
      query: { artist: live.artist, title: live.title },
    },
  })
}

const onboarding = computed(() => [
  { title: t('home.step1Title'), body: t('home.step1Body') },
  { title: t('home.step2Title'), body: t('home.step2Body') },
  { title: t('home.step3Title'), body: t('home.step3Body') },
])

const suggestedMix = ref(null)

const topArtists = computed(() => {
  if (!suggestedMix.value?.tracks?.length) return []
  const counts = new Map()
  for (const track of suggestedMix.value.tracks) {
    const artist = String(track.artist || '').trim()
    if (!artist) continue
    counts.set(artist, (counts.get(artist) || 0) + 1)
  }
  return [...counts.entries()]
    .sort((a, b) => b[1] - a[1])
    .map(([artist]) => artist)
})

const mixSubtitle = computed(() => {
  if (!suggestedMix.value?.tracks?.length) return ''
  const artists = topArtists.value
  if (!artists.length) {
    return `Your personalized mix from your library`
  }
  if (artists.length === 1) {
    return `Your personalized mix including ${artists[0]}...`
  }
  if (artists.length === 2) {
    return `Your personalized mix including ${artists[0]} and ${artists[1]}...`
  }
  return `Your personalized mix including ${artists[0]}, ${artists[1]}, and ${artists[2]}...`
})

function getArtistFallbackCover(artist) {
  if (!suggestedMix.value?.tracks?.length) return ''
  const track = suggestedMix.value.tracks.find(
    (t) => String(t.artist || '').trim().toLowerCase() === artist.toLowerCase()
  )
  if (!track) return ''
  return (
    track.cover ||
    track.cover_url ||
    (track.has_cover && track.file
      ? `/cover?file=${encodeURIComponent(track.file)}`
      : '')
  )
}

function onOrbImageError(event, fallback) {
  if (fallback && event.target.src !== fallback) {
    event.target.src = fallback
  }
}

const orbs = computed(() => {
  const artists = topArtists.value
  if (!artists.length) return []

  const list = artists.slice(0, 5).map((artist) => ({
    artist,
    photo: proxiedArtistPhotoUrl(artist),
    fallbackCover: getArtistFallbackCover(artist),
  }))

  if (list.length === 1) {
    return [
      {
        ...list[0],
        sizeClass: 'size-28 sm:size-36 md:size-40',
        zIndex: 'z-30',
      },
    ]
  }
  if (list.length === 2) {
    return [
      {
        ...list[0],
        sizeClass: 'size-26 sm:size-32 md:size-36',
        zIndex: 'z-30',
      },
      {
        ...list[1],
        sizeClass: 'size-20 sm:size-24 md:size-28',
        zIndex: 'z-20',
      },
    ]
  }
  if (list.length === 3) {
    return [
      {
        ...list[1],
        sizeClass: 'size-20 sm:size-24 md:size-28',
        zIndex: 'z-20',
      },
      {
        ...list[0],
        sizeClass: 'size-28 sm:size-36 md:size-40',
        zIndex: 'z-30',
      },
      {
        ...list[2],
        sizeClass: 'size-20 sm:size-24 md:size-28',
        zIndex: 'z-20',
      },
    ]
  }
  if (list.length === 4) {
    return [
      {
        ...list[2],
        sizeClass: 'size-16 sm:size-20 md:size-22',
        zIndex: 'z-10',
      },
      {
        ...list[0],
        sizeClass: 'size-28 sm:size-36 md:size-40',
        zIndex: 'z-30',
      },
      {
        ...list[1],
        sizeClass: 'size-22 sm:size-26 md:size-28',
        zIndex: 'z-20',
      },
      {
        ...list[3],
        sizeClass: 'size-16 sm:size-20 md:size-22',
        zIndex: 'z-10',
      },
    ]
  }
  // 5 artists: layout order [2, 1, 0, 3, 4] with #0 at center
  return [
    {
      ...list[2],
      sizeClass: 'size-16 sm:size-20 md:size-22',
      zIndex: 'z-10',
    },
    {
      ...list[1],
      sizeClass: 'size-22 sm:size-26 md:size-28',
      zIndex: 'z-20',
    },
    {
      ...list[0],
      sizeClass: 'size-28 sm:size-36 md:size-40',
      zIndex: 'z-30',
    },
    {
      ...list[3],
      sizeClass: 'size-22 sm:size-26 md:size-28',
      zIndex: 'z-20',
    },
    {
      ...list[4],
      sizeClass: 'size-16 sm:size-20 md:size-22',
      zIndex: 'z-10',
    },
  ]
})

async function loadSuggestedMix() {
  try {
    const res = await API.getSuggestedMix()
    suggestedMix.value = res.data
  } catch {
    suggestedMix.value = null
  }
}

function playSuggestedMix(preferredArtist = '') {
  if (!suggestedMix.value?.tracks?.length) return
  const tracks = suggestedMix.value.tracks.map(normalizeTrack)
  const target =
    typeof preferredArtist === 'string' && preferredArtist.trim()
      ? preferredArtist.trim().toLowerCase()
      : ''
  const startIdx = target
    ? Math.max(
        0,
        tracks.findIndex(
          (tr) => String(tr.artist || '').trim().toLowerCase() === target
        )
      )
    : 0
  actions.play(tracks, startIdx, {
    type: 'playlist',
    title: 'Daily Mix',
    subtitle: suggestedMix.value.date,
    cover:
      orbs.value[0]?.fallbackCover ||
      orbs.value[0]?.photo ||
      suggestedMix.value.covers?.[0],
  })
}

onMounted(loadSuggestedMix)
</script>
