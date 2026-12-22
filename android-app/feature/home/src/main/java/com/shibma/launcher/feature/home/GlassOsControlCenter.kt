package com.shibma.launcher.feature.home

import android.app.Activity
import android.bluetooth.BluetoothAdapter
import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.media.AudioManager
import android.os.Build
import android.os.SystemClock
import android.provider.Settings
import android.text.TextUtils
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextClock
import android.widget.TextView
import android.widget.Toast
import androidx.core.graphics.ColorUtils
import com.shibma.launcher.core.design.LiquidGlassCardView
import com.shibma.launcher.core.design.ThemeTokens
import com.shibma.launcher.core.design.TvIconKind
import com.shibma.launcher.core.design.TvTransitions
import com.shibma.launcher.core.design.TvVectorDrawable
import com.shibma.launcher.core.system.AppDiscoveryRepository
import com.shibma.launcher.core.system.AppEntry
import com.shibma.launcher.core.system.DeviceInfoProvider
import com.shibma.launcher.core.system.LauncherUpdateFlow
import com.shibma.launcher.core.system.LowRamMonitor
import com.shibma.launcher.core.system.ShibmaPrefs
import com.shibma.launcher.core.system.StockLauncherGuard
import com.shibma.launcher.core.system.TvInputEntry
import com.shibma.launcher.feature.devicentre.DeviceCentreActivity
import com.shibma.launcher.feature.devicentre.FileManagerActivity
import com.shibma.launcher.feature.devicentre.PhoneCompanionActivity
import com.shibma.launcher.feature.remote.CaroBridgeServer
import com.shibma.launcher.feature.remote.InputSettingsActivity
import com.shibma.launcher.feature.remote.ShibmaAirMouseAccessibilityService
import com.shibma.launcher.feature.studio.ThemeStudioActivity
import java.lang.ref.WeakReference
import java.util.Calendar
import java.util.concurrent.Executors

/**
 * Full-screen Optical Liquid Glass Bento Control Center for Glass OS Mode.
 * - Traps D-pad focus strictly inside the overlay (blocks background apps from receiving focus)
 * - Uses hardware-clipped LiquidGlassCardView tiles with specular catchlights & smooth focus lift
 * - Respects Hide Local IP privacy toggle
 */
object GlassOsControlCenter {

    private const val OVERLAY_TAG = "glass_os_control_center_overlay"
    private val bgExecutor = Executors.newSingleThreadExecutor()
    private var blockedLayerRef: WeakReference<ViewGroup>? = null
    private var savedFocusRef: WeakReference<View>? = null
    private var savedDescendantMode: Int = ViewGroup.FOCUS_BEFORE_DESCENDANTS
    private var onDismissCallback: (() -> Unit)? = null

    fun isOpen(rootFrame: FrameLayout): Boolean = rootFrame.findViewWithTag<View>(OVERLAY_TAG) != null

    fun dismiss(rootFrame: FrameLayout): Boolean {
        val existing = rootFrame.findViewWithTag<View>(OVERLAY_TAG) ?: return false
        restoreBackgroundFocus()
        val cb = onDismissCallback
        onDismissCallback = null
        cb?.invoke()
        existing.animate().alpha(0f).setDuration(130L).withEndAction {
            rootFrame.removeView(existing)
        }.start()
        return true
    }

    private fun restoreBackgroundFocus() {
        val bg = blockedLayerRef?.get()
        if (bg != null) {
            bg.descendantFocusability = savedDescendantMode
            bg.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_AUTO
        }
        savedFocusRef?.get()?.post { savedFocusRef?.get()?.requestFocus() }
        blockedLayerRef = null
        savedFocusRef = null
    }

    fun show(
        activity: Activity,
        rootFrame: FrameLayout,
        contentLayer: ViewGroup,
        prefs: ShibmaPrefs,
        tokens: ThemeTokens,
        lowRam: Boolean,
        spotlightApp: AppEntry?,
        onLaunchLiveTv: () -> Unit,
        onOpenInputsDrawer: () -> Unit,
        onWithPin: (() -> Unit) -> Unit,
        onRestartBridge: () -> Unit = {},
        onOverlayOpenChanged: (Boolean) -> Unit = {},
        onPreferencesChanged: () -> Unit
    ) {
        if (isOpen(rootFrame)) {
            dismiss(rootFrame)
            return
        }
        onDismissCallback = { onOverlayOpenChanged(false) }
        onOverlayOpenChanged(true)

        // Lock D-pad focus completely out of background Home tiles while Control Center is open
        savedFocusRef = WeakReference(activity.currentFocus)
        blockedLayerRef = WeakReference(contentLayer)
        savedDescendantMode = contentLayer.descendantFocusability
        contentLayer.descendantFocusability = ViewGroup.FOCUS_BLOCK_DESCENDANTS
        contentLayer.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS

        val d = activity.resources.displayMetrics.density
        fun dp(v: Int): Int = (v * d).toInt()
        val audio = activity.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val net = DeviceInfoProvider.readNetworkSummary(activity)
        val rawIp = if (prefs.isHideIpEnabled()) "" else DeviceInfoProvider.readLocalIpv4Address()
        val btOn = runCatching {
            @Suppress("DEPRECATION")
            BluetoothAdapter.getDefaultAdapter()?.isEnabled == true
        }.getOrDefault(false)
        val memInitial = LowRamMonitor.readSnapshot(activity)

        fun formatStatusLine(resolvedIp: String = rawIp): String {
            return if (prefs.isHideIpEnabled() || resolvedIp.isBlank()) {
                "${Build.MODEL} · $net"
            } else {
                "${Build.MODEL} · $net ($resolvedIp)"
            }
        }

        val glassTokens = tokens.copy(
            isDark = true,
            primaryTextColor = Color.WHITE,
            secondaryTextColor = 0xFFD6E0F0.toInt(),
            accentColor = tokens.accentColor,
            glass = tokens.glass.copy(
                transparency = tokens.glass.transparency.coerceIn(0.32f, 0.56f),
                edgeBrightness = tokens.glass.edgeBrightness.coerceAtLeast(1.0f),
                reflectionIntensity = tokens.glass.reflectionIntensity.coerceAtLeast(0.85f),
                cornerIllumination = tokens.glass.cornerIllumination.coerceAtLeast(0.95f)
            )
        )

        val overlay = FrameLayout(activity).apply {
            tag = OVERLAY_TAG
            isClickable = true
            isFocusable = false
            isFocusableInTouchMode = false
            alpha = 0f
            elevation = dp(48).toFloat()
            descendantFocusability = ViewGroup.FOCUS_AFTER_DESCENDANTS
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            addView(BentoBackdropView(activity))
        }

        val close: () -> Unit = { dismiss(rootFrame) }

        val mainCol = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_VERTICAL
            clipChildren = false
            clipToPadding = false
            setPadding(dp(44), dp(26), dp(44), dp(18))
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        }

        val splitRow = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            clipChildren = false
            clipToPadding = false
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                0,
                1f
            )
        }

        // ==================== LEFT PANE: Clock, Date, Privacy Status, Media Card ====================
        val leftPane = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_VERTICAL
            clipChildren = false
            clipToPadding = false
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 0.39f).apply {
                marginEnd = dp(34)
            }
        }
        leftPane.addView(TextView(activity).apply {
            text = "CONTROL CENTER"
            textSize = 12f
            letterSpacing = 0.16f
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            setTextColor(0xD8DBEAFE.toInt())
            setPadding(0, 0, 0, dp(8))
        })

        val clockFmt = prefs.getClockFormatMode()
        leftPane.addView(TextClock(activity).apply {
            format12Hour = if (clockFmt == "24H") "HH:mm" else "h:mm a"
            format24Hour = if (clockFmt == "12H") "h:mm a" else "HH:mm"
            textSize = 54f
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            setTextColor(Color.WHITE)
        })
        leftPane.addView(TextClock(activity).apply {
            format12Hour = "EEEE, d MMMM"
            format24Hour = "EEEE, d MMMM"
            textSize = 17f
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            setTextColor(0xF0E2E8F0.toInt())
            setPadding(0, dp(2), 0, dp(8))
        })
        val statusLineView = TextView(activity).apply {
            text = formatStatusLine()
            textSize = 13f
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            setTextColor(0xCCD5E1F2.toInt())
            setPadding(0, 0, 0, dp(22))
        }
        leftPane.addView(statusLineView)

        val np = ShibmaNowPlayingService.readCurrentMedia(activity)
        val mediaCard = makeGlassBentoCard(activity, glassTokens, lowRam, cornerDp = 22f, bodyAlpha = 114, scale = 1.018f) {
            if (np != null && np.title.isNotBlank()) {
                ShibmaNowPlayingService.togglePlayPause(activity)
            } else if (spotlightApp != null) {
                close()
                prefs.recordAppLaunched(spotlightApp.packageName)
                runCatching { activity.startActivity(spotlightApp.buildLaunchIntent()) }
            }
        }.apply {
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
            setPadding(dp(16), dp(14), dp(16), dp(14))
        }
        val mediaRow = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        }
        mediaRow.addView(FrameLayout(activity).apply {
            background = GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                intArrayOf(
                    ColorUtils.setAlphaComponent(glassTokens.accentColor, 225),
                    ColorUtils.setAlphaComponent(0xFF0A4DA8.toInt(), 205)
                )
            ).apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(13).toFloat()
                setStroke((1f * d).toInt().coerceAtLeast(1), Color.argb(120, 255, 255, 255))
            }
            layoutParams = LinearLayout.LayoutParams(dp(48), dp(48)).apply { marginEnd = dp(14) }
            addView(ImageView(activity).apply {
                setImageDrawable(
                    TvVectorDrawable(
                        if (np != null) TvIconKind.MUSIC else TvIconKind.LIVE_TV,
                        Color.WHITE
                    )
                )
                layoutParams = FrameLayout.LayoutParams(dp(22), dp(22), Gravity.CENTER)
            })
        })
        val mediaTextCol = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        mediaTextCol.addView(TextView(activity).apply {
            text = if (np != null && np.title.isNotBlank()) {
                if (np.isPlaying) "NOW PLAYING" else "PAUSED"
            } else {
                "QUICK LAUNCH"
            }
            textSize = 11f
            letterSpacing = 0.14f
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            setTextColor(0xD8E2E8F0.toInt())
        })
        mediaTextCol.addView(TextView(activity).apply {
            text = np?.title?.takeIf { it.isNotBlank() } ?: spotlightApp?.label ?: "Shibma Launcher"
            textSize = 17f
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            setTextColor(Color.WHITE)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        })
        mediaTextCol.addView(TextView(activity).apply {
            text = when {
                np != null && np.artist.isNotBlank() -> "${np.artist} · OK to Play/Pause"
                np != null -> "OK to toggle playback"
                spotlightApp != null -> "v${spotlightApp.versionName.ifBlank { "?" }} · OK to open"
                else -> "Press OK to explore your apps"
            }
            textSize = 13f
            setTextColor(0xDCF0F4FA.toInt())
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        })
        mediaRow.addView(mediaTextCol)
        mediaCard.addView(mediaRow)
        leftPane.addView(mediaCard)

        // ==================== RIGHT PANE: Optical Liquid Glass Bento Grid ====================
        val rightPane = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            clipChildren = false
            clipToPadding = false
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 0.61f)
        }

        // Top Bento Block: [2x2 Quick Controls] | [Vertical Volume] | [Sky / Mode]
        val topBlock = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            clipChildren = false
            clipToPadding = false
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                dp(198)
            ).apply { bottomMargin = dp(12) }
        }

        val left2x2 = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            clipChildren = false
            clipToPadding = false
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1.92f).apply {
                marginEnd = dp(12)
            }
        }
        val row2x2Top = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            clipChildren = false
            clipToPadding = false
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f).apply {
                bottomMargin = dp(12)
            }
        }
        val row2x2Bot = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            clipChildren = false
            clipToPadding = false
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f)
        }

        val wifiConnected = net != "Offline"
        val wifiTile = makeRoundControlTile(activity, "Wi-Fi", TvIconKind.WIFI, wifiConnected, glassTokens, lowRam) {
            close()
            runCatching { activity.startActivity(Intent(Settings.ACTION_WIFI_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
        }.apply {
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f).apply { marginEnd = dp(12) }
        }
        val btTile = makeRoundControlTile(activity, "Bluetooth", TvIconKind.BLUETOOTH, btOn, glassTokens, lowRam) {
            close()
            runCatching { activity.startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
        }.apply {
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f)
        }
        row2x2Top.addView(wifiTile)
        row2x2Top.addView(btTile)

        val sleepCycle = listOf(0, 15, 30, 60)
        val initialSleep = prefs.getSleepTimerRemainingMinutes()
        lateinit var sleepLabelView: TextView
        val sleepTile = makeRoundControlTile(
            activity,
            if (initialSleep > 0) "${initialSleep}m" else "Sleep timer",
            TvIconKind.TIMER,
            initialSleep > 0,
            glassTokens,
            lowRam
        ) {
            val active = prefs.getSleepTimerMinutes()
            val next = sleepCycle[(sleepCycle.indexOf(active) + 1) % sleepCycle.size]
            prefs.setSleepTimerMinutes(next)
            sleepLabelView.text = if (next > 0) "${next}m" else "Sleep timer"
            Toast.makeText(
                activity,
                if (next == 0) "Sleep timer off" else "Ambient in $next min",
                Toast.LENGTH_SHORT
            ).show()
            onPreferencesChanged()
        }.apply {
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f).apply { marginEnd = dp(12) }
        }
        sleepLabelView = findFirstTextView(sleepTile)!!

        val ambientTile = makeRoundControlTile(activity, "Ambient", TvIconKind.SCREENSAVER, false, glassTokens, lowRam) {
            close()
            TvTransitions.startActivitySmooth(activity, Intent(activity, ScreensaverActivity::class.java))
        }.apply {
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f)
        }
        row2x2Bot.addView(sleepTile)
        row2x2Bot.addView(ambientTile)

        left2x2.addView(row2x2Top)
        left2x2.addView(row2x2Bot)
        topBlock.addView(left2x2)

        // Tall Vertical Volume Capsule (hardware-clipped inside rounded glass pill!)
        val volBarView = VerticalVolumeBarView(activity, audio, glassTokens.accentColor)
        val volCard = makeGlassBentoCard(activity, glassTokens, lowRam, cornerDp = 24f, bodyAlpha = 104, scale = 1.02f) {
            audio.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_RAISE, 0)
            volBarView.refresh()
        }.apply {
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 0.92f).apply {
                marginEnd = dp(12)
            }
            setOnKeyListener { _, keyCode, event ->
                if (event.action == KeyEvent.ACTION_DOWN) {
                    when (keyCode) {
                        KeyEvent.KEYCODE_DPAD_UP -> {
                            val max = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
                            if (audio.getStreamVolume(AudioManager.STREAM_MUSIC) < max) {
                                audio.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_RAISE, 0)
                                volBarView.refresh()
                                return@setOnKeyListener true
                            }
                        }
                        KeyEvent.KEYCODE_DPAD_DOWN -> {
                            if (audio.getStreamVolume(AudioManager.STREAM_MUSIC) > 0) {
                                audio.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_LOWER, 0)
                                volBarView.refresh()
                                return@setOnKeyListener true
                            }
                        }
                        KeyEvent.KEYCODE_MUTE -> {
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                                audio.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_TOGGLE_MUTE, 0)
                                volBarView.refresh()
                            }
                            return@setOnKeyListener true
                        }
                    }
                }
                false
            }
            setOnLongClickListener {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                    audio.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_TOGGLE_MUTE, 0)
                    volBarView.refresh()
                }
                true
            }
            addView(volBarView, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        }
        topBlock.addView(volCard)

        // Tall Sky / Glass Mode Card
        val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        val isNight = hour < 6 || hour >= 19
        lateinit var skyModeLabel: TextView
        val skyCard = makeGlassBentoCard(activity, glassTokens, lowRam, cornerDp = 24f, bodyAlpha = 104, scale = 1.02f) {
            val cur = prefs.getThemeConfig()
            val nextDark = !cur.isDark
            prefs.saveThemeConfig(cur.copy(isDark = nextDark))
            skyModeLabel.text = if (nextDark) "Dark Glass" else "Daylight"
            Toast.makeText(activity, if (nextDark) "Dark Glass active" else "Light Glass active", Toast.LENGTH_SHORT).show()
            onPreferencesChanged()
        }.apply {
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1.05f)
            setPadding(dp(16), dp(14), dp(16), dp(14))
        }
        val skyCol = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            layoutParams = FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        }
        skyCol.addView(TextView(activity).apply {
            text = if (isNight) "NIGHT SKY" else "DAY SKY"
            textSize = 11f
            letterSpacing = 0.12f
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            setTextColor(0xDCE2E8F0.toInt())
        })
        skyCol.addView(ImageView(activity).apply {
            setImageDrawable(TvVectorDrawable(TvIconKind.SUN_MOON, Color.WHITE))
            layoutParams = LinearLayout.LayoutParams(dp(34), dp(34)).apply { topMargin = dp(18) }
        })
        skyCol.addView(View(activity).apply { layoutParams = LinearLayout.LayoutParams(1, 0, 1f) })
        skyModeLabel = TextView(activity).apply {
            text = if (tokens.isDark) "Dark Glass" else "Daylight"
            textSize = 14f
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            setTextColor(Color.WHITE)
        }
        skyCol.addView(skyModeLabel)
        skyCol.addView(TextView(activity).apply {
            text = if (prefs.isDayNightScheduleEnabled()) "Auto ON" else "Tap to toggle"
            textSize = 12f
            setTextColor(0xCCE2E8F0.toInt())
        })
        skyCard.addView(skyCol)
        topBlock.addView(skyCard)
        rightPane.addView(topBlock)

        // Middle Bento Row: [INPUTS group] | [Picture] | [Sound]
        val midRow = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            clipChildren = false
            clipToPadding = false
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                dp(88)
            ).apply { bottomMargin = dp(12) }
        }
        val inputsBox = makeGlassBentoCard(activity, glassTokens, lowRam, cornerDp = 20f, bodyAlpha = 92, scale = 1.025f) {
            close()
            onOpenInputsDrawer()
        }.apply {
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1.92f).apply {
                marginEnd = dp(12)
            }
            setPadding(dp(14), dp(10), dp(14), dp(10))
        }
        val inputsCol = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        }
        inputsCol.addView(TextView(activity).apply {
            text = "INPUTS"
            textSize = 11f
            letterSpacing = 0.12f
            gravity = Gravity.CENTER_HORIZONTAL
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            setTextColor(0xDCE2E8F0.toInt())
            setPadding(0, 0, 0, dp(6))
        })
        val inputsChips = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        fun renderInputChips(discovered: List<TvInputEntry>) {
            inputsChips.removeAllViews()
            val chipItems = ArrayList<Pair<String, () -> Unit>>()
            chipItems.add("Live TV" to { close(); onLaunchLiveTv() })
            discovered.take(2).forEach { inp ->
                chipItems.add(inp.label.take(8) to {
                    close()
                    runCatching { activity.startActivity(inp.launchIntent) }
                        .onFailure { Toast.makeText(activity, "Could not open ${inp.label}", Toast.LENGTH_SHORT).show() }
                })
            }
            if (chipItems.size < 2) {
                chipItems.add("Inputs" to { close(); onOpenInputsDrawer() })
            }
            chipItems.forEachIndexed { idx, (label, action) ->
                inputsChips.addView(TextView(activity).apply {
                    text = label
                    textSize = 12.5f
                    maxLines = 1
                    ellipsize = TextUtils.TruncateAt.END
                    includeFontPadding = false
                    typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
                    setTextColor(Color.WHITE)
                    gravity = Gravity.CENTER
                    isFocusable = true
                    isClickable = true
                    val restBg = GradientDrawable().apply {
                        shape = GradientDrawable.RECTANGLE
                        cornerRadius = dp(10).toFloat()
                        setColor(
                            if (idx == 0) ColorUtils.setAlphaComponent(glassTokens.accentColor, 195)
                            else Color.argb(60, 255, 255, 255)
                        )
                        setStroke((0.8f * d).toInt().coerceAtLeast(1), Color.argb(80, 255, 255, 255))
                    }
                    val focusBg = GradientDrawable().apply {
                        shape = GradientDrawable.RECTANGLE
                        cornerRadius = dp(10).toFloat()
                        setColor(ColorUtils.setAlphaComponent(glassTokens.accentColor, 240))
                        setStroke((1.8f * d).toInt().coerceAtLeast(2), Color.WHITE)
                    }
                    background = restBg
                    setOnFocusChangeListener { v, hasFocus -> v.background = if (hasFocus) focusBg else restBg }
                    setOnClickListener { action() }
                    layoutParams = LinearLayout.LayoutParams(0, dp(36), 1f).apply {
                        if (idx < chipItems.lastIndex) marginEnd = dp(6)
                    }
                })
            }
        }
        renderInputChips(emptyList())
        bgExecutor.execute {
            val found = runCatching { AppDiscoveryRepository(activity).discoverTvInputs() }.getOrDefault(emptyList())
            val liveIp = DeviceInfoProvider.readLocalIpv4Address()
            activity.runOnUiThread {
                if (isOpen(rootFrame)) {
                    if (found.isNotEmpty()) renderInputChips(found)
                    statusLineView.text = formatStatusLine(liveIp)
                }
            }
        }
        inputsCol.addView(inputsChips)
        inputsBox.addView(inputsCol)
        midRow.addView(inputsBox)

        midRow.addView(
            makeCenteredStatTile(activity, TvIconKind.DISPLAY, "Picture", glassTokens, lowRam) {
                close()
                runCatching { activity.startActivity(Intent(Settings.ACTION_DISPLAY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            }.apply {
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 0.92f).apply {
                    marginEnd = dp(12)
                }
            }
        )
        midRow.addView(
            makeCenteredStatTile(activity, TvIconKind.VOLUME_UP, "Sound", glassTokens, lowRam) {
                close()
                runCatching { activity.startActivity(Intent(Settings.ACTION_SOUND_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            }.apply {
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1.05f)
            }
        )
        rightPane.addView(midRow)

        // Bottom Bento Row: [RAM Ring] | [Uptime] | [Settings] | [Standby]
        val botRow = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            clipChildren = false
            clipToPadding = false
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                dp(92)
            ).apply { bottomMargin = dp(14) }
        }
        val ramRing = CircularRamRingView(activity, memInitial.availableRamMb, memInitial.totalRamMb)
        lateinit var ramLabel: TextView
        val ramTile = makeGlassBentoCard(activity, glassTokens, lowRam, cornerDp = 20f, bodyAlpha = 92, scale = 1.035f) {
            val freed = LowRamMonitor.boostMemoryNow(activity)
            val snap = LowRamMonitor.readSnapshot(activity)
            ramRing.update(snap.availableRamMb, snap.totalRamMb)
            ramLabel.text = "${snap.availableRamMb} MB free"
            Toast.makeText(activity, "Reclaimed ~$freed MB (${snap.availableRamMb} MB free)", Toast.LENGTH_SHORT).show()
        }.apply {
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f).apply { marginEnd = dp(12) }
        }
        val ramCol = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(6), dp(4), dp(6), dp(4))
            layoutParams = FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        }
        ramCol.addView(ramRing, LinearLayout.LayoutParams(dp(40), dp(40)).apply { bottomMargin = dp(4) })
        ramLabel = TextView(activity).apply {
            text = "${memInitial.availableRamMb} MB free"
            textSize = 12f
            maxLines = 1
            includeFontPadding = false
            gravity = Gravity.CENTER_HORIZONTAL
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            setTextColor(Color.WHITE)
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        }
        ramCol.addView(ramLabel)
        ramTile.addView(ramCol)
        botRow.addView(ramTile)

        val upMin = SystemClock.elapsedRealtime() / 60_000L
        val upText = if (upMin >= 60) "${upMin / 60}h" else "${upMin}m"
        val upTile = makeGlassBentoCard(activity, glassTokens, lowRam, cornerDp = 20f, bodyAlpha = 104, scale = 1.02f) {
            close()
            TvTransitions.startActivitySmooth(activity, Intent(activity, DeviceCentreActivity::class.java))
        }.apply {
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f).apply { marginEnd = dp(12) }
        }
        upTile.addView(
            LinearLayout(activity).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                setPadding(dp(8), dp(4), dp(8), dp(4))
                layoutParams = FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
                addView(TextView(activity).apply {
                    text = upText
                    textSize = 25f
                    maxLines = 1
                    includeFontPadding = false
                    gravity = Gravity.CENTER_HORIZONTAL
                    typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
                    setTextColor(Color.WHITE)
                    layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
                })
                addView(TextView(activity).apply {
                    text = "uptime"
                    textSize = 12f
                    maxLines = 1
                    includeFontPadding = false
                    gravity = Gravity.CENTER_HORIZONTAL
                    typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
                    setTextColor(0xDCE2E8F0.toInt())
                    layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                        topMargin = dp(2)
                    }
                })
            }
        )
        botRow.addView(upTile)

        botRow.addView(
            makeCenteredStatTile(activity, TvIconKind.QUICK_SETTINGS, "Settings", glassTokens, lowRam) {
                close()
                onWithPin { TvTransitions.startActivitySmooth(activity, Intent(activity, ThemeStudioActivity::class.java)) }
            }.apply {
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f).apply { marginEnd = dp(12) }
            }
        )
        botRow.addView(
            makeCenteredStatTile(activity, TvIconKind.SCREENSAVER, "Standby", glassTokens, lowRam) {
                close()
                TvTransitions.startActivitySmooth(activity, Intent(activity, ScreensaverActivity::class.java))
            }.apply {
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f)
            }
        )
        rightPane.addView(botRow)

        splitRow.addView(leftPane)
        splitRow.addView(rightPane)
        mainCol.addView(splitRow)

        // Bottom Frosted Liquid Glass Utility Bar (includes 1-tap Hide IP privacy pill!)
        val utilScroll = HorizontalScrollView(activity).apply {
            isHorizontalScrollBarEnabled = false
            clipChildren = false
            clipToPadding = false
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { gravity = Gravity.CENTER_HORIZONTAL }
        }
        val utilRow = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            clipChildren = false
            clipToPadding = false
            setPadding(dp(4), dp(4), dp(4), dp(4))
        }
        lateinit var ipPillLabel: TextView
        val hideIpPill = makeGlassBentoCard(activity, glassTokens, lowRam, cornerDp = 19f, bodyAlpha = 104, scale = 1.02f) {
            val next = !prefs.isHideIpEnabled()
            prefs.setHideIpEnabled(next)
            statusLineView.text = formatStatusLine(if (next) "" else DeviceInfoProvider.readLocalIpv4Address())
            ipPillLabel.text = if (next) "Show IP" else "Hide IP"
            Toast.makeText(activity, if (next) "IP address hidden" else "IP address visible", Toast.LENGTH_SHORT).show()
        }.apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(38)).apply { marginEnd = dp(8) }
            setPadding(dp(14), 0, dp(14), 0)
        }
        val ipRow = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.MATCH_PARENT, Gravity.CENTER)
        }
        ipRow.addView(ImageView(activity).apply {
            setImageDrawable(TvVectorDrawable(TvIconKind.LOCK, Color.WHITE))
            layoutParams = LinearLayout.LayoutParams(dp(14), dp(14)).apply { marginEnd = dp(6) }
        })
        ipPillLabel = TextView(activity).apply {
            text = if (prefs.isHideIpEnabled()) "Show IP" else "Hide IP"
            textSize = 13f
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            setTextColor(Color.WHITE)
        }
        ipRow.addView(ipPillLabel)
        hideIpPill.addView(ipRow)
        utilRow.addView(hideIpPill)

        // #6 Live UDP Air Mouse Bridge status badge + 1-tap Restart Bridge
        val bridgeDot = View(activity).apply {
            val active = CaroBridgeServer.isAnyBridgeListening()
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(if (active) 0xFF34D399.toInt() else 0xFF94A3B8.toInt())
            }
            layoutParams = LinearLayout.LayoutParams(dp(9), dp(9)).apply { marginEnd = dp(7) }
        }
        lateinit var bridgeText: TextView
        val bridgePill = makeGlassBentoCard(activity, glassTokens, lowRam, cornerDp = 19f, bodyAlpha = 104, scale = 1.02f) {
            val a11y = ShibmaAirMouseAccessibilityService.instance
            if (a11y != null) {
                val ok = a11y.restartBridgeNow()
                bridgeDot.background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(if (ok) 0xFF34D399.toInt() else 0xFF94A3B8.toInt())
                }
                bridgeText.text = if (ok) "Mouse ON" else "Mouse OFF"
                Toast.makeText(activity, if (ok) "Air Mouse bridge restarted" else "Enable Bridge in Remote settings", Toast.LENGTH_SHORT).show()
            } else {
                onRestartBridge()
                val active = CaroBridgeServer.isAnyBridgeListening()
                bridgeDot.background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(if (active) 0xFF34D399.toInt() else 0xFF94A3B8.toInt())
                }
                bridgeText.text = if (active) "Mouse ON" else "Mouse OFF"
                Toast.makeText(activity, if (active) "Air Mouse bridge restarted" else "Bridge is off (enable in Remote)", Toast.LENGTH_SHORT).show()
            }
        }.apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(38)).apply { marginEnd = dp(8) }
            setPadding(dp(14), 0, dp(14), 0)
        }
        bridgeText = TextView(activity).apply {
            text = if (CaroBridgeServer.isAnyBridgeListening()) "Mouse ON" else "Mouse OFF"
            textSize = 13f
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            setTextColor(Color.WHITE)
        }
        bridgePill.addView(
            LinearLayout(activity).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                layoutParams = FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.MATCH_PARENT, Gravity.CENTER)
                addView(bridgeDot)
                addView(bridgeText)
            }
        )
        utilRow.addView(bridgePill)

        val actions = listOf(
            Triple("Ambient", TvIconKind.SCREENSAVER) { close(); TvTransitions.startActivitySmooth(activity, Intent(activity, ScreensaverActivity::class.java)) },
            Triple("Live TV", TvIconKind.LIVE_TV) { close(); onLaunchLiveTv() },
            Triple("Studio", TvIconKind.STUDIO) { close(); onWithPin { TvTransitions.startActivitySmooth(activity, Intent(activity, ThemeStudioActivity::class.java)) } },
            Triple("Apps", TvIconKind.APPS_GRID) { close(); onWithPin { TvTransitions.startActivitySmooth(activity, Intent(activity, AppManagerActivity::class.java)) } },
            Triple("Device", TvIconKind.DEVICE) { close(); TvTransitions.startActivitySmooth(activity, Intent(activity, DeviceCentreActivity::class.java)) },
            Triple("Files", TvIconKind.FILE_MANAGER) { close(); TvTransitions.startActivitySmooth(activity, Intent(activity, FileManagerActivity::class.java)) },
            Triple("Phone QR", TvIconKind.PHONE_QR) { close(); TvTransitions.startActivitySmooth(activity, Intent(activity, PhoneCompanionActivity::class.java)) },
            Triple("Remote", TvIconKind.REMOTE) { close(); TvTransitions.startActivitySmooth(activity, Intent(activity, InputSettingsActivity::class.java)) },
            Triple("Updates", TvIconKind.UPDATE) { close(); LauncherUpdateFlow.checkAndPrompt(activity, manual = true) },
            Triple("Stock Home", TvIconKind.STOCK_HOME) { close(); StockLauncherGuard.launchOriginalLauncher(activity) },
            Triple("Close", TvIconKind.CHEVRON_RIGHT) { close() }
        )
        actions.forEach { (label, icon, cb) ->
            val pill = makeGlassBentoCard(activity, glassTokens, lowRam, cornerDp = 19f, bodyAlpha = 100, scale = 1.02f) { cb() }.apply {
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    dp(38)
                ).apply { marginEnd = dp(8) }
                setPadding(dp(14), 0, dp(14), 0)
            }
            pill.addView(
                LinearLayout(activity).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    layoutParams = FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.MATCH_PARENT, Gravity.CENTER)
                    addView(ImageView(activity).apply {
                        setImageDrawable(TvVectorDrawable(icon, Color.WHITE))
                        layoutParams = LinearLayout.LayoutParams(dp(14), dp(14)).apply { marginEnd = dp(6) }
                    })
                    addView(TextView(activity).apply {
                        text = label
                        textSize = 13f
                        typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
                        setTextColor(Color.WHITE)
                    })
                }
            )
            utilRow.addView(pill)
        }
        utilScroll.addView(utilRow)
        mainCol.addView(utilScroll)

        overlay.addView(mainCol)
        rootFrame.addView(overlay)
        overlay.animate().alpha(1f).setDuration(if (lowRam) 90L else 180L).start()
        wifiTile.post { wifiTile.requestFocus() }
    }

    private fun makeGlassBentoCard(
        context: Context,
        tokens: ThemeTokens,
        lowRam: Boolean,
        cornerDp: Float,
        bodyAlpha: Int,
        scale: Float = 1.035f,
        highlightColor: Int? = null,
        onClick: () -> Unit
    ): LiquidGlassCardView {
        return LiquidGlassCardView(context).apply {
            isFocusable = true
            isClickable = true
            setCornerRadiusDp(cornerDp)
            setFocusScaleFactor(scale)
            applyTheme(tokens, lowRam)
            setGlassBodyAlpha(bodyAlpha)
            if (highlightColor != null) {
                setBrandTintColor(highlightColor)
                setAlwaysHighlightGlass(true)
            }
            setOnClickListener { onClick() }
        }
    }

    private fun makeRoundControlTile(
        context: Context,
        label: String,
        icon: TvIconKind,
        active: Boolean,
        tokens: ThemeTokens,
        lowRam: Boolean,
        onClick: () -> Unit
    ): LiquidGlassCardView {
        val d = context.resources.displayMetrics.density
        fun dp(v: Int): Int = (v * d).toInt()
        return makeGlassBentoCard(
            context = context,
            tokens = tokens,
            lowRam = lowRam,
            cornerDp = 22f,
            bodyAlpha = if (active) 128 else 104,
            scale = 1.022f,
            highlightColor = if (active) tokens.accentColor else null,
            onClick = onClick
        ).apply {
            addView(
                LinearLayout(context).apply {
                    orientation = LinearLayout.VERTICAL
                    gravity = Gravity.CENTER
                    layoutParams = FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT
                    )
                    addView(FrameLayout(context).apply {
                        background = GradientDrawable(
                            GradientDrawable.Orientation.TL_BR,
                            if (active) {
                                intArrayOf(tokens.accentColor, ColorUtils.blendARGB(tokens.accentColor, Color.BLACK, 0.22f))
                            } else {
                                intArrayOf(Color.argb(104, 255, 255, 255), Color.argb(46, 255, 255, 255))
                            }
                        ).apply {
                            shape = GradientDrawable.OVAL
                            setStroke((1f * d).toInt().coerceAtLeast(1), Color.argb(if (active) 175 else 98, 255, 255, 255))
                        }
                        layoutParams = LinearLayout.LayoutParams(dp(46), dp(46)).apply { bottomMargin = dp(7) }
                        addView(ImageView(context).apply {
                            setImageDrawable(TvVectorDrawable(icon, Color.WHITE))
                            layoutParams = FrameLayout.LayoutParams(dp(22), dp(22), Gravity.CENTER)
                        })
                    })
                    addView(TextView(context).apply {
                        text = label
                        textSize = 13.5f
                        gravity = Gravity.CENTER
                        typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
                        setTextColor(Color.WHITE)
                        maxLines = 1
                    })
                }
            )
        }
    }

    private fun makeCenteredStatTile(
        context: Context,
        icon: TvIconKind,
        label: String,
        tokens: ThemeTokens,
        lowRam: Boolean,
        onClick: () -> Unit
    ): LiquidGlassCardView {
        val d = context.resources.displayMetrics.density
        fun dp(v: Int): Int = (v * d).toInt()
        return makeGlassBentoCard(context, tokens, lowRam, cornerDp = 20f, bodyAlpha = 104, scale = 1.022f, onClick = onClick).apply {
            addView(
                LinearLayout(context).apply {
                    orientation = LinearLayout.VERTICAL
                    gravity = Gravity.CENTER
                    layoutParams = FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT
                    )
                    addView(ImageView(context).apply {
                        setImageDrawable(TvVectorDrawable(icon, Color.WHITE))
                        layoutParams = LinearLayout.LayoutParams(dp(24), dp(24)).apply { bottomMargin = dp(6) }
                    })
                    addView(TextView(context).apply {
                        text = label
                        textSize = 14f
                        gravity = Gravity.CENTER
                        typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
                        setTextColor(Color.WHITE)
                        maxLines = 1
                    })
                }
            )
        }
    }

    private fun findFirstTextView(vg: ViewGroup): TextView? {
        for (i in 0 until vg.childCount) {
            val ch = vg.getChildAt(i)
            if (ch is TextView) return ch
            if (ch is ViewGroup) findFirstTextView(ch)?.let { return it }
        }
        return null
    }

    private class BentoBackdropView(context: Context) : View(context) {
        private val basePaint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val orbPaint = Paint(Paint.ANTI_ALIAS_FLAG)

        override fun onDraw(canvas: Canvas) {
            val w = width.toFloat()
            val h = height.toFloat()
            if (w <= 0f || h <= 0f) return
            basePaint.shader = LinearGradient(
                0f, 0f, w, h,
                intArrayOf(0xF8041C42.toInt(), 0xFA07152E.toInt(), 0xFC060A16.toInt()),
                floatArrayOf(0f, 0.56f, 1f),
                Shader.TileMode.CLAMP
            )
            canvas.drawRect(0f, 0f, w, h, basePaint)

            orbPaint.shader = RadialGradient(
                w * 0.22f, h * 0.16f, w * 0.44f,
                intArrayOf(0x702080FF.toInt(), 0x002080FF),
                null,
                Shader.TileMode.CLAMP
            )
            canvas.drawRect(0f, 0f, w, h, orbPaint)

            orbPaint.shader = RadialGradient(
                w * 0.80f, h * 0.20f, w * 0.30f,
                intArrayOf(0x406366F1.toInt(), 0x006366F1),
                null,
                Shader.TileMode.CLAMP
            )
            canvas.drawRect(0f, 0f, w, h, orbPaint)

            orbPaint.shader = RadialGradient(
                w * 0.86f, h * 0.82f, w * 0.38f,
                intArrayOf(0x489A6324.toInt(), 0x009A6324),
                null,
                Shader.TileMode.CLAMP
            )
            canvas.drawRect(0f, 0f, w, h, orbPaint)
        }
    }

    private class VerticalVolumeBarView(
        context: Context,
        private val audio: AudioManager,
        private val accent: Int
    ) : View(context) {
        private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(120, 255, 255, 255) }
        private val rect = RectF()
        private val icon = TvVectorDrawable(TvIconKind.VOLUME_UP, Color.WHITE)

        fun refresh() = invalidate()

        override fun onDraw(canvas: Canvas) {
            val w = width.toFloat()
            val h = height.toFloat()
            if (w <= 0f || h <= 0f) return
            val max = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
            val cur = audio.getStreamVolume(AudioManager.STREAM_MUSIC).coerceIn(0, max)
            val frac = cur / max.toFloat()
            val barTop = h * (1f - frac)
            fillPaint.shader = LinearGradient(
                0f, barTop, 0f, h,
                intArrayOf(
                    ColorUtils.setAlphaComponent(accent, 210),
                    ColorUtils.setAlphaComponent(ColorUtils.blendARGB(accent, 0xFF0A3A7E.toInt(), 0.35f), 195)
                ),
                null,
                Shader.TileMode.CLAMP
            )
            rect.set(0f, barTop, w, h)
            canvas.drawRect(rect, fillPaint)
            if (frac > 0.04f && frac < 0.96f) {
                canvas.drawRect(0f, barTop, w, barTop + 2f, linePaint)
            }

            val iconSz = (w * 0.30f).toInt().coerceAtLeast(24)
            val cx = (w * 0.5f).toInt()
            val cy = (h - iconSz * 1.15f).toInt()
            icon.setBounds(cx - iconSz / 2, cy - iconSz / 2, cx + iconSz / 2, cy + iconSz / 2)
            icon.draw(canvas)
        }
    }

    private class CircularRamRingView(
        context: Context,
        private var availMb: Long,
        private var totalMb: Long
    ) : View(context) {
        private val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            color = Color.argb(66, 255, 255, 255)
        }
        private val arcPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            color = 0xFF34D399.toInt()
        }
        private val rect = RectF()

        fun update(avail: Long, total: Long) {
            availMb = avail
            totalMb = total
            invalidate()
        }

        override fun onDraw(canvas: Canvas) {
            val stroke = (width * 0.12f).coerceAtLeast(4f)
            trackPaint.strokeWidth = stroke
            arcPaint.strokeWidth = stroke
            val pad = stroke * 0.6f
            rect.set(pad, pad, width - pad, height - pad)
            canvas.drawOval(rect, trackPaint)
            val frac = if (totalMb > 0) (availMb.toFloat() / totalMb.toFloat()).coerceIn(0f, 1f) else 0.5f
            canvas.drawArc(rect, -90f, 360f * frac, false, arcPaint)
        }
    }
}
