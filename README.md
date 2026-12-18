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
| **Shibma Launcher** | `:app`, `:feature:home` | Native D-pad-first Home screen, dock, dashboard & Live TV launcher |
| **Liquid Glass & Theme Engine** | `:core:design` | 6 built-in themes + Legacy Glass (API 24+) & Advanced Glass (API 31/33+) |
| **Shibma Store** | `:feature:store` | Modular TV-compatible open-source & local/QR APK marketplace (Phase 4) |
| **Shibma Device Centre** | `:feature:devicentre` | Hardware telemetry, storage/RAM stats & stock launcher recovery utilities |
| **Remote & Air Mouse Bridge** | `:feature:remote` | Standard/HID mouse, Prism/Dot/Classic pointer & CARO TV Remote readiness |
| **System & Low RAM Engine** | `:core:system` | 1 GB RAM detection, bounded caches, safe app discovery & Live TV detection |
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
│   │   ├── design/               # ThemeEngine & Legacy/Advanced LiquidGlassCardView
│   │   └── system/               # LowRamMonitor, AppDiscovery, DeviceInfo, StockGuard
│   └── feature/
│       ├── home/                 # Native 720p TV Home screen, dock, grid & preferences
│       ├── store/                # Shibma Store modular catalog & compatibility contracts
│       ├── devicentre/           # Live RAM/storage telemetry & stock recovery screen
│       └── remote/               # Air mouse pointer canvas & CARO TV Remote input hooks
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
