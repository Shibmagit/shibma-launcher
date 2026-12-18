package com.shibma.launcher.core.system

import com.shibma.launcher.core.design.ThemeConfig
import org.json.JSONArray
import org.json.JSONObject

/**
 * Full configuration & layout backup export/import using pure org.json (no external runtime dependencies).
 */
object BackupRestoreManager {

    private const val SCHEMA_VERSION = 1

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
