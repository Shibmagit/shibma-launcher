# Shibma Launcher Development Roadmap

## Phase 1 — Core Launcher
- [x] Modular Gradle project (`:app`, `:core:design`, `:core:system`, `:feature:*`) targeting `minSdk = 24`
- [x] 720p TV Home layout (`HomeActivity`) with D-pad focus navigation & 5 switchable layouts
- [x] Live Dashboard strip (clock, date, network state, live RAM readout, optional weather, quick settings)
- [x] Dock + Recent Apps + Custom Categories + App Search + Sort + Rename + PIN lock
- [x] Safe Live TV package discovery & original stock launcher recovery (`StockLauncherGuard`)

## Phase 2 — Visual Identity & Shibma Theme Studio
- [x] Full Shibma Theme Studio UI (`ThemeStudioActivity`) with all 12 optical Glass customization sliders
- [x] Dual rendering profiles: Legacy Glass (API 24+ Android 7.1.2 safe) & Advanced Glass (Android 12+ `RenderEffect`)
- [x] Custom wallpaper SAF picker + downsampled decoding + adaptive wallpaper tint extraction
- [x] Icon shapes, built-in fonts, 6 theme presets, custom HEX accents & Theme JSON export/import

## Phase 3 — Remote & Air Mouse Compatibility
- [x] `AirMouseOverlayView` (`Classic`, `Prism`, `Dot`, `Custom`) with trail dots & acceleration
- [x] Optional Android `AccessibilityService` (`dispatchGesture`) for system-wide cursor clicks/scrolls
- [x] Settings → Remote & Input (`InputSettingsActivity`) with live test pad & connected input inspection
- [x] CARO TV Remote optional local UDP bridge (`CaroBridgeServer` + `CaroInputPacket`)

## Phase 4 — Shibma Store
- [x] TV compatibility model (`minSdk`, ABI, `tvCompatible`, `remoteFriendly`, `lightweight`, updates & favourites)
- [x] Custom JSON repository catalogue parser + search & category filtering
- [x] HTTP Download Manager + SHA-256 / signing certificate / permissions verification dialog
- [x] Local & USB `.apk` scanner with explicit user-approved installation flow

## Phase 5 — Device Utilities
- [x] Expanded `DeviceCentreActivity` (hardware, RAM, USB mounts, local IP, DNS check, ADB flag & OEM recovery)
- [x] Quick Settings menu (`HomeActivity` Quick button & `KEYCODE_MENU`)
- [x] Dedicated `AppManagerActivity` (version, APK size, pin, hide/restore, lock, protected system apps, user uninstall)
- [x] Built-in `FileManagerActivity` (Internal & USB browsing, wallpaper set, APK install, copy/rename/delete)
- [x] `ScreensaverActivity` (configurable idle timer & ambient mode) & JSON `BackupRestoreManager`

## Phase 6 — 1 GB RAM Profiling & Hardware Verification
- [ ] Live on-device `dumpsys meminfo` profiling on `UiSTB-20F` (`Android 7.1.2`, `1280×720`)
- [ ] Firmware-specific Live TV intent & USB mount edge-case tuning on target boxes

## Phase 7 — Companion & Expansion
- [x] QR-based `PhoneCompanionActivity` local Wi-Fi transfer server (APK, wallpaper & backup JSON with 4-digit PIN)
- [ ] Online community theme directory browsing
