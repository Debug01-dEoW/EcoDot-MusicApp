<div align="center">

<img src="docs/ecodot-logo.png" alt="EcoDot Logo" width="116" height="116" />

# EcoDot 1.37v

**A native 120Hz Android music and video player built around real-time collaborative Jam rooms, studio-grade audio DSP, expressive Material 3 design, and privacy-first accounts.**

**Created and maintained by [Debug01-dEoW (Deep)](https://github.com/Debug01-dEoW)**

[![Version](https://img.shields.io/badge/Release-EcoDot%201.37v%20(Build%2046)-10B981?style=for-the-badge&logo=android&logoColor=white)](https://github.com/Debug01-dEoW/EcoDot-MusicApp/releases/tag/v1.37)
[![Kotlin](https://img.shields.io/badge/Kotlin-2.2.10-7F52FF?style=for-the-badge&logo=kotlin&logoColor=white)](https://kotlinlang.org/)
[![Jetpack Compose](https://img.shields.io/badge/Jetpack%20Compose-Material%203-4285F4?style=for-the-badge&logo=jetpackcompose&logoColor=white)](https://developer.android.com/jetpack/compose)
[![Android](https://img.shields.io/badge/Android-7.0%2B%20(API%2024--37)-3DDC84?style=for-the-badge&logo=android&logoColor=white)](https://developer.android.com/)
[![License](https://img.shields.io/badge/License-MIT-F59E0B?style=for-the-badge)](LICENSE)

[**Download Latest APK (`EcoDot.1.37v.apk`)**](https://github.com/Debug01-dEoW/EcoDot-MusicApp/releases/download/v1.37/EcoDot.1.37v.apk) · [**Releases**](https://github.com/Debug01-dEoW/EcoDot-MusicApp/releases) · [**Architecture**](#architecture) · [**Build from Source**](#build-from-source) · [**Support ☕**](#support-development)

</div>

---

## Overview

EcoDot is a standalone Android music and music-video player engineered with **Kotlin**, **Jetpack Compose**, and **Media3 ExoPlayer** for smooth 120Hz responsiveness, rich offline caching, acoustic audio tuning, and real-time social listening.

- **Latest Release:** `EcoDot 1.37v` (`Build 46`, Mandatory Update)
- **Package Size:** `15.27 MiB` (`16,008,659` bytes, R8-minified & resource-shrunk)
- **Minimum Android Version:** Android 7.0 (`API 24`), targeting `API 37`
- **Support:** `ecodothelpdesk@gmail.com`

---

## Key Features

### Real-Time Friends & Collaborative Jam Rooms
- **WebSocket Jam Sync (`JamRoomDO` + `JamRealtimeClient`):** Powered by a SQLite-backed **Cloudflare Durable Object** WebSocket hub. Track changes, play/pause, seeks, queue changes, skip votes, kicks, and host transfers sync in real time with **zero Firestore polling reads while connected** and automatic exponential-backoff fallback polling if a connection drops.
- **Collaborative Shared Queue:** Any listener in a Jam can add songs (one-tap current playing track or live search), upvote what plays next (sorted by votes, then time added), and remove their own additions.
- **Vote-to-Skip & Host Controls:** Hosts can skip immediately to the highest-voted track; listeners cast `Skip x/y` votes that auto-advance once the threshold is reached. Member rows show **live online dots**, `HOST` badges, and host-only **Make host** and **Remove (Kick)** actions with confirmation dialogs. Kicked members cannot rejoin the same room code.
- **Verified-Account Social Protection:** Only verified Google or email accounts (`email_verified == true`) can send friend requests, host a Jam, or invite friends to a Jam. Guest sessions remain blocked from social writes, and unverified signed-in accounts see a guided verification banner while retaining the ability to join a friend's room code.
- **Global `@username` Discovery:** Search listeners worldwide using strict, zero-PII public handles (`3–24` letters, digits, and internal underscores only; 14-day cooldown on changes). Real names, emails, cities, and postal codes are never exposed to other users.

### Push Notifications & Dedicated Inbox
- **Background FCM Delivery:** Uses **Firebase Cloud Messaging (HTTP v1)** dispatched through the Cloudflare Worker so **Friend Requests**, **Jam Invites**, and 6-hour-throttled **Friend-Online Vibe Alerts** wake devices even when EcoDot is closed.
- **Security-Checked Dispatch:** The Worker verifies the caller's Firebase ID token and checks actual Firestore friendship/Jam membership before sending any push, and automatically deletes invalid/unregistered FCM tokens.
- **Persistent Notifications Center (`NotificationsScreen`):** Tracks updates, backup statuses, daily discovery picks, support notes, and live social invites with unread badge counts, inline **Accept / Decline** friend requests, **Join** Jam buttons (double-tap guarded), and mark-read/clear actions.

### Audio Engine & Headphone Tuning
- **10-Band Equalizer & 8,850 AutoEq Profiles:** Built-in parametric/graphic tuning with an extensive searchable database of headphone, IEM, and TWS correction profiles (`AutoEqRepository`).
- **64-Bit PCM Studio DSP & Volume Normalization:** High-precision processing across phone speakers, wired headphones, USB DACs, and Bluetooth audio, paired with ReplayGain-style loudness normalization.
- **Dual-Deck AutoMix & DJ Crossfade:** Equal-power dual-player transitions with `CrossfadeFilterAudioProcessor` frequency sweeps, beat-aware blending, and SponsorBlock outro/skip segment support.
- **Offline Caching & Gapless Playback:** Persistent cache manager engineered for instant offline playback and smooth continuous album transitions.
- **Playback Speed & Pitch Controls:** Presets for `Normal`, `Slowed`, `Chill`, `Nightcore`, and `Fast 1.5x` (`0.5x–2.0x`), plus live **±100 ms lyrics sync offset**.
- **Live Audio Telemetry:** Real-time bitrate (`kbps`) and sample rate (`kHz`) reporting inside the player.

### Interface, Player Styles & Personalization
- **Dynamic 120Hz Compose UI:** Hardware high-refresh-rate selection, isolated per-frame progress reads to avoid unnecessary recompositions, adaptive **Greyscale (Default)** AMOLED theme, dynamic color palettes, and configurable **Liquid Glass** (clear-to-tinted slider) or clean solid **Matte** surfaces.
- **Dynamic Home Feed:** Automatically adapts sections and recommendations based on time of day, day of week, selected content country, and global or regional festivals/events.
- **Two Signature Now Playing Styles:**
  - **Material Cube *(Default)*:** Expressive, foldable- and tablet-responsive layout with dynamic blurred backdrops, looping background video canvas, custom full-screen lyrics, and clean action sheets.
  - **Apple Music:** Dynamic artwork mesh backdrop with frosted translucency, inline synced lyric teaser, interactive system volume bar, live audio telemetry, and dedicated **Queue** & **Lyrics** tabs.
- **Word-Synced Lyrics, Romanization & Share Cards:** Smoothly scrollable synced lyrics with non-Latin script Romanization and customizable 3D/matte lyric share cards (`Sakura`, `Midnight`, `Celestial`, `Journal`, `Aura`).
- **Borderless Homescreen Widget:** Resizable Material widget whose background adapts dynamically to the active song artwork, with direct Play/Pause, Previous, Next, and Like controls.
- **Brand Intro & Selectable Launcher Icons:** Prism logo intro seamlessly fading into the full watermark-free splash video, plus switchable launcher icons (`Prism`, `Aura`, `Crystal`, `Mono`).
- **Playlist Import & Acoustic Recognition:** Import external playlists (`SpotifyImportScreen`) and identify nearby songs (`ShazamSignature` / `SongRecognizer`).

---

## Security & Privacy Model

- **Zero-PII Public Directory:** Global search (`publicProfiles/{usernameLower}`) stores only `@username`, optional HTTPS avatar URL, online flag, last-active timestamp, and top music tastes.
- **Private Advanced Profile:** First name, last name, actual country, city, and pincode live in owner/admin-only `users/{uid}/private/details` — never shown on your Profile header, friends list, or Jam rooms, and kept separate from Home content region preferences.
- **New-Device 2FA & Bot Defense:** Random install-scoped UUID hash (no IMEI, serial number, or phone model leaks) verified via Cloudflare Worker using Google JWKS RS256 ID token verification, 6-digit CSPRNG email OTPs (5-minute TTL, rate limits, attempt lockout), optional Turnstile bot checks, and HMAC-signed one-tap *"Not Me — Revoke Device"* email links.
- **Strong Account & Password Policy:** 10+ character minimum requiring uppercase, lowercase, and special characters; automatic GZIP + chunked cross-device cloud library sync for verified accounts; hidden admin-only account keys generated strictly for Google sign-ins.
- **Strict Cloud Firestore Security Rules:** Enforces non-anonymous access across social collections, verified-account requirements for invites/hosting, owner-only FCM token storage, immutable room metadata, delta-aware list validation (staying safely beneath Firestore's 1,000-expression limit), and server-side `REQUEST_TIME` commits so device clock skew cannot trigger false HTTP `403` errors.

---

## Architecture

EcoDot separates UI, domain logic, audio playback, durable storage, and real-time cloud infrastructure into clean layers:

```mermaid
flowchart TB
    UI["Jetpack Compose UI (Material 3, 120Hz)<br/>Home · Search · Library · Friends & Jam · Notifications · Profile · EQ · Settings"]
    VM["ViewModels & State<br/>MusicViewModel · HomeViewModel · SearchViewModel · AlbumViewModel · ArtistViewModel"]
    DATA["Repositories & Local Storage<br/>MusicRepository · Room (EcoDotDatabase) · Preferences · NotificationInboxStore"]
    PLAY["Media3 Playback & DSP<br/>EcoDotSessionService · Dual-Deck AutoMix · Studio DSP · AutoEq · CacheManager"]
    REMOTE["Remote & Media Services<br/>NewPipeExtractor · StreamResolver · LyricsRepository · SponsorBlock"]
    FB["Firebase (Spark Tier)<br/>Auth · Cloud Firestore REST v1 · Strict Rules · FCM Tokens"]
    CF["Cloudflare Worker (Free Tier)<br/>Durable Object WebSockets (JamRoomDO) · FCM HTTP v1 Push · Email OTP & 2FA"]

    UI --> VM
    VM --> DATA
    VM --> PLAY
    DATA --> REMOTE
    DATA --> FB
    VM --> CF
    PLAY --> REMOTE
    CF <--> FB
```

> **Design Note:** Cloud Firestore uses the official **REST API v1** with Firebase Auth Bearer tokens rather than `firebase-firestore` Android SDK to avoid transitive `protobuf-javalite` vs `protolite-well-known-types` conflicts with `NewPipeExtractor`. Real-time Jam synchronization runs directly over OkHttp WebSockets to Cloudflare Durable Objects, while `firebase-messaging` handles background push delivery cleanly with zero conflicts.

---

## Project Structure

```text
EcoDot-MusicApp/
├── version.json                          # Remote OTA update manifest (Build 46 / 1.37v)
├── firestore.rules                       # Deployed Cloud Firestore security rules
├── firebase.json                         # Firebase project configuration
├── releases/
│   └── EcoDot 1.37v.apk                  # Single official signed release APK
├── cloudflare-worker/
│   ├── wrangler.toml                     # Worker, KV (OTP_STORE) & Durable Object (JAM_ROOMS) config
│   └── src/
│       ├── index.ts                      # HTTP router, WebSocket upgrade & /health
│       ├── auth.ts                       # RS256 Firebase ID token verification (Google JWKS)
│       ├── jamRoom.ts                    # Durable Object WebSocket hub (Hibernation API)
│       ├── push.ts                       # Verified FCM HTTP v1 push sender (OAuth2 via Web Crypto)
│       ├── email.ts                      # Brevo / Resend transactional security emails
│       └── turnstile.ts                  # Optional Cloudflare Turnstile bot verification
└── app/src/main/
    ├── assets/version.json               # Offline fallback manifest
    ├── res/raw/splash_screen.mp4         # Cleaned watermark-free splash intro video
    └── java/com/example/ecodot/
        ├── EcoDotApplication.kt & MainActivity.kt
        ├── data/
        │   ├── local/{dao,database,entities,prefs}/
        │   ├── remote/                   # SocialBackendManager, JamRealtimeClient, PushNotificationClient,
        │   │                             # FirebaseBackendManager, SecurityWorkerClient, YouTube & Lyrics
        │   └── repository/               # MusicRepository
        ├── domain/{model,repository,usecase}/
        ├── notifications/                # EcoDotMessagingService, NotificationInboxStore, Scheduler, Content
        ├── playback/                     # EcoDotSessionService, AutoMix, Studio DSP, AutoEqRepository, Cache
        ├── recognition/                  # ShazamSignature, SongRecognizer
        ├── widget/                       # Borderless dynamic homescreen widget provider
        ├── ui/
        │   ├── components/               # Reusable Material 3 controls, Liquid Glass, Splash, UpdateDialog
        │   ├── components/player/        # MaterialCubeStyleContent, AppleMusicStyleContent, Lyrics & Sheets
        │   ├── screens/                  # Home, Search, Library, FriendsJam, Notifications, AdvancedProfile,
        │   │                             # Profile, Equalizer, CachedSongs, PlaylistDetail, Settings, etc.
        │   ├── theme/                    # Theme tokens, typography, icons & dynamic backdrops
        │   └── viewmodel/                # MusicViewModel & feature ViewModels
        └── util/                         # AppUpdateManager, AppIconManager, AvatarCropMath, NetworkMonitor
```

---

## Installation & Updates

1. Download [**`EcoDot.1.37v.apk`**](https://github.com/Debug01-dEoW/EcoDot-MusicApp/releases/download/v1.37/EcoDot.1.37v.apk) from the latest GitHub Release.
2. Allow **Install unknown apps** for your browser or file manager (**Android 7.0 / API 24+**).
3. If Play Protect prompts **"Scan app before install"**, tap **Scan app** and proceed once it reports **No threats found**.
4. **Upgrading from `1.27v`–`1.36v` / `1.37v (Build 45)`:** Installs seamlessly in-place with all data preserved (signed with release cert `SHA-256: 0B:8A:F1:49:63:A1:71:7E:F0:50:2A:CC:B1:6A:9E:80:50:F6:5D:11:11:0B:33:63:E5:9E:6A:5B:03:D4:9D:9E`).
5. **Upgrading from `1.26v`:** Uninstall `1.26v` once before installing `EcoDot 1.37v`, as `1.26v` used a debug signature.

---

## Build from Source

### Prerequisites
- Android Studio / JDK 17–21 & Android SDK (`API 37`)
- Node.js 20+ *(only needed for the Cloudflare Worker or Firestore Emulator tests)*
- Firebase project (`google-services.json` placed in `app/`, never committed if private)

### Android App
```bash
git clone https://github.com/Debug01-dEoW/EcoDot-MusicApp.git
cd EcoDot-MusicApp

# Run unit tests
./gradlew :app:testDebugUnitTest

# Build R8-minified release APK (uses keystore.properties if present)
./gradlew :app:assembleRelease
```

### Cloudflare Worker (`cloudflare-worker/`)
```bash
cd cloudflare-worker
npm install
npm run typecheck
npx wrangler deploy
```

Required Wrangler secrets (configured via `npx wrangler secret put <NAME>`, never committed):
- `BREVO_API_KEY` *(or `RESEND_API_KEY`)* — transactional security emails & OTPs
- `REVOKE_HMAC_SECRET` — signs one-tap device revocation links
- `FCM_SERVICE_ACCOUNT_JSON` — compressed single-line Firebase service account JSON for FCM HTTP v1 pushes
- `TURNSTILE_SECRET_KEY` *(optional)* — server-side Cloudflare Turnstile bot verification

### Firestore Rules
```bash
# Dry-run validation
npx firebase-tools deploy --only firestore:rules --dry-run

# Deploy live
npx firebase-tools deploy --only firestore:rules
```

---

## Support Development

EcoDot is free and ad-free. If you enjoy using it and want to support ongoing development, hosting, and future releases, you can chip in via **FamPay UPI (`8799114016@fam`)** or the [**Support Page**](https://debug01-deow.github.io/EcoDot-MusicApp/):

| Tier | Amount | Link |
| :--- | :--- | :--- |
| Buy me Chai | ₹13 | [Support via UPI](https://debug01-deow.github.io/EcoDot-MusicApp/) |
| Buy me Coffee | ₹29 | [Support via UPI](https://debug01-deow.github.io/EcoDot-MusicApp/) |
| Buy me Latte | ₹49 | [Support via UPI](https://debug01-deow.github.io/EcoDot-MusicApp/) |
| Buy me Lunch | ₹99 | [Support via UPI](https://debug01-deow.github.io/EcoDot-MusicApp/) |

---

## Disclaimer & License

- EcoDot is an independent project created for personal listening and software engineering research. All third-party names, audio metadata, and trademarks belong to their respective owners.
- Built with **Kotlin**, **Jetpack Compose**, **Media3**, **Koin**, **Room**, **OkHttp**, **Cloudflare Workers & Durable Objects**, and **Firebase**.
- Released under the **MIT License** — see [LICENSE](LICENSE) for full details.

---

<div align="center">

### **Developed by [Debug01-dEoW (Deep)](https://github.com/Debug01-dEoW)**

Questions or bug reports: `ecodothelpdesk@gmail.com`

</div>
