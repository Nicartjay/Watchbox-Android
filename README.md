<div align="center">
  <img src="docs/assets/watchbox-icon.png" alt="WatchBox app icon: brown cardboard box with orange tape, play symbol, and 見箱 stamp" width="104">

  <h1>WatchBox for Android</h1>

  <p><strong>見箱</strong> — a native anime, movie, and series client for Android phones, foldables, tablets, and TV.</p>

  <p>
    <a href="https://github.com/Nicartjay/Watchbox-Android/releases/latest"><img src="https://img.shields.io/github/v/release/Nicartjay/Watchbox-Android?style=for-the-badge&label=Release&color=FF5A22&logo=github" alt="Latest Release"></a>
    <a href="https://github.com/Nicartjay/Watchbox-Android/releases"><img src="https://img.shields.io/github/downloads/Nicartjay/Watchbox-Android/total?style=for-the-badge&color=FF5A22&logo=android&logoColor=white" alt="Downloads"></a>
    <a href="https://github.com/Nicartjay/Watchbox-Android/stargazers"><img src="https://img.shields.io/github/stars/Nicartjay/Watchbox-Android?style=for-the-badge&color=FF5A22&logo=github" alt="Stars"></a>
    <a href="LICENSE"><img src="https://img.shields.io/github/license/Nicartjay/Watchbox-Android?style=for-the-badge&color=FF5A22" alt="License"></a>
    <a href="https://github.com/Nicartjay/Watchbox-Android/issues"><img src="https://img.shields.io/github/issues/Nicartjay/Watchbox-Android?style=for-the-badge&color=FF5A22&logo=github" alt="Issues"></a>
  </p>

  <p>
    <a href="#%EF%B8%8F-get-the-app"><img src="https://img.shields.io/badge/Android-3DDC84?style=for-the-badge&logo=android&logoColor=white" alt="Android"></a>
    <a href="#%EF%B8%8F-get-the-app"><img src="https://img.shields.io/badge/Android_TV-8B5E3C?style=for-the-badge&logo=youtube&logoColor=white" alt="Android TV"></a>
    <a href="#-build--tech-stack"><img src="https://img.shields.io/badge/Kotlin-7F52FF?style=for-the-badge&logo=kotlin&logoColor=white" alt="Kotlin"></a>
    <a href="#-build--tech-stack"><img src="https://img.shields.io/badge/Jetpack_Compose-4285F4?style=for-the-badge&logo=jetpackcompose&logoColor=white" alt="Jetpack Compose"></a>
  </p>

  <p>
    <a href="#-overview"><strong>Overview</strong></a> ·
    <a href="#%EF%B8%8F-get-the-app"><strong>Get the app</strong></a> ·
    <a href="#-first-run"><strong>First run</strong></a> ·
    <a href="#-features"><strong>Features</strong></a> ·
    <a href="#%EF%B8%8F-downloads--casting"><strong>Downloads &amp; Casting</strong></a> ·
    <a href="#-build--tech-stack"><strong>Build</strong></a> ·
    <a href="#-faq"><strong>FAQ</strong></a> ·
    <a href="#-license"><strong>License</strong></a>
  </p>
</div>

---

## 🎬 Overview

WatchBox is a native Android streaming & library client built with Kotlin and Jetpack Compose. All content comes from **user-installed Aniyomi-compatible extensions** — WatchBox ships no built-in sources, no default repositories, and hosts no media.

| 📱 Mobile & Foldables | 📺 Tablets & Android TV | 🎨 Multi-Color Palettes | ⬇️ Offline & Cast |
|---|---|---|---|
| Touch-first UI + crease-aware & tabletop foldable layouts | Dedicated Leanback TV & tablet flavor with D-pad focus | Color Hunt popular palettes + custom palette editor | Media3/FFmpeg downloads + Chromecast & DLNA |

---

## ⬇️ Get the app

Grab the latest release from **[GitHub Releases](https://github.com/Nicartjay/Watchbox-Android/releases/latest)**. Four APKs ship per release — pick by **device type** and **CPU architecture**:

| APK | Best for |
|---|---|
| 📱 `watchbox-X.Y.Z-arm64-v8a.apk` | Modern phones & foldables (64-bit ARM) |
| 📱 `watchbox-X.Y.Z-armeabi-v7a.apk` | Older 32-bit phones |
| 📺 `watchbox-X.Y.Z-tv-arm64-v8a.apk` | **Tablets**, Android TV, Google TV, TV boxes (64-bit) |
| 📺 `watchbox-X.Y.Z-tv-armeabi-v7a.apk` | Older 32-bit TV boxes |

**Requirements:** Android 7.0 (API 24)+ on ARM (`targetSdk` 36). Both builds use separate package names and can be installed side by side. WatchBox checks GitHub Releases daily and updates itself via **Settings → About**.

---

## 🚀 First run

WatchBox ships with **no extension repository** preloaded. Add your own in seconds:

1. Tap an `aniyomi://add-repo?url=...` deep link, **or**
2. Paste a repository URL (root or `index.min.json`) in **Settings → Extensions**.

Multiple repositories can be added and toggled independently.

---

## ✨ Features

| Area | Highlights |
|---|---|
| 🏠 **Home** | Full-bleed spotlight carousel, Continue Watching, My List, Featured shelf, quick source filter strip, and per-source shelves |
| 📄 **Detail** | Seamless scroll-morphing title logo, hero trailers, studio logos, season & 50-episode blocks, reviews, where-to-watch, and TMDB enrichment |
| ▶️ **Player** | Media3/ExoPlayer (HLS, DASH, progressive), quality/audio/subtitle/speed pickers, AniSkip & IntroDB auto-skip, gesture brightness/volume/seek, 2× hold-to-speed, tabletop foldable stage |
| 🎨 **Themes** | 11 curated 4-color palettes from Color Hunt Popular plus a **Custom Palette Editor** with HSV sliders, hex input, live preview, and one-paste Color Hunt URL import |
| 📐 **Foldables** | Jetpack WindowManager posture detection, vertical hinge-aware 2-column grids, responsive filter drawers, and half-open tabletop playback |
| 🔍 **Browse & Search** | Multi-source or per-source search with recent history, source filters, language chips, and in-app WebView for Cloudflare verification |
| 📚 **Library & Storage** | My List, Continue Watching, History timeline, grouped Offline Downloads, storage breakdown bar, and granular cache cleanup |
| 📱 **Short/Reels** | Dedicated portrait player, swipe navigation, one-tap & batch downloads for `Arvin-*` short-drama providers |

<details>
<summary><b>📺 Android TV &amp; Tablet Build</b></summary>

<br>
<img src="docs/assets/watchbox-banner.png" alt="WatchBox Android TV launcher banner" width="380">

- Leanback launcher banner, expanding left navigation rail, focus-following backdrops, and 16:9 cards
- Full D-pad navigation, voice search, accelerating timeline scrubbing, auto-focused Skip button, and remote media keys
- Touch tablets running the TV APK still get portrait playback for Short/Reels providers

</details>

---

## ⬇️ Downloads & Casting

### Offline Downloads
- **Progressive (MP4/MKV)** downloads use **Media3** (supports pause, resume, and app restarts).
- **HLS / DASH / proxied streams** use **FFmpeg** (remuxed to Matroska with subtitles; supports cancel & retry).
- Supports SD card / external storage volumes, Wi-Fi-only transfers, configurable concurrency (1–5), and bulk deletion.

### Casting
- **Chromecast** (`CC1AD845`, requires genuine Google Play Services) and **DLNA/UPnP** in one unified picker, plus Web Video Caster hand-off.
- A built-in local HTTP proxy relays streams requiring custom headers (like `Referer`), rewrites HLS manifests, and converts subtitles (WebVTT for Cast, SRT for DLNA).

---

## 🛠 Build & Tech Stack

**Requires:** JDK 17+ and Android SDK (platform 36).

```bash
git clone https://github.com/Nicartjay/Watchbox-Android.git
cd Watchbox-Android
echo "sdk.dir=$HOME/Library/Android/sdk" > local.properties

# Debug APKs (mobile or tv)
./gradlew :app:assembleMobileDebug
./gradlew :app:assembleTvDebug

# Unit tests
./gradlew :app:testMobileDebugUnitTest :app:testTvDebugUnitTest
```

<details>
<summary><b>Extensions ABI, Release Builds &amp; Project Layout</b></summary>

- **Aniyomi Extension Runtime (lib 12–16):** Extensions link dynamically against `eu.kanade.tachiyomi.*` plus okhttp 5.3.2, rxjava 1.3.8, jsoup 1.22.1, Injekt, and `androidx.preference`. Never rename ABI classes; verify with `python3 tools/verify-extension-abi.py` and `python3 tools/verify-release-abi.py <release.apk>`.
- **Releases:** Pushing a `v*` tag runs `.github/workflows/release.yml`, building, verifying, signing (with `release.jks` or CI secrets), and publishing all 4 split APKs.
- **Stack:** Kotlin 2.1 · Jetpack Compose · Material 3 · Navigation-Compose · Media3 1.6 · ffmpeg-kit · Ktor · Coil · DataStore · Jetpack WindowManager · Cast SDK.

```text
app/src/
├── main/kotlin/
│   ├── eu/kanade/tachiyomi/     # Extension ABI (do not rename)
│   └── space/nicart/watchbox/   # cast, core/ui, data, domain, download, extension, ui
├── mobile/kotlin/               # Phone & foldable entry point
└── tv/kotlin/                   # Android TV & tablet screens + Leanback banner
```

</details>

---

## ❓ FAQ

- **Does WatchBox host content?** No — everything comes from third-party extensions and repositories you add yourself.
- **Which APK should I install?** Phones/foldables: `watchbox-X.Y.Z-arm64-v8a.apk`. Tablets/TV: `watchbox-X.Y.Z-tv-arm64-v8a.apk`.
- **Why is a source failing or asking for Cloudflare?** Tap **Open WebView** (or the globe icon) to complete verification in the shared in-app browser, then tap **Done / Retry**.
- **Can I play downloads offline?** Yes — completed downloads play directly from disk with no network or extension call.

---

## ⚠️ Disclaimer & 📜 License

WatchBox is a client interface only. It ships no sources and is not affiliated with any third-party extension or content host. Installing extensions runs third-party code in-process — only use repositories you trust.

Licensed under **[GNU GPL-3.0](LICENSE)**.

**Credits:** [NuvioMobile](https://github.com/NuvioMedia/NuvioMobile) (GPL-3.0 design foundation) · [Aniyomi](https://github.com/aniyomiorg/aniyomi) (extension ABI compatibility) · [Color Hunt](https://colorhunt.co/) (curated palettes) · JetBrains Sans · [TMDB](https://www.themoviedb.org/) · [AniSkip](https://github.com/aniskip) · [IntroDB](https://introdb.app/).

<div align="center">
  <br>
  <a href="https://github.com/Nicartjay/Watchbox-Android">⭐ Star the repo</a> ·
  <a href="https://github.com/Nicartjay/Watchbox-Android/releases/latest">⬇️ Download</a> ·
  <a href="https://github.com/Nicartjay/Watchbox-Android/issues">🐛 Report an issue</a>
</div>
