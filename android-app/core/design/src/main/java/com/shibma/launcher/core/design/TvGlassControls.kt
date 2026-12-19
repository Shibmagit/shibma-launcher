package com.shibma.launcher.core.design

import android.animation.ValueAnimator
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Outline
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.SweepGradient
import android.graphics.Typeface
import android.os.SystemClock
import android.text.TextUtils
import android.view.Choreographer
import android.view.Gravity
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.ViewOutlineProvider
import android.view.animation.DecelerateInterpolator
import android.view.animation.PathInterpolator
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.annotation.ColorInt

/**
 * Reusable Apple tvOS / Liquid Glass TV controls shared across Home, Theme Studio,
 * Shibma Store, Device Centre, File Manager & Remote Settings.
 */
object TvGlassUi {

    fun attachFocusOverlay(
        rootFrame: FrameLayout,
        tokens: ThemeTokens,
        enabled: Boolean = true
    ): TvFocusGlideOverlay {
        val overlay = TvFocusGlideOverlay(rootFrame.context).apply {
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            applyTheme(tokens, enableGlide = enabled)
        }
        rootFrame.addView(overlay)
        return overlay
    }

    fun makeIconPill(
        context: Context,
        label: String,
        iconKind: TvIconKind?,
        tokens: ThemeTokens,
        lowRam: Boolean,
        highlighted: Boolean = false,
        onClick: () -> Unit
    ): LiquidGlassCardView {
        val d = context.resources.displayMetrics.density
        fun dp(v: Int): Int = (v * d).toInt()

        val card = LiquidGlassCardView(context).apply {
            isFocusable = true
            isClickable = true
            setCornerRadiusDp(22f)
            setFocusScaleFactor(1.02f)
            applyTheme(tokens, lowRam)
            if (highlighted) {
                setBrandTintColor(tokens.accentColor)
                setAlwaysHighlightGlass(true)
            }
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { marginEnd = dp(8) }
            setPadding(dp(15), dp(8), dp(15), dp(8))
            setOnClickListener { onClick() }
        }

        val row = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        if (iconKind != null) {
            row.addView(ImageView(context).apply {
                setImageDrawable(TvVectorDrawable(iconKind, if (highlighted) tokens.accentColor else tokens.primaryTextColor))
                layoutParams = LinearLayout.LayoutParams(dp(16), dp(16)).apply { marginEnd = dp(7) }
            })
        }
        if (label.isNotBlank()) {
            row.addView(TextView(context).apply {
                text = label
                textSize = 13.5f
                typeface = Typeface.create(tokens.fontTypeface, Typeface.BOLD)
                setTextColor(if (highlighted) tokens.accentColor else tokens.primaryTextColor)
                maxLines = 1
            })
        }
        card.addView(row)
        return card
    }

    fun makeToggleRow(
        context: Context,
        title: String,
        subtitle: String,
        initialChecked: Boolean,
        tokens: ThemeTokens,
        lowRam: Boolean,
        iconKind: TvIconKind? = null,
        onToggle: (Boolean) -> Unit
    ): LiquidGlassCardView {
        val d = context.resources.displayMetrics.density
        fun dp(v: Int): Int = (v * d).toInt()

        var checked = initialChecked
        val switchView = GlassPillSwitchView(context, tokens.accentColor, !tokens.reduceMotion).apply {
            setChecked(checked, animate = false)
            layoutParams = LinearLayout.LayoutParams(dp(48), dp(26))
        }

        val card = LiquidGlassCardView(context).apply {
            isFocusable = true
            isClickable = true
            setCornerRadiusDp(16f)
            setFocusScaleFactor(1.015f)
            applyTheme(tokens, lowRam)
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(8) }
            setPadding(dp(16), dp(12), dp(16), dp(12))
            setOnClickListener {
                checked = !checked
                switchView.setChecked(checked, animate = !tokens.reduceMotion)
                onToggle(checked)
            }
        }

        val row = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        if (iconKind != null) {
            row.addView(ImageView(context).apply {
                setImageDrawable(TvVectorDrawable(iconKind, tokens.accentColor))
                layoutParams = LinearLayout.LayoutParams(dp(20), dp(20)).apply { marginEnd = dp(12) }
            })
        }

        val textCol = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = dp(12)
            }
        }
        textCol.addView(TextView(context).apply {
            text = title
            textSize = 14.5f
            typeface = Typeface.create(tokens.fontTypeface, Typeface.BOLD)
            setTextColor(tokens.primaryTextColor)
        })
        if (subtitle.isNotBlank()) {
            textCol.addView(TextView(context).apply {
                text = subtitle
                textSize = 12.5f
                setTextColor(tokens.secondaryTextColor)
            })
        }
        row.addView(textCol)
        row.addView(switchView)
        card.addView(row)
        return card
    }

    /**
     * D-pad friendly Liquid Glass slider row:
     * Focusing and pressing Left/Right adjusts cleanly in steps (and touch/drag sets exact value).
     */
    fun makeSliderRow(
        context: Context,
        title: String,
        min: Int,
        max: Int,
        initial: Int,
        step: Int = 1,
        unitSuffix: String = "",
        tokens: ThemeTokens,
        lowRam: Boolean,
        onChange: (Int) -> Unit
    ): LiquidGlassCardView {
        val d = context.resources.displayMetrics.density
        fun dp(v: Int): Int = (v * d).toInt()

        var value = initial.coerceIn(min, max)
        val readout = TextView(context).apply {
            text = "$value$unitSuffix"
            textSize = 13.5f
            typeface = Typeface.create(tokens.fontTypeface, Typeface.BOLD)
            setTextColor(tokens.accentColor)
        }
        val track = GlassSliderTrackView(context, min, max, value, tokens.accentColor).apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(18)).apply {
                topMargin = dp(8)
            }
        }

        val card = LiquidGlassCardView(context).apply {
            isFocusable = true
            isClickable = true
            setCornerRadiusDp(16f)
            setFocusScaleFactor(1.015f)
            applyTheme(tokens, lowRam)
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(8) }
            setPadding(dp(16), dp(12), dp(16), dp(12))
        }

        fun commit(newVal: Int) {
            val clamped = newVal.coerceIn(min, max)
            if (clamped == value) return
            value = clamped
            readout.text = "$value$unitSuffix"
            track.setValue(value)
            onChange(value)
        }

        card.setOnKeyListener { _, keyCode, event ->
            if (event.action == KeyEvent.ACTION_DOWN) {
                when (keyCode) {
                    KeyEvent.KEYCODE_DPAD_LEFT -> {
                        commit(value - step)
                        return@setOnKeyListener true
                    }
                    KeyEvent.KEYCODE_DPAD_RIGHT -> {
                        commit(value + step)
                        return@setOnKeyListener true
                    }
                }
            }
            false
        }
        card.setOnClickListener {
            val next = if (value + step > max) min else value + step
            commit(next)
        }
        track.onTouchScrub = { scrubbed -> commit(scrubbed) }

        val col = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        val topRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        topRow.addView(TextView(context).apply {
            text = title
            textSize = 14.5f
            typeface = Typeface.create(tokens.fontTypeface, Typeface.BOLD)
            setTextColor(tokens.primaryTextColor)
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        })
        topRow.addView(readout)
        col.addView(topRow)
        col.addView(track)
        col.addView(TextView(context).apply {
            text = "◀ / ▶ Adjust"
            textSize = 11.5f
            setTextColor(tokens.secondaryTextColor)
        })
        card.addView(col)
        return card
    }

    fun makeActionRowCard(
        context: Context,
        title: String,
        subtitle: String = "",
        iconKind: TvIconKind? = null,
        selected: Boolean = false,
        tokens: ThemeTokens,
        lowRam: Boolean,
        onClick: () -> Unit
    ): LiquidGlassCardView {
        val d = context.resources.displayMetrics.density
        fun dp(v: Int): Int = (v * d).toInt()

        val card = LiquidGlassCardView(context).apply {
            isFocusable = true
            isClickable = true
            setCornerRadiusDp(16f)
            setFocusScaleFactor(1.015f)
            applyTheme(tokens, lowRam)
            if (selected) {
                setBrandTintColor(tokens.accentColor)
                setAlwaysHighlightGlass(true)
            }
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(8) }
            setPadding(dp(15), dp(12), dp(15), dp(12))
            setOnClickListener { onClick() }
        }

        val row = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        if (iconKind != null) {
            row.addView(ImageView(context).apply {
                setImageDrawable(TvVectorDrawable(iconKind, if (selected) tokens.accentColor else tokens.primaryTextColor))
                layoutParams = LinearLayout.LayoutParams(dp(20), dp(20)).apply { marginEnd = dp(12) }
            })
        }
        val textCol = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        textCol.addView(TextView(context).apply {
            id = android.R.id.text1
            text = title
            textSize = 14f
            typeface = Typeface.create(tokens.fontTypeface, Typeface.BOLD)
            setTextColor(if (selected) tokens.accentColor else tokens.primaryTextColor)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        })
        if (subtitle.isNotBlank()) {
            textCol.addView(TextView(context).apply {
                id = android.R.id.text2
                text = subtitle
                textSize = 11.5f
                setTextColor(tokens.secondaryTextColor)
                maxLines = 2
                ellipsize = TextUtils.TruncateAt.END
            })
        }
        row.addView(textCol)
        if (selected) {
            row.addView(ImageView(context).apply {
                setImageDrawable(TvVectorDrawable(TvIconKind.CHECK, tokens.accentColor))
                layoutParams = LinearLayout.LayoutParams(dp(16), dp(16)).apply { marginStart = dp(8) }
            })
        }
        card.addView(row)
        return card
    }
}

object TvTransitions {
    @Suppress("DEPRECATION")
    fun startActivitySmooth(activity: Activity, intent: Intent) {
        activity.startActivity(intent)
        activity.overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out)
    }

    @Suppress("DEPRECATION")
    fun finishSmooth(activity: Activity) {
        activity.finish()
        activity.overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out)
    }
}

data class NavTabItem(
    val id: String,
    val label: String,
    val icon: TvIconKind? = null
)

/**
 * Floating translucent Liquid Glass capsule bar with a 3-spring lifted magnifying lens pill
 * that smoothly expands beyond the bar during travel and settles to a calm flat resting pill.
 */
class GlassSegmentedNavBar(context: Context) : LinearLayout(context) {

    private var tokens: ThemeTokens = ThemeEngine.resolve()
    private var animateSlide = true
    private var activeIndex = 0
    private var tabViews: List<LinearLayout> = emptyList()
    private var currentItems: List<NavTabItem> = emptyList()
    private var onSelectListener: ((Int, NavTabItem) -> Unit)? = null

    private var backdropSources: List<View> = emptyList()
    private var frostedBg: Bitmap? = null
    private var tabRowSnapshot: Bitmap? = null
    private var snapshotDirty = true
    private var lastLiveRefreshMs = 0L

    private val motion = LiquidPillMotion(0)
    private var lastFrameNanos = 0L
    private var isChoreographerRunning = false
    private val frameCallback = object : Choreographer.FrameCallback {
        override fun doFrame(frameTimeNanos: Long) {
            if (!isAttachedToWindow) {
                isChoreographerRunning = false
                return
            }
            val dt = if (lastFrameNanos == 0L) 1.0 / 60.0 else ((frameTimeNanos - lastFrameNanos) / 1_000_000_000.0)
            lastFrameNanos = frameTimeNanos
            val speed = tokens.animationSpeed.coerceIn(0.6f, 1.8f).toDouble()
            val active = motion.tick(dt * speed)
            updateIndicatorRectFromMotion()
            invalidate()
            if (active) {
                Choreographer.getInstance().postFrameCallback(this)
            } else {
                isChoreographerRunning = false
                lastFrameNanos = 0L
            }
        }
    }

    private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val rimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val restingPillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val lensShadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val lensFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val lensDomePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val lensRimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val prismRedPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val prismCyanPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val snapDrawPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

    private val outerRect = RectF()
    private val indicatorRect = RectF()
    private val shadowRect = RectF()
    private val lensClipPath = Path()
    private val cornerArcRect = RectF()
    private var suppressMagnifiedOverlay = false

    init {
        orientation = HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        setWillNotDraw(false)
        clipChildren = false
        clipToPadding = false
        clipToOutline = false
        val d = resources.displayMetrics.density
        val padH = (6 * d).toInt()
        val padV = (5 * d).toInt()
        setPadding(padH, padV, padH, padV)
    }

    fun setBackdropSource(source: View?) {
        backdropSources = if (source != null) listOf(source) else emptyList()
        post { refreshFrosted() }
    }

    fun setBackdropSources(sources: List<View>) {
        backdropSources = sources
        post { refreshFrosted() }
    }

    fun requestLiveRefresh(minIntervalMs: Long = 33L) {
        if (backdropSources.isEmpty() || tokens.reduceMotion || tokens.lowRamMode) return
        val now = SystemClock.uptimeMillis()
        if (now - lastLiveRefreshMs < minIntervalMs) return
        lastLiveRefreshMs = now
        refreshFrosted(ignoreMotionGate = false)
    }

    fun refreshFrosted(ignoreMotionGate: Boolean = true) {
        if (backdropSources.isEmpty() || width <= 0 || height <= 0) return
        if (!ignoreMotionGate && tokens.reduceMotion) return
        val scale = if (tokens.lowRamMode) 0.16f else 0.25f
        val blurRadius = tokens.glass.blurRadiusDp.coerceIn(8f, 16f)
        val bmp = RealGlassBackdropEngine.captureFrostedLayers(
            context = context,
            sources = backdropSources,
            target = this,
            radius = blurRadius,
            reuseBitmap = frostedBg,
            blurScale = scale
        )
        if (bmp != null) {
            frostedBg = bmp
            invalidate()
        }
    }

    fun setTabs(
        items: List<NavTabItem>,
        selectedIndex: Int,
        newTokens: ThemeTokens,
        onSelect: (Int, NavTabItem) -> Unit
    ) {
        tokens = newTokens
        animateSlide = !newTokens.reduceMotion && newTokens.animationSpeed > 0f
        onSelectListener = onSelect
        currentItems = items
        activeIndex = selectedIndex.coerceIn(0, (items.size - 1).coerceAtLeast(0))

        val d = resources.displayMetrics.density
        fun dp(v: Int): Int = (v * d).toInt()

        removeAllViews()
        val created = ArrayList<LinearLayout>(items.size)
        items.forEachIndexed { idx, item ->
            val tabBox = LinearLayout(context).apply {
                orientation = HORIZONTAL
                gravity = Gravity.CENTER
                isFocusable = true
                isClickable = true
                setPadding(dp(14), dp(7), dp(14), dp(7))
                layoutParams = LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply {
                    if (idx > 0) marginStart = dp(2)
                }
            }
            if (item.icon != null) {
                tabBox.addView(ImageView(context).apply {
                    layoutParams = LayoutParams(dp(15), dp(15)).apply { marginEnd = dp(6) }
                })
            }
            tabBox.addView(TextView(context).apply {
                text = item.label
                textSize = 13.5f
                typeface = Typeface.create(tokens.fontTypeface, Typeface.BOLD)
                maxLines = 1
            })
            tabBox.setOnFocusChangeListener { _, hasFocus ->
                if (hasFocus) {
                    glideIndicatorToIndex(idx, animate = true)
                } else if (!hasFocus()) {
                    glideIndicatorToIndex(activeIndex, animate = true)
                }
                refreshTabTextColors(if (hasFocus) idx else activeIndex, items)
            }
            tabBox.setOnClickListener {
                activeIndex = idx
                glideIndicatorToIndex(idx, animate = true)
                refreshTabTextColors(idx, items)
                onSelectListener?.invoke(idx, item)
            }
            created.add(tabBox)
            addView(tabBox)
        }
        tabViews = created
        snapshotDirty = true
        refreshTabTextColors(activeIndex, items)
        rebuildPaints()
        post { glideIndicatorToIndex(activeIndex, animate = false) }
    }

    fun setActiveIndex(index: Int, items: List<NavTabItem>) {
        if (items.isEmpty()) return
        currentItems = items
        activeIndex = index.coerceIn(0, items.lastIndex)
        refreshTabTextColors(activeIndex, items)
        post { glideIndicatorToIndex(activeIndex, animate = true) }
    }

    private fun refreshTabTextColors(highlightIdx: Int, items: List<NavTabItem>) {
        tabViews.forEachIndexed { idx, box ->
            val active = idx == highlightIdx
            val tint = if (active) {
                if (tokens.isDark) Color.WHITE else tokens.primaryTextColor
            } else {
                tokens.secondaryTextColor
            }
            val icon = items.getOrNull(idx)?.icon
            var childIdx = 0
            if (icon != null && box.childCount > 1) {
                (box.getChildAt(0) as? ImageView)?.setImageDrawable(
                    TvVectorDrawable(icon, if (active) tokens.accentColor else tint)
                )
                childIdx = 1
            }
            (box.getChildAt(childIdx) as? TextView)?.setTextColor(tint)
        }
        snapshotDirty = true
    }

    private fun ensureTabRowSnapshot() {
        if (!snapshotDirty && tabRowSnapshot != null && !tabRowSnapshot!!.isRecycled &&
            tabRowSnapshot!!.width == width && tabRowSnapshot!!.height == height
        ) {
            return
        }
        if (width <= 0 || height <= 0 || tabViews.isEmpty()) return
        val bmp = if (tabRowSnapshot != null && !tabRowSnapshot!!.isRecycled &&
            tabRowSnapshot!!.width == width && tabRowSnapshot!!.height == height
        ) {
            tabRowSnapshot!!
        } else {
            tabRowSnapshot?.recycle()
            Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        }
        val c = Canvas(bmp)
        c.drawColor(Color.TRANSPARENT, PorterDuff.Mode.CLEAR)
        suppressMagnifiedOverlay = true
        try {
            for (i in 0 until childCount) {
                val ch = getChildAt(i)
                if (ch.visibility != View.VISIBLE) continue
                c.save()
                c.translate(ch.left.toFloat(), ch.top.toFloat())
                ch.draw(c)
                c.restore()
            }
        } finally {
            suppressMagnifiedOverlay = false
        }
        tabRowSnapshot = bmp
        snapshotDirty = false
    }

    private fun glideIndicatorToIndex(idx: Int, animate: Boolean) {
        if (tabViews.isEmpty()) return
        val safeIdx = idx.coerceIn(0, tabViews.lastIndex)
        val target = tabViews[safeIdx]
        if (target.width <= 0 || target.height <= 0) return

        if (!animate || !animateSlide || indicatorRect.isEmpty) {
            stopChoreographer()
            motion.snapTo(safeIdx)
            updateIndicatorRectFromMotion()
            rebuildPaints()
            invalidate()
            return
        }

        if (!tokens.lowRamMode) {
            ensureTabRowSnapshot()
        }
        motion.moveTo(safeIdx, instant = false)
        startChoreographer()
    }

    private fun startChoreographer() {
        if (isChoreographerRunning || !isAttachedToWindow) return
        isChoreographerRunning = true
        lastFrameNanos = 0L
        Choreographer.getInstance().postFrameCallback(frameCallback)
    }

    private fun stopChoreographer() {
        if (isChoreographerRunning) {
            Choreographer.getInstance().removeFrameCallback(frameCallback)
            isChoreographerRunning = false
            lastFrameNanos = 0L
        }
    }

    private fun updateIndicatorRectFromMotion() {
        if (tabViews.isEmpty()) {
            indicatorRect.setEmpty()
            return
        }
        val pos = motion.index.coerceIn(0f, tabViews.lastIndex.toFloat())
        val lo = pos.toInt().coerceIn(0, tabViews.lastIndex)
        val hi = (lo + 1).coerceAtMost(tabViews.lastIndex)
        val frac = (pos - lo).coerceIn(0f, 1f)
        val vLo = tabViews[lo]
        val vHi = tabViews[hi]
        if (vLo.width <= 0 || vLo.height <= 0) return

        val baseL = vLo.left + (vHi.left - vLo.left) * frac
        val baseT = vLo.top + (vHi.top - vLo.top) * frac
        val baseR = vLo.right + (vHi.right - vLo.right) * frac
        val baseB = vLo.bottom + (vHi.bottom - vLo.bottom) * frac

        val cx = (baseL + baseR) * 0.5f
        val cy = (baseT + baseB) * 0.5f
        var halfW = (baseR - baseL) * 0.5f
        var halfH = (baseB - baseT) * 0.5f

        val d = resources.displayMetrics.density
        halfW += LiquidPillMotion.PILL_GROW_WIDTH_DP * d * motion.liftX * 0.5f
        halfH += LiquidPillMotion.PILL_GROW_HEIGHT_DP * d * motion.liftY * 0.5f

        val sq = motion.squashDeviation
        halfW *= (1f + sq)
        halfH *= (1f - sq * 0.65f)

        indicatorRect.set(cx - halfW, cy - halfH, cx + halfW, cy + halfH)
    }

    private fun rebuildPaints() {
        val d = resources.displayMetrics.density
        // Neutral frosted glass surface: #121212 @ 40% (dark) / #FAFAFA @ 40% (light)
        bgPaint.color = if (tokens.isDark) Color.argb(102, 18, 18, 18) else Color.argb(102, 250, 250, 250)

        // Razor-thin 0.5 dp directional hairline rim (10% base + 45-degree specular catchlight)
        rimPaint.strokeWidth = 0.5f * d
        if (width > 0 && height > 0) {
            val baseA = if (tokens.isDark) 26 else 64
            val specA = if (tokens.isDark) 136 else 220
            rimPaint.shader = SweepGradient(
                width * 0.5f,
                height * 0.5f,
                intArrayOf(
                    Color.argb(baseA, 255, 255, 255),
                    Color.argb((specA * 0.72f).toInt(), 255, 255, 255),
                    Color.argb(baseA, 255, 255, 255),
                    Color.argb(baseA, 255, 255, 255),
                    Color.argb(specA, 255, 255, 255),
                    Color.argb(baseA, 255, 255, 255),
                    Color.argb(baseA, 255, 255, 255)
                ),
                null
            )
        }

        // Flat resting active tab indicator — NO heavy border: 14% white (dark) / 50% white (light)
        restingPillPaint.color = if (tokens.isDark) Color.argb(36, 255, 255, 255) else Color.argb(128, 255, 255, 255)

        lensRimPaint.strokeWidth = 0.7f * d
        prismRedPaint.strokeWidth = 1.0f * d
        prismCyanPaint.strokeWidth = 1.0f * d
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        snapshotDirty = true
        rebuildPaints()
        post {
            refreshFrosted()
            glideIndicatorToIndex(activeIndex, animate = false)
        }
    }

    override fun onDetachedFromWindow() {
        stopChoreographer()
        frostedBg?.recycle()
        frostedBg = null
        tabRowSnapshot?.recycle()
        tabRowSnapshot = null
        super.onDetachedFromWindow()
    }

    override fun onDraw(canvas: Canvas) {
        if (width <= 0 || height <= 0) return
        val d = resources.displayMetrics.density
        val pad = 0.35f * d
        outerRect.set(pad, pad, width - pad, height - pad)
        val outerR = outerRect.height() * 0.5f

        val blurred = frostedBg
        if (blurred != null && !blurred.isRecycled) {
            RealGlassBackdropEngine.drawRoundedBitmap(canvas, blurred, outerRect, outerR, alpha = 232)
        }

        canvas.drawRoundRect(outerRect, outerR, outerR, bgPaint)
        canvas.drawRoundRect(outerRect, outerR, outerR, rimPaint)

        // Flat resting indicator fades smoothly into the lifted lens pill mid-flight
        val gp = motion.glassPresence
        if (!indicatorRect.isEmpty && gp < 0.98f) {
            val ir = indicatorRect.height() * 0.5f
            val baseA = if (tokens.isDark) 36f else 128f
            restingPillPaint.alpha = (baseA * (1f - gp * 0.75f)).toInt().coerceIn(0, 255)
            canvas.drawRoundRect(indicatorRect, ir, ir, restingPillPaint)
        }
        super.onDraw(canvas)
    }

    override fun dispatchDraw(canvas: Canvas) {
        super.dispatchDraw(canvas)
        if (suppressMagnifiedOverlay || indicatorRect.isEmpty) return
        val gp = motion.glassPresence
        if (gp <= 0.02f) return

        val d = resources.displayMetrics.density
        val ir = (indicatorRect.height() * 0.5f).coerceAtLeast(1f)

        // Soft floating elevation drop shadow underneath the lifted lens
        shadowRect.set(indicatorRect.left, indicatorRect.top + 2.5f * d * gp, indicatorRect.right, indicatorRect.bottom + 4.5f * d * gp)
        lensShadowPaint.color = Color.argb((70 * gp).toInt().coerceIn(0, 90), 0, 0, 0)
        canvas.drawRoundRect(shadowRect, ir, ir, lensShadowPaint)

        lensClipPath.reset()
        lensClipPath.addRoundRect(indicatorRect, ir, ir, Path.Direction.CW)

        canvas.save()
        canvas.clipPath(lensClipPath)

        // Optical magnification of tab icons/labels inside the lifted pill (1.075x zoom, API 24+ safe)
        val snap = tabRowSnapshot
        if (snap != null && !snap.isRecycled) {
            // Paint frosted lens base inside the dome first so magnified icons never double-ghost
            val blurred = frostedBg
            if (blurred != null && !blurred.isRecycled) {
                RealGlassBackdropEngine.drawRoundedBitmap(canvas, blurred, outerRect, outerRect.height() * 0.5f, alpha = (210 * gp).toInt().coerceIn(0, 220))
            }
            bgPaint.alpha = (118 * gp).toInt().coerceIn(0, 130)
            canvas.drawRoundRect(indicatorRect, ir, ir, bgPaint)
            bgPaint.alpha = 102

            val cx = indicatorRect.centerX()
            val cy = indicatorRect.centerY()
            val zoom = 1f + 0.075f * gp
            canvas.save()
            canvas.scale(zoom, zoom, cx, cy)
            snapDrawPaint.alpha = (235 * gp).toInt().coerceIn(0, 245)
            canvas.drawBitmap(snap, 0f, 0f, snapDrawPaint)
            canvas.restore()
        }

        // Translucent crystal tint inside lifted lens
        lensFillPaint.color = if (tokens.isDark) {
            Color.argb((38 * gp).toInt().coerceIn(0, 60), 255, 255, 255)
        } else {
            Color.argb((84 * gp).toInt().coerceIn(0, 120), 255, 255, 255)
        }
        canvas.drawRoundRect(indicatorRect, ir, ir, lensFillPaint)

        // Soft curved dome specular sheen at top of the lifted glass pill
        val domeR = indicatorRect.width().coerceAtLeast(indicatorRect.height()) * 0.72f
        lensDomePaint.shader = RadialGradient(
            indicatorRect.left + indicatorRect.width() * 0.32f,
            indicatorRect.top - indicatorRect.height() * 0.1f,
            domeR,
            intArrayOf(
                Color.argb((88 * gp).toInt().coerceIn(0, 110), 255, 255, 255),
                Color.argb((22 * gp).toInt().coerceIn(0, 40), 255, 255, 255),
                Color.TRANSPARENT
            ),
            floatArrayOf(0f, 0.45f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawRoundRect(indicatorRect, ir, ir, lensDomePaint)
        canvas.restore()

        // Subtle corner-only chromatic dispersion fringe (warm red top-left / cool cyan bottom-right)
        val dispFactor = tokens.glass.chromaticDispersion.coerceIn(0.15f, 1f) * gp
        val rimInset = 0.4f * d
        val arcW = ir * 2f - rimInset * 2f
        if (arcW > 4f && dispFactor > 0.05f) {
            prismRedPaint.color = Color.argb((125 * dispFactor).toInt().coerceIn(0, 160), 255, 92, 112)
            cornerArcRect.set(indicatorRect.left + rimInset, indicatorRect.top + rimInset, indicatorRect.left + rimInset + arcW, indicatorRect.top + rimInset + arcW)
            canvas.drawArc(cornerArcRect, 188f, 64f, false, prismRedPaint)

            prismCyanPaint.color = Color.argb((125 * dispFactor).toInt().coerceIn(0, 160), 64, 212, 255)
            cornerArcRect.set(indicatorRect.right - rimInset - arcW, indicatorRect.bottom - rimInset - arcW, indicatorRect.right - rimInset, indicatorRect.bottom - rimInset)
            canvas.drawArc(cornerArcRect, 8f, 64f, false, prismCyanPaint)
        }

        // Crisp 45-degree specular hairline around the lifted lens pill
        lensRimPaint.shader = SweepGradient(
            indicatorRect.centerX(),
            indicatorRect.centerY(),
            intArrayOf(
                Color.argb((38 * gp).toInt(), 255, 255, 255),
                Color.argb((170 * gp).toInt(), 255, 255, 255),
                Color.argb((42 * gp).toInt(), 255, 255, 255),
                Color.argb((32 * gp).toInt(), 255, 255, 255),
                Color.argb((215 * gp).toInt(), 255, 255, 255),
                Color.argb((48 * gp).toInt(), 255, 255, 255),
                Color.argb((38 * gp).toInt(), 255, 255, 255)
            ),
            null
        )
        canvas.drawRoundRect(indicatorRect, ir, ir, lensRimPaint)
    }
}

data class DrawerActionItem(
    val title: String,
    val subtitle: String = "",
    val icon: TvIconKind? = null,
    val selected: Boolean = false,
    val destructive: Boolean = false,
    val keepOpenOnClick: Boolean = false,
    val onClick: () -> Unit
)

/**
 * Slides open an Apple TV Liquid Glass side sheet or glass confirmation prompt inside [hostFrame],
 * preserving D-pad focus trapping and smooth entrance/exit transitions.
 */
class GlassSideDrawerHost(
    private val hostFrame: FrameLayout,
    private val backgroundContent: ViewGroup
) {
    private var currentOverlay: View? = null
    private var currentFrostedScrimBmp: Bitmap? = null
    private var restoreFocusRef: java.lang.ref.WeakReference<View>? = null

    fun isOpen(): Boolean = currentOverlay != null

    fun getActiveOverlay(): View? = currentOverlay

    private fun capturePreviousFocus() {
        val current = hostFrame.rootView?.findFocus()
        if (current != null && currentOverlay == null) {
            restoreFocusRef = java.lang.ref.WeakReference(current)
        }
    }

    fun dismiss() {
        val overlay = currentOverlay ?: return
        currentOverlay = null
        val bmp = currentFrostedScrimBmp
        currentFrostedScrimBmp = null
        backgroundContent.descendantFocusability = ViewGroup.FOCUS_BEFORE_DESCENDANTS
        val toRestore = restoreFocusRef?.get()
        restoreFocusRef = null
        if (toRestore != null && toRestore.isAttachedToWindow && toRestore.isShown) {
            toRestore.post { toRestore.requestFocus() }
        }
        overlay.animate().cancel()
        overlay.animate()
            .alpha(0f)
            .setDuration(125L)
            .withEndAction {
                if (overlay.parent == hostFrame) {
                    hostFrame.removeView(overlay)
                }
                bmp?.recycle()
            }
            .start()
    }

    private fun dismissImmediate() {
        currentOverlay?.let {
            it.animate().cancel()
            if (it.parent == hostFrame) hostFrame.removeView(it)
        }
        currentOverlay = null
        currentFrostedScrimBmp?.recycle()
        currentFrostedScrimBmp = null
        backgroundContent.descendantFocusability = ViewGroup.FOCUS_BEFORE_DESCENDANTS
    }

    private fun createFrostedScrim(context: Context, tokens: ThemeTokens): FrameLayout {
        val scrim = FrameLayout(context).apply {
            isClickable = true
            setOnClickListener { dismiss() }
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        }
        val blurBmp = if (!tokens.reduceMotion) {
            RealGlassBackdropEngine.captureFullScreenFrosted(context, hostFrame, radius = 22f)
        } else {
            null
        }
        if (blurBmp != null) {
            currentFrostedScrimBmp = blurBmp
            scrim.addView(ImageView(context).apply {
                scaleType = ImageView.ScaleType.FIT_XY
                setImageBitmap(blurBmp)
                layoutParams = FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
                )
            })
        }
        scrim.addView(View(context).apply {
            setBackgroundColor(
                if (blurBmp != null) Color.argb(if (tokens.isDark) 74 else 48, 4, 7, 16)
                else Color.argb(165, 3, 5, 12)
            )
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        })
        return scrim
    }

    private fun styleGlassPanelShell(card: LiquidGlassCardView, tokens: ThemeTokens) {
        card.setInteractiveGlass(false)
        card.setAlwaysHighlightGlass(true)
        card.setGlassBodyAlpha(if (tokens.isDark) 118 else 148)
        card.post {
            val fullBmp = currentFrostedScrimBmp ?: return@post
            if (fullBmp.isRecycled || hostFrame.width <= 0 || hostFrame.height <= 0 || card.width <= 0 || card.height <= 0) {
                return@post
            }
            val x = ((card.left.toFloat() / hostFrame.width) * fullBmp.width).toInt().coerceIn(0, fullBmp.width - 1)
            val y = ((card.top.toFloat() / hostFrame.height) * fullBmp.height).toInt().coerceIn(0, fullBmp.height - 1)
            val w = ((card.width.toFloat() / hostFrame.width) * fullBmp.width).toInt().coerceIn(1, fullBmp.width - x)
            val h = ((card.height.toFloat() / hostFrame.height) * fullBmp.height).toInt().coerceIn(1, fullBmp.height - y)
            runCatching {
                val cropped = Bitmap.createBitmap(fullBmp, x, y, w, h)
                card.setPrecomputedFrostedBitmap(cropped, takeOwnership = true)
            }
        }
    }

    fun showDrawer(
        title: String,
        subtitle: String,
        tokens: ThemeTokens,
        lowRam: Boolean,
        items: List<DrawerActionItem>
    ) {
        capturePreviousFocus()
        dismissImmediate()
        val context = hostFrame.context
        val d = context.resources.displayMetrics.density
        fun dp(v: Int): Int = (v * d).toInt()

        backgroundContent.descendantFocusability = ViewGroup.FOCUS_BLOCK_DESCENDANTS
        val scrim = createFrostedScrim(context, tokens)

        val drawerCard = LiquidGlassCardView(context).apply {
            setCornerRadiusDp(26f)
            applyTheme(tokens, lowRam)
            setOnClickListener { }
            layoutParams = FrameLayout.LayoutParams(
                dp(395),
                ViewGroup.LayoutParams.MATCH_PARENT,
                Gravity.END
            ).apply {
                setMargins(dp(16), dp(18), dp(18), dp(18))
            }
            setPadding(dp(20), dp(20), dp(20), dp(18))
        }

        val col = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        }
        col.addView(TextView(context).apply {
            text = title
            textSize = 20f
            typeface = Typeface.create(tokens.fontTypeface, Typeface.BOLD)
            setTextColor(tokens.primaryTextColor)
        })
        if (subtitle.isNotBlank()) {
            col.addView(TextView(context).apply {
                text = subtitle
                textSize = 12f
                setTextColor(tokens.secondaryTextColor)
                setPadding(0, dp(2), 0, dp(12))
            })
        }

        val scroll = ScrollView(context).apply {
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                0,
                1f
            )
        }
        val listCol = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        var firstFocus: View? = null

        items.forEach { item ->
            val card = TvGlassUi.makeActionRowCard(
                context = context,
                title = item.title,
                subtitle = item.subtitle,
                iconKind = item.icon,
                selected = item.selected,
                tokens = if (item.destructive) tokens.copy(accentColor = 0xFFF43F5E.toInt()) else tokens,
                lowRam = lowRam
            ) {
                if (!item.keepOpenOnClick) dismissImmediate()
                item.onClick()
            }
            if (firstFocus == null) firstFocus = card
            listCol.addView(card)
        }

        scroll.addView(listCol)
        col.addView(scroll)
        drawerCard.addView(col)
        scrim.addView(drawerCard)
        styleGlassPanelShell(drawerCard, tokens)

        attachAndAnimateDrawer(scrim, drawerCard, dp(36).toFloat(), tokens)
        firstFocus?.post { firstFocus?.requestFocus() }
    }

    fun showCustomSheet(
        widthDp: Int = 420,
        tokens: ThemeTokens,
        lowRam: Boolean,
        builder: (LinearLayout, () -> Unit) -> View?
    ) {
        capturePreviousFocus()
        dismissImmediate()
        val context = hostFrame.context
        val d = context.resources.displayMetrics.density
        fun dp(v: Int): Int = (v * d).toInt()

        backgroundContent.descendantFocusability = ViewGroup.FOCUS_BLOCK_DESCENDANTS
        val scrim = createFrostedScrim(context, tokens)

        val drawerCard = LiquidGlassCardView(context).apply {
            setCornerRadiusDp(28f)
            applyTheme(tokens, lowRam)
            setOnClickListener { }
            layoutParams = FrameLayout.LayoutParams(
                dp(widthDp),
                ViewGroup.LayoutParams.MATCH_PARENT,
                Gravity.END
            ).apply {
                setMargins(dp(16), dp(16), dp(16), dp(16))
            }
            setPadding(dp(18), dp(18), dp(18), dp(16))
        }

        val scroll = ScrollView(context).apply {
            isVerticalScrollBarEnabled = false
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        }
        val contentCol = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
        }
        val preferredFocus = builder(contentCol) { dismiss() }
        scroll.addView(contentCol)
        drawerCard.addView(scroll)
        scrim.addView(drawerCard)
        styleGlassPanelShell(drawerCard, tokens)

        attachAndAnimateDrawer(scrim, drawerCard, dp(40).toFloat(), tokens)
        preferredFocus?.post { preferredFocus.requestFocus() }
    }

    fun showConfirmDialog(
        title: String,
        message: String,
        positiveLabel: String,
        negativeLabel: String = "Cancel",
        tokens: ThemeTokens,
        lowRam: Boolean,
        onConfirm: () -> Unit
    ) {
        dismissImmediate()
        val context = hostFrame.context
        val d = context.resources.displayMetrics.density
        fun dp(v: Int): Int = (v * d).toInt()

        backgroundContent.descendantFocusability = ViewGroup.FOCUS_BLOCK_DESCENDANTS
        val scrim = createFrostedScrim(context, tokens)

        val dialogCard = LiquidGlassCardView(context).apply {
            setCornerRadiusDp(26f)
            applyTheme(tokens, lowRam)
            setOnClickListener {}
            layoutParams = FrameLayout.LayoutParams(dp(460), ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER)
            setPadding(dp(24), dp(20), dp(24), dp(20))
        }
        val col = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        col.addView(TextView(context).apply {
            text = title
            textSize = 19f
            typeface = Typeface.create(tokens.fontTypeface, Typeface.BOLD)
            setTextColor(tokens.primaryTextColor)
        })
        col.addView(TextView(context).apply {
            text = message
            textSize = 13f
            setTextColor(tokens.secondaryTextColor)
            setPadding(0, dp(8), 0, dp(16))
        })
        val btnRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.END
        }
        btnRow.addView(TvGlassUi.makeIconPill(context, negativeLabel, null, tokens, lowRam) { dismiss() })
        val confirmBtn = TvGlassUi.makeIconPill(context, positiveLabel, TvIconKind.CHECK, tokens, lowRam, highlighted = true) {
            dismissImmediate()
            onConfirm()
        }
        btnRow.addView(confirmBtn)
        col.addView(btnRow)
        dialogCard.addView(col)
        scrim.addView(dialogCard)
        styleGlassPanelShell(dialogCard, tokens)

        attachAndAnimateDrawer(scrim, dialogCard, 0f, tokens)
        confirmBtn.post { confirmBtn.requestFocus() }
    }

    fun showTextPrompt(
        title: String,
        message: String,
        initialText: String,
        hint: String,
        isPassword: Boolean = false,
        tokens: ThemeTokens,
        lowRam: Boolean,
        positiveLabel: String = "Apply",
        neutralLabel: String? = null,
        onNeutral: (() -> Unit)? = null,
        onConfirm: (String) -> Unit
    ) {
        dismissImmediate()
        val context = hostFrame.context
        val d = context.resources.displayMetrics.density
        fun dp(v: Int): Int = (v * d).toInt()

        backgroundContent.descendantFocusability = ViewGroup.FOCUS_BLOCK_DESCENDANTS
        val scrim = createFrostedScrim(context, tokens)

        val dialogCard = LiquidGlassCardView(context).apply {
            setCornerRadiusDp(26f)
            applyTheme(tokens, lowRam)
            setOnClickListener {}
            layoutParams = FrameLayout.LayoutParams(dp(450), ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER)
            setPadding(dp(24), dp(20), dp(24), dp(20))
        }

        val col = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        col.addView(TextView(context).apply {
            text = title
            textSize = 19f
            typeface = Typeface.create(tokens.fontTypeface, Typeface.BOLD)
            setTextColor(tokens.primaryTextColor)
        })
        if (message.isNotBlank()) {
            col.addView(TextView(context).apply {
                text = message
                textSize = 12.5f
                setTextColor(tokens.secondaryTextColor)
                setPadding(0, dp(4), 0, dp(10))
            })
        }

        val input = EditText(context).apply {
            this.hint = hint
            setText(initialText)
            setTextColor(tokens.primaryTextColor)
            setHintTextColor(tokens.secondaryTextColor)
            textSize = 15f
            if (isPassword) {
                inputType = android.text.InputType.TYPE_CLASS_NUMBER or android.text.InputType.TYPE_NUMBER_VARIATION_PASSWORD
            }
            setPadding(dp(14), dp(10), dp(14), dp(10))
            setBackgroundColor(Color.argb(45, 255, 255, 255))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(14); topMargin = dp(6) }
        }
        col.addView(input)

        val btnRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.END
        }
        if (neutralLabel != null && onNeutral != null) {
            btnRow.addView(TvGlassUi.makeIconPill(context, neutralLabel, null, tokens, lowRam) {
                dismissImmediate()
                onNeutral()
            })
        }
        btnRow.addView(TvGlassUi.makeIconPill(context, "Cancel", null, tokens, lowRam) { dismiss() })
        btnRow.addView(TvGlassUi.makeIconPill(context, positiveLabel, TvIconKind.CHECK, tokens, lowRam, highlighted = true) {
            val txt = input.text.toString()
            dismissImmediate()
            onConfirm(txt)
        })
        col.addView(btnRow)
        dialogCard.addView(col)
        scrim.addView(dialogCard)
        styleGlassPanelShell(dialogCard, tokens)

        attachAndAnimateDrawer(scrim, dialogCard, 0f, tokens)
        input.post { input.requestFocus() }
    }

    private fun attachAndAnimateDrawer(scrim: FrameLayout, card: View, slidePx: Float, tokens: ThemeTokens) {
        scrim.alpha = 1f
        card.alpha = 1f
        hostFrame.addView(scrim)
        currentOverlay = scrim

        val toFront = ArrayList<View>()
        var glideOverlay: TvFocusGlideOverlay? = null
        for (i in 0 until hostFrame.childCount) {
            val ch = hostFrame.getChildAt(i)
            if (ch is TvFocusGlideOverlay) {
                glideOverlay = ch
                toFront.add(ch)
            } else if (ch.javaClass.simpleName == "AirMouseOverlayView") {
                toFront.add(ch)
            }
        }
        toFront.forEach { it.bringToFront() }

        var hoveredCard: View? = null
        var lastHoverTime = -1L
        var lastHoverX = -10f
        var lastHoverY = -10f
        val cachedLoc = IntArray(2)
        val cachedOverlay = glideOverlay
        scrim.setOnHoverListener { v, ev ->
            if (ev.eventTime == lastHoverTime) return@setOnHoverListener false
            when (ev.actionMasked) {
                MotionEvent.ACTION_HOVER_MOVE, MotionEvent.ACTION_HOVER_ENTER -> {
                    if (ev.actionMasked == MotionEvent.ACTION_HOVER_MOVE &&
                        kotlin.math.abs(ev.x - lastHoverX) < 3f &&
                        kotlin.math.abs(ev.y - lastHoverY) < 3f
                    ) {
                        return@setOnHoverListener false
                    }
                    lastHoverTime = ev.eventTime
                    lastHoverX = ev.x
                    lastHoverY = ev.y
                    v.getLocationInWindow(cachedLoc)
                    hoveredCard = TvHoverHitTester.updateHoverAtWindowPos(
                        scrim,
                        cachedLoc[0] + ev.x,
                        cachedLoc[1] + ev.y,
                        cachedOverlay,
                        hoveredCard
                    )
                }
                MotionEvent.ACTION_HOVER_EXIT -> {
                    lastHoverTime = ev.eventTime
                    TvHoverHitTester.clearHover(cachedOverlay, hoveredCard)
                    hoveredCard = null
                }
            }
            false
        }

        if (!tokens.reduceMotion && tokens.animationSpeed > 0f && slidePx != 0f) {
            card.translationX = slidePx
            card.post {
                glideOverlay?.syncNow()
                card.animate()
                    .translationX(0f)
                    .setInterpolator(PathInterpolator(0.22f, 1f, 0.36f, 1f))
                    .setDuration(190L)
                    .setUpdateListener { glideOverlay?.syncNow() }
                    .withEndAction { glideOverlay?.syncNow() }
                    .start()
            }
        } else {
            card.post { glideOverlay?.syncNow() }
        }
    }
}

private class GlassPillSwitchView(
    context: Context,
    @ColorInt private val accentColor: Int,
    private val animateThumb: Boolean
) : View(context) {

    private var thumbProgress = 0f
    private var animator: ValueAnimator? = null
    private val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val thumbPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
    private val rect = RectF()
    private val ease = DecelerateInterpolator(1.6f)

    fun setChecked(v: Boolean, animate: Boolean = animateThumb) {
        val target = if (v) 1f else 0f
        animator?.cancel()
        if (!animate || !isAttachedToWindow) {
            thumbProgress = target
            invalidate()
            return
        }
        animator = ValueAnimator.ofFloat(thumbProgress, target).apply {
            duration = 140L
            interpolator = ease
            addUpdateListener {
                thumbProgress = it.animatedValue as Float
                invalidate()
            }
            start()
        }
    }

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return
        val r = h * 0.5f
        rect.set(0f, 0f, w, h)

        val offA = 65; val offR = 255; val offG = 255; val offB = 255
        val onA = 255; val onR = Color.red(accentColor); val onG = Color.green(accentColor); val onB = Color.blue(accentColor)
        val t = thumbProgress.coerceIn(0f, 1f)
        trackPaint.color = Color.argb(
            (offA + (onA - offA) * t).toInt(),
            (offR + (onR - offR) * t).toInt(),
            (offG + (onG - offG) * t).toInt(),
            (offB + (onB - offB) * t).toInt()
        )
        canvas.drawRoundRect(rect, r, r, trackPaint)

        val pad = h * 0.14f
        val thumbR = r - pad
        val minCx = pad + thumbR
        val maxCx = w - pad - thumbR
        val cx = minCx + (maxCx - minCx) * t
        canvas.drawCircle(cx, r, thumbR, thumbPaint)
    }
}

private class GlassSliderTrackView(
    context: Context,
    private val min: Int,
    private val max: Int,
    private var current: Int,
    @ColorInt private val accentColor: Int
) : View(context) {

    var onTouchScrub: ((Int) -> Unit)? = null

    private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(55, 255, 255, 255) }
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = accentColor }
    private val knobPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
    private val rect = RectF()

    fun setValue(v: Int) {
        current = v.coerceIn(min, max)
        invalidate()
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (width <= 0) return false
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE -> {
                val frac = (event.x / width.toFloat()).coerceIn(0f, 1f)
                val v = min + ((max - min) * frac).toInt()
                onTouchScrub?.invoke(v)
                return true
            }
        }
        return super.onTouchEvent(event)
    }

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return
        val barH = h * 0.36f
        val top = (h - barH) * 0.5f
        val r = barH * 0.5f

        rect.set(0f, top, w, top + barH)
        canvas.drawRoundRect(rect, r, r, bgPaint)

        val span = (max - min).coerceAtLeast(1).toFloat()
        val frac = ((current - min) / span).coerceIn(0f, 1f)
        val fillX = (w * frac).coerceAtLeast(r * 2f)
        rect.set(0f, top, fillX, top + barH)
        canvas.drawRoundRect(rect, r, r, fillPaint)

        canvas.drawCircle(fillX.coerceIn(h * 0.4f, w - h * 0.4f), h * 0.5f, h * 0.36f, knobPaint)
    }
}
