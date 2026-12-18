# Changelog

All notable changes to **Shibma Launcher** are documented in this file.

## [v0.1.0] — Initial Repository & Phase 1 Modular Starter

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
