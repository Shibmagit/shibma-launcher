package com.shibma.launcher.core.system

import android.content.Context

/**
 * Lightweight crash-loop recovery guard:
 * If HomeActivity restarts 3 times within 12 seconds without reaching a stable pause/destroy,
 * Safe Mode activates automatically (disabling live GPU shaders & heavy effects) until dismissed.
 */
object CrashRecoveryGuard {

    private const val PREFS_NAME = "shibma_recovery_guard"
    private const val KEY_COUNT = "rapid_boot_count"
    private const val KEY_LAST_MS = "last_boot_ms"
    private const val KEY_SAFE_MODE = "safe_mode_active"
    private const val RAPID_WINDOW_MS = 12_000L
    private const val TRIP_THRESHOLD = 3

    fun recordLaunchStart(context: Context): Boolean {
        val p = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val now = System.currentTimeMillis()
        val last = p.getLong(KEY_LAST_MS, 0L)
        val prevCount = if (last > 0L && now - last < RAPID_WINDOW_MS) p.getInt(KEY_COUNT, 0) else 0
        val nextCount = prevCount + 1
        val tripped = nextCount >= TRIP_THRESHOLD
        val safeNow = tripped || p.getBoolean(KEY_SAFE_MODE, false)
        p.edit()
            .putLong(KEY_LAST_MS, now)
            .putInt(KEY_COUNT, nextCount)
            .putBoolean(KEY_SAFE_MODE, safeNow)
            .apply()
        return safeNow
    }

    fun markHealthySession(context: Context) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putInt(KEY_COUNT, 0)
            .apply()
    }

    fun isSafeModeActive(context: Context): Boolean =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).getBoolean(KEY_SAFE_MODE, false)

    fun clearSafeMode(context: Context) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putInt(KEY_COUNT, 0)
            .putBoolean(KEY_SAFE_MODE, false)
            .apply()
    }
}
