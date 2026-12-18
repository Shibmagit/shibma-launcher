package com.shibma.launcher.feature.store

import android.os.Build

enum class StoreCategory(val title: String) {
    ALL("All"),
    MEDIA_PLAYERS("Media Players"),
    BROWSERS("Browsers"),
    FILE_MANAGERS("File Managers"),
    UTILITIES("TV Utilities"),
    REMOTE_TOOLS("Remote Tools")
}

data class StoreAppListing(
    val id: String,
    val name: String,
    val packageName: String,
    val versionName: String,
    val sizeMb: Float,
    val minSdk: Int,
    val supportedAbis: List<String>,
    val category: StoreCategory,
    val tvCompatible: Boolean,
    val remoteFriendly: Boolean,
    val lightweight: Boolean,
    val summary: String,
    val sourceLabel: String
) {
    fun isCompatibleWithDevice(
        deviceSdk: Int = Build.VERSION.SDK_INT,
        deviceAbis: Array<String> = Build.SUPPORTED_ABIS
    ): Boolean {
        if (deviceSdk < minSdk) return false
        return supportedAbis.any { abi -> abi == "universal" || deviceAbis.contains(abi) }
    }
}

object ShibmaStoreCatalogue {
    val SAMPLE_APPS = listOf(
        StoreAppListing(
            id = "caro-tv-remote",
            name = "CARO TV Remote",
            packageName = "com.uistb.remote",
            versionName = "1.2.0",
            sizeMb = 6.2f,
            minSdk = 24,
            supportedAbis = listOf("universal"),
            category = StoreCategory.REMOTE_TOOLS,
            tvCompatible = false,
            remoteFriendly = true,
            lightweight = true,
            summary = "Companion mobile remote (Wi-Fi ADB, Bluetooth HID, IR, 2D Touchpad & Voice).",
            sourceLabel = "GitHub Open Source"
        ),
        StoreAppListing(
            id = "smarttube-tv",
            name = "SmartTube (Preview Entry)",
            packageName = "com.liskovsoft.smarttubetv2.beta",
            versionName = "Catalogue Ready",
            sizeMb = 18.4f,
            minSdk = 19,
            supportedAbis = listOf("armeabi-v7a", "arm64-v8a"),
            category = StoreCategory.MEDIA_PLAYERS,
            tvCompatible = true,
            remoteFriendly = true,
            lightweight = true,
            summary = "D-pad optimized open-source media client friendly to 1 GB Android 7.1.2 TV boxes.",
            sourceLabel = "Trusted Open Source"
        ),
        StoreAppListing(
            id = "tv-file-commander",
            name = "Local & USB APK Installer (Phase 4)",
            packageName = "com.shibma.installer",
            versionName = "Module Planned",
            sizeMb = 1.5f,
            minSdk = 24,
            supportedAbis = listOf("universal"),
            category = StoreCategory.FILE_MANAGERS,
            tvCompatible = true,
            remoteFriendly = true,
            lightweight = true,
            summary = "Browse USB drives, verify APK signatures, and install with explicit user approval.",
            sourceLabel = "Shibma Core Module"
        )
    )
}
