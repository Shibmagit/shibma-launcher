package com.shibma.launcher.feature.remote

import android.content.Intent
import android.graphics.Typeface
import android.os.Bundle
import android.provider.Settings
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.shibma.launcher.core.design.LiquidGlassBackdropView
import com.shibma.launcher.core.design.ThemeEngine
import com.shibma.launcher.core.design.TvFocusGlideOverlay
import com.shibma.launcher.core.design.TvGlassUi
import com.shibma.launcher.core.design.TvHoverHitTester
import com.shibma.launcher.core.design.TvIconKind
import com.shibma.launcher.core.system.DeviceInfoProvider
import com.shibma.launcher.core.system.LowRamMonitor
import com.shibma.launcher.core.system.ShibmaPrefs

/**
 * Settings -> Remote & Input (Liquid Glass 10-foot UI):
 * - Custom Glass toggles & D-pad Left/Right sliders for Air Mouse & CARO UDP Bridge
 * - Pointer theme cards (Classic, Prism Glass, Glowing Dot, Custom)
 * - Connected controller inspector + interactive cursor test area
 */
class InputSettingsActivity : AppCompatActivity() {

    private lateinit var prefs: ShibmaPrefs
    private lateinit var rootFrame: FrameLayout
    private lateinit var focusOverlay: TvFocusGlideOverlay
    private lateinit var testCursorOverlay: AirMouseOverlayView
    private var hoveredView: View? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = ShibmaPrefs(this)

        val snap = LowRamMonitor.readSnapshot(this)
        val lowRam = prefs.resolveLowRamActive(snap.lowRamRecommended)
        val tokens = ThemeEngine.resolve(prefs.getThemeConfig(), lowRamMode = lowRam)
        val d = resources.displayMetrics.density
        fun dp(v: Int): Int = (v * d).toInt()

        rootFrame = FrameLayout(this)
        rootFrame.addView(LiquidGlassBackdropView(this).apply { applyTheme(tokens, lowRamMode = lowRam) })

        val scroll = ScrollView(this)
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(28), dp(22), dp(28), dp(28))
        }

        col.addView(TextView(this).apply {
            text = "Remote & Input Settings"
            textSize = 24f
            typeface = Typeface.create(tokens.fontTypeface, Typeface.BOLD)
            setTextColor(tokens.primaryTextColor)
        })
        col.addView(TextView(this).apply {
            text = "Air Mouse cursor customization, connected HID devices & Universal / CARO UDP bridge"
            textSize = 12.5f
            setTextColor(tokens.secondaryTextColor)
            setPadding(0, dp(3), 0, dp(14))
        })

        col.addView(
            TvGlassUi.makeToggleRow(
                context = this,
                title = "Enable Air Mouse Overlay Pointer",
                subtitle = "Shows virtual cursor when mouse or companion air-mouse moves",
                initialChecked = prefs.isAirMouseEnabled(),
                tokens = tokens,
                lowRam = lowRam,
                iconKind = TvIconKind.REMOTE
            ) { checked ->
                prefs.setAirMouseEnabled(checked)
                refreshPointerPreview()
            }
        )

        val ip = DeviceInfoProvider.readLocalIpv4Address()
        col.addView(
            TvGlassUi.makeToggleRow(
                context = this,
                title = "Phone Remote UDP Bridge (Port ${prefs.getCaroBridgePort()})",
                subtitle = "Universal / CARO local receiver at $ip:${prefs.getCaroBridgePort()} (works inside any app with Accessibility ON)",
                initialChecked = prefs.isCaroBridgeEnabled(),
                tokens = tokens,
                lowRam = lowRam,
                iconKind = TvIconKind.WIFI
            ) { checked ->
                prefs.setCaroBridgeEnabled(checked)
                ShibmaAirMouseAccessibilityService.instance?.syncConfig()
                Toast.makeText(
                    this,
                    if (checked) "Remote UDP Bridge enabled on $ip:${prefs.getCaroBridgePort()}" else "Remote UDP Bridge paused",
                    Toast.LENGTH_SHORT
                ).show()
            }
        )

        val styleRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                topMargin = dp(4)
                bottomMargin = dp(10)
            }
        }
        val styleButtons = ArrayList<Pair<PointerTheme, com.shibma.launcher.core.design.LiquidGlassCardView>>()
        PointerTheme.entries.forEach { st ->
            lateinit var pill: com.shibma.launcher.core.design.LiquidGlassCardView
            pill = TvGlassUi.makeIconPill(this, st.displayName, TvIconKind.REMOTE, tokens, lowRam, highlighted = prefs.getPointerStyle() == st.name) {
                prefs.setPointerStyle(st.name)
                styleButtons.forEach { (theme, btn) ->
                    val on = theme == st
                    btn.setBrandTintColor(if (on) tokens.accentColor else null)
                    btn.setAlwaysHighlightGlass(on)
                }
                refreshPointerPreview()
            }
            styleButtons.add(st to pill)
            styleRow.addView(pill)
        }
        col.addView(styleRow)

        col.addView(
            TvGlassUi.makeSliderRow(this, "Cursor Size", 14, 44, prefs.getPointerSizeDp().toInt(), 2, " dp", tokens, lowRam) {
                prefs.setPointerSizeDp(it.toFloat())
                refreshPointerPreview()
            }
        )
        col.addView(
            TvGlassUi.makeSliderRow(this, "Cursor Speed", 40, 280, (prefs.getPointerSpeed() * 100).toInt(), 15, "%", tokens, lowRam) {
                prefs.setPointerSpeed(it / 100f)
                refreshPointerPreview()
            }
        )
        col.addView(
            TvGlassUi.makeSliderRow(this, "Auto-Hide Idle Timeout", 0, 20, prefs.getPointerAutoHideSec(), 1, " s", tokens, lowRam) {
                prefs.setPointerAutoHideSec(it)
                refreshPointerPreview()
            }
        )

        val connected = DeviceInfoProvider.readConnectedInputDevices(this)
        val a11yRunning = ShibmaAirMouseAccessibilityService.instance != null
        col.addView(
            TvGlassUi.makeActionRowCard(
                context = this,
                title = "Cross-App Global Air Mouse (Accessibility): ${if (a11yRunning) "ACTIVE" else "Tap to Enable"}",
                subtitle = "Required to use Phone Air Mouse inside other apps · Inputs: ${connected.joinToString(", ").ifBlank { "TV Remote" }}",
                iconKind = TvIconKind.CHECK,
                selected = a11yRunning,
                tokens = tokens,
                lowRam = lowRam
            ) {
                runCatching { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            }
        )

        col.addView(
            TvGlassUi.makeActionRowCard(
                context = this,
                title = "Interactive Air Mouse Test Pad",
                subtitle = "Move connected mouse or press OK to nudge virtual cursor across screen",
                iconKind = TvIconKind.REMOTE,
                selected = false,
                tokens = tokens,
                lowRam = lowRam
            ) {
                testCursorOverlay.applyInputPacket(CaroInputPacket(dx = 34f, dy = 18f))
            }
        )

        col.addView(
            TvGlassUi.makeActionRowCard(
                context = this,
                title = "Reset Remote & Air Mouse Settings",
                subtitle = "Restores Prism cursor, 24 dp size, 120% speed, 5 s hide & port 5566",
                iconKind = TvIconKind.UPDATE,
                selected = false,
                tokens = tokens.copy(accentColor = 0xFFF43F5E.toInt()),
                lowRam = lowRam
            ) {
                prefs.resetInputSettings()
                ShibmaAirMouseAccessibilityService.instance?.syncConfig()
                Toast.makeText(this, "Remote & Air Mouse defaults restored", Toast.LENGTH_SHORT).show()
                recreate()
            }
        )

        scroll.addView(col)
        rootFrame.addView(scroll)
        focusOverlay = TvGlassUi.attachFocusOverlay(rootFrame, tokens, prefs.isFocusGlideEnabled())

        testCursorOverlay = AirMouseOverlayView(this)
        refreshPointerPreview()
        rootFrame.addView(testCursorOverlay)

        setContentView(rootFrame)
    }

    override fun dispatchGenericMotionEvent(ev: MotionEvent): Boolean {
        if (::testCursorOverlay.isInitialized) testCursorOverlay.onGenericPointerMove(ev)
        if (::focusOverlay.isInitialized && (ev.actionMasked == MotionEvent.ACTION_HOVER_MOVE || ev.actionMasked == MotionEvent.ACTION_HOVER_ENTER)) {
            hoveredView = TvHoverHitTester.updateHoverAtWindowPos(rootFrame, ev.x, ev.y, focusOverlay, hoveredView)
        } else if (::focusOverlay.isInitialized && ev.actionMasked == MotionEvent.ACTION_HOVER_EXIT) {
            TvHoverHitTester.clearHover(focusOverlay, hoveredView)
            hoveredView = null
        }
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
        ShibmaAirMouseAccessibilityService.instance?.syncConfig()
    }
}
