<template>
  <div class="flex min-w-0 flex-col gap-6">
    <!-- Top Header & Scope Controls -->
    <div class="flex flex-wrap items-center justify-between gap-4">
      <div class="flex items-center gap-3">
        <span
          class="flex size-10 items-center justify-center rounded-[12px] bg-accent/12 text-accent"
        >
          <AppIcon name="trending" :size="20" />
        </span>
        <div>
          <h2 class="text-display text-xl font-bold tracking-tight text-fg">
            {{ t('nav.stats') }}
          </h2>
          <p class="text-xs text-muted">
            <template v-if="mode === 'rolling'">Last 30 days of listening</template>
            <template v-else-if="stats.first_play_at">
              All-time history since {{ formatDateShort(stats.first_play_at) }}
            </template>
            <template v-else>All-time listening history</template>
          </p>
        </div>
      </div>

      <div class="flex flex-wrap items-center gap-2">
        <UiSegmented
          v-model="mode"
          show-labels
          :options="[
            { value: 'rolling', label: 'Last 30 Days' },
            { value: 'lifetime', label: 'Lifetime' },
          ]"
        />
        <UiButton
          variant="ghost"
          size="sm"
          icon="refresh"
          :loading="refreshing"
          @click="fetchStats(true)"
        >
          {{ t('common.refresh') }}
        </UiButton>
      </div>
    </div>

    <!-- Loading Skeleton -->
    <div
      v-if="loading && !rawResponse"
      class="grid gap-4 sm:grid-cols-2 lg:grid-cols-4"
    >
      <UiSkeleton v-for="n in 4" :key="n" class="h-28 !rounded-panel" />
      <UiSkeleton class="h-44 !rounded-panel sm:col-span-2 lg:col-span-4" />
    </div>

    <!-- Empty State -->
    <div
      v-else-if="
        !lifetimeStats ||
        (lifetimeStats.total_plays === 0 && rollingStats?.total_plays === 0)
      "
      class="flex flex-col items-center justify-center gap-3 rounded-panel border border-line-2 bg-surface p-12 text-center"
    >
      <span
        class="flex size-14 items-center justify-center rounded-full bg-accent/12 text-accent"
      >
        <AppIcon name="music" :size="28" />
      </span>
      <h3 class="text-display text-base font-bold text-fg">
        No listening stats yet
      </h3>
      <p class="max-w-sm text-xs text-muted">
        Play songs from your library and your listening time, top artists,
        tracks, albums, and streaks will appear here.
      </p>
    </div>

    <!-- Empty Rolling Window Notice -->
    <div
      v-else-if="stats.total_plays === 0"
      class="flex flex-col items-center justify-center gap-3 rounded-panel border border-line-2 bg-surface p-10 text-center"
    >
      <p class="text-sm font-semibold text-fg">
        No plays recorded in the last 30 days
      </p>
      <p class="text-xs text-muted">
        You have {{ lifetimeStats.total_plays }} lifetime plays on record.
      </p>
      <UiButton variant="primary" size="sm" @click="mode = 'lifetime'">
        View Lifetime Stats
      </UiButton>
    </div>

    <!-- Stats Dashboard -->
    <template v-else>
      <!-- Hero KPI Strip -->
      <div class="grid gap-3.5 sm:grid-cols-2 xl:grid-cols-4">
        <div
          class="relative overflow-hidden rounded-panel border border-line-2 bg-surface p-5 shadow-sm"
        >
          <div
            class="pointer-events-none absolute -top-10 -right-10 size-28 rounded-full bg-accent/12 blur-2xl"
            aria-hidden="true"
          />
          <div class="relative flex items-center justify-between gap-2">
            <span class="text-xs font-medium text-muted">Time listened</span>
            <span
              class="flex size-7 items-center justify-center rounded-[8px] bg-accent/12 text-accent"
            >
              <AppIcon name="clock" :size="14" />
            </span>
          </div>
          <div
            class="relative mt-2 text-display text-3xl font-extrabold tracking-tight text-accent tabular"
          >
            {{ formatTime(stats.total_duration) }}
          </div>
          <div class="relative mt-1 text-[11px] text-faint tabular">
            {{ formatTime(stats.avg_daily_duration) }} avg / active day
          </div>
        </div>

        <div
          class="flex flex-col justify-between rounded-panel border border-line-2 bg-surface p-5 shadow-sm"
        >
          <div class="flex items-center justify-between gap-2">
            <span class="text-xs font-medium text-muted">Total plays</span>
            <span
              class="flex size-7 items-center justify-center rounded-[8px] bg-accent/12 text-accent"
            >
              <AppIcon name="music" :size="14" />
            </span>
          </div>
          <div
            class="mt-2 text-display text-3xl font-extrabold tracking-tight text-fg tabular"
          >
            {{ stats.total_plays }}
          </div>
          <div class="mt-1 text-[11px] text-faint tabular">
            {{ stats.active_days || 0 }} active
            {{ stats.active_days === 1 ? 'day' : 'days' }} ·
            {{ stats.avg_daily_plays || 0 }}/day
          </div>
        </div>

        <div
          class="flex flex-col justify-between rounded-panel border border-line-2 bg-surface p-5 shadow-sm"
        >
          <div class="flex items-center justify-between gap-2">
            <span class="text-xs font-medium text-muted">Listening streak</span>
            <span
              class="flex size-7 items-center justify-center rounded-[8px] bg-accent/12 text-accent"
            >
              <AppIcon name="zap" :size="14" />
            </span>
          </div>
          <div class="mt-2 flex items-baseline gap-1.5">
            <span
              class="text-display text-3xl font-extrabold tracking-tight text-fg tabular"
            >
              {{ stats.current_streak || 0 }}d
            </span>
            <span class="text-xs text-muted">current</span>
          </div>
          <div class="mt-1 text-[11px] text-faint tabular">
            Best streak: {{ stats.longest_streak || 0 }}
            {{ stats.longest_streak === 1 ? 'day' : 'days' }}
          </div>
        </div>

        <div
          class="flex flex-col justify-between rounded-panel border border-line-2 bg-surface p-5 shadow-sm"
        >
          <div class="flex items-center justify-between gap-2">
            <span class="text-xs font-medium text-muted">Library explored</span>
            <span
              class="flex size-7 items-center justify-center rounded-[8px] bg-accent/12 text-accent"
            >
              <AppIcon name="disc" :size="14" />
            </span>
          </div>
          <div class="mt-2 flex items-baseline gap-1.5">
            <span
              class="text-display text-3xl font-extrabold tracking-tight text-fg tabular"
            >
              {{ stats.unique_artists || 0 }}
            </span>
            <span class="text-xs text-muted">artists</span>
          </div>
          <div class="mt-1 text-[11px] text-faint tabular">
            {{ stats.unique_tracks || 0 }} songs ·
            {{ stats.library_coverage?.tracks_pct || 0 }}% of library
          </div>
        </div>
      </div>

      <!-- Visual Spotlight Trio: #1 Artist, #1 Track, Top Genre & Rhythm -->
      <div class="grid gap-4 md:grid-cols-3">
        <!-- #1 Artist -->
        <div
          v-if="topArtist"
          class="relative flex items-center gap-4 overflow-hidden rounded-panel border border-line-2 bg-surface p-4 shadow-sm"
        >
          <div
            class="pointer-events-none absolute -top-12 -right-12 size-36 rounded-full bg-accent/10 blur-2xl"
            aria-hidden="true"
          />
          <div
            class="relative size-16 shrink-0 overflow-hidden rounded-full bg-surface-3 ring-2 ring-accent/25 shadow-md"
          >
            <CoverArt
              :src="proxiedArtistPhotoUrl(topArtist.artist)"
              :name="topArtist.artist"
              icon="user"
              rounded="rounded-full"
              :letter-size="22"
              :icon-size="24"
              class="size-16"
            />
          </div>
          <div class="relative flex min-w-0 flex-1 flex-col gap-0.5">
            <span
              class="text-[10px] font-bold tracking-wider text-accent uppercase"
            >
              #1 Top Artist
            </span>
            <span class="truncate text-display text-base font-bold text-fg">
              {{ topArtist.artist }}
            </span>
            <span class="truncate text-xs text-muted tabular">
              {{ topArtist.plays }} plays
              <template v-if="topArtist.duration">
                · {{ formatTime(topArtist.duration) }}
              </template>
            </span>
          </div>
        </div>

        <!-- #1 Track -->
        <div
          v-if="topTrack"
          role="button"
          tabindex="0"
          class="group relative flex cursor-pointer items-center gap-4 overflow-hidden rounded-panel border border-line-2 bg-surface p-4 shadow-sm transition-colors hover:border-accent/40"
          @click="playStatTrack(topTrack)"
          @keydown.enter.prevent="playStatTrack(topTrack)"
        >
          <div
            class="relative size-16 shrink-0 overflow-hidden rounded-[12px] bg-surface-3 shadow-md"
          >
            <CoverArt
              :src="trackCover(topTrack)"
              :name="topTrack.title || topTrack.track"
              icon="music"
              rounded="rounded-[12px]"
              :letter-size="22"
              :icon-size="24"
              class="size-16"
            />
            <span
              class="absolute inset-0 flex items-center justify-center bg-black/45 text-white opacity-0 transition-opacity group-hover:opacity-100"
            >
              <AppIcon name="play" :size="18" />
            </span>
          </div>
          <div class="flex min-w-0 flex-1 flex-col gap-0.5">
            <span
              class="text-[10px] font-bold tracking-wider text-accent uppercase"
            >
              #1 Top Track
            </span>
            <span
              class="truncate text-display text-base font-bold text-fg transition-colors group-hover:text-accent"
            >
              {{ topTrack.title || topTrack.track }}
            </span>
            <span class="truncate text-xs text-muted tabular">
              {{ topTrack.artist || 'Unknown artist' }} · {{ topTrack.plays }}
              plays
            </span>
          </div>
        </div>

        <!-- Top Genre & Peak Listening Window -->
        <div
          class="flex flex-col justify-center gap-1.5 rounded-panel border border-line-2 bg-surface p-4 shadow-sm"
        >
          <span
            class="text-[10px] font-bold tracking-wider text-accent uppercase"
          >
            Listening Signature
          </span>
          <div class="truncate text-display text-base font-bold text-fg">
            {{ stats.peak_hour?.persona || topGenre?.genre || 'Music Lover' }}
          </div>
          <div class="flex flex-wrap items-center gap-x-2 gap-y-1 text-xs text-muted">
            <span v-if="topGenre" class="font-medium text-fg">
              {{ topGenre.genre }} ({{ topGenre.percentage }}%)
            </span>
            <span v-if="topGenre && stats.peak_hour">·</span>
            <span v-if="stats.peak_hour" class="tabular">
              Peak {{ stats.peak_hour.label }}
            </span>
          </div>
        </div>
      </div>

      <!-- Charts Row (Interactive header readouts — zero clipped tooltips) -->
      <div class="grid gap-5 lg:grid-cols-2">
        <!-- Activity Over Time -->
        <div
          class="flex flex-col gap-4 rounded-panel border border-line-2 bg-surface p-5 shadow-sm"
        >
          <div class="flex flex-wrap items-center justify-between gap-2">
            <div>
              <h3 class="text-sm font-bold text-fg">Activity over time</h3>
              <p class="text-[11px] text-muted">
                {{
                  mode === 'rolling'
                    ? 'Daily plays across the last 30 days'
                    : 'Plays per active day'
                }}
              </p>
            </div>
            <span
              class="rounded-full bg-surface-2 px-2.5 py-1 text-[11px] font-semibold text-fg tabular"
            >
              <template v-if="hoveredDay">
                {{ hoveredDay.day }} · {{ hoveredDay.plays }}
                {{ hoveredDay.plays === 1 ? 'play' : 'plays' }}
                <template v-if="hoveredDay.duration">
                  · {{ formatTime(hoveredDay.duration) }}
                </template>
              </template>
              <template v-else-if="stats.peak_day">
                Peak: {{ stats.peak_day.day }} ({{ stats.peak_day.plays }})
              </template>
              <template v-else>—</template>
            </span>
          </div>

          <div
            v-if="!dailySeries.length"
            class="py-8 text-center text-xs text-muted"
          >
            No daily activity yet
          </div>
          <div v-else class="flex flex-col gap-2">
            <div
              class="flex h-36 items-end gap-1 pt-2"
              @mouseleave="hoveredDay = null"
            >
              <button
                v-for="d in dailySeries.slice(-30)"
                :key="d.day"
                type="button"
                class="group flex h-full min-w-[6px] flex-1 cursor-pointer flex-col items-center justify-end focus:outline-none"
                :aria-label="`${d.day}: ${d.plays} plays`"
                @mouseenter="hoveredDay = d"
                @focus="hoveredDay = d"
              >
                <div
                  class="w-full rounded-t-[4px] transition-all duration-200"
                  :class="
                    hoveredDay?.day === d.day
                      ? 'bg-accent'
                      : d.plays > 0
                        ? 'bg-accent/70 group-hover:bg-accent'
                        : 'bg-surface-2'
                  "
                  :style="{
                    height:
                      d.plays > 0
                        ? `${Math.max(10, Math.min(100, (d.plays / maxDailyPlays) * 100))}%`
                        : '4px',
                  }"
                />
              </button>
            </div>
            <div class="flex justify-between text-[10px] text-faint tabular">
              <span>{{ dailySeries.slice(-30)[0]?.day }}</span>
              <span>{{
                dailySeries.slice(-30)[dailySeries.slice(-30).length - 1]?.day
              }}</span>
            </div>
          </div>
        </div>

        <!-- Listening Rhythm (Weekday / 24h Toggle) -->
        <div
          class="flex flex-col gap-4 rounded-panel border border-line-2 bg-surface p-5 shadow-sm"
        >
          <div class="flex flex-wrap items-center justify-between gap-2">
            <div>
              <h3 class="text-sm font-bold text-fg">Listening rhythm</h3>
              <p class="text-[11px] text-muted">
                <template v-if="hoveredRhythm">{{ hoveredRhythm }}</template>
                <template v-else-if="rhythmTab === 'weekday'">
                  Plays by day of the week
                </template>
                <template v-else>Plays by hour of the day</template>
              </p>
            </div>
            <div
              class="inline-flex rounded-full border border-line-2 bg-surface-2/60 p-0.5 text-[11px] font-semibold"
            >
              <button
                type="button"
                class="cursor-pointer rounded-full px-2.5 py-0.5 transition-colors"
                :class="
                  rhythmTab === 'weekday'
                    ? 'bg-accent text-on-accent'
                    : 'text-muted hover:text-fg'
                "
                @click="
                  rhythmTab = 'weekday';
                  hoveredRhythm = ''
                "
              >
                Week
              </button>
              <button
                type="button"
                class="cursor-pointer rounded-full px-2.5 py-0.5 transition-colors"
                :class="
                  rhythmTab === 'hour'
                    ? 'bg-accent text-on-accent'
                    : 'text-muted hover:text-fg'
                "
                @click="
                  rhythmTab = 'hour';
                  hoveredRhythm = ''
                "
              >
                24h
              </button>
            </div>
          </div>

          <!-- Weekday bars -->
          <div
            v-if="rhythmTab === 'weekday'"
            class="flex h-36 items-end justify-between gap-2 pt-2"
            @mouseleave="hoveredRhythm = ''"
          >
            <button
              v-for="w in stats.by_weekday"
              :key="w.weekday"
              type="button"
              class="group flex h-full flex-1 cursor-pointer flex-col items-center justify-end gap-1.5 focus:outline-none"
              @mouseenter="
                hoveredRhythm = `${w.weekday} · ${w.plays} plays${w.duration ? ` · ${formatTime(w.duration)}` : ''}`
              "
              @focus="
                hoveredRhythm = `${w.weekday} · ${w.plays} plays${w.duration ? ` · ${formatTime(w.duration)}` : ''}`
              "
            >
              <span class="text-[10px] font-semibold text-muted tabular">
                {{ w.plays }}
              </span>
              <div
                class="w-full max-w-[34px] rounded-t-[6px] transition-all duration-200"
                :class="
                  w.plays > 0
                    ? 'bg-accent/75 group-hover:bg-accent'
                    : 'bg-surface-2'
                "
                :style="{
                  height:
                    w.plays > 0
                      ? `${Math.max(10, Math.min(72, (w.plays / (maxWeekdayPlays || 1)) * 72))}%`
                      : '4px',
                }"
              />
              <span class="text-[11px] font-medium text-muted">
                {{ w.weekday }}
              </span>
            </button>
          </div>

          <!-- 24h bars -->
          <div v-else class="flex flex-col gap-2">
            <div
              class="flex h-32 items-end justify-between gap-1 pt-2"
              @mouseleave="hoveredRhythm = ''"
            >
              <button
                v-for="h in stats.by_hour"
                :key="h.hour"
                type="button"
                class="group flex h-full flex-1 cursor-pointer flex-col items-center justify-end focus:outline-none"
                @mouseenter="
                  hoveredRhythm = `${h.label || `${h.hour}:00`} · ${h.plays} plays${h.duration ? ` · ${formatTime(h.duration)}` : ''}`
                "
                @focus="
                  hoveredRhythm = `${h.label || `${h.hour}:00`} · ${h.plays} plays${h.duration ? ` · ${formatTime(h.duration)}` : ''}`
                "
              >
                <div
                  class="w-full rounded-t-[3px] transition-all duration-200"
                  :class="
                    h.plays > 0
                      ? 'bg-accent/75 group-hover:bg-accent'
                      : 'bg-surface-2'
                  "
                  :style="{
                    height:
                      h.plays > 0
                        ? `${Math.max(10, Math.min(100, (h.plays / (maxHourPlays || 1)) * 100))}%`
                        : '4px',
                  }"
                />
              </button>
            </div>
            <div class="flex justify-between text-[10px] text-faint tabular">
              <span>12 AM</span>
              <span>6 AM</span>
              <span>12 PM</span>
              <span>6 PM</span>
              <span>11 PM</span>
            </div>
          </div>
        </div>
      </div>

      <!-- Ranked Top Lists with Real Artwork -->
      <div class="grid gap-5 lg:grid-cols-2">
        <!-- Top Artists -->
        <SettingGroup title="Top Artists" description="Most played artists in this period">
          <div v-if="!stats.top_artists?.length" class="p-5 text-xs text-muted">
            No artists recorded yet
          </div>
          <ul v-else class="flex flex-col divide-y divide-line-2/80">
            <li
              v-for="(a, idx) in stats.top_artists.slice(0, 8)"
              :key="a.artist"
              class="flex items-center gap-3 px-4 py-3"
            >
              <span
                class="flex size-6 shrink-0 items-center justify-center rounded-full text-[11px] font-bold tabular"
                :class="
                  idx < 3
                    ? 'bg-accent/15 text-accent'
                    : 'text-faint'
                "
              >
                {{ idx + 1 }}
              </span>
              <div
                class="size-10 shrink-0 overflow-hidden rounded-full bg-surface-3 ring-1 ring-line-2"
              >
                <CoverArt
                  :src="proxiedArtistPhotoUrl(a.artist)"
                  :name="a.artist"
                  icon="user"
                  rounded="rounded-full"
                  :letter-size="14"
                  :icon-size="16"
                  class="size-10"
                />
              </div>
              <div class="flex min-w-0 flex-1 flex-col gap-1">
                <div class="flex items-center justify-between gap-2">
                  <span class="truncate text-sm font-semibold text-fg">
                    {{ a.artist }}
                  </span>
                  <span class="shrink-0 text-xs font-semibold text-fg tabular">
                    {{ a.plays }}
                    <span class="font-normal text-muted">
                      plays{{ a.duration ? ` · ${formatTime(a.duration)}` : '' }}
                    </span>
                  </span>
                </div>
                <div class="h-1.5 w-full overflow-hidden rounded-full bg-surface-2">
                  <div
                    class="h-full rounded-full bg-accent/80 transition-all duration-500"
                    :style="{
                      width: `${Math.min(100, Math.max(6, (a.plays / (stats.top_artists[0]?.plays || 1)) * 100))}%`,
                    }"
                  />
                </div>
              </div>
            </li>
          </ul>
        </SettingGroup>

        <!-- Top Tracks -->
        <SettingGroup title="Top Tracks" description="Click any song to play it right away">
          <div v-if="!stats.top_tracks?.length" class="p-5 text-xs text-muted">
            No tracks recorded yet
          </div>
          <ul v-else class="flex flex-col divide-y divide-line-2/80">
            <li
              v-for="(tr, idx) in stats.top_tracks.slice(0, 8)"
              :key="tr.track || `${tr.artist}-${tr.title}-${idx}`"
              role="button"
              tabindex="0"
              class="group flex cursor-pointer items-center gap-3 px-4 py-2.5 transition-colors hover:bg-surface-2/60"
              @click="playStatTrack(tr)"
              @keydown.enter.prevent="playStatTrack(tr)"
            >
              <span
                class="flex size-6 shrink-0 items-center justify-center rounded-full text-[11px] font-bold tabular"
                :class="idx < 3 ? 'bg-accent/15 text-accent' : 'text-faint'"
              >
                {{ idx + 1 }}
              </span>
              <div
                class="relative size-10 shrink-0 overflow-hidden rounded-[8px] bg-surface-3 shadow-sm"
              >
                <CoverArt
                  :src="trackCover(tr)"
                  :name="tr.title || tr.track"
                  icon="music"
                  rounded="rounded-[8px]"
                  :letter-size="14"
                  :icon-size="16"
                  class="size-10"
                />
                <span
                  class="absolute inset-0 flex items-center justify-center bg-black/50 text-white opacity-0 transition-opacity group-hover:opacity-100"
                >
                  <AppIcon name="play" :size="14" />
                </span>
              </div>
              <div class="flex min-w-0 flex-1 flex-col">
                <span
                  class="truncate text-sm font-semibold text-fg transition-colors group-hover:text-accent"
                >
                  {{ tr.title || tr.track }}
                </span>
                <span class="truncate text-xs text-muted">
                  {{ [tr.artist, tr.album].filter(Boolean).join(' · ') || '—' }}
                </span>
              </div>
              <div class="flex shrink-0 flex-col items-end text-xs tabular">
                <span class="font-semibold text-accent">{{ tr.plays }} plays</span>
                <span v-if="tr.duration" class="text-[11px] text-faint">
                  {{ formatTime(tr.duration) }}
                </span>
              </div>
            </li>
          </ul>
        </SettingGroup>

        <!-- Top Albums -->
        <SettingGroup title="Top Albums" description="Most played albums in your library">
          <div v-if="!stats.top_albums?.length" class="p-5 text-xs text-muted">
            No album plays recorded yet
          </div>
          <ul v-else class="flex flex-col divide-y divide-line-2/80">
            <li
              v-for="(alb, idx) in stats.top_albums.slice(0, 8)"
              :key="`${alb.artist}-${alb.album}`"
              class="flex items-center gap-3 px-4 py-2.5"
            >
              <span
                class="flex size-6 shrink-0 items-center justify-center rounded-full text-[11px] font-bold tabular"
                :class="idx < 3 ? 'bg-accent/15 text-accent' : 'text-faint'"
              >
                {{ idx + 1 }}
              </span>
              <div
                class="size-10 shrink-0 overflow-hidden rounded-[8px] bg-surface-3 shadow-sm"
              >
                <CoverArt
                  :src="alb.file ? coverURL(alb.file) : ''"
                  :name="alb.album"
                  icon="disc"
                  rounded="rounded-[8px]"
                  :letter-size="14"
                  :icon-size="16"
                  class="size-10"
                />
              </div>
              <div class="flex min-w-0 flex-1 flex-col">
                <span class="truncate text-sm font-semibold text-fg">
                  {{ alb.album }}
                </span>
                <span v-if="alb.artist" class="truncate text-xs text-muted">
                  {{ alb.artist }}
                </span>
              </div>
              <div class="flex shrink-0 flex-col items-end text-xs tabular">
                <span class="font-semibold text-fg">{{ alb.plays }} plays</span>
                <span v-if="alb.duration" class="text-[11px] text-faint">
                  {{ formatTime(alb.duration) }}
                </span>
              </div>
            </li>
          </ul>
        </SettingGroup>

        <!-- Top Genres -->
        <SettingGroup title="Top Genres" description="Your listening breakdown by genre">
          <div v-if="!stats.top_genres?.length" class="p-5 text-xs text-muted">
            No genre tags available yet
          </div>
          <div v-else class="flex flex-col gap-3.5 p-5">
            <div
              v-for="g in stats.top_genres.slice(0, 8)"
              :key="g.genre"
              class="flex flex-col gap-1.5"
            >
              <div class="flex items-center justify-between gap-2 text-xs">
                <span class="truncate font-semibold text-fg">{{ g.genre }}</span>
                <span class="shrink-0 text-muted tabular">
                  <strong class="font-semibold text-fg">{{ g.percentage }}%</strong>
                  · {{ g.plays }} plays
                  <template v-if="g.duration">
                    · {{ formatTime(g.duration) }}
                  </template>
                </span>
              </div>
              <div class="h-2 w-full overflow-hidden rounded-full bg-surface-2">
                <div
                  class="h-full rounded-full bg-accent transition-all duration-500"
                  :style="{ width: `${Math.min(100, Math.max(5, g.percentage))}%` }"
                />
              </div>
            </div>
          </div>
        </SettingGroup>
      </div>
    </template>

    <!-- Footer Data Management -->
    <SettingGroup
      v-if="lifetimeStats?.total_plays > 0 || rollingStats?.total_plays > 0"
      title="Listening Data"
      description="Songs skipped within 15 seconds do not count toward your stats."
    >
      <div class="flex flex-wrap items-center justify-between gap-4 px-5 py-4">
        <div class="min-w-0">
          <div class="text-sm font-semibold text-fg">
            Clear listening history
          </div>
          <div class="text-xs text-muted">
            Resets your 30-day and lifetime listening stats only. Your library,
            playlists, and liked songs stay untouched.
          </div>
        </div>
        <UiButton
          variant="danger"
          size="sm"
          icon="trash"
          :loading="clearing"
          @click="confirmClearStats"
        >
          Clear Data
        </UiButton>
      </div>
    </SettingGroup>
  </div>
</template>

<script setup>
import { computed, onMounted, ref } from 'vue'
import AppIcon from '../ui/AppIcon.vue'
import CoverArt from '../ui/CoverArt.vue'
import UiButton from '../ui/UiButton.vue'
import UiSegmented from '../ui/UiSegmented.vue'
import UiSkeleton from '../ui/UiSkeleton.vue'
import SettingGroup from './SettingGroup.vue'
import API from '/src/model/api'
import { useLibrary } from '/src/model/library'
import { useTrackActions } from '/src/model/trackActions'
import { useUi } from '/src/model/ui'
import { coverURL } from '/src/lib/paths'
import { proxiedArtistPhotoUrl } from '/src/lib/artistPhotoProxy'
import { useI18n } from '/src/i18n'

const { t } = useI18n()
const ui = useUi()
const library = useLibrary()
const trackActions = useTrackActions()

const mode = ref('rolling')
const rhythmTab = ref('weekday')
const loading = ref(true)
const refreshing = ref(false)
const clearing = ref(false)
const rawResponse = ref(null)
const hoveredDay = ref(null)
const hoveredRhythm = ref('')

const rollingStats = computed(() => {
  if (!rawResponse.value) return { total_plays: 0 }
  return rawResponse.value.rolling || rawResponse.value
})

const lifetimeStats = computed(() => {
  if (!rawResponse.value) return { total_plays: 0 }
  return rawResponse.value.lifetime || rawResponse.value
})

const stats = computed(() =>
  mode.value === 'lifetime' ? lifetimeStats.value : rollingStats.value
)

const topArtist = computed(() => stats.value?.top_artists?.[0] || null)
const topTrack = computed(() => stats.value?.top_tracks?.[0] || null)
const topGenre = computed(() => stats.value?.top_genres?.[0] || null)

const dailySeries = computed(() => {
  if (!stats.value) return []
  if (mode.value === 'rolling' && stats.value.by_day_series?.length) {
    return stats.value.by_day_series
  }
  return stats.value.by_day || []
})

const maxDailyPlays = computed(() => {
  const slice = dailySeries.value.slice(-30)
  if (!slice.length) return 1
  return Math.max(...slice.map((d) => d.plays || 0), 1)
})

const maxWeekdayPlays = computed(() => {
  if (!stats.value?.by_weekday?.length) return 1
  return Math.max(...stats.value.by_weekday.map((w) => w.plays || 0), 1)
})

const maxHourPlays = computed(() => {
  if (!stats.value?.by_hour?.length) return 1
  return Math.max(...stats.value.by_hour.map((h) => h.plays || 0), 1)
})

function trackCover(tr) {
  if (tr?.file) return coverURL(tr.file)
  const live = library.findTrack(tr?.artist, tr?.title || tr?.track)
  return live?.cover || (live?.file ? coverURL(live.file) : '')
}

function playStatTrack(tr) {
  const live =
    (tr?.file && library.tracksByFile.value.get(tr.file)) ||
    library.findTrack(tr?.artist, tr?.title || tr?.track) ||
    null
  if (!live) {
    ui.toast('Track is not currently in your library', { kind: 'info' })
    return
  }
  trackActions.play([live], 0, {
    type: 'track',
    title: live.title || tr.title,
    subtitle: live.artist || tr.artist,
    cover: live.cover || coverURL(live.file),
  })
}

function formatTime(seconds) {
  const secs = Math.round(Number(seconds) || 0)
  if (secs <= 0) return '0m'
  if (secs < 60) return `${secs}s`
  const mins = Math.floor(secs / 60)
  if (mins < 60) return `${mins}m`
  const hrs = Math.floor(mins / 60)
  const remMins = mins % 60
  if (hrs < 24) return `${hrs}h ${remMins}m`
  const daysCount = Math.floor(hrs / 24)
  const remHrs = hrs % 24
  return `${daysCount}d ${remHrs}h`
}

function formatDateShort(iso) {
  if (!iso) return ''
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

async function fetchStats(isManualRefresh = false) {
  if (isManualRefresh) {
    refreshing.value = true
  } else {
    loading.value = true
  }
  try {
    const res = await API.getMyStats(30)
    rawResponse.value = res.data
  } catch {
    if (!isManualRefresh) rawResponse.value = null
  } finally {
    loading.value = false
    refreshing.value = false
  }
}

async function confirmClearStats() {
  const ok = await ui.confirm({
    title: 'Clear all listening data?',
    body: 'This permanently deletes your 30-day and lifetime listening stats for your account only. Your library, playlists, and liked songs will not be affected.',
    confirmLabel: 'Clear listening data',
    danger: true,
  })
  if (!ok) return
  clearing.value = true
  try {
    await API.clearMyStats()
    ui.toast('Listening data cleared', { kind: 'success' })
    await fetchStats(true)
  } catch {
    ui.toast('Failed to clear listening data', { kind: 'error' })
  } finally {
    clearing.value = false
  }
}

onMounted(() => fetchStats(false))
</script>
