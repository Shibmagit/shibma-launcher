# Shibma Launcher Development Roadmap

## Phase 1 — Core Launcher (Starter Implemented in v0.1.0)
- [x] Modular Gradle project (`:app`, `:core:design`, `:core:system`, `:feature:*`) targeting `minSdk = 24`
- [x] 720p TV Home layout (`HomeActivity`) with D-pad focus navigation
- [x] Live Dashboard strip (clock, date, network state, live RAM readout, utility buttons)
- [x] Dock + Grid `RecyclerView` with bounded icon cache (`LowRamMonitor`)
- [x] Safe Live TV package discovery & original stock launcher recovery (`StockLauncherGuard`)

## Phase 2 — Visual Identity & Shibma Theme Studio
- [ ] Full Shibma Theme Studio interactive settings UI (Live sliders for Glass opacity, blur, refraction, chromatic dispersion, Fresnel brightness, corner glow)
- [ ] Wallpaper picker + wallpaper color palette extraction (`Adaptive Glass Tint`)
- [ ] Switchable Home layouts (Minimal Grid, Horizontal Dock Focus, Content Dashboard)
- [ ] Custom fonts, icon pack loader, and icon shape selector

## Phase 3 — Remote & Air Mouse Compatibility
- [x] `AirMouseOverlayView` & `PointerTheme` (`Classic`, `Prism`, `Dot`) foundations
- [ ] Full `SYSTEM_ALERT_WINDOW` / Window-level virtual cursor & click dispatch
- [ ] Settings → Remote & Input configuration screen + live cursor testing pad
- [ ] CARO TV Remote local bridge protocol (`CaroInputPacket`) for gyro/touchpad air mouse

## Phase 4 — Shibma Store
- [x] TV compatibility model (`minSdk`, ABI, `tvCompatible`, `remoteReady`, trusted repo metadata)
- [ ] JSON repository catalogue parser (open-source TV APKs)
- [ ] Download manager + SHA-256 & APK signature inspection
- [ ] Explicit user-approved `PackageInstaller` session + USB/local APK browser

## Phase 5 — Device Utilities
- [x] Working Device Centre v1 (`DeviceCentreActivity`: live RAM, storage, ABI, display, stock recovery)
- [ ] Full Quick Settings Drawer overlay (D-pad friendly)
- [ ] Application Manager (cache info, app info, disable/hide inside launcher, user-app uninstall)
- [ ] Built-in Storage File Manager & Screensaver / Ambient Mode
- [ ] JSON Backup & Restore (layouts, themes, pinned apps)

## Phase 6 — 1 GB RAM Profiling & Optimization
- [ ] On-device `dumpsys meminfo` profiling on `UiSTB-20F` (`Android 7.1.2`, `1280×720`)
- [ ] Texture/bitmap pool tuning to stay within 30–50 MB idle / 60–90 MB active targets

## Phase 7 — Expansion
- [ ] QR-based Phone Companion Web/Socket transfer (APK, wallpaper, theme import)
- [ ] Theme import/export packs & community presets
