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
 * Renders Apple tvOS-proportioned 16:9 widescreen Smart TV app cards:
 * - Full-bleed Leanback banners strictly clipped inside rounded Liquid Glass squircles
 * - Non-banner apps receive a 2-tone harmonious brand mesh + radial icon backlight disc
 * - Bounded memory caches + off-thread decoding for 1 GB RAM safety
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
    private val iconExecutor = Executors.newFixedThreadPool(2)
    private val mainHandler = Handler(Looper.getMainLooper())

    fun submitList(newItems: List<AppEntry>) {
        items = newItems
        notifyDataSetChanged()
    }

    fun updateVisuals(
        newTokens: ThemeTokens,
        isLowRam: Boolean,
        newIconSizeMode: IconSizeMode,
        newLockedPackages: Set<String>,
        newPinnedPackages: Set<String> = pinnedPackages
    ) {
        tokens = newTokens
        lowRamMode = isLowRam
        iconSizeMode = newIconSizeMode
        lockedPackages = newLockedPackages
        pinnedPackages = newPinnedPackages
        notifyDataSetChanged()
    }

    fun shutdown() {
        iconExecutor.shutdownNow()
    }

    override fun getItemCount(): Int = items.size

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): TileViewHolder {
        val d = parent.resources.displayMetrics.density
        fun dp(v: Int): Int = (v * d).toInt()

        val widescreenH = when (iconSizeMode) {
            IconSizeMode.COMPACT -> if (compactDockMode) dp(104) else dp(112)
            IconSizeMode.MEDIUM -> if (compactDockMode) dp(124) else dp(130)
            IconSizeMode.LARGE -> if (compactDockMode) dp(144) else dp(152)
        }
        val cardW = when {
            !compactDockMode -> ViewGroup.LayoutParams.MATCH_PARENT
            iconSizeMode == IconSizeMode.COMPACT -> dp(188)
            iconSizeMode == IconSizeMode.LARGE -> dp(256)
            else -> dp(224)
        }
        val iconPx = when (iconSizeMode) {
            IconSizeMode.COMPACT -> dp(42)
            IconSizeMode.MEDIUM -> dp(52)
            IconSizeMode.LARGE -> dp(64)
        }

        val card = LiquidGlassCardView(parent.context).apply {
            isFocusable = true
            isFocusableInTouchMode = false
            isClickable = true
            layoutParams = RecyclerView.LayoutParams(cardW, widescreenH).apply {
                val mh = dp(8)
                val mv = dp(8)
                setMargins(mh, mv, mh, mv)
            }
        }

        val innerFrame = FrameLayout(parent.context).apply {
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        }

        // Rich 2-tone gradient canvas shown behind non-banner app icons
        val meshBackdropView = View(parent.context).apply {
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        }
        innerFrame.addView(meshBackdropView)

        // Full-bleed TV artwork (clipped seamlessly inside LiquidGlassCardView dispatchDraw)
        val bannerView = ImageView(parent.context).apply {
            scaleType = ImageView.ScaleType.CENTER_CROP
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            visibility = View.GONE
        }
        innerFrame.addView(bannerView)

        // Centered Apple TV-style icon presentation with radial ambient backlight disc
        val iconCenterBox = FrameLayout(parent.context).apply {
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            ).apply { bottomMargin = dp(22) }
        }
        val iconHaloDisc = View(parent.context).apply {
            layoutParams = FrameLayout.LayoutParams(iconPx + dp(26), iconPx + dp(26), Gravity.CENTER)
        }
        val iconView = ImageView(parent.context).apply {
            scaleType = ImageView.ScaleType.FIT_CENTER
            layoutParams = FrameLayout.LayoutParams(iconPx, iconPx, Gravity.CENTER)
        }
        iconCenterBox.addView(iconHaloDisc)
        iconCenterBox.addView(iconView)
        innerFrame.addView(iconCenterBox)

        // Subtle bottom cinematic scrim
        val bottomScrim = View(parent.context).apply {
            background = GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(Color.TRANSPARENT, Color.argb(110, 4, 6, 12), Color.argb(200, 3, 5, 10))
            )
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                dp(54),
                Gravity.BOTTOM
            )
        }
        innerFrame.addView(bottomScrim)

        // Top-right badge row (Star / Lock / TV pill)
        val badgeIcon = ImageView(parent.context).apply {
            layoutParams = FrameLayout.LayoutParams(dp(14), dp(14), Gravity.TOP or Gravity.END).apply {
                topMargin = dp(9)
                marginEnd = dp(11)
            }
            visibility = View.GONE
        }
        innerFrame.addView(badgeIcon)

        val textCol = LinearLayout(parent.context).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM
            ).apply {
                setMargins(dp(13), dp(4), dp(13), dp(10))
            }
        }
        val labelView = TextView(parent.context).apply {
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            textSize = if (iconSizeMode == IconSizeMode.LARGE) 14.5f else 13f
            setShadowLayer(4f, 0f, 1.5f, Color.argb(160, 0, 0, 0))
        }
        textCol.addView(labelView)
        innerFrame.addView(textCol)

        card.addView(innerFrame)
        return TileViewHolder(card, meshBackdropView, bannerView, iconCenterBox, iconHaloDisc, iconView, badgeIcon, labelView)
    }

    override fun onBindViewHolder(holder: TileViewHolder, position: Int) {
        val app = items[position]
        holder.boundPackage = app.packageName
        holder.card.applyTheme(tokens, lowRamMode)
        holder.labelView.typeface = Typeface.create(tokens.fontTypeface, Typeface.BOLD)
        holder.labelView.text = app.label
        holder.labelView.setTextColor(Color.WHITE)
        holder.labelView.alpha = 0.90f

        val isLocked = app.packageName in lockedPackages
        val isPinned = app.packageName in pinnedPackages
        when {
            isLocked -> {
                holder.badgeIcon.setImageDrawable(TvVectorDrawable(TvIconKind.LOCK, tokens.accentColor))
                holder.badgeIcon.visibility = View.VISIBLE
            }
            isPinned && !compactDockMode -> {
                holder.badgeIcon.setImageDrawable(TvVectorDrawable(TvIconKind.STAR, tokens.accentColor))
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
        holder.card.setOnFocusChangeListener { _, hasFocus ->
            holder.labelView.alpha = if (hasFocus) 1.0f else 0.88f
            if (hasFocus) {
                val brand = LowRamMonitor.getCachedBrandColor(app.packageName) ?: tokens.accentColor
                onAppFocused?.invoke(app, brand)
                onAppFocusedWithVisual?.invoke(app, bannerCache.get(app.packageName), iconCache.get(app.packageName), brand)
            }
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
        val topLeft = ColorUtils.blendARGB(brand, if (tokens.isDark) 0xFF141B2D.toInt() else 0xFFE2E8F0.toInt(), 0.36f)
        val bottomRight = ColorUtils.blendARGB(brand, if (tokens.isDark) 0xFF060913.toInt() else 0xFFCBD5E1.toInt(), 0.68f)
        holder.meshBackdropView.background = GradientDrawable(
            GradientDrawable.Orientation.TL_BR,
            intArrayOf(
                ColorUtils.setAlphaComponent(topLeft, 195),
                ColorUtils.setAlphaComponent(bottomRight, 225)
            )
        )
        val d = context.resources.displayMetrics.density
        val haloBg = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            gradientType = GradientDrawable.RADIAL_GRADIENT
            gradientRadius = 38f * d
            colors = intArrayOf(
                ColorUtils.setAlphaComponent(Color.WHITE, if (tokens.isDark) 58 else 145),
                ColorUtils.setAlphaComponent(brand, if (tokens.isDark) 74 else 90),
                Color.TRANSPARENT
            )
        }
        holder.iconHaloDisc.background = haloBg
    }

    class TileViewHolder(
        val card: LiquidGlassCardView,
        val meshBackdropView: View,
        val bannerView: ImageView,
        val iconCenterBox: View,
        val iconHaloDisc: View,
        val iconView: ImageView,
        val badgeIcon: ImageView,
        val labelView: TextView,
        var boundPackage: String = ""
    ) : RecyclerView.ViewHolder(card)
}
