package com.shibma.launcher.core.system

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.content.pm.ResolveInfo
import android.graphics.Bitmap
import android.media.tv.TvContract
import android.media.tv.TvInputInfo
import android.media.tv.TvInputManager
import android.os.Build
import java.io.File
import java.util.concurrent.Executors

data class TvInputEntry(
    val id: String,
    val label: String,
    val typeLabel: String,
    val isPassthrough: Boolean,
    val launchIntent: Intent
)

data class TileVisual(
    val banner: Bitmap?,
    val icon: Bitmap?,
    val brandColor: Int
)

data class AppEntry(
    val label: String,
    val packageName: String,
    val activityName: String,
    val isTvLeanback: Boolean,
    val isSystemApp: Boolean,
    val versionName: String = "",
    val apkSizeMb: Float = 0f,
    val firstInstallTime: Long = 0L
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
        customLabels: Map<String, String> = emptyMap(),
        includeHidden: Boolean = false,
        onResult: (List<AppEntry>) -> Unit
    ) {
        executor.execute {
            val apps = discoverApps(hiddenPackages, customLabels, includeHidden)
            onResult(apps)
        }
    }

    @Suppress("DEPRECATION")
    fun discoverApps(
        hiddenPackages: Set<String> = emptySet(),
        customLabels: Map<String, String> = emptyMap(),
        includeHidden: Boolean = false
    ): List<AppEntry> {
        val pm = context.packageManager
        val selfPkg = context.packageName
        val map = LinkedHashMap<String, AppEntry>()

        queryCategory(pm, Intent.CATEGORY_LEANBACK_LAUNCHER, isTv = true, customLabels = customLabels).forEach { entry ->
            if (entry.packageName != selfPkg && (includeHidden || entry.packageName !in hiddenPackages)) {
                map[entry.packageName] = entry
            }
        }
        queryCategory(pm, Intent.CATEGORY_LAUNCHER, isTv = false, customLabels = customLabels).forEach { entry ->
            if (entry.packageName != selfPkg &&
                (includeHidden || entry.packageName !in hiddenPackages) &&
                !map.containsKey(entry.packageName)
            ) {
                map[entry.packageName] = entry
            }
        }
        return map.values.sortedBy { it.label.lowercase() }
    }

    fun loadTileVisual(
        entry: AppEntry,
        lowRamMode: Boolean,
        maxIconPx: Int
    ): TileVisual {
        val pm = context.packageManager
        val bannerMaxW = if (lowRamMode) 440 else 560
        val bannerMaxH = if (lowRamMode) 248 else 315

        val bannerDrawable = runCatching {
            pm.getActivityBanner(ComponentName(entry.packageName, entry.activityName))
                ?: pm.getApplicationBanner(entry.packageName)
        }.getOrNull()
        // Reject square/cramped logos misreported as banners so icons never get cropped top/bottom
        val isTrueWidescreenBanner = bannerDrawable != null &&
            bannerDrawable.intrinsicWidth >= 140 &&
            bannerDrawable.intrinsicHeight > 0 &&
            bannerDrawable.intrinsicWidth >= (bannerDrawable.intrinsicHeight * 1.25f)
        val bannerBmp = if (isTrueWidescreenBanner && bannerDrawable != null) {
            LowRamMonitor.toBoundedBannerBitmap(bannerDrawable, bannerMaxW, bannerMaxH)
        } else {
            null
        }

        val iconBmp = runCatching {
            val d = pm.getApplicationIcon(entry.packageName)
            LowRamMonitor.toBoundedBitmap(d, maxIconPx)
        }.getOrNull()

        val cachedBrand = LowRamMonitor.getCachedBrandColor(entry.packageName)
        val brandColor = cachedBrand ?: run {
            val sample = iconBmp ?: bannerBmp
            val extracted = if (sample != null) LowRamMonitor.extractVibrantBrandColor(sample) else 0xFF0A84FF.toInt()
            LowRamMonitor.cacheBrandColor(entry.packageName, extracted)
            extracted
        }
        return TileVisual(banner = bannerBmp, icon = iconBmp, brandColor = brandColor)
    }

    /**
     * Discovers Live TV & hardware HDMI / AV / Tuner inputs across Sony, TCL, Hisense, Philips,
     * Xiaomi, Shield, Chromecast, Amlogic, MediaTek, Realtek, and Allwinner Android TV devices.
     */
    fun discoverTvInputs(): List<TvInputEntry> {
        val out = ArrayList<TvInputEntry>()
        val tvMgr = runCatching { context.getSystemService(Context.TV_INPUT_SERVICE) as? TvInputManager }.getOrNull()
        if (tvMgr != null) {
            val inputs = runCatching { tvMgr.tvInputList }.getOrDefault(emptyList())
            for (info in inputs) {
                val label = runCatching { info.loadLabel(context)?.toString() }.getOrNull()
                    ?.takeIf { it.isNotBlank() } ?: info.id.substringAfterLast('/')
                val typeLabel = when (info.type) {
                    TvInputInfo.TYPE_HDMI -> "HDMI"
                    TvInputInfo.TYPE_TUNER -> "Tuner"
                    TvInputInfo.TYPE_COMPOSITE -> "AV"
                    TvInputInfo.TYPE_COMPONENT -> "Component"
                    TvInputInfo.TYPE_DISPLAY_PORT -> "DisplayPort"
                    TvInputInfo.TYPE_SVIDEO -> "S-Video"
                    TvInputInfo.TYPE_SCART -> "SCART"
                    TvInputInfo.TYPE_VGA -> "VGA"
                    else -> if (info.isPassthroughInput) "Input" else "Channel"
                }
                val uri = if (info.isPassthroughInput) {
                    TvContract.buildChannelUriForPassthroughInput(info.id)
                } else {
                    TvContract.buildChannelsUriForInput(info.id)
                }
                val intent = Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                if (intent.resolveActivity(context.packageManager) != null) {
                    out.add(
                        TvInputEntry(
                            id = info.id,
                            label = label,
                            typeLabel = typeLabel,
                            isPassthrough = info.isPassthroughInput,
                            launchIntent = intent
                        )
                    )
                }
            }
        }
        return out.sortedWith(compareBy<TvInputEntry>({ it.typeLabel != "HDMI" }, { it.typeLabel != "Tuner" }, { it.label.lowercase() }))
    }

    fun findLiveTvIntent(preferredPackage: String? = null): Intent? {
        val pm = context.packageManager
        if (!preferredPackage.isNullOrBlank()) {
            pm.getLeanbackLaunchIntentForPackage(preferredPackage)?.let { return it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
            pm.getLaunchIntentForPackage(preferredPackage)?.let { return it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
        }
        for (pkg in KNOWN_LIVE_TV_PACKAGES) {
            val leanback = pm.getLeanbackLaunchIntentForPackage(pkg)
            if (leanback != null) return leanback.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            val launch = pm.getLaunchIntentForPackage(pkg)
            if (launch != null) return launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        // Fallback: any TvInputManager tuner/live channels intent that resolves on this TV
        discoverTvInputs().firstOrNull { !it.isPassthrough }?.let { return it.launchIntent }
        return null
    }

    @Suppress("DEPRECATION")
    private fun queryCategory(
        pm: PackageManager,
        category: String,
        isTv: Boolean,
        customLabels: Map<String, String>
    ): List<AppEntry> {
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
            val defaultLabel = info.loadLabel(pm)?.toString()?.ifBlank { act.packageName } ?: act.packageName
            val finalLabel = customLabels[act.packageName]?.takeIf { it.isNotBlank() } ?: defaultLabel
            val pkgInfo = runCatching { pm.getPackageInfo(act.packageName, 0) }.getOrNull()
            val apkSize = runCatching { File(appInfo.sourceDir).length() / (1024f * 1024f) }.getOrDefault(0f)

            AppEntry(
                label = finalLabel,
                packageName = act.packageName,
                activityName = act.name,
                isTvLeanback = isTv,
                isSystemApp = isSys,
                versionName = pkgInfo?.versionName ?: "",
                apkSizeMb = apkSize,
                firstInstallTime = pkgInfo?.firstInstallTime ?: 0L
            )
        }
    }

    companion object {
        val KNOWN_LIVE_TV_PACKAGES = listOf(
            "com.google.android.tv",
            "com.android.tv",
            "com.sony.dtv.tvx",
            "com.sony.dtv.timers",
            "com.tcl.tv",
            "com.tcl.tvinput",
            "com.hisense.tv.launcher",
            "com.hisense.tv.livetv",
            "com.xiaomi.mitv.tvplayer",
            "com.mitv.tvhome",
            "org.droidlogic.tvinput",
            "com.droidlogic.tvinput",
            "com.amlogic.dtvplayer",
            "com.mediatek.tvinput",
            "com.mediatek.wwtv.tvcenter",
            "com.realtek.tvinput",
            "com.softwinner.tv",
            "org.tpv.tv",
            "ar.tvplayer.tv",
            "com.nst.iptvsmartersplayer",
            "org.xbmc.kodi"
        )
    }
}
