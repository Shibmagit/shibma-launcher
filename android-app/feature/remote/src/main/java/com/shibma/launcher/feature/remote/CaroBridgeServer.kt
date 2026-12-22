package com.shibma.launcher.feature.remote

import android.os.Handler
import android.os.Looper
import java.io.Closeable
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetSocketAddress
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Resilient local Wi-Fi UDP input receiver for CARO TV Remote / Universal air-mouse packets.
 * - Uses SO_REUSEADDR and auto-recovers from transient Wi-Fi or socket errors instead of dying silently.
 * - Exposes live listening state for the Control Center status badge.
 */
class CaroBridgeServer(
    private val port: Int,
    private val onPacket: (CaroInputPacket) -> Unit
) : Closeable {

    private val running = AtomicBoolean(false)
    private val listening = AtomicBoolean(false)
    @Volatile
    private var socket: DatagramSocket? = null
    @Volatile
    private var thread: Thread? = null
    private val mainHandler = Handler(Looper.getMainLooper())

    fun isAlive(): Boolean = running.get() && (thread?.isAlive == true)

    fun isListening(): Boolean = running.get() && listening.get()

    fun start() {
        if (!running.compareAndSet(false, true)) return
        thread = Thread({
            val buf = ByteArray(1024)
            while (running.get()) {
                var sock: DatagramSocket? = null
                try {
                    sock = DatagramSocket(null).apply {
                        reuseAddress = true
                        bind(InetSocketAddress(port))
                    }
                    socket = sock
                    listening.set(true)
                    activeListeningPort = port
                    while (running.get() && !sock.isClosed) {
                        val pkt = DatagramPacket(buf, buf.size)
                        sock.receive(pkt)
                        val text = String(pkt.data, 0, pkt.length, Charsets.UTF_8)
                        val parsed = CaroInputPacket.fromJson(text) ?: continue
                        mainHandler.post { onPacket(parsed) }
                    }
                } catch (_: Throwable) {
                    // Transient network blip or socket reset — retry unless explicitly closed
                } finally {
                    listening.set(false)
                    if (activeListeningPort == port) activeListeningPort = -1
                    runCatching { sock?.close() }
                    if (socket === sock) socket = null
                }
                if (running.get()) {
                    try {
                        Thread.sleep(900L)
                    } catch (_: InterruptedException) {
                        break
                    }
                }
            }
        }, "Shibma-CaroBridge-$port").apply {
            isDaemon = true
            start()
        }
    }

    override fun close() {
        running.set(false)
        listening.set(false)
        if (activeListeningPort == port) activeListeningPort = -1
        runCatching { socket?.close() }
        socket = null
        runCatching { thread?.interrupt() }
        thread = null
    }

    companion object {
        @Volatile
        var activeListeningPort: Int = -1
            private set

        fun isAnyBridgeListening(): Boolean = activeListeningPort > 0
    }
}
