package com.shibma.launcher.feature.remote

import android.os.Handler
import android.os.Looper
import java.io.Closeable
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Optional local Wi-Fi UDP input receiver for CARO TV Remote air-mouse packets.
 * Off by default so idle launcher resource consumption stays minimal.
 */
class CaroBridgeServer(
    private val port: Int,
    private val onPacket: (CaroInputPacket) -> Unit
) : Closeable {

    private val running = AtomicBoolean(false)
    private var socket: DatagramSocket? = null
    private var thread: Thread? = null
    private val mainHandler = Handler(Looper.getMainLooper())

    fun start() {
        if (!running.compareAndSet(false, true)) return
        thread = Thread({
            runCatching {
                val sock = DatagramSocket(port)
                socket = sock
                val buf = ByteArray(1024)
                while (running.get()) {
                    val pkt = DatagramPacket(buf, buf.size)
                    sock.receive(pkt)
                    val text = String(pkt.data, 0, pkt.length, Charsets.UTF_8)
                    val parsed = CaroInputPacket.fromJson(text) ?: continue
                    mainHandler.post { onPacket(parsed) }
                }
            }
        }, "Shibma-CaroBridge").apply {
            isDaemon = true
            start()
        }
    }

    override fun close() {
        running.set(false)
        runCatching { socket?.close() }
        socket = null
        thread = null
    }
}
