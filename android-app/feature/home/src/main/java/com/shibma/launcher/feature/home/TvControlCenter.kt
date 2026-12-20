package com.shibma.launcher.feature.home

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.Typeface
import android.media.AudioManager
import android.os.Build
import android.os.SystemClock
import android.provider.Settings
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import com.shibma.launcher.core.design.DrawerActionItem
import com.shibma.launcher.core.design.GlassSideDrawerHost
import com.shibma.launcher.core.design.LiquidGlassCardView
import com.shibma.launcher.core.design.ShaderTheme
import com.shibma.launcher.core.design.ThemeTokens
import com.shibma.launcher.core.design.TvGlassUi
import com.shibma.launcher.core.design.TvIconKind
import com.shibma.launcher.core.design.TvTransitions
import com.shibma.launcher.core.design.TvVectorDrawable
import com.shibma.launcher.core.system.DeviceInfoProvider
import com.shibma.launcher.core.system.LowRamMonitor
import com.shibma.launcher.core.system.ShibmaPrefs
import com.shibma.launcher.core.system.StockLauncherGuard
import com.shibma.launcher.feature.devicentre.DeviceCentreActivity
import com.shibma.launcher.feature.devicentre.FileManagerActivity
import com.shibma.launcher.feature.devicentre.PhoneCompanionActivity
import com.shibma.launcher.feature.remote.InputSettingsActivity
import com.shibma.launcher.feature.store.LauncherUpdateFlow
import com.shibma.launcher.feature.store.ShibmaStoreActivity
import com.shibma.launcher.feature.studio.ThemeStudioActivity

/**
 * Apple tvOS-style Liquid Glass Control Center Drawer:
 * Houses box status, 2x2 Quick Control Tiles, TV Audio/Media controls,
 * One-Tap RAM Boost, Sleep Timer, Focus Glide toggle, and launcher tools.
 */
object TvControlCenter {

    fun show(
        activity: Activity,
        drawerHost: GlassSideDrawerHost,
        prefs: ShibmaPrefs,
        tokens: ThemeTokens,
        lowRam: Boolean,
        onLaunchLiveTv: () -> Unit,
        onOpenInputsDrawer: (() -> Unit)? = null,
        onWithPin: (() -> Unit) -> Unit,
        onPreferencesChanged: () -> Unit
    ) {
        val d = activity.resources.displayMetrics.density
        fun dp(v: Int): Int = (v * d).toInt()
        val audio = activity.getSystemService(Context.AUDIO_SERVICE) as AudioManager

        drawerHost.showCustomSheet(widthDp = 435, tokens = tokens, lowRam = lowRam) { container, close ->
            val mem = LowRamMonitor.readSnapshot(activity)
            val net = DeviceInfoProvider.readNetworkSummary(activity)
            val ip = DeviceInfoProvider.readLocalIpv4Address()

            // Header Title
            container.addView(TextView(activity).apply {
                text = "Control Center"
                textSize = 21f
                typeface = Typeface.create("sans-serif-light", Typeface.BOLD)
                setTextColor(tokens.primaryTextColor)
            })
            val statusLine = TextView(activity).apply {
                val sleepRem = prefs.getSleepTimerRemainingMinutes()
                val sleepTag = if (sleepRem > 0) " · Ambient in ${sleepRem}m" else ""
                text = "${Build.MODEL} · ${mem.availableRamMb}/${mem.totalRamMb} MB Free · $net ($ip)$sleepTag"
                textSize = 11.5f
                setTextColor(tokens.secondaryTextColor)
                setPadding(0, dp(2), 0, dp(12))
            }
            container.addView(statusLine)

            // 2x2 Tactile Quick Control Tiles
            var firstFocus: View? = null
            fun makeSquareTile(title: String, sub: String, icon: TvIconKind, highlight: Boolean = false, onClick: () -> Unit): LiquidGlassCardView {
                val tile = LiquidGlassCardView(activity).apply {
                    isFocusable = true
                    isClickable = true
                    setCornerRadiusDp(18f)
                    applyTheme(tokens, lowRam)
                    setGlassBodyAlpha(if (tokens.isDark) 96 else 140)
                    if (highlight) {
                        setBrandTintColor(tokens.accentColor)
                        setAlwaysHighlightGlass(true)
                    }
                    layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                        setMargins(dp(4), dp(4), dp(4), dp(4))
                    }
                    setPadding(dp(14), dp(12), dp(14), dp(12))
                    setOnClickListener { onClick() }
                }
                val col = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL }
                col.addView(android.widget.ImageView(activity).apply {
                    setImageDrawable(TvVectorDrawable(icon, if (highlight) tokens.accentColor else tokens.primaryTextColor))
                    layoutParams = LinearLayout.LayoutParams(dp(20), dp(20)).apply { bottomMargin = dp(6) }
                })
                col.addView(TextView(activity).apply {
                    text = title
                    textSize = 13.5f
                    typeface = Typeface.create(tokens.fontTypeface, Typeface.BOLD)
                    setTextColor(tokens.primaryTextColor)
                })
                col.addView(TextView(activity).apply {
                    text = sub
                    textSize = 11f
                    setTextColor(tokens.secondaryTextColor)
                })
                tile.addView(col)
                return tile
            }

            val liveTvTile = makeSquareTile("Live TV", "TV & Channels", TvIconKind.LIVE_TV, highlight = true) {
                close()
                onLaunchLiveTv()
            }
            firstFocus = liveTvTile

            val inputsTile = makeSquareTile("Inputs", "HDMI / AV", TvIconKind.INPUTS) {
                close()
                if (onOpenInputsDrawer != null) onOpenInputsDrawer()
                else TvTransitions.startActivitySmooth(activity, Intent(activity, ScreensaverActivity::class.java))
            }
            val gridRow1 = LinearLayout(activity).apply {
                orientation = LinearLayout.HORIZONTAL
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
                addView(liveTvTile)
                addView(inputsTile)
            }
            container.addView(gridRow1)

            val wifiTile = makeSquareTile("Wi-Fi", net, TvIconKind.WIFI) {
                close()
                runCatching { activity.startActivity(Intent(Settings.ACTION_WIFI_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            }
            val btTile = makeSquareTile("Bluetooth", "Remotes & Audio", TvIconKind.BLUETOOTH) {
                close()
                runCatching { activity.startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            }
            val gridRow2 = LinearLayout(activity).apply {
                orientation = LinearLayout.HORIZONTAL
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                    bottomMargin = dp(10)
                }
                addView(wifiTile)
                addView(btTile)
            }
            container.addView(gridRow2)

            // Built-in TV Audio & Media Control Bar
            val audioCard = LiquidGlassCardView(activity).apply {
                setCornerRadiusDp(18f)
                setInteractiveGlass(false)
                applyTheme(tokens, lowRam)
                setGlassBodyAlpha(if (tokens.isDark) 92 else 136)
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                    bottomMargin = dp(10)
                }
                setPadding(dp(14), dp(12), dp(14), dp(12))
            }
            val audioCol = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL }
            val volLabel = TextView(activity).apply {
                textSize = 12.5f
                typeface = Typeface.create(tokens.fontTypeface, Typeface.BOLD)
                setTextColor(tokens.primaryTextColor)
                setPadding(0, 0, 0, dp(8))
            }
            fun updateVolText() {
                val max = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
                val cur = audio.getStreamVolume(AudioManager.STREAM_MUSIC)
                val pct = (cur * 100) / max
                val muted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) audio.isStreamMute(AudioManager.STREAM_MUSIC) else cur == 0
                volLabel.text = if (muted) "TV Media Audio · Muted" else "TV Media Audio · Volume $pct%"
            }
            updateVolText()
            audioCol.addView(volLabel)

            val mediaBtnRow = LinearLayout(activity).apply { orientation = LinearLayout.HORIZONTAL }
            fun sendMediaKey(code: Int) {
                val now = SystemClock.uptimeMillis()
                audio.dispatchMediaKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_DOWN, code, 0))
                audio.dispatchMediaKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_UP, code, 0))
            }
            mediaBtnRow.addView(TvGlassUi.makeIconPill(activity, "", TvIconKind.VOLUME_DOWN, tokens, lowRam) {
                audio.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_LOWER, 0)
                updateVolText()
            })
            mediaBtnRow.addView(TvGlassUi.makeIconPill(activity, "", TvIconKind.MUTE, tokens, lowRam) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                    audio.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_TOGGLE_MUTE, 0)
                }
                updateVolText()
            })
            mediaBtnRow.addView(TvGlassUi.makeIconPill(activity, "", TvIconKind.VOLUME_UP, tokens, lowRam) {
                audio.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_RAISE, 0)
                updateVolText()
            })
            mediaBtnRow.addView(TvGlassUi.makeIconPill(activity, "", TvIconKind.PLAY_PAUSE, tokens, lowRam) {
                sendMediaKey(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE)
            })
            mediaBtnRow.addView(TvGlassUi.makeIconPill(activity, "", TvIconKind.NEXT, tokens, lowRam) {
                sendMediaKey(KeyEvent.KEYCODE_MEDIA_NEXT)
            })
            audioCol.addView(mediaBtnRow)
            audioCard.addView(audioCol)
            container.addView(audioCard)

            val np = ShibmaNowPlayingService.readCurrentMedia(activity)
            if (np != null && np.title.isNotBlank()) {
                val npCard = LiquidGlassCardView(activity).apply {
                    setCornerRadiusDp(18f)
                    setInteractiveGlass(false)
                    applyTheme(tokens, lowRam)
                    setGlassBodyAlpha(if (tokens.isDark) 96 else 142)
                    layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                        bottomMargin = dp(10)
                    }
                    setPadding(dp(14), dp(10), dp(14), dp(10))
                }
                val npCol = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL }
                npCol.addView(TextView(activity).apply {
                    text = "♪ Now Playing · ${np.title}"
                    textSize = 13f
                    typeface = Typeface.create(tokens.fontTypeface, Typeface.BOLD)
                    setTextColor(tokens.primaryTextColor)
                    maxLines = 1
                })
                if (np.artist.isNotBlank()) {
                    npCol.addView(TextView(activity).apply {
                        text = np.artist
                        textSize = 11.5f
                        setTextColor(tokens.secondaryTextColor)
                        maxLines = 1
                    })
                }
                val npRow = LinearLayout(activity).apply {
                    orientation = LinearLayout.HORIZONTAL
                    setPadding(0, dp(6), 0, 0)
                }
                npRow.addView(TvGlassUi.makeIconPill(activity, "Prev", TvIconKind.MOVE_LEFT, tokens, lowRam) {
                    ShibmaNowPlayingService.skipPrevious(activity)
                })
                npRow.addView(TvGlassUi.makeIconPill(activity, if (np.isPlaying) "Pause" else "Play", TvIconKind.PLAY_PAUSE, tokens, lowRam, highlighted = true) {
                    ShibmaNowPlayingService.togglePlayPause(activity)
                })
                npRow.addView(TvGlassUi.makeIconPill(activity, "Next", TvIconKind.NEXT, tokens, lowRam) {
                    ShibmaNowPlayingService.skipNext(activity)
                })
                npCol.addView(npRow)
                npCard.addView(npCol)
                container.addView(npCard)
            }

            // Quick Profile Switcher & Live Shader Cycler
            val profiles = prefs.getProfiles()
            val activeProf = prefs.getActiveProfile()
            val profRow = LinearLayout(activity).apply {
                orientation = LinearLayout.HORIZONTAL
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                    bottomMargin = dp(8)
                }
            }
            profiles.take(3).forEach { prof ->
                profRow.addView(TvGlassUi.makeIconPill(activity, prof.name, TvIconKind.PROFILE, tokens, lowRam, highlighted = prof.id == activeProf.id) {
                    prefs.setActiveProfileId(prof.id)
                    Toast.makeText(activity, "Switched profile to ${prof.name}", Toast.LENGTH_SHORT).show()
                    close()
                    onPreferencesChanged()
                })
            }
            container.addView(profRow)

            // Quick live shader cycler right inside Control Center
            val curShader = prefs.getThemeConfig().shader.theme
            lateinit var shaderCard: LiquidGlassCardView
            shaderCard = TvGlassUi.makeActionRowCard(
                context = activity,
                title = "Live Shader: ${curShader.displayName}",
                subtitle = "Tap to cycle real-life GPU shader themes live",
                iconKind = TvIconKind.SHADER,
                selected = curShader != ShaderTheme.OFF,
                tokens = tokens,
                lowRam = lowRam
            ) {
                val cfg = prefs.getThemeConfig()
                val all = ShaderTheme.entries
                val next = all[(all.indexOf(cfg.shader.theme) + 1) % all.size]
                prefs.saveThemeConfig(cfg.copy(shader = cfg.shader.copy(theme = next)))
                shaderCard.findViewById<TextView>(android.R.id.text1)?.text = "Live Shader: ${next.displayName}"
                shaderCard.setAlwaysHighlightGlass(next != ShaderTheme.OFF)
                Toast.makeText(activity, "Shader: ${next.displayName}", Toast.LENGTH_SHORT).show()
                onPreferencesChanged()
            }
            container.addView(shaderCard)

            // RAM Boost + Sleep Timer + Gliding Focus
            container.addView(
                TvGlassUi.makeActionRowCard(
                    context = activity,
                    title = "Boost Memory Now",
                    subtitle = "Trim icon caches & reclaim free RAM (${mem.availableRamMb} MB free)",
                    iconKind = TvIconKind.BOOST,
                    tokens = tokens,
                    lowRam = lowRam
                ) {
                    val freedMb = LowRamMonitor.boostMemoryNow(activity)
                    val refreshed = LowRamMonitor.readSnapshot(activity)
                    statusLine.text = "${Build.MODEL} · ${refreshed.availableRamMb}/${refreshed.totalRamMb} MB Free · $net ($ip)"
                    Toast.makeText(activity, "Reclaimed ~$freedMb MB (${refreshed.availableRamMb} MB free)", Toast.LENGTH_SHORT).show()
                }
            )

            val sleepCycle = listOf(0, 15, 30, 60)
            val currentSleep = prefs.getSleepTimerRemainingMinutes().let { rem -> if (rem > 0) rem else 0 }
            val sleepCardTitle = if (currentSleep > 0) "Sleep Ambient Timer (${currentSleep}m left)" else "Sleep Ambient Timer (Off)"
            lateinit var sleepCard: LiquidGlassCardView
            sleepCard = TvGlassUi.makeActionRowCard(
                context = activity,
                title = sleepCardTitle,
                subtitle = "Tap to cycle: Off → 15m → 30m → 60m before Aerial Ambient",
                iconKind = TvIconKind.TIMER,
                selected = currentSleep > 0,
                tokens = tokens,
                lowRam = lowRam
            ) {
                val activeSetting = prefs.getSleepTimerMinutes()
                val nextIdx = (sleepCycle.indexOf(activeSetting) + 1) % sleepCycle.size
                val chosen = sleepCycle[nextIdx]
                prefs.setSleepTimerMinutes(chosen)

                // Update in place — never eject user back to Home when adjusting Control Center
                val updatedTitle = if (chosen > 0) "Sleep Ambient Timer (${chosen}m left)" else "Sleep Ambient Timer (Off)"
                sleepCard.findViewById<TextView>(android.R.id.text1)?.apply {
                    text = updatedTitle
                    setTextColor(if (chosen > 0) tokens.accentColor else tokens.primaryTextColor)
                }
                sleepCard.setBrandTintColor(if (chosen > 0) tokens.accentColor else null)
                sleepCard.setAlwaysHighlightGlass(chosen > 0)

                val refreshedMem = LowRamMonitor.readSnapshot(activity)
                val sleepNote = if (chosen > 0) " · Ambient in ${chosen}m" else ""
                statusLine.text = "${Build.MODEL} · ${refreshedMem.availableRamMb}/${refreshedMem.totalRamMb} MB Free · $net ($ip)$sleepNote"

                val msg = if (chosen == 0) "Sleep timer cleared" else "Aerial Ambient will start in $chosen min"
                Toast.makeText(activity, msg, Toast.LENGTH_SHORT).show()
                onPreferencesChanged()
            }
            container.addView(sleepCard)

            container.addView(
                TvGlassUi.makeToggleRow(
                    context = activity,
                    title = "Gliding Selection Halo",
                    subtitle = "Zero-RAM floating glass lens smoothly tracks focused tiles",
                    initialChecked = prefs.isFocusGlideEnabled(),
                    tokens = tokens,
                    lowRam = lowRam,
                    iconKind = TvIconKind.STAR
                ) { enabled ->
                    prefs.setFocusGlideEnabled(enabled)
                    onPreferencesChanged()
                }
            )

            // Launcher Sections
            val navItems = listOf(
                DrawerActionItem("Ambient Shader Mode", "Full-screen live shaders & editorial clock", TvIconKind.SCREENSAVER) {
                    close()
                    TvTransitions.startActivitySmooth(activity, Intent(activity, ScreensaverActivity::class.java))
                },
                DrawerActionItem("Shibma Theme Studio", "Themes, 8 Shaders, Optics, Overscan & Profiles", TvIconKind.STUDIO) {
                    close()
                    onWithPin { TvTransitions.startActivitySmooth(activity, Intent(activity, ThemeStudioActivity::class.java)) }
                },
                DrawerActionItem("Shibma Store", "Curated TV apps, repos & USB APK verifier", TvIconKind.STORE) {
                    close()
                    TvTransitions.startActivitySmooth(activity, Intent(activity, ShibmaStoreActivity::class.java))
                },
                DrawerActionItem("Check for Shibma Updates", "Query GitHub Releases & check release key", TvIconKind.UPDATE) {
                    close()
                    LauncherUpdateFlow.checkAndPrompt(activity, manual = true)
                },
                DrawerActionItem("Application Manager", "Versions, hide/restore, lock & uninstall", TvIconKind.APPS_GRID) {
                    close()
                    onWithPin { TvTransitions.startActivitySmooth(activity, Intent(activity, AppManagerActivity::class.java)) }
                },
                DrawerActionItem("Device Centre", "Hardware RAM, USB storage, IPv4 & telemetry", TvIconKind.DEVICE) {
                    close()
                    TvTransitions.startActivitySmooth(activity, Intent(activity, DeviceCentreActivity::class.java))
                },
                DrawerActionItem("Built-in File Manager", "Internal & USB storage browser", TvIconKind.FILE_MANAGER) {
                    close()
                    TvTransitions.startActivitySmooth(activity, Intent(activity, FileManagerActivity::class.java))
                },
                DrawerActionItem("Phone Companion (QR)", "Send APKs, wallpapers & backups from phone", TvIconKind.PHONE_QR) {
                    close()
                    TvTransitions.startActivitySmooth(activity, Intent(activity, PhoneCompanionActivity::class.java))
                },
                DrawerActionItem("Remote & Air Mouse", "Prism/Dot pointer, Universal / CARO UDP bridge", TvIconKind.REMOTE) {
                    close()
                    TvTransitions.startActivitySmooth(activity, Intent(activity, InputSettingsActivity::class.java))
                },
                DrawerActionItem("Display & System Settings", "Android Display resolution & system prefs", TvIconKind.DISPLAY) {
                    close()
                    runCatching { activity.startActivity(Intent(Settings.ACTION_DISPLAY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                },
                DrawerActionItem("Open Stock OEM Launcher", "Switch directly to box's original launcher", TvIconKind.STOCK_HOME) {
                    close()
                    StockLauncherGuard.launchOriginalLauncher(activity)
                },
                DrawerActionItem("Change Default Home App", "Restore stock OEM launcher as default Home", TvIconKind.STOCK_HOME) {
                    close()
                    StockLauncherGuard.openSystemHomeChooser(activity)
                }
            )
            navItems.forEach { item ->
                container.addView(
                    TvGlassUi.makeActionRowCard(
                        context = activity,
                        title = item.title,
                        subtitle = item.subtitle,
                        iconKind = item.icon,
                        tokens = tokens,
                        lowRam = lowRam,
                        onClick = item.onClick
                    )
                )
            }

            firstFocus
        }
    }
}
