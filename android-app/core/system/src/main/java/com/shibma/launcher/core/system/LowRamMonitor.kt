package com.shibma.launcher.core.system

import android.app.ActivityManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.util.LruCache
import java.io.File
import java.util.concurrent.ConcurrentHashMap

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
    private var bannerCache: LruCache<String, Bitmap>? = null
    private var currentCacheKb: Int = -1
    private val brandColors = ConcurrentHashMap<String, Int>()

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
                iconCacheSizeKb = 8192, // Sharp ARGB_8888 icons & banners cleanly bounded to 8 MB
                maxIconPx = 160,
                gridColumns = 4,
                enableAnimations = false,
                recyclerItemCacheSize = 4
            )
        } else {
            LowRamPolicy(
                enabled = false,
                iconCacheSizeKb = 16384,
                maxIconPx = 192,
                gridColumns = 5,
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
    fun getOrCreateBannerCache(maxKb: Int): LruCache<String, Bitmap> {
        val existing = bannerCache
        if (existing != null && currentCacheKb == maxKb) {
            return existing
        }
        existing?.evictAll()
        val created = object : LruCache<String, Bitmap>((maxKb / 2).coerceAtLeast(2048)) {
            override fun sizeOf(key: String, value: Bitmap): Int = (value.byteCount / 1024).coerceAtLeast(1)
        }
        bannerCache = created
        return created
    }

    @Synchronized
    fun trimCaches(aggressive: Boolean) {
        if (aggressive) {
            iconCache?.evictAll()
            bannerCache?.evictAll()
        } else {
            iconCache?.trimToSize((currentCacheKb / 2).coerceAtLeast(1024))
            bannerCache?.trimToSize((currentCacheKb / 4).coerceAtLeast(512))
        }
    }

    /**
     * Releases cached artwork & nudges JVM heap reclamation from Control Center without
     * harming foreground responsiveness; returns reclaimed heap + bitmap cache estimate in MB.
     */
    fun boostMemoryNow(context: Context): Int {
        val beforeSnap = readSnapshot(context)
        val cachedKb = ((iconCache?.size() ?: 0) + (bannerCache?.size() ?: 0))
        trimCaches(aggressive = true)
        System.gc()
        val afterSnap = readSnapshot(context)
        val heapFreedMb = (beforeSnap.appHeapUsedMb - afterSnap.appHeapUsedMb).coerceAtLeast(0L)
        return ((cachedKb / 1024f) + heapFreedMb).toInt().coerceAtLeast(1)
    }

    fun getCachedBrandColor(packageName: String): Int? = brandColors[packageName]

    fun cacheBrandColor(packageName: String, color: Int) {
        brandColors[packageName] = color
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

    fun toBoundedBannerBitmap(drawable: Drawable, maxW: Int, maxH: Int): Bitmap {
        if (drawable is BitmapDrawable && drawable.bitmap != null) {
            val bmp = drawable.bitmap
            if (bmp.width <= maxW && bmp.height <= maxH) {
                return bmp
            }
            val scale = minOf(maxW.toFloat() / bmp.width, maxH.toFloat() / bmp.height)
            val tw = (bmp.width * scale).toInt().coerceAtLeast(1)
            val th = (bmp.height * scale).toInt().coerceAtLeast(1)
            return Bitmap.createScaledBitmap(bmp, tw, th, true)
        }
        val out = Bitmap.createBitmap(maxW, maxH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        drawable.setBounds(0, 0, canvas.width, canvas.height)
        drawable.draw(canvas)
        return out
    }

    /**
     * Picks the richest non-gray, non-dark brand color from a decoded app icon so widescreen
     * non-TV cards get signature Projectivy-style gradient tiles & reactive ambient glow.
     */
    fun extractVibrantBrandColor(bmp: Bitmap): Int {
        var bestScore = -1f
        var bestColor = 0xFF38BDF8.toInt()
        val hsv = FloatArray(3)
        val stepX = (bmp.width / 8).coerceAtLeast(1)
        val stepY = (bmp.height / 8).coerceAtLeast(1)
        var x = 0
        while (x < bmp.width) {
            var y = 0
            while (y < bmp.height) {
                val p = bmp.getPixel(x, y)
                val a = Color.alpha(p)
                if (a > 180) {
                    Color.colorToHSV(p, hsv)
                    val sat = hsv[1]
                    val value = hsv[2]
                    if (value > 0.22f && value < 0.96f) {
                        val score = sat * 2.2f + (if (sat > 0.35f) value else value * 0.4f)
                        if (score > bestScore) {
                            bestScore = score
                            bestColor = Color.rgb(Color.red(p), Color.green(p), Color.blue(p))
                        }
                    }
                }
                y += stepY
            }
            x += stepX
        }
        return bestColor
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
