# Changelog

All notable changes to **Shibma Launcher** are documented in this file.

## [v2.4.0] — Resilient Air Mouse Bridge, Cursor Layering, Glass OS Fixes & Performance Overhaul

### Fixed
- **UDP Air Mouse Bridge Auto-Recovery (`CaroBridgeServer` + `ShibmaAirMouseAccessibilityService`):** Added `SO_REUSEADDR`, `isAlive()` health checks, and an automatic retry/rebind loop so transient Wi-Fi blips or socket resets never permanently kill the mouse listener thread.
- **Air Mouse Cursor Above Control Center:** Raised `airMouseOverlay` elevation above `GlassOsControlCenter` (`80 dp` vs `48 dp`), called `bringToFront()` on open, and routed hover/click hit-testing to the active Control Center overlay.
- **Left Sidebar Rail Concentric Pill Geometry:** Widened rail padding (`10 dp` sides / `12 dp` ends) with `36 dp` buttons and `1.05×` focus zoom so circular highlights never touch or clip against the rounded pill border.
- **Control Center `uptime` & `RAM Free` Alignment:** Added inner horizontal padding, `maxLines = 1`, `includeFontPadding = false`, and explicit centered gravity so stats never drift left or overflow their tiles.

### Performance & Memory Optimizations
- **Wallpaper & Dominant Color Caching:** Skips redundant synchronous JPEG decoding and color extraction when returning Home with an unchanged wallpaper.
- **Single Shared Glass Backdrop Blur:** Shares one `160×90` `ARGB_8888` blurred backdrop across all 4 Glass OS chrome panels (`takeOwnership = false`) and auto-pauses `ShaderBackdropView` while Control Center is open.
- **`DiffUtil` & Cached Tile Drawables (`AppTileAdapter`):** Replaced full `notifyDataSetChanged()` calls on list/drag updates with `DiffUtil` and cached reusable mesh/icon-well `GradientDrawable`s per package.
- **`RGB_565` Opaque Banners:** Halves banner bitmap memory on `720p` / `1 GB` RAM boxes, plus disables unfocused tile drop shadows on `LITE` tier.

### Added
- **Real `TvInputManager` Chips in Bento `INPUTS`:** Loads actual discovered TV/HDMI/AV inputs asynchronously into clickable Bento chips.
- **Live Air Mouse Status Badge & 1-Tap `Restart Bridge`:** Green/gray dot pill in Control Center bottom bar shows live UDP bridge status and restarts it in one tap.
- **Auto-Clean RAM on Return Home (Optional):** Toggle in **Theme Studio → Performance** to gently trim stale bitmap caches when returning from heavy apps.
- **Minimal Idle Fade (Optional):** Toggle in **Theme Studio → Home Screen** to softly dim Home UI chrome after 18 seconds idle while keeping your scenic wallpaper visible.

## [v2.3.0] — Glass OS Liquid Glass Polish, Control Center Focus Lock & Hide IP Privacy

### Fixed & Improved
- **Control Center D-pad Focus Trap (`GlassOsControlCenter`):** Fixed D-pad navigation leaking behind Control Center onto Home app tiles (`HD STREAMZ`, `YouTube`, etc.) by blocking descendant focus on `contentLayer` while the overlay is open and restoring previous focus cleanly on close.
- **Centered Bento Tiles & Clipped Volume Pill:** Fixed icon/label alignment across every Bento Control Center tile, replaced flat shapes with real optical `LiquidGlassCardView` panels (specular rim, dome sheen, corner catchlights, smooth focus lift), clipped the vertical volume fill cleanly inside the rounded glass pill, and deepened the radial-bokeh backdrop so background tiles don't distract.
- **Glass OS Home Overlap Fixes & Liquid Glass Chrome:** Added a weighted header spacer so the top-right status pill never collides with left greeting/chips, hid duplicate weather & category chips on the minimal Glass OS Home view, increased top spacing beneath the greeting/date, and upgraded the left vertical icon rail, status pill, and Top Shelf dock shell to optical `LiquidGlassCardView` panels (classic mode keeps zero outer border on the dock row).
- **Hide Local IP Address Option:** Added `Hide Local IP Address` in **Theme Studio → Universal TV** plus a 1-tap `Hide IP / Show IP` glass pill inside the Bento Control Center, masking local IPv4 across both Control Centers and Device Centre.
- **Minor Fix:** Removed duplicate `+` symbol on `"Add Profile"` button in Theme Studio.

## [v2.2.0] — Optional Glass OS Mode & Streamlined Launcher

### Added
- **Optional Glass OS Mode (`ThemePreset.FROST_GLASS_OS` + toggle in Theme Studio → Appearance):**
  - Off by default so the classic Liquid Glass layout remains untouched unless enabled.
  - Floating vertical left frosted icon rail (`Home`, `Apps`, `Live TV`, `Search`, `Studio`, `Tools`, `Controls`).
  - Compact top-right frosted status pill (Wi-Fi, Bluetooth, optional weather temp, and clock) with greeting & date on the left.
  - Centered translucent **Now Playing / Spotlight** glass banner above a frosted rounded **Top Shelf Dock**.
  - Muted translucent pastel-tinted frosted app tiles with crisp white focus ring and centered caption beneath the focused tile (auto-uses 5 columns by default).
  - Full-screen **Bento Control Center** (`GlassOsControlCenter`): large clock & date, live media / spotlight card, glowing blue Wi-Fi & Bluetooth round buttons, Sleep timer, Ambient, vertical Volume bar (`D-pad Up/Down` & mute), Night/Day Sky toggle, Inputs strip, Display & Sound tiles, circular green RAM ring gauge (tap to boost), Uptime tile, Settings, Standby, and quick utility pills.
- **Theme Unit Test:** Added `frostGlassOsPresetResolvesAndRoundTrips` in `ThemeEngineTest`.

### Changed & Cleaned Up
- Removed the built-in app catalog module and its navigation/drawer entries while keeping Shibma Launcher's in-launcher self-updater (`LauncherUpdateFlow`) and local USB / File Manager / QR Phone Companion APK installation (`ApkVerificationAndInstaller`) cleanly inside `:core:system`.
- Fixed duplicate leading symbols on `"In Top Shelf"` and `"Folder"` pills on Home.

## [v2.1.0] — Bundled Copyright-Free Nature & Wildlife Wallpapers

### Added
- **8 Stock Nature & Wildlife Wallpapers (Offline, Copyright-Free, `1280×720`):**
  - **Nature:** *Misty Alps*, *Emerald Forest*, *Hidden Falls*, and *Savanna Dusk*.
  - **Wildlife:** *Snow Leopard*, *Bengal Tiger*, *Forest Stag*, and *Humpback Whale*.
  - Optimized to `~1.09 MB` total bundled size using `RGB_565` decoding (`~1–1.8 MB` RAM when active) so older 1 GB RAM boxes stay fast.
- **Theme Studio Selector & Scrollable Rows:** Added dedicated scrollable **Stock Nature Wallpapers** and **Stock Wildlife Wallpapers** rows in **Theme Studio → Appearance**, automatically switching off any active shader overlay on tap and extracting dominant color for adaptive Liquid Glass tinting.
- **Screensaver & DreamService Support:** Added all 8 stock photos to the **Screensaver** Left/Right cycle (with clean bitmap recycling) and respected selected stock photos inside Android TV's official `ShibmaDreamService`.

## [v2.0.0] — Universal Android TV Edition, Real-Life GPU Shaders & Next-Gen Customization

### Added — Universal Android TV Compatibility
- **Universal Live TV & HDMI/AV Input Discovery (`AppDiscoveryRepository`):** Queries Android's `TvInputManager` (`HDMI 1–4`, `AV`, `Component`, `DisplayPort`, `Tuner`) across Sony, TCL, Hisense, Philips, Xiaomi, Nvidia Shield, Chromecast, Amlogic, MediaTek, Realtek, and Allwinner TVs — plus **20+ OEM Live TV / IPTV packages** and a **manual Preferred Live TV App override**.
- **3-Tier Adaptive Hardware Auto-Tuning (`LowRamMonitor`):** Auto-detects **`Lite (≤ 1.2 GB RAM)`**, **`Balanced (1.5–2.5 GB)`**, and **`Flagship (3 GB+ / 4K)`** TVs to tune icon cache size, grid columns (`4 / 5 / 6`), blur scale, shader internal resolution, FPS cap, and 3D tilt automatically.
- **TV Safe-Area / Overscan Calibration (`0–48 dp`), `configChanges` Stability & Safe Recovery Mode (`CrashRecoveryGuard`):** Prevents HDMI edge cropping on older TVs, avoids reloading on HDMI/remote reconnects, and auto-activates static Safe Mode if 3 rapid crashes ever occur.
- **OEM-Aware Home Button Guide (`StockLauncherGuard`):** Tailored setup tips for Fire TV, Google TV, Xiaomi/PatchWall, Sony/TCL/Hisense, and generic Android TV boxes.
- **Optional First-Run Setup Wizard:** Runs once on fresh installs (never interrupts upgrades) to display detected hardware tier, pick a starting shader or static scene, and show OEM Home tips.
- **Generalized Companion Naming:** Updated UI wording across Control Center, Device Centre, Input Settings, and Phone Companion to **Universal / CARO** while preserving full protocol compatibility (`port 5566`).

### Added — Real-Life GPU Shader Themes (OpenGL ES 2.0 · Android 7.0–15+)
- **`ShaderBackdropView` + `ShaderLibraryGlsl`:** Adaptive-resolution (`0.32×–0.78×` GPU-upscaled) pure OpenGL ES 2.0 procedural shader engine working on legacy Mali-450 boxes up to modern 4K Smart TVs, with strict FPS caps (`15 / 20 / 30 / 60`), auto-pause when hidden, interactive focus light (`uFocusPos` / `uFocusColor`), and automatic EGL fallback.
- **8 Real-Life Shader Themes:** *Liquid Caustics*, *Aurora Borealis*, *Molten Silk*, *Rain on Glass*, *Cosmic Nebula*, *Iridescent Film*, *Sunset Ocean*, and *Hearth Embers* — selectable in **Theme Studio → Live Shaders** (with Quality, Color Harmony, Speed, Intensity, FPS Cap, Interactive Light, Pause Behind Drawers, and Reset), **Control Center quick-cycler**, and **Screensaver**.

### Upgraded — Liquid Glass Optics & Theme Presets
- Added subtle **optical corner caustics** (warm top-left & cool bottom-right prismatic glow) on API 24–32 cards and **gentle 3D perspective focus tilt** on Balanced / Flagship TVs (`tilt3DEnabled` toggle).
- Added 3 new built-in theme presets (9 total): **`Aurora Glass`**, **`Cinema Amber`**, and **`Frosted Obsidian`**.

### Added — Smart TV Features & Extreme Customization
- **Official System `DreamService` Screensaver (`ShibmaDreamService`):** Selectable directly inside Android TV *Settings → Screen saver* with live shaders, burn-in-safe drifting clock, weather, and Now Playing readout.
- **Global Keyless Weather City Search (`WeatherRepository`):** Removed hardcoded default coordinates; search any city worldwide via Open-Meteo Geocoding with `°C / °F` toggle and WMO sky labels.
- **Local TV Profiles (`Family` / `Kids` / `Guest` / Custom):** Independent pinned docks, hidden apps, locked apps, and Kids pinned-only mode with zero OS multi-user dependency.
- **HDMI / Inputs Switcher Drawer, Voice Search (`RecognizerIntent`), Watch Next Shelf (API 26+), Opt-in Now Playing Controls (`ShibmaNowPlayingService`), Auto Day/Night Theme Schedule, Greeting Header & Custom Name, and 12h/24h Clock Override.**
- **Backup/Restore v2 (`BackupRestoreManager`):** Exports & imports shaders, overscan, Live TV override, profiles, weather city, day/night schedule, greeting, and Watch Next/Now Playing toggles (backward-compatible with v1 backups).
- **Unit Tests:** Added `ShaderModelsTest` (including strict ES 2.0 GLSL checks) and `UniversalTvCoreTest`.

## [v1.9.0] — Per-Section & Targeted Settings Reset Controls

### Added
- **Targeted Reset Helpers (`ShibmaPrefs`):** Added non-destructive reset methods so resetting one area never wipes unrelated customizations (`resetAppearanceSettings`, `resetAccentColor`, `resetWallpaperSettings`, `resetLiquidGlassSettings`, `resetHomeScreenSettings`, `resetNavigationSettings`, `resetPerformanceSettings`, `resetInputSettings`, `resetCustomAppOrder`, `clearRecentPackages`, `clearPinnedPackages`).
- **Theme Studio Per-Section Resets (`ThemeStudioActivity`):**
  - **Appearance:** `Default` accent reset pill, `Reset Wallpaper & Dim`, and `Reset Appearance Section`.
  - **Liquid Glass:** `Reset Liquid Glass Settings` (profile, adaptive tint, and all 11 optical sliders).
  - **Home Screen:** `Reset Custom App Order` (`A → Z`), `Clear Recently Used History`, and `Reset Home Layout & Dashboard`.
  - **Navigation:** `Reset Navigation & Motion Settings`.
  - **Performance & Backup:** `Reset Performance, RAM & Timers`, plus a confirmation dialog before **`Reset ALL Shibma Settings`**.
- **Remote & Input Reset (`InputSettingsActivity`):** Added `Reset Remote & Air Mouse Settings` restoring cursor theme (`Prism`), size (`24 dp`), speed (`120%`), auto-hide (`5 s`), and bridge defaults (`5566`).

## [v1.8.0] — Liquid Glass Icons & Control Panels, Smooth Air-Mouse Hover, & Pinned-First Shelves

### Improved & Fixed
- **Liquid Glass Control Panels (`GlassSideDrawerHost` + `LiquidGlassCardView` + `TvControlCenter`):**
  - Sliced each drawer/dialog card's exact frosted region straight out of the already-captured scrim bitmap (`setPrecomputedFrostedBitmap`) with **zero extra RenderScript blur passes**, paired with a lighter translucent scrim (`alpha 74`) and smoked glass body (`alpha 118` dark / `148` light) so the blurred home screen genuinely shines through Control Center, Options, Tools, and prompts.
- **Liquid Glass App Icons & Tiles (`AppTileAdapter` + `LiquidGlassCardView`):**
  - Added a sculpted translucent **Liquid Glass rounded-square icon pedestal** with bright top-left glass stroke behind every non-banner app icon, softened the backing brand mesh so depth stays translucent, and upgraded resting tile optics with a visible curved top specular lip, inner bevel hairline, and crisp `0.95 dp` directional `45°` optical rim with subtle cyan corner catchlight.
- **Fixed Control Panel Air-Mouse Hover Lag:**
  - Added `setInteractiveGlass(false)` for outer container shells (`drawerCard`, `dialogCard`, `audioCard`) so moving the mouse across padding/headers no longer zooms, elevates, or animates the entire `435×720` panel.
  - Eliminated duplicate hover hit-tests & double `drawableStateChanged()` calls (`TvHoverHitTester` + `GlassSideDrawerHost`), cached `glideOverlay` once on drawer attach, throttled hover updates (`16 ms` / `3 px` jitter gate across both OS mouse and UDP Air Mouse), and replaced per-frame `LinearGradient` allocations inside `LiquidGlassCardView.dispatchDraw` with a cached shader + `Matrix.setTranslate`.
- **Pinned Apps Always Above Recently Used (`HomeActivity`):**
  - Clarified shelves as **`★ Top Shelf · Pinned`** (Row 1) and **`Recently Used`** (Row 2, excluding already-pinned apps so there are zero duplicates), and kept pinned apps sorted to the top of the grid whenever Top Shelf is hidden (`Apps` tab, `Minimal Grid`, or `Full Drawer`).

## [v1.7.0] — APK Verification & Release Resolver Improvements

### Added & Improved
- Improved ABI-aware APK selection and SHA-256 certificate inspection in `ApkVerificationAndInstaller`.

## [v1.6.0] — Optical Liquid Glass Engine, Lifted Lens Pill Physics & Live Scroll Refraction

### Improved & Added
- **3-Spring Lifted Lens Pill (`LiquidPillMotion` + `GlassSegmentedNavBar`):** Upgraded the floating top navigation capsule with fixed-step (`1/240s`) semi-implicit Euler spring physics (`travel`, dual under-damped `liftX`/`liftY` expansion, and acceleration-driven squash & stretch). During tab transitions the pill lifts and inflates up to `+9 dp` cleanly past the capsule rim with a `1.075×` magnifying lens view, curved dome sheen, and subtle corner-only red/cyan dispersion arcs before settling smoothly into a calm flat resting indicator (`0%` idle CPU).
- **Crisp Frosted Backdrop Engine (`RealGlassBackdropEngine`):** Doubled backdrop sampling resolution (`1/8` → `1/4` scale), calibrated vibrancy saturation (`1.42×` → `1.08×`) for natural optical color, added reusable `BitmapShader` rounded capsule rendering (removing `clipToOutline` constraints so lifted pills never clip), and added layered capture (`captureFrostedLayers`) to blend wallpaper + scrolled content safely without hiding overlays.
- **Live Scroll Glass Beneath Top Navigation Bar (`HomeActivity`):** Floated the top navigation chrome over full-bleed scrollable app shelves (`bodyScroll`) with throttled live frosted backdrop updates (`~33 ms`, automatically disabled under `Reduce Motion` / low-RAM static mode) and a gentle scroll-reactive top fade scrim so clock and brand labels stay crisp as posters glide beneath the glass capsule.
- **Refined Hairline Surfaces & Optical Shaders (`LiquidGlassCardView` + `AgslLiquidLensShader`):** Moved glass bars and resting cards to calm `#121212 @ 40%` (dark) / `#FAFAFA @ 40%` (light) fills with razor-thin `0.5 dp` directional `45°` hairline rims and flat borderless resting tab pills (`14%` white dark / `50%` light). Upgraded the Android 13+ AGSL shader to a circular arc SDF bevel profile (`1 - sqrt(1 - x²)`) with corner-weighted multi-band spectral dispersion, and properly attached `setRenderEffect(...)` on API 33+ non-low-RAM backdrop cards.

## [v1.5.0] — Cross-App Air Mouse, Hover Animations, Hold & Drag Tile Reordering, & Stay-In-Place Menus

### Added & Improved
- **Cross-App Global Air Mouse (`ShibmaAirMouseAccessibilityService`):** When Accessibility & **CARO TV Remote UDP Bridge (Port 5566)** are active, renders the Liquid Glass Air Mouse cursor (`TYPE_ACCESSIBILITY_OVERLAY`) over **every app** (YouTube, NetMirror, Play Store, Settings) and dispatches clicks, Hold & Drag, vertical/sideways scrolls, and Back/Home/Recents gestures system-wide with zero idle overhead when disabled.
- **Universal Hover Animations (`TvHoverHitTester` + `LiquidGlassCardView` + `TvFocusGlideOverlay`):** Hovering with Wi-Fi ADB mouse, Bluetooth HID mouse, or CARO UDP Air Mouse in any screen smoothly glides the luminous glass halo onto the hovered tile/pill, lifts tiles, updates Spotlight visuals, and triggers specular rim glints.
- **Hold & Drag Tile Reordering + Top Shelf Drop-to-Pin:**
  - Press-and-hold (`~340ms`) any app tile with mouse, Air Mouse, `Drag Lock`, or touch to grab a floating ghost tile; drop over another grid tile to customize your grid layout (`AppSortOrder.CUSTOM` saved persistently) or drop over the highlighted **Top Shelf** banner to pin it immediately. Holding in place without dragging opens Pin / App Options.
  - Added **Grab & Move App Tile** in App Actions for step-by-step D-pad reordering (`◀ ▶ ▲ ▼`, press `▲` on row 1 to pin to Top Shelf).
- **Stay-In-Place Option Navigation:** Cycling **Sleep Ambient Timer** (`Off -> 15m -> 30m -> 60m`) inside Control Center now updates in place without closing to Home; **Theme Studio** preserves exact clicked pill/row focus and scroll position when choosing wallpapers, presets, accents, fonts, or layouts (`Home -> Studio -> Back -> Categories`); and Quick Dock reorder drawer actions (`Move Left` / `Move Right`) stay open for rapid multi-step adjustment.
- **Rendering & Frame Optimizations:** Pre-cached `AirMouseOverlayView` gradient shaders outside `onDraw` for zero per-frame allocations at 60 Hz.

## [v1.4.0] — Crisp Typography, Inbuilt Nature Wallpapers, Aerial Saver & Successive Back

### Added
- **Inbuilt Nature Wallpapers & Aerial Screensaver:** Added 4 lightweight procedural nature scenes (`Alpine Peaks`, `Northern Lights`, `Pacific Horizon`, `Canyon Stars`) selectable in **Theme Studio -> Appearance** for the Home background (set `Alpine Peaks` as the rich default scene) and featured interactively in the upgraded Aerial Screensaver (`DPAD ◀ / ▶` switches live scenes).
- **1-Step Top Shelf Pinning & Reliable Hold-OK:** Added a direct `"Add to Top Shelf"` / `"★ In Top Shelf"` toggle right in the minimal Home Spotlight, prioritized `"★ Add to Top Shelf"` as option #1 in long-press App Actions, and added D-pad `repeatCount >= 4` long-press detection on `LiquidGlassCardView` so holding **OK** works reliably across IR and Bluetooth TV remotes.
- **Successive Back Navigation:** Pressing **Back** now steps cleanly out of overlays/inputs (`Drawer -> Search/Filter -> Apps Tab -> Top Bar` on Home; `Drawer -> Category Menu -> Exit` in Theme Studio; `Drawer -> Parent Folder -> Exit` in Files) without abruptly losing your current screen state.

### Improved & Fixed
- **Control Panel Focus Halo Alignment:** Added live `TvFocusGlideOverlay.syncNow()` frame updates during `GlassSideDrawerHost` slide animations so the blue focus halo tracks drawers in real time instead of appearing offset until a D-pad press.
- **Crisp 720p TV Text & Header Separation:** Removed heavy text shadow blur halos on small pill/row text, raised typography sizes (`13.5–15.5sp`), lowered pill/card focus zoom to `1.015x–1.02x` to stop bilinear font softening on 1280x720 screens, and enforced strict parent `clipChildren` + header elevation so scrolled content never overlaps the top navigation bar or clock.
- **Minimal Spotlight Stage:** Replaced the bulky Spotlight card with a compact 2-line minimal showcase featuring sharp title/status metadata and direct Top Shelf / Options pills.

## [v1.3.0] — Real Backdrop Blur, Crisp Hardware Squircles & Bug Fixes

### Fixed
- **Studio Crash:** Fixed `UninitializedPropertyAccessException` in `ThemeStudioActivity` caused by attaching the focus overlay before theme tokens initialized.
- **Control Center, Tools & Options Drawers:** Fixed `GlassSideDrawerHost` attaching scrims and drawer cards cleanly before running slide animations (removing detached `alpha = 0f` animation drops on Android 7.1.2) and ensured overlays stay cleanly above the frosted scrim.
- **Header Overlap & Clipping:** Enabled strict viewport clipping on `HomeActivity` `ScrollView` so scrolled grids never overlap the top navigation capsule or `Controls` pill.
- **Blurry Corners & Stretched OEM Banners:** Replaced `Canvas.clipPath` with GPU `ViewOutlineProvider` (`clipToOutline = true`) for sub-pixel anti-aliased squircle corners and shadows, upgraded banner/icon caches to sharp `ARGB_8888` (`440–560px` banners, `160–192px` icons), and filtered out square OEM banners so icons never get cropped.

### Improved & Added
- **Real Backdrop Blur Engine (`RealGlassBackdropEngine`):** Added `RenderScript` hardware Gaussian blur (`ScriptIntrinsicBlur`) + Apple-style `1.42x` vibrancy saturation boost across floating capsules, Studio preview, and full-screen frosted drawers on API 24–30, plus `RenderEffect` / AGSL `RuntimeShader` SDF lens optics on Android 13+.
- **Authentic Apple tvOS Home Layout:** Replaced the enclosed Hero box with an open borderless Spotlight stage, removed noisy focus wireframes in favor of Apple's 2-lobe directional specular rim, and placed crisp app titles cleanly underneath pure 16:9 poster/icon squircles.

## [v1.2.0] — Apple tvOS Liquid Glass Engine, Gliding Focus & Control Center

### Added & Redesigned
- **Next-Gen Optical Liquid Glass & Tactile Physics (`:core:design`):**
  - Fixed `LiquidGlassCardView` child clipping via `dispatchDraw` `clipPath` so Leanback banners and 2-tone brand tiles sit cleanly inside smooth squircle bevels without leaking sharp corners.
  - Added multi-layer optical cross-section rendering: convex top-left `RadialGradient` specular dome, dark inner sub-surface recess hairline, outer prismatic bevel dispersion, feathered focus halos, crisp `0.958x` OK/touch press compression, and one-shot `460ms` arrival glint sweeps (zero idle CPU waste).
  - Kept lightweight GPU focus scale, parallax lift, and gliding selection transitions enabled even on 1 GB RAM hardware (`Low RAM Mode`), adding a dedicated `Reduce Motion` toggle for instant snap mode.
  - Built zero-RAM **`TvFocusGlideOverlay`** (~1 KB memory footprint, zero offscreen bitmaps) so selection highlights smoothly morph and glide between top capsule tabs, Top Shelf tiles, app grid items, and side drawer controls across every screen.
- **Apple tvOS Home, Top Shelf Showcase & Aerial Ambient (`:feature:home`):**
  - Added floating **`GlassSegmentedNavBar`** top capsule (`Home`, `Apps`, `Live TV`, `Studio`, `Tools`) with an animated frosted active highlight pill.
  - Added panoramic **Top Shelf Hero Showcase Stage** displaying the focused app's artwork preview, metadata, reactive studio lighting backdrop, and direct `Launch / Options / Aerial` actions.
  - Upgraded non-banner app cards (`AppTileAdapter`) with harmonious 2-tone brand mesh gradients and radial icon backlight discs.
  - Added Apple TV **`TvControlCenter`** drawer with 2×2 Quick Tiles (`Live TV`, `Aerial Mode`, `Wi-Fi`, `Bluetooth`), live **TV Audio Volume & Media Remote Bar**, **One-Tap RAM Booster** (`LowRamMonitor.boostMemoryNow`), **Sleep Timer** (`Off / 15m / 30m / 60m`), and **Gliding Focus** toggle.
  - Added custom App Folder creation (`+ Folder`) and **Move Left / Move Right** custom Top Shelf ordering.
  - Upgraded `ScreensaverActivity` into an Apple TV **Aerial Horizon** ambient screensaver with fluid animated aurora waves, lightweight starfield motes, and `76sp` ultra-light editorial typography.

## [v1.1.0] — Flagship TV UI & Optical Liquid Glass Redesign

### Changed & Improved
- **Restrained Optical Liquid Glass & Reactive Focus Staging (`:core:design`):**
  - Redesigned `LiquidGlassCardView` with calm translucent smoked glass (`1dp` top-sheen hairline) at rest, reserving outer bloom, inner corner highlights, `SweepGradient` prismatic edge refraction, and `1.06x` focus zoom for focused/hovered cards so interfaces stay clean and legible.
  - Added brand-color extraction (`LowRamMonitor`) and reactive ambient backdrop tinting (`LiquidGlassBackdropView.setReactiveFocusAccent`) that subtly follows the focused app card.
  - Added crisp Canvas vector iconography (`TvVectorDrawable`) and reusable D-pad-first glass controls (`TvGlassUi` icon pills, animated toggle switches, `DPAD_LEFT/RIGHT` optical sliders, action row cards, and slide-over `GlassSideDrawerHost` drawers) replacing unstyled OS dialogs across launcher workflows.
- **10-Foot Widescreen Home Screen & Shelves (`:feature:home`, `:core:system`):**
  - Switched Home tiles (`AppTileAdapter`) to 16:9 widescreen Android TV cards prioritizing crisp Leanback banners with bottom readability scrims and vibrant brand-tinted glass fallbacks for handheld icons.
  - Redesigned `HomeActivity` with an uncluttered editorial header (light clock/date/status + horizontal `TvGlassUi` icon pill bar), focused spotlight subtitle bar, category pills, horizontal Favourites & Recently Opened shelves, tuned `4–5` column grids, and slide-over glass drawers for Quick Settings, Search, Sort, PIN entry, and App Actions.
- **Unified Glass Experience Across All Sub-Screens (`:feature:studio`, `:feature:remote`, `:feature:devicentre`):**
  - Rebuilt `ThemeStudioActivity` and `DeviceCentreActivity` with two-pane split TV layouts, live interactive Liquid Glass card previews, and D-pad glass sliders/toggles.
  - Rebuilt `AppManagerActivity`, `InputSettingsActivity`, and `FileManagerActivity` with glass header pills, uniform action row cards, and slide-over `GlassSideDrawerHost` panels.

## [v1.0.0] — Complete Modular Implementation (Phases 1–7 Core Features)

### Added
- **Home Screen, App Manager & Ambient Mode (`:feature:home`):**
  - 5 switchable layouts (`Modular Dashboard`, `Minimal App Grid`, `Horizontal Dock Spotlight`, `Full-Screen App Drawer`, `Content Dashboard`), customizable columns (`3–8`) & icon sizing (`Compact / Standard / Theatre Large`).
  - Live Clock/Date, Network & RAM bar, optional Weather widget, Recently Opened row, Pinned Dock, custom categories, live app search, sorting (`A–Z`, `Z–A`, `Recently Used`, `Recently Installed`), custom app renaming, PIN-locked app protection & parental PIN setup, Quick Settings menu, dedicated `AppManagerActivity` (protecting system apps), and idle `ScreensaverActivity`.
- **Optical Liquid Glass & Shibma Theme Studio (`:core:design`, `:feature:studio`):**
  - 6 themes (`Shibma Liquid Glass`, `Shibma Minimal`, `Google TV Inspired`, `Apple TV Inspired`, `Cyberpunk`, `AMOLED Dark`), Light/Dark modes, custom HEX/RGB accent picker, icon shapes, font styles, downsampled custom wallpapers & adaptive wallpaper color extraction.
  - All 12 optical Glass customization sliders (`Transparency`, `Blur Radius`, `Refraction`, `Chromatic Dispersion`, `Edge Brightness`, `Reflection`, `Fresnel Glow`, `Glass Thickness`, `Ambient Glow`, `Highlight Sweep Speed`, `Corner Illumination`, `Profile Mode: Auto / Legacy 7.1.2 / Advanced Android 12+ GPU`).
  - Full JSON Theme Export/Import and complete Launcher Configuration Backup/Restore.
- **Direct Self-Updater (`SelfUpdateChecker`) & APK Verification:**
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
- Multi-module Android starter project (`minSdk = 24`, `compileSdk = 35`) using native Android Views, `RecyclerView`, and custom `Canvas` shaders (`:app`, `:core:design`, `:core:system`, `:feature:home`, `:feature:devicentre`, `:feature:remote`).
- **Phase 1 Core Launcher (`HomeActivity`):**
  - TV 720p-aware dashboard header (clock, date, network status, live memory usage, quick shortcuts for Live TV, Device Centre, and Home recovery).
  - Favorite horizontal dock + D-pad-navigable app grid with `RecyclerView` icon caching and `onTrimMemory()` awareness.
  - Safe Stock Launcher preservation (`StockLauncherGuard`) and dynamic Live TV package discovery.
- **Liquid Glass Core (`LiquidGlassCardView` & `ThemeEngine`):**
  - Legacy Glass (API 24+ Android 7.1.2 compatible) with rounded specular Fresnel perimeter highlights, chromatic R/B/violet edge sweep gradients, inner meniscus sheen, and focus-dependent edge lighting.
  - Support hooks for Advanced Glass profiles and full customization configs.
- **Device Centre, Air Mouse & APK Verification Module Foundations:**
  - Live RAM, storage, CPU/ABI, and display metrics in `DeviceCentreActivity`.
  - Native `AirMouseOverlayView` supporting Classic, Prism, and Dot pointer styles.
- GitHub Actions CI workflow (`.github/workflows/build-apk.yml`) and unit tests.
