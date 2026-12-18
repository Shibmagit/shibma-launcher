package com.shibma.launcher.feature.devicentre

import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.view.Gravity
import android.view.KeyEvent
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.google.zxing.BarcodeFormat
import com.google.zxing.qrcode.QRCodeWriter
import com.shibma.launcher.core.design.GlassSideDrawerHost
import com.shibma.launcher.core.design.LiquidGlassBackdropView
import com.shibma.launcher.core.design.LiquidGlassCardView
import com.shibma.launcher.core.design.ThemeEngine
import com.shibma.launcher.core.design.ThemeTokens
import com.shibma.launcher.core.design.TvGlassUi
import com.shibma.launcher.core.design.WallpaperStyle
import com.shibma.launcher.core.system.BackupRestoreManager
import com.shibma.launcher.core.system.DeviceInfoProvider
import com.shibma.launcher.core.system.LowRamMonitor
import com.shibma.launcher.core.system.ShibmaPrefs
import com.shibma.launcher.feature.store.ApkVerificationAndInstaller
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.random.Random

/**
 * Phone Companion QR Transfer Server:
 * - Active ONLY while this screen is open (zero idle RAM overhead!)
 * - Phone scans the QR code on TV and enters the 4-digit PIN to transfer APKs,
 *   wallpapers, or Launcher/Theme JSON backups directly over local Wi-Fi.
 */
class PhoneCompanionActivity : AppCompatActivity() {

    private lateinit var prefs: ShibmaPrefs
    private lateinit var tokens: ThemeTokens
    private var lowRam = false

    private val running = AtomicBoolean(false)
    private var serverSocket: ServerSocket? = null
    private lateinit var pairingPin: String
    private lateinit var logView: TextView
    private lateinit var drawerHost: GlassSideDrawerHost

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = ShibmaPrefs(this)
        val snap = LowRamMonitor.readSnapshot(this)
        lowRam = prefs.resolveLowRamActive(snap.lowRamRecommended)
        tokens = ThemeEngine.resolve(prefs.getThemeConfig(), lowRamMode = lowRam)
        val d = resources.displayMetrics.density
        fun dp(v: Int): Int = (v * d).toInt()

        pairingPin = Random.nextInt(1000, 9999).toString()
        val ip = DeviceInfoProvider.readLocalIpv4Address()
        val port = 8765
        val portalUrl = "http://$ip:$port"

        val rootFrame = FrameLayout(this)
        rootFrame.addView(LiquidGlassBackdropView(this).apply { applyTheme(tokens, lowRamMode = lowRam) })

        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(28), dp(24), dp(28), dp(24))
        }

        val qrCard = LiquidGlassCardView(this).apply {
            setCornerRadiusDp(20f)
            applyTheme(tokens, lowRam)
            layoutParams = LinearLayout.LayoutParams(dp(240), dp(240)).apply { marginEnd = dp(24) }
            setPadding(dp(16), dp(16), dp(16), dp(16))
        }
        val qrImage = ImageView(this).apply {
            setImageBitmap(generateQrBitmap(portalUrl, dp(200)))
        }
        qrCard.addView(qrImage)
        row.addView(qrCard)

        val infoCard = LiquidGlassCardView(this).apply {
            setCornerRadiusDp(20f)
            applyTheme(tokens, lowRam)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            setPadding(dp(22), dp(20), dp(22), dp(20))
        }
        val infoCol = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        infoCol.addView(TextView(this).apply {
            text = "Shibma Phone Companion"
            textSize = 22f
            typeface = tokens.fontTypeface
            setTextColor(tokens.primaryTextColor)
        })
        infoCol.addView(TextView(this).apply {
            text = "1. Scan QR or open on phone (same Wi-Fi):\n    $portalUrl\n\n2. Pairing PIN (required for uploads):  $pairingPin\n\nSupports APK transfer, Wallpapers, Theme JSON, and Full Launcher Backups with explicit TV approval."
            textSize = 14f
            setTextColor(tokens.secondaryTextColor)
            setPadding(0, dp(10), 0, dp(14))
        })
        logView = TextView(this).apply {
            text = "Server Status: Listening on $portalUrl …"
            textSize = 13f
            setTextColor(tokens.accentColor)
        }
        infoCol.addView(logView)
        infoCard.addView(infoCol)
        row.addView(infoCard)

        rootFrame.addView(row)
        drawerHost = GlassSideDrawerHost(rootFrame, row)
        TvGlassUi.attachFocusOverlay(rootFrame, tokens, prefs.isFocusGlideEnabled())
        setContentView(rootFrame)

        startHttpServer(port)
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (event.action == KeyEvent.ACTION_UP && event.keyCode == KeyEvent.KEYCODE_BACK && drawerHost.isOpen()) {
            drawerHost.dismiss()
            return true
        }
        return super.dispatchKeyEvent(event)
    }

    override fun onDestroy() {
        running.set(false)
        runCatching { serverSocket?.close() }
        serverSocket = null
        super.onDestroy()
    }

    private fun generateQrBitmap(content: String, sizePx: Int): Bitmap {
        val bits = QRCodeWriter().encode(content, BarcodeFormat.QR_CODE, sizePx, sizePx)
        val bmp = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.RGB_565)
        for (x in 0 until sizePx) {
            for (y in 0 until sizePx) {
                bmp.setPixel(x, y, if (bits[x, y]) Color.BLACK else Color.WHITE)
            }
        }
        return bmp
    }

    private fun startHttpServer(port: Int) {
        running.set(true)
        Thread({
            runCatching {
                val ss = ServerSocket(port)
                serverSocket = ss
                while (running.get()) {
                    val client = ss.accept()
                    Thread { handleClient(client) }.start()
                }
            }.onFailure { err ->
                runOnUiThread { logView.text = "Companion Server stopped: ${err.message}" }
            }
        }, "Shibma-PhoneCompanion").apply {
            isDaemon = true
            start()
        }
    }

    private fun handleClient(socket: Socket) {
        socket.use { sock ->
            val input = BufferedInputStream(sock.getInputStream())
            val out = sock.getOutputStream()

            val headerLine = readLine(input) ?: return
            val parts = headerLine.split(" ")
            val method = parts.getOrNull(0) ?: return
            val path = parts.getOrNull(1) ?: "/"

            val headers = HashMap<String, String>()
            while (true) {
                val h = readLine(input) ?: break
                if (h.isBlank()) break
                val colon = h.indexOf(':')
                if (colon > 0) headers[h.substring(0, colon).trim().lowercase()] = h.substring(colon + 1).trim()
            }

            if (method == "GET" && path == "/backup.json") {
                val json = BackupRestoreManager.exportBackupJson(prefs).toByteArray(Charsets.UTF_8)
                writeResponse(out, "200 OK", "application/json", json)
                return
            }

            if (method == "POST" && path.startsWith("/upload")) {
                val pinHeader = headers["x-shibma-pin"] ?: ""
                if (pinHeader != pairingPin) {
                    writeResponse(out, "403 Forbidden", "text/plain", "Invalid Pairing PIN".toByteArray())
                    return
                }
                val contentLength = headers["content-length"]?.toIntOrNull()?.coerceIn(0, 64 * 1024 * 1024) ?: 0
                val payload = readExactBytes(input, contentLength)
                val kind = headers["x-upload-kind"] ?: "apk"
                val fileName = (headers["x-file-name"] ?: "transfer.bin").replace(Regex("[^A-Za-z0-9._-]"), "_")

                handleUploadOnTv(kind, fileName, payload)
                writeResponse(out, "200 OK", "text/plain", "Received $fileName on TV!".toByteArray())
                return
            }

            writeResponse(out, "200 OK", "text/html; charset=utf-8", portalHtml().toByteArray(Charsets.UTF_8))
        }
    }

    private fun handleUploadOnTv(kind: String, fileName: String, bytes: ByteArray) {
        val dir = File(externalCacheDir ?: cacheDir, "companion_transfers").apply { mkdirs() }
        val file = File(dir, fileName).apply { writeBytes(bytes) }
        runOnUiThread {
            logView.text = "Received $kind: ${file.name} (${bytes.size / 1024} KB)"
            when (kind) {
                "wallpaper" -> {
                    prefs.saveThemeConfig(
                        prefs.getThemeConfig().copy(
                            wallpaperStyle = WallpaperStyle.CUSTOM_IMAGE,
                            customWallpaperUri = Uri.fromFile(file).toString()
                        )
                    )
                    Toast.makeText(this, "Wallpaper updated from Phone!", Toast.LENGTH_LONG).show()
                }
                "backup" -> {
                    runCatching {
                        BackupRestoreManager.importBackupJson(prefs, file.readText())
                        Toast.makeText(this, "Configuration restored from Phone!", Toast.LENGTH_LONG).show()
                    }.onFailure {
                        Toast.makeText(this, "Invalid backup JSON", Toast.LENGTH_SHORT).show()
                    }
                }
                else -> {
                    drawerHost.showConfirmDialog(
                        title = "Approve APK From Phone?",
                        message = "File: ${file.name} (${bytes.size / 1024} KB)\nReview permissions & install cleanly on TV?",
                        positiveLabel = "Review & Install",
                        negativeLabel = "Dismiss",
                        tokens = tokens,
                        lowRam = lowRam
                    ) {
                        if (!ApkVerificationAndInstaller.canRequestPackageInstalls(this)) {
                            ApkVerificationAndInstaller.launchUnknownSourcesSettings(this)
                        } else {
                            ApkVerificationAndInstaller.promptSystemInstall(this, file)
                        }
                    }
                }
            }
        }
    }

    private fun portalHtml(): String = """
        <!DOCTYPE html>
        <html><head><meta name="viewport" content="width=device-width,initial-scale=1">
        <title>Shibma Phone Companion</title>
        <style>
          body{font-family:sans-serif;background:#060912;color:#f8fafc;padding:20px;max-width:480px;margin:auto}
          .card{background:#121826;border:1px solid #38bdf8;border-radius:16px;padding:16px;margin-bottom:14px}
          input,select,button{width:100%;padding:10px;margin-top:8px;border-radius:10px;border:1px solid #334155;background:#0b1120;color:#fff}
          button{background:#0284c7;border:none;font-weight:bold;cursor:pointer}
        </style></head><body>
          <h2>Shibma Phone Companion</h2>
          <div class="card">
            <label>TV Pairing PIN:</label>
            <input id="pin" placeholder="Enter 4-digit PIN on TV" />
            <label>Transfer Type:</label>
            <select id="kind">
              <option value="apk">Android APK Installer</option>
              <option value="wallpaper">TV Wallpaper Image</option>
              <option value="backup">Launcher Backup / Theme JSON</option>
            </select>
            <input type="file" id="file" />
            <button onclick="sendFile()">Send to CARO / Shibma TV</button>
            <p id="status"></p>
          </div>
          <div class="card">
            <a href="/backup.json" download="shibma-launcher-backup.json" style="color:#38bdf8">Download Current Launcher Backup (.json)</a>
          </div>
          <script>
            async function sendFile(){
              const pin=document.getElementById('pin').value.trim();
              const kind=document.getElementById('kind').value;
              const f=document.getElementById('file').files[0];
              if(!f){alert('Choose a file');return;}
              document.getElementById('status').innerText='Sending...';
              const res=await fetch('/upload',{method:'POST',headers:{'X-Shibma-Pin':pin,'X-Upload-Kind':kind,'X-File-Name':f.name},body:f});
              document.getElementById('status').innerText=await res.text();
            }
          </script>
        </body></html>
    """.trimIndent()

    private fun readLine(input: InputStream): String? {
        val sb = StringBuilder()
        while (true) {
            val b = input.read()
            if (b == -1) return if (sb.isEmpty()) null else sb.toString()
            if (b == '\n'.code) return sb.toString().trimEnd('\r')
            sb.append(b.toChar())
        }
    }

    private fun readExactBytes(input: InputStream, count: Int): ByteArray {
        val out = ByteArrayOutputStream(count)
        val buf = ByteArray(8192)
        var rem = count
        while (rem > 0) {
            val n = input.read(buf, 0, minOf(buf.size, rem))
            if (n <= 0) break
            out.write(buf, 0, n)
            rem -= n
        }
        return out.toByteArray()
    }

    private fun writeResponse(out: java.io.OutputStream, status: String, contentType: String, body: ByteArray) {
        val header = "HTTP/1.1 $status\r\nContent-Type: $contentType\r\nContent-Length: ${body.size}\r\nConnection: close\r\n\r\n"
        out.write(header.toByteArray(Charsets.US_ASCII))
        out.write(body)
        out.flush()
    }
}
