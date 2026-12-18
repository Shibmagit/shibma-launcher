package com.shibma.launcher.feature.devicentre

import android.Manifest
import android.app.AlertDialog
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.provider.Settings
import android.view.ViewGroup
import android.webkit.MimeTypeMap
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import com.shibma.launcher.core.design.LiquidGlassBackdropView
import com.shibma.launcher.core.design.LiquidGlassCardView
import com.shibma.launcher.core.design.ThemeEngine
import com.shibma.launcher.core.design.ThemeTokens
import com.shibma.launcher.core.design.WallpaperStyle
import com.shibma.launcher.core.system.DeviceInfoProvider
import com.shibma.launcher.core.system.LowRamMonitor
import com.shibma.launcher.core.system.ShibmaPrefs
import com.shibma.launcher.feature.store.ApkVerificationAndInstaller
import java.io.File
import java.util.Locale

/**
 * Native D-pad Built-in File Manager for Internal Storage, Downloads & USB flash drives.
 * Supports APK verification/install, Wallpaper selection, Media open, Copy, Rename & Delete.
 */
class FileManagerActivity : AppCompatActivity() {

    private lateinit var prefs: ShibmaPrefs
    private lateinit var tokens: ThemeTokens
    private var lowRam = false

    private lateinit var pathView: TextView
    private lateinit var listCol: LinearLayout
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

        val mainCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(24), dp(18), dp(24), dp(18))
        }

        mainCol.addView(TextView(this).apply {
            text = "Shibma File Manager"
            textSize = 22f
            typeface = tokens.fontTypeface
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
                bottomMargin = dp(10)
            }
        }
        quickRow.addView(makeChip("Parent Up") {
            currentDir.parentFile?.takeIf { it.canRead() }?.let {
                currentDir = it
                renderDirectory()
            }
        })
        quickRow.addView(makeChip("Downloads") {
            currentDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
            renderDirectory()
        })
        quickRow.addView(makeChip("Internal Root") {
            currentDir = Environment.getExternalStorageDirectory()
            renderDirectory()
        })
        quickRow.addView(makeChip("USB Storage") {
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
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f)
        }
        listCol = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        scroll.addView(listCol)
        mainCol.addView(scroll)

        rootFrame.addView(mainCol)
        setContentView(rootFrame)

        ensureStoragePermissionAndLoad()
    }

    private fun ensureStoragePermissionAndLoad() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            if (!Environment.isExternalStorageManager()) {
                Toast.makeText(this, "Grant file access if folders appear empty", Toast.LENGTH_LONG).show()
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
        val d = resources.displayMetrics.density
        fun dp(v: Int): Int = (v * d).toInt()
        pathView.text = currentDir.absolutePath
        listCol.removeAllViews()

        val entries = currentDir.listFiles()?.sortedWith(compareBy({ !it.isDirectory }, { it.name.lowercase() })).orEmpty()
        if (entries.isEmpty()) {
            listCol.addView(TextView(this).apply {
                text = "Folder is empty or permission denied."
                textSize = 14f
                setTextColor(tokens.secondaryTextColor)
                setPadding(dp(8), dp(20), dp(8), dp(20))
            })
            return
        }

        entries.forEach { file ->
            val card = LiquidGlassCardView(this).apply {
                isFocusable = true
                isClickable = true
                setCornerRadiusDp(12f)
                applyTheme(tokens, lowRam)
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                    bottomMargin = dp(6)
                }
                setPadding(dp(14), dp(10), dp(14), dp(10))
                setOnClickListener {
                    if (file.isDirectory) {
                        currentDir = file
                        renderDirectory()
                    } else {
                        showFileActionsDialog(file)
                    }
                }
            }
            val meta = if (file.isDirectory) "[DIR]" else String.format(Locale.US, "%.2f MB", file.length() / (1024f * 1024f))
            card.addView(TextView(this).apply {
                text = "${if (file.isDirectory) "📁" else "📄"}  ${file.name}   ($meta)"
                textSize = 13.5f
                setTextColor(tokens.primaryTextColor)
            })
            listCol.addView(card)
        }
    }

    private fun showFileActionsDialog(file: File) {
        val ext = file.extension.lowercase()
        val isApk = ext == "apk"
        val isImg = ext in setOf("jpg", "jpeg", "png", "webp")
        val actions = ArrayList<String>().apply {
            add("Open")
            if (isApk) add("Verify & Install APK")
            if (isImg) add("Set as Shibma Wallpaper")
            add("Copy to Downloads")
            add("Rename")
            add("Delete")
        }

        AlertDialog.Builder(this)
            .setTitle(file.name)
            .setItems(actions.toTypedArray()) { _, which ->
                when (actions[which]) {
                    "Open" -> openWithSystem(file)
                    "Verify & Install APK" -> {
                        if (!ApkVerificationAndInstaller.canRequestPackageInstalls(this)) {
                            ApkVerificationAndInstaller.launchUnknownSourcesSettings(this)
                        } else {
                            ApkVerificationAndInstaller.promptSystemInstall(this, file)
                        }
                    }
                    "Set as Shibma Wallpaper" -> {
                        val next = prefs.getThemeConfig().copy(
                            wallpaperStyle = WallpaperStyle.CUSTOM_IMAGE,
                            customWallpaperUri = Uri.fromFile(file).toString()
                        )
                        prefs.saveThemeConfig(next)
                        Toast.makeText(this, "Wallpaper set! Return Home to view.", Toast.LENGTH_SHORT).show()
                    }
                    "Copy to Downloads" -> {
                        val dl = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS).apply { mkdirs() }
                        val dest = File(dl, file.name)
                        runCatching { file.copyTo(dest, overwrite = true) }
                        Toast.makeText(this, "Copied to Downloads/${file.name}", Toast.LENGTH_SHORT).show()
                    }
                    "Rename" -> {
                        val et = EditText(this).apply { setText(file.name) }
                        AlertDialog.Builder(this)
                            .setTitle("Rename File")
                            .setView(et)
                            .setPositiveButton("Save") { _, _ ->
                                val newName = et.text.toString().trim()
                                if (newName.isNotBlank()) {
                                    file.renameTo(File(file.parentFile, newName))
                                    renderDirectory()
                                }
                            }
                            .setNegativeButton("Cancel", null)
                            .show()
                    }
                    "Delete" -> {
                        AlertDialog.Builder(this)
                            .setTitle("Delete ${file.name}?")
                            .setPositiveButton("Delete") { _, _ ->
                                file.delete()
                                renderDirectory()
                            }
                            .setNegativeButton("Cancel", null)
                            .show()
                    }
                }
            }
            .show()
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

    private fun makeChip(label: String, onClick: () -> Unit): LiquidGlassCardView {
        val d = resources.displayMetrics.density
        return LiquidGlassCardView(this).apply {
            isFocusable = true
            isClickable = true
            setCornerRadiusDp(10f)
            applyTheme(tokens, lowRam)
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = (6 * d).toInt() }
            setPadding((10 * d).toInt(), (8 * d).toInt(), (10 * d).toInt(), (8 * d).toInt())
            setOnClickListener { onClick() }
            addView(TextView(context).apply {
                text = label
                textSize = 12f
                setTextColor(tokens.accentColor)
            })
        }
    }
}
