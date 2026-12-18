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
 * Renders 16:9 widescreen Smart TV app tiles:
 * - True Android TV Leanback banners when provided by the app
 * - Otherwise extracts the icon's vibrant brand color for a tinted Liquid Glass hero tile
 * - Bounded memory caches + async off-thread decoding for 1 GB RAM safety
 */
class AppTileAdapter(
    private val context: Context,
    private val appRepo: AppDiscoveryRepository,
    private val compactDockMode: Boolean,
    private var tokens: ThemeTokens,
    private var lowRamMode: Boolean,
    private var iconSizeMode: IconSizeMode,
    private var lockedPackages: Set<String>,
    private var maxIconPx: Int,
    private var iconCache: LruCache<String, Bitmap>,
    private var bannerCache: LruCache<String, Bitmap>,
    private val onAppClick: (AppEntry) -> Unit,
    private val onAppLongClick: (AppEntry) -> Unit,
    private val onAppFocused: ((AppEntry, Int?) -> Unit)? = null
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
        newLockedPackages: Set<String>
    ) {
        tokens = newTokens
        lowRamMode = isLowRam
        iconSizeMode = newIconSizeMode
        lockedPackages = newLockedPackages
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
            IconSizeMode.COMPACT -> if (compactDockMode) dp(98) else dp(108)
            IconSizeMode.MEDIUM -> if (compactDockMode) dp(116) else dp(126)
            IconSizeMode.LARGE -> if (compactDockMode) dp(134) else dp(146)
        }
        val cardW = when {
            !compactDockMode -> ViewGroup.LayoutParams.MATCH_PARENT
            iconSizeMode == IconSizeMode.COMPACT -> dp(176)
            iconSizeMode == IconSizeMode.LARGE -> dp(244)
            else -> dp(212)
        }
        val iconPx = when (iconSizeMode) {
            IconSizeMode.COMPACT -> dp(38)
            IconSizeMode.MEDIUM -> dp(46)
            IconSizeMode.LARGE -> dp(56)
        }

        val card = LiquidGlassCardView(parent.context).apply {
            isFocusable = true
            isFocusableInTouchMode = false
            isClickable = true
            layoutParams = RecyclerView.LayoutParams(cardW, widescreenH).apply {
                val m = dp(7)
                setMargins(m, m, m, m)
            }
        }

        val innerFrame = FrameLayout(parent.context).apply {
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        }

        // Full-bleed banner artwork (hidden when app has no TV banner)
        val bannerView = ImageView(parent.context).apply {
            scaleType = ImageView.ScaleType.CENTER_CROP
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            visibility = View.GONE
        }
        innerFrame.addView(bannerView)

        // Centered icon fallback container
        val iconCenterBox = FrameLayout(parent.context).apply {
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            ).apply { bottomMargin = dp(24) }
        }
        val iconView = ImageView(parent.context).apply {
            scaleType = ImageView.ScaleType.FIT_CENTER
            layoutParams = FrameLayout.LayoutParams(iconPx, iconPx, Gravity.CENTER)
        }
        iconCenterBox.addView(iconView)
        innerFrame.addView(iconCenterBox)

        // Bottom readability scrim over banner/tint
        val bottomScrim = View(parent.context).apply {
            background = GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(Color.TRANSPARENT, Color.argb(175, 4, 6, 12))
            )
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                dp(50),
                Gravity.BOTTOM
            )
        }
        innerFrame.addView(bottomScrim)

        // Top-right small status icon (Lock / TV badge)
        val badgeIcon = ImageView(parent.context).apply {
            layoutParams = FrameLayout.LayoutParams(dp(14), dp(14), Gravity.TOP or Gravity.END).apply {
                topMargin = dp(8)
                marginEnd = dp(10)
            }
            visibility = View.GONE
        }
        innerFrame.addView(badgeIcon)

        // Title + meta anchored cleanly bottom-left
        val textCol = LinearLayout(parent.context).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM
            ).apply {
                setMargins(dp(12), dp(4), dp(12), dp(9))
            }
        }
        val labelView = TextView(parent.context).apply {
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            textSize = if (iconSizeMode == IconSizeMode.LARGE) 14.5f else 13f
        }
        textCol.addView(labelView)
        innerFrame.addView(textCol)

        card.addView(innerFrame)
        return TileViewHolder(card, bannerView, iconCenterBox, iconView, badgeIcon, labelView)
    }

    override fun onBindViewHolder(holder: TileViewHolder, position: Int) {
        val app = items[position]
        holder.boundPackage = app.packageName
        holder.card.applyTheme(tokens, lowRamMode)
        holder.labelView.typeface = Typeface.create(tokens.fontTypeface, Typeface.BOLD)
        holder.labelView.text = app.label
        holder.labelView.setTextColor(Color.WHITE)

        val isLocked = app.packageName in lockedPackages
        if (isLocked) {
            holder.badgeIcon.setImageDrawable(TvVectorDrawable(TvIconKind.LOCK, tokens.accentColor))
            holder.badgeIcon.visibility = View.VISIBLE
        } else {
            holder.badgeIcon.visibility = View.GONE
        }

        holder.card.setOnClickListener { onAppClick(app) }
        holder.card.setOnLongClickListener {
            onAppLongClick(app)
            true
        }
        holder.card.setOnFocusChangeListener { _, hasFocus ->
            if (hasFocus) {
                val brand = LowRamMonitor.getCachedBrandColor(app.packageName)
                onAppFocused?.invoke(app, brand)
            }
        }

        val cachedBanner = bannerCache.get(app.packageName)
        val cachedIcon = iconCache.get(app.packageName)
        val cachedBrand = LowRamMonitor.getCachedBrandColor(app.packageName)

        if (cachedBrand != null && (cachedBanner != null || cachedIcon != null)) {
            bindVisuals(holder, cachedBanner, cachedIcon, cachedBrand)
        } else {
            holder.bannerView.visibility = View.GONE
            holder.iconCenterBox.visibility = View.VISIBLE
            holder.iconView.setImageDrawable(null)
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
            holder.iconCenterBox.visibility = View.GONE
            holder.card.setBrandTintColor(null)
        } else {
            holder.bannerView.visibility = View.GONE
            holder.iconCenterBox.visibility = View.VISIBLE
            holder.iconView.setImageBitmap(icon)
            holder.card.setBrandTintColor(brandColor)
        }
    }

    class TileViewHolder(
        val card: LiquidGlassCardView,
        val bannerView: ImageView,
        val iconCenterBox: View,
        val iconView: ImageView,
        val badgeIcon: ImageView,
        val labelView: TextView,
        var boundPackage: String = ""
    ) : RecyclerView.ViewHolder(card)
}
