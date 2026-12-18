package com.shibma.launcher.feature.studio

import android.app.AlertDialog
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import com.shibma.launcher.core.design.AccentSwatches
import com.shibma.launcher.core.design.FontChoice
import com.shibma.launcher.core.design.GlassProfileMode
import com.shibma.launcher.core.design.IconShapePreset
import com.shibma.launcher.core.design.LiquidGlassBackdropView
import com.shibma.launcher.core.design.LiquidGlassCardView
import com.shibma.launcher.core.design.ThemeConfig
import com.shibma.launcher.core.design.ThemeEngine
import com.shibma.launcher.core.design.ThemePreset
import com.shibma.launcher.core.design.ThemeTokens
import com.shibma.launcher.core.design.WallpaperDecoder
import com.shibma.launcher.core.design.WallpaperStyle
import com.shibma.launcher.core.system.BackupRestoreManager
import com.shibma.launcher.core.system.HomeLayoutMode
import com.shibma.launcher.core.system.IconSizeMode
import com.shibma.launcher.core.system.LowRamMonitor
import com.shibma.launcher.core.system.LowRamPreference
import com.shibma.launcher.core.system.ShibmaPrefs
import com.shibma.launcher.feature.remote.InputSettingsActivity

/**
 * Shibma Theme Studio:
 * Organized 5-tab TV customization centre with live Liquid Glass preview,
 * all 12 optical glass sliders, wallpapers, layouts, themes import/export,
 * security PIN & full backup/restore.
 */
class ThemeStudioActivity : AppCompatActivity() {

    private enum class StudioSection(val title: String) {
        APPEARANCE("Appearance"),
        LIQUID_GLASS("Liquid Glass"),
        HOME_SCREEN("Home Screen"),
        NAVIGATION("Navigation"),
        PERFORMANCE("Performance & Backup")
    }

    private lateinit var prefs: ShibmaPrefs
    private lateinit var themeConfig: ThemeConfig
    private var lowRam = false
    private lateinit var tokens: ThemeTokens
    private var wallpaperDominantColor: Int? = null
    private var activeSection = StudioSection.APPEARANCE

    private lateinit var backdrop: LiquidGlassBackdropView
    private lateinit var previewCard: LiquidGlassCardView
    private lateinit var previewTitle: TextView
    private lateinit var previewSub: TextView
    private lateinit var sectionContainer: LinearLayout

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
        rebuildActiveSection()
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
            rebuildActiveSection()
            Toast.makeText(this, "Imported successfully!", Toast.LENGTH_SHORT).show()
        }.onFailure {
            Toast.makeText(this, "Invalid JSON file", Toast.LENGTH_SHORT).show()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = ShibmaPrefs(this)
        themeConfig = prefs.getThemeConfig()

        val rootFrame = FrameLayout(this)
        backdrop = LiquidGlassBackdropView(this)
        rootFrame.addView(backdrop)

        val d = resources.displayMetrics.density
        fun dp(v: Int): Int = (v * d).toInt()

        val mainCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(24), dp(18), dp(24), dp(18))
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        }

        // Top Live Preview + Tabs
        previewCard = LiquidGlassCardView(this).apply {
            isFocusable = true
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(10) }
            setPadding(dp(18), dp(14), dp(18), dp(14))
        }
        val prevRow = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_VERTICAL
        }
        previewTitle = TextView(this).apply { textSize = 18f }
        previewSub = TextView(this).apply { textSize = 12f }
        prevRow.addView(previewTitle)
        prevRow.addView(previewSub)
        previewCard.addView(prevRow)
        mainCol.addView(previewCard)

        val tabRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(10) }
        }
        StudioSection.entries.forEach { sec ->
            val btn = LiquidGlassCardView(this).apply {
                isFocusable = true
                isClickable = true
                setCornerRadiusDp(12f)
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                    marginEnd = dp(6)
                }
                setPadding(dp(10), dp(9), dp(10), dp(9))
                setOnClickListener {
                    activeSection = sec
                    rebuildActiveSection()
                }
                addView(TextView(context).apply {
                    text = sec.title
                    textSize = 12f
                    gravity = Gravity.CENTER
                    setTextColor(Color.WHITE)
                })
            }
            tabRow.addView(btn)
        }
        mainCol.addView(tabRow)

        val scroll = ScrollView(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                0,
                1f
            )
        }
        sectionContainer = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        scroll.addView(sectionContainer)
        mainCol.addView(scroll)

        rootFrame.addView(mainCol)
        setContentView(rootFrame)

        applyThemeLive()
        rebuildActiveSection()
    }

    private fun updateThemeConfig(transform: (ThemeConfig) -> ThemeConfig) {
        themeConfig = transform(themeConfig)
        prefs.saveThemeConfig(themeConfig)
        applyThemeLive()
    }

    private fun applyThemeLive() {
        val snap = LowRamMonitor.readSnapshot(this)
        lowRam = prefs.resolveLowRamActive(snap.lowRamRecommended)

        val decodedWp = if (themeConfig.wallpaperStyle == WallpaperStyle.CUSTOM_IMAGE && !themeConfig.customWallpaperUri.isNullOrBlank()) {
            WallpaperDecoder.decodeSampled(this, themeConfig.customWallpaperUri!!, 960, 540)
        } else {
            null
        }
        wallpaperDominantColor = decodedWp?.let { WallpaperDecoder.extractDominantColor(it) }
        tokens = ThemeEngine.resolve(themeConfig, wallpaperDominantColor = wallpaperDominantColor, lowRamMode = lowRam)

        backdrop.applyTheme(tokens, wallpaper = decodedWp, lowRamMode = lowRam)
        previewCard.applyTheme(tokens, lowRamMode = lowRam)
        previewTitle.text = "Shibma Theme Studio • ${tokens.preset.displayName}"
        previewTitle.typeface = tokens.fontTypeface
        previewTitle.setTextColor(tokens.primaryTextColor)
        previewSub.text = "Profile: ${tokens.glass.profile.name} • Refraction ${(tokens.glass.refractionIntensity * 100).toInt()}% • Dispersion ${(tokens.glass.chromaticDispersion * 100).toInt()}% (Focus me to preview Fresnel rim!)"
        previewSub.setTextColor(tokens.secondaryTextColor)
    }

    private fun rebuildActiveSection() {
        sectionContainer.removeAllViews()
        when (activeSection) {
            StudioSection.APPEARANCE -> buildAppearanceSection()
            StudioSection.LIQUID_GLASS -> buildLiquidGlassSection()
            StudioSection.HOME_SCREEN -> buildHomeScreenSection()
            StudioSection.NAVIGATION -> buildNavigationSection()
            StudioSection.PERFORMANCE -> buildPerformanceBackupSection()
        }
    }

    private fun buildAppearanceSection() {
        val card = makeSectionCard("Theme Preset & Appearance")
        val content = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }

        ThemePreset.entries.forEach { preset ->
            val selected = themeConfig.preset == preset
            content.addView(makeChoiceButton(
                title = "${if (selected) "● " else ""}${preset.displayName} — ${preset.subtitle}",
                highlight = selected
            ) {
                updateThemeConfig { it.copy(preset = preset) }
                rebuildActiveSection()
            })
        }

        content.addView(makeToggle("Dark Mode (Uncheck for Light Mode)", themeConfig.isDark) { dark ->
            updateThemeConfig { it.copy(isDark = dark) }
            rebuildActiveSection()
        })

        content.addView(makeLabel("Accent Colour Swatches"))
        val swatchRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        AccentSwatches.ALL.take(5).forEach { (name, argb) ->
            swatchRow.addView(makeSmallChip(name) {
                updateThemeConfig { it.copy(customAccentColor = argb) }
                rebuildActiveSection()
            })
        }
        swatchRow.addView(makeSmallChip("Hex/RGB") { showCustomHexColorDialog() })
        content.addView(swatchRow)

        content.addView(makeLabel("Icon Shape & Typography"))
        val shapeRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        IconShapePreset.entries.forEach { shape ->
            shapeRow.addView(makeSmallChip(shape.displayName) {
                updateThemeConfig { it.copy(iconShape = shape) }
                rebuildActiveSection()
            })
        }
        content.addView(shapeRow)

        val fontRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        FontChoice.entries.forEach { fc ->
            fontRow.addView(makeSmallChip(fc.displayName) {
                updateThemeConfig { it.copy(fontChoice = fc) }
                rebuildActiveSection()
            })
        }
        content.addView(fontRow)

        content.addView(makeLabel("Wallpaper & Background"))
        val wpRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        WallpaperStyle.entries.filter { it != WallpaperStyle.CUSTOM_IMAGE }.forEach { wp ->
            wpRow.addView(makeSmallChip(wp.displayName) {
                updateThemeConfig { it.copy(wallpaperStyle = wp) }
            })
        }
        wpRow.addView(makeSmallChip("Pick Image") {
            pickWallpaperLauncher.launch(arrayOf("image/*"))
        })
        content.addView(wpRow)

        content.addView(makeSlider("Background Dim Overlay (%)", 0, 85, (themeConfig.backgroundDimAlpha * 100).toInt()) { v ->
            updateThemeConfig { it.copy(backgroundDimAlpha = v / 100f) }
        })

        card.addView(content)
        sectionContainer.addView(card)
    }

    private fun buildLiquidGlassSection() {
        val card = makeSectionCard("Liquid Glass Optical Controls")
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }

        val profRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        GlassProfileMode.entries.forEach { pm ->
            profRow.addView(makeSmallChip(pm.displayName) {
                updateThemeConfig { it.copy(glass = it.glass.copy(profileMode = pm)) }
                rebuildActiveSection()
            })
        }
        col.addView(profRow)

        col.addView(makeToggle("Adaptive Wallpaper Tint (Matches glass to wallpaper)", themeConfig.glass.adaptiveWallpaperTint) { v ->
            updateThemeConfig { it.copy(glass = it.glass.copy(adaptiveWallpaperTint = v)) }
        })

        val g = themeConfig.glass
        col.addView(makeSlider("Transparency (%)", 10, 80, (g.transparency * 100).toInt()) { v ->
            updateThemeConfig { it.copy(glass = it.glass.copy(transparency = v / 100f)) }
        })
        col.addView(makeSlider("Blur Radius (dp — Advanced GPU)", 0, 24, g.blurRadiusDp.toInt()) { v ->
            updateThemeConfig { it.copy(glass = it.glass.copy(blurRadiusDp = v.toFloat())) }
        })
        col.addView(makeSlider("Refraction Intensity (%)", 0, 200, (g.refractionIntensity * 100).toInt()) { v ->
            updateThemeConfig { it.copy(glass = it.glass.copy(refractionIntensity = v / 100f)) }
        })
        col.addView(makeSlider("Chromatic Dispersion (%)", 0, 200, (g.chromaticDispersion * 100).toInt()) { v ->
            updateThemeConfig { it.copy(glass = it.glass.copy(chromaticDispersion = v / 100f)) }
        })
        col.addView(makeSlider("Edge Brightness (%)", 0, 150, (g.edgeBrightness * 100).toInt()) { v ->
            updateThemeConfig { it.copy(glass = it.glass.copy(edgeBrightness = v / 100f)) }
        })
        col.addView(makeSlider("Reflection Intensity (%)", 0, 150, (g.reflectionIntensity * 100).toInt()) { v ->
            updateThemeConfig { it.copy(glass = it.glass.copy(reflectionIntensity = v / 100f)) }
        })
        col.addView(makeSlider("Fresnel Focus Glow (%)", 0, 150, (g.fresnelIntensity * 100).toInt()) { v ->
            updateThemeConfig { it.copy(glass = it.glass.copy(fresnelIntensity = v / 100f)) }
        })
        col.addView(makeSlider("Glass Thickness (%)", 60, 200, (g.glassThickness * 100).toInt()) { v ->
            updateThemeConfig { it.copy(glass = it.glass.copy(glassThickness = v / 100f)) }
        })
        col.addView(makeSlider("Ambient Glow (%)", 0, 150, (g.ambientGlow * 100).toInt()) { v ->
            updateThemeConfig { it.copy(glass = it.glass.copy(ambientGlow = v / 100f)) }
        })
        col.addView(makeSlider("Highlight Sweep Speed (%)", 0, 200, (g.highlightSpeed * 100).toInt()) { v ->
            updateThemeConfig { it.copy(glass = it.glass.copy(highlightSpeed = v / 100f)) }
        })
        col.addView(makeSlider("Corner Illumination (%)", 0, 150, (g.cornerIllumination * 100).toInt()) { v ->
            updateThemeConfig { it.copy(glass = it.glass.copy(cornerIllumination = v / 100f)) }
        })

        card.addView(col)
        sectionContainer.addView(card)
    }

    private fun buildHomeScreenSection() {
        val card = makeSectionCard("Home Screen Layout & Dashboard Sections")
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }

        HomeLayoutMode.entries.forEach { lm ->
            val sel = prefs.getLayoutMode() == lm
            col.addView(makeChoiceButton("${if (sel) "● " else ""}${lm.displayName}", sel) {
                prefs.setLayoutMode(lm)
                rebuildActiveSection()
            })
        }

        col.addView(makeSlider("Grid Columns", 3, 8, prefs.getGridColumns()) { cols ->
            prefs.setGridColumns(cols)
        })

        col.addView(makeLabel("Icon Sizing"))
        val sizeRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        IconSizeMode.entries.forEach { sz ->
            sizeRow.addView(makeSmallChip(sz.displayName) {
                prefs.setIconSizeMode(sz)
                rebuildActiveSection()
            })
        }
        col.addView(sizeRow)

        col.addView(makeToggle("Show Clock & Date Header", prefs.showClockSection()) { prefs.setShowClockSection(it) })
        col.addView(makeToggle("Show Network & Live RAM Pill", prefs.showStatusMetrics()) { prefs.setShowStatusMetrics(it) })
        col.addView(makeToggle("Show Optional Weather Widget", prefs.showWeatherSection()) { prefs.setShowWeatherSection(it) })
        col.addView(makeToggle("Show Recently Used Apps Row", prefs.showRecentRow()) { prefs.setShowRecentRow(it) })
        col.addView(makeToggle("Show Pinned Favorites Dock", prefs.showDockSection()) { prefs.setShowDockSection(it) })

        card.addView(col)
        sectionContainer.addView(card)
    }

    private fun buildNavigationSection() {
        val card = makeSectionCard("Focus Navigation, Animation & Remote Input")
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }

        col.addView(makeSlider("Focus Border Width (x0.5 dp)", 2, 9, (themeConfig.focusBorderWidthDp * 2f).toInt()) { v ->
            updateThemeConfig { it.copy(focusBorderWidthDp = v * 0.5f) }
        })
        col.addView(makeSlider("Animation Speed (%)", 0, 200, (themeConfig.animationSpeed * 100).toInt()) { v ->
            updateThemeConfig { it.copy(animationSpeed = v / 100f) }
        })
        col.addView(makeChoiceButton("Open Remote, Air Mouse & CARO Input Settings →", true) {
            startActivity(Intent(this, InputSettingsActivity::class.java))
        })

        card.addView(col)
        sectionContainer.addView(card)
    }

    private fun buildPerformanceBackupSection() {
        val card = makeSectionCard("Low RAM Mode, Security PIN & Backup / Restore")
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }

        col.addView(makeLabel("Low RAM Optimization Mode"))
        val ramRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        LowRamPreference.entries.forEach { p ->
            ramRow.addView(makeSmallChip(p.displayName) {
                prefs.setLowRamPreference(p)
                applyThemeLive()
                rebuildActiveSection()
            })
        }
        col.addView(ramRow)

        col.addView(makeLabel("Screensaver / Ambient Mode Idle Delay"))
        val ssRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        listOf(0 to "Off", 1 to "1 min", 3 to "3 min", 5 to "5 min", 10 to "10 min").forEach { (mins, lbl) ->
            ssRow.addView(makeSmallChip(lbl) {
                prefs.setScreensaverDelayMinutes(mins)
                Toast.makeText(this, "Screensaver delay: $lbl", Toast.LENGTH_SHORT).show()
            })
        }
        col.addView(ssRow)

        col.addView(makeToggle("Check for Shibma Updates Automatically", prefs.isAutoUpdateCheckEnabled()) { v ->
            prefs.setAutoUpdateCheckEnabled(v)
        })

        col.addView(makeChoiceButton(
            title = if (prefs.hasPinLock()) "Parental / App Lock PIN is ACTIVE (Tap to Change or Clear)" else "Set 4-Digit Security PIN Lock",
            highlight = prefs.hasPinLock()
        ) {
            showPinSetupDialog()
        })

        val ioRow1 = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        ioRow1.addView(makeSmallChip("Export Theme JSON") {
            pendingBackupMode = "THEME_ONLY"
            exportJsonLauncher.launch("shibma-theme.json")
        })
        ioRow1.addView(makeSmallChip("Import Theme JSON") {
            pendingBackupMode = "THEME_ONLY"
            importJsonLauncher.launch(arrayOf("application/json", "text/*"))
        })
        col.addView(ioRow1)

        val ioRow2 = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        ioRow2.addView(makeSmallChip("Export Full Backup") {
            pendingBackupMode = "BACKUP_FULL"
            exportJsonLauncher.launch("shibma-launcher-backup.json")
        })
        ioRow2.addView(makeSmallChip("Import Full Backup") {
            pendingBackupMode = "BACKUP_FULL"
            importJsonLauncher.launch(arrayOf("application/json", "text/*"))
        })
        ioRow2.addView(makeSmallChip("Reset All") {
            AlertDialog.Builder(this)
                .setTitle("Reset Shibma Settings?")
                .setMessage("Restores default theme, glass settings, and layout without touching stock apps or launcher.")
                .setPositiveButton("Reset") { _, _ ->
                    prefs.resetAll()
                    themeConfig = prefs.getThemeConfig()
                    applyThemeLive()
                    rebuildActiveSection()
                }
                .setNegativeButton("Cancel", null)
                .show()
        })
        col.addView(ioRow2)

        card.addView(col)
        sectionContainer.addView(card)
    }

    private fun showCustomHexColorDialog() {
        val et = EditText(this).apply {
            hint = "#38BDF8"
            setText(String.format("#%06X", (tokens.accentColor and 0xFFFFFF)))
        }
        AlertDialog.Builder(this)
            .setTitle("Custom Accent Hex Colour")
            .setView(et)
            .setPositiveButton("Apply") { _, _ ->
                runCatching {
                    val parsed = Color.parseColor(et.text.toString().trim())
                    updateThemeConfig { it.copy(customAccentColor = parsed) }
                    rebuildActiveSection()
                }.onFailure {
                    Toast.makeText(this, "Enter hex like #38BDF8", Toast.LENGTH_SHORT).show()
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun showPinSetupDialog() {
        val et = EditText(this).apply {
            hint = "4+ digits (leave blank to clear PIN)"
            inputType = android.text.InputType.TYPE_CLASS_NUMBER or android.text.InputType.TYPE_NUMBER_VARIATION_PASSWORD
        }
        AlertDialog.Builder(this)
            .setTitle("Security PIN Lock")
            .setView(et)
            .setPositiveButton("Save PIN") { _, _ ->
                val raw = et.text.toString().trim()
                if (raw.isEmpty()) {
                    prefs.setPin(null)
                    Toast.makeText(this, "PIN cleared", Toast.LENGTH_SHORT).show()
                } else {
                    prefs.setPin(raw)
                    Toast.makeText(this, "PIN saved", Toast.LENGTH_SHORT).show()
                }
                rebuildActiveSection()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun makeSectionCard(title: String): LiquidGlassCardView {
        val d = resources.displayMetrics.density
        fun dp(v: Int): Int = (v * d).toInt()
        val card = LiquidGlassCardView(this).apply {
            setCornerRadiusDp(18f)
            applyTheme(tokens, lowRam)
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(12) }
            setPadding(dp(18), dp(14), dp(18), dp(16))
        }
        return card
    }

    private fun makeLabel(text: String): TextView {
        val d = resources.displayMetrics.density
        return TextView(this).apply {
            this.text = text
            textSize = 13.5f
            typeface = tokens.fontTypeface
            setTextColor(tokens.accentColor)
            setPadding(0, (10 * d).toInt(), 0, (4 * d).toInt())
        }
    }

    private fun makeChoiceButton(title: String, highlight: Boolean, onClick: () -> Unit): LiquidGlassCardView {
        val d = resources.displayMetrics.density
        fun dp(v: Int): Int = (v * d).toInt()
        return LiquidGlassCardView(this).apply {
            isFocusable = true
            isClickable = true
            setCornerRadiusDp(12f)
            applyTheme(tokens, lowRam)
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(6) }
            setPadding(dp(14), dp(10), dp(14), dp(10))
            setOnClickListener { onClick() }
            addView(TextView(context).apply {
                text = title
                textSize = 13f
                typeface = tokens.fontTypeface
                setTextColor(if (highlight) tokens.accentColor else tokens.primaryTextColor)
            })
        }
    }

    private fun makeSmallChip(label: String, onClick: () -> Unit): LiquidGlassCardView {
        val d = resources.displayMetrics.density
        fun dp(v: Int): Int = (v * d).toInt()
        return LiquidGlassCardView(this).apply {
            isFocusable = true
            isClickable = true
            setCornerRadiusDp(10f)
            applyTheme(tokens, lowRam)
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = dp(6)
                bottomMargin = dp(6)
            }
            setPadding(dp(8), dp(8), dp(8), dp(8))
            setOnClickListener { onClick() }
            addView(TextView(context).apply {
                text = label
                textSize = 11.5f
                gravity = Gravity.CENTER
                setTextColor(tokens.primaryTextColor)
            })
        }
    }

    private fun makeToggle(title: String, checked: Boolean, onChange: (Boolean) -> Unit): Switch {
        return Switch(this).apply {
            text = title
            isChecked = checked
            setTextColor(tokens.primaryTextColor)
            textSize = 13.5f
            setPadding(0, 10, 0, 10)
            setOnCheckedChangeListener { _, v -> onChange(v) }
        }
    }

    private fun makeSlider(label: String, min: Int, max: Int, current: Int, onChange: (Int) -> Unit): View {
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val tv = TextView(this).apply {
            text = "$label: $current"
            textSize = 12.5f
            setTextColor(tokens.primaryTextColor)
        }
        val sb = SeekBar(this).apply {
            this.max = (max - min).coerceAtLeast(1)
            progress = (current - min).coerceIn(0, this.max)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(seekBar: SeekBar?, p: Int, fromUser: Boolean) {
                    val v = min + p
                    tv.text = "$label: $v"
                    if (fromUser) onChange(v)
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
