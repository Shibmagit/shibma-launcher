package com.shibma.launcher.feature.home

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.text.TextUtils
import android.util.LruCache
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.annotation.ColorInt
import androidx.core.graphics.ColorUtils
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.RecyclerView
import com.shibma.launcher.core.design.LiquidGlassCardView
import com.shibma.launcher.core.design.ThemeTokens
import com.shibma.launcher.core.design.TvIconKind
import com.shibma.launcher.core.design.TvVectorDrawable
import com.shibma.launcher.core.system.AppDiscoveryRepository
import com.shibma.launcher.core.system.AppEntry
import com.shibma.launcher.core.system.IconSizeMode
import com.shibma.launcher.core.system.LowRamMonitor
import java.util.concurrent.Executors

/**
 * Authentic Apple tvOS 16:9 poster & icon cards:
 * - Pure unlabelled squircle cards clipped strictly by GPU ViewOutlineProvider (zero text collision)
 * - Clean caption title rendered right below each tile that brightens smoothly on focus
 * - Dual-tone harmonious brand gradient + radial icon backlight disc for non-banner apps
 */
class AppTileAdapter(
    private val context: Context,
    private val appRepo: AppDiscoveryRepository,
    private val compactDockMode: Boolean,
    private var tokens: ThemeTokens,
    private var lowRamMode: Boolean,
    private var iconSizeMode: IconSizeMode,
    private var lockedPackages: Set<String>,
    private var pinnedPackages: Set<String> = emptySet(),
    private var maxIconPx: Int,
    private var iconCache: LruCache<String, Bitmap>,
    private var bannerCache: LruCache<String, Bitmap>,
    private val onAppClick: (AppEntry) -> Unit,
    private val onAppLongClick: (AppEntry) -> Unit,
    private val onAppFocused: ((AppEntry, Int?) -> Unit)? = null,
    private val onAppFocusedWithVisual: ((AppEntry, Bitmap?, Bitmap?, Int) -> Unit)? = null
) : RecyclerView.Adapter<AppTileAdapter.TileViewHolder>() {

    private var items: List<AppEntry> = emptyList()
    private var draggedPackage: String? = null
    private var glassOsStyle: Boolean = false
    private val meshDrawableCache = HashMap<String, GradientDrawable>()
    private var iconWellDrawableCache: GradientDrawable? = null
    private var cachedThemeSignature: Int = 0
    private val iconExecutor = Executors.newFixedThreadPool(2)
    private val mainHandler = Handler(Looper.getMainLooper())

    fun submitList(newItems: List<AppEntry>) {
        if (items.isEmpty() || newItems.isEmpty()) {
            items = newItems
            notifyDataSetChanged()
            return
        }
        val oldList = items
        val diff = DiffUtil.calculateDiff(object : DiffUtil.Callback() {
            override fun getOldListSize(): Int = oldList.size
            override fun getNewListSize(): Int = newItems.size
            override fun areItemsTheSame(oldPos: Int, newPos: Int): Boolean =
                oldList[oldPos].packageName == newItems[newPos].packageName
            override fun areContentsTheSame(oldPos: Int, newPos: Int): Boolean =
                oldList[oldPos] == newItems[newPos]
        })
        items = newItems
        diff.dispatchUpdatesTo(this)
    }

    fun currentItems(): List<AppEntry> = items

    fun setDraggedPackage(pkg: String?) {
        if (draggedPackage == pkg) return
        val prev = draggedPackage
        draggedPackage = pkg
        if (prev != null) {
            val idx = items.indexOfFirst { it.packageName == prev }
            if (idx >= 0) notifyItemChanged(idx)
        }
        if (pkg != null) {
            val idx = items.indexOfFirst { it.packageName == pkg }
            if (idx >= 0) notifyItemChanged(idx)
        }
    }

    fun updateVisuals(
        newTokens: ThemeTokens,
        isLowRam: Boolean,
        newIconSizeMode: IconSizeMode,
        newLockedPackages: Set<String>,
        newPinnedPackages: Set<String> = pinnedPackages,
        useGlassOsStyle: Boolean = glassOsStyle
    ) {
        val nextSig = computeVisualSig(newTokens, isLowRam, useGlassOsStyle)
        val visualChanged = nextSig != cachedThemeSignature ||
            newIconSizeMode != iconSizeMode ||
            newLockedPackages != lockedPackages ||
            newPinnedPackages != pinnedPackages
        tokens = newTokens
        lowRamMode = isLowRam
        iconSizeMode = newIconSizeMode
        lockedPackages = newLockedPackages
        pinnedPackages = newPinnedPackages
        glassOsStyle = useGlassOsStyle
        if (nextSig != cachedThemeSignature) {
            meshDrawableCache.clear()
            iconWellDrawableCache = null
            cachedThemeSignature = nextSig
        }
        if (visualChanged) {
            notifyDataSetChanged()
        }
    }

    private fun computeVisualSig(t: ThemeTokens, lr: Boolean, glassOs: Boolean): Int {
        var h = t.preset.hashCode()
        h = 31 * h + t.isDark.hashCode()
        h = 31 * h + t.accentColor
        h = 31 * h + lr.hashCode()
        h = 31 * h + glassOs.hashCode()
        return h
    }

    fun clearDrawableCaches() {
        meshDrawableCache.clear()
        iconWellDrawableCache = null
    }

    fun shutdown() {
        iconExecutor.shutdownNow()
    }

    override fun getItemCount(): Int = items.size

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): TileViewHolder {
        val d = parent.resources.displayMetrics.density
        fun dp(v: Int): Int = (v * d).toInt()

        val widescreenH = when (iconSizeMode) {
            IconSizeMode.COMPACT -> if (compactDockMode) dp(98) else dp(108)
            IconSizeMode.MEDIUM -> if (compactDockMode) dp(116) else dp(124)
            IconSizeMode.LARGE -> if (compactDockMode) dp(136) else dp(144)
        }
        val outerW = when {
            !compactDockMode -> ViewGroup.LayoutParams.MATCH_PARENT
            iconSizeMode == IconSizeMode.COMPACT -> dp(184)
            iconSizeMode == IconSizeMode.LARGE -> dp(252)
            else -> dp(216)
        }
        val iconPx = when (iconSizeMode) {
            IconSizeMode.COMPACT -> dp(48)
            IconSizeMode.MEDIUM -> dp(58)
            IconSizeMode.LARGE -> dp(70)
        }

        val outerCol = LinearLayout(parent.context).apply {
            orientation = LinearLayout.VERTICAL
            clipChildren = false
            clipToPadding = false
            layoutParams = RecyclerView.LayoutParams(outerW, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                val mh = dp(8)
                val mv = dp(6)
                setMargins(mh, mv, mh, dp(8))
            }
        }

        val card = LiquidGlassCardView(parent.context).apply {
            isFocusable = true
            isFocusableInTouchMode = false
            isClickable = true
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, widescreenH)
        }

        val innerFrame = FrameLayout(parent.context).apply {
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        }

        // Rich harmonious 2-tone canvas shown behind centered icon apps
        val meshBackdropView = View(parent.context).apply {
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        }
        innerFrame.addView(meshBackdropView)

        // Full-bleed HD widescreen TV banner artwork
        val bannerView = ImageView(parent.context).apply {
            scaleType = ImageView.ScaleType.CENTER_CROP
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            visibility = View.GONE
        }
        innerFrame.addView(bannerView)

        // Centered crisp icon + soft ambient disc (zero overlapping label inside tile!)
        val iconCenterBox = FrameLayout(parent.context).apply {
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        }
        val iconHaloDisc = View(parent.context).apply {
            layoutParams = FrameLayout.LayoutParams(iconPx + dp(34), iconPx + dp(34), Gravity.CENTER)
        }
        val iconView = ImageView(parent.context).apply {
            scaleType = ImageView.ScaleType.FIT_CENTER
            layoutParams = FrameLayout.LayoutParams(iconPx, iconPx, Gravity.CENTER)
        }
        iconCenterBox.addView(iconHaloDisc)
        iconCenterBox.addView(iconView)
        innerFrame.addView(iconCenterBox)

        // Small subtle corner badge (Lock / Star)
        val badgeIcon = ImageView(parent.context).apply {
            layoutParams = FrameLayout.LayoutParams(dp(14), dp(14), Gravity.TOP or Gravity.END).apply {
                topMargin = dp(8)
                marginEnd = dp(10)
            }
            visibility = View.GONE
        }
        innerFrame.addView(badgeIcon)

        card.addView(innerFrame)
        outerCol.addView(card)

        // Apple tvOS signature crisp typography cleanly below the 16:9 squircle
        val labelView = TextView(parent.context).apply {
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            gravity = Gravity.CENTER_HORIZONTAL
            textSize = if (iconSizeMode == IconSizeMode.LARGE) 14.5f else 13.5f
            setShadowLayer(1.5f, 0f, 1f, Color.argb(125, 0, 0, 0))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(6) }
        }
        outerCol.addView(labelView)

        return TileViewHolder(outerCol, card, meshBackdropView, bannerView, iconCenterBox, iconHaloDisc, iconView, badgeIcon, labelView)
    }

    override fun onBindViewHolder(holder: TileViewHolder, position: Int) {
        val app = items[position]
        holder.boundPackage = app.packageName
        holder.card.tag = app
        holder.card.applyTheme(tokens, lowRamMode)
        if (lowRamMode) {
            holder.card.elevation = 0f
            holder.card.setFocusScaleFactor(1.022f)
        }
        holder.itemView.alpha = if (draggedPackage == app.packageName) 0.42f else 1.0f
        holder.labelView.typeface = Typeface.create(tokens.fontTypeface, Typeface.NORMAL)
        holder.labelView.text = app.label
        holder.labelView.setTextColor(tokens.primaryTextColor)
        holder.labelView.alpha = if (glassOsStyle) 0f else 0.80f

        val isLocked = app.packageName in lockedPackages
        val isPinned = app.packageName in pinnedPackages
        when {
            isLocked -> {
                holder.badgeIcon.setImageDrawable(TvVectorDrawable(TvIconKind.LOCK, tokens.accentColor))
                holder.badgeIcon.visibility = View.VISIBLE
            }
            isPinned && !compactDockMode -> {
                holder.badgeIcon.setImageDrawable(TvVectorDrawable(TvIconKind.STAR, Color.argb(210, 255, 255, 255)))
                holder.badgeIcon.visibility = View.VISIBLE
            }
            else -> {
                holder.badgeIcon.visibility = View.GONE
            }
        }

        holder.card.setOnClickListener { onAppClick(app) }
        holder.card.setOnLongClickListener {
            onAppLongClick(app)
            true
        }
        val onHighlightChanged: (Boolean) -> Unit = { highlighted ->
            holder.labelView.alpha = if (highlighted) 1.0f else if (glassOsStyle) 0f else 0.80f
            holder.labelView.typeface = Typeface.create(tokens.fontTypeface, if (highlighted) Typeface.BOLD else Typeface.NORMAL)
            if (!tokens.reduceMotion && tokens.animationSpeed > 0f) {
                holder.labelView.animate()
                    .translationY(if (highlighted) 3f else 0f)
                    .setDuration(140L)
                    .start()
            }
            if (highlighted) {
                val brand = LowRamMonitor.getCachedBrandColor(app.packageName) ?: tokens.accentColor
                onAppFocused?.invoke(app, brand)
                onAppFocusedWithVisual?.invoke(app, bannerCache.get(app.packageName), iconCache.get(app.packageName), brand)
            }
        }
        holder.card.onHoverChangedListener = { hovered ->
            onHighlightChanged(hovered || holder.card.isFocused)
        }
        holder.card.setOnFocusChangeListener { _, hasFocus ->
            onHighlightChanged(hasFocus || holder.card.isPointerHovered())
        }

        val cachedBanner = bannerCache.get(app.packageName)
        val cachedIcon = iconCache.get(app.packageName)
        val cachedBrand = LowRamMonitor.getCachedBrandColor(app.packageName)

        if (cachedBrand != null && (cachedBanner != null || cachedIcon != null)) {
            bindVisuals(holder, cachedBanner, cachedIcon, cachedBrand)
        } else {
            holder.bannerView.visibility = View.GONE
            holder.meshBackdropView.visibility = View.VISIBLE
            holder.iconCenterBox.visibility = View.VISIBLE
            holder.iconView.setImageDrawable(null)
            applyBrandMesh(holder, cachedBrand ?: tokens.accentColor)
            holder.card.setBrandTintColor(cachedBrand)

            val pkg = app.packageName
            iconExecutor.execute {
                val visual = appRepo.loadTileVisual(app, lowRamMode, maxIconPx)
                visual.banner?.let { bannerCache.put(pkg, it) }
                visual.icon?.let { iconCache.put(pkg, it) }
                mainHandler.post {
                    if (holder.boundPackage == pkg) {
                        bindVisuals(holder, visual.banner, visual.icon, visual.brandColor)
                        if (holder.card.isFocused) {
                            onAppFocused?.invoke(app, visual.brandColor)
                            onAppFocusedWithVisual?.invoke(app, visual.banner, visual.icon, visual.brandColor)
                        }
                    }
                }
            }
        }
    }

    private fun bindVisuals(holder: TileViewHolder, banner: Bitmap?, icon: Bitmap?, brandColor: Int) {
        if (banner != null) {
            holder.bannerView.setImageBitmap(banner)
            holder.bannerView.visibility = View.VISIBLE
            holder.meshBackdropView.visibility = View.GONE
            holder.iconCenterBox.visibility = View.GONE
            holder.card.setBrandTintColor(null)
        } else {
            holder.bannerView.visibility = View.GONE
            holder.meshBackdropView.visibility = View.VISIBLE
            holder.iconCenterBox.visibility = View.VISIBLE
            holder.iconView.setImageBitmap(icon)
            applyBrandMesh(holder, brandColor)
            holder.card.setBrandTintColor(brandColor)
        }
    }

    private fun applyBrandMesh(holder: TileViewHolder, @ColorInt brand: Int) {
        val cacheKey = "${holder.boundPackage}_$brand"
        if (glassOsStyle) {
            val cached = meshDrawableCache[cacheKey] ?: run {
                val pastel = ColorUtils.blendARGB(brand, if (tokens.isDark) 0xFF94A3B8.toInt() else 0xFFFFFFFF.toInt(), 0.56f)
                val baseA = ColorUtils.setAlphaComponent(pastel, if (tokens.isDark) 138 else 188)
                val baseB = ColorUtils.setAlphaComponent(ColorUtils.blendARGB(pastel, 0xFF334155.toInt(), 0.30f), if (tokens.isDark) 148 else 196)
                GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(baseA, baseB)).also {
                    meshDrawableCache[cacheKey] = it
                }
            }
            holder.meshBackdropView.background = cached
            holder.iconHaloDisc.background = null
            return
        }
        val mesh = meshDrawableCache[cacheKey] ?: run {
            val topLeft = ColorUtils.blendARGB(brand, if (tokens.isDark) 0xFF202A42.toInt() else 0xFFEAF0F7.toInt(), 0.36f)
            val bottomRight = ColorUtils.blendARGB(brand, if (tokens.isDark) 0xFF0A0E1A.toInt() else 0xFFCBD5E1.toInt(), 0.68f)
            GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                intArrayOf(
                    ColorUtils.setAlphaComponent(topLeft, 162),
                    ColorUtils.setAlphaComponent(bottomRight, 188)
                )
            ).also { meshDrawableCache[cacheKey] = it }
        }
        holder.meshBackdropView.background = mesh
        val well = iconWellDrawableCache ?: run {
            val d = context.resources.displayMetrics.density
            GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                intArrayOf(
                    ColorUtils.setAlphaComponent(Color.WHITE, if (tokens.isDark) 58 else 155),
                    ColorUtils.setAlphaComponent(tokens.accentColor, if (tokens.isDark) 36 else 48),
                    ColorUtils.setAlphaComponent(Color.WHITE, if (tokens.isDark) 18 else 70)
                )
            ).apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = 18f * d
                setStroke((1.0f * d).toInt().coerceAtLeast(1), ColorUtils.setAlphaComponent(Color.WHITE, if (tokens.isDark) 128 else 205))
            }.also { iconWellDrawableCache = it }
        }
        holder.iconHaloDisc.background = well
    }

    class TileViewHolder(
        outerContainer: View,
        val card: LiquidGlassCardView,
        val meshBackdropView: View,
        val bannerView: ImageView,
        val iconCenterBox: View,
        val iconHaloDisc: View,
        val iconView: ImageView,
        val badgeIcon: ImageView,
        val labelView: TextView,
        var boundPackage: String = ""
    ) : RecyclerView.ViewHolder(outerContainer)
}
