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
import com.shibma.launcher.core.design.ThemeTokens
import com.shibma.launcher.core.design.TvIconKind
import com.shibma.launcher.core.design.TvTransitions
import com.shibma.launcher.core.design.TvVectorDrawable
import com.shibma.launcher.core.system.AppEntry
import com.shibma.launcher.core.system.DeviceInfoProvider
import com.shibma.launcher.core.system.LauncherUpdateFlow
import com.shibma.launcher.core.system.LowRamMonitor
import com.shibma.launcher.core.system.ShibmaPrefs
import com.shibma.launcher.core.system.StockLauncherGuard
import com.shibma.launcher.feature.devicentre.DeviceCentreActivity
import com.shibma.launcher.feature.devicentre.FileManagerActivity
import com.shibma.launcher.feature.devicentre.PhoneCompanionActivity
import com.shibma.launcher.feature.remote.InputSettingsActivity
import com.shibma.launcher.feature.studio.ThemeStudioActivity
import java.util.Calendar

/**
 * Full-screen frosted Bento Control Center overlay for Glass OS Mode.
 * Pure native Canvas / GradientDrawable rendering — crisp at 720p/1080p and light on 1 GB RAM.
 */
object GlassOsControlCenter {

    private const val OVERLAY_TAG = "glass_os_control_center_overlay"

    fun isOpen(rootFrame: FrameLayout): Boolean = rootFrame.findViewWithTag<View>(OVERLAY_TAG) != null

    fun dismiss(rootFrame: FrameLayout): Boolean {
        val existing = rootFrame.findViewWithTag<View>(OVERLAY_TAG) ?: return false
        existing.animate().alpha(0f).setDuration(140L).withEndAction {
            rootFrame.removeView(existing)
        }.start()
        return true
    }

    fun show(
        activity: Activity,
        rootFrame: FrameLayout,
        prefs: ShibmaPrefs,
        tokens: ThemeTokens,
        lowRam: Boolean,
        spotlightApp: AppEntry?,
        onLaunchLiveTv: () -> Unit,
        onOpenInputsDrawer: () -> Unit,
        onWithPin: (() -> Unit) -> Unit,
        onPreferencesChanged: () -> Unit
    ) {
        if (isOpen(rootFrame)) {
            dismiss(rootFrame)
            return
        }

        val d = activity.resources.displayMetrics.density
        fun dp(v: Int): Int = (v * d).toInt()
        val audio = activity.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val net = DeviceInfoProvider.readNetworkSummary(activity)
        val ip = DeviceInfoProvider.readLocalIpv4Address()
        val btOn = runCatching {
            @Suppress("DEPRECATION")
            BluetoothAdapter.getDefaultAdapter()?.isEnabled == true
        }.getOrDefault(false)
        val memInitial = LowRamMonitor.readSnapshot(activity)

        val overlay = FrameLayout(activity).apply {
            tag = OVERLAY_TAG
            isClickable = true
            isFocusable = false
            alpha = 0f
            elevation = dp(40).toFloat()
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
            setPadding(dp(44), dp(28), dp(44), dp(20))
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        }

        val splitRow = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                0,
                1f
            )
        }

        // ==================== LEFT PANE: Clock, Date, Media/Spotlight Card ====================
        val leftPane = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 0.40f).apply {
                marginEnd = dp(32)
            }
        }
        leftPane.addView(TextView(activity).apply {
            text = "CONTROL CENTER"
            textSize = 11.5f
            letterSpacing = 0.16f
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            setTextColor(0xB8DBEAFE.toInt())
            setPadding(0, 0, 0, dp(8))
        })

        val clockFmt = prefs.getClockFormatMode()
        leftPane.addView(TextClock(activity).apply {
            format12Hour = if (clockFmt == "24H") "HH:mm" else "h:mm a"
            format24Hour = if (clockFmt == "12H") "h:mm a" else "HH:mm"
            textSize = 48f
            typeface = Typeface.create("sans-serif", Typeface.BOLD)
            setTextColor(Color.WHITE)
            setShadowLayer(8f, 0f, 3f, Color.argb(90, 0, 0, 0))
        })
        leftPane.addView(TextClock(activity).apply {
            format12Hour = "EEEE, d MMMM"
            format24Hour = "EEEE, d MMMM"
            textSize = 15.5f
            typeface = Typeface.create("sans-serif-light", Typeface.NORMAL)
            setTextColor(0xDCE2E8F0.toInt())
            setPadding(0, dp(2), 0, dp(10))
        })
        leftPane.addView(TextView(activity).apply {
            text = "${Build.MODEL} · $net ($ip)"
            textSize = 11.5f
            setTextColor(0x99CBD5E1.toInt())
            setPadding(0, 0, 0, dp(22))
        })

        val np = ShibmaNowPlayingService.readCurrentMedia(activity)
        val mediaCard = makeBentoContainer(activity, cornerDp = 20f, alpha = 78) {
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
        }
        mediaRow.addView(FrameLayout(activity).apply {
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(12).toFloat()
                setColor(ColorUtils.setAlphaComponent(tokens.accentColor, 165))
            }
            layoutParams = LinearLayout.LayoutParams(dp(46), dp(46)).apply { marginEnd = dp(14) }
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
            textSize = 9.5f
            letterSpacing = 0.12f
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            setTextColor(0xA8E2E8F0.toInt())
        })
        mediaTextCol.addView(TextView(activity).apply {
            text = np?.title?.takeIf { it.isNotBlank() } ?: spotlightApp?.label ?: "Shibma Launcher"
            textSize = 15.5f
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            setTextColor(Color.WHITE)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        })
        mediaTextCol.addView(TextView(activity).apply {
            text = when {
                np != null && np.artist.isNotBlank() -> "${np.artist} · Tap OK to Play/Pause"
                np != null -> "Tap OK to toggle playback"
                spotlightApp != null -> "v${spotlightApp.versionName.ifBlank { "?" }} · Tap OK to open"
                else -> "Press OK to explore your apps"
            }
            textSize = 11.5f
            setTextColor(0xB8CBD5E1.toInt())
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        })
        mediaRow.addView(mediaTextCol)
        mediaCard.addView(mediaRow)
        leftPane.addView(mediaCard)

        // ==================== RIGHT PANE: Frosted Bento Grid ====================
        val rightPane = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 0.60f)
        }

        // Top Bento Block: [2x2 Quick Controls] | [Vertical Volume] | [Sky / Day-Night]
        val topBlock = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                dp(196)
            ).apply { bottomMargin = dp(10) }
        }

        val left2x2 = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1.9f).apply {
                marginEnd = dp(10)
            }
        }
        val row2x2Top = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f).apply {
                bottomMargin = dp(10)
            }
        }
        val row2x2Bot = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f)
        }

        val wifiConnected = net != "Offline"
        val wifiTile = makeRoundControlTile(activity, "Wi-Fi", TvIconKind.WIFI, wifiConnected, tokens.accentColor) {
            close()
            runCatching { activity.startActivity(Intent(Settings.ACTION_WIFI_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
        }.apply {
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f).apply { marginEnd = dp(10) }
        }
        val btTile = makeRoundControlTile(activity, "Bluetooth", TvIconKind.BLUETOOTH, btOn, tokens.accentColor) {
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
            tokens.accentColor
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
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f).apply { marginEnd = dp(10) }
        }
        sleepLabelView = findFirstTextView(sleepTile)!!

        val ambientTile = makeRoundControlTile(activity, "Ambient", TvIconKind.SCREENSAVER, false, tokens.accentColor) {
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

        // Tall Vertical Volume Capsule
        val volBarView = VerticalVolumeBarView(activity, audio, tokens.accentColor)
        val volCard = makeBentoContainer(activity, cornerDp = 24f, alpha = 72) {
            audio.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_RAISE, 0)
            volBarView.refresh()
        }.apply {
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 0.92f).apply {
                marginEnd = dp(10)
            }
            setOnKeyListener { _, keyCode, event ->
                if (event.action == KeyEvent.ACTION_DOWN) {
                    when (keyCode) {
                        KeyEvent.KEYCODE_DPAD_UP -> {
                            audio.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_RAISE, 0)
                            volBarView.refresh()
                            return@setOnKeyListener true
                        }
                        KeyEvent.KEYCODE_DPAD_DOWN -> {
                            audio.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_LOWER, 0)
                            volBarView.refresh()
                            return@setOnKeyListener true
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

        // Tall Sky / Mode Card
        val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        val isNight = hour < 6 || hour >= 19
        val skyCard = makeBentoContainer(activity, cornerDp = 24f, alpha = 72) {
            val cur = prefs.getThemeConfig()
            prefs.saveThemeConfig(cur.copy(isDark = !cur.isDark))
            Toast.makeText(activity, if (!cur.isDark) "Dark Glass active" else "Light Glass active", Toast.LENGTH_SHORT).show()
            onPreferencesChanged()
        }.apply {
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1.05f)
            setPadding(dp(14), dp(14), dp(14), dp(14))
        }
        val skyCol = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL }
        skyCol.addView(TextView(activity).apply {
            text = if (isNight) "NIGHT SKY" else "DAY SKY"
            textSize = 9.5f
            letterSpacing = 0.1f
            setTextColor(0xA8E2E8F0.toInt())
        })
        skyCol.addView(ImageView(activity).apply {
            setImageDrawable(TvVectorDrawable(TvIconKind.SUN_MOON, 0xFFE2E8F0.toInt()))
            layoutParams = LinearLayout.LayoutParams(dp(26), dp(26)).apply { topMargin = dp(10) }
        })
        skyCol.addView(View(activity).apply {
            layoutParams = LinearLayout.LayoutParams(1, 0, 1f)
        })
        skyCol.addView(TextView(activity).apply {
            text = if (tokens.isDark) "Dark Glass" else "Daylight"
            textSize = 11f
            setTextColor(0xB8CBD5E1.toInt())
        })
        skyCol.addView(TextView(activity).apply {
            text = if (prefs.isDayNightScheduleEnabled()) "Auto ON" else "Tap to toggle"
            textSize = 13f
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            setTextColor(Color.WHITE)
        })
        skyCard.addView(skyCol)
        topBlock.addView(skyCard)
        rightPane.addView(topBlock)

        // Middle Bento Row: [INPUTS group] | [Display] | [Sound]
        val midRow = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                dp(88)
            ).apply { bottomMargin = dp(10) }
        }
        val inputsBox = makeBentoContainer(activity, cornerDp = 20f, alpha = 72) {
            close()
            onOpenInputsDrawer()
        }.apply {
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1.9f).apply {
                marginEnd = dp(10)
            }
            setPadding(dp(14), dp(10), dp(14), dp(10))
        }
        val inputsCol = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL }
        inputsCol.addView(TextView(activity).apply {
            text = "INPUTS"
            textSize = 9.5f
            letterSpacing = 0.1f
            setTextColor(0xA8E2E8F0.toInt())
            setPadding(0, 0, 0, dp(6))
        })
        val inputsChips = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        listOf("Live TV", "HDMI 1", "AV").forEachIndexed { idx, label ->
            inputsChips.addView(TextView(activity).apply {
                text = label
                textSize = 11.5f
                typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
                setTextColor(Color.WHITE)
                gravity = Gravity.CENTER
                background = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = dp(10).toFloat()
                    setColor(if (idx == 0) ColorUtils.setAlphaComponent(tokens.accentColor, 150) else Color.argb(46, 255, 255, 255))
                }
                layoutParams = LinearLayout.LayoutParams(0, dp(36), 1f).apply {
                    if (idx < 2) marginEnd = dp(6)
                }
            })
        }
        inputsCol.addView(inputsChips)
        inputsBox.addView(inputsCol)
        midRow.addView(inputsBox)

        midRow.addView(
            makeSmallStatTile(activity, TvIconKind.DISPLAY, "Picture") {
                close()
                runCatching { activity.startActivity(Intent(Settings.ACTION_DISPLAY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            }.apply {
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 0.92f).apply {
                    marginEnd = dp(10)
                }
            }
        )
        midRow.addView(
            makeSmallStatTile(activity, TvIconKind.VOLUME_UP, "Sound") {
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
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                dp(90)
            ).apply { bottomMargin = dp(12) }
        }
        val ramRing = CircularRamRingView(activity, memInitial.availableRamMb, memInitial.totalRamMb)
        lateinit var ramLabel: TextView
        val ramTile = makeBentoContainer(activity, cornerDp = 20f, alpha = 72) {
            val freed = LowRamMonitor.boostMemoryNow(activity)
            val snap = LowRamMonitor.readSnapshot(activity)
            ramRing.update(snap.availableRamMb, snap.totalRamMb)
            ramLabel.text = "${snap.availableRamMb} MB free"
            Toast.makeText(activity, "Reclaimed ~$freed MB (${snap.availableRamMb} MB free)", Toast.LENGTH_SHORT).show()
        }.apply {
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f).apply { marginEnd = dp(10) }
            setPadding(dp(8), dp(10), dp(8), dp(8))
        }
        val ramCol = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
        }
        ramCol.addView(ramRing, LinearLayout.LayoutParams(dp(42), dp(42)).apply { bottomMargin = dp(4) })
        ramLabel = TextView(activity).apply {
            text = "${memInitial.availableRamMb} MB free"
            textSize = 11f
            setTextColor(0xDCE2E8F0.toInt())
        }
        ramCol.addView(ramLabel)
        ramTile.addView(ramCol)
        botRow.addView(ramTile)

        val upMin = SystemClock.elapsedRealtime() / 60_000L
        val upText = if (upMin >= 60) "${upMin / 60}h" else "${upMin}m"
        val upTile = makeBentoContainer(activity, cornerDp = 20f, alpha = 72) {
            close()
            TvTransitions.startActivitySmooth(activity, Intent(activity, DeviceCentreActivity::class.java))
        }.apply {
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f).apply { marginEnd = dp(10) }
        }
        upTile.addView(LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            addView(TextView(activity).apply {
                text = upText
                textSize = 22f
                typeface = Typeface.create("sans-serif", Typeface.BOLD)
                setTextColor(Color.WHITE)
            })
            addView(TextView(activity).apply {
                text = "uptime"
                textSize = 11f
                setTextColor(0xB8CBD5E1.toInt())
            })
        })
        botRow.addView(upTile)

        botRow.addView(
            makeSmallStatTile(activity, TvIconKind.QUICK_SETTINGS, "Settings") {
                close()
                onWithPin { TvTransitions.startActivitySmooth(activity, Intent(activity, ThemeStudioActivity::class.java)) }
            }.apply {
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f).apply { marginEnd = dp(10) }
            }
        )
        botRow.addView(
            makeSmallStatTile(activity, TvIconKind.SCREENSAVER, "Standby") {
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

        // Compact Bottom Utility Bar (keeps all launcher features 1 click away)
        val utilScroll = HorizontalScrollView(activity).apply {
            isHorizontalScrollBarEnabled = false
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { gravity = Gravity.CENTER_HORIZONTAL }
        }
        val utilRow = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val actions = listOf(
            Triple("Live TV", TvIconKind.LIVE_TV) { close(); onLaunchLiveTv() },
            Triple("Studio", TvIconKind.STUDIO) { close(); onWithPin { TvTransitions.startActivitySmooth(activity, Intent(activity, ThemeStudioActivity::class.java)) } },
            Triple("App Manager", TvIconKind.APPS_GRID) { close(); onWithPin { TvTransitions.startActivitySmooth(activity, Intent(activity, AppManagerActivity::class.java)) } },
            Triple("Device", TvIconKind.DEVICE) { close(); TvTransitions.startActivitySmooth(activity, Intent(activity, DeviceCentreActivity::class.java)) },
            Triple("Files", TvIconKind.FILE_MANAGER) { close(); TvTransitions.startActivitySmooth(activity, Intent(activity, FileManagerActivity::class.java)) },
            Triple("Phone QR", TvIconKind.PHONE_QR) { close(); TvTransitions.startActivitySmooth(activity, Intent(activity, PhoneCompanionActivity::class.java)) },
            Triple("Remote", TvIconKind.REMOTE) { close(); TvTransitions.startActivitySmooth(activity, Intent(activity, InputSettingsActivity::class.java)) },
            Triple("Updates", TvIconKind.UPDATE) { close(); LauncherUpdateFlow.checkAndPrompt(activity, manual = true) },
            Triple("Stock Home", TvIconKind.STOCK_HOME) { close(); StockLauncherGuard.launchOriginalLauncher(activity) },
            Triple("Close", TvIconKind.CHEVRON_RIGHT) { close() }
        )
        actions.forEach { (label, icon, cb) ->
            val pill = makeBentoContainer(activity, cornerDp = 18f, alpha = 64) { cb() }.apply {
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    dp(34)
                ).apply { marginEnd = dp(8) }
                setPadding(dp(12), 0, dp(12), 0)
            }
            pill.addView(LinearLayout(activity).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                addView(ImageView(activity).apply {
                    setImageDrawable(TvVectorDrawable(icon, 0xE6F8FAFC.toInt()))
                    layoutParams = LinearLayout.LayoutParams(dp(14), dp(14)).apply { marginEnd = dp(6) }
                })
                addView(TextView(activity).apply {
                    text = label
                    textSize = 11.5f
                    typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
                    setTextColor(Color.WHITE)
                })
            })
            utilRow.addView(pill)
        }
        utilScroll.addView(utilRow)
        mainCol.addView(utilScroll)

        overlay.addView(mainCol)
        rootFrame.addView(overlay)
        overlay.animate().alpha(1f).setDuration(if (lowRam) 90L else 190L).start()
        wifiTile.post { wifiTile.requestFocus() }
    }

    private fun makeBentoContainer(
        context: Context,
        cornerDp: Float,
        alpha: Int,
        onClick: () -> Unit
    ): FrameLayout {
        val d = context.resources.displayMetrics.density
        val normalBg = GradientDrawable(
            GradientDrawable.Orientation.TL_BR,
            intArrayOf(
                Color.argb((alpha + 22).coerceAtMost(255), 118, 134, 166),
                Color.argb(alpha, 34, 46, 70)
            )
        ).apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = cornerDp * d
            setStroke((1f * d).toInt().coerceAtLeast(1), Color.argb(72, 255, 255, 255))
        }
        val focusBg = GradientDrawable(
            GradientDrawable.Orientation.TL_BR,
            intArrayOf(
                Color.argb((alpha + 56).coerceAtMost(255), 156, 178, 214),
                Color.argb((alpha + 28).coerceAtMost(255), 54, 72, 108)
            )
        ).apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = cornerDp * d
            setStroke((2.2f * d).toInt().coerceAtLeast(2), Color.argb(235, 255, 255, 255))
        }
        return FrameLayout(context).apply {
            isFocusable = true
            isClickable = true
            background = normalBg
            setOnFocusChangeListener { v, hasFocus ->
                v.background = if (hasFocus) focusBg else normalBg
                v.animate()
                    .scaleX(if (hasFocus) 1.04f else 1f)
                    .scaleY(if (hasFocus) 1.04f else 1f)
                    .setDuration(120L)
                    .start()
            }
            setOnClickListener { onClick() }
        }
    }

    private fun makeRoundControlTile(
        context: Context,
        label: String,
        icon: TvIconKind,
        active: Boolean,
        accent: Int,
        onClick: () -> Unit
    ): FrameLayout {
        val d = context.resources.displayMetrics.density
        fun dp(v: Int): Int = (v * d).toInt()
        return makeBentoContainer(context, cornerDp = 22f, alpha = if (active) 96 else 68, onClick = onClick).apply {
            addView(LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                addView(FrameLayout(context).apply {
                    background = GradientDrawable().apply {
                        shape = GradientDrawable.OVAL
                        setColor(if (active) accent else Color.argb(58, 255, 255, 255))
                    }
                    layoutParams = LinearLayout.LayoutParams(dp(44), dp(44)).apply { bottomMargin = dp(6) }
                    addView(ImageView(context).apply {
                        setImageDrawable(TvVectorDrawable(icon, Color.WHITE))
                        layoutParams = FrameLayout.LayoutParams(dp(20), dp(20), Gravity.CENTER)
                    })
                })
                addView(TextView(context).apply {
                    text = label
                    textSize = 11f
                    typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
                    setTextColor(0xF0F8FAFC.toInt())
                    maxLines = 1
                })
            })
        }
    }

    private fun makeSmallStatTile(
        context: Context,
        icon: TvIconKind,
        label: String,
        onClick: () -> Unit
    ): FrameLayout {
        val d = context.resources.displayMetrics.density
        fun dp(v: Int): Int = (v * d).toInt()
        return makeBentoContainer(context, cornerDp = 20f, alpha = 72, onClick = onClick).apply {
            addView(LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                addView(ImageView(context).apply {
                    setImageDrawable(TvVectorDrawable(icon, 0xF0F8FAFC.toInt()))
                    layoutParams = LinearLayout.LayoutParams(dp(22), dp(22)).apply { bottomMargin = dp(6) }
                })
                addView(TextView(context).apply {
                    text = label
                    textSize = 11.5f
                    typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
                    setTextColor(0xF0F8FAFC.toInt())
                    maxLines = 1
                })
            })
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
                intArrayOf(0xF0052A63.toInt(), 0xF2081B3E.toInt(), 0xF50B1120.toInt()),
                floatArrayOf(0f, 0.55f, 1f),
                Shader.TileMode.CLAMP
            )
            canvas.drawRect(0f, 0f, w, h, basePaint)

            orbPaint.shader = RadialGradient(
                w * 0.22f, h * 0.16f, w * 0.42f,
                intArrayOf(0x661D7BFF.toInt(), 0x001D7BFF),
                null,
                Shader.TileMode.CLAMP
            )
            canvas.drawRect(0f, 0f, w, h, orbPaint)

            orbPaint.shader = RadialGradient(
                w * 0.85f, h * 0.80f, w * 0.36f,
                intArrayOf(0x447C5620.toInt(), 0x007C5620),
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
            fillPaint.color = ColorUtils.setAlphaComponent(accent, 148)
            rect.set(0f, barTop, w, h)
            canvas.drawRect(rect, fillPaint)

            val iconSz = (w * 0.30f).toInt().coerceAtLeast(22)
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
            color = Color.argb(60, 255, 255, 255)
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
