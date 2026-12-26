<h1 align="center">
  <a href="https://github.com/Eleyon17/downtify" target="_blank" rel="noopener noreferrer">
    <picture>
      <img width="80" src="https://github.com/user-attachments/assets/628d4334-7326-446e-9f2a-4d3ab4fc95c3" alt="Downtify logo">
    </picture>
  </a>
  <br>
  Downtify — Eleyon17 Fork
</h1>

<p align="center">
  <strong>An opinionated, shared-library fork of <a href="https://github.com/henriquesebastiao/downtify">Downtify</a> with a bundled Android &amp; Android Auto client, public sharing, Google OAuth, listening stats, automated library curation, and a redesigned playback experience.</strong>
</p>

<div align="center">

[![Upstream Base](https://img.shields.io/badge/upstream%20base-henriquesebastiao%2Fdowntify%20v3.5.0-6e7681)](https://github.com/henriquesebastiao/downtify)
[![Latest Release](https://img.shields.io/github/v/release/Eleyon17/downtify?color=blue)](https://github.com/Eleyon17/downtify/releases)
[![Docker Image](https://img.shields.io/badge/docker-ghcr.io%2Feleyon17%2Fdowntify-2496ED?logo=docker&logoColor=white)](https://github.com/Eleyon17/downtify/pkgs/container/downtify)
[![Android APK](https://github.com/Eleyon17/downtify/actions/workflows/apk.yml/badge.svg)](https://github.com/Eleyon17/downtify/actions/workflows/apk.yml)
[![License](https://img.shields.io/github/license/Eleyon17/downtify?color=blue)](./LICENSE)

[Why This Fork Exists](#why-this-fork-exists) ·
[Standard vs. Fork](#at-a-glance-standard-downtify-vs-this-fork) ·
[Stick to Standard?](#why-you-should-probably-stick-to-standard-downtify) ·
[Trade-Offs](#trade-offs--risks-of-this-fork) ·
[What's Different](#whats-different-in-this-fork) ·
[Quick Start](#quick-start)

</div>

> [!IMPORTANT]
> **This repository is a heavily diverged fork of [`henriquesebastiao/downtify`](https://github.com/henriquesebastiao/downtify)** (branched from upstream `v3.5.0`, with 90+ fork-specific commits and independent `v1`–`v13+` versioning).
>
> Before deploying this image, read **[Why You Should Probably Stick to Standard Downtify](#why-you-should-probably-stick-to-standard-downtify)** and **[Trade-Offs & Risks](#trade-offs--risks-of-this-fork)**. For most users, standard upstream Downtify is the safer, cleaner default.

---

## Why This Fork Exists

**Standard Downtify** (`henriquesebastiao/downtify`) is built first and foremost as a clean, reliable, self-hosted music downloader: paste a Spotify, YouTube Music, or Deezer link, get properly tagged audio files, keep non-admin accounts isolated to their own additions, and play your music back in a lightweight built-in player.

**This fork** (`Eleyon17/downtify`) pushes Downtify in a different direction — turning it into a **full household streaming and music-curation platform**:

- **Shared catalog, personal experience:** Everyone on the server browses and plays the same central music library, while likes, playlists, queues, listening history, stats, and recommendations remain personal.
- **Ready-to-install mobile & car companion:** Instead of waiting on upstream's separate in-development Android repository, this monorepo bundles a full native Android + Android Auto app and builds installable APKs automatically on every release.
- **Richer playback & discovery:** Adds a redesigned Home experience, personalized Daily Mixes, 3D Artist Flip bios/top releases, inline playlist suggestions, translated lyrics, Chromecast/Web Cast, listening analytics, and no-login public share links.
- **Hands-off library maintenance:** Adds per-source quality fallback chains (e.g., Soulseek FLAC/MP3 before YouTube Music), scheduled automated library upgrades, format redownloading, playlist healing, and locked custom artwork.

Those capabilities come with real architectural, privacy, and maintenance trade-offs. This README exists so you can make an informed choice between the two.

---

## At a Glance: Standard Downtify vs. This Fork

| Area | Standard Downtify (`henriquesebastiao/downtify`) | This Fork (`Eleyon17/downtify`) |
|---|---|---|
| **Core Philosophy** | Lean self-hosted downloader with a clean built-in player | Full shared-library streaming hub + downloader + mobile ecosystem |
| **Multi-User Library** | **Isolated:** Non-admin users only see tracks they added themselves | **Shared:** All users see the entire server library; likes, playlists, queues, stats, and recommendations stay per-user |
| **Account Creation & Auth** | Admin-created username/password accounts only (or auth disabled) | Admin accounts **plus** open self-service sign-up (`/api/auth/signup`) and optional **Google OAuth** |
| **Playlist Collaboration** | Personal playlists + imported read-only playlists | **Spotify-style Duo & Group Blends** (2–10 listeners, daily auto-curation across Overlap/Bridge/Discovery tiers, per-track profile avatar attribution, Wrapped-style Taste Match card), public/private visibility toggle, cloning, per-user hiding, and admin ownership transfer |
| **External Sharing** | Login required; no public share links | Never-expiring, login-free **public share links** for tracks & playlists (standalone player, lyrics, queue, CSV export) + paste share links across Downtify instances |
| **Android & Android Auto** | Separate repo (`downtify-android`), marked experimental / unpublished | **Bundled in this monorepo (`android/`)** with automated GitHub Release APKs, one-click download in **Settings → Apps**, and Android Auto tabs/search/A-Z browsing |
| **Home, Search & Navigation** | Traditional layout with dedicated **Search** tab and persistent top bar | Redesigned **Home** (Jump back in spotlight, Daily Mix artist orbs, atmospheric playlists, last 100 played), **Discover** replaces Search (accepts links directly), auto-hiding top bar (`Ctrl+K`) |
| **Player & Discovery Extras** | Full-screen player, synced lyrics, queue, sleep timer, EQ | Adds **3D Artist Flip Tile** (bio, Hit Songs, Hit Albums, queue-next), **Playlist Suggestions** (vibe matching), **Web Cast / Chromecast**, and fast stream-through proxy with hover prefetch |
| **Lyrics** | Synced & plain lyrics from LRCLIB / NetEase | Adds **offline-cached lyrics translation** (secondary translated row in your language, cached in SQLite + sidecars) |
| **Listening Analytics** | Activity log (who signed in / played what) | Full **Listening Stats** dashboard (Rolling 30-day vs. Lifetime views, real playback time ignoring skips, per-user Clear Listening Data) |
| **Audio Sources & Quality** | Single global format/bitrate + provider order | Per-source **format & bitrate target lists** with fallback chains (e.g., Soulseek FLAC/320 → YouTube Music 320) and reworked `slskd` search/priority handling |
| **Library Upgrades & Art** | Manual one-off library upgrade; artist photo/banner picker | **Scheduled automated upgrades** (admin-only), optional **redownload of improper formats**, retroactive **playlist healing**, and scraped **album & per-track artwork picker** with **artwork locking** |
| **Download Queue** | Multi-tab queue | Simplified **In progress** / **Done** tabs with **origin tags** and color-coded status bars/filters across web and Android |
| **Ecosystem & Updates** | Official docs, Umbrel/CasaOS/HomeDock stores, upstream semver (`3.x`) | Custom GHCR image (`ghcr.io/eleyon17/downtify`), update checker tracks this fork (`v1`–`v13+`), no app-store one-click packages |

---

## Why You Should Probably Stick to Standard Downtify

Standard [`henriquesebastiao/downtify`](https://github.com/henriquesebastiao/downtify) is the **right choice** if any of the following matter to you:

- **You want strict per-user library isolation.** If different household members or friends shouldn't browse each other's downloaded music, standard Downtify enforces that boundary out of the box.
- **You want tight, admin-only access control.** Standard Downtify has no public registration endpoint, no OAuth flow, and no unauthenticated public share links to expose your media files.
- **You value stability, predictable upgrades, and official support.** Upstream maintains thorough documentation at [downtify.henriquesebastiao.com](https://downtify.henriquesebastiao.com/), follows semantic versioning, ships one-click packages for Umbrel / CasaOS / HomeDock OS, and receives community PRs and bug fixes directly.
- **You prefer a clean, minimalist downloader UI.** If you already use Navidrome, Jellyfin, or Plex as your main player and just want Downtify to grab and tag music cleanly without opinionated UI changes (auto-hiding top bar, Discover replacing Search, Daily Mixes, stats dashboards), standard Downtify stays out of your way.
- **You want minimal outbound traffic and no automated file churn.** Standard Downtify doesn't send lyrics to third-party translation APIs, doesn't scrape/proxy multi-source cover grids, and won't automatically rewrite or redownload files in the background on a schedule.
- **You plan to use the official upstream Android app.** When `henriquesebastiao/downtify-android` publishes official releases, they will be built against the upstream server contract—not this fork's custom API extensions.

---

## Trade-Offs & Risks of This Fork

Before switching from standard Downtify—or deploying this fork fresh—be aware of the concrete trade-offs baked into the codebase:

### 1. Upstream Divergence & Maintenance Velocity
- **No automatic upstream updates:** This fork diverged from upstream `v3.5.0` and carries 90+ custom commits across backend, frontend, database schemas, and a bundled Android app. Upstream security patches, bug fixes, and new features do **not** merge automatically and must be ported manually.
- **Fast-moving personal/community release cadence:** Versioning runs independently (`v1`–`v13+`) and moves rapidly. Features ship quickly, which also means higher churn and less soak time than upstream's curated releases.
- **Update notices point here:** The built-in hourly update checker queries `Eleyon17/downtify` releases (overridable via `DOWNTIFY_GITHUB_REPO`), not upstream.

### 2. One-Way Database & State Migration
- **Schema additions are not backward-compatible with upstream:** This fork adds custom SQLite tables and columns inside `/data` (`shares`, `locked_artworks`, `locked_track_artworks`, `lyrics_translations`, `playlist_visibility`, `playlist_hidden`, plus `email`, `display_name`, and `google_id` on `users`), as well as custom settings keys (`source_targets`, `auto_upgrade_*`, `redownload_improper_format`).
- **Back up `/data` before trying this fork on an existing install.** Upgrading from standard Downtify `3.5.0` works forward, but rolling back to upstream on the same `/data` volume is not supported or guaranteed.

### 3. Security & Privacy Surface Area
- **Open user self-registration when auth is enabled:** Unlike standard Downtify, `/api/auth/signup` allows anyone who can reach the server to create a standard user account (rate-limited, but not behind an admin invite toggle). **Do not expose this fork directly to the public internet** unless you want open sign-ups or place it behind a VPN (Tailscale / WireGuard) or reverse-proxy access gate.
- **Shared library visibility:** Every signed-in user can view and stream the entire downloaded music catalog on the server.
- **Never-expiring public share links:** Any share link created under `/api/share/{id}` streams audio, serves cover art and lyrics, and allows CSV export **without authentication** until manually deleted.
- **Additional third-party requests:**
  - *Lyrics translation* sends lyric lines to external translation endpoints (`translate.googleapis.com`, falling back to `api.mymemory.translated.net`) on first translation before caching locally.
  - *Artwork picker*, *Artist Flip*, and *Playlist Suggestions* make additional outbound lookups against iTunes, Deezer, Spotify, and YouTube Music.

### 4. Automated Disk & Bandwidth Activity (Opt-In)
- Enabling **Scheduled Library Upgrades** or **Redownload files in improper format** lets the server automatically replace audio files, re-embed artwork/tags, and run background downloads. While the fork includes **artwork locking** and **retroactive playlist healing** to protect your library, automated replacement increases disk writes, bandwidth usage, and exposure to YouTube / Soulseek rate limits if delays and cookies aren't tuned carefully.

### 5. Monorepo & Client Coupling
- **Tightly paired Android APK:** The Android app under `android/` is customized specifically for this fork's endpoints (Daily Mix, Discover, queue origin tags, playlist suggestions, share links, Android Auto enhancements). It must be sideloaded from GitHub Releases or **Settings → Apps** and is not guaranteed to stay compatible with upstream Downtify servers.
- **Documentation & locale lag:** The official docs site documents standard Downtify, not this fork's additions. Because UI features evolve quickly here, non-English translations may occasionally fall back to English for newer fork-only strings.

---

## When This Fork Is Worth It

Choose **`Eleyon17/downtify`** if you:

- Run a **shared music server for yourself, family, or trusted friends** (behind a LAN/VPN or trusted domain) and want everyone browsing one unified library with their own playlists, likes, stats, and Daily Mixes.
- Want a **working, actively updated Android & Android Auto app right now**—built in CI and downloadable directly from your server's **Settings → Apps** page.
- Want **Spotify-like listening features** built into Downtify itself (Daily Mix, Jump back in, 3D artist bio & top hits flip card, inline playlist suggestions, Chromecast, translated lyrics, and 30-day/lifetime listening stats).
- Want **no-login share links** to send a song or playlist to someone without creating an account for them.
- Use **Soulseek (`slskd`) alongside YouTube Music** and want per-source format fallback chains (e.g., grab FLAC/320 from Soulseek when available, fall back cleanly to YouTube Music MP3) plus scheduled hands-off library upgrades with locked custom covers.

---

## What's Different in This Fork

<details open>
<summary><strong>1. Shared Multi-User Library, Playlists & Sign-In</strong></summary>

- **Shared server catalog:** All users browse, search, and play the full library on disk without duplicating files, while **Liked songs**, **custom playlists**, **playback queue**, **listening history/stats**, **Discover**, and **Daily Mix** stay private to each user.
- **Playlist visibility & management:** Toggle playlists between **public** and **private**, **clone** another user's playlist into your own, **hide** unwanted public playlists (new accounts auto-hide public playlists by default), let admins **transfer playlist ownership**, and **rename monitored playlists** (synced to M3U files, Navidrome, and mobile).
- **Self-registration & Google OAuth:** Users can register accounts directly from the sign-in screen (`/api/auth/signup`) or sign in with **Google OAuth** (configured via environment variables or **Settings → Users**).
- **Profile photos, Blend invites & Automatic Duo/Group Blends:** Users can upload a custom profile photo (or automatically adopt their Google OAuth avatar). The profile photo and display name replace the top-left Downtify header/sidebar badge across Web and Android, display unread invite notification counts, and open **Settings → Invites & Blend**. Accepting an invite or opening a 7-day shareable **Blend join link** (`/?blend_join=blj_…`) creates or joins a live **Duo or Group Blend** (2–10 participants) featured in the **Made for Us** Home hub, curating itself daily across **Overlap**, **Bridge**, and **Discovery** tracks with contributor profile avatars beside each song and a Wrapped-style **Taste Match** story card (including downloadable `1080×1920` PNG cards on Web). Any participant can invite more listeners (up to 10), refresh, rename, or leave a Blend at any time.

</details>

<details open>
<summary><strong>2. Bundled Native Android & Android Auto Client</strong></summary>

- **Included in this monorepo (`android/`):** Built with Jetpack Compose, Material 3 Expressive, Media3, and Room—compiled automatically on pushes to `android/**` via [`.github/workflows/apk.yml`](./.github/workflows/apk.yml) and attached to GitHub Releases (`downtify-v*.apk` + SHA-256 checksum).
- **One-click download from your server:** **Settings → Apps** is promoted out of experimental status and serves the latest release APK directly (`/api/apk`), alongside QR code / credential pairing.
- **Feature parity with the fork:** Includes the redesigned Home (spotlight, Daily Mix, playlists), Discover tab, prioritized library search, 3D Artist Flip bio/top releases, inline playlist suggestions (listen/add), share links, offline downloads, and color-coded download queue monitoring with origin tags.
- **Android Auto enhancements:** Improved car browsing with tabs, search, and A–Z scrolling.

</details>

<details>
<summary><strong>3. Redesigned Web Interface, Discovery & Player</strong></summary>

- **Redesigned Home:** Features a **Jump back in** spotlight card, a personalized **Daily Mix** with artist orbs, atmospheric **Your playlists** cards promoted above Recently added, and a **Show all** view covering your last 100 played tracks.
- **Discover replaces Search:** The dedicated Search tab is folded into **Discover**, which supports pasting Spotify, YouTube Music, Deezer, or Downtify share links directly.
- **Streamlined chrome:** Collapsible top bar that stays hidden until hover or `Ctrl+K`, paired with a responsive single-row playbar.
- **3D Artist Flip Tile:** Flip the cover art in Now Playing to inspect the artist's biography, **Hit Songs**, and **Hit Albums**, with direct play and queue-next actions.
- **Inline Playlist Suggestions:** Generates vibe-matched track recommendations from YouTube Music's radio mix using seed tracks from your playlist—preview in full or add straight to the playlist.
- **Web Cast / Chromecast:** Built-in Google Cast and browser Remote Playback support from the web player.
- **Listening Stats overhaul:** Separate **Rolling (30-Day)** and **Lifetime** analytics views powered by real playback duration (ignoring skipped queue tracks), plus per-user **Clear Listening Data**.

</details>

<details>
<summary><strong>4. Public Share Links & Offline Lyrics Translation</strong></summary>

- **Public share links:** Generate never-expiring share links for any track or playlist. Recipients get a clean, login-free web player with queue controls, synced lyrics, cover art, and CSV playlist export—and another Downtify instance can paste the share URL directly to inspect/download it.
- **Offline-cached lyrics translation:** Detects non-matching lyric languages and displays a secondary translated row in your account's language. Translations are fetched on demand (Google Translate with MyMemory fallback) and persisted locally in SQLite plus `.<lang>.lrc` / `.translation.json` sidecars so downloaded tracks stay translated offline.

</details>

<details>
<summary><strong>5. Download Sources, Stream Proxy, Queue & Automated Library Curation</strong></summary>

- **Per-source format & bitrate chains:** Configure ordered format/bitrate targets per provider (defaulting to Soulseek `FLAC → MP3 320`, YouTube Music `MP3 320`, YouTube `MP3 320`) rather than one rigid global target. Includes extensive `slskd` reliability fixes (prioritization, queued peer filtering, timeouts, and stall prevention).
- **Faster streaming proxy:** Direct stream-through proxy that prefers direct HTTPS audio streams (rejecting slow/flaky HLS manifests) combined with hover prefetch for snappier track previews.
- **Upgraded `yt-dlp` runtime:** Docker image installs `yt-dlp[default]>=2026.12.12` alongside Deno for YouTube JS challenge solving.
- **Simplified Queue with Origin Tags:** Two clean tabs (**In progress** and **Done**) with color-coded status bars, icon filter chips, and **origin tags** showing whether each job came from manual downloads, Playlist Monitor, or Library Upgrade.
- **Scheduled Automated Library Upgrades:** Admin-only manual upgrades plus an optional background schedule (`auto_upgrade_library`, configurable interval, recheck window, and categories: artwork, lyrics, metadata, format).
- **Improper-format redownloading & playlist healing:** Optional setting to redownload tracks that don't match your target format/bitrate, paired with **retroactive playlist healing** so upgraded tracks never vanish from M3U or custom playlists.
- **Scraped Album & Track Artwork Picker + Locking:** Search and compare cover art candidates across **iTunes, Deezer, Spotify, and YouTube Music** with resolution badges and a zoom lightbox—for whole albums or individual tracks—and **lock** chosen artwork so automated upgrades never overwrite it.

</details>

---

## Quick Start

> [!WARNING]
> **Migrating from standard Downtify?** Back up your `/data` volume first. This fork extends the SQLite database schema and settings format, and downgrading back to `henriquesebastiao/downtify` on the same `/data` directory is not supported.

### Docker Compose

```yaml
services:
  downtify:
    container_name: downtify
    image: ghcr.io/eleyon17/downtify:latest
    restart: unless-stopped
    ports:
      - "8000:8000"
    volumes:
      - ./downloads:/downloads
      - downtify_data:/data

volumes:
  downtify_data:
```

### Docker Run

```bash
docker run -d -p 8000:8000 --name downtify \
  -v /path/to/downloads:/downloads \
  -v downtify_data:/data \
  ghcr.io/eleyon17/downtify:latest
```

Open **`http://localhost:8000`**, sign in with **`admin`** / **`downtify`**, and change the password immediately in **Settings → General**. Multi-arch images (`linux/amd64` and `linux/arm64`) are published automatically to `ghcr.io/eleyon17/downtify`.

> [!NOTE]
> Keep this server on a trusted network, VPN, or behind an access-controlled reverse proxy if you do not want visitors creating accounts via `/api/auth/signup`.

### Key Environment Variables

All core Downtify variables still apply (`DOWNTIFY_PORT`, `DOWNTIFY_DISABLE_AUTH`, `TZ`, `DOWNTIFY_MONITOR_SYNC_TIME`, `DOWNTIFY_FORCE_IPV4`). This fork also supports:

| Variable | Purpose |
|---|---|
| `DOWNTIFY_GOOGLE_CLIENT_ID` | Google OAuth Client ID (also configurable in **Settings → Users**) |
| `DOWNTIFY_GOOGLE_CLIENT_SECRET` | Google OAuth Client Secret (also configurable in **Settings → Users**) |
| `DOWNTIFY_GOOGLE_REDIRECT_URI` | Explicit OAuth callback URL override (defaults to `<base>/api/auth/google/callback`) |
| `DOWNTIFY_BASE_URL` | Public base URL used when constructing OAuth callback URLs behind a reverse proxy |
| `DOWNTIFY_GITHUB_REPO` | GitHub repository checked for updates and APK releases (defaults to `Eleyon17/downtify`) |

---

## Installing the Bundled Android App

1. **Download the APK** from **[GitHub Releases](https://github.com/Eleyon17/downtify/releases)** (`downtify-v*.apk`) or directly from your running server under **Settings → Apps → Download APK**.
2. **Sideload** the APK on your Android device (verify against the accompanying `.sha256` file if desired).
3. **Connect to your server** by entering its address (or discovering it on the LAN if running Docker with `network_mode: host`), then either sign in with your account credentials or scan a pairing QR code from **Settings → Apps → Pair a phone**.

> [!NOTE]
> The Android client permits plain `http://` for home LAN use—over plain HTTP, credentials and device tokens travel unencrypted. Always use HTTPS (e.g., via a reverse proxy) or a VPN when connecting remotely. See [`android/README.md`](./android/README.md) for full mobile build, pairing, and Android Auto notes.

---

## Credits & License

- **Upstream project:** This fork is built upon the work of [Henrique Sebastião](https://github.com/henriquesebastiao) and the contributors to **[`henriquesebastiao/downtify`](https://github.com/henriquesebastiao/downtify)** and **[`henriquesebastiao/downtify-android`](https://github.com/henriquesebastiao/downtify-android)**. If you love standard Downtify, please star and support the upstream project!
- **Android UI inspiration:** Material 3 Expressive design patterns in the Android app take visual inspiration from [PixelPlayer](https://github.com/PixelPlayerHQ/PixelPlayer) (no PixelPlayer source code is included).
- **Licenses:**
  - Server & Web UI: **[AGPL-3.0](./LICENSE)**
  - Bundled Android client (`android/`): **[GPL-3.0](./android/LICENSE)**
  - Icons by [Font Awesome](https://fontawesome.com) (Free, [CC BY 4.0](https://fontawesome.com/license/free)), loaded via [Iconify](https://iconify.design).

> [!WARNING]
> Users are solely responsible for their actions and any legal consequences. Downtify does not support unauthorized downloading of copyrighted material and takes no responsibility for user actions.
