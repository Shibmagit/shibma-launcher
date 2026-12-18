package com.shibma.launcher.feature.home

import android.content.Context
import android.graphics.Bitmap
import android.os.Handler
import android.os.Looper
import android.text.TextUtils
import android.util.LruCache
import android.view.Gravity
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.shibma.launcher.core.design.LiquidGlassCardView
import com.shibma.launcher.core.design.ThemeTokens
import com.shibma.launcher.core.system.AppEntry
import com.shibma.launcher.core.system.IconSizeMode
import com.shibma.launcher.core.system.LowRamMonitor
import java.util.concurrent.Executors

class AppTileAdapter(
    private val context: Context,
    private val compactDockMode: Boolean,
    private var tokens: ThemeTokens,
    private var lowRamMode: Boolean,
    private var iconSizeMode: IconSizeMode,
    private var lockedPackages: Set<String>,
    private var maxIconPx: Int,
    private var iconCache: LruCache<String, Bitmap>,
    private val onAppClick: (AppEntry) -> Unit,
    private val onAppLongClick: (AppEntry) -> Unit,
    private val onAppFocused: ((AppEntry) -> Unit)? = null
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

        val tileH = if (compactDockMode) dp(iconSizeMode.tileHeightDp - 14) else dp(iconSizeMode.tileHeightDp)
        val iconPx = if (compactDockMode) dp(iconSizeMode.iconDp - 6) else dp(iconSizeMode.iconDp)

        val card = LiquidGlassCardView(parent.context).apply {
            isFocusable = true
            isFocusableInTouchMode = false
            isClickable = true
            layoutParams = RecyclerView.LayoutParams(
                if (compactDockMode) dp(136) else ViewGroup.LayoutParams.MATCH_PARENT,
                tileH
            ).apply {
                val m = dp(6)
                setMargins(m, m, m, m)
            }
            setPadding(dp(10), dp(10), dp(10), dp(10))
        }

        val inner = LinearLayout(parent.context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        }

        val iconView = ImageView(parent.context).apply {
            scaleType = ImageView.ScaleType.FIT_CENTER
            layoutParams = LinearLayout.LayoutParams(iconPx, iconPx).apply {
                bottomMargin = dp(8)
            }
        }

        val labelView = TextView(parent.context).apply {
            gravity = Gravity.CENTER
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            textSize = if (compactDockMode) 12f else 13f
        }

        inner.addView(iconView)
        inner.addView(labelView)
        card.addView(inner)
        return TileViewHolder(card, iconView, labelView)
    }

    override fun onBindViewHolder(holder: TileViewHolder, position: Int) {
        val app = items[position]
        holder.boundPackage = app.packageName
        holder.card.applyTheme(tokens, lowRamMode)
        holder.labelView.typeface = tokens.fontTypeface
        holder.labelView.text = if (app.packageName in lockedPackages) "🔒 ${app.label}" else app.label
        holder.labelView.setTextColor(tokens.primaryTextColor)

        holder.card.setOnClickListener { onAppClick(app) }
        holder.card.setOnLongClickListener {
            onAppLongClick(app)
            true
        }
        holder.card.setOnFocusChangeListener { _, hasFocus ->
            if (hasFocus) onAppFocused?.invoke(app)
        }

        val cached = iconCache.get(app.packageName)
        if (cached != null) {
            holder.iconView.setImageBitmap(cached)
        } else {
            holder.iconView.setImageDrawable(null)
            val pkg = app.packageName
            iconExecutor.execute {
                val bmp = runCatching {
                    val drawable = context.packageManager.getApplicationIcon(pkg)
                    LowRamMonitor.toBoundedBitmap(drawable, maxIconPx)
                }.getOrNull() ?: return@execute
                iconCache.put(pkg, bmp)
                mainHandler.post {
                    if (holder.boundPackage == pkg) {
                        holder.iconView.setImageBitmap(bmp)
                    }
                }
            }
        }
    }

    class TileViewHolder(
        val card: LiquidGlassCardView,
        val iconView: ImageView,
        val labelView: TextView,
        var boundPackage: String = ""
    ) : RecyclerView.ViewHolder(card)
}
