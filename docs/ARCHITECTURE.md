# Shibma Launcher Architecture & Memory Budget

## 1. Why Native Android Views + Custom Canvas/GL?

Target hardware (`UiSTB-20F` / Amlogic GXLX `p281`, **1 GB RAM**, Android 7.1.2, `1280×720`) leaves very limited headroom per backgrounded/persistent Home process alongside Kodi, YouTube, IPTV, or Live TV players.

Chosen UI architecture:
- **Native View hierarchy (`FrameLayout`, `LinearLayout`, `RecyclerView`)** compiled straight against standard AndroidX libraries (`appcompat`, `recyclerview`, `core-ktx`).
- **Zero WebView** and **zero multi-megabyte declarative UI runtime** in idle memory.
- **Modular Gradle structure**:

```text
:app                  -> Launcher Activity manifest, FileProvider & memory trim dispatch
  ├── :core:design    -> ThemeEngine, WallpaperDecoder, GlassConfig, LiquidGlassCardView & BackdropView
  ├── :core:system    -> LowRamMonitor, ShibmaPrefs, BackupRestoreManager, WeatherRepository, AppDiscovery, DeviceInfo, StockGuard
  └── :feature:
        ├── home      -> HomeActivity (5 layouts, categories, dock, recents, PIN lock), AppManagerActivity, ScreensaverActivity
        ├── studio    -> ThemeStudioActivity (12 glass sliders, wallpaper picker, fonts, JSON theme & backup/restore)
        ├── store     -> ShibmaStoreActivity, Repo JSON loader, ApkVerificationAndInstaller (SHA-256, cert & permissions check)
        ├── devicentre-> DeviceCentreActivity, FileManagerActivity & QR PhoneCompanionActivity
        └── remote    -> AirMouseOverlayView, InputSettingsActivity, CaroBridgeServer & optional Accessibility service
```

---

## 2. Memory & Lifecycle Budget

| State | Target Footprint | How It Is Enforced |
|---|---|---|
| **Idle on Home** | ~30–50 MB PSS | Bounded `LruCache` for icons (4–12 MB cap depending on `LowRamMonitor`), downsampled icons (`<= 128 px` at 720p), no background polling timers while paused. |
| **Navigating / Scrolling** | ~60–90 MB PSS | `RecyclerView` view recycling (`setItemViewCacheSize(4)` on Low RAM), zero hidden-app icon decoding, no video trailers. |
| **Background (Live TV / App active)** | Minimal footprint | `ShibmaApplication.onTrimMemory()` releases cached drawables and optional feature UI buffers on `TRIM_MEMORY_UI_HIDDEN` / `TRIM_MEMORY_RUNNING_LOW`. |

---

## 3. Liquid Glass Two-Profile Pipeline

`LiquidGlassCardView` renders physical optical glass cleanly across API levels:

1. **Legacy Glass Profile (API 24+ — Android 7.1.2 Primary Target):**
   - Renders using custom `Canvas` hardware-accelerated draw commands without allocating heavy offscreen framebuffers per card.
   - Simulates optical bevel refraction with directional **Fresnel corner highlights**, multi-stop **chromatic dispersion edge sweeps** (cyan/blue -> white -> violet/rose accents along the 1.2–2 dp rim), inner top meniscus sheen, and D-pad focus-driven edge illumination.
   - Supports optional lightweight animated light sweep when `LowRamMode` is disabled.

2. **Advanced Glass Profile (API 31 / 33+ — Newer Android TV Boxes):**
   - Automatically unlocks real-time `RenderEffect` backdrop blur and optional AGSL (`RuntimeShader`) curved lens refraction/dispersion only when `Build.VERSION.SDK_INT >= 31/33` **and** `LowRamMode` is inactive.

---

## 4. Stock Launcher & Live TV Preservation Contract

Shibma Launcher **never**:
- Calls `pm disable`, `pm hide`, or uninstalls the vendor launcher or Live TV packages.
- Modifies vendor TV input services (`com.droidlogic.*`, `com.android.tv`, etc.).

Instead, `:core:system`'s `StockLauncherGuard` and `AppDiscoveryRepository`:
- Declare `CATEGORY_HOME` / `CATEGORY_DEFAULT` cleanly in `:app/AndroidManifest.xml` so users can select Shibma in Android's **Default Home** settings (`ACTION_HOME_SETTINGS`) and switch back in one click.
- Dynamically discover the active non-Shibma launcher package (`ResolveInfo` for `CATEGORY_HOME`) and known Live TV packages/activities so users always have a direct shortcut to both **Live TV** and **Open Original Launcher**.

---

## 5. CARO TV Remote & Air Mouse Integration Contract

`:feature:remote` isolates pointer rendering (`AirMouseOverlayView`) and cursor state (`AirMouseController`, `PointerTheme`) from transport input:
- Consumes standard Android `ACTION_HOVER_MOVE` / `MotionEvent` (USB air mouse, ADB `EV_REL`, Bluetooth HID mouse where supported).
- Reserves an internal input-bridge interface (`CaroInputPacket`: `dx`, `dy`, `scrollV`, `scrollH`, `buttons`) so future versions of **CARO TV Remote** can stream low-latency gyro/touchpad air-mouse coordinates over local socket without refactoring `:feature:home`.
