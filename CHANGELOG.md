# Changelog

All notable changes to **Shibma Launcher** are documented in this file.

## [v1.0.0] — Complete Modular Implementation (Phases 1–7 Core Features)

### Added
- **Home Screen, App Manager & Ambient Mode (`:feature:home`):**
  - 5 switchable layouts (`Modular Dashboard`, `Minimal App Grid`, `Horizontal Dock Spotlight`, `Full-Screen App Drawer`, `Content Dashboard`), customizable columns (`3–8`) & icon sizing (`Compact / Standard / Theatre Large`).
  - Live Clock/Date, Network & RAM bar, optional Weather widget, Recently Opened row, Pinned Dock, custom categories, live app search, sorting (`A–Z`, `Z–A`, `Recently Used`, `Recently Installed`), custom app renaming, PIN-locked app protection & parental PIN setup, Quick Settings menu, dedicated `AppManagerActivity` (protecting system apps), and idle `ScreensaverActivity`.
- **Optical Liquid Glass & Shibma Theme Studio (`:core:design`, `:feature:studio`):**
  - 6 themes (`Shibma Liquid Glass`, `Shibma Minimal`, `Google TV Inspired`, `Apple TV Inspired`, `Cyberpunk`, `AMOLED Dark`), Light/Dark modes, custom HEX/RGB accent picker, icon shapes, font styles, downsampled custom wallpapers & adaptive wallpaper color extraction.
  - All 12 optical Glass customization sliders (`Transparency`, `Blur Radius`, `Refraction`, `Chromatic Dispersion`, `Edge Brightness`, `Reflection`, `Fresnel Glow`, `Glass Thickness`, `Ambient Glow`, `Highlight Sweep Speed`, `Corner Illumination`, `Profile Mode: Auto / Legacy 7.1.2 / Advanced Android 12+ GPU`).
  - Full JSON Theme Export/Import and complete Launcher Configuration Backup/Restore.
- **Shibma Store (`:feature:store`) & Direct Self-Updater (`SelfUpdateChecker`):**
  - TV-filtered curated catalogue + custom trusted JSON repository loader, live GitHub Releases sync, search, category/update/favourite filters, ABI & `minSdk` compatibility badges.
  - HTTP APK download manager with live progress, SHA-256 + signing-certificate fingerprint verification, permission preview before install, Unknown Sources check, USB/Downloads `.apk` scanner, and built-in **Check for Shibma Updates** (auto check + Quick Settings + Device Centre) verifying signing certificate consistency before invoking Android's in-place upgrade prompt.
- **Device Centre, File Manager & Phone Companion (`:feature:devicentre`):**
  - Expanded hardware, RAM, internal + USB mount storage, local IPv4, ADB flag, DNS check & input-device diagnostics alongside OEM Stock Launcher / Default Home recovery tools.
  - Native D-pad `FileManagerActivity` (Internal & USB browsing, APK verification/install, Set as Wallpaper, copy/rename/delete).
  - QR-paired local Wi-Fi `PhoneCompanionActivity` mini web server (requires 4-digit TV PIN; transfers APKs, wallpapers, and configuration backups).
- **Air Mouse & CARO TV Remote Bridge (`:feature:remote`):**
  - `AirMouseOverlayView` (`Prism`, `Dot`, `Classic`, `Custom`) with cursor trails & auto-hide timer, `InputSettingsActivity` test canvas, optional `ShibmaAirMouseAccessibilityService`, and opt-in `CaroBridgeServer` local UDP listener.

## [v0.1.0] — Initial Repository & Modular Starter

### Added
- Complete v2.0 Master Feature Specification, Architecture & Memory Budget docs, and Phased Roadmap under `docs/`.
- Multi-module Android starter project (`minSdk = 24`, `compileSdk = 35`) using native Android Views, `RecyclerView`, and custom `Canvas` shaders (`:app`, `:core:design`, `:core:system`, `:feature:home`, `:feature:store`, `:feature:devicentre`, `:feature:remote`).
- **Phase 1 Core Launcher (`HomeActivity`):**
  - TV 720p-aware dashboard header (clock, date, network status, live memory usage, quick shortcuts for Live TV, Shibma Store, Device Centre, and Home recovery).
  - Favorite horizontal dock + D-pad-navigable app grid with `RecyclerView` icon caching and `onTrimMemory()` awareness.
  - Safe Stock Launcher preservation (`StockLauncherGuard`) and dynamic Live TV package discovery.
- **Liquid Glass Core (`LiquidGlassCardView` & `ThemeEngine`):**
  - Legacy Glass (API 24+ Android 7.1.2 compatible) with rounded specular Fresnel perimeter highlights, chromatic R/B/violet edge sweep gradients, inner meniscus sheen, and focus-dependent edge lighting.
  - Support hooks for Advanced Glass profiles and full customization configs.
- **Device Centre, Air Mouse & Shibma Store Module Foundations:**
  - Live RAM, storage, CPU/ABI, and display metrics in `DeviceCentreActivity`.
  - Native `AirMouseOverlayView` supporting Classic, Prism, and Dot pointer styles.
  - `ShibmaStore` compatibility data models & stub UI ready for Phase 4.
- GitHub Actions CI workflow (`.github/workflows/build-apk.yml`) and unit tests.
