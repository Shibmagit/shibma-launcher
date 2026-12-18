package com.shibma.launcher.core.system

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.content.pm.ResolveInfo
import android.os.Build
import java.util.concurrent.Executors

data class AppEntry(
    val label: String,
    val packageName: String,
    val activityName: String,
    val isTvLeanback: Boolean,
    val isSystemApp: Boolean
) {
    fun buildLaunchIntent(): Intent = Intent(Intent.ACTION_MAIN).apply {
        addCategory(if (isTvLeanback) Intent.CATEGORY_LEANBACK_LAUNCHER else Intent.CATEGORY_LAUNCHER)
        component = ComponentName(packageName, activityName)
        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED
    }
}

class AppDiscoveryRepository(private val context: Context) {

    private val executor = Executors.newSingleThreadExecutor()

    fun loadInstalledAppsAsync(
        hiddenPackages: Set<String> = emptySet(),
        onResult: (List<AppEntry>) -> Unit
    ) {
        executor.execute {
            val apps = discoverApps(hiddenPackages)
            onResult(apps)
        }
    }

    fun discoverApps(hiddenPackages: Set<String> = emptySet()): List<AppEntry> {
        val pm = context.packageManager
        val selfPkg = context.packageName
        val map = LinkedHashMap<String, AppEntry>()

        // Prefer Leanback TV entries when present, then fall back to standard launcher entries
        queryCategory(pm, Intent.CATEGORY_LEANBACK_LAUNCHER, isTv = true).forEach { entry ->
            if (entry.packageName != selfPkg && entry.packageName !in hiddenPackages) {
                map[entry.packageName] = entry
            }
        }
        queryCategory(pm, Intent.CATEGORY_LAUNCHER, isTv = false).forEach { entry ->
            if (entry.packageName != selfPkg &&
                entry.packageName !in hiddenPackages &&
                !map.containsKey(entry.packageName)
            ) {
                map[entry.packageName] = entry
            }
        }

        return map.values.sortedBy { it.label.lowercase() }
    }

    fun findLiveTvIntent(): Intent? {
        val pm = context.packageManager
        for (pkg in KNOWN_LIVE_TV_PACKAGES) {
            val leanback = pm.getLeanbackLaunchIntentForPackage(pkg)
            if (leanback != null) {
                return leanback.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            val launch = pm.getLaunchIntentForPackage(pkg)
            if (launch != null) {
                return launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        }
        return null
    }

    @Suppress("DEPRECATION")
    private fun queryCategory(pm: PackageManager, category: String, isTv: Boolean): List<AppEntry> {
        val intent = Intent(Intent.ACTION_MAIN).addCategory(category)
        val resolved: List<ResolveInfo> = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.queryIntentActivities(intent, PackageManager.ResolveInfoFlags.of(0L))
        } else {
            pm.queryIntentActivities(intent, 0)
        }
        return resolved.mapNotNull { info ->
            val act = info.activityInfo ?: return@mapNotNull null
            val appInfo = act.applicationInfo
            val isSys = (appInfo.flags and ApplicationInfo.FLAG_SYSTEM) != 0
            AppEntry(
                label = info.loadLabel(pm)?.toString()?.ifBlank { act.packageName } ?: act.packageName,
                packageName = act.packageName,
                activityName = act.name,
                isTvLeanback = isTv,
                isSystemApp = isSys
            )
        }
    }

    companion object {
        private val KNOWN_LIVE_TV_PACKAGES = listOf(
            "com.droidlogic.tvinput",
            "com.google.android.tv",
            "com.android.tv",
            "com.mediatek.tvinput",
            "com.amlogic.dtvplayer"
        )
    }
}
