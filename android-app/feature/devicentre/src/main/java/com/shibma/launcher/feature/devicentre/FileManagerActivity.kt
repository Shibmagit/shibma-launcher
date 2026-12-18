package com.shibma.launcher.feature.devicentre

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Typeface
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.provider.Settings
import android.view.KeyEvent
import android.view.ViewGroup
import android.webkit.MimeTypeMap
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import com.shibma.launcher.core.design.DrawerActionItem
import com.shibma.launcher.core.design.GlassSideDrawerHost
import com.shibma.launcher.core.design.LiquidGlassBackdropView
import com.shibma.launcher.core.design.ThemeEngine
import com.shibma.launcher.core.design.ThemeTokens
import com.shibma.launcher.core.design.TvGlassUi
import com.shibma.launcher.core.design.TvIconKind
import com.shibma.launcher.core.design.WallpaperStyle
import com.shibma.launcher.core.system.DeviceInfoProvider
import com.shibma.launcher.core.system.LowRamMonitor
import com.shibma.launcher.core.system.ShibmaPrefs
import com.shibma.launcher.feature.store.ApkVerificationAndInstaller
import java.io.File
import java.util.Locale

/**
 * Glass D-pad File Manager for Internal Storage, Downloads & USB flash drives.
 * Zero plain OS popups: file options, rename & delete confirmation all use GlassSideDrawerHost.
 */
class FileManagerActivity : AppCompatActivity() {

    private lateinit var prefs: ShibmaPrefs
    private lateinit var tokens: ThemeTokens
    private var lowRam = false

    private lateinit var mainCol: LinearLayout
    private lateinit var pathView: TextView
    private lateinit var listCol: LinearLayout
    private lateinit var drawerHost: GlassSideDrawerHost
    private var currentDir: File = Environment.getExternalStorageDirectory()

    private val storagePermLauncher = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        renderDirectory()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = ShibmaPrefs(this)
        val snap = LowRamMonitor.readSnapshot(this)
        lowRam = prefs.resolveLowRamActive(snap.lowRamRecommended)
        tokens = ThemeEngine.resolve(prefs.getThemeConfig(), lowRamMode = lowRam)
        val d = resources.displayMetrics.density
        fun dp(v: Int): Int = (v * d).toInt()

        val rootFrame = FrameLayout(this)
        rootFrame.addView(LiquidGlassBackdropView(this).apply { applyTheme(tokens, lowRamMode = lowRam) })

        mainCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(26), dp(20), dp(26), dp(20))
        }

        mainCol.addView(TextView(this).apply {
            text = "Shibma File Manager"
            textSize = 24f
            typeface = Typeface.create(tokens.fontTypeface, Typeface.BOLD)
            setTextColor(tokens.primaryTextColor)
        })
        pathView = TextView(this).apply {
            textSize = 12.5f
            setTextColor(tokens.secondaryTextColor)
            setPadding(0, dp(3), 0, dp(10))
        }
        mainCol.addView(pathView)

        val quickRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(12)
            }
        }
        quickRow.addView(TvGlassUi.makeIconPill(this, "Up Folder", TvIconKind.STOCK_HOME, tokens, lowRam) {
            currentDir.parentFile?.takeIf { it.canRead() }?.let {
                currentDir = it
                renderDirectory()
            }
        })
        quickRow.addView(TvGlassUi.makeIconPill(this, "Downloads", TvIconKind.UPDATE, tokens, lowRam) {
            currentDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
            renderDirectory()
        })
        quickRow.addView(TvGlassUi.makeIconPill(this, "Internal", TvIconKind.DEVICE, tokens, lowRam) {
            currentDir = Environment.getExternalStorageDirectory()
            renderDirectory()
        })
        quickRow.addView(TvGlassUi.makeIconPill(this, "USB Drive", TvIconKind.FILE_MANAGER, tokens, lowRam, highlighted = true) {
            val usb = DeviceInfoProvider.discoverExternalMounts().firstOrNull()
            if (usb != null) {
                currentDir = File(usb.path)
                renderDirectory()
            } else {
                Toast.makeText(this, "No readable USB drive detected", Toast.LENGTH_SHORT).show()
            }
        })
        mainCol.addView(quickRow)

        val scroll = ScrollView(this).apply {
            isVerticalScrollBarEnabled = false
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f)
        }
        listCol = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        scroll.addView(listCol)
        mainCol.addView(scroll)

        rootFrame.addView(mainCol)
        drawerHost = GlassSideDrawerHost(rootFrame, mainCol)
        TvGlassUi.attachFocusOverlay(rootFrame, tokens, prefs.isFocusGlideEnabled())
        setContentView(rootFrame)

        ensureStoragePermissionAndLoad()
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (event.action == KeyEvent.ACTION_UP && event.keyCode == KeyEvent.KEYCODE_BACK) {
            if (drawerHost.isOpen()) {
                drawerHost.dismiss()
                return true
            }
            val rootDir = Environment.getExternalStorageDirectory()
            val parent = currentDir.parentFile
            if (currentDir != rootDir && parent != null && parent.canRead()) {
                currentDir = parent
                renderDirectory()
                return true
            }
        }
        return super.dispatchKeyEvent(event)
    }

    private fun ensureStoragePermissionAndLoad() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            if (!Environment.isExternalStorageManager()) {
                Toast.makeText(this, "Allow all-files access if storage folders appear empty", Toast.LENGTH_LONG).show()
                runCatching {
                    startActivity(
                        Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION).apply {
                            data = Uri.parse("package:$packageName")
                        }
                    )
                }
            }
        } else {
            val readOk = ContextCompat.checkSelfPermission(this, Manifest.permission.READ_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED
            if (!readOk) {
                storagePermLauncher.launch(arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE, Manifest.permission.WRITE_EXTERNAL_STORAGE))
                return
            }
        }
        renderDirectory()
    }

    private fun renderDirectory() {
        pathView.text = currentDir.absolutePath
        listCol.removeAllViews()

        val entries = currentDir.listFiles()?.sortedWith(compareBy({ !it.isDirectory }, { it.name.lowercase() })).orEmpty()
        if (entries.isEmpty()) {
            listCol.addView(TextView(this).apply {
                text = "Folder is empty or permission denied."
                textSize = 14f
                setTextColor(tokens.secondaryTextColor)
                setPadding(12, 32, 12, 32)
            })
            return
        }

        entries.forEach { file ->
            val meta = if (file.isDirectory) "Folder" else String.format(Locale.US, "%.2f MB", file.length() / (1024f * 1024f))
            listCol.addView(
                TvGlassUi.makeActionRowCard(
                    context = this,
                    title = file.name,
                    subtitle = meta,
                    iconKind = if (file.isDirectory) TvIconKind.FILE_MANAGER else TvIconKind.DEVICE,
                    selected = false,
                    tokens = tokens,
                    lowRam = lowRam
                ) {
                    if (file.isDirectory) {
                        currentDir = file
                        renderDirectory()
                    } else {
                        showFileActionsDrawer(file)
                    }
                }
            )
        }
    }

    private fun showFileActionsDrawer(file: File) {
        val ext = file.extension.lowercase()
        val isApk = ext == "apk"
        val isImg = ext in setOf("jpg", "jpeg", "png", "webp")
        val items = ArrayList<DrawerActionItem>()

        items.add(DrawerActionItem("Open File", "Open with system viewer", TvIconKind.LIVE_TV) { openWithSystem(file) })
        if (isApk) {
            items.add(DrawerActionItem("Verify & Install APK", "Prompt Android installer", TvIconKind.UPDATE, selected = true) {
                if (!ApkVerificationAndInstaller.canRequestPackageInstalls(this)) {
                    ApkVerificationAndInstaller.launchUnknownSourcesSettings(this)
                } else {
                    ApkVerificationAndInstaller.promptSystemInstall(this, file)
                }
            })
        }
        if (isImg) {
            items.add(DrawerActionItem("Set as Shibma Wallpaper", "Applies immediately to Home & Studio", TvIconKind.STUDIO, selected = true) {
                val next = prefs.getThemeConfig().copy(
                    wallpaperStyle = WallpaperStyle.CUSTOM_IMAGE,
                    customWallpaperUri = Uri.fromFile(file).toString()
                )
                prefs.saveThemeConfig(next)
                Toast.makeText(this, "Wallpaper applied!", Toast.LENGTH_SHORT).show()
            })
        }
        items.add(DrawerActionItem("Copy to Downloads", "", TvIconKind.FILE_MANAGER) {
            val dl = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS).apply { mkdirs() }
            runCatching { file.copyTo(File(dl, file.name), overwrite = true) }
            Toast.makeText(this, "Copied to Downloads/${file.name}", Toast.LENGTH_SHORT).show()
        })
        items.add(DrawerActionItem("Rename File", "", TvIconKind.STUDIO) {
            drawerHost.showTextPrompt(
                title = "Rename File",
                message = file.parent ?: "",
                initialText = file.name,
                hint = "New filename",
                tokens = tokens,
                lowRam = lowRam,
                positiveLabel = "Rename"
            ) { newName ->
                if (newName.isNotBlank()) {
                    file.renameTo(File(file.parentFile, newName.trim()))
                    renderDirectory()
                }
            }
        })
        items.add(DrawerActionItem("Delete File", "Permanent removal", TvIconKind.UPDATE, destructive = true) {
            file.delete()
            renderDirectory()
        })

        drawerHost.showDrawer(
            title = file.name,
            subtitle = String.format(Locale.US, "%.2f MB", file.length() / (1024f * 1024f)),
            tokens = tokens,
            lowRam = lowRam,
            items = items
        )
    }

    private fun openWithSystem(file: File) {
        runCatching {
            val uri = FileProvider.getUriForFile(this, "$packageName.fileprovider", file)
            val mime = MimeTypeMap.getSingleton().getMimeTypeFromExtension(file.extension.lowercase()) ?: "*/*"
            startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(uri, mime).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK))
        }.onFailure {
            Toast.makeText(this, "No app available to open .${file.extension}", Toast.LENGTH_SHORT).show()
        }
    }
}
