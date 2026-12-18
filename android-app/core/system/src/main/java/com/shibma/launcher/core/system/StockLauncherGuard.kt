package com.shibma.launcher.core.system

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ResolveInfo
import android.os.Build
import android.provider.Settings

/**
 * Preserves the OEM stock launcher and vendor TV environment.
 * Shibma Launcher never disables, uninstalls, or hides system packages.
 */
object StockLauncherGuard {

    data class HomeAppCandidate(
        val packageName: String,
        val activityName: String,
        val label: String
    )

    @Suppress("DEPRECATION")
    fun findOtherHomeLaunchers(context: Context): List<HomeAppCandidate> {
        val pm = context.packageManager
        val homeIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        val matches: List<ResolveInfo> = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.queryIntentActivities(homeIntent, PackageManager.ResolveInfoFlags.of(0L))
        } else {
            pm.queryIntentActivities(homeIntent, 0)
        }

        return matches.mapNotNull { info ->
            val act = info.activityInfo ?: return@mapNotNull null
            if (act.packageName == context.packageName) return@mapNotNull null
            HomeAppCandidate(
                packageName = act.packageName,
                activityName = act.name,
                label = info.loadLabel(pm)?.toString()?.ifBlank { act.packageName } ?: act.packageName
            )
        }
    }

    fun launchOriginalLauncher(context: Context): Boolean {
        val candidate = findOtherHomeLaunchers(context).firstOrNull() ?: return false
        val intent = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_HOME)
            component = ComponentName(candidate.packageName, candidate.activityName)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED
        }
        return runCatching {
            context.startActivity(intent)
            true
        }.getOrDefault(false)
    }

    fun openSystemHomeChooser(context: Context): Boolean {
        val homeSettings = Intent(Settings.ACTION_HOME_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return runCatching {
            context.startActivity(homeSettings)
            true
        }.getOrElse {
            val fallback = Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            runCatching {
                context.startActivity(fallback)
                true
            }.getOrDefault(false)
        }
    }
}
