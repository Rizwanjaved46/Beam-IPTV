# Beam IPTV (`v1.0.0`)

Lightweight, landscape-first native Android Xtream Codes IPTV player built with **Kotlin**, **Jetpack Compose**, **OkHttp**, and **Media3 ExoPlayer**.

## What's New in `v1.0.0` (Build `v1`)
- **Immersive Auto-Hide System Bars:** Phone status bar and system navigation bars auto-hide immediately on launch, on window focus, and when exiting PiP (`BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE`).
- **Netflix-Style Player & 4s Auto-Hide:** Seek bar (`#E50914`), video title, transport buttons (`-10s`/Prev, `72.dp` Play/Pause, `+10s`/Next), and bottom actions (`Subtitles`, `Audio`, `Quality`, `PiP`, `Favorite`) auto-hide after 4 seconds of playback (tap to toggle; pauses when paused, seeking, menu open, or on error).
- **Zero-Overlap Player Menus:** `Subtitles`, `Audio`, and `Quality` popovers open cleanly above the seek bar with click interception so taps don't bleed through to the video.
- **Auto-Hiding Brightness & Volume Sliders:** Left **Brightness (`BRI`)** slider adjusts window brightness (restoring original brightness on exit) and right **Volume (`VOL`)** slider controls `STREAM_MUSIC`, both fading out with the player controls.

## Key Features
- **Strict Native IPTV Networking (`IptvHttp.kt`):** Direct OkHttp + Media3 ExoPlayer connection for both `http://` and `https://` servers using player-style User-Agents (`IPTVSmartersPro`, `XCIPTV`, `okhttp`, `VLC`, `Dalvik`), persisted across restarts, with **IPv4-first DNS** and no WebView/browser routing.
- **Live TV:** 4-column poster grid → inline split preview player (releases previous player before opening the next channel for `max_connections: 1` accounts) → fullscreen player. Defaults to **MPEG-TS (`.ts`)**.
- **Movies & Series:** `2:3` poster grid with rating badges and favorite hearts. Clicking opens Netflix-style detail pages (plot, cast, director, seasons & episodes).
- **Navigation & Search:** Scrollable navigation rail (Settings pinned at bottom), vertical scrollable category sidebar with live `Search in categories`, and Favorites across Live TV, Movies, and Series.
- **Native Android PiP:** Immersive fullscreen with `Channels ▾` dropdown (Live TV), seeking (VOD/Series), `CC`, `Audio`, `Quality` & `Aspect`, Favorite toggle, 5× auto-reconnect, and **native Android 12–15 Picture-in-Picture** (`Rational(16, 9)`, `setAutoEnterEnabled(true)`, `setSeamlessResizeEnabled(true)`). No `SYSTEM_ALERT_WINDOW` overlay permission is requested.
- **Account Profile & Settings:** Editable Account Profile modal (Save & Refresh in place), Refresh DB tab (sequential sync + 7-day auto-refresh toggle), System/Light/Dark/AMOLED themes, 5 accent swatches, Dynamic colour, and About section with dynamic version & GitHub links.

## Build
Builds automatically via GitHub Actions (`.github/workflows/build-apk.yml`, Gradle `8.10.2`, JDK `17`, `compileSdk = 35`, `targetSdk = 35`, `minSdk = 24`, `versionCode = 1.0`, `versionName = "1.0.0"`).

Developer: **Rizwan Javed** · [github.com/Rizwanjaved46](https://github.com/Rizwanjaved46)
