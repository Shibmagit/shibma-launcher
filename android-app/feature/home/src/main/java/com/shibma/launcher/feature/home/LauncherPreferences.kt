package com.shibma.launcher.feature.home

import android.content.Context
import com.shibma.launcher.core.design.ThemePreset

class LauncherPreferences(context: Context) {

    private val prefs = context.getSharedPreferences("shibma_launcher_prefs", Context.MODE_PRIVATE)

    fun getThemePreset(): ThemePreset {
        val raw = prefs.getString("theme_preset", ThemePreset.SHIBMA_LIQUID_GLASS.name)
        return runCatching { ThemePreset.valueOf(raw!!) }.getOrDefault(ThemePreset.SHIBMA_LIQUID_GLASS)
    }

    fun setThemePreset(preset: ThemePreset) {
        prefs.edit().putString("theme_preset", preset.name).apply()
    }

    fun isDarkMode(): Boolean = prefs.getBoolean("dark_mode", true)

    fun setDarkMode(dark: Boolean) {
        prefs.edit().putBoolean("dark_mode", dark).apply()
    }

    fun getPinnedPackages(): Set<String> =
        prefs.getStringSet("pinned_packages", emptySet())?.toSet() ?: emptySet()

    fun togglePinnedPackage(packageName: String): Boolean {
        val next = getPinnedPackages().toMutableSet()
        val added = if (next.contains(packageName)) {
            next.remove(packageName)
            false
        } else {
            next.add(packageName)
            true
        }
        prefs.edit().putStringSet("pinned_packages", next).apply()
        return added
    }

    fun getHiddenPackages(): Set<String> =
        prefs.getStringSet("hidden_packages", emptySet())?.toSet() ?: emptySet()

    fun hidePackage(packageName: String) {
        val next = getHiddenPackages().toMutableSet()
        next.add(packageName)
        prefs.edit().putStringSet("hidden_packages", next).apply()
    }

    fun clearHiddenPackages() {
        prefs.edit().remove("hidden_packages").apply()
    }
}
