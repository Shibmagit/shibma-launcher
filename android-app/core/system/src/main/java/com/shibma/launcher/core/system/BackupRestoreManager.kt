package com.shibma.launcher.core.system

import com.shibma.launcher.core.design.ThemeConfig
import org.json.JSONArray
import org.json.JSONObject

/**
 * Full configuration & layout backup export/import using pure org.json (no external runtime dependencies).
 */
object BackupRestoreManager {

    private const val SCHEMA_VERSION = 2

    fun exportBackupJson(prefs: ShibmaPrefs): String {
        val root = JSONObject()
        root.put("schemaVersion", SCHEMA_VERSION)
        root.put("themeConfig", JSONObject(prefs.getThemeConfig().toJson()))
        root.put("layoutMode", prefs.getLayoutMode().name)
        root.put("gridColumns", prefs.getGridColumns())
        root.put("iconSizeMode", prefs.getIconSizeMode().name)
        root.put("sortOrder", prefs.getSortOrder().name)
        root.put("lowRamPref", prefs.getLowRamPreference().name)
        root.put("dashClock", prefs.showClockSection())
        root.put("dashMetrics", prefs.showStatusMetrics())
        root.put("dashWeather", prefs.showWeatherSection())
        root.put("dashRecent", prefs.showRecentRow())
        root.put("dashDock", prefs.showDockSection())
        root.put("heroShowcaseEnabled", prefs.isHeroShowcaseEnabled())
        root.put("focusGlideEnabled", prefs.isFocusGlideEnabled())
        root.put("screensaverDelayMin", prefs.getScreensaverDelayMinutes())
        root.put("overscanMarginDp", prefs.getOverscanMarginDp())
        root.put("preferredLiveTvPackage", prefs.getPreferredLiveTvPackage())
        root.put("dayNightScheduleEnabled", prefs.isDayNightScheduleEnabled())
        root.put("dayStartHour", prefs.getDayStartHour())
        root.put("nightStartHour", prefs.getNightStartHour())
        root.put("clockFormatMode", prefs.getClockFormatMode())
        root.put("greetingEnabled", prefs.isGreetingEnabled())
        root.put("greetingName", prefs.getGreetingName())
        root.put("weatherCity", prefs.getWeatherCity())
        root.put("weatherCityLabel", prefs.getWeatherCityLabel())
        root.put("weatherFahrenheit", prefs.isWeatherFahrenheit())
        root.put("watchNextEnabled", prefs.isWatchNextEnabled())
        root.put("nowPlayingEnabled", prefs.isNowPlayingEnabled())
        root.put("voiceSearchEnabled", prefs.isVoiceSearchEnabled())
        root.put("profiles", JSONArray(LauncherProfile.serializeList(prefs.getProfiles())))
        root.put("activeProfileId", prefs.getActiveProfileId())
        root.put("airMouseEnabled", prefs.isAirMouseEnabled())
        root.put("pointerStyle", prefs.getPointerStyle())
        root.put("pointerSizeDp", prefs.getPointerSizeDp().toDouble())
        root.put("pointerSpeed", prefs.getPointerSpeed().toDouble())
        root.put("caroBridgeEnabled", prefs.isCaroBridgeEnabled())
        root.put("caroBridgePort", prefs.getCaroBridgePort())

        root.put("pinnedPackages", JSONArray().apply { prefs.getPinnedPackages().forEach { put(it) } })
        root.put("hiddenPackages", JSONArray().apply { prefs.getHiddenPackages().forEach { put(it) } })
        root.put("lockedPackages", JSONArray().apply { prefs.getLockedPackages().forEach { put(it) } })

        val labelsObj = JSONObject()
        prefs.getCustomLabels().forEach { (k, v) -> labelsObj.put(k, v) }
        root.put("customLabels", labelsObj)

        val catsObj = JSONObject()
        prefs.getCustomCategories().forEach { (cat, set) ->
            catsObj.put(cat, JSONArray().apply { set.forEach { put(it) } })
        }
        root.put("customCategories", catsObj)
        return root.toString(2)
    }

    fun importBackupJson(prefs: ShibmaPrefs, rawJson: String) {
        val root = JSONObject(rawJson)
        root.optJSONObject("themeConfig")?.let { tObj ->
            prefs.saveThemeConfig(ThemeConfig.fromJson(tObj.toString()))
        }
        enumOrNull<HomeLayoutMode>(root.optString("layoutMode"))?.let { prefs.setLayoutMode(it) }
        if (root.has("gridColumns")) prefs.setGridColumns(root.getInt("gridColumns"))
        enumOrNull<IconSizeMode>(root.optString("iconSizeMode"))?.let { prefs.setIconSizeMode(it) }
        enumOrNull<AppSortOrder>(root.optString("sortOrder"))?.let { prefs.setSortOrder(it) }
        enumOrNull<LowRamPreference>(root.optString("lowRamPref"))?.let { prefs.setLowRamPreference(it) }
        if (root.has("dashClock")) prefs.setShowClockSection(root.getBoolean("dashClock"))
        if (root.has("dashMetrics")) prefs.setShowStatusMetrics(root.getBoolean("dashMetrics"))
        if (root.has("dashWeather")) prefs.setShowWeatherSection(root.getBoolean("dashWeather"))
        if (root.has("dashRecent")) prefs.setShowRecentRow(root.getBoolean("dashRecent"))
        if (root.has("dashDock")) prefs.setShowDockSection(root.getBoolean("dashDock"))
        if (root.has("heroShowcaseEnabled")) prefs.setHeroShowcaseEnabled(root.getBoolean("heroShowcaseEnabled"))
        if (root.has("focusGlideEnabled")) prefs.setFocusGlideEnabled(root.getBoolean("focusGlideEnabled"))
        if (root.has("screensaverDelayMin")) prefs.setScreensaverDelayMinutes(root.getInt("screensaverDelayMin"))
        if (root.has("overscanMarginDp")) prefs.setOverscanMarginDp(root.getInt("overscanMarginDp"))
        if (root.has("preferredLiveTvPackage")) prefs.setPreferredLiveTvPackage(root.optString("preferredLiveTvPackage", ""))
        if (root.has("dayNightScheduleEnabled")) prefs.setDayNightScheduleEnabled(root.getBoolean("dayNightScheduleEnabled"))
        if (root.has("dayStartHour")) prefs.setDayStartHour(root.getInt("dayStartHour"))
        if (root.has("nightStartHour")) prefs.setNightStartHour(root.getInt("nightStartHour"))
        if (root.has("clockFormatMode")) prefs.setClockFormatMode(root.optString("clockFormatMode", "AUTO"))
        if (root.has("greetingEnabled")) prefs.setGreetingEnabled(root.getBoolean("greetingEnabled"))
        if (root.has("greetingName")) prefs.setGreetingName(root.optString("greetingName", ""))
        if (root.has("weatherCity")) prefs.setWeatherCoords(root.optString("weatherCity", ""))
        if (root.has("weatherCityLabel")) prefs.setWeatherCityLabel(root.optString("weatherCityLabel", ""))
        if (root.has("weatherFahrenheit")) prefs.setWeatherFahrenheit(root.getBoolean("weatherFahrenheit"))
        if (root.has("watchNextEnabled")) prefs.setWatchNextEnabled(root.getBoolean("watchNextEnabled"))
        if (root.has("nowPlayingEnabled")) prefs.setNowPlayingEnabled(root.getBoolean("nowPlayingEnabled"))
        if (root.has("voiceSearchEnabled")) prefs.setVoiceSearchEnabled(root.getBoolean("voiceSearchEnabled"))
        root.optJSONArray("profiles")?.let { arr ->
            prefs.saveProfiles(LauncherProfile.parseList(arr.toString()))
        }
        if (root.has("activeProfileId")) prefs.setActiveProfileId(root.optString("activeProfileId", LauncherProfile.DEFAULT_ID))
        if (root.has("airMouseEnabled")) prefs.setAirMouseEnabled(root.getBoolean("airMouseEnabled"))
        if (root.has("pointerStyle")) prefs.setPointerStyle(root.getString("pointerStyle"))
        if (root.has("pointerSizeDp")) prefs.setPointerSizeDp(root.getDouble("pointerSizeDp").toFloat())
        if (root.has("pointerSpeed")) prefs.setPointerSpeed(root.getDouble("pointerSpeed").toFloat())
        if (root.has("caroBridgeEnabled")) prefs.setCaroBridgeEnabled(root.getBoolean("caroBridgeEnabled"))
        if (root.has("caroBridgePort")) prefs.setCaroBridgePort(root.getInt("caroBridgePort"))

        readStringSet(root.optJSONArray("pinnedPackages"))?.let { prefs.setPinnedPackages(it) }
        readStringSet(root.optJSONArray("hiddenPackages"))?.let { prefs.setHiddenPackages(it) }
        readStringSet(root.optJSONArray("lockedPackages"))?.let { prefs.setLockedPackages(it) }

        root.optJSONObject("customLabels")?.let { labels ->
            labels.keys().forEach { pkg -> prefs.setCustomLabel(pkg, labels.optString(pkg)) }
        }
        root.optJSONObject("customCategories")?.let { catsObj ->
            val map = LinkedHashMap<String, Set<String>>()
            catsObj.keys().forEach { cat ->
                readStringSet(catsObj.optJSONArray(cat))?.let { map[cat] = it }
            }
            prefs.saveCustomCategories(map)
        }
    }

    private fun readStringSet(arr: JSONArray?): Set<String>? {
        arr ?: return null
        val set = LinkedHashSet<String>()
        for (i in 0 until arr.length()) set.add(arr.getString(i))
        return set
    }

    private inline fun <reified E : Enum<E>> enumOrNull(name: String?): E? {
        if (name.isNullOrBlank()) return null
        return runCatching { enumValueOf<E>(name) }.getOrNull()
    }
}
