package com.shibma.launcher.feature.remote

import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.view.MotionEvent
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.shibma.launcher.core.design.LiquidGlassBackdropView
import com.shibma.launcher.core.design.LiquidGlassCardView
import com.shibma.launcher.core.design.ThemeEngine
import com.shibma.launcher.core.system.DeviceInfoProvider
import com.shibma.launcher.core.system.LowRamMonitor
import com.shibma.launcher.core.system.ShibmaPrefs

/**
 * Settings -> Remote & Input:
 * - D-pad / Air Mouse / CARO TV Remote UDP bridge configuration
 * - Pointer theme, size, speed & auto-hide tuning
 * - Connected HID/USB device inspector & live cursor test canvas
 */
class InputSettingsActivity : AppCompatActivity() {

    private lateinit var prefs: ShibmaPrefs
    private lateinit var testCursorOverlay: AirMouseOverlayView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = ShibmaPrefs(this)

        val snap = LowRamMonitor.readSnapshot(this)
        val lowRam = prefs.resolveLowRamActive(snap.lowRamRecommended)
        val tokens = ThemeEngine.resolve(prefs.getThemeConfig(), lowRamMode = lowRam)
        val d = resources.displayMetrics.density
        fun dp(v: Int): Int = (v * d).toInt()

        val rootFrame = FrameLayout(this)
        val backdrop = LiquidGlassBackdropView(this).apply { applyTheme(tokens, lowRamMode = lowRam) }
        rootFrame.addView(backdrop)

        val scroll = ScrollView(this)
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(28), dp(22), dp(28), dp(28))
        }

        col.addView(TextView(this).apply {
            text = "Remote & Input Settings"
            textSize = 22f
            typeface = tokens.fontTypeface
            setTextColor(tokens.primaryTextColor)
        })
        col.addView(TextView(this).apply {
            text = "Air Mouse customization, connected controllers & CARO TV Remote local bridge"
            textSize = 13f
            setTextColor(tokens.secondaryTextColor)
            setPadding(0, dp(4), 0, dp(14))
        })

        // Pointer enable + CARO Bridge card
        val toggleCard = makeCard(tokens, lowRam, dp(12))
        val toggleCol = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }

        val enableSwitch = Switch(this).apply {
            text = "Enable Air Mouse Overlay Pointer"
            setTextColor(tokens.primaryTextColor)
            isChecked = prefs.isAirMouseEnabled()
            setOnCheckedChangeListener { _, checked ->
                prefs.setAirMouseEnabled(checked)
                refreshPointerPreview()
            }
        }
        toggleCol.addView(enableSwitch)

        val bridgeSwitch = Switch(this).apply {
            text = "CARO TV Remote UDP Bridge (Port ${prefs.getCaroBridgePort()})"
            setTextColor(tokens.primaryTextColor)
            isChecked = prefs.isCaroBridgeEnabled()
            setOnCheckedChangeListener { _, checked ->
                prefs.setCaroBridgeEnabled(checked)
                val ip = DeviceInfoProvider.readLocalIpv4Address()
                Toast.makeText(
                    context,
                    if (checked) "Bridge active on $ip:${prefs.getCaroBridgePort()}" else "Bridge paused",
                    Toast.LENGTH_SHORT
                ).show()
            }
        }
        toggleCol.addView(bridgeSwitch)

        val pointerStyles = PointerTheme.entries
        val styleRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, dp(10), 0, dp(4))
        }
        pointerStyles.forEach { style ->
            val btn = LiquidGlassCardView(this).apply {
                isFocusable = true
                isClickable = true
                setCornerRadiusDp(10f)
                applyTheme(tokens, lowRam)
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                    marginEnd = dp(6)
                }
                setPadding(dp(10), dp(10), dp(10), dp(10))
                setOnClickListener {
                    prefs.setPointerStyle(style.name)
                    refreshPointerPreview()
                    Toast.makeText(context, "Pointer: ${style.displayName}", Toast.LENGTH_SHORT).show()
                }
                addView(TextView(context).apply {
                    text = style.displayName
                    textSize = 12f
                    setTextColor(tokens.accentColor)
                })
            }
            styleRow.addView(btn)
        }
        toggleCol.addView(styleRow)
        toggleCard.addView(toggleCol)
        col.addView(toggleCard)

        // Speed / Size / Auto-Hide sliders
        val sliderCard = makeCard(tokens, lowRam, dp(12))
        val sliderCol = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        sliderCol.addView(makeSliderRow("Cursor Size", 14, 44, prefs.getPointerSizeDp().toInt(), tokens) {
            prefs.setPointerSizeDp(it.toFloat())
            refreshPointerPreview()
        })
        sliderCol.addView(makeSliderRow("Cursor Speed (%)", 40, 280, (prefs.getPointerSpeed() * 100).toInt(), tokens) {
            prefs.setPointerSpeed(it / 100f)
            refreshPointerPreview()
        })
        sliderCol.addView(makeSliderRow("Auto-Hide Delay (sec)", 0, 20, prefs.getPointerAutoHideSec(), tokens) {
            prefs.setPointerAutoHideSec(it)
            refreshPointerPreview()
        })
        sliderCard.addView(sliderCol)
        col.addView(sliderCard)

        // Connected Input Devices + Accessibility Bridge Status
        val devCard = makeCard(tokens, lowRam, dp(12))
        val devCol = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val connected = DeviceInfoProvider.readConnectedInputDevices(this)
        val a11yRunning = ShibmaAirMouseAccessibilityService.instance != null
        devCol.addView(TextView(this).apply {
            text = "Connected Input Devices:\n" +
                connected.joinToString("\n") { " • $it" }.ifBlank { " • Standard TV Remote / Virtual Input" } +
                "\n\nSystem-Wide Accessibility Cursor: ${if (a11yRunning) "ACTIVE" else "Optional (Tap below to enable)"}"
            textSize = 13f
            setTextColor(tokens.primaryTextColor)
        })
        val a11yBtn = LiquidGlassCardView(this).apply {
            isFocusable = true
            isClickable = true
            setCornerRadiusDp(12f)
            applyTheme(tokens, lowRam)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(10) }
            setPadding(dp(14), dp(10), dp(14), dp(10))
            setOnClickListener {
                runCatching {
                    startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                }
            }
            addView(TextView(context).apply {
                text = "Open Android Accessibility Settings (Optional System-Wide Clicks)"
                textSize = 12.5f
                setTextColor(tokens.accentColor)
            })
        }
        devCol.addView(a11yBtn)
        devCard.addView(devCol)
        col.addView(devCard)

        // Interactive Test Area
        val testCard = makeCard(tokens, lowRam, 0).apply {
            isFocusable = true
            minimumHeight = dp(140)
            setOnClickListener {
                testCursorOverlay.applyInputPacket(CaroInputPacket(dx = 28f, dy = 14f))
                Toast.makeText(context, "Simulated Air Mouse nudge!", Toast.LENGTH_SHORT).show()
            }
            addView(TextView(context).apply {
                text = "Interactive Input Test Area — Move mouse/air-mouse here, or press OK/Click to preview pointer"
                textSize = 13f
                setTextColor(tokens.secondaryTextColor)
            })
        }
        col.addView(testCard)

        scroll.addView(col)
        rootFrame.addView(scroll)

        testCursorOverlay = AirMouseOverlayView(this)
        refreshPointerPreview()
        rootFrame.addView(testCursorOverlay)

        setContentView(rootFrame)
    }

    override fun dispatchGenericMotionEvent(ev: MotionEvent): Boolean {
        if (::testCursorOverlay.isInitialized) testCursorOverlay.onGenericPointerMove(ev)
        return super.dispatchGenericMotionEvent(ev)
    }

    private fun refreshPointerPreview() {
        val style = runCatching { PointerTheme.valueOf(prefs.getPointerStyle()) }.getOrDefault(PointerTheme.PRISM)
        testCursorOverlay.updateConfig(
            PointerConfig(
                enabled = prefs.isAirMouseEnabled(),
                theme = style,
                sizeDp = prefs.getPointerSizeDp(),
                speedScale = prefs.getPointerSpeed(),
                autoHideDelayMs = prefs.getPointerAutoHideSec() * 1000L,
                customColor = ThemeEngine.resolve(prefs.getThemeConfig()).accentColor
            )
        )
    }

    private fun makeCard(tokens: com.shibma.launcher.core.design.ThemeTokens, lowRam: Boolean, bottomPx: Int): LiquidGlassCardView {
        val d = resources.displayMetrics.density
        return LiquidGlassCardView(this).apply {
            setCornerRadiusDp(16f)
            applyTheme(tokens, lowRam)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = bottomPx }
            setPadding((16 * d).toInt(), (14 * d).toInt(), (16 * d).toInt(), (14 * d).toInt())
        }
    }

    private fun makeSliderRow(
        label: String,
        min: Int,
        max: Int,
        current: Int,
        tokens: com.shibma.launcher.core.design.ThemeTokens,
        onChange: (Int) -> Unit
    ): View {
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val tv = TextView(this).apply {
            text = "$label: $current"
            textSize = 12.5f
            setTextColor(tokens.primaryTextColor)
        }
        val sb = SeekBar(this).apply {
            this.max = max - min
            progress = (current - min).coerceIn(0, max - min)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(seekBar: SeekBar?, p: Int, fromUser: Boolean) {
                    val valInt = min + p
                    tv.text = "$label: $valInt"
                    if (fromUser) onChange(valInt)
                }
                override fun onStartTrackingTouch(seekBar: SeekBar?) = Unit
                override fun onStopTrackingTouch(seekBar: SeekBar?) = Unit
            })
        }
        box.addView(tv)
        box.addView(sb)
        return box
    }
}
