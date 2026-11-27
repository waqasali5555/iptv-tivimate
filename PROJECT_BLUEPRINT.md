# PlexTech TV Player — Master Project Blueprint

> **Living Architecture & Memory Document**
> Updated upon completion of every module so the architecture, file tree, data models, and next steps remain immediately clear without re-reading the entire codebase.

---

## 1. Core Specifications

### 1.1 Target Platforms
- **Android TV** (Leanback launcher, 10-foot UI, D-Pad focus management)
- **Amazon Firestick / Fire TV** (D-Pad remote key handling: Center/Enter, Back, Menu, Play/Pause, Channel Up/Down, Rewind/Fast-Forward)
- **Android Mobile & Tablet** (Responsive touch UI adapting layouts between 10-foot TV DPAD navigation and touch gestures)

### 1.2 UI Style (TiviMate-Inspired Dark Theme)
- **Color & Surface Philosophy**: Deep slate/charcoal dark surfaces (`#0B0E14`, `#121722`, `#1A2232`), crisp high-contrast white/muted-slate typography, subtle focus glow/border highlights for D-Pad navigation, and white-label accent theming via `BrandConfig.kt`.
- **Core Navigation & Screen Layout**:
  1. **Left Navigation Rail**: Collapsible/focusable rail for Search, Live TV, Movies (VOD), Series, Catch-up/Recordings, Favorites, Playlists, and Settings.
  2. **Category List Pane**: Channel groups / bouquets with unread or channel-count badges and quick group switching.
  3. **Channel List + Live Preview Window**: Scrollable channel list alongside an embedded mini live video preview window + currently airing EPG program info.
  4. **Horizontal EPG Timeline Grid**: Multi-channel, time-indexed horizontal electronic program guide supporting fast D-Pad scrolling, time-slot jumping, and instant tune/catch-up actions.
  5. **Full-Screen Live & VOD Player Overlay**: Minimalist OSD with channel info, EPG now/next bar, audio/subtitle track selector, aspect ratio toggle, multi-DNS stream retry indicator, and quick channel zapper.

### 1.3 White-Label Architecture (`BrandConfig.kt`)
Single-file configuration controlling branding, theme, failover networking, and multi-playlist device activation:
- **App Identity & Theme**: Custom `APP_NAME`, `PACKAGE_NAME` / `applicationId` alignment, and white-label color palette (primary, secondary, accent, background, surface, focus ring).
- **Multi-DNS Failover & ISP Block Bypass**: Minimum **4 DNS/portal server URLs** (`DNS_SERVERS`) supporting automatic ordered/health-based failover on connection timeout, HTTP 403/451/5xx errors, or ISP DNS poisoning/blocking.
- **Device MAC Address + Device Key Licensing**:
  - Deterministic/persistent virtual Device MAC address generation (`00:1A:79:...` or hardware-derived identifier compliant with modern Android privacy restrictions) paired with a short alphanumeric **Device Key**.
  - Supports **up to 3+ IPTV playlists per MAC** (`MAX_PLAYLISTS_PER_MAC = 3`), supporting both **Xtream Codes API** (`server + username + password`) and **M3U / M3U8** playlist URLs.

### 1.4 Backend Compatibility
- **Xtream Codes API** (`player_api.php`): Authentication (`user_info`, `server_info`), Live categories & streams, VOD categories & streams, Series categories/info/episodes, and short EPG (`get_short_epg`).
- **XMLTV EPG** (`xmltv.php` / external `.xml` / `.xml.gz` URLs): Streaming XML parser for full multi-day guide ingestion into Room.
- **Dispatcharr Streams**: Direct compatibility with Dispatcharr proxy/restream URLs, custom User-Agent/headers, and MPEG-TS / HLS stream containers.
- **Future External PHP/MySQL Admin Panel API** (`ADMIN_PANEL_URL`): Remote device activation, MAC/Device Key verification, remote playlist push/sync, DNS list remote override, trial/expiry enforcement, and white-label announcements.

---

## 2. Technology Stack

| Layer | Technology |
|---|---|
| **Language** | Kotlin (JVM 17 target) |
| **UI Toolkit** | Jetpack Compose + Material 3 + `androidx.tv:tv-material` |
| **Media Playback** | AndroidX Media3 (`media3-exoplayer`, `media3-exoplayer-hls`, `media3-exoplayer-dash`, `media3-exoplayer-rtsp`, `media3-ui`) — covering HLS, DASH, RTSP, and MPEG-TS |
| **Networking** | Retrofit 2 + OkHttp 4 + Kotlin Serialization / Gson + Multi-DNS Failover Interceptor |
| **Image Loading** | Coil (`coil-compose`) for channel logos, VOD posters, and backdrops |
| **Local Persistence** | Room Database (`room-runtime`, `room-ktx`, KSP compiler) + DataStore Preferences |
| **Build System** | Android Gradle Plugin + Kotlin Gradle Plugin + Compose Compiler Plugin + Version Catalog (`libs.versions.toml`) |

---

## 3. High-Level Architecture (Target)

```text
com.plextech.tvplayer
├── config/          # BrandConfig.kt (White-label branding, theme, 4+ DNS URLs, MAC limits, Admin API URL)
├── data/
│   ├── local/       # Room DB, DAOs, Entities (Playlists, Categories, Channels, EPG Programs, Favorites)
│   ├── remote/      # Xtream API service, XMLTV streaming parser, Admin Panel API, OkHttp DNS failover
│   └── repository/  # PlaylistRepository, EpgRepository, Auth/DeviceRepository
├── domain/          # Device MAC/Key generator, Failover orchestrator, Stream URL builder
├── player/          # Media3 ExoPlayer controller (HLS/DASH/RTSP/TS), track selection, preview player
├── ui/
│   ├── theme/       # TiviMate-inspired Dark Theme wired to BrandConfig colors
│   ├── navigation/  # Adaptive TV (Navigation Rail) & Mobile navigation graph
│   ├── screens/     # Activation/MAC screen, Playlist manager, Live TV (Categories+Channels+Preview), EPG Grid, VOD/Series, Player, Settings
│   └── components/  # D-Pad focusable cards, channel rows, EPG timeline cells, OSD overlays
└── TvPlayerApp.kt   # Application entry point & dependency container
```

---

## 4. Planned Data Models

- **`PlaylistEntity`**: `id`, `name`, `type` (`XTREAM` | `M3U`), `serverUrl`, `username`, `password`, `m3uUrl`, `epgUrl`, `macAddress`, `isActive`, `lastSyncedAt`, `maxConnections`, `expiryDate`
- **`CategoryEntity`**: `id`, `playlistId`, `categoryId`, `name`, `streamType` (`LIVE` | `VOD` | `SERIES`), `sortOrder`
- **`ChannelEntity`**: `id`, `playlistId`, `categoryId`, `streamId`, `num`, `name`, `streamIcon`, `streamUrl`, `epgChannelId`, `tvArchive`, `tvArchiveDuration`, `containerExtension`, `isFavorite`, `lastWatchedAt`
- **`EpgProgramEntity`**: `id`, `playlistId`, `epgChannelId`, `title`, `description`, `startTimeUtc`, `endTimeUtc`, `category`
- **`DeviceIdentity`**: `macAddress` (formatted `XX:XX:XX:XX:XX:XX`), `deviceKey` (alphanumeric key), `deviceType` (`TV` | `FIRESTICK` | `MOBILE`), `registeredPlaylistsCount`

---

## 5. Module Roadmap & Status

- [x] **Module 1: Base Project & White-Label Config** *(COMPLETED)*
  - Gradle Version Catalog (`gradle/libs.versions.toml`) & Android Gradle project structure (`com.plextech.tvplayer`, AGP `8.13.0`, Kotlin `2.2.10`, KSP `2.2.10-2.0.2`, Compose BOM `2025.05.00`, compileSdk `36`, minSdk `24`, JVM `17`)
  - Dependencies configured: Jetpack Compose + Material 3, `androidx.tv:tv-material:1.0.0`, Media3 `1.11.1` (ExoPlayer, HLS, DASH, RTSP, UI, Common — MPEG-TS included in ExoPlayer core), Retrofit `2.11.0` + Gson converter + OkHttp `4.12.0`, Coil Compose `2.7.0`, Room `2.7.1` (runtime, ktx, KSP compiler)
  - `AndroidManifest.xml` configured for Android TV & Mobile (`LAUNCHER` + `LEANBACK_LAUNCHER`, `android.software.leanback` `required="false"`, `android.hardware.touchscreen` `required="false"`, `INTERNET`, `ACCESS_NETWORK_STATE`, `ACCESS_WIFI_STATE`, `usesCleartextTraffic="true"`)
  - `app/src/main/java/com/plextech/tvplayer/config/BrandConfig.kt` created with `APP_NAME`, `PACKAGE_NAME`, `APP_TAGLINE`, 4 placeholder `DNS_SERVERS`, `MAX_PLAYLISTS_PER_MAC = 3`, `MAC_PREFIX`, `ADMIN_PANEL_URL = ""`, and `ThemeColors`
  - Verified clean build with `./gradlew assembleDebug` (exit code 0, 40 actionable tasks)
- [x] **Module 2: Device MAC Generator, Multi-DNS Failover Engine, and 3-Playlist Login Screen** *(COMPLETED)*
  - **Branding update**: Updated `BrandConfig.APP_NAME` and `res/values/strings.xml` to `"Plexo"` (retaining `com.plextech.tvplayer` package structure from Module 1).
  - **Device Identity (`util/DeviceIdentityManager.kt`)**:
    - `DeviceIdentity(macAddress, deviceKey, isTvDevice, deviceLabel)`
    - Deterministic hardware-seeded SHA-256 virtual MAC (`BrandConfig.MAC_PREFIX` + 3 bytes -> `XX:XX:XX:XX:XX:XX`) and 6-digit `deviceKey`, persisted in `SharedPreferences` (`plexo_device_identity`) so values remain identical across restarts.
    - Includes `formatDeviceInfoForDisplay()` and TV/Firestick vs Mobile form-factor detection (`UiModeManager` + `PackageManager.FEATURE_LEANBACK`).
  - **Playlist Models & Repository (`data/model/PlaylistModels.kt`, `data/repository/PlaylistRepository.kt`)**:
    - `PlaylistType` (`XTREAM`, `M3U`), `PlaylistProfile` (`slotNumber` 1..3, `name`, `type`, `dnsUrl`, `username`, `password`, `m3uUrl`, `resolvedDnsUrl`, `updatedAt`).
    - Xtream auth DTOs (`XtreamAuthResponse`, `XtreamUserInfo`, `XtreamServerInfo`) and failover/sync state models (`DnsAttemptLog`, `XtreamLoginResult`, `DnsSessionStatus`, `AdminSyncResult`).
    - Local persistence via `SharedPreferences` + Gson (`plexo_playlists`) with `StateFlow` streams (`playlists`, `activePlaylist`) and `syncFromAdminPanel(mac, key)` with mock local fallback when `BrandConfig.ADMIN_PANEL_URL` is blank.
  - **Xtream Auth & 4-DNS Failover (`data/api/XtreamAuthService.kt`)**:
    - Retrofit (`XtreamPlayerApi`) + OkHttp fast-timeout client (`5s` connect, `6s` read, `5s` write) calling `player_api.php?username=...&password=...`.
    - Sequential failover across `BrandConfig.DNS_SERVERS` when `customDnsUrl` is blank until `user_info.auth == 1`; saves working DNS in `activeWorkingDns` `StateFlow` and emits live `DnsSessionStatus` updates (`Idle`, `Probing`, `Connected`, `Failed`). Also includes `validateM3uUrl(...)` for M3U playlists.
  - **Login & Entry Navigation (`ui/viewmodel/LoginViewModel.kt`, `ui/screens/LoginScreen.kt`, `ui/screens/HomeTvScreen.kt`, `MainActivity.kt`, `TvPlayerApp.kt`)**:
    - Adaptive TiviMate/IBO-inspired dark split-screen UI (side-by-side `>= 720.dp` for TV/Firestick/Tablets; stacked scrollable layout `< 720.dp` for Phones) with D-Pad focus borders/scaling and touch support.
    - Left panel: Plexo logo, Device MAC & Key card with "Refresh / Sync Playlists" button, and live Multi-DNS status indicator.
    - Right panel: 3 Playlist Slots (Connect / Edit / Delete) + Add/Login form (Xtream Codes vs M3U URL, slot picker, optional Custom DNS defaulting to Auto Multi-DNS, failover trace display).
    - `MainActivity` wires `NavHost` (`login` -> `home`) passing the active `PlaylistProfile` and resolved `workingDnsUrl` into placeholder `HomeTvScreen`.
  - Verified clean build with `./gradlew assembleDebug --no-daemon --offline` (exit code 0, 40 actionable tasks).

### How Module 3 Connects to Module 2
- **Active Playlist & Resolved DNS Hand-off**:
  - `TvPlayerApp.playlistRepository.activePlaylist` holds the selected `PlaylistProfile` (`slotNumber`, `type`, `username`, `password`, `m3uUrl`, `dnsUrl`, `resolvedDnsUrl`).
  - `TvPlayerApp.xtreamAuthService.activeWorkingDns` holds the verified session `workingDnsUrl` (from either custom DNS or 4-DNS failover).
- **Module 3 Integration Points**:
  - For **`PlaylistType.XTREAM`**: Module 3 will construct `player_api.php` calls against `$workingDnsUrl/player_api.php?username=${profile.username}&password=${profile.password}&action=...` (`get_live_categories`, `get_live_streams`, `get_vod_categories`, `get_vod_streams`, `get_series_categories`, `get_series`, `get_short_epg`) and XMLTV EPG from `$workingDnsUrl/xmltv.php?username=${profile.username}&password=${profile.password}`.
  - For **`PlaylistType.M3U`**: Module 3 will stream-parse `profile.m3uUrl` (`#EXTINF` / `group-title` / `tvg-id` / `tvg-logo`) and optional `url-tvg` XMLTV guide into Room entities keyed by `playlistSlot = profile.slotNumber`.
  - Room entities (`CategoryEntity`, `ChannelEntity`, `EpgProgramEntity`) will scope cached rows by `playlistSlot` so switching between Slots 1–3 keeps each playlist's channels, favorites, and EPG isolated and fast.

- [x] **Module 3: Xtream Codes & M3U Content Engine, XMLTV EPG Parser, and Room Local Database Cache** *(COMPLETED)*
  - **Room Database (`data/local/Entities.kt`, `data/local/CatalogDao.kt`, `data/local/AppDatabase.kt`)**:
    - `AppDatabase` (`plexo_catalog.db`, version `1`, KSP-generated) with `CatalogConverters` (`CatalogType`: `LIVE`, `VOD`, `SERIES`).
    - **`CategoryEntity`** (`categories`): `id` (`"${playlistSlot}_${type}_${categoryId}"`), `playlistSlot`, `categoryId`, `categoryName`, `type`, `isLocked`, `sortOrder`. Indexed on `(playlistSlot, type, sortOrder)`.
    - **`ChannelEntity`** (`channels`): `id` (`"${playlistSlot}_${type}_${streamId}"`), `playlistSlot`, `streamId`, `name`, `streamIcon`, `epgChannelId`, `categoryId`, `streamUrl`, `type`, `isFavorite`, `lastWatchedAt`, `containerExtension`, `streamNum`, `tvArchive`, `tvArchiveDuration`. Indexed on `(playlistSlot, type, categoryId)`, `(playlistSlot, isFavorite)`, `(playlistSlot, epgChannelId)`, `(playlistSlot, name)`.
    - **`EpgProgramEntity`** (`epg_programs`): `id` (auto-generated `Long`), `playlistSlot`, `epgChannelId`, `title`, `description`, `startTimeMillis`, `endTimeMillis`. Indexed on `(playlistSlot, epgChannelId, startTimeMillis, endTimeMillis)`.
    - **`CatalogDao`**: Reactive `Flow` queries for categories, channels by category or all-by-type, favorites, recently watched, `LIKE %query%` search, current/upcoming EPG lookup, slot-wide current programs, time-window EPG grid queries, and chunked `@Transaction` replace methods (`500`-row batches).
  - **Xtream Catalog API, M3U Parser & XMLTV Streaming Parser (`data/api/XtreamCatalogService.kt`, `util/M3uParser.kt`, `util/XmltvEpgParser.kt`)**:
    - `XtreamCatalogApi` (`player_api.php` actions: `get_live_categories`, `get_live_streams`, `get_vod_categories`, `get_vod_streams`, `get_series_categories`, `get_series`, `get_short_epg`, plus `@Streaming` raw downloads) and `StreamUrlBuilder` for Xtream/Dispatcharr live (`.ts`/`.m3u8`), VOD (`/movie/...`), Series (`/series/...`), and `xmltv.php` URLs. Includes safe Base64 decoding (`decodeXtreamText`) for `get_short_epg`.
    - `M3uParser`: Streaming `#EXTM3U` / `#EXTINF` parser extracting `tvg-id`, `tvg-name`, `tvg-logo`, `group-title`, `url-tvg` / `x-tvg-url`, and stream URLs into `CategoryEntity` and `ChannelEntity` lists.
    - `XmltvEpgParser`: Streaming `XmlPullParser` with automatic `.xml.gz` (`GZIPInputStream`) detection, timezone-aware XMLTV timestamp parsing, 12-hour retention pruning, and `1000`-row batch emission (`O(1)` memory).
  - **Catalog Repository & DI (`data/repository/CatalogRepository.kt`, `TvPlayerApp.kt`)**:
    - Registered `appDatabase`, `xtreamCatalogService`, and `catalogRepository` in `TvPlayerApp`.
    - Exposes `syncState: StateFlow<CatalogSyncState>` (`Idle`, `SyncingCategories`, `SyncingChannels`, `SyncingEpg`, `Ready`, `Error`), `syncPlaylist(...)` (preserving user `isFavorite`, `lastWatchedAt`, and `isLocked` across re-syncs), `refreshShortEpg(...)`, reactive `observe*` flows, `searchChannels(...)`, `toggleFavorite(...)`, `markWatched(...)`, `toggleCategoryLock(...)`, and `clearSlot(...)`.
  - Verified Room KSP code generation and clean build with `./gradlew assembleDebug --no-daemon --offline` (exit code 0, 40 actionable tasks).

### How Module 4 Connects to Module 3
- **TiviMate Home UI & EPG Grid Consumption**:
  - `HomeTvScreen` / `CatalogViewModel` observes `catalogRepository.syncState` and triggers `catalogRepository.syncPlaylist(activeProfile, workingDnsUrl)` on entry or manual refresh.
  - **Left Rail & Category Pane**: Collects `catalogRepository.observeCategories(slot, CatalogType.LIVE / VOD / SERIES)` (plus virtual `"ALL"` category using `CatalogRepository.ALL_CATEGORIES_ID`).
  - **Channel List & Preview**: Collects `catalogRepository.observeChannels(slot, type, selectedCategoryId)` paired with `catalogRepository.observeCurrentProgramsForSlot(slot)` (keyed by `epgChannelId`) and `catalogRepository.refreshShortEpg(...)` for instant Now/Next OSD metadata.
  - **Horizontal EPG Timeline Grid**: Collects `catalogRepository.observeEpgWindow(slot, windowStartMillis, windowEndMillis)` for multi-channel time-slot rendering.
  - **Media3 ExoPlayer**: Receives `channel.streamUrl` directly for playback (supporting HLS, DASH, RTSP, and MPEG-TS) and invokes `catalogRepository.markWatched(channel.id)` and `catalogRepository.toggleFavorite(channel.id, channel.isFavorite)`.

- [x] **Module 4: TiviMate-Style Home UI, EPG Guide & Media3 ExoPlayer Video Engine** *(COMPLETED)*
  - **Media3 ExoPlayer Manager (`player/ExoPlayerManager.kt`)**:
    - `ExoPlayerManager(context)`: Configured with `DefaultHttpDataSource.Factory` (`User-Agent = BrandConfig.APP_NAME`, cross-protocol redirects, `8s` connect / `10s` read timeout) and `DefaultLoadControl` live-edge buffering (`4s` min / `20s` max / `1.5s` playback / `2.5s` rebuffer) supporting HLS, MPEG-TS, DASH, and RTSP.
    - Automatic exponential-backoff stream reconnect (`MAX_AUTO_RETRIES = 3`) on transient playback errors or premature live EOS.
    - Exposes `playbackState: StateFlow<PlayerPlaybackState>` (`Idle`, `Buffering`, `Playing`, `Error`), `videoStreamInfo: StateFlow<VideoStreamInfo>` (resolution badge `4K`/`QHD`/`1080p`/`720p`/`SD`, codec `HEVC`/`H.264`/`AV1`/`VP9`/`MPEG-2`, `audioTracks`, `subtitleTracks`, `subtitlesDisabled`), `resizeMode: StateFlow<PlayerResizeMode>` (`FIT`, `FILL`, `ZOOM`), and `isPaused`.
    - Methods: `playStream(...)`, `retryCurrentStream()`, `togglePlayPause()`, `pause()`, `resume()`, `stop()`, `cycleResizeMode()`, `selectAudioTrack(...)`, `selectSubtitleTrack(...)`, `release()`.
  - **Home & EPG ViewModel (`ui/viewmodel/HomeViewModel.kt`)**:
    - `HomeSection` (`LIVE`, `VOD`, `SERIES`, `FAVORITES`, `SEARCH`) and `HomeUiState`.
    - `initSession(profile, workingDnsUrl)`: Auto-syncs via `CatalogRepository` when the active `playlistSlot` cache is empty, or immediately previews the first cached live channel; plus `refreshCatalog()`.
    - Reactive `StateFlow` streams from Room: `categories`, `categoryChannelCounts`, `channels`, `currentProgramsByEpgId` (refreshed on a 30s ticker), and `selectedChannelUpcomingEpg`.
    - D-Pad / touch actions: debounced `onChannelFocused(...)` preview, `onChannelClicked(...)` (1st click previews live, 2nd click enters fullscreen; VOD launches fullscreen directly), `zapNextChannel()`, `zapPreviousChannel()`, `toggleFavorite(...)`, `openSelectedInFullscreen()`, `exitFullscreen()`, `showOsd()`, `hideOsd()`, `toggleOsd()`.
  - **Player UI & TiviMate Dashboard (`ui/components/PlayerComponents.kt`, `ui/screens/HomeTvScreen.kt`, `MainActivity.kt`)**:
    - `PlayerComponents`: `ExoPlayerSurface` (`AndroidView` wrapping `PlayerView`), `EpgProgressBar`, `PlayerStatusBadgeOverlay` (resolution/codec pill, buffering spinner, error retry), `TiviFullscreenOsdOverlay` (LIVE badge, channel logo, now/next EPG + progress bar, CH-/CH+, Play/Pause, Audio/Subs, Aspect Ratio, Favorite, Reconnect, Exit Fullscreen), and `TrackSelectorDialog` (audio & subtitle track picker).
    - `HomeTvScreen`: Lifecycle-aware ExoPlayer pause/resume (`LocalLifecycleOwner`), Left Collapsible Navigation Rail (Plexo logo, Search, Live TV, Movies, Series, Favorites, Refresh EPG, Playlists), Classic 3-column TiviMate Live Split View on wide screens (Category list with counts & lock badges -> Channel list with numbers, Coil logos, favorite stars, current program & progress bar -> 16:9 Live Preview Window + Current/Next EPG Guide) & responsive compact layout on phones, plus VOD/Series adaptive poster grid.
    - Fullscreen D-Pad key handling (`onPreviewKeyEvent` for `DirectionCenter`/`Enter`/`Info`/`Menu`, `ChannelUp`/`ChannelDown`, `DirectionUp`/`DirectionDown`, `MediaPlayPause`), 6-second OSD auto-hide, and `BackHandler` exiting fullscreen / returning to Live TV / confirming exit.
    - `MainActivity` passes `HomeViewModel` into `HomeTvScreen` with playlist-switch and app-exit callbacks.
  - Verified clean build with `./gradlew assembleDebug --no-daemon --offline` (exit code 0, 40 actionable tasks).

### How Module 5 Connects to Module 4
- **Multi-View Split Screen**: Can instantiate secondary lightweight `ExoPlayerManager` instances alongside `HomeViewModel.exoPlayerManager` reusing the same `ExoPlayerSurface` composable inside a 2x2 or 1+3 grid layout.
- **Parental Lock PIN**: `CategoryEntity.isLocked` (already persisted in Room and surfaced with a lock icon in `CategoryRowItem`) and `CatalogRepository.toggleCategoryLock(...)` are ready for PIN verification gates before opening locked categories or toggling locks in Settings.
- **Release APK & White-Label Script**: White-label overrides live centrally in `BrandConfig.kt`, `app/build.gradle.kts` (`applicationId`), and `res/values/strings.xml` (`app_name`).

- [x] **Module 5: Multi-View Split Screen (2-4 Channels), Parental Control PIN Lock, and 1-Click Client White-Label Rebrand Automation** *(COMPLETED)*
  - **Parental Control PIN (`util/ParentalControlManager.kt`, `ui/components/PinPromptDialog.kt`, `TvPlayerApp.kt`, `HomeViewModel.kt`, `HomeTvScreen.kt`)**:
    - `ParentalControlManager`: Stores SHA-256 salted 4-digit PIN in `SharedPreferences` (`plexo_parental_control`, disabled by default until configured) and exposes `isPinEnabled: StateFlow<Boolean>`, `isPinSet()`, `setPin(...)`, `verifyPin(...)`, and `clearPin(...)`.
    - `PinPromptDialog`: D-Pad keypad (`1..9`, `CLR`, `0`, Backspace) and physical remote/keyboard numeric key support (`PinPromptMode`: `VERIFY_UNLOCK`, `SET_NEW_PIN`, `CHANGE_PIN`, `DISABLE_PIN`).
    - `HomeViewModel` + `HomeTvScreen`: Per-category Lock/Unlock toggle buttons (`onToggleCategoryLockClicked`), PIN-gated entry (`onCategoryClicked`) with session-scoped `unlockedCategoryIds`, and automatic filtering of locked-category channels from All/Search/Favorites/Multi-View until unlocked.
  - **Multi-View Split Screen (`player/MultiViewPlayerPool.kt`, `ui/screens/MultiViewScreen.kt`, `MainActivity.kt`)**:
    - `MultiViewPlayerPool`: Manages up to 4 independent Media3 `ExoPlayer` instances with lean Multi-View buffering (`2.5s`/`10s`/`1s`/`1.5s`), stops & releases hidden pane decoders when switching 4 -> 2 screens, and routes live audio exclusively to the focused pane (`volume = 1f` vs `0f`).
    - `MultiViewScreen`: Supports 2-Screen (side-by-side / stacked on compact phones) and 4-Screen (2x2 grid) layouts, bright cyan (`#00E5FF`) focus highlight, quick channel-picker overlay (filtered by category, favorites, and search while respecting parental locks), pane retry/clear, and **"Expand Fullscreen"** transition back into `HomeTvScreen`.
    - Wired "Multi-View" button into `TiviNavigationRail` and `Routes.MULTI_VIEW` in `MainActivity`.
  - **Settings & White-Label Info Dialog (`ui/components/SettingsDialog.kt`)**:
    - Accessible from the Left Navigation Rail (`Settings`), providing Parental PIN setup/change/disable controls, Device MAC Address & Device Key display, Active DNS & 4-DNS failover pool status, Admin Panel URL status, and manual **"Sync Playlists from Admin Panel"** trigger.
  - **1-Click Client White-Label Rebrand Script (`scripts/rebrand_client.sh`, `.gitignore`)**:
    - Executable automation script (`chmod +x scripts/rebrand_client.sh`) supporting CLI flags (`--name`, `--package`, `--dns1..--dns4`, `--panel`, `--logo`, `--build-type`) and interactive prompts.
    - Temporarily patches `BrandConfig.kt`, `res/values/strings.xml`, `app/build.gradle.kts` (`applicationId`), and optional `res/drawable/ic_client_logo.png` (+ `AndroidManifest.xml`), builds the APK into `dist/<client_slug>.apk`, and always restores the master `"Plexo"` template via an `EXIT` trap.
    - **Exact Fiverr Client Command**:
      ```bash
      ./scripts/rebrand_client.sh \
        --name "Client Brand TV" \
        --package "com.clientbrand.iptv" \
        --dns1 "https://dns1.clientpanel.com" \
        --dns2 "https://dns2.clientpanel.com" \
        --dns3 "https://dns3.clientpanel.com" \
        --dns4 "https://dns4.clientpanel.com" \
        --panel "https://admin.clientpanel.com" \
        --logo "/path/to/client_logo.png"
      ```
      *(Outputs `dist/client_brand_tv.apk` and restores the master Plexo template automatically.)*
  - Verified script syntax (`bash -n`, `--help`) and clean Android build (`./gradlew assembleDebug --no-daemon --offline`, exit code 0, 40 actionable tasks).

- [x] **Module 6 (Final Module): PHP + MySQL Web Admin Panel (`admin-panel/`) & Live App Sync Integration** *(COMPLETED)*
  - **Self-Hosted PHP + MySQL Admin Panel (`admin-panel/`)**:
    - `admin-panel/database.sql`: MySQL schema (`plexo_admin`) with `admins` (default `admin` / `admin123` bcrypt hash), `dns_servers` (4 seeded prioritized failover URLs with `is_active`), `devices` (`mac_address`, `device_key`, `customer_note`, `status` enum `active`/`expired`/`blocked`/`pending`, `expiry_date`, `last_seen_at`), and `device_playlists` (3+ slots per MAC supporting `xtream` and `m3u` with cascade delete).
    - `admin-panel/config/db.php`, `admin-panel/config/auth.php`, `admin-panel/config/.htaccess`: Strict PDO MySQL helper, MAC normalization/validation, JSON response helper, session/CSRF security, and Apache direct-config protection.
    - `admin-panel/api/get_config.php`: Public JSON endpoint (`GET ?mac=...&key=...` or JSON/form `POST`) returning active prioritized `dns_servers`, device `status`, `expiry_date`, and assigned `playlists` (`1..3`). Auto-registers unknown MAC+Key pairs as `pending`, verifies `device_key`, updates `last_seen_at`, and auto-marks expired subscriptions.
    - `admin-panel/index.php`, `admin-panel/login.php`, `admin-panel/logout.php`, `admin-panel/dashboard.php`: Dark Tailwind CDN dashboard for managing 4+ prioritized DNS servers (add, edit, reorder priority, toggle active/inactive, delete), registering/editing/activating/blocking device MACs & 6-digit keys, managing 3 playlist slots (Xtream Codes or M3U URL) per MAC, testing live JSON output, and updating admin password.
    - `admin-panel/README_DEPLOY.md`: 5-step deployment guides for cPanel/shared hosting and Ubuntu Nginx + PHP-FPM + MySQL.
  - **Live Android Admin Sync (`BrandConfig.kt`, `PlaylistModels.kt`, `PlaylistRepository.kt`, `XtreamAuthService.kt`, `LoginViewModel.kt`, `LoginScreen.kt`, `SettingsDialog.kt`)**:
    - Added `AdminConfigResponse` and `AdminPlaylistDto` in `PlaylistModels.kt`.
    - Added reactive runtime DNS pool (`effectiveDnsServersFlow`, `getEffectiveDnsServers()`, `updateRuntimeDnsServers(...)`) in `BrandConfig.kt` while keeping `DNS_SERVERS` intact for `rebrand_client.sh`.
    - Updated `PlaylistRepository.syncFromAdminPanel(mac, key)`: when `BrandConfig.ADMIN_PANEL_URL` is non-empty, calls `${ADMIN_PANEL_URL}/api/get_config.php?mac=...&key=...` via OkHttp/Gson, persists and activates server-returned `dns_servers` into `BrandConfig` across restarts, and syncs the 3 playlist slots when `status == "active"` (preserving clean local-mode fallback when `ADMIN_PANEL_URL` is empty).
    - Updated `XtreamAuthService`, `LoginViewModel`, `LoginScreen`, and `SettingsDialog` to read `BrandConfig.getEffectiveDnsServers()` / `effectiveDnsServersFlow`.
  - Verified all 7 PHP files (`php -l`), bcrypt hash (`password_verify`), and Android build (`./gradlew assembleDebug --no-daemon --offline`, exit code 0, 40 actionable tasks).

- [x] **Release APK Signing & Production Rebrand Pipeline** *(COMPLETED)*
  - **Keystore & Secrets Hygiene (`keystore/plexo-release.jks`, `keystore.properties`, `.gitignore`)**:
    - Generated master RSA 2048 release keystore (`alias = plexo-release`, validity `10,000` days) at `keystore/plexo-release.jks` with credentials stored in `keystore.properties` (both excluded from git via `.gitignore`).
  - **Gradle Release Signing (`app/build.gradle.kts`)**:
    - Added `signingConfigs.create("release")` loading `keystore.properties` safely when present and wired `buildTypes.release` (`isMinifyEnabled = false`) to produce a signed `app/build/outputs/apk/release/app-release.apk`.
  - **1-Click Client Release Rebrand (`scripts/rebrand_client.sh`)**:
    - Defaults to `--build-type release` (running `./gradlew assembleRelease --no-daemon` and outputting `dist/<client_slug>-release.apk`), automatically falling back to `assembleDebug` (`dist/<client_slug>-debug.apk`) if `keystore.properties` / keystore is absent.
  - Verified `./gradlew assembleRelease --no-daemon --offline` (exit code 0, 53 actionable tasks) and `apksigner verify --print-certs app/build/outputs/apk/release/app-release.apk`.

---

## 6. End-to-End Client White-Label Delivery Workflow

1. **Deploy Admin Panel (`admin-panel/`)**:
   - Upload `admin-panel/` to cPanel or Ubuntu Nginx+PHP-FPM (`/var/www/plexo-admin`), import `database.sql`, set DB credentials in `config/db.php`, sign in at `login.php` (`admin` / `admin123`), change the admin password, and configure the client's 4+ DNS URLs.
2. **Generate Signed White-Label Release APK (`scripts/rebrand_client.sh`)**:
   - Run the 1-click rebrand script with the client's app name, `applicationId`, 4 failover DNS servers, hosted Admin Panel URL, and optional PNG logo:
     ```bash
     ./scripts/rebrand_client.sh \
       --name "Client Brand TV" \
       --package "com.clientbrand.iptv" \
       --dns1 "https://dns1.clientpanel.com" \
       --dns2 "https://dns2.clientpanel.com" \
       --dns3 "https://dns3.clientpanel.com" \
       --dns4 "https://dns4.clientpanel.com" \
       --panel "https://admin.clientpanel.com" \
       --logo "/path/to/client_logo.png"
     ```
   - Deliver `dist/client_brand_tv-release.apk` (the script restores the master Plexo template automatically).
3. **Activate Customers & Push Playlists**:
   - Customer launches the TV/Firestick/Mobile app, sees their deterministic **Device MAC + 6-Digit Key**, and taps **Refresh / Sync Playlists** (or shares MAC + Key with the provider).
   - Unknown devices appear in `dashboard.php` as `Pending`; the provider clicks **Activate** and assigns up to **3 IPTV Playlists (Xtream Codes or M3U)** + expiry date. Customer taps **Refresh / Sync Playlists** to pull DNS failover endpoints and playlists instantly.

---

## 7. Current File Tree (All 6 Modules Completed)

```text
iptv-tivimate/
├── .gitignore
├── PROJECT_BLUEPRINT.md
├── build.gradle.kts
├── gradle.properties
├── gradlew
├── gradlew.bat
├── local.properties
├── settings.gradle.kts
├── admin-panel/
│   ├── README_DEPLOY.md
│   ├── dashboard.php
│   ├── database.sql
│   ├── index.php
│   ├── login.php
│   ├── logout.php
│   ├── api/
│   │   └── get_config.php
│   └── config/
│       ├── .htaccess
│       ├── auth.php
│       └── db.php
├── gradle/
│   ├── libs.versions.toml
│   └── wrapper/
│       ├── gradle-wrapper.jar
│       └── gradle-wrapper.properties
├── scripts/
│   └── rebrand_client.sh
└── app/
    ├── build.gradle.kts
    ├── proguard-rules.pro
    └── src/
        └── main/
            ├── AndroidManifest.xml
            ├── java/
            │   └── com/
            │       └── plextech/
            │           └── tvplayer/
            │               ├── MainActivity.kt
            │               ├── TvPlayerApp.kt
            │               ├── config/
            │               │   └── BrandConfig.kt
            │               ├── data/
            │               │   ├── api/
            │               │   │   ├── XtreamAuthService.kt
            │               │   │   └── XtreamCatalogService.kt
            │               │   ├── local/
            │               │   │   ├── AppDatabase.kt
            │               │   │   ├── CatalogDao.kt
            │               │   │   └── Entities.kt
            │               │   ├── model/
            │               │   │   └── PlaylistModels.kt
            │               │   └── repository/
            │               │       ├── CatalogRepository.kt
            │               │       └── PlaylistRepository.kt
            │               ├── player/
            │               │   ├── ExoPlayerManager.kt
            │               │   └── MultiViewPlayerPool.kt
            │               ├── ui/
            │               │   ├── components/
            │               │   │   ├── PinPromptDialog.kt
            │               │   │   ├── PlayerComponents.kt
            │               │   │   └── SettingsDialog.kt
            │               │   ├── screens/
            │               │   │   ├── HomeTvScreen.kt
            │               │   │   ├── LoginScreen.kt
            │               │   │   └── MultiViewScreen.kt
            │               │   └── viewmodel/
            │               │       ├── HomeViewModel.kt
            │               │       └── LoginViewModel.kt
            │               └── util/
            │                   ├── DeviceIdentityManager.kt
            │                   ├── M3uParser.kt
            │                   ├── ParentalControlManager.kt
            │                   └── XmltvEpgParser.kt
            └── res/
                ├── drawable/
                │   ├── ic_app_logo.xml
                │   └── tv_banner.xml
                └── values/
                    ├── strings.xml
                    └── themes.xml
```
