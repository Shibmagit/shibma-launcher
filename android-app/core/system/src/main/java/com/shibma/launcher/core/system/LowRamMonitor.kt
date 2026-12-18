package com.shibma.launcher.core.system

import android.app.ActivityManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.util.LruCache
import java.io.File

data class MemorySnapshot(
    val totalRamMb: Long,
    val availableRamMb: Long,
    val appHeapUsedMb: Long,
    val appHeapMaxMb: Long,
    val systemLowRamFlag: Boolean,
    val lowRamRecommended: Boolean
)

data class LowRamPolicy(
    val enabled: Boolean,
    val iconCacheSizeKb: Int,
    val maxIconPx: Int,
    val gridColumns: Int,
    val enableAnimations: Boolean,
    val recyclerItemCacheSize: Int
)

object LowRamMonitor {

    private var iconCache: LruCache<String, Bitmap>? = null
    private var currentCacheKb: Int = -1

    fun readSnapshot(context: Context): MemorySnapshot {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val info = ActivityManager.MemoryInfo()
        am.getMemoryInfo(info)

        val totalMb = (info.totalMem / (1024L * 1024L)).coerceAtLeast(1L)
        val availMb = (info.availMem / (1024L * 1024L)).coerceAtLeast(0L)
        val runtime = Runtime.getRuntime()
        val heapUsedMb = ((runtime.totalMemory() - runtime.freeMemory()) / (1024L * 1024L)).coerceAtLeast(0L)
        val heapMaxMb = (runtime.maxMemory() / (1024L * 1024L)).coerceAtLeast(1L)

        val lowRam = isLowRamHardware(totalMb, am.isLowRamDevice)
        return MemorySnapshot(
            totalRamMb = totalMb,
            availableRamMb = availMb,
            appHeapUsedMb = heapUsedMb,
            appHeapMaxMb = heapMaxMb,
            systemLowRamFlag = am.isLowRamDevice,
            lowRamRecommended = lowRam
        )
    }

    fun isLowRamHardware(totalRamMb: Long, systemLowRamFlag: Boolean): Boolean =
        systemLowRamFlag || totalRamMb <= 1280L

    fun policyFor(lowRamMode: Boolean): LowRamPolicy {
        return if (lowRamMode) {
            LowRamPolicy(
                enabled = true,
                iconCacheSizeKb = 4096, // 4 MB strict icon ceiling on 1 GB RAM boxes
                maxIconPx = 96,
                gridColumns = 5,
                enableAnimations = false,
                recyclerItemCacheSize = 2
            )
        } else {
            LowRamPolicy(
                enabled = false,
                iconCacheSizeKb = 12288,
                maxIconPx = 128,
                gridColumns = 6,
                enableAnimations = true,
                recyclerItemCacheSize = 6
            )
        }
    }

    @Synchronized
    fun getOrCreateIconCache(maxKb: Int): LruCache<String, Bitmap> {
        val existing = iconCache
        if (existing != null && currentCacheKb == maxKb) {
            return existing
        }
        existing?.evictAll()
        currentCacheKb = maxKb
        val created = object : LruCache<String, Bitmap>(maxKb) {
            override fun sizeOf(key: String, value: Bitmap): Int = (value.byteCount / 1024).coerceAtLeast(1)
        }
        iconCache = created
        return created
    }

    @Synchronized
    fun trimCaches(aggressive: Boolean) {
        if (aggressive) {
            iconCache?.evictAll()
        } else {
            iconCache?.trimToSize((currentCacheKb / 2).coerceAtLeast(1024))
        }
    }

    fun toBoundedBitmap(drawable: Drawable, maxPx: Int): Bitmap {
        if (drawable is BitmapDrawable && drawable.bitmap != null) {
            val bmp = drawable.bitmap
            if (bmp.width <= maxPx && bmp.height <= maxPx) {
                return bmp
            }
            return Bitmap.createScaledBitmap(bmp, maxPx, maxPx, true)
        }
        val out = Bitmap.createBitmap(maxPx, maxPx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        drawable.setBounds(0, 0, canvas.width, canvas.height)
        drawable.draw(canvas)
        return out
    }

    fun parseProcMemInfoKb(rawText: String, fieldName: String): Long? {
        val line = rawText.lineSequence().firstOrNull { it.startsWith("$fieldName:") } ?: return null
        return Regex("""\d+""").find(line)?.value?.toLongOrNull()
    }

    fun readProcMemTotalMb(): Long? {
        val file = File("/proc/meminfo")
        if (!file.canRead()) return null
        val kb = parseProcMemInfoKb(file.readText(), "MemTotal") ?: return null
        return kb / 1024L
    }
}
