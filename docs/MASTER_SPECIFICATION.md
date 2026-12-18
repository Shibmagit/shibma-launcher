# SHIBMA LAUNCHER — Complete Product Concept & Master Feature Specification

**Version:** 2.0 — Consolidated Final Draft  
**Status:** Concept and planning  
**Category:** Android TV Launcher / Smart TV Interface  

---

## 1. PRODUCT OVERVIEW

Shibma Launcher is a premium, lightweight and highly customizable Android TV launcher designed to transform existing Android TV boxes into a modern smart TV experience.

It combines sophisticated visual design, extensive personalization, application management, an integrated app marketplace and advanced remote-control compatibility.

Its primary target is older Android TV hardware with limited resources, especially 1 GB RAM devices.

### Product ecosystem

| Product | Purpose |
|---|---|
| **Shibma Launcher** | Main Android TV launcher |
| **Shibma Store** | Integrated application marketplace |
| **CARO TV Remote** | Companion remote-control application |
| **Shibma Theme Studio** | Theme and appearance customization |
| **Shibma Device Centre** | Device information and utilities |

### Target hardware

- Amlogic GXLX
- P281 board
- `UiSTB-20F`
- Android 7.1.2 (API 25) as a known compatibility target
- 1 GB RAM
- 1280 × 720 display as a known target configuration

The launcher should also support other Android TV devices wherever their Android version and hardware permit.

---

## 2. DESIGN PHILOSOPHY

Shibma Launcher follows six core principles:

1. **Premium design:** A modern, sophisticated interface.
2. **Lightweight performance:** Designed for low-memory devices.
3. **Complete customization:** Extensive control over appearance and behaviour.
4. **Compatibility:** Preserve existing manufacturer functionality.
5. **Modularity:** Optional features should not unnecessarily consume resources.
6. **Remote-first usability:** Every important operation should work with a TV remote.

The launcher should not feel like a restricted or outdated interface simply because it runs on older hardware.

---

## 3. HOME SCREEN

The home screen is the central part of the experience.

### Application management
- Customizable application dock
- Favourite applications
- Recently opened applications
- Recently installed applications
- Pinned applications
- Custom application categories
- Hide and show applications
- Rearrange applications
- Customizable grid (adjustable rows & columns)
- Adjustable icon sizes
- Custom application labels
- Application sorting, search & shortcuts

### Dashboard
- Clock & date
- Network status & device status
- Storage information
- Optional weather
- Quick settings
- Live TV shortcut
- Recently used applications
- Customizable dashboard sections

### Layout options
- Minimal application grid
- Horizontal application dock
- Full-screen application drawer
- Content-oriented dashboard
- Modular customizable home screen

Users should be able to hide, rearrange and resize supported home screen elements.

---

## 4. LIQUID GLASS DESIGN SYSTEM

Liquid Glass is the primary visual identity of Shibma Launcher. It resembles physical optical glass rather than ordinary translucent UI panels.

### 4.1 Optical light refraction
- Light bending illusion around glass edges
- Rainbow-like chromatic dispersion (red, blue and violet spectral separation)
- Prismatic edge highlights, rounded-corner refraction & edge distortion
- Light concentration around corners & dynamic spectral reflections

### 4.2 Fresnel illumination
- Brightened glass edges & variable edge intensity
- Focus-dependent edge illumination & soft ambient edge lighting
- Realistic glass boundary highlights

### 4.3 Reflections
- Specular reflections, moving light streaks & animated light sweeps
- Corner highlights, ambient reflections & reflective gradients

### 4.4 Glass depth
- Different glass thickness appearances, layered translucent panels & floating cards
- Background depth, frosted surfaces & adjustable transparency levels

### 4.5 Dynamic liquid effects
- Smooth liquid transitions, fluid focus movement & animated highlights
- Subtle surface motion, dynamic ambient glow & adaptive glass tint

### 4.6 Wallpaper interaction
- Glass colour adapts to wallpaper, background-dependent highlights
- Adaptive ambient lighting & simulated background distortion

### 4.7 Customization controls
Users can adjust: Transparency, Blur, Refraction, Chromatic dispersion, Edge brightness, Reflection intensity, Glass tint, Fresnel intensity, Glass thickness appearance, Ambient glow, Highlight animation speed, and Corner illumination.

### 4.8 Glass rendering profiles
- **Legacy Glass (Android 7.1.2+):** Pre-rendered optical textures, gradient-based edge lighting, lightweight transparency, simulated refraction, static or minimal animations.
- **Advanced Glass (Android 12/13+):** GPU shader effects, advanced edge refraction, real-time blur where supported, dynamic optical highlights, sophisticated visual distortion.

---

## 5. THEME ENGINE

### Built-in themes
- **Shibma Liquid Glass:** Translucent surfaces, prismatic refraction, floating cards, soft reflections, fluid transitions.
- **Shibma Minimal:** Flat surfaces, compact grid, minimal animation, fast navigation.
- **Google TV Inspired:** Rounded cards, modern blue accents, content-oriented appearance.
- **Apple TV Inspired:** Large icons, minimalist layouts, elegant spacing.
- **Cyberpunk:** Neon colours, futuristic gradients, glowing focus effects.
- **AMOLED Dark:** Predominantly black surfaces, high contrast, minimal effects.

### Theme customization
- Custom accent colours & RGB/HEX colour picker
- Icon packs, custom fonts & icon shapes
- Wallpapers, gradients & background transparency
- Focus borders, selection effects, animation speed, Light/Dark modes
- Theme import/export & downloadable themes

---

## 6. SHIBMA THEME STUDIO

Dedicated customization centre organized into:
- **Appearance:** Theme selection, wallpapers, colours, fonts, icons.
- **Liquid Glass:** Refraction, chromatic dispersion, transparency, reflection, edge lighting, blur, ambient glow.
- **Home Screen:** Layout, dock, application grid, section visibility, icon sizing.
- **Navigation:** Focus appearance, selection animations, remote behaviour.
- **Performance:** Low RAM Mode, animation quality, image caching, background activity.

---

## 7. SHIBMA STORE

Modular integrated application marketplace.

- **Features:** Catalogue, search, categories, descriptions, screenshots, versions, size, download manager, installer, update manager, installed apps list, download history, favourites, version history.
- **Categories:** Entertainment, Streaming, Media players, Browsers, Games, Utilities, File managers, Music, Productivity, Android TV tools.
- **Advanced:** Android TV compatibility filtering, CPU architecture info, min Android version, remote compatibility indicator, lightweight recommendations, open-source apps, USB/local APK install, Phone-to-TV APK transfer via QR pairing, trusted repositories, update notifications.
- **Security:** APK signature verification, source & permission info, unknown-source warnings, explicit approval, zero silent installation.

---

## 8. APPLICATION MANAGER

Installed list, icons, versions, storage usage, launch, uninstall user apps, open app settings, clear supported caches, hide/restore apps, manage favourites, inspect compatibility. System apps are protected from accidental removal.

---

## 9. LIVE TV AND MANUFACTURER INTEGRATION

Critical compatibility guarantees:
- Stock launcher remains installed and enabled.
- Manufacturer services and applications remain untouched.
- Live TV remains accessible and existing remote functionality & system settings are preserved.
- **Live TV integration:** Auto-discover vendor Live TV package/activity, launch cleanly, allow pinning to dock, return to Shibma cleanly.
- **Recovery features:** Open original launcher, restore original default Home app, reset Shibma settings, crash recovery, preserve system components.

---

## 10. CARO TV REMOTE & AIR MOUSE INTEGRATION

Companion remote project: https://github.com/Shibmagit/caro-tv-remote

- Compatible with Wi-Fi ADB, Bluetooth HID, IR control, standard Android mouse events, third-party air mice, and optional future CARO-specific input bridge.
- Never relies exclusively on Bluetooth mouse HID (as older firmware may ignore BT mouse reports).
- **Air Mouse Support:** On-screen cursor, smooth motion, click/right-click, scrolling, sensitivity/speed/acceleration, auto-hide & wake, D-pad coexistence, automatic input detection.
- **Pointer Themes:** Classic, Prism (transparent glass with rainbow edges), Dot (minimal glowing ring), Custom; plus size, trail, speed, auto-hide delay, and Settings → Remote & Input test screen.

---

## 11–18. UTILITIES, LOW RAM MODE & MODULES

- **Quick Settings Panel:** Wi-Fi, Bluetooth, network info, display/sound/storage shortcuts, app manager, launcher settings, Live TV, permitted restart.
- **Device Information Centre:** Total/available RAM, storage, CPU/ABI, Android/firmware version, display resolution/refresh rate, Wi-Fi/Ethernet/BT/USB, uptime (distinguishing unprivileged vs elevated stats).
- **Low RAM Mode (Mandatory):** Target `~30–50 MB` idle RAM / `~60–90 MB` active RAM (to be measured on target hardware). Disables non-essential animations, bounds icon cache, avoids loading hidden icons, static backgrounds, trims caches under `onTrimMemory()`.
- **Screensaver & Ambient Mode:** Clock, date, landscape wallpapers, slideshow, ambient gradients, activation delay & sleep timer.
- **Built-in File Manager:** Internal/USB storage, downloads, APK install, file ops, wallpaper management via supported Android storage APIs.
- **Phone Companion:** QR pairing, local Wi-Fi APK/wallpaper/theme transfer, layout backup, explicit approval.
- **Backup & Restore:** Settings, themes, icon configs, app layout export/import.
- **Security & Personalization:** Profiles where supported, PIN protection, parental controls, transparent permissions, zero telemetry/analytics.

---

## 19–22. ARCHITECTURE & DEVELOPMENT PRIORITIES

- **Modules:** Core Launcher, Theme Engine, Customization, Shibma Store, Device Centre, Remote Integration, Optional Tools.
- **Performance Rules:** Native Android rendering, `RecyclerView`, bounded image caching, lazy loading, no WebView or heavyweight runtime dependency.
- **Phases:** 1. Core Launcher -> 2. Visual Identity -> 3. Remote Compatibility -> 4. Shibma Store -> 5. Device Utilities -> 6. Optimization -> 7. Expansion.
