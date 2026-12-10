package com.necroclient.netmonitor

import com.necroclient.netmonitor.NetMonitorConfig.PacketDir
import net.minecraft.client.Minecraft
import net.minecraft.network.protocol.Packet
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket
import net.minecraft.network.protocol.common.ClientboundKeepAlivePacket
import net.minecraft.network.protocol.common.ServerboundKeepAlivePacket
import net.minecraft.network.protocol.common.custom.BrandPayload
import net.minecraft.network.protocol.game.ClientboundLoginPacket
import net.minecraft.network.protocol.game.ClientboundPlayerPositionPacket
import net.minecraft.network.protocol.game.ClientboundRespawnPacket
import net.minecraft.network.protocol.game.ClientboundSetTimePacket
import net.minecraft.network.protocol.game.ClientboundStartConfigurationPacket
import java.util.ArrayDeque
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.atomic.LongAdder
import kotlin.math.abs
import kotlin.math.sqrt

/**
 * Thread-safe, read-only network telemetry collector with BungeeCord/proxy state tracking.
 */
object NetTelemetryCollector {
    const val HISTORY_SIZE = 60 // 60 samples @ 2Hz = 30 seconds
    private const val RECENT_FEED_CAPACITY = 48
    private const val TPS_WINDOW_SIZE = 20

    enum class BungeeState(val label: String, val colorArgb: Int) {
        OFFLINE("OFFLINE", 0xFF8FA397.toInt()),
        CONNECTING("HANDSHAKE", 0xFFFFCA28.toInt()),
        LOGIN("LOGIN", 0xFFFFCA28.toInt()),
        CONFIGURING("CONFIG", 0xFF38BDF8.toInt()),
        SERVER_SWITCH("BUNGEE SWITCH", 0xFFFF9100.toInt()),
        PROXY_READY("PROXY READY", 0xFF00E676.toInt()),
        PLAY_DIRECT("DIRECT PLAY", 0xFF69F0AE.toInt()),
    }

    data class PacketKey(val dir: PacketDir, val name: String)

    data class PacketStatSnapshot(
        val dir: PacketDir,
        val name: String,
        val totalCount: Long,
        val totalBytes: Long,
        val ratePps: Double,
        val bytesPerSec: Double,
        val lastSizeBytes: Int,
        val lastSeenMs: Long,
    )

    data class FeedEntry(
        val timestampMs: Long,
        val dir: PacketDir,
        val name: String,
        val bytes: Int,
        val ratePps: Double,
    )

    data class BungeeSnapshot(
        val state: BungeeState,
        val protocolPhase: String,
        val proxyDetected: Boolean,
        val serverBrand: String,
        val lastPluginChannel: String,
        val switchCount: Int,
        val lastSwitchMs: Long,
        val currentSwitchElapsedMs: Long,
        val proxyControlPackets: Long,
    )

    data class MetricsSnapshot(
        val tps: Double,
        val msptEst: Double,
        val tickJitterMs: Double,
        val serverStalledSec: Double,
        val pingMs: Int,
        val s2cPps: Double,
        val c2sPps: Double,
        val inBytesPerSec: Double,
        val outBytesPerSec: Double,
        val totalS2C: Long,
        val totalC2S: Long,
        val totalInBytes: Long,
        val totalOutBytes: Long,
        val bungee: BungeeSnapshot,
    )

    private class PacketBucket {
        val totalCount = LongAdder()
        val totalBytes = LongAdder()
        val windowCount = LongAdder()
        val windowBytes = LongAdder()
        @Volatile var lastSizeBytes: Int = 0
        @Volatile var lastSeenMs: Long = 0L
        @Volatile var ratePps: Double = 0.0
        @Volatile var bytesPerSec: Double = 0.0
    }

    @JvmField
    val active = AtomicBoolean(true)

    private val stats = ConcurrentHashMap<PacketKey, PacketBucket>(128)

    private val totalS2C = LongAdder()
    private val totalC2S = LongAdder()
    private val totalInBytes = LongAdder()
    private val totalOutBytes = LongAdder()

    private val windowS2C = LongAdder()
    private val windowC2S = LongAdder()
    private val windowInBytes = LongAdder()
    private val windowOutBytes = LongAdder()

    @Volatile var s2cPps: Double = 0.0; private set
    @Volatile var c2sPps: Double = 0.0; private set
    @Volatile var inBytesPerSec: Double = 0.0; private set
    @Volatile var outBytesPerSec: Double = 0.0; private set

    // BungeeCord / Proxy & Protocol state machine
    private val bungeeLock = Any()
    @Volatile var bungeeState: BungeeState = BungeeState.OFFLINE; private set
    @Volatile var protocolPhase: String = "OFFLINE"; private set
    @Volatile var proxyDetected: Boolean = false; private set
    @Volatile var serverBrand: String = "-"; private set
    @Volatile var lastPluginChannel: String = "-"; private set
    @Volatile var serverSwitchCount: Int = 0; private set
    @Volatile var lastSwitchDurationMs: Long = 0L; private set
    private var switchStartedAtMs: Long = 0L
    private var hasEnteredPlayOnce: Boolean = false
    private val proxyControlPackets = LongAdder()

    // TPS / MSPT / jitter estimator from ClientboundSetTimePacket
    private val tpsLock = Any()
    private var lastGameTime: Long = Long.MIN_VALUE
    private var lastSetTimeMs: Long = 0L
    private val tpsSamples = DoubleArray(TPS_WINDOW_SIZE)
    private val msptSamples = DoubleArray(TPS_WINDOW_SIZE)
    private val jitterSamples = DoubleArray(TPS_WINDOW_SIZE)
    private var tpsSampleCount = 0
    private var tpsSampleIdx = 0

    @Volatile var estimatedTps: Double = 20.0; private set
    @Volatile var estimatedMspt: Double = 50.0; private set
    @Volatile var tickJitterMs: Double = 0.0; private set
    @Volatile var pingMs: Int = 0; private set

    private val lastKeepAliveId = AtomicLong(Long.MIN_VALUE)
    private val lastKeepAliveRxMs = AtomicLong(0L)

    // Sparkline ring buffers
    private val historyLock = Any()
    private val inKbpsHist = DoubleArray(HISTORY_SIZE)
    private val outKbpsHist = DoubleArray(HISTORY_SIZE)
    private val ppsHist = DoubleArray(HISTORY_SIZE)
    private val tpsHist = DoubleArray(HISTORY_SIZE)
    private val pingHist = DoubleArray(HISTORY_SIZE)
    private var historyHead = 0
    private var historyCount = 0

    // Recent packet ring buffer
    private val feedLock = Any()
    private val recentFeed = ArrayDeque<FeedEntry>(RECENT_FEED_CAPACITY + 2)

    private var lastRollupMs: Long = System.currentTimeMillis()
    private var lastStreamMetricsMs: Long = System.currentTimeMillis()

    @JvmStatic
    fun onConnect() {
        val now = System.currentTimeMillis()
        synchronized(bungeeLock) {
            protocolPhase = "HANDSHAKE"
            proxyDetected = false
            serverBrand = "-"
            lastPluginChannel = "-"
            serverSwitchCount = 0
            lastSwitchDurationMs = 0L
            switchStartedAtMs = 0L
            hasEnteredPlayOnce = false
            proxyControlPackets.reset()
            transitionBungeeStateLocked(BungeeState.CONNECTING, now)
        }
    }

    @JvmStatic
    fun onProtocolStateChange(rawProtocolId: String) {
        val now = System.currentTimeMillis()
        val upper = rawProtocolId.uppercase(Locale.ROOT)
        synchronized(bungeeLock) {
            protocolPhase = upper
            when (upper) {
                "HANDSHAKING" -> transitionBungeeStateLocked(BungeeState.CONNECTING, now)
                "LOGIN" -> transitionBungeeStateLocked(BungeeState.LOGIN, now)
                "CONFIGURATION" -> {
                    if (hasEnteredPlayOnce) {
                        // Re-entering CONFIGURATION from PLAY is the standard modern BungeeCord/Velocity server switch!
                        proxyDetected = true
                        if (switchStartedAtMs == 0L) {
                            switchStartedAtMs = now
                            serverSwitchCount++
                        }
                        transitionBungeeStateLocked(BungeeState.SERVER_SWITCH, now)
                    } else {
                        transitionBungeeStateLocked(BungeeState.CONFIGURING, now)
                    }
                }
                "PLAY" -> {
                    if (!hasEnteredPlayOnce) {
                        hasEnteredPlayOnce = true
                        transitionBungeeStateLocked(
                            if (proxyDetected) BungeeState.PROXY_READY else BungeeState.PLAY_DIRECT,
                            now
                        )
                    } else if (bungeeState == BungeeState.SERVER_SWITCH) {
                        // Stay in SERVER_SWITCH briefly until spawn/position arrives, or finalize on first play packet
                    }
                }
            }
        }
    }

    @JvmStatic
    fun recordInbound(packet: Packet<*>, sizeBytes: Int) {
        if (!active.get()) return
        val now = System.currentTimeMillis()
        val name = packet.type().id().path
        val safeBytes = sizeBytes.coerceAtLeast(0)

        totalS2C.increment()
        windowS2C.increment()
        if (safeBytes > 0) {
            totalInBytes.add(safeBytes.toLong())
            windowInBytes.add(safeBytes.toLong())
        }

        val bucket = recordBucket(PacketDir.S2C, name, safeBytes, now)

        // Inspect read-only BungeeCord / protocol / timing packets
        when (packet) {
            is ClientboundSetTimePacket -> {
                onServerTimeUpdate(packet.gameTime(), now)
                completeServerSwitchIfPending(now)
            }
            is ClientboundKeepAlivePacket -> {
                lastKeepAliveId.set(packet.id)
                lastKeepAliveRxMs.set(now)
            }
            is ClientboundCustomPayloadPacket -> {
                onCustomPayload(packet, now)
            }
            is ClientboundStartConfigurationPacket -> {
                onStartServerSwitch(now)
            }
            is ClientboundLoginPacket -> {
                onLoginPacket(now)
            }
            is ClientboundRespawnPacket -> {
                onRespawnPacket(now)
            }
            is ClientboundPlayerPositionPacket -> {
                completeServerSwitchIfPending(now)
            }
        }

        pushFeed(now, PacketDir.S2C, name, safeBytes, bucket.ratePps)
        TelemetryStreamer.emitPacket(now, PacketDir.S2C, name, safeBytes)
    }

    @JvmStatic
    fun recordOutbound(packet: Packet<*>, sizeBytes: Int) {
        if (!active.get()) return
        val now = System.currentTimeMillis()
        val name = packet.type().id().path
        val safeBytes = sizeBytes.coerceAtLeast(0)

        totalC2S.increment()
        windowC2S.increment()
        if (safeBytes > 0) {
            totalOutBytes.add(safeBytes.toLong())
            windowOutBytes.add(safeBytes.toLong())
        }

        val bucket = recordBucket(PacketDir.C2S, name, safeBytes, now)

        if (packet is ServerboundKeepAlivePacket) {
            if (packet.id == lastKeepAliveId.get()) {
                val rx = lastKeepAliveRxMs.get()
                if (rx > 0L && now >= rx && (now - rx) < 30_000L && pingMs <= 0) {
                    pingMs = (now - rx).toInt()
                }
            }
        }

        pushFeed(now, PacketDir.C2S, name, safeBytes, bucket.ratePps)
        TelemetryStreamer.emitPacket(now, PacketDir.C2S, name, safeBytes)
    }

    private fun onCustomPayload(packet: ClientboundCustomPayloadPacket, now: Long) {
        val payload = packet.payload()
        val channelId = payload.type().id().toString()
        synchronized(bungeeLock) {
            lastPluginChannel = channelId
            val lowerChan = channelId.lowercase(Locale.ROOT)
            if (lowerChan.startsWith("bungeecord:") || lowerChan.startsWith("hypixel:") || lowerChan.contains("velocity")) {
                proxyDetected = true
                proxyControlPackets.increment()
                if (bungeeState == BungeeState.PLAY_DIRECT) {
                    transitionBungeeStateLocked(BungeeState.PROXY_READY, now)
                }
            }
            if (payload is BrandPayload) {
                val brand = payload.brand().trim()
                if (brand.isNotEmpty()) {
                    serverBrand = brand
                    val lowerBrand = brand.lowercase(Locale.ROOT)
                    if (lowerBrand.contains("bungee") ||
                        lowerBrand.contains("hypixel") ||
                        lowerBrand.contains("velocity") ||
                        lowerBrand.contains("waterfall") ||
                        lowerBrand.contains("proxy")
                    ) {
                        proxyDetected = true
                        if (bungeeState == BungeeState.PLAY_DIRECT) {
                            transitionBungeeStateLocked(BungeeState.PROXY_READY, now)
                        }
                    }
                }
            }
        }
    }

    private fun onStartServerSwitch(now: Long) {
        synchronized(bungeeLock) {
            proxyDetected = true
            proxyControlPackets.increment()
            if (switchStartedAtMs == 0L) {
                switchStartedAtMs = now
                serverSwitchCount++
            }
            transitionBungeeStateLocked(BungeeState.SERVER_SWITCH, now)
        }
    }

    private fun onLoginPacket(now: Long) {
        synchronized(bungeeLock) {
            if (hasEnteredPlayOnce) {
                // Receiving a second Play Login packet indicates a BungeeCord/proxy backend server switch
                proxyDetected = true
                if (switchStartedAtMs == 0L) {
                    switchStartedAtMs = now
                    serverSwitchCount++
                }
                transitionBungeeStateLocked(BungeeState.SERVER_SWITCH, now)
            } else {
                hasEnteredPlayOnce = true
                protocolPhase = "PLAY"
                transitionBungeeStateLocked(
                    if (proxyDetected) BungeeState.PROXY_READY else BungeeState.PLAY_DIRECT,
                    now
                )
            }
        }
    }

    private fun onRespawnPacket(now: Long) {
        synchronized(bungeeLock) {
            if (proxyDetected || hasEnteredPlayOnce) {
                // Classic BungeeCord 1.8-1.21 backend switch uses Respawn to reset dimension/world
                if (switchStartedAtMs == 0L) {
                    switchStartedAtMs = now
                    if (proxyDetected) serverSwitchCount++
                }
                if (proxyDetected) {
                    transitionBungeeStateLocked(BungeeState.SERVER_SWITCH, now)
                }
            }
        }
    }

    private fun completeServerSwitchIfPending(now: Long) {
        synchronized(bungeeLock) {
            if (bungeeState == BungeeState.SERVER_SWITCH && switchStartedAtMs > 0L) {
                lastSwitchDurationMs = (now - switchStartedAtMs).coerceAtLeast(1L)
                switchStartedAtMs = 0L
                protocolPhase = "PLAY"
                transitionBungeeStateLocked(
                    if (proxyDetected) BungeeState.PROXY_READY else BungeeState.PLAY_DIRECT,
                    now
                )
            }
        }
    }

    private fun transitionBungeeStateLocked(next: BungeeState, now: Long) {
        if (bungeeState == next) return
        bungeeState = next
        TelemetryStreamer.emitBungeeState(now, snapshotBungeeLocked(now))
    }

    private fun snapshotBungeeLocked(now: Long): BungeeSnapshot {
        val elapsed = if (bungeeState == BungeeState.SERVER_SWITCH && switchStartedAtMs > 0L) {
            (now - switchStartedAtMs).coerceAtLeast(0L)
        } else {
            0L
        }
        return BungeeSnapshot(
            state = bungeeState,
            protocolPhase = protocolPhase,
            proxyDetected = proxyDetected,
            serverBrand = serverBrand,
            lastPluginChannel = lastPluginChannel,
            switchCount = serverSwitchCount,
            lastSwitchMs = lastSwitchDurationMs,
            currentSwitchElapsedMs = elapsed,
            proxyControlPackets = proxyControlPackets.sum(),
        )
    }

    private fun recordBucket(dir: PacketDir, name: String, bytes: Int, now: Long): PacketBucket {
        val key = PacketKey(dir, name)
        val bucket = stats.computeIfAbsent(key) { PacketBucket() }
        bucket.totalCount.increment()
        bucket.windowCount.increment()
        if (bytes > 0) {
            bucket.totalBytes.add(bytes.toLong())
            bucket.windowBytes.add(bytes.toLong())
        }
        bucket.lastSizeBytes = bytes
        bucket.lastSeenMs = now
        return bucket
    }

    private fun pushFeed(now: Long, dir: PacketDir, name: String, bytes: Int, ratePps: Double) {
        synchronized(feedLock) {
            if (recentFeed.size >= RECENT_FEED_CAPACITY) {
                recentFeed.removeFirst()
            }
            recentFeed.addLast(FeedEntry(now, dir, name, bytes, ratePps))
        }
    }

    private fun onServerTimeUpdate(gameTime: Long, nowMs: Long) {
        synchronized(tpsLock) {
            if (lastGameTime != Long.MIN_VALUE && lastSetTimeMs > 0L) {
                val deltaTicks = gameTime - lastGameTime
                val deltaMs = nowMs - lastSetTimeMs
                if (deltaTicks in 1L..200L && deltaMs in 50L..15_000L) {
                    val instTps = (deltaTicks * 1000.0 / deltaMs).coerceIn(0.0, 20.0)
                    val instMspt = (deltaMs.toDouble() / deltaTicks.toDouble()).coerceIn(1.0, 1000.0)
                    val expectedMs = deltaTicks * 50.0
                    val instJitter = abs(deltaMs - expectedMs) / deltaTicks.toDouble()

                    tpsSamples[tpsSampleIdx] = instTps
                    msptSamples[tpsSampleIdx] = instMspt
                    jitterSamples[tpsSampleIdx] = instJitter
                    tpsSampleIdx = (tpsSampleIdx + 1) % TPS_WINDOW_SIZE
                    if (tpsSampleCount < TPS_WINDOW_SIZE) tpsSampleCount++

                    var sumTps = 0.0
                    var sumMspt = 0.0
                    for (i in 0 until tpsSampleCount) {
                        sumTps += tpsSamples[i]
                        sumMspt += msptSamples[i]
                    }
                    val avgTps = sumTps / tpsSampleCount
                    val avgMspt = sumMspt / tpsSampleCount

                    var sumSq = 0.0
                    for (i in 0 until tpsSampleCount) {
                        val diff = msptSamples[i] - avgMspt
                        sumSq += diff * diff
                    }
                    val stdDev = sqrt(sumSq / tpsSampleCount)
                    var sumAbs = 0.0
                    for (i in 0 until tpsSampleCount) sumAbs += jitterSamples[i]
                    val meanDrift = sumAbs / tpsSampleCount

                    estimatedTps = avgTps
                    estimatedMspt = avgMspt
                    tickJitterMs = maxOf(stdDev, meanDrift * 0.5)
                }
            }
            lastGameTime = gameTime
            lastSetTimeMs = nowMs
        }
    }

    fun tick(mc: Minecraft, config: NetMonitorConfig) {
        val now = System.currentTimeMillis()

        // Update ping & server brand fallback from ClientPacketListener when already connected
        val player = mc.player
        val conn = mc.connection
        if (player != null && conn != null) {
            val info = conn.getPlayerInfo(player.uuid)
            if (info != null && info.latency >= 0) {
                pingMs = info.latency
            }
            val brand = conn.serverBrand()
            if (!brand.isNullOrBlank() && serverBrand == "-") {
                synchronized(bungeeLock) {
                    serverBrand = brand.trim()
                    val lower = serverBrand.lowercase(Locale.ROOT)
                    if (lower.contains("bungee") || lower.contains("hypixel") || lower.contains("velocity") || lower.contains("waterfall")) {
                        proxyDetected = true
                    }
                    if (bungeeState == BungeeState.OFFLINE) {
                        protocolPhase = "PLAY"
                        hasEnteredPlayOnce = true
                        transitionBungeeStateLocked(
                            if (proxyDetected) BungeeState.PROXY_READY else BungeeState.PLAY_DIRECT,
                            now
                        )
                    }
                }
            }
        }

        TelemetryStreamer.configure(config.streamEnabled, config.streamProtocol, config.streamPort)

        val elapsedMs = now - lastRollupMs
        if (elapsedMs >= 500L) {
            val sec = elapsedMs / 1000.0
            lastRollupMs = now

            val wS2C = windowS2C.sumThenReset()
            val wC2S = windowC2S.sumThenReset()
            val wIn = windowInBytes.sumThenReset()
            val wOut = windowOutBytes.sumThenReset()

            val instS2C = wS2C / sec
            val instC2S = wC2S / sec
            val instIn = wIn / sec
            val instOut = wOut / sec

            s2cPps = if (s2cPps == 0.0) instS2C else s2cPps * 0.3 + instS2C * 0.7
            c2sPps = if (c2sPps == 0.0) instC2S else c2sPps * 0.3 + instC2S * 0.7
            inBytesPerSec = if (inBytesPerSec == 0.0) instIn else inBytesPerSec * 0.3 + instIn * 0.7
            outBytesPerSec = if (outBytesPerSec == 0.0) instOut else outBytesPerSec * 0.3 + instOut * 0.7

            for (bucket in stats.values) {
                val bc = bucket.windowCount.sumThenReset()
                val bb = bucket.windowBytes.sumThenReset()
                val instPps = bc / sec
                val instBps = bb / sec
                bucket.ratePps = if (bc == 0L && bucket.ratePps < 0.2) 0.0 else bucket.ratePps * 0.35 + instPps * 0.65
                bucket.bytesPerSec = if (bb == 0L && bucket.bytesPerSec < 1.0) 0.0 else bucket.bytesPerSec * 0.35 + instBps * 0.65
            }

            synchronized(historyLock) {
                inKbpsHist[historyHead] = inBytesPerSec / 1024.0
                outKbpsHist[historyHead] = outBytesPerSec / 1024.0
                ppsHist[historyHead] = s2cPps + c2sPps
                tpsHist[historyHead] = estimatedTps
                pingHist[historyHead] = pingMs.toDouble()
                historyHead = (historyHead + 1) % HISTORY_SIZE
                if (historyCount < HISTORY_SIZE) historyCount++
            }
        }

        if (config.streamEnabled && now - lastStreamMetricsMs >= 250L) {
            lastStreamMetricsMs = now
            TelemetryStreamer.emitMetrics(now, snapshotMetrics())
        }
    }

    @JvmStatic
    fun onDisconnect() {
        val now = System.currentTimeMillis()
        synchronized(tpsLock) {
            lastGameTime = Long.MIN_VALUE
            lastSetTimeMs = 0L
            tpsSampleCount = 0
            tpsSampleIdx = 0
            estimatedTps = 20.0
            estimatedMspt = 50.0
            tickJitterMs = 0.0
        }
        synchronized(bungeeLock) {
            protocolPhase = "OFFLINE"
            switchStartedAtMs = 0L
            hasEnteredPlayOnce = false
            transitionBungeeStateLocked(BungeeState.OFFLINE, now)
        }
        pingMs = 0
    }

    fun resetStats() {
        stats.clear()
        totalS2C.reset()
        totalC2S.reset()
        totalInBytes.reset()
        totalOutBytes.reset()
        windowS2C.reset()
        windowC2S.reset()
        windowInBytes.reset()
        windowOutBytes.reset()
        s2cPps = 0.0
        c2sPps = 0.0
        inBytesPerSec = 0.0
        outBytesPerSec = 0.0
        synchronized(feedLock) {
            recentFeed.clear()
        }
        synchronized(historyLock) {
            inKbpsHist.fill(0.0)
            outKbpsHist.fill(0.0)
            ppsHist.fill(0.0)
            tpsHist.fill(20.0)
            pingHist.fill(0.0)
            historyHead = 0
            historyCount = 0
        }
        synchronized(bungeeLock) {
            serverSwitchCount = 0
            lastSwitchDurationMs = 0L
            proxyControlPackets.reset()
        }
    }

    fun snapshotMetrics(): MetricsSnapshot {
        val now = System.currentTimeMillis()
        val stallSec = synchronized(tpsLock) {
            if (lastSetTimeMs <= 0L) 0.0
            else ((now - lastSetTimeMs) / 1000.0).coerceAtLeast(0.0)
        }
        val bungeeSnap = synchronized(bungeeLock) { snapshotBungeeLocked(now) }
        return MetricsSnapshot(
            tps = estimatedTps,
            msptEst = estimatedMspt,
            tickJitterMs = tickJitterMs,
            serverStalledSec = if (stallSec >= 2.5) stallSec else 0.0,
            pingMs = pingMs,
            s2cPps = s2cPps,
            c2sPps = c2sPps,
            inBytesPerSec = inBytesPerSec,
            outBytesPerSec = outBytesPerSec,
            totalS2C = totalS2C.sum(),
            totalC2S = totalC2S.sum(),
            totalInBytes = totalInBytes.sum(),
            totalOutBytes = totalOutBytes.sum(),
            bungee = bungeeSnap,
        )
    }

    fun topPackets(config: NetMonitorConfig, limit: Int): List<PacketStatSnapshot> {
        val result = ArrayList<PacketStatSnapshot>(32)
        for ((key, bucket) in stats.entries) {
            if (key.dir == PacketDir.S2C && !config.showS2C) continue
            if (key.dir == PacketDir.C2S && !config.showC2S) continue
            if (config.hideSpam && NetMonitorConfig.isSpamPacket(key.name)) continue
            if (bucket.ratePps < config.minRatePps) continue

            result.add(
                PacketStatSnapshot(
                    dir = key.dir,
                    name = key.name,
                    totalCount = bucket.totalCount.sum(),
                    totalBytes = bucket.totalBytes.sum(),
                    ratePps = bucket.ratePps,
                    bytesPerSec = bucket.bytesPerSec,
                    lastSizeBytes = bucket.lastSizeBytes,
                    lastSeenMs = bucket.lastSeenMs,
                )
            )
        }
        result.sortWith(
            compareByDescending<PacketStatSnapshot> { it.ratePps }
                .thenByDescending { it.lastSeenMs }
                .thenByDescending { it.totalCount }
        )
        return if (result.size > limit) result.subList(0, limit) else result
    }

    fun recentPackets(config: NetMonitorConfig, limit: Int): List<FeedEntry> {
        val out = ArrayList<FeedEntry>(limit)
        synchronized(feedLock) {
            val iter = recentFeed.descendingIterator()
            while (iter.hasNext() && out.size < limit) {
                val entry = iter.next()
                if (entry.dir == PacketDir.S2C && !config.showS2C) continue
                if (entry.dir == PacketDir.C2S && !config.showC2S) continue
                if (config.hideSpam && NetMonitorConfig.isSpamPacket(entry.name)) continue
                if (entry.ratePps < config.minRatePps) continue
                out.add(entry)
            }
        }
        return out
    }

    fun copySparklineSeries(metric: NetMonitorConfig.SparkMetric): Pair<DoubleArray, DoubleArray?> {
        synchronized(historyLock) {
            val n = historyCount
            val primary = DoubleArray(n)
            val secondary = if (metric == NetMonitorConfig.SparkMetric.BANDWIDTH) DoubleArray(n) else null
            val start = (historyHead - n + HISTORY_SIZE) % HISTORY_SIZE
            for (i in 0 until n) {
                val idx = (start + i) % HISTORY_SIZE
                when (metric) {
                    NetMonitorConfig.SparkMetric.BANDWIDTH -> {
                        primary[i] = inKbpsHist[idx]
                        secondary!![i] = outKbpsHist[idx]
                    }
                    NetMonitorConfig.SparkMetric.PACKETS -> primary[i] = ppsHist[idx]
                    NetMonitorConfig.SparkMetric.TPS -> primary[i] = tpsHist[idx]
                    NetMonitorConfig.SparkMetric.PING -> primary[i] = pingHist[idx]
                }
            }
            return primary to secondary
        }
    }
}
