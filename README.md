<p align="center">
  <img src="assets/shibma-launcher-logo.jpg" width="148" alt="Shibma Launcher Logo" />
</p>

# Shibma Launcher

**A fast, modern home screen for Android TV & Smart TV boxes — built to look amazing even on older, low-memory boxes.**

[![Download Latest APK](https://img.shields.io/badge/Download-Latest%20APK-38bdf8?style=for-the-badge&logo=android&logoColor=white)](https://github.com/Shibmagit/shibma-launcher/releases/latest/download/Shibma-Launcher.apk)
[![Release](https://img.shields.io/github/v/release/Shibmagit/shibma-launcher?style=for-the-badge&color=0ea5e9)](https://github.com/Shibmagit/shibma-launcher/releases/latest)
[![Android](https://img.shields.io/badge/Android-7.0%20to%2015%2B-10b981?style=for-the-badge)](#technical-details-for-developers--power-users)

Shibma Launcher gives your TV a clean, smooth glass home screen with animated backgrounds, easy app organization, a built-in TV app store, and full customization — without breaking your TV's original launcher or Live TV.

---

## Screenshots

<p align="center">
  <img src="screenshots/shibma-launcher-01-home.png" width="48%" alt="Shibma Launcher Home" />
  <img src="screenshots/shibma-launcher-02-apps.png" width="48%" alt="Shibma Launcher Apps" />
</p>
<p align="center">
  <img src="screenshots/shibma-launcher-03-store.png" width="48%" alt="Shibma Store" />
  <img src="screenshots/shibma-launcher-04-studio.png" width="48%" alt="Theme Studio" />
</p>
<p align="center">
  <img src="screenshots/shibma-launcher-05-tools.png" width="48%" alt="Shibma Utilities" />
  <img src="screenshots/shibma-launcher-06-controls.png" width="48%" alt="Control Center" />
</p>

---

## Download & Install

1. Download **[Shibma-Launcher.apk](https://github.com/Shibmagit/shibma-launcher/releases/latest/download/Shibma-Launcher.apk)**.
2. Install it on your Android TV or TV box (via USB drive, file manager, or Send Files to TV).
3. Open **Shibma Launcher** and follow the quick first-time setup guide.
4. Your TV's original launcher and Live TV stay **completely untouched** — you can switch back anytime from the launcher settings.

*(Future updates install right over your existing app and can be checked directly inside **Shibma Store** or **Control Center**.)*

---

## Main Features (`v2.0.0`)

- **Works on Almost Any TV or Box:** Runs smoothly on older **1 GB RAM / 720p** boxes all the way up to modern **4K Google TV**, **Nvidia Shield**, **Sony**, **TCL**, **Hisense**, **Xiaomi**, and **Fire TV** (sideload). Automatically adjusts its effects to match your TV's speed.
- **8 Stock Nature & Wildlife Wallpapers:** Built-in copyright-free `1280×720` photography — *Misty Alps*, *Emerald Forest*, *Hidden Falls*, *Savanna Dusk*, *Snow Leopard*, *Bengal Tiger*, *Forest Stag*, and *Humpback Whale* — ready offline for both Home and Screensaver (plus custom photos and 4 illustrated scenes).
- **Gorgeous Animated Backgrounds:** Choose from **8 living motion themes** — *Liquid Caustics*, *Aurora Borealis*, *Molten Silk*, *Rain on Glass*, *Cosmic Nebula*, *Iridescent Film*, *Sunset Ocean*, and *Hearth Embers*.
- **Sleek Liquid Glass Design:** Floating frosted panels, smooth animated focus glow that follows your remote, crisp rounded app cards, and a polished Control Center panel.
- **9 Ready-Made Themes + Full Customization:** Switch instantly between *Shibma Liquid Glass*, *Aurora Glass*, *Cinema Amber*, *Frosted Obsidian*, *Shibma Minimal*, *Google TV Inspired*, *Apple TV Inspired*, *Cyberpunk*, and *AMOLED Dark*. Tweak colors, blur, glass look, screen edges, icons, and layouts inside **Theme Studio** — and reset any individual setting anytime.
- **Easy App Organization:** Pin your favorite apps to the top row, see recently used apps below it, hide clutter, make folders, sort apps, and jump right into **Live TV** or HDMI/AV inputs from one place.
- **Built-In Shibma Store:** Browse and install useful TV apps right from your TV, check for updates automatically (even without updating the launcher), or install APKs from a USB drive or your phone using a QR code.
- **Everyday Smart TV Extras:**
  - **Profiles** for *Family*, *Kids*, *Guest*, or custom users
  - **Screensaver** (clock, weather & peaceful motion backgrounds)
  - **Voice Search** and **Weather** for any city (`°C` or `°F`)
  - **Now Playing** mini bar when music or media plays
  - **Built-in File Manager**, **Auto Day/Night schedule**, and **Backup & Restore**
- **Made for Remotes & Air Mice:** Navigate effortlessly with any standard TV remote, mouse, or the companion **[CARO TV Remote](https://github.com/Shibmagit/caro-tv-remote)** app (including Air Mouse aiming and Hold & Drag).
- **Safe by Design:** Never deletes or disables your TV's built-in launcher or manufacturer services, and includes a built-in Safe Mode recovery screen if anything ever goes wrong.

See [CHANGELOG.md](CHANGELOG.md) for full release notes.

---

## Companion Remote

Pair Shibma Launcher with **[CARO TV Remote](https://github.com/Shibmagit/caro-tv-remote)** on your Android phone for fast Wi-Fi/Bluetooth/IR control, voice typing, sideways scrolling, and Air Mouse pointing.

---

## Technical Details (For Developers & Power Users)

Everything below covers architecture, rendering tiers, hardware compatibility, TV input APIs, store catalog format, and documentation links.

### Compatibility Matrix
- **Android Version:** Android 7.0 (`API 24`) through Android 15/16 (`targetSdk 35`)
- **Displays:** `1280×720`, `1920×1080`, `3840×2160` with configurable overscan safe-area margin (`0–48 dp`)
- **3-Tier Hardware Auto-Tuning:**
  - `LITE` (`≤ 1.2 GB RAM`): low-overhead cached glass textures, reduced shader resolution & FPS cap, bounded image caching
  - `BALANCED` (`1.5–2.5 GB RAM`): live backdrop frosted blur, interactive lighting, 3D card tilt
  - `FLAGSHIP` (`3 GB+ RAM`): full shader resolution (`0.78×`), high FPS caps (`up to 60 FPS`), full AGSL optical refraction on supported OS versions
- **OEM Preservation & Recovery:** Registers as a standard `HOME` activity without disabling or modifying OEM launchers or vendor TV services. Includes `configChanges` stability, OEM Home-switching guides, and `CrashRecoveryGuard` safe mode.

### Rendering, Glass & Shader Engine
- **OpenGL ES 2.0 Shaders (`ShaderBackdropView` + `ShaderLibraryGlsl`):** 8 procedural real-life GLSL shaders (*Liquid Caustics*, *Aurora Borealis*, *Molten Silk*, *Rain on Glass*, *Cosmic Nebula*, *Iridescent Film*, *Sunset Ocean*, *Hearth Embers*) with adaptive render scale (`0.32×–0.78×`), FPS caps (`15 / 20 / 30 / 60`), focus-reactive light pools, and graceful fallback on unsupported GPUs.
- **Liquid Glass Engine:**
  - Real-time `1/4` scale frosted backdrop capture with `BitmapShader`
  - 3-spring `LiquidPillMotion` navigation lens (`+9 dp` magnifying pill)
  - Corner caustics and directional specular rims on `API 24–32`
  - Circular-bevel AGSL `RuntimeShader` refraction with 6-band chromatic dispersion on `API 33+`
  - 3D focus tilt on `BALANCED` / `FLAGSHIP` tiers and cached hover overlays to prevent Control Center air-mouse lag

### System Integrations & Remote Catalog
- **Live TV & Inputs:** Auto-discovers **HDMI / AV / Tuner** inputs via `TvInputManager` plus 20+ OEM Live TV packages, with manual Live TV package override.
- **Smart TV Services:** Official `DreamService` screensaver (`ShibmaDreamService`), `WatchNextRepository` (`API 26+`), opt-in `NotificationListenerService` (`ShibmaNowPlayingService`), keyless Open-Meteo geocoding & weather API (`°C / °F`), local user profiles, and Backup/Restore v2.
- **Live Remote Store (`store/catalog.json`):** Remote JSON marketplace merged by package name with offline caching, ABI-aware GitHub Release APK resolution, SHA-256 & certificate inspection, and explicit user-approved installation.
- **Remote & Air Mouse Protocol:** Standard Android mouse events, Bluetooth HID mouse events (where supported), and companion UDP bridge (`port 5566`) for low-latency Air Mouse coordinates, Hold & Drag, vertical/horizontal scroll, and gestures from [CARO TV Remote](https://github.com/Shibmagit/caro-tv-remote).

### Further Documentation
- [`docs/ARCHITECTURE.md`](docs/ARCHITECTURE.md) — Modular architecture overview
- [`docs/MASTER_SPECIFICATION.md`](docs/MASTER_SPECIFICATION.md) — Full product specification
- [`docs/ROADMAP.md`](docs/ROADMAP.md) — Development roadmap
- [`store/catalog.json`](store/catalog.json) — Remote Shibma Store catalog
- [`CHANGELOG.md`](CHANGELOG.md) — Detailed version history
