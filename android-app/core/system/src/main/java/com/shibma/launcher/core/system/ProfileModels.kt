package com.shibma.launcher.core.system

import org.json.JSONArray
import org.json.JSONObject

/**
 * Lightweight local TV profiles (Family / Kids / Guest / Custom).
 * Independent of OS multi-user accounts so it works identically on every Android 7–15 TV box.
 */
data class LauncherProfile(
    val id: String,
    val name: String,
    val isKidsMode: Boolean = false,
    val restrictToPinnedInKids: Boolean = false,
    val accentOverride: Int? = null
) {
    fun toJsonObject(): JSONObject = JSONObject().apply {
        put("id", id)
        put("name", name)
        put("isKidsMode", isKidsMode)
        put("restrictToPinnedInKids", restrictToPinnedInKids)
        if (accentOverride != null) put("accentOverride", accentOverride)
    }

    companion object {
        const val DEFAULT_ID = "family"
        const val KIDS_ID = "kids"
        const val GUEST_ID = "guest"

        val DEFAULTS: List<LauncherProfile> = listOf(
            LauncherProfile(id = DEFAULT_ID, name = "Family", isKidsMode = false),
            LauncherProfile(id = KIDS_ID, name = "Kids", isKidsMode = true, restrictToPinnedInKids = true, accentOverride = 0xFF10B981.toInt()),
            LauncherProfile(id = GUEST_ID, name = "Guest", isKidsMode = false, accentOverride = 0xFFF59E0B.toInt())
        )

        fun fromJsonObject(obj: JSONObject): LauncherProfile? {
            val id = obj.optString("id", "").trim()
            val name = obj.optString("name", "").trim()
            if (id.isBlank() || name.isBlank()) return null
            val accent = if (obj.has("accentOverride") && !obj.isNull("accentOverride")) obj.getInt("accentOverride") else null
            return LauncherProfile(
                id = id,
                name = name,
                isKidsMode = obj.optBoolean("isKidsMode", false),
                restrictToPinnedInKids = obj.optBoolean("restrictToPinnedInKids", false),
                accentOverride = accent
            )
        }

        fun serializeList(profiles: List<LauncherProfile>): String {
            val arr = JSONArray()
            profiles.forEach { arr.put(it.toJsonObject()) }
            return arr.toString()
        }

        fun parseList(raw: String?): List<LauncherProfile> {
            if (raw.isNullOrBlank()) return DEFAULTS
            return runCatching {
                val arr = JSONArray(raw)
                val out = ArrayList<LauncherProfile>(arr.length())
                for (i in 0 until arr.length()) {
                    arr.optJSONObject(i)?.let { fromJsonObject(it) }?.let { out.add(it) }
                }
                if (out.isEmpty()) DEFAULTS else out
            }.getOrDefault(DEFAULTS)
        }
    }
}

/**
 * Pure-Kotlin helper for day/night theme scheduling (handles overnight windows like 19:00 -> 07:00).
 */
object DayNightSchedule {
    fun isNightHour(currentHour: Int, dayStartHour: Int, nightStartHour: Int): Boolean {
        val h = currentHour.coerceIn(0, 23)
        val day = dayStartHour.coerceIn(0, 23)
        val night = nightStartHour.coerceIn(0, 23)
        if (day == night) return false
        return if (day < night) {
            h < day || h >= night
        } else {
            h >= night && h < day
        }
    }
}
