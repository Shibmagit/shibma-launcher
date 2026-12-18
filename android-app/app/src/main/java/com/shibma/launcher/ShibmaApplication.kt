package com.shibma.launcher

import android.app.Application
import android.content.ComponentCallbacks2
import com.shibma.launcher.core.system.LowRamMonitor

class ShibmaApplication : Application() {

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        when {
            level >= ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW ||
                level >= ComponentCallbacks2.TRIM_MEMORY_BACKGROUND -> {
                LowRamMonitor.trimCaches(aggressive = true)
            }
            level >= ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN -> {
                LowRamMonitor.trimCaches(aggressive = false)
            }
        }
    }

    override fun onLowMemory() {
        super.onLowMemory()
        LowRamMonitor.trimCaches(aggressive = true)
    }
}
