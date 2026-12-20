package com.shibma.launcher.core.system

import android.content.Context
import com.shibma.launcher.core.design.GlassConfig
import com.shibma.launcher.core.design.ShaderConfig
import com.shibma.launcher.core.design.ThemeConfig
import org.json.JSONArray
import org.json.JSONObject
import java.security.MessageDigest

enum class HomeLayoutMode(val displayName: String) {
    MODULAR("Modular Dashboard"),
    MINIMAL_GRID("Minimal App Grid"),
    HORIZONTAL_DOCK("Horizontal Dock Spotlight"),
    FULL_DRAWER("Full-Screen App Drawer"),
    CONTENT_DASHBOARD("Content Dashboard")
}

enum class AppSortOrder(val displayName: String) {
    NAME_ASC("A → Z"),
    NAME_DESC("Z → A"),
    RECENTLY_USED("Recently Used"),
    RECENTLY_INSTALLED("Recently Installed"),
    CUSTOM("Custom Order")
}

enum class IconSizeMode(val displayName: String, val tileHeightDp: Int, val iconDp: Int) {
    COMPACT("Compact", 98, 40),
    MEDIUM("Standard", 118, 50),
    LARGE("Theatre Large", 136, 62)
}

enum class LowRamPreference(val displayName: String) {
    AUTO("Auto (Recommended)"),
    FORCE_ON("Always On"),
    FORCE_OFF("Off (Full Effects)")
}

/**
 * Unified persistent store for Shibma Launcher across Home, Theme Studio, Store, Remote & Utilities.
 */
class ShibmaPrefs(context: Context) {

    private val prefs = context.getSharedPreferences("shibma_launcher_v2", Context.MODE_PRIVATE)

    fun getThemeConfig(): ThemeConfig {
        val raw = prefs.getString("theme_config_json", null)
        return if (raw.isNullOrBlank()) ThemeConfig() else runCatching { ThemeConfig.fromJson(raw) }.getOrDefault(ThemeConfig())
    }

    fun saveThemeConfig(config: ThemeConfig) {
        prefs.edit().putString("theme_config_json", config.toJson()).apply()
    }

    fun getLayoutMode(): HomeLayoutMode =
        enumOrDefault(prefs.getString("home_layout", null), HomeLayoutMode.MODULAR)

    fun setLayoutMode(mode: HomeLayoutMode) {
        prefs.edit().putString("home_layout", mode.name).apply()
    }

    fun getGridColumns(): Int = prefs.getInt("grid_columns", 4).coerceIn(3, 6)

    fun setGridColumns(cols: Int) {
        prefs.edit().putInt("grid_columns", cols.coerceIn(3, 6)).apply()
    }

    fun getIconSizeMode(): IconSizeMode =
        enumOrDefault(prefs.getString("icon_size_mode", null), IconSizeMode.MEDIUM)

    fun setIconSizeMode(mode: IconSizeMode) {
        prefs.edit().putString("icon_size_mode", mode.name).apply()
    }

    fun getSortOrder(): AppSortOrder =
        enumOrDefault(prefs.getString("sort_order", null), AppSortOrder.NAME_ASC)

    fun setSortOrder(order: AppSortOrder) {
        prefs.edit().putString("sort_order", order.name).apply()
    }

    fun getLowRamPreference(): LowRamPreference =
        enumOrDefault(prefs.getString("low_ram_pref", null), LowRamPreference.AUTO)

    fun setLowRamPreference(pref: LowRamPreference) {
        prefs.edit().putString("low_ram_pref", pref.name).apply()
    }

    fun resolveLowRamActive(hardwareRecommends: Boolean): Boolean = when (getLowRamPreference()) {
        LowRamPreference.AUTO -> hardwareRecommends
        LowRamPreference.FORCE_ON -> true
        LowRamPreference.FORCE_OFF -> false
    }

    // Dashboard & Apple TV visual toggles
    fun showClockSection(): Boolean = prefs.getBoolean("dash_clock", true)
    fun setShowClockSection(v: Boolean) = prefs.edit().putBoolean("dash_clock", v).apply()
    fun showStatusMetrics(): Boolean = prefs.getBoolean("dash_metrics", true)
    fun setShowStatusMetrics(v: Boolean) = prefs.edit().putBoolean("dash_metrics", v).apply()
    fun showWeatherSection(): Boolean = prefs.getBoolean("dash_weather", false)
    fun setShowWeatherSection(v: Boolean) = prefs.edit().putBoolean("dash_weather", v).apply()
    fun showRecentRow(): Boolean = prefs.getBoolean("dash_recent", true)
    fun setShowRecentRow(v: Boolean) = prefs.edit().putBoolean("dash_recent", v).apply()
    fun showDockSection(): Boolean = prefs.getBoolean("dash_dock", true)
    fun setShowDockSection(v: Boolean) = prefs.edit().putBoolean("dash_dock", v).apply()
    fun isHeroShowcaseEnabled(): Boolean = prefs.getBoolean("hero_showcase_enabled", true)
    fun setHeroShowcaseEnabled(v: Boolean) = prefs.edit().putBoolean("hero_showcase_enabled", v).apply()
    fun isFocusGlideEnabled(): Boolean = prefs.getBoolean("focus_glide_enabled", true)
    fun setFocusGlideEnabled(v: Boolean) = prefs.edit().putBoolean("focus_glide_enabled", v).apply()

    // Weather (no hardcoded city — user searches globally via Open-Meteo Geocoding)
    fun getWeatherCity(): String = prefs.getString("weather_city", "") ?: ""
    fun setWeatherCoords(coords: String) = prefs.edit().putString("weather_city", coords).apply()
    fun getWeatherCityLabel(): String = prefs.getString("weather_city_label", "") ?: ""
    fun setWeatherCityLabel(label: String) = prefs.edit().putString("weather_city_label", label).apply()
    fun isWeatherFahrenheit(): Boolean = prefs.getBoolean("weather_fahrenheit", false)
    fun setWeatherFahrenheit(v: Boolean) = prefs.edit().putBoolean("weather_fahrenheit", v).apply()
    fun getCachedWeatherSummary(): String = prefs.getString("weather_cached", "") ?: ""
    fun setCachedWeatherSummary(summary: String) = prefs.edit().putString("weather_cached", summary).apply()

    // Universal TV settings (Overscan safe-area, Live TV override, Day/Night schedule, Clock/Greeting, Setup)
    fun getOverscanMarginDp(): Int = prefs.getInt("overscan_margin_dp", 0).coerceIn(0, 48)
    fun setOverscanMarginDp(dp: Int) = prefs.edit().putInt("overscan_margin_dp", dp.coerceIn(0, 48)).apply()
    fun getPreferredLiveTvPackage(): String = prefs.getString("preferred_live_tv_pkg", "") ?: ""
    fun setPreferredLiveTvPackage(pkg: String) = prefs.edit().putString("preferred_live_tv_pkg", pkg.trim()).apply()
    fun isDayNightScheduleEnabled(): Boolean = prefs.getBoolean("day_night_schedule_enabled", false)
    fun setDayNightScheduleEnabled(v: Boolean) = prefs.edit().putBoolean("day_night_schedule_enabled", v).apply()
    fun getDayStartHour(): Int = prefs.getInt("day_start_hour", 7).coerceIn(0, 23)
    fun setDayStartHour(h: Int) = prefs.edit().putInt("day_start_hour", h.coerceIn(0, 23)).apply()
    fun getNightStartHour(): Int = prefs.getInt("night_start_hour", 19).coerceIn(0, 23)
    fun setNightStartHour(h: Int) = prefs.edit().putInt("night_start_hour", h.coerceIn(0, 23)).apply()
    fun getClockFormatMode(): String = prefs.getString("clock_format_mode", "AUTO") ?: "AUTO" // AUTO, 12H, 24H
    fun setClockFormatMode(mode: String) = prefs.edit().putString("clock_format_mode", mode).apply()
    fun isGreetingEnabled(): Boolean = prefs.getBoolean("greeting_enabled", true)
    fun setGreetingEnabled(v: Boolean) = prefs.edit().putBoolean("greeting_enabled", v).apply()
    fun getGreetingName(): String = prefs.getString("greeting_name", "") ?: ""
    fun setGreetingName(name: String) = prefs.edit().putString("greeting_name", name.trim()).apply()
    fun isWatchNextEnabled(): Boolean = prefs.getBoolean("watch_next_enabled", true)
    fun setWatchNextEnabled(v: Boolean) = prefs.edit().putBoolean("watch_next_enabled", v).apply()
    fun isNowPlayingEnabled(): Boolean = prefs.getBoolean("now_playing_enabled", false)
    fun setNowPlayingEnabled(v: Boolean) = prefs.edit().putBoolean("now_playing_enabled", v).apply()
    fun isVoiceSearchEnabled(): Boolean = prefs.getBoolean("voice_search_enabled", true)
    fun setVoiceSearchEnabled(v: Boolean) = prefs.edit().putBoolean("voice_search_enabled", v).apply()
    fun isFirstRunCompleted(): Boolean = prefs.getBoolean("first_run_completed", false)
    fun setFirstRunCompleted(v: Boolean) = prefs.edit().putBoolean("first_run_completed", v).apply()
    fun hasAnySavedCustomization(): Boolean =
        prefs.contains("theme_config_json") || prefs.contains("pinned_packages") || prefs.contains("home_layout")

    // Lightweight local launcher profiles (Family / Kids / Guest / Custom)
    fun getProfiles(): List<LauncherProfile> =
        LauncherProfile.parseList(prefs.getString("launcher_profiles_json", null))

    fun saveProfiles(profiles: List<LauncherProfile>) {
        val safe = if (profiles.isEmpty()) LauncherProfile.DEFAULTS else profiles
        prefs.edit().putString("launcher_profiles_json", LauncherProfile.serializeList(safe)).apply()
    }

    fun getActiveProfileId(): String =
        prefs.getString("active_profile_id", LauncherProfile.DEFAULT_ID) ?: LauncherProfile.DEFAULT_ID

    fun getActiveProfile(): LauncherProfile {
        val id = getActiveProfileId()
        return getProfiles().firstOrNull { it.id == id } ?: getProfiles().first()
    }

    fun setActiveProfileId(id: String) {
        prefs.edit().putString("active_profile_id", id).apply()
    }

    fun addProfile(name: String, isKidsMode: Boolean, accentOverride: Int? = null): LauncherProfile {
        val cleanId = name.lowercase().replace(Regex("[^a-z0-9]+"), "_").trim('_').ifBlank { "profile_${System.currentTimeMillis()}" }
        val existing = getProfiles().toMutableList()
        val uniqueId = if (existing.any { it.id == cleanId }) "${cleanId}_${System.currentTimeMillis() % 1000}" else cleanId
        val created = LauncherProfile(id = uniqueId, name = name.trim(), isKidsMode = isKidsMode, restrictToPinnedInKids = isKidsMode, accentOverride = accentOverride)
        existing.add(created)
        saveProfiles(existing)
        return created
    }

    fun deleteProfile(id: String) {
        if (id == LauncherProfile.DEFAULT_ID) return
        val next = getProfiles().filterNot { it.id == id }
        saveProfiles(next)
        if (getActiveProfileId() == id) setActiveProfileId(LauncherProfile.DEFAULT_ID)
    }

    private fun profileKey(base: String): String {
        val id = getActiveProfileId()
        return if (id == LauncherProfile.DEFAULT_ID) base else "profile_${id}_$base"
    }

    // App collections (keeps ordered Top Shelf list synchronized with active profile's pinned set)
    fun getPinnedPackages(): Set<String> = prefs.getStringSet(profileKey("pinned_packages"), emptySet())?.toSet() ?: emptySet()

    fun setPinnedPackages(set: Set<String>) {
        val currentOrdered = getOrderedPinnedPackages().filter { it in set }.toMutableList()
        set.forEach { if (it !in currentOrdered) currentOrdered.add(it) }
        saveOrderedPinnedList(currentOrdered)
        prefs.edit().putStringSet(profileKey("pinned_packages"), set).apply()
    }

    fun getOrderedPinnedPackages(): List<String> {
        val rawSet = getPinnedPackages()
        val raw = prefs.getString(profileKey("pinned_packages_order_json"), null)
        val parsed = if (!raw.isNullOrBlank()) {
            runCatching {
                val arr = JSONArray(raw)
                (0 until arr.length()).map { arr.getString(it) }
            }.getOrDefault(emptyList())
        } else {
            emptyList()
        }
        val out = parsed.filter { it in rawSet }.toMutableList()
        rawSet.forEach { if (it !in out) out.add(it) }
        return out
    }

    fun movePinnedPackage(pkg: String, delta: Int): Boolean {
        val ordered = getOrderedPinnedPackages().toMutableList()
        val idx = ordered.indexOf(pkg)
        if (idx == -1) return false
        val target = (idx + delta).coerceIn(0, ordered.lastIndex)
        if (target == idx) return false
        ordered.removeAt(idx)
        ordered.add(target, pkg)
        saveOrderedPinnedList(ordered)
        return true
    }

    private fun saveOrderedPinnedList(list: List<String>) {
        val arr = JSONArray().apply { list.forEach { put(it) } }
        prefs.edit().putString(profileKey("pinned_packages_order_json"), arr.toString()).apply()
    }

    fun togglePinnedPackage(pkg: String): Boolean {
        val next = getPinnedPackages().toMutableSet()
        val ordered = getOrderedPinnedPackages().toMutableList()
        val added = if (next.contains(pkg)) {
            next.remove(pkg)
            ordered.remove(pkg)
            false
        } else {
            next.add(pkg)
            if (pkg !in ordered) ordered.add(pkg)
            true
        }
        saveOrderedPinnedList(ordered)
        prefs.edit().putStringSet(profileKey("pinned_packages"), next).apply()
        return added
    }

    fun getHiddenPackages(): Set<String> = prefs.getStringSet(profileKey("hidden_packages"), emptySet())?.toSet() ?: emptySet()
    fun setHiddenPackages(set: Set<String>) = prefs.edit().putStringSet(profileKey("hidden_packages"), set).apply()
    fun hidePackage(pkg: String) = setHiddenPackages(getHiddenPackages() + pkg)
    fun unhidePackage(pkg: String) = setHiddenPackages(getHiddenPackages() - pkg)
    fun clearHiddenPackages() = prefs.edit().remove(profileKey("hidden_packages")).apply()

    fun getLockedPackages(): Set<String> = prefs.getStringSet(profileKey("locked_packages"), emptySet())?.toSet() ?: emptySet()
    fun setLockedPackages(set: Set<String>) = prefs.edit().putStringSet(profileKey("locked_packages"), set).apply()
    fun toggleLockedPackage(pkg: String): Boolean {
        val next = getLockedPackages().toMutableSet()
        val locked = if (next.contains(pkg)) {
            next.remove(pkg); false
        } else {
            next.add(pkg); true
        }
        setLockedPackages(next)
        return locked
    }

    // Recent apps ordered newest-first
    fun getRecentPackages(): List<String> {
        val raw = prefs.getString("recent_packages_json", "[]") ?: "[]"
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { arr.getString(it) }
        }.getOrDefault(emptyList())
    }

    fun recordAppLaunched(pkg: String) {
        val list = getRecentPackages().filterNot { it == pkg }.toMutableList()
        list.add(0, pkg)
        val trimmed = list.take(12)
        val arr = JSONArray().apply { trimmed.forEach { put(it) } }
        prefs.edit().putString("recent_packages_json", arr.toString()).apply()
    }

    // Custom app labels & categories
    fun getCustomLabels(): Map<String, String> = readStringMap("custom_labels_json")
    fun setCustomLabel(pkg: String, label: String?) {
        val map = getCustomLabels().toMutableMap()
        if (label.isNullOrBlank()) map.remove(pkg) else map[pkg] = label.trim()
        writeStringMap("custom_labels_json", map)
    }

    fun getCustomCategories(): Map<String, Set<String>> {
        val raw = prefs.getString("custom_categories_json", "{}") ?: "{}"
        return runCatching {
            val obj = JSONObject(raw)
            val out = LinkedHashMap<String, Set<String>>()
            obj.keys().forEach { cat ->
                val arr = obj.optJSONArray(cat) ?: JSONArray()
                val pkgs = LinkedHashSet<String>()
                for (i in 0 until arr.length()) pkgs.add(arr.getString(i))
                out[cat] = pkgs
            }
            out
        }.getOrDefault(emptyMap())
    }

    fun saveCustomCategories(cats: Map<String, Set<String>>) {
        val obj = JSONObject()
        cats.forEach { (k, v) ->
            obj.put(k, JSONArray().apply { v.forEach { put(it) } })
        }
        prefs.edit().putString("custom_categories_json", obj.toString()).apply()
    }

    fun assignPackageToCategory(pkg: String, categoryName: String) {
        val map = getCustomCategories().toMutableMap()
        val set = map[categoryName]?.toMutableSet() ?: LinkedHashSet()
        set.add(pkg)
        map[categoryName] = set
        saveCustomCategories(map)
    }

    // Custom grid drag-and-drop ordering
    fun getCustomAppOrder(): List<String> {
        val raw = prefs.getString("custom_app_order_json", "[]") ?: "[]"
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { arr.getString(it) }
        }.getOrDefault(emptyList())
    }

    fun saveCustomAppOrder(orderedPackages: List<String>) {
        val arr = JSONArray().apply { orderedPackages.distinct().forEach { put(it) } }
        prefs.edit().putString("custom_app_order_json", arr.toString()).apply()
    }

    fun reorderAppRelative(draggedPkg: String, targetPkg: String, currentDisplayOrder: List<String>): List<String> {
        val merged = LinkedHashSet<String>(getCustomAppOrder())
        currentDisplayOrder.forEach { merged.add(it) }
        val list = merged.toMutableList()
        val fromIdx = list.indexOf(draggedPkg)
        val toIdx = list.indexOf(targetPkg)
        if (fromIdx >= 0 && toIdx >= 0 && fromIdx != toIdx) {
            list.removeAt(fromIdx)
            list.add(toIdx, draggedPkg)
            saveCustomAppOrder(list)
            setSortOrder(AppSortOrder.CUSTOM)
        }
        return list
    }

    // Remote / Air Mouse / CARO Bridge preferences
    fun isAirMouseEnabled(): Boolean = prefs.getBoolean("air_mouse_enabled", true)
    fun setAirMouseEnabled(v: Boolean) = prefs.edit().putBoolean("air_mouse_enabled", v).apply()
    fun getPointerStyle(): String = prefs.getString("pointer_style", "PRISM") ?: "PRISM"
    fun setPointerStyle(name: String) = prefs.edit().putString("pointer_style", name).apply()
    fun getPointerSizeDp(): Float = prefs.getFloat("pointer_size_dp", 24f).coerceIn(14f, 44f)
    fun setPointerSizeDp(v: Float) = prefs.edit().putFloat("pointer_size_dp", v).apply()
    fun getPointerSpeed(): Float = prefs.getFloat("pointer_speed", 1.2f).coerceIn(0.4f, 3.0f)
    fun setPointerSpeed(v: Float) = prefs.edit().putFloat("pointer_speed", v).apply()
    fun getPointerAutoHideSec(): Int = prefs.getInt("pointer_autohide_sec", 5).coerceIn(0, 30)
    fun setPointerAutoHideSec(v: Int) = prefs.edit().putInt("pointer_autohide_sec", v).apply()
    fun isCaroBridgeEnabled(): Boolean = prefs.getBoolean("caro_bridge_enabled", false)
    fun setCaroBridgeEnabled(v: Boolean) = prefs.edit().putBoolean("caro_bridge_enabled", v).apply()
    fun getCaroBridgePort(): Int = prefs.getInt("caro_bridge_port", 5566).coerceIn(1024, 65535)
    fun setCaroBridgePort(port: Int) = prefs.edit().putInt("caro_bridge_port", port).apply()

    // Screensaver, ambient delay & sleep timer
    fun getScreensaverDelayMinutes(): Int = prefs.getInt("screensaver_delay_min", 0)
    fun setScreensaverDelayMinutes(mins: Int) = prefs.edit().putInt("screensaver_delay_min", mins.coerceAtLeast(0)).apply()
    fun getSleepTimerMinutes(): Int = prefs.getInt("sleep_timer_min", 0).coerceAtLeast(0)
    fun setSleepTimerMinutes(mins: Int) {
        val clean = mins.coerceAtLeast(0)
        val endMs = if (clean > 0) System.currentTimeMillis() + clean * 60_000L else 0L
        prefs.edit()
            .putInt("sleep_timer_min", clean)
            .putLong("sleep_timer_end_ms", endMs)
            .apply()
    }
    fun getSleepTimerRemainingMinutes(): Int {
        val end = prefs.getLong("sleep_timer_end_ms", 0L)
        if (end <= 0L) return 0
        val diff = end - System.currentTimeMillis()
        if (diff <= 0L) return 0
        return ((diff + 59_999L) / 60_000L).toInt()
    }
    fun isSleepTimerExpired(): Boolean {
        val end = prefs.getLong("sleep_timer_end_ms", 0L)
        return end > 0L && System.currentTimeMillis() >= end
    }
    fun clearSleepTimer() = prefs.edit().putInt("sleep_timer_min", 0).putLong("sleep_timer_end_ms", 0L).apply()

    // In-launcher self-updater settings
    fun isAutoUpdateCheckEnabled(): Boolean = prefs.getBoolean("auto_update_check", true)
    fun setAutoUpdateCheckEnabled(v: Boolean) = prefs.edit().putBoolean("auto_update_check", v).apply()
    fun getLastDismissedUpdateTag(): String = prefs.getString("dismissed_update_tag", "") ?: ""
    fun setLastDismissedUpdateTag(tag: String) = prefs.edit().putString("dismissed_update_tag", tag).apply()

    // Store trusted repository URL & offline remote catalog cache
    fun getStoreRepoUrls(): Set<String> = prefs.getStringSet("store_repo_urls", emptySet())?.toSet() ?: emptySet()
    fun addStoreRepoUrl(url: String) = prefs.edit().putStringSet("store_repo_urls", getStoreRepoUrls() + url.trim()).apply()
    fun removeStoreRepoUrl(url: String) = prefs.edit().putStringSet("store_repo_urls", getStoreRepoUrls() - url).apply()
    fun getCachedStoreCatalogJson(): String? = prefs.getString("store_cached_catalog_json", null)?.ifBlank { null }
    fun setCachedStoreCatalogJson(json: String) = prefs.edit().putString("store_cached_catalog_json", json).apply()
    fun getStoreFavoriteIds(): Set<String> = prefs.getStringSet("store_favs", emptySet())?.toSet() ?: emptySet()
    fun toggleStoreFavorite(id: String) {
        val next = getStoreFavoriteIds().toMutableSet()
        if (!next.add(id)) next.remove(id)
        prefs.edit().putStringSet("store_favs", next).apply()
    }

    // Security PIN lock (SHA-256)
    fun hasPinLock(): Boolean = !prefs.getString("pin_hash", null).isNullOrBlank()
    fun setPin(pin: String?) {
        if (pin.isNullOrBlank()) {
            prefs.edit().remove("pin_hash").apply()
        } else {
            prefs.edit().putString("pin_hash", sha256(pin)).apply()
        }
    }
    fun verifyPin(pin: String): Boolean {
        val expected = prefs.getString("pin_hash", null) ?: return true
        return expected == sha256(pin)
    }

    fun resetAppearanceSettings() {
        val cur = getThemeConfig()
        val def = ThemeConfig()
        saveThemeConfig(
            cur.copy(
                preset = def.preset,
                isDark = def.isDark,
                customAccentColor = null,
                iconShape = def.iconShape,
                fontChoice = def.fontChoice,
                wallpaperStyle = def.wallpaperStyle,
                customWallpaperUri = null,
                backgroundDimAlpha = def.backgroundDimAlpha
            )
        )
    }

    fun resetAccentColor() {
        saveThemeConfig(getThemeConfig().copy(customAccentColor = null))
    }

    fun resetWallpaperSettings() {
        val def = ThemeConfig()
        saveThemeConfig(
            getThemeConfig().copy(
                wallpaperStyle = def.wallpaperStyle,
                customWallpaperUri = null,
                backgroundDimAlpha = def.backgroundDimAlpha
            )
        )
    }

    fun resetLiquidGlassSettings() {
        saveThemeConfig(getThemeConfig().copy(glass = GlassConfig()))
    }

    fun resetShaderSettings() {
        saveThemeConfig(getThemeConfig().copy(shader = ShaderConfig()))
    }

    fun resetUniversalTvSettings() {
        prefs.edit()
            .remove("overscan_margin_dp")
            .remove("preferred_live_tv_pkg")
            .remove("day_night_schedule_enabled")
            .remove("day_start_hour")
            .remove("night_start_hour")
            .remove("clock_format_mode")
            .remove("greeting_enabled")
            .remove("greeting_name")
            .remove("weather_city")
            .remove("weather_city_label")
            .remove("weather_fahrenheit")
            .remove("weather_cached")
            .remove("watch_next_enabled")
            .remove("now_playing_enabled")
            .remove("voice_search_enabled")
            .apply()
    }

    fun resetHomeScreenSettings() {
        prefs.edit()
            .remove("home_layout")
            .remove("grid_columns")
            .remove("icon_size_mode")
            .remove("sort_order")
            .remove("dash_clock")
            .remove("dash_metrics")
            .remove("dash_weather")
            .remove("dash_recent")
            .remove("dash_dock")
            .remove("hero_showcase_enabled")
            .apply()
    }

    fun resetNavigationSettings() {
        val def = ThemeConfig()
        saveThemeConfig(
            getThemeConfig().copy(
                animationSpeed = def.animationSpeed,
                focusBorderWidthDp = def.focusBorderWidthDp,
                reduceMotion = def.reduceMotion,
                parallaxTilt = def.parallaxTilt
            )
        )
        prefs.edit().remove("focus_glide_enabled").apply()
    }

    fun resetPerformanceSettings() {
        prefs.edit()
            .remove("low_ram_pref")
            .remove("auto_update_check")
            .remove("screensaver_delay_min")
            .remove("sleep_timer_min")
            .remove("sleep_timer_end_ms")
            .apply()
    }

    fun resetInputSettings() {
        prefs.edit()
            .remove("air_mouse_enabled")
            .remove("pointer_style")
            .remove("pointer_size_dp")
            .remove("pointer_speed")
            .remove("pointer_autohide_sec")
            .remove("caro_bridge_enabled")
            .remove("caro_bridge_port")
            .apply()
    }

    fun resetCustomAppOrder() {
        prefs.edit()
            .remove("custom_app_order_json")
            .putString("sort_order", AppSortOrder.NAME_ASC.name)
            .apply()
    }

    fun clearRecentPackages() {
        prefs.edit().remove("recent_packages_json").apply()
    }

    fun clearPinnedPackages() {
        prefs.edit()
            .remove(profileKey("pinned_packages"))
            .remove(profileKey("pinned_packages_order_json"))
            .apply()
    }

    fun resetAll() {
        prefs.edit().clear().apply()
    }

    private fun readStringMap(key: String): Map<String, String> {
        val raw = prefs.getString(key, "{}") ?: "{}"
        return runCatching {
            val obj = JSONObject(raw)
            val map = LinkedHashMap<String, String>()
            obj.keys().forEach { k -> map[k] = obj.getString(k) }
            map
        }.getOrDefault(emptyMap())
    }

    private fun writeStringMap(key: String, map: Map<String, String>) {
        val obj = JSONObject()
        map.forEach { (k, v) -> obj.put(k, v) }
        prefs.edit().putString(key, obj.toString()).apply()
    }

    private fun sha256(text: String): String {
        val bytes = MessageDigest.getInstance("SHA-256").digest(text.toByteArray())
        return bytes.joinToString("") { "%02x".format(it) }
    }

    private inline fun <reified E : Enum<E>> enumOrDefault(raw: String?, fallback: E): E {
        if (raw.isNullOrBlank()) return fallback
        return runCatching { enumValueOf<E>(raw) }.getOrDefault(fallback)
    }
}
