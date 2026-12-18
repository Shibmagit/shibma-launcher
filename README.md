<p align="center">
  <img src="assets/shibma-launcher-logo.jpg" width="148" alt="Shibma Launcher Logo" />
</p>

# Shibma Launcher

**Premium by design. Lightweight by nature.**

**Shibma Launcher** is a modular, lightweight Android TV launcher and smart TV interface built specifically for resource-constrained Android TV boxes—starting with **Amlogic GXLX / P281 / UiSTB-20F (Android 7.1.2, 1 GB RAM, 1280×720)**—while scaling cleanly to modern Android TV hardware.

---

## Ecosystem

| Component | Module / Project | Purpose |
|---|---|---|
| **Shibma Launcher** | `:app`, `:feature:home` | Native D-pad Home screen (5 layouts), Dock, App Manager & Screensaver |
| **Shibma Theme Studio & Liquid Glass** | `:core:design`, `:feature:studio` | 6 themes, 12 Liquid Glass optics sliders, Legacy (7.1.2) + Advanced GPU |
| **Shibma Store** | `:feature:store` | TV-compatible open-source repo catalogue, SHA-256 verify & USB/APK installer |
| **Shibma Device Centre & Tools** | `:feature:devicentre` | Hardware/USB/net diagnostics, File Manager, QR Phone Companion & OEM recovery |
| **Remote & Air Mouse Bridge** | `:feature:remote` | Prism/Dot/Classic pointer, optional Accessibility clicks & CARO UDP bridge |
| **System & Low RAM Engine** | `:core:system` | 1 GB RAM detection, JSON backup/restore, PIN lock, weather & Live TV guard |
| **CARO TV Remote** | [Shibmagit/caro-tv-remote](https://github.com/Shibmagit/caro-tv-remote) | Companion mobile remote app (Wi-Fi ADB, Bluetooth HID, IR, 2D Touchpad, Voice) |

---

## Target Hardware & Design Principles

- **Primary Hardware Target:** Amlogic GXLX · P281 board · `UiSTB-20F` · Android 7.1.2 (API 25) · **1 GB RAM** · `1280×720` display
- **UI Stack:** Native Android Views, `RecyclerView`, and custom `Canvas` / optional GPU shader views (no WebView, no heavy runtime overhead)
- **Stock Launcher & Live TV Safety:** Registers cleanly as an optional `HOME` activity without disabling or removing the stock launcher, vendor services, or Live TV app
- **Modularity:** Feature modules load only when opened; inactive utilities remain unloaded in memory

---

## Repository Structure

```text
shibma-launcher/
├── docs/
│   ├── MASTER_SPECIFICATION.md   # Full Shibma Launcher v2.0 Product & Feature Spec
│   ├── ARCHITECTURE.md           # 1 GB RAM budget, Glass profiles & module contracts
│   └── ROADMAP.md                # Phased milestones (Phase 1 -> Phase 7)
├── android-app/
│   ├── app/                      # Launcher entry point & Android TV manifest
│   ├── core/
│   │   ├── design/               # ThemeEngine, WallpaperDecoder, LiquidGlassCardView & Backdrop
│   │   └── system/               # LowRamMonitor, ShibmaPrefs, BackupRestore, DeviceInfo, StockGuard
│   └── feature/
│       ├── home/                 # 5-layout Home screen, App Manager & Ambient Screensaver
│       ├── studio/               # Shibma Theme Studio (12 Liquid Glass sliders, themes, PIN & JSON)
│       ├── store/                # Shibma Store (Repo JSON, SHA-256 verification & USB/APK installer)
│       ├── devicentre/           # Hardware diagnostics, File Manager & QR Phone Companion server
│       └── remote/               # Air Mouse canvas, Input Settings, Accessibility & CARO UDP bridge
├── .github/workflows/build-apk.yml
└── README.md
```

---

## Building the APK

### Option A — GitHub Actions (Automated Cloud Build)
Every push to `main` (or tag `v*`) builds the Android APK automatically via [build-apk.yml](.github/workflows/build-apk.yml) and uploads **`Shibma-Launcher.apk`** as a workflow artifact (and attaches it to GitHub Releases on `v*` tags).

### Option B — Local Gradle Build
Requires JDK 17 and Android SDK 35:

```bash
cd android-app
gradle testDebugUnitTest assembleDebug
```

The generated debug APK will be located at:
`android-app/app/build/outputs/apk/debug/app-debug.apk`

---

## Documentation Index

- [Master Feature Specification v2.0](docs/MASTER_SPECIFICATION.md)
- [Architecture, Memory Budget & CARO Integration](docs/ARCHITECTURE.md)
- [Development Roadmap (Phases 1–7)](docs/ROADMAP.md)
- [Changelog](CHANGELOG.md)

---

## License

Released under the [MIT License](LICENSE). Initiated by **Shivam**.
