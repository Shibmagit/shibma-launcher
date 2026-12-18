package com.shibma.launcher.core.design

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.text.TextUtils
import android.view.Gravity
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.annotation.ColorInt

/**
 * Reusable 10-foot Liquid Glass TV controls shared across Home, Theme Studio,
 * Shibma Store, Device Centre, File Manager & Remote Settings.
 */
object TvGlassUi {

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
            setCornerRadiusDp(20f)
            applyTheme(tokens, lowRam)
            if (highlighted) {
                setBrandTintColor(tokens.accentColor)
                setAlwaysHighlightGlass(true)
            }
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { marginEnd = dp(8) }
            setPadding(dp(14), dp(8), dp(14), dp(8))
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
        row.addView(TextView(context).apply {
            text = label
            textSize = 12.5f
            typeface = Typeface.create(tokens.fontTypeface, Typeface.BOLD)
            setTextColor(if (highlighted) tokens.accentColor else tokens.primaryTextColor)
            maxLines = 1
        })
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
        val switchView = GlassPillSwitchView(context, tokens.accentColor).apply {
            setChecked(checked)
            layoutParams = LinearLayout.LayoutParams(dp(48), dp(26))
        }

        val card = LiquidGlassCardView(context).apply {
            isFocusable = true
            isClickable = true
            setCornerRadiusDp(16f)
            applyTheme(tokens, lowRam)
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(8) }
            setPadding(dp(16), dp(12), dp(16), dp(12))
            setOnClickListener {
                checked = !checked
                switchView.setChecked(checked)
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
            textSize = 14f
            typeface = Typeface.create(tokens.fontTypeface, Typeface.BOLD)
            setTextColor(tokens.primaryTextColor)
        })
        if (subtitle.isNotBlank()) {
            textCol.addView(TextView(context).apply {
                text = subtitle
                textSize = 11.5f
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
            textSize = 13f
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
            // Allows single OK tap to step forward cleanly with wrap-around for touchless remotes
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
            textSize = 13.5f
            typeface = Typeface.create(tokens.fontTypeface, Typeface.BOLD)
            setTextColor(tokens.primaryTextColor)
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        })
        topRow.addView(readout)
        col.addView(topRow)
        col.addView(track)
        col.addView(TextView(context).apply {
            text = "◀ / ▶ Adjust"
            textSize = 10.5f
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
            setCornerRadiusDp(15f)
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
            text = title
            textSize = 14f
            typeface = Typeface.create(tokens.fontTypeface, Typeface.BOLD)
            setTextColor(if (selected) tokens.accentColor else tokens.primaryTextColor)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        })
        if (subtitle.isNotBlank()) {
            textCol.addView(TextView(context).apply {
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

/**
 * Slides open a translucent Liquid Glass side drawer on the right edge of [hostFrame],
 * trapping D-pad focus cleanly and blocking background scroll while visible.
 */
data class DrawerActionItem(
    val title: String,
    val subtitle: String = "",
    val icon: TvIconKind? = null,
    val selected: Boolean = false,
    val destructive: Boolean = false,
    val onClick: () -> Unit
)

class GlassSideDrawerHost(
    private val hostFrame: FrameLayout,
    private val backgroundContent: ViewGroup
) {
    private var currentOverlay: View? = null

    fun isOpen(): Boolean = currentOverlay != null

    fun dismiss() {
        currentOverlay?.let { hostFrame.removeView(it) }
        currentOverlay = null
        backgroundContent.descendantFocusability = ViewGroup.FOCUS_BEFORE_DESCENDANTS
    }

    fun showDrawer(
        title: String,
        subtitle: String,
        tokens: ThemeTokens,
        lowRam: Boolean,
        items: List<DrawerActionItem>
    ) {
        dismiss()
        val context = hostFrame.context
        val d = context.resources.displayMetrics.density
        fun dp(v: Int): Int = (v * d).toInt()

        backgroundContent.descendantFocusability = ViewGroup.FOCUS_BLOCK_DESCENDANTS

        val scrim = FrameLayout(context).apply {
            setBackgroundColor(Color.argb(170, 3, 5, 10))
            isClickable = true
            setOnClickListener { dismiss() }
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        }

        val drawerCard = LiquidGlassCardView(context).apply {
            setCornerRadiusDp(24f)
            applyTheme(tokens, lowRam)
            setAlwaysHighlightGlass(true)
            setOnClickListener { /* prevent scrim dismiss when tapping drawer */ }
            layoutParams = FrameLayout.LayoutParams(
                dp(390),
                ViewGroup.LayoutParams.MATCH_PARENT,
                Gravity.END
            ).apply {
                setMargins(dp(16), dp(18), dp(18), dp(18))
            }
            setPadding(dp(20), dp(20), dp(20), dp(18))
        }

        val col = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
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
                dismiss()
                item.onClick()
            }
            if (firstFocus == null) firstFocus = card
            listCol.addView(card)
        }

        scroll.addView(listCol)
        col.addView(scroll)
        drawerCard.addView(col)
        scrim.addView(drawerCard)

        if (!lowRam) {
            drawerCard.translationX = dp(44).toFloat()
            drawerCard.alpha = 0f
            drawerCard.animate().translationX(0f).alpha(1f).setDuration(190L).start()
        }

        hostFrame.addView(scrim)
        currentOverlay = scrim
        firstFocus?.post { firstFocus?.requestFocus() }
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
        dismiss()
        val context = hostFrame.context
        val d = context.resources.displayMetrics.density
        fun dp(v: Int): Int = (v * d).toInt()

        backgroundContent.descendantFocusability = ViewGroup.FOCUS_BLOCK_DESCENDANTS

        val scrim = FrameLayout(context).apply {
            setBackgroundColor(Color.argb(180, 3, 5, 10))
            isClickable = true
            setOnClickListener { dismiss() }
        }

        val dialogCard = LiquidGlassCardView(context).apply {
            setCornerRadiusDp(24f)
            applyTheme(tokens, lowRam)
            setAlwaysHighlightGlass(true)
            setOnClickListener {}
            layoutParams = FrameLayout.LayoutParams(dp(440), ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER)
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
            setPadding(dp(12), dp(10), dp(12), dp(10))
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
                dismiss()
                onNeutral()
            })
        }
        btnRow.addView(TvGlassUi.makeIconPill(context, "Cancel", null, tokens, lowRam) { dismiss() })
        btnRow.addView(TvGlassUi.makeIconPill(context, positiveLabel, TvIconKind.CHECK, tokens, lowRam, highlighted = true) {
            val txt = input.text.toString()
            dismiss()
            onConfirm(txt)
        })
        col.addView(btnRow)
        dialogCard.addView(col)
        scrim.addView(dialogCard)

        hostFrame.addView(scrim)
        currentOverlay = scrim
        input.post { input.requestFocus() }
    }
}

private class GlassPillSwitchView(
    context: Context,
    @ColorInt private val accentColor: Int
) : View(context) {

    private var checked = false
    private val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val thumbPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
    private val rect = RectF()

    fun setChecked(v: Boolean) {
        checked = v
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return
        val r = h * 0.5f
        rect.set(0f, 0f, w, h)
        trackPaint.color = if (checked) accentColor else Color.argb(65, 255, 255, 255)
        canvas.drawRoundRect(rect, r, r, trackPaint)

        val pad = h * 0.14f
        val thumbR = r - pad
        val cx = if (checked) w - pad - thumbR else pad + thumbR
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
