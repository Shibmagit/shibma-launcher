package com.shibma.launcher.feature.studio

import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import com.shibma.launcher.core.design.AccentSwatches
import com.shibma.launcher.core.design.FontChoice
import com.shibma.launcher.core.design.GlassConfig
import com.shibma.launcher.core.design.GlassProfileMode
import com.shibma.launcher.core.design.GlassSideDrawerHost
import com.shibma.launcher.core.design.IconShapePreset
import com.shibma.launcher.core.design.LiquidGlassBackdropView
import com.shibma.launcher.core.design.LiquidGlassCardView
import com.shibma.launcher.core.design.ShaderBackdropView
import com.shibma.launcher.core.design.ShaderColorHarmony
import com.shibma.launcher.core.design.ShaderConfig
import com.shibma.launcher.core.design.ShaderQuality
import com.shibma.launcher.core.design.ShaderTheme
import com.shibma.launcher.core.design.ThemeConfig
import com.shibma.launcher.core.design.ThemeEngine
import com.shibma.launcher.core.design.ThemePreset
import com.shibma.launcher.core.design.ThemeTokens
import com.shibma.launcher.core.design.TvFocusGlideOverlay
import com.shibma.launcher.core.design.TvGlassUi
import com.shibma.launcher.core.design.TvHoverHitTester
import com.shibma.launcher.core.design.TvIconKind
import com.shibma.launcher.core.design.TvTransitions
import com.shibma.launcher.core.design.TvVectorDrawable
import com.shibma.launcher.core.design.WallpaperDecoder
import com.shibma.launcher.core.design.WallpaperStyle
import com.shibma.launcher.core.system.AppDiscoveryRepository
import com.shibma.launcher.core.system.BackupRestoreManager
import com.shibma.launcher.core.system.HomeLayoutMode
import com.shibma.launcher.core.system.IconSizeMode
import com.shibma.launcher.core.system.LowRamMonitor
import com.shibma.launcher.core.system.LowRamPreference
import com.shibma.launcher.core.system.ShibmaPrefs
import com.shibma.launcher.core.system.WeatherRepository
import com.shibma.launcher.feature.remote.InputSettingsActivity

/**
 * Shibma Theme Studio — Flagship Two-Pane Smart TV Customization Hub:
 * - Left Rail: Appearance, Liquid Glass, Home Screen, Navigation, Performance & Backup
 * - Right Pane: Live 16:9 Glass Card Preview + D-pad-first toggles & left/right glass sliders
 * - Zero stock OS Switch/SeekBar/AlertDialog widgets
 */
class ThemeStudioActivity : AppCompatActivity() {

    private enum class StudioSection(val title: String, val icon: TvIconKind) {
        APPEARANCE("Appearance", TvIconKind.STUDIO),
        SHADERS("Live Shaders", TvIconKind.SHADER),
        LIQUID_GLASS("Liquid Glass", TvIconKind.DISPLAY),
        HOME_SCREEN("Home Screen", TvIconKind.APPS_GRID),
        UNIVERSAL_TV("Universal TV", TvIconKind.INPUTS),
        NAVIGATION("Navigation & Remote", TvIconKind.REMOTE),
        PERFORMANCE("Performance & Backup", TvIconKind.DEVICE)
    }

    private lateinit var prefs: ShibmaPrefs
    private lateinit var themeConfig: ThemeConfig
    private var lowRam = false
    private lateinit var tokens: ThemeTokens
    private var wallpaperDominantColor: Int? = null
    private var activeSection = StudioSection.APPEARANCE

    private lateinit var rootFrame: FrameLayout
    private lateinit var splitContent: LinearLayout
    private lateinit var backdrop: LiquidGlassBackdropView
    private lateinit var shaderBackdrop: ShaderBackdropView
    private lateinit var leftNavCol: LinearLayout
    private lateinit var previewCard: LiquidGlassCardView
    private lateinit var previewIcon: ImageView
    private lateinit var previewTitle: TextView
    private lateinit var previewSub: TextView
    private lateinit var rightScroll: ScrollView
    private lateinit var sectionContainer: LinearLayout
    private lateinit var drawerHost: GlassSideDrawerHost
    private lateinit var focusOverlay: TvFocusGlideOverlay
    private var hoveredView: View? = null

    private val pickWallpaperLauncher = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri ?: return@registerForActivityResult
        runCatching {
            contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        updateThemeConfig {
            it.copy(
                wallpaperStyle = WallpaperStyle.CUSTOM_IMAGE,
                customWallpaperUri = uri.toString()
            )
        }
        rebuildAll()
    }

    private var pendingBackupMode = "BACKUP_FULL"
    private val exportJsonLauncher = registerForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        uri ?: return@registerForActivityResult
        val json = if (pendingBackupMode == "THEME_ONLY") themeConfig.toJson()
        else BackupRestoreManager.exportBackupJson(prefs)
        runCatching {
            contentResolver.openOutputStream(uri)?.bufferedWriter()?.use { it.write(json) }
            Toast.makeText(this, "Exported successfully!", Toast.LENGTH_SHORT).show()
        }.onFailure {
            Toast.makeText(this, "Export failed: ${it.message}", Toast.LENGTH_SHORT).show()
        }
    }

    private val importJsonLauncher = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri ?: return@registerForActivityResult
        runCatching {
            val raw = contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() } ?: return@runCatching
            if (pendingBackupMode == "THEME_ONLY") {
                themeConfig = ThemeConfig.fromJson(raw)
                prefs.saveThemeConfig(themeConfig)
            } else {
                BackupRestoreManager.importBackupJson(prefs, raw)
                themeConfig = prefs.getThemeConfig()
            }
            applyThemeLive()
            rebuildAll()
            Toast.makeText(this, "Imported successfully!", Toast.LENGTH_SHORT).show()
        }.onFailure {
            Toast.makeText(this, "Invalid JSON file", Toast.LENGTH_SHORT).show()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = ShibmaPrefs(this)
        themeConfig = prefs.getThemeConfig()

        val d = resources.displayMetrics.density
        fun dp(v: Int): Int = (v * d).toInt()

        rootFrame = FrameLayout(this)
        backdrop = LiquidGlassBackdropView(this)
        rootFrame.addView(backdrop)
        shaderBackdrop = ShaderBackdropView(this).apply {
            onShaderUnavailable = {
                backdrop.visibility = View.VISIBLE
            }
        }
        rootFrame.addView(shaderBackdrop)

        splitContent = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(dp(26), dp(22), dp(26), dp(20))
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        }

        // Left Category Rail + Live Card Preview
        val leftPane = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(dp(260), ViewGroup.LayoutParams.MATCH_PARENT).apply {
                marginEnd = dp(20)
            }
        }
        leftPane.addView(TextView(this).apply {
            text = "Shibma Theme Studio"
            textSize = 20f
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            setTextColor(Color.WHITE)
            setPadding(dp(4), 0, 0, dp(2))
        })
        leftPane.addView(TextView(this).apply {
            text = "Customize themes, optics & layout"
            textSize = 11.5f
            setTextColor(0xFF94A3B8.toInt())
            setPadding(dp(4), 0, 0, dp(12))
        })

        // Live 16:9 Liquid Glass Tile Preview
        previewCard = LiquidGlassCardView(this).apply {
            isFocusable = true
            setAlwaysHighlightGlass(true)
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(128)).apply {
                bottomMargin = dp(12)
            }
            setPadding(dp(16), dp(14), dp(16), dp(14))
        }
        val prevCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        }
        val prevTop = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        previewIcon = ImageView(this).apply {
            layoutParams = LinearLayout.LayoutParams(dp(26), dp(26)).apply { marginEnd = dp(10) }
        }
        previewTitle = TextView(this).apply { textSize = 15.5f }
        prevTop.addView(previewIcon)
        prevTop.addView(previewTitle)
        previewSub = TextView(this).apply {
            textSize = 11.5f
            setPadding(0, dp(6), 0, 0)
        }
        prevCol.addView(prevTop)
        prevCol.addView(previewSub)
        previewCard.addView(prevCol)
        leftPane.addView(previewCard)

        val navScroll = ScrollView(this).apply {
            isVerticalScrollBarEnabled = false
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f)
        }
        leftNavCol = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        navScroll.addView(leftNavCol)
        leftPane.addView(navScroll)
        splitContent.addView(leftPane)

        // Right Pane: Scrollable Controls
        rightScroll = ScrollView(this).apply {
            isVerticalScrollBarEnabled = false
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f)
        }
        sectionContainer = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        rightScroll.addView(sectionContainer)
        splitContent.addView(rightScroll)

        rootFrame.addView(splitContent)
        applyThemeLive()
        drawerHost = GlassSideDrawerHost(rootFrame, splitContent)
        focusOverlay = TvGlassUi.attachFocusOverlay(rootFrame, tokens, prefs.isFocusGlideEnabled())
        previewCard.setBackdropSource(backdrop)
        setContentView(rootFrame)

        rebuildAll()
        leftNavCol.post { leftNavCol.getChildAt(0)?.requestFocus() }
    }

    override fun onResume() {
        super.onResume()
        if (::shaderBackdrop.isInitialized) shaderBackdrop.onResume()
    }

    override fun onPause() {
        if (::shaderBackdrop.isInitialized) shaderBackdrop.onPause()
        super.onPause()
    }

    override fun dispatchGenericMotionEvent(ev: android.view.MotionEvent): Boolean {
        if (ev.actionMasked == android.view.MotionEvent.ACTION_HOVER_MOVE || ev.actionMasked == android.view.MotionEvent.ACTION_HOVER_ENTER) {
            val targetRoot = (drawerHost.getActiveOverlay() as? ViewGroup) ?: rootFrame
            hoveredView = TvHoverHitTester.updateHoverAtWindowPos(targetRoot, ev.x, ev.y, focusOverlay, hoveredView)
        } else if (ev.actionMasked == android.view.MotionEvent.ACTION_HOVER_EXIT) {
            TvHoverHitTester.clearHover(focusOverlay, hoveredView)
            hoveredView = null
        }
        return super.dispatchGenericMotionEvent(ev)
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (event.action == KeyEvent.ACTION_UP && event.keyCode == KeyEvent.KEYCODE_BACK) {
            if (drawerHost.isOpen()) {
                drawerHost.dismiss()
                return true
            }
            if (sectionContainer.hasFocus()) {
                val navIdx = activeSection.ordinal
                val navBtn = leftNavCol.getChildAt(navIdx)
                if (navBtn?.requestFocus() == true || leftNavCol.requestFocus()) {
                    return true
                }
            }
        }
        return super.dispatchKeyEvent(event)
    }

    private fun updateThemeConfig(transform: (ThemeConfig) -> ThemeConfig) {
        themeConfig = transform(themeConfig)
        prefs.saveThemeConfig(themeConfig)
        applyThemeLive()
    }

    private fun applyThemeLive() {
        val snap = LowRamMonitor.readSnapshot(this)
        lowRam = prefs.resolveLowRamActive(snap.lowRamRecommended)

        val decodedWp = WallpaperDecoder.decodeForTheme(this, themeConfig, 960, 540)
        wallpaperDominantColor = decodedWp?.let { WallpaperDecoder.extractDominantColor(it) }
        tokens = ThemeEngine.resolve(themeConfig, wallpaperDominantColor = wallpaperDominantColor, lowRamMode = lowRam)

        backdrop.applyTheme(tokens, wallpaper = decodedWp, lowRamMode = lowRam)
        val policy = LowRamMonitor.policyForTier(snap.hardwareTier)
        if (::shaderBackdrop.isInitialized) {
            shaderBackdrop.applyConfig(
                config = themeConfig.shader,
                tierDefaultScale = policy.shaderScale,
                tierDefaultFps = policy.shaderFpsCap,
                primaryAccent = tokens.accentColor,
                secondaryAccent = tokens.secondaryAccentColor,
                isDark = tokens.isDark,
                dimAlpha = tokens.backgroundDimAlpha,
                reduceMotion = themeConfig.reduceMotion
            )
            backdrop.visibility = if (themeConfig.shader.theme != ShaderTheme.OFF && !themeConfig.reduceMotion) View.GONE else View.VISIBLE
        }
        if (::focusOverlay.isInitialized) {
            focusOverlay.applyTheme(tokens, enableGlide = prefs.isFocusGlideEnabled())
        }
        previewCard.applyTheme(tokens, lowRamMode = lowRam)
        previewCard.setBrandTintColor(tokens.accentColor)
        previewIcon.setImageDrawable(TvVectorDrawable(TvIconKind.LIVE_TV, tokens.accentColor))
        previewTitle.text = tokens.preset.displayName
        previewTitle.typeface = Typeface.create(tokens.fontTypeface, Typeface.BOLD)
        previewTitle.setTextColor(tokens.primaryTextColor)
        previewSub.text =
            "${tokens.glass.profile.name} · Refraction ${(tokens.glass.refractionIntensity * 100).toInt()}% · Dispersion ${(tokens.glass.chromaticDispersion * 100).toInt()}%"
        previewSub.setTextColor(tokens.secondaryTextColor)
    }

    private fun rebuildAll(restoreFocusTag: String? = null) {
        val currentTag = restoreFocusTag ?: (currentFocus?.tag as? String)
        val prevScrollY = if (::rightScroll.isInitialized) rightScroll.scrollY else 0
        val wasInSection = ::sectionContainer.isInitialized && sectionContainer.hasFocus()
        val fallbackIndexPath = if (wasInSection && currentTag == null) captureSectionFocusPath() else null

        rebuildNavRail()
        rebuildActiveSection(currentTag, prevScrollY, fallbackIndexPath, keepInSection = wasInSection || restoreFocusTag != null)
    }

    private fun rebuildNavRail() {
        leftNavCol.removeAllViews()
        StudioSection.entries.forEach { sec ->
            leftNavCol.addView(
                TvGlassUi.makeActionRowCard(
                    context = this,
                    title = sec.title,
                    iconKind = sec.icon,
                    selected = sec == activeSection,
                    tokens = tokens,
                    lowRam = lowRam
                ) {
                    activeSection = sec
                    rebuildAll(restoreFocusTag = "nav:${sec.name}")
                }.apply { tag = "nav:${sec.name}" }
            )
        }
    }

    private fun rebuildActiveSection(
        restoreFocusTag: String? = null,
        restoreScrollY: Int = -1,
        fallbackIndexPath: Pair<Int, Int>? = null,
        keepInSection: Boolean = sectionContainer.hasFocus()
    ) {
        val tagToRestore = restoreFocusTag ?: (currentFocus?.tag as? String)
        val scrollY = if (restoreScrollY >= 0) restoreScrollY else if (::rightScroll.isInitialized) rightScroll.scrollY else 0
        val fallbackPath = fallbackIndexPath ?: if (tagToRestore == null && keepInSection) captureSectionFocusPath() else null

        sectionContainer.removeAllViews()
        when (activeSection) {
            StudioSection.APPEARANCE -> buildAppearanceSection()
            StudioSection.SHADERS -> buildShadersSection()
            StudioSection.LIQUID_GLASS -> buildLiquidGlassSection()
            StudioSection.HOME_SCREEN -> buildHomeScreenSection()
            StudioSection.UNIVERSAL_TV -> buildUniversalTvSection()
            StudioSection.NAVIGATION -> buildNavigationSection()
            StudioSection.PERFORMANCE -> buildPerformanceBackupSection()
        }

        if (::rightScroll.isInitialized) {
            rightScroll.post {
                rightScroll.scrollTo(0, scrollY)
                val targetView = tagToRestore?.let { t -> rootFrame.findViewWithTag<View>(t) }
                    ?: fallbackPath?.let { (ci, subIdx) ->
                        val child = sectionContainer.getChildAt(ci)
                        if (subIdx >= 0 && child is ViewGroup) child.getChildAt(subIdx) else child
                    }
                if (targetView != null && targetView.isFocusable) {
                    targetView.requestFocus()
                }
                if (::focusOverlay.isInitialized) focusOverlay.syncNow()
            }
        }
    }

    private fun captureSectionFocusPath(): Pair<Int, Int>? {
        val focused = currentFocus ?: return null
        for (i in 0 until sectionContainer.childCount) {
            val child = sectionContainer.getChildAt(i)
            if (child === focused) return i to -1
            if (child is ViewGroup) {
                for (j in 0 until child.childCount) {
                    if (child.getChildAt(j) === focused) return i to j
                }
            }
        }
        return null
    }

    private fun buildAppearanceSection() {
        addHeading("Optional Glass OS Mode")
        sectionContainer.addView(
            TvGlassUi.makeToggleRow(
                context = this,
                title = "Glass OS Mode (Optional Layout + Theme)",
                subtitle = "Enables left vertical icon rail, top-right status pill, Now Playing dock & full-screen bento Control Center",
                initialChecked = prefs.isGlassOsModeEnabled(),
                tokens = tokens,
                lowRam = lowRam,
                iconKind = TvIconKind.CONTROL_CENTER
            ) { enabled ->
                prefs.setGlassOsModeEnabled(enabled)
                updateThemeConfig { cur ->
                    if (enabled) {
                        val nextWp = if (cur.wallpaperStyle.isStockPhoto || cur.wallpaperStyle == WallpaperStyle.CUSTOM_IMAGE) {
                            cur.wallpaperStyle
                        } else {
                            WallpaperStyle.PHOTO_ALPINE_LAKE
                        }
                        cur.copy(
                            preset = ThemePreset.FROST_GLASS_OS,
                            wallpaperStyle = nextWp,
                            backgroundDimAlpha = cur.backgroundDimAlpha.coerceAtMost(0.28f),
                            shader = cur.shader.copy(theme = ShaderTheme.OFF)
                        )
                    } else if (cur.preset == ThemePreset.FROST_GLASS_OS) {
                        cur.copy(preset = ThemePreset.SHIBMA_LIQUID_GLASS)
                    } else {
                        cur
                    }
                }
                rebuildAll()
            }
        )

        addHeading("Built-in Theme Presets")
        ThemePreset.entries.forEach { preset ->
            sectionContainer.addView(
                TvGlassUi.makeActionRowCard(
                    context = this,
                    title = preset.displayName,
                    subtitle = preset.subtitle,
                    iconKind = if (preset == ThemePreset.FROST_GLASS_OS) TvIconKind.CONTROL_CENTER else TvIconKind.STUDIO,
                    selected = themeConfig.preset == preset,
                    tokens = tokens,
                    lowRam = lowRam
                ) {
                    val isGlassOs = preset == ThemePreset.FROST_GLASS_OS
                    prefs.setGlassOsModeEnabled(isGlassOs)
                    updateThemeConfig { cur ->
                        if (isGlassOs && !cur.wallpaperStyle.isStockPhoto && cur.wallpaperStyle != WallpaperStyle.CUSTOM_IMAGE) {
                            cur.copy(
                                preset = preset,
                                wallpaperStyle = WallpaperStyle.PHOTO_ALPINE_LAKE,
                                backgroundDimAlpha = cur.backgroundDimAlpha.coerceAtMost(0.28f),
                                shader = cur.shader.copy(theme = ShaderTheme.OFF)
                            )
                        } else {
                            cur.copy(preset = preset)
                        }
                    }
                    rebuildAll()
                }
            )
        }

        sectionContainer.addView(
            TvGlassUi.makeToggleRow(
                context = this,
                title = "Dark Mode Appearance",
                subtitle = "Disable for crisp high-brightness Daylight Glass",
                initialChecked = themeConfig.isDark,
                tokens = tokens,
                lowRam = lowRam,
                iconKind = TvIconKind.DISPLAY
            ) { dark ->
                updateThemeConfig { it.copy(isDark = dark) }
                rebuildAll()
            }
        )

        addHeading("Accent Colour")
        val swatchRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        AccentSwatches.ALL.take(4).forEach { (name, argb) ->
            swatchRow.addView(TvGlassUi.makeIconPill(this, name, null, tokens, lowRam, highlighted = themeConfig.customAccentColor == argb) {
                updateThemeConfig { it.copy(customAccentColor = argb) }
                rebuildAll()
            })
        }
        swatchRow.addView(TvGlassUi.makeIconPill(this, "Custom Hex", TvIconKind.STUDIO, tokens, lowRam) {
            showCustomHexDialog()
        })
        swatchRow.addView(TvGlassUi.makeIconPill(this, "Default", TvIconKind.UPDATE, tokens, lowRam) {
            prefs.resetAccentColor()
            themeConfig = prefs.getThemeConfig()
            applyThemeLive()
            rebuildAll()
            Toast.makeText(this, "Accent colour reset to preset default", Toast.LENGTH_SHORT).show()
        })
        sectionContainer.addView(swatchRow)

        addHeading("Icon Shape & Typography")
        val shapeRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        IconShapePreset.entries.forEach { shape ->
            shapeRow.addView(TvGlassUi.makeIconPill(this, shape.displayName, null, tokens, lowRam, highlighted = themeConfig.iconShape == shape) {
                updateThemeConfig { it.copy(iconShape = shape) }
                rebuildAll()
            })
        }
        sectionContainer.addView(shapeRow)

        val fontRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        FontChoice.entries.forEach { fc ->
            fontRow.addView(TvGlassUi.makeIconPill(this, fc.displayName, null, tokens, lowRam, highlighted = themeConfig.fontChoice == fc) {
                updateThemeConfig { it.copy(fontChoice = fc) }
                rebuildAll()
            })
        }
        sectionContainer.addView(fontRow)

        val gap = (8 * resources.displayMetrics.density).toInt()

        addHeading("Stock Nature Wallpapers (Copyright-Free)")
        val stockNatureScroll = HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = gap }
        }
        val stockNatureRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        WallpaperStyle.entries.filter { it.isStockNaturePhoto }.forEach { wp ->
            stockNatureRow.addView(TvGlassUi.makeIconPill(this, wp.displayName, TvIconKind.SCREENSAVER, tokens, lowRam, highlighted = themeConfig.wallpaperStyle == wp && themeConfig.shader.theme == ShaderTheme.OFF) {
                updateThemeConfig { it.copy(wallpaperStyle = wp, shader = it.shader.copy(theme = ShaderTheme.OFF)) }
                rebuildAll(restoreFocusTag = "wp:${wp.name}")
            }.apply { tag = "wp:${wp.name}" })
        }
        stockNatureScroll.addView(stockNatureRow)
        sectionContainer.addView(stockNatureScroll)

        addHeading("Stock Wildlife Wallpapers (Copyright-Free)")
        val stockWildlifeScroll = HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = gap }
        }
        val stockWildlifeRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        WallpaperStyle.entries.filter { it.isStockWildlifePhoto }.forEach { wp ->
            stockWildlifeRow.addView(TvGlassUi.makeIconPill(this, wp.displayName, TvIconKind.SCREENSAVER, tokens, lowRam, highlighted = themeConfig.wallpaperStyle == wp && themeConfig.shader.theme == ShaderTheme.OFF) {
                updateThemeConfig { it.copy(wallpaperStyle = wp, shader = it.shader.copy(theme = ShaderTheme.OFF)) }
                rebuildAll(restoreFocusTag = "wp:${wp.name}")
            }.apply { tag = "wp:${wp.name}" })
        }
        stockWildlifeScroll.addView(stockWildlifeRow)
        sectionContainer.addView(stockWildlifeScroll)

        addHeading("Illustrated Nature Scenes")
        val natureScroll = HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = gap }
        }
        val natureRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        WallpaperStyle.entries.filter { it.isNatureScene }.forEach { wp ->
            natureRow.addView(TvGlassUi.makeIconPill(this, wp.displayName, TvIconKind.SCREENSAVER, tokens, lowRam, highlighted = themeConfig.wallpaperStyle == wp && themeConfig.shader.theme == ShaderTheme.OFF) {
                updateThemeConfig { it.copy(wallpaperStyle = wp, shader = it.shader.copy(theme = ShaderTheme.OFF)) }
                rebuildAll(restoreFocusTag = "wp:${wp.name}")
            }.apply { tag = "wp:${wp.name}" })
        }
        natureScroll.addView(natureRow)
        sectionContainer.addView(natureScroll)

        addHeading("Studio Gradients & Custom Photo")
        val wpRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        WallpaperStyle.entries.filter { !it.isNatureScene && it != WallpaperStyle.CUSTOM_IMAGE }.forEach { wp ->
            wpRow.addView(TvGlassUi.makeIconPill(this, wp.displayName, null, tokens, lowRam, highlighted = themeConfig.wallpaperStyle == wp) {
                updateThemeConfig { it.copy(wallpaperStyle = wp) }
                rebuildAll(restoreFocusTag = "wp:${wp.name}")
            }.apply { tag = "wp:${wp.name}" })
        }
        wpRow.addView(TvGlassUi.makeIconPill(this, "Pick Photo", TvIconKind.FILE_MANAGER, tokens, lowRam, highlighted = themeConfig.wallpaperStyle == WallpaperStyle.CUSTOM_IMAGE) {
            pickWallpaperLauncher.launch(arrayOf("image/*"))
        }.apply { tag = "wp:CUSTOM_PICK" })
        sectionContainer.addView(wpRow)

        sectionContainer.addView(
            TvGlassUi.makeSliderRow(
                this,
                "Background Scrim Dim",
                0,
                85,
                (themeConfig.backgroundDimAlpha * 100).toInt(),
                step = 5,
                unitSuffix = "%",
                tokens = tokens,
                lowRam = lowRam
            ) { v ->
                updateThemeConfig { it.copy(backgroundDimAlpha = v / 100f) }
            }
        )

        sectionContainer.addView(
            TvGlassUi.makeActionRowCard(
                context = this,
                title = "Reset Wallpaper & Dim",
                subtitle = "Restores Alpine Peaks scene & default 35% dim",
                iconKind = TvIconKind.UPDATE,
                selected = false,
                tokens = tokens,
                lowRam = lowRam
            ) {
                prefs.resetWallpaperSettings()
                themeConfig = prefs.getThemeConfig()
                applyThemeLive()
                rebuildAll()
                Toast.makeText(this, "Wallpaper reset to default", Toast.LENGTH_SHORT).show()
            }
        )

        sectionContainer.addView(
            TvGlassUi.makeActionRowCard(
                context = this,
                title = "Reset Appearance Section",
                subtitle = "Restores preset, dark mode, accent, icon shape, font & wallpaper",
                iconKind = TvIconKind.STOCK_HOME,
                selected = false,
                tokens = tokens.copy(accentColor = 0xFFF43F5E.toInt()),
                lowRam = lowRam
            ) {
                prefs.resetAppearanceSettings()
                themeConfig = prefs.getThemeConfig()
                applyThemeLive()
                rebuildAll()
                Toast.makeText(this, "Appearance reset to defaults", Toast.LENGTH_SHORT).show()
            }
        )
    }

    private fun buildShadersSection() {
        addHeading("Real-Life GPU Shader Themes (OpenGL ES 2.0 · API 24+)")
        val sc = themeConfig.shader
        ShaderTheme.entries.forEach { st ->
            sectionContainer.addView(
                TvGlassUi.makeActionRowCard(
                    context = this,
                    title = st.displayName,
                    subtitle = st.subtitle,
                    iconKind = if (st == ShaderTheme.OFF) TvIconKind.DISPLAY else TvIconKind.SHADER,
                    selected = sc.theme == st,
                    tokens = tokens,
                    lowRam = lowRam
                ) {
                    updateThemeConfig { it.copy(shader = it.shader.copy(theme = st)) }
                    rebuildActiveSection()
                }
            )
        }

        addHeading("Render Quality (Adaptive Scaling)")
        val qualRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        ShaderQuality.entries.forEach { q ->
            qualRow.addView(TvGlassUi.makeIconPill(this, q.displayName, null, tokens, lowRam, highlighted = sc.quality == q) {
                updateThemeConfig { it.copy(shader = it.shader.copy(quality = q)) }
                rebuildActiveSection()
            })
        }
        sectionContainer.addView(qualRow)

        addHeading("Color Harmony")
        val harmRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        ShaderColorHarmony.entries.forEach { h ->
            harmRow.addView(TvGlassUi.makeIconPill(this, h.displayName, null, tokens, lowRam, highlighted = sc.colorHarmony == h) {
                updateThemeConfig { it.copy(shader = it.shader.copy(colorHarmony = h)) }
                rebuildActiveSection()
            })
        }
        sectionContainer.addView(harmRow)

        addHeading("Frame Rate Cap")
        val fpsRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        listOf(0 to "Auto", 15 to "15 fps", 24 to "24 fps", 30 to "30 fps", 60 to "60 fps").forEach { (fps, lbl) ->
            fpsRow.addView(TvGlassUi.makeIconPill(this, lbl, null, tokens, lowRam, highlighted = sc.fpsCapOverride == fps) {
                updateThemeConfig { it.copy(shader = it.shader.copy(fpsCapOverride = fps)) }
                rebuildActiveSection()
            })
        }
        sectionContainer.addView(fpsRow)

        sectionContainer.addView(
            TvGlassUi.makeSliderRow(this, "Shader Motion Speed", 10, 250, (sc.speed * 100).toInt(), 15, "%", tokens, lowRam) { v ->
                updateThemeConfig { it.copy(shader = it.shader.copy(speed = v / 100f)) }
            }
        )
        sectionContainer.addView(
            TvGlassUi.makeSliderRow(this, "Shader Brightness / Intensity", 20, 150, (sc.intensity * 100).toInt(), 10, "%", tokens, lowRam) { v ->
                updateThemeConfig { it.copy(shader = it.shader.copy(intensity = v / 100f)) }
            }
        )
        sectionContainer.addView(
            TvGlassUi.makeToggleRow(this, "Interactive Focus Light Pool", "Moves a warm specular glow inside the shader as you browse apps", sc.interactiveFocusLight, tokens, lowRam, TvIconKind.STAR) { v ->
                updateThemeConfig { it.copy(shader = it.shader.copy(interactiveFocusLight = v)) }
            }
        )
        sectionContainer.addView(
            TvGlassUi.makeToggleRow(this, "Pause Shaders Behind Drawers", "Saves GPU power while Control Center or menus are open", sc.pauseBehindDrawers, tokens, lowRam, TvIconKind.BOOST) { v ->
                updateThemeConfig { it.copy(shader = it.shader.copy(pauseBehindDrawers = v)) }
            }
        )
        sectionContainer.addView(
            TvGlassUi.makeActionRowCard(
                context = this,
                title = "Reset Shader Settings",
                subtitle = "Turns shader off and restores default quality, speed & intensity",
                iconKind = TvIconKind.UPDATE,
                selected = false,
                tokens = tokens.copy(accentColor = 0xFFF43F5E.toInt()),
                lowRam = lowRam
            ) {
                prefs.resetShaderSettings()
                themeConfig = prefs.getThemeConfig()
                applyThemeLive()
                rebuildAll()
                Toast.makeText(this, "Shader settings reset", Toast.LENGTH_SHORT).show()
            }
        )
    }

    private fun buildUniversalTvSection() {
        addHeading("TV Screen Fit / Overscan Calibration")
        sectionContainer.addView(
            TvGlassUi.makeSliderRow(this, "Safe-Area Edge Margin (Overscan)", 0, 48, prefs.getOverscanMarginDp(), 4, " dp", tokens, lowRam) { v ->
                prefs.setOverscanMarginDp(v)
            }
        )

        addHeading("Live TV & HDMI Input Override")
        val curLivePkg = prefs.getPreferredLiveTvPackage()
        sectionContainer.addView(
            TvGlassUi.makeActionRowCard(
                context = this,
                title = "Preferred Live TV App: ${curLivePkg.ifBlank { "Auto-Detect (Any TV)" }}",
                subtitle = "Override which TV / IPTV / Live Channels app opens from Live TV tab",
                iconKind = TvIconKind.LIVE_TV,
                selected = curLivePkg.isNotBlank(),
                tokens = tokens,
                lowRam = lowRam
            ) {
                showLiveTvOverridePicker()
            }
        )

        addHeading("Weather City Search (Global · Keyless)")
        val cityLabel = prefs.getWeatherCityLabel().ifBlank { "Not configured" }
        sectionContainer.addView(
            TvGlassUi.makeActionRowCard(
                context = this,
                title = "Weather City: $cityLabel",
                subtitle = "Search any city worldwide (Open-Meteo)",
                iconKind = TvIconKind.DISPLAY,
                selected = prefs.getWeatherCity().isNotBlank(),
                tokens = tokens,
                lowRam = lowRam
            ) {
                showWeatherCitySearchPrompt()
            }
        )
        sectionContainer.addView(
            TvGlassUi.makeToggleRow(this, "Use Fahrenheit (°F)", "Off uses Celsius (°C)", prefs.isWeatherFahrenheit(), tokens, lowRam, TvIconKind.DISPLAY) { v ->
                prefs.setWeatherFahrenheit(v)
            }
        )

        addHeading("Clock, Greeting & Auto Day/Night Theme")
        val clkRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        listOf("AUTO" to "Auto", "12H" to "12-Hour", "24H" to "24-Hour").forEach { (m, lbl) ->
            clkRow.addView(TvGlassUi.makeIconPill(this, lbl, null, tokens, lowRam, highlighted = prefs.getClockFormatMode() == m) {
                prefs.setClockFormatMode(m)
                rebuildActiveSection()
            })
        }
        sectionContainer.addView(clkRow)
        sectionContainer.addView(TvGlassUi.makeToggleRow(this, "Show Greeting in Header", "Displays Good Morning / Evening next to Shibma TV", prefs.isGreetingEnabled(), tokens, lowRam, TvIconKind.HOME) { prefs.setGreetingEnabled(it) })
        sectionContainer.addView(
            TvGlassUi.makeActionRowCard(this, "Greeting Name: ${prefs.getGreetingName().ifBlank { "(None)" }}", "Tap to personalize header greeting", TvIconKind.PROFILE, false, tokens, lowRam) {
                drawerHost.showTextPrompt("Custom Greeting Name", "Shown after Good Morning / Evening", prefs.getGreetingName(), "e.g., Alex", tokens = tokens, lowRam = lowRam, neutralLabel = "Clear", onNeutral = { prefs.setGreetingName(""); rebuildActiveSection() }) { n ->
                    prefs.setGreetingName(n)
                    rebuildActiveSection()
                }
            }
        )
        sectionContainer.addView(TvGlassUi.makeToggleRow(this, "Auto Day / Night Theme Schedule", "Automatically flips Light/Dark Glass by hour", prefs.isDayNightScheduleEnabled(), tokens, lowRam, TvIconKind.SUN_MOON) { prefs.setDayNightScheduleEnabled(it) })
        sectionContainer.addView(TvGlassUi.makeSliderRow(this, "Day Mode Start Hour", 4, 12, prefs.getDayStartHour(), 1, ":00", tokens, lowRam) { prefs.setDayStartHour(it) })
        sectionContainer.addView(TvGlassUi.makeSliderRow(this, "Night Mode Start Hour", 16, 23, prefs.getNightStartHour(), 1, ":00", tokens, lowRam) { prefs.setNightStartHour(it) })

        addHeading("Profiles (Family / Kids / Guest)")
        val profiles = prefs.getProfiles()
        val activeProf = prefs.getActiveProfile()
        profiles.forEach { prof ->
            sectionContainer.addView(
                TvGlassUi.makeActionRowCard(
                    context = this,
                    title = "${prof.name}${if (prof.isKidsMode) " (Kids Safe)" else ""}",
                    subtitle = if (prof.id == activeProf.id) "Active profile · independent pins & hidden apps" else "Tap to switch to this profile",
                    iconKind = TvIconKind.PROFILE,
                    selected = prof.id == activeProf.id,
                    tokens = tokens,
                    lowRam = lowRam
                ) {
                    prefs.setActiveProfileId(prof.id)
                    rebuildActiveSection()
                    Toast.makeText(this, "Active profile: ${prof.name}", Toast.LENGTH_SHORT).show()
                }
            )
        }
        val profBtnRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        profBtnRow.addView(TvGlassUi.makeIconPill(this, "Add Profile", TvIconKind.PLUS, tokens, lowRam) {
            drawerHost.showTextPrompt("New Profile Name", "Creates independent dock, hidden & locked apps", "", "e.g., Cinema", tokens = tokens, lowRam = lowRam) { name ->
                if (name.isNotBlank()) {
                    val created = prefs.addProfile(name, isKidsMode = false)
                    prefs.setActiveProfileId(created.id)
                    rebuildActiveSection()
                }
            }
        })
        if (activeProf.id != com.shibma.launcher.core.system.LauncherProfile.DEFAULT_ID) {
            profBtnRow.addView(TvGlassUi.makeIconPill(this, "Delete ${activeProf.name}", TvIconKind.STOCK_HOME, tokens.copy(accentColor = 0xFFF43F5E.toInt()), lowRam) {
                prefs.deleteProfile(activeProf.id)
                rebuildActiveSection()
            })
        }
        sectionContainer.addView(profBtnRow)

        addHeading("System Integrations & Smart TV Features")
        sectionContainer.addView(TvGlassUi.makeToggleRow(this, "Hide Local IP Address", "Hides your box's IP address in Control Center & Device Centre", prefs.isHideIpEnabled(), tokens, lowRam, TvIconKind.LOCK) { prefs.setHideIpEnabled(it) })
        sectionContainer.addView(TvGlassUi.makeToggleRow(this, "Continue Watching / Watch Next Row", "Shows Android TV preview programs (API 26+ TVs)", prefs.isWatchNextEnabled(), tokens, lowRam, TvIconKind.LIVE_TV) { prefs.setWatchNextEnabled(it) })
        sectionContainer.addView(TvGlassUi.makeToggleRow(this, "Voice Search Action", "Shows mic button using TV remote voice recognition", prefs.isVoiceSearchEnabled(), tokens, lowRam, TvIconKind.MIC) { prefs.setVoiceSearchEnabled(it) })
        sectionContainer.addView(TvGlassUi.makeToggleRow(this, "3D Focus Tilt (Balanced / Flagship)", "Subtle perspective tilt on focused cards", themeConfig.tilt3DEnabled, tokens, lowRam, TvIconKind.DISPLAY) { updateThemeConfig { cfg -> cfg.copy(tilt3DEnabled = it) } })
        sectionContainer.addView(
            TvGlassUi.makeActionRowCard(this, "Now Playing Media Control Access", "Optional Notification Listener for live Control Center transport bar", TvIconKind.MUSIC, false, tokens, lowRam) {
                runCatching { startActivity(Intent("android.settings.ACTION_NOTIFICATION_LISTENER_SETTINGS").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            }
        )
        sectionContainer.addView(
            TvGlassUi.makeActionRowCard(this, "System Screen Saver Picker", "Choose 'Shibma Shader Ambient' in Android TV Settings", TvIconKind.SCREENSAVER, false, tokens, lowRam) {
                runCatching { startActivity(Intent(Settings.ACTION_DREAM_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                    .onFailure { Toast.makeText(this, "Open Android Settings → Screen saver", Toast.LENGTH_SHORT).show() }
            }
        )
        sectionContainer.addView(
            TvGlassUi.makeActionRowCard(this, "Run First-Time Setup Wizard", "Re-open quick universal TV setup next time Home opens", TvIconKind.HOME, false, tokens, lowRam) {
                prefs.setFirstRunCompleted(false)
                Toast.makeText(this, "Setup Wizard will open next time you return Home", Toast.LENGTH_SHORT).show()
            }
        )
        sectionContainer.addView(
            TvGlassUi.makeActionRowCard(
                context = this,
                title = "Reset Universal TV Settings",
                subtitle = "Resets overscan, Live TV override, weather, clock, greeting & schedule",
                iconKind = TvIconKind.UPDATE,
                selected = false,
                tokens = tokens.copy(accentColor = 0xFFF43F5E.toInt()),
                lowRam = lowRam
            ) {
                prefs.resetUniversalTvSettings()
                rebuildAll()
                Toast.makeText(this, "Universal TV settings reset", Toast.LENGTH_SHORT).show()
            }
        )
    }

    private fun showLiveTvOverridePicker() {
        val repo = AppDiscoveryRepository(this)
        val apps = repo.discoverApps(includeHidden = false)
        val items = mutableListOf(
            com.shibma.launcher.core.design.DrawerActionItem("Auto-Detect (Recommended)", "Automatically picks built-in OEM Live TV", TvIconKind.LIVE_TV, prefs.getPreferredLiveTvPackage().isBlank()) {
                prefs.setPreferredLiveTvPackage("")
                rebuildActiveSection()
            }
        )
        apps.forEach { app ->
            items.add(
                com.shibma.launcher.core.design.DrawerActionItem(app.label, app.packageName, TvIconKind.LIVE_TV, prefs.getPreferredLiveTvPackage() == app.packageName) {
                    prefs.setPreferredLiveTvPackage(app.packageName)
                    rebuildActiveSection()
                }
            )
        }
        drawerHost.showDrawer("Choose Live TV App", "Works on any TV box or IPTV player", tokens, lowRam, items)
    }

    private fun showWeatherCitySearchPrompt() {
        drawerHost.showTextPrompt("Search Weather City", "Type city name (no API key needed)", prefs.getWeatherCityLabel(), "e.g., London, Tokyo, Mumbai, New York", tokens = tokens, lowRam = lowRam, positiveLabel = "Find City", neutralLabel = "Clear", onNeutral = {
            prefs.setWeatherCoords("")
            prefs.setWeatherCityLabel("")
            prefs.setCachedWeatherSummary("")
            rebuildActiveSection()
        }) { query ->
            Toast.makeText(this, "Searching $query…", Toast.LENGTH_SHORT).show()
            WeatherRepository.searchCitiesAsync(query) { results ->
                runOnUiThread {
                    if (results.isEmpty()) {
                        Toast.makeText(this, "No cities found for '$query'", Toast.LENGTH_SHORT).show()
                    } else {
                        drawerHost.showDrawer(
                            title = "Select City",
                            subtitle = "Weather updates automatically when online",
                            tokens = tokens,
                            lowRam = lowRam,
                            items = results.map { c ->
                                com.shibma.launcher.core.design.DrawerActionItem(c.displayLabel(), "${c.latitude}, ${c.longitude}", TvIconKind.DISPLAY) {
                                    prefs.setWeatherCoords(c.coordsPair())
                                    prefs.setWeatherCityLabel(c.displayLabel())
                                    prefs.setShowWeatherSection(true)
                                    rebuildActiveSection()
                                }
                            }
                        )
                    }
                }
            }
        }
    }

    private fun buildLiquidGlassSection() {
        addHeading("Rendering Engine Profile")
        val profRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        GlassProfileMode.entries.forEach { pm ->
            profRow.addView(TvGlassUi.makeIconPill(this, pm.displayName, null, tokens, lowRam, highlighted = themeConfig.glass.profileMode == pm) {
                updateThemeConfig { it.copy(glass = it.glass.copy(profileMode = pm)) }
                rebuildAll()
            })
        }
        sectionContainer.addView(profRow)

        sectionContainer.addView(
            TvGlassUi.makeToggleRow(
                context = this,
                title = "Adaptive Wallpaper Tint",
                subtitle = "Extracts wallpaper colour into Liquid Glass highlights",
                initialChecked = themeConfig.glass.adaptiveWallpaperTint,
                tokens = tokens,
                lowRam = lowRam,
                iconKind = TvIconKind.STUDIO
            ) { v ->
                updateThemeConfig { it.copy(glass = it.glass.copy(adaptiveWallpaperTint = v)) }
            }
        )

        addHeading("Optical Refraction & Highlights (D-pad ◀ / ▶)")
        val g = themeConfig.glass
        val sliders = listOf(
            Triple("Glass Transparency", 10 to 80, (g.transparency * 100).toInt()) to { v: Int ->
                updateThemeConfig { it.copy(glass = it.glass.copy(transparency = v / 100f)) }
            },
            Triple("Advanced Blur Radius (dp)", 0 to 24, g.blurRadiusDp.toInt()) to { v: Int ->
                updateThemeConfig { it.copy(glass = it.glass.copy(blurRadiusDp = v.toFloat())) }
            },
            Triple("Optical Refraction Intensity", 0 to 200, (g.refractionIntensity * 100).toInt()) to { v: Int ->
                updateThemeConfig { it.copy(glass = it.glass.copy(refractionIntensity = v / 100f)) }
            },
            Triple("Chromatic Rim Dispersion", 0 to 200, (g.chromaticDispersion * 100).toInt()) to { v: Int ->
                updateThemeConfig { it.copy(glass = it.glass.copy(chromaticDispersion = v / 100f)) }
            },
            Triple("Edge Brightness", 0 to 150, (g.edgeBrightness * 100).toInt()) to { v: Int ->
                updateThemeConfig { it.copy(glass = it.glass.copy(edgeBrightness = v / 100f)) }
            },
            Triple("Specular Reflection", 0 to 150, (g.reflectionIntensity * 100).toInt()) to { v: Int ->
                updateThemeConfig { it.copy(glass = it.glass.copy(reflectionIntensity = v / 100f)) }
            },
            Triple("Fresnel Focus Glow", 0 to 150, (g.fresnelIntensity * 100).toInt()) to { v: Int ->
                updateThemeConfig { it.copy(glass = it.glass.copy(fresnelIntensity = v / 100f)) }
            },
            Triple("Glass Bevel Thickness", 60 to 200, (g.glassThickness * 100).toInt()) to { v: Int ->
                updateThemeConfig { it.copy(glass = it.glass.copy(glassThickness = v / 100f)) }
            },
            Triple("Ambient Halo Glow", 0 to 150, (g.ambientGlow * 100).toInt()) to { v: Int ->
                updateThemeConfig { it.copy(glass = it.glass.copy(ambientGlow = v / 100f)) }
            },
            Triple("Highlight Sweep Speed", 0 to 200, (g.highlightSpeed * 100).toInt()) to { v: Int ->
                updateThemeConfig { it.copy(glass = it.glass.copy(highlightSpeed = v / 100f)) }
            },
            Triple("Corner Light Concentration", 0 to 150, (g.cornerIllumination * 100).toInt()) to { v: Int ->
                updateThemeConfig { it.copy(glass = it.glass.copy(cornerIllumination = v / 100f)) }
            }
        )
        sliders.forEach { (meta, onChange) ->
            val (label, range, init) = meta
            val suffix = if (label.contains("(dp)")) " dp" else "%"
            val step = if (range.second >= 100) 10 else if (range.second >= 50) 5 else 2
            sectionContainer.addView(
                TvGlassUi.makeSliderRow(this, label, range.first, range.second, init, step, suffix, tokens, lowRam, onChange)
            )
        }

        sectionContainer.addView(
            TvGlassUi.makeActionRowCard(
                context = this,
                title = "Reset Liquid Glass Settings",
                subtitle = "Restores profile, adaptive tint & all 11 optical sliders to default",
                iconKind = TvIconKind.UPDATE,
                selected = false,
                tokens = tokens.copy(accentColor = 0xFFF43F5E.toInt()),
                lowRam = lowRam
            ) {
                updateThemeConfig { it.copy(glass = GlassConfig()) }
                rebuildAll()
                Toast.makeText(this, "Liquid Glass optics reset to defaults", Toast.LENGTH_SHORT).show()
            }
        )
    }

    private fun buildHomeScreenSection() {
        addHeading("Home Layout Experience")
        HomeLayoutMode.entries.forEach { lm ->
            sectionContainer.addView(
                TvGlassUi.makeActionRowCard(
                    context = this,
                    title = lm.displayName,
                    iconKind = TvIconKind.APPS_GRID,
                    selected = prefs.getLayoutMode() == lm,
                    tokens = tokens,
                    lowRam = lowRam
                ) {
                    prefs.setLayoutMode(lm)
                    rebuildActiveSection()
                }
            )
        }

        sectionContainer.addView(
            TvGlassUi.makeSliderRow(
                this,
                "Widescreen Grid Columns",
                3,
                6,
                prefs.getGridColumns(),
                step = 1,
                unitSuffix = " cols",
                tokens = tokens,
                lowRam = lowRam
            ) { cols ->
                prefs.setGridColumns(cols)
            }
        )

        addHeading("TV Card Size")
        val sizeRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        IconSizeMode.entries.forEach { sz ->
            sizeRow.addView(TvGlassUi.makeIconPill(this, sz.displayName, null, tokens, lowRam, highlighted = prefs.getIconSizeMode() == sz) {
                prefs.setIconSizeMode(sz)
                rebuildActiveSection()
            })
        }
        sectionContainer.addView(sizeRow)

        addHeading("Dashboard & Apple TV Showcase")
        sectionContainer.addView(TvGlassUi.makeToggleRow(this, "Top Shelf Hero Spotlight", "Cinematic artwork & focused app stage at top", prefs.isHeroShowcaseEnabled(), tokens, lowRam, TvIconKind.LIVE_TV) { prefs.setHeroShowcaseEnabled(it) })
        sectionContainer.addView(TvGlassUi.makeToggleRow(this, "Show Clock & Date", "Display crisp header clock", prefs.showClockSection(), tokens, lowRam, TvIconKind.SCREENSAVER) { prefs.setShowClockSection(it) })
        sectionContainer.addView(TvGlassUi.makeToggleRow(this, "Show Network & RAM Status", "Real-time connection & free RAM readout", prefs.showStatusMetrics(), tokens, lowRam, TvIconKind.DEVICE) { prefs.setShowStatusMetrics(it) })
        sectionContainer.addView(TvGlassUi.makeToggleRow(this, "Show Optional Weather", "Fetch current weather when online", prefs.showWeatherSection(), tokens, lowRam, TvIconKind.DISPLAY) { prefs.setShowWeatherSection(it) })
        sectionContainer.addView(TvGlassUi.makeToggleRow(this, "Show Recently Opened Shelf", "Horizontal recent apps row", prefs.showRecentRow(), tokens, lowRam, TvIconKind.APPS_GRID) { prefs.setShowRecentRow(it) })
        sectionContainer.addView(TvGlassUi.makeToggleRow(this, "Show Top Shelf Dock", "Keep favourite apps anchored at top", prefs.showDockSection(), tokens, lowRam, TvIconKind.STAR) { prefs.setShowDockSection(it) })
        sectionContainer.addView(TvGlassUi.makeToggleRow(this, "Minimal Idle Fade", "Gently dims Home UI after 18s idle so your wallpaper shines", prefs.isIdleChromeFadeEnabled(), tokens, lowRam, TvIconKind.SCREENSAVER) { prefs.setIdleChromeFadeEnabled(it) })

        addHeading("Reset Home Options")
        sectionContainer.addView(
            TvGlassUi.makeActionRowCard(
                context = this,
                title = "Reset Custom App Order",
                subtitle = "Clears drag-and-drop arrangement & restores A → Z sort",
                iconKind = TvIconKind.SORT,
                selected = false,
                tokens = tokens,
                lowRam = lowRam
            ) {
                prefs.resetCustomAppOrder()
                rebuildActiveSection()
                Toast.makeText(this, "App grid order reset to A → Z", Toast.LENGTH_SHORT).show()
            }
        )
        sectionContainer.addView(
            TvGlassUi.makeActionRowCard(
                context = this,
                title = "Clear Recently Used History",
                subtitle = "Empties the Recently Used row without unpinning apps",
                iconKind = TvIconKind.UPDATE,
                selected = false,
                tokens = tokens,
                lowRam = lowRam
            ) {
                prefs.clearRecentPackages()
                Toast.makeText(this, "Recently Used history cleared", Toast.LENGTH_SHORT).show()
            }
        )
        sectionContainer.addView(
            TvGlassUi.makeActionRowCard(
                context = this,
                title = "Reset Home Layout & Dashboard",
                subtitle = "Restores Modular layout, 4 columns, standard tiles & default toggles",
                iconKind = TvIconKind.STOCK_HOME,
                selected = false,
                tokens = tokens.copy(accentColor = 0xFFF43F5E.toInt()),
                lowRam = lowRam
            ) {
                prefs.resetHomeScreenSettings()
                rebuildActiveSection()
                Toast.makeText(this, "Home layout & dashboard reset to defaults", Toast.LENGTH_SHORT).show()
            }
        )
    }

    private fun buildNavigationSection() {
        addHeading("D-Pad Focus & Apple TV Motion")
        sectionContainer.addView(
            TvGlassUi.makeToggleRow(
                context = this,
                title = "Gliding Selection Halo",
                subtitle = "Smooth zero-RAM lens glides between menus & app cards",
                initialChecked = prefs.isFocusGlideEnabled(),
                tokens = tokens,
                lowRam = lowRam,
                iconKind = TvIconKind.STAR
            ) { v ->
                prefs.setFocusGlideEnabled(v)
                applyThemeLive()
            }
        )
        sectionContainer.addView(
            TvGlassUi.makeToggleRow(
                context = this,
                title = "Parallax Card Lift",
                subtitle = "Subtle elevation lift when focusing a glass card",
                initialChecked = themeConfig.parallaxTilt,
                tokens = tokens,
                lowRam = lowRam,
                iconKind = TvIconKind.DISPLAY
            ) { v ->
                updateThemeConfig { it.copy(parallaxTilt = v) }
            }
        )
        sectionContainer.addView(
            TvGlassUi.makeToggleRow(
                context = this,
                title = "Reduce Motion (Instant Snap)",
                subtitle = "Disable card zoom, glints & slide transitions",
                initialChecked = themeConfig.reduceMotion,
                tokens = tokens,
                lowRam = lowRam,
                iconKind = TvIconKind.BOOST
            ) { v ->
                updateThemeConfig { it.copy(reduceMotion = v) }
            }
        )
        sectionContainer.addView(
            TvGlassUi.makeSliderRow(
                this,
                "Focus Rim Thickness",
                1,
                5,
                themeConfig.focusBorderWidthDp.toInt(),
                step = 1,
                unitSuffix = " dp",
                tokens = tokens,
                lowRam = lowRam
            ) { v ->
                updateThemeConfig { it.copy(focusBorderWidthDp = v.toFloat()) }
            }
        )
        sectionContainer.addView(
            TvGlassUi.makeSliderRow(
                this,
                "Transition Animation Speed",
                0,
                200,
                (themeConfig.animationSpeed * 100).toInt(),
                step = 20,
                unitSuffix = "%",
                tokens = tokens,
                lowRam = lowRam
            ) { v ->
                updateThemeConfig { it.copy(animationSpeed = v / 100f) }
            }
        )
        sectionContainer.addView(
            TvGlassUi.makeActionRowCard(
                context = this,
                title = "Open Remote, Air Mouse & Universal Input Settings",
                subtitle = "Prism pointer, speed, test area, UDP bridge & reset defaults",
                iconKind = TvIconKind.REMOTE,
                selected = false,
                tokens = tokens,
                lowRam = lowRam
            ) {
                TvTransitions.startActivitySmooth(this, Intent(this, InputSettingsActivity::class.java))
            }
        )
        sectionContainer.addView(
            TvGlassUi.makeActionRowCard(
                context = this,
                title = "Reset Navigation & Motion Settings",
                subtitle = "Restores gliding halo, parallax lift, rim width & 100% speed",
                iconKind = TvIconKind.UPDATE,
                selected = false,
                tokens = tokens.copy(accentColor = 0xFFF43F5E.toInt()),
                lowRam = lowRam
            ) {
                prefs.resetNavigationSettings()
                themeConfig = prefs.getThemeConfig()
                applyThemeLive()
                rebuildAll()
                Toast.makeText(this, "Navigation & motion reset to defaults", Toast.LENGTH_SHORT).show()
            }
        )
    }

    private fun buildPerformanceBackupSection() {
        addHeading("1 GB RAM & Updates")
        val ramRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        LowRamPreference.entries.forEach { p ->
            ramRow.addView(TvGlassUi.makeIconPill(this, p.displayName, null, tokens, lowRam, highlighted = prefs.getLowRamPreference() == p) {
                prefs.setLowRamPreference(p)
                applyThemeLive()
                rebuildAll()
            })
        }
        sectionContainer.addView(ramRow)

        sectionContainer.addView(
            TvGlassUi.makeToggleRow(
                context = this,
                title = "Auto-Clean RAM on Return Home",
                subtitle = "Gently trims stale icon caches whenever returning from heavy apps",
                initialChecked = prefs.isAutoCleanRamOnHomeEnabled(),
                tokens = tokens,
                lowRam = lowRam,
                iconKind = TvIconKind.BOOST
            ) { v ->
                prefs.setAutoCleanRamOnHomeEnabled(v)
            }
        )

        sectionContainer.addView(
            TvGlassUi.makeToggleRow(
                context = this,
                title = "Check for Shibma Updates Automatically",
                subtitle = "Checks GitHub Releases cleanly on launcher start",
                initialChecked = prefs.isAutoUpdateCheckEnabled(),
                tokens = tokens,
                lowRam = lowRam,
                iconKind = TvIconKind.UPDATE
            ) { v ->
                prefs.setAutoUpdateCheckEnabled(v)
            }
        )

        addHeading("Ambient Screensaver Idle Timer")
        val ssRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val currentMins = prefs.getScreensaverDelayMinutes()
        listOf(0 to "Off", 1 to "1 min", 3 to "3 min", 5 to "5 min", 10 to "10 min").forEach { (mins, lbl) ->
            ssRow.addView(TvGlassUi.makeIconPill(this, lbl, null, tokens, lowRam, highlighted = currentMins == mins) {
                prefs.setScreensaverDelayMinutes(mins)
                rebuildActiveSection()
            })
        }
        sectionContainer.addView(ssRow)

        addHeading("Security, Theme JSON & Backup")
        sectionContainer.addView(
            TvGlassUi.makeActionRowCard(
                context = this,
                title = if (prefs.hasPinLock()) "Parental / App Lock PIN Active (Edit or Clear)" else "Set 4-Digit Security PIN Lock",
                subtitle = "Protects locked apps & Theme Studio",
                iconKind = TvIconKind.LOCK,
                selected = prefs.hasPinLock(),
                tokens = tokens,
                lowRam = lowRam
            ) {
                showPinDialog()
            }
        )
        sectionContainer.addView(
            TvGlassUi.makeActionRowCard(this, "Export Theme JSON", "Shareable visual theme pack", TvIconKind.STUDIO, false, tokens, lowRam) {
                pendingBackupMode = "THEME_ONLY"
                exportJsonLauncher.launch("shibma-theme.json")
            }
        )
        sectionContainer.addView(
            TvGlassUi.makeActionRowCard(this, "Import Theme JSON", "Load custom or community theme file", TvIconKind.STUDIO, false, tokens, lowRam) {
                pendingBackupMode = "THEME_ONLY"
                importJsonLauncher.launch(arrayOf("application/json", "text/*"))
            }
        )
        sectionContainer.addView(
            TvGlassUi.makeActionRowCard(this, "Export Full Launcher Backup", "Settings, pinned dock, categories & labels", TvIconKind.FILE_MANAGER, false, tokens, lowRam) {
                pendingBackupMode = "BACKUP_FULL"
                exportJsonLauncher.launch("shibma-launcher-backup.json")
            }
        )
        sectionContainer.addView(
            TvGlassUi.makeActionRowCard(this, "Import Full Launcher Backup", "Restore settings across devices", TvIconKind.FILE_MANAGER, false, tokens, lowRam) {
                pendingBackupMode = "BACKUP_FULL"
                importJsonLauncher.launch(arrayOf("application/json", "text/*"))
            }
        )
        sectionContainer.addView(
            TvGlassUi.makeActionRowCard(
                context = this,
                title = "Reset Performance, RAM & Timers",
                subtitle = "Restores Auto Low RAM, auto-update check & clears idle/sleep timers",
                iconKind = TvIconKind.UPDATE,
                selected = false,
                tokens = tokens,
                lowRam = lowRam
            ) {
                prefs.resetPerformanceSettings()
                applyThemeLive()
                rebuildAll()
                Toast.makeText(this, "Performance & timer defaults restored", Toast.LENGTH_SHORT).show()
            }
        )
        sectionContainer.addView(
            TvGlassUi.makeActionRowCard(this, "Reset ALL Shibma Settings", "Restores every setting to default (stock TV apps stay untouched)", TvIconKind.STOCK_HOME, false, tokens.copy(accentColor = 0xFFF43F5E.toInt()), lowRam) {
                drawerHost.showConfirmDialog(
                    title = "Reset ALL Shibma Settings?",
                    message = "This restores theme, Liquid Glass, layout, pinned dock, remote settings, and PIN lock to factory defaults. Your installed apps and stock TV launcher are never modified.",
                    positiveLabel = "Reset Everything",
                    negativeLabel = "Cancel",
                    tokens = tokens.copy(accentColor = 0xFFF43F5E.toInt()),
                    lowRam = lowRam
                ) {
                    prefs.resetAll()
                    themeConfig = prefs.getThemeConfig()
                    applyThemeLive()
                    rebuildAll()
                    Toast.makeText(this, "All Shibma defaults restored", Toast.LENGTH_SHORT).show()
                }
            }
        )
    }

    private fun showCustomHexDialog() {
        drawerHost.showTextPrompt(
            title = "Custom Accent Hex Colour",
            message = "Enter 6 or 8 digit hex colour",
            initialText = String.format("#%06X", (tokens.accentColor and 0xFFFFFF)),
            hint = "#38BDF8",
            tokens = tokens,
            lowRam = lowRam
        ) { raw ->
            runCatching {
                val parsed = Color.parseColor(raw.trim())
                updateThemeConfig { it.copy(customAccentColor = parsed) }
                rebuildAll()
            }.onFailure {
                Toast.makeText(this, "Use valid hex format like #38BDF8", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun showPinDialog() {
        drawerHost.showTextPrompt(
            title = "Security PIN Lock",
            message = "Enter 4+ digits (or Clear PIN)",
            initialText = "",
            hint = "Enter numeric PIN",
            isPassword = true,
            tokens = tokens,
            lowRam = lowRam,
            positiveLabel = "Save PIN",
            neutralLabel = if (prefs.hasPinLock()) "Clear PIN" else null,
            onNeutral = {
                prefs.setPin(null)
                rebuildActiveSection()
            }
        ) { raw ->
            val p = raw.trim()
            if (p.isNotEmpty()) {
                prefs.setPin(p)
                Toast.makeText(this, "PIN saved", Toast.LENGTH_SHORT).show()
                rebuildActiveSection()
            }
        }
    }

    private fun addHeading(title: String) {
        val d = resources.displayMetrics.density
        sectionContainer.addView(TextView(this).apply {
            text = title
            textSize = 14.5f
            typeface = Typeface.create(tokens.fontTypeface, Typeface.BOLD)
            setTextColor(tokens.accentColor)
            setPadding((4 * d).toInt(), (12 * d).toInt(), 0, (6 * d).toInt())
        })
    }
}
