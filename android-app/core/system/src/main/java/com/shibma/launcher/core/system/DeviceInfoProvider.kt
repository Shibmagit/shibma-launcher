package com.shibma.launcher.core.system

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import android.os.Environment
import android.os.StatFs
import android.os.SystemClock
import android.util.DisplayMetrics
import android.view.WindowManager

data class DeviceTelemetry(
    val model: String,
    val manufacturer: String,
    val board: String,
    val androidVersion: String,
    val sdkInt: Int,
    val cpuAbis: String,
    val resolutionText: String,
    val refreshRateHz: Int,
    val totalRamMb: Long,
    val availableRamMb: Long,
    val storageTotalGb: Float,
    val storageFreeGb: Float,
    val networkSummary: String,
    val uptimeMinutes: Long
)

object DeviceInfoProvider {

    fun collect(context: Context): DeviceTelemetry {
        val mem = LowRamMonitor.readSnapshot(context)
        val stat = StatFs(Environment.getDataDirectory().path)
        val totalBytes = stat.blockCountLong * stat.blockSizeLong
        val availBytes = stat.availableBlocksLong * stat.blockSizeLong

        val wm = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
        @Suppress("DEPRECATION")
        val display = wm.defaultDisplay
        val metrics = DisplayMetrics()
        @Suppress("DEPRECATION")
        display.getRealMetrics(metrics)
        @Suppress("DEPRECATION")
        val hz = display.refreshRate.toInt().coerceAtLeast(1)

        return DeviceTelemetry(
            model = Build.MODEL,
            manufacturer = Build.MANUFACTURER,
            board = Build.BOARD,
            androidVersion = Build.VERSION.RELEASE ?: "?",
            sdkInt = Build.VERSION.SDK_INT,
            cpuAbis = Build.SUPPORTED_ABIS.joinToString(", "),
            resolutionText = "${metrics.widthPixels} × ${metrics.heightPixels}",
            refreshRateHz = hz,
            totalRamMb = mem.totalRamMb,
            availableRamMb = mem.availableRamMb,
            storageTotalGb = totalBytes / (1024f * 1024f * 1024f),
            storageFreeGb = availBytes / (1024f * 1024f * 1024f),
            networkSummary = readNetworkSummary(context),
            uptimeMinutes = SystemClock.elapsedRealtime() / 60_000L
        )
    }

    @Suppress("DEPRECATION")
    fun readNetworkSummary(context: Context): String {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return "Offline"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            val active = cm.activeNetwork ?: return "Offline"
            val caps = cm.getNetworkCapabilities(active) ?: return "Offline"
            return when {
                caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "Ethernet"
                caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi"
                caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "Mobile"
                else -> "Connected"
            }
        }
        val info = cm.activeNetworkInfo ?: return "Offline"
        return if (info.isConnected) info.typeName ?: "Connected" else "Offline"
    }
}
