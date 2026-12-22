<p align="center">
  <img src="assets/shibma-launcher-logo.jpg" width="148" alt="Shibma Launcher Logo" />
</p>

# Shibma Launcher

**A fast, modern home screen for Android TV & Smart TV boxes — built to look amazing even on older, low-memory boxes.**

[![Download Latest APK](https://img.shields.io/badge/Download-Latest%20APK-38bdf8?style=for-the-badge&logo=android&logoColor=white)](https://github.com/Shibmagit/shibma-launcher/releases/latest/download/Shibma-Launcher.apk)
[![Release](https://img.shields.io/github/v/release/Shibmagit/shibma-launcher?style=for-the-badge&color=0ea5e9)](https://github.com/Shibmagit/shibma-launcher/releases/latest)
[![Android](https://img.shields.io/badge/Android-7.0%20to%2015%2B-10b981?style=for-the-badge)](#technical-details-for-developers--power-users)

Shibma Launcher gives your TV a clean, smooth glass home screen with animated backgrounds, easy app organization, an optional **Glass OS Mode**, and full customization — without breaking your TV's original launcher or Live TV.

---

## Screenshots

<p align="center">
  <img src="screenshots/shibma-launcher-01-home.png" width="48%" alt="Shibma Launcher Home" />
  <img src="screenshots/shibma-launcher-02-apps.png" width="48%" alt="Shibma Launcher Apps" />
</p>
<p align="center">
  <img src="screenshots/shibma-launcher-04-studio.png" width="48%" alt="Theme Studio" />
  <img src="screenshots/shibma-launcher-05-tools.png" width="48%" alt="Shibma Utilities" />
</p>
<p align="center">
  <img src="screenshots/shibma-launcher-06-controls.png" width="48%" alt="Control Center" />
</p>

---

## Download & Install

1. Download **[Shibma-Launcher.apk](https://github.com/Shibmagit/shibma-launcher/releases/latest/download/Shibma-Launcher.apk)**.
2. Install it on your Android TV or TV box (via USB drive, file manager, or Send Files to TV).
3. Open **Shibma Launcher** and follow the quick first-time setup guide.
4. Your TV's original launcher and Live TV stay **completely untouched** — you can switch back anytime from the launcher settings.

*(Future updates install right over your existing app and can be checked directly inside **Control Center** or **Device Centre**.)*

---

## Main Features (`v2.2.0`)

- **Works on Almost Any TV or Box:** Runs smoothly on older **1 GB RAM / 720p** boxes all the way up to modern **4K Google TV**, **Nvidia Shield**, **Sony**, **TCL**, **Hisense**, **Xiaomi**, and **Fire TV** (sideload). Automatically adjusts its effects to match your TV's speed.
- **Optional Glass OS Mode:** Toggle it on anytime inside **Theme Studio → Appearance** for a floating left icon rail, compact top-right status pill, centered Now Playing / Spotlight dock, muted pastel frosted app tiles, and a full-screen **Bento Control Center** (with clock, weather/sky mode, vertical volume slider, inputs, circular RAM ring, uptime, settings, and standby).
- **8 Stock Nature & Wildlife Wallpapers:** Built-in copyright-free `1280×720` photography — *Misty Alps*, *Emerald Forest*, *Hidden Falls*, *Savanna Dusk*, *Snow Leopard*, *Bengal Tiger*, *Forest Stag*, and *Humpback Whale* — ready offline for both Home and Screensaver (plus custom photos and 4 illustrated scenes).
- **Gorgeous Animated Backgrounds:** Choose from **8 living motion themes** — *Liquid Caustics*, *Aurora Borealis*, *Molten Silk*, *Rain on Glass*, *Cosmic Nebula*, *Iridescent Film*, *Sunset Ocean*, and *Hearth Embers*.
- **Sleek Liquid Glass Design:** Floating frosted panels, smooth animated focus glow that follows your remote, crisp rounded app cards, and a polished Control Center panel.
- **10 Ready-Made Themes + Full Customization:** Switch instantly between *Shibma Liquid Glass*, *Glass OS*, *Aurora Glass*, *Cinema Amber*, *Frosted Obsidian*, *Shibma Minimal*, *Google TV Inspired*, *Apple TV Inspired*, *Cyberpunk*, and *AMOLED Dark*. Tweak colors, blur, glass look, screen edges, icons, and layouts inside **Theme Studio** — and reset any individual setting anytime.
- **Easy App Organization:** Pin your favorite apps to the top row, see recently used apps below it, hide clutter, make folders, sort apps, and jump right into **Live TV** or HDMI/AV inputs from one place.
- **Everyday Smart TV Extras:**
  - **Profiles** for *Family*, *Kids*, *Guest*, or custom users
  - **Screensaver** (clock, weather & peaceful motion backgrounds)
  - **Voice Search** and **Weather** for any city (`°C` or `°F`)
  - **Now Playing** mini bar when music or media plays
  - **Built-in File Manager**, **QR Phone Transfer**, **Auto Day/Night schedule**, and **Backup & Restore**
- **Made for Remotes & Air Mice:** Navigate effortlessly with any standard TV remote, mouse, or the companion **[CARO TV Remote](https://github.com/Shibmagit/caro-tv-remote)** / **[Shibma Universal Remote](https://github.com/Shibmagit/shibma-universal-remote)** apps (including Air Mouse aiming and Hold & Drag).
- **Safe by Design:** Never deletes or disables your TV's built-in launcher or manufacturer services, and includes a built-in Safe Mode recovery screen if anything ever goes wrong.

See [CHANGELOG.md](CHANGELOG.md) for full release notes.

---

## Companion Remotes

- **[CARO TV Remote](https://github.com/Shibmagit/caro-tv-remote)** — Android phone remote tailored for CARO TV boxes (Wi-Fi ADB, Bluetooth HID, IR, voice typing, sideways scrolling, and Air Mouse).
- **[Shibma Universal Remote](https://github.com/Shibmagit/shibma-universal-remote)** — Multi-TV Android phone remote supporting Android TV Remote v2, Wi-Fi ADB, Bluetooth HID, and multi-brand IR.

---

## Technical Details (For Developers & Power Users)

Everything below covers architecture, rendering tiers, hardware compatibility, TV input APIs, and documentation links.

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
- **Liquid Glass Engine & Optional Glass OS Mode:**
  - Real-time `1/4` scale frosted backdrop capture with `BitmapShader`
  - 3-spring `LiquidPillMotion` navigation lens (`+9 dp` magnifying pill)
  - Corner caustics and directional specular rims on `API 24–32`
  - Circular-bevel AGSL `RuntimeShader` refraction with 6-band chromatic dispersion on `API 33+`
  - Optional `GlassOsControlCenter` (pure Canvas radial bokeh backdrop, circular RAM arc gauge, vertical volume bar, bento grid) + left vertical floating pill rail & Now Playing dock

### System Integrations
- **Live TV & Inputs:** Auto-discovers **HDMI / AV / Tuner** inputs via `TvInputManager` plus 20+ OEM Live TV packages, with manual Live TV package override.
- **Smart TV Services:** Official `DreamService` screensaver (`ShibmaDreamService`), `WatchNextRepository` (`API 26+`), opt-in `NotificationListenerService` (`ShibmaNowPlayingService`), keyless Open-Meteo geocoding & weather API (`°C / °F`), local user profiles, and Backup/Restore v2.
- **Local APK Installer & Self-Updater (`core:system/ApkVerificationAndInstaller.kt`):** Explicit user-approved APK installation for USB/local files and QR phone transfers, plus SHA-256 signing-certificate check for Shibma Launcher self-updates.
- **Remote & Air Mouse Protocol:** Standard Android mouse events, Bluetooth HID mouse events (where supported), and companion UDP bridge (`port 5566`) for low-latency Air Mouse coordinates, Hold & Drag, vertical/horizontal scroll, and gestures.

### Further Documentation
- [`docs/ARCHITECTURE.md`](docs/ARCHITECTURE.md) — Modular architecture overview
- [`docs/MASTER_SPECIFICATION.md`](docs/MASTER_SPECIFICATION.md) — Full product specification
- [`docs/ROADMAP.md`](docs/ROADMAP.md) — Development roadmap
- [`CHANGELOG.md`](CHANGELOG.md) — Detailed version history
