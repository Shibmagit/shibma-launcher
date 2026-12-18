package com.shibma.launcher.core.system

import android.content.Context
import android.hardware.input.InputManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import android.os.Environment
import android.os.StatFs
import android.os.SystemClock
import android.provider.Settings
import android.util.DisplayMetrics
import android.view.InputDevice
import android.view.WindowManager
import java.io.File
import java.net.Inet4Address
import java.net.NetworkInterface

data class StorageVolumeStat(
    val label: String,
    val path: String,
    val totalGb: Float,
    val freeGb: Float
)

data class DeviceTelemetry(
    val model: String,
    val manufacturer: String,
    val board: String,
    val androidVersion: String,
    val sdkInt: Int,
    val firmwareFingerprint: String,
    val cpuAbis: String,
    val cpuCores: Int,
    val resolutionText: String,
    val refreshRateHz: Int,
    val totalRamMb: Long,
    val availableRamMb: Long,
    val storageTotalGb: Float,
    val storageFreeGb: Float,
    val externalVolumes: List<StorageVolumeStat>,
    val networkSummary: String,
    val localIpAddress: String,
    val adbDebuggingEnabled: Boolean,
    val inputDevices: List<String>,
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

        val adbEnabled = runCatching {
            Settings.Global.getInt(context.contentResolver, Settings.Global.ADB_ENABLED, 0) == 1
        }.getOrDefault(false)

        return DeviceTelemetry(
            model = Build.MODEL,
            manufacturer = Build.MANUFACTURER,
            board = Build.BOARD,
            androidVersion = Build.VERSION.RELEASE ?: "?",
            sdkInt = Build.VERSION.SDK_INT,
            firmwareFingerprint = Build.DISPLAY ?: Build.ID,
            cpuAbis = Build.SUPPORTED_ABIS.joinToString(", "),
            cpuCores = Runtime.getRuntime().availableProcessors(),
            resolutionText = "${metrics.widthPixels} × ${metrics.heightPixels}",
            refreshRateHz = hz,
            totalRamMb = mem.totalRamMb,
            availableRamMb = mem.availableRamMb,
            storageTotalGb = totalBytes / (1024f * 1024f * 1024f),
            storageFreeGb = availBytes / (1024f * 1024f * 1024f),
            externalVolumes = discoverExternalMounts(),
            networkSummary = readNetworkSummary(context),
            localIpAddress = readLocalIpv4Address(),
            adbDebuggingEnabled = adbEnabled,
            inputDevices = readConnectedInputDevices(context),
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

    fun readLocalIpv4Address(): String {
        return runCatching {
            val ifaces = NetworkInterface.getNetworkInterfaces() ?: return@runCatching "127.0.0.1"
            for (iface in ifaces.toList()) {
                if (!iface.isUp || iface.isLoopback) continue
                for (addr in iface.inetAddresses.toList()) {
                    if (addr is Inet4Address && !addr.isLoopbackAddress) {
                        return@runCatching addr.hostAddress ?: "127.0.0.1"
                    }
                }
            }
            "127.0.0.1"
        }.getOrDefault("127.0.0.1")
    }

    fun readConnectedInputDevices(context: Context): List<String> {
        val im = context.getSystemService(Context.INPUT_SERVICE) as? InputManager ?: return emptyList()
        return im.inputDeviceIds.toList().mapNotNull { id ->
            val dev = im.getInputDevice(id) ?: return@mapNotNull null
            if (dev.isVirtual) return@mapNotNull null
            val kind = buildList {
                if ((dev.sources and InputDevice.SOURCE_KEYBOARD) == InputDevice.SOURCE_KEYBOARD) add("Keys")
                if ((dev.sources and InputDevice.SOURCE_DPAD) == InputDevice.SOURCE_DPAD) add("D-pad")
                if ((dev.sources and InputDevice.SOURCE_MOUSE) == InputDevice.SOURCE_MOUSE) add("Mouse")
                if ((dev.sources and InputDevice.SOURCE_GAMEPAD) == InputDevice.SOURCE_GAMEPAD) add("Gamepad")
            }.joinToString("/").ifBlank { "Input" }
            "${dev.name} [$kind]"
        }.distinct()
    }

    fun discoverExternalMounts(): List<StorageVolumeStat> {
        val out = ArrayList<StorageVolumeStat>()
        val candidates = LinkedHashSet<File>()
        runCatching {
            File("/storage").listFiles()?.forEach { child ->
                if (child.isDirectory && child.name !in setOf("self", "emulated") && child.canRead()) {
                    candidates.add(child)
                }
            }
        }
        runCatching {
            File("/mnt/media_rw").listFiles()?.forEach { child ->
                if (child.isDirectory && child.canRead()) candidates.add(child)
            }
        }
        candidates.forEach { dir ->
            runCatching {
                val st = StatFs(dir.path)
                val total = st.blockCountLong * st.blockSizeLong
                if (total > 0L) {
                    val free = st.availableBlocksLong * st.blockSizeLong
                    out.add(
                        StorageVolumeStat(
                            label = "USB / ${dir.name}",
                            path = dir.path,
                            totalGb = total / (1024f * 1024f * 1024f),
                            freeGb = free / (1024f * 1024f * 1024f)
                        )
                    )
                }
            }
        }
        return out
    }
}
