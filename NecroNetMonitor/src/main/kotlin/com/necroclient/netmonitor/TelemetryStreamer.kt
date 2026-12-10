package com.necroclient.netmonitor

import com.necroclient.netmonitor.NetMonitorConfig.PacketDir
import com.necroclient.netmonitor.NetMonitorConfig.StreamProtocol
import java.io.BufferedOutputStream
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.nio.charset.StandardCharsets
import java.util.Locale
import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Optional non-blocking localhost (127.0.0.1) NDJSON telemetry streamer for the local
 * Rust CLI/TUI viewer. Never blocks Netty or game ticks: overflows drop the oldest event.
 */
object TelemetryStreamer {
    private const val QUEUE_CAPACITY = 2048

    private val queue = ArrayBlockingQueue<String>(QUEUE_CAPACITY)
    private val running = AtomicBoolean(false)

    @Volatile var enabled: Boolean = false; private set
    @Volatile var protocol: StreamProtocol = StreamProtocol.UDP; private set
    @Volatile var port: Int = 25599; private set
    @Volatile var tcpConnected: Boolean = false; private set

    private var workerThread: Thread? = null
    private val loopback: InetAddress = InetAddress.getLoopbackAddress()

    @Synchronized
    fun configure(enable: Boolean, proto: StreamProtocol, targetPort: Int) {
        val clampedPort = targetPort.coerceIn(1024, 65535)
        val changed = (enabled != enable) || (protocol != proto) || (port != clampedPort)
        enabled = enable
        protocol = proto
        port = clampedPort

        if (enable && !running.get()) {
            running.set(true)
            val t = Thread(::runLoop, "NecroNetMonitor-Streamer")
            t.isDaemon = true
            t.start()
            workerThread = t
        } else if (!enable && running.get()) {
            running.set(false)
            queue.clear()
            tcpConnected = false
            workerThread?.interrupt()
            workerThread = null
        } else if (changed && enable) {
            // Wake worker to pick up protocol/port changes
            workerThread?.interrupt()
        }
    }

    fun emitPacket(tsMs: Long, dir: PacketDir, name: String, bytes: Int) {
        if (!enabled) return
        val line = "{\"type\":\"pkt\",\"ts\":$tsMs,\"dir\":\"${dir.tag}\",\"name\":\"${escapeJson(name)}\",\"bytes\":$bytes}\n"
        enqueueNonBlocking(line)
    }

    fun emitMetrics(tsMs: Long, m: NetTelemetryCollector.MetricsSnapshot) {
        if (!enabled) return
        val b = m.bungee
        val line = String.format(
            Locale.US,
            "{\"type\":\"metrics\",\"ts\":%d,\"tps\":%.2f,\"mspt\":%.2f,\"jitter\":%.2f,\"ping\":%d,\"in_bps\":%.1f,\"out_bps\":%.1f,\"s2c_pps\":%.1f,\"c2s_pps\":%.1f,\"total_s2c\":%d,\"total_c2s\":%d,\"bungee_state\":\"%s\",\"proto_phase\":\"%s\",\"server_brand\":\"%s\",\"switches\":%d,\"last_switch_ms\":%d}\n",
            tsMs, m.tps, m.msptEst, m.tickJitterMs, m.pingMs,
            m.inBytesPerSec, m.outBytesPerSec, m.s2cPps, m.c2sPps, m.totalS2C, m.totalC2S,
            escapeJson(b.state.label), escapeJson(b.protocolPhase), escapeJson(b.serverBrand),
            b.switchCount, b.lastSwitchMs
        )
        enqueueNonBlocking(line)
    }

    fun emitBungeeState(tsMs: Long, b: NetTelemetryCollector.BungeeSnapshot) {
        if (!enabled) return
        val line = String.format(
            Locale.US,
            "{\"type\":\"bungee\",\"ts\":%d,\"state\":\"%s\",\"proto\":\"%s\",\"brand\":\"%s\",\"channel\":\"%s\",\"switches\":%d,\"switch_ms\":%d}\n",
            tsMs, escapeJson(b.state.label), escapeJson(b.protocolPhase),
            escapeJson(b.serverBrand), escapeJson(b.lastPluginChannel),
            b.switchCount, b.lastSwitchMs
        )
        enqueueNonBlocking(line)
    }

    private fun enqueueNonBlocking(line: String) {
        if (!queue.offer(line)) {
            queue.poll()
            queue.offer(line)
        }
    }

    private fun runLoop() {
        var udpSocket: DatagramSocket? = null
        var tcpSocket: Socket? = null
        var tcpOut: BufferedOutputStream? = null
        var activePort = port
        var activeProto = protocol
        var lastTcpAttemptMs = 0L

        fun closeAll() {
            runCatching { udpSocket?.close() }
            runCatching { tcpOut?.close() }
            runCatching { tcpSocket?.close() }
            udpSocket = null
            tcpOut = null
            tcpSocket = null
            tcpConnected = false
        }

        try {
            while (running.get() && enabled) {
                if (activePort != port || activeProto != protocol) {
                    closeAll()
                    activePort = port
                    activeProto = protocol
                }

                val msg = try {
                    queue.poll(200L, TimeUnit.MILLISECONDS)
                } catch (_: InterruptedException) {
                    continue
                } ?: continue

                val payload = msg.toByteArray(StandardCharsets.UTF_8)

                when (activeProto) {
                    StreamProtocol.UDP -> {
                        try {
                            if (udpSocket == null || udpSocket!!.isClosed) {
                                udpSocket = DatagramSocket()
                            }
                            val packet = DatagramPacket(payload, payload.size, loopback, activePort)
                            udpSocket!!.send(packet)
                        } catch (_: Exception) {
                            runCatching { udpSocket?.close() }
                            udpSocket = null
                        }
                    }

                    StreamProtocol.TCP -> {
                        val now = System.currentTimeMillis()
                        if (tcpOut == null) {
                            if (now - lastTcpAttemptMs < 1500L) continue
                            lastTcpAttemptMs = now
                            try {
                                val sock = Socket()
                                sock.tcpNoDelay = true
                                sock.connect(InetSocketAddress(loopback, activePort), 250)
                                tcpSocket = sock
                                tcpOut = BufferedOutputStream(sock.getOutputStream(), 8192)
                                tcpConnected = true
                            } catch (_: Exception) {
                                tcpConnected = false
                                continue
                            }
                        }
                        try {
                            tcpOut!!.write(payload)
                            if (queue.isEmpty()) {
                                tcpOut!!.flush()
                            }
                        } catch (_: Exception) {
                            runCatching { tcpOut?.close() }
                            runCatching { tcpSocket?.close() }
                            tcpOut = null
                            tcpSocket = null
                            tcpConnected = false
                        }
                    }
                }
            }
        } finally {
            closeAll()
        }
    }

    private fun escapeJson(s: String): String {
        val sb = StringBuilder(s.length)
        for (c in s) {
            when (c) {
                '"' -> sb.append("\\\"")
                '\\' -> sb.append("\\\\")
                '\n' -> sb.append("\\n")
                '\r' -> sb.append("\\r")
                else -> if (c.code >= 0x20) sb.append(c)
            }
        }
        return sb.toString()
    }
}
