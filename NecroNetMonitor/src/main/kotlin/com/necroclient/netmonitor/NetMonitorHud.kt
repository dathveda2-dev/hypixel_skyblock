package com.necroclient.netmonitor

import com.necroclient.netmonitor.NetMonitorConfig.FeedMode
import com.necroclient.netmonitor.NetMonitorConfig.PacketDir
import com.necroclient.netmonitor.NetMonitorConfig.SparkMetric
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.GuiGraphicsExtractor
import java.util.Locale

/**
 * Draggable NecroClient-styled HUD box for NecroNetMonitor.
 * Renders live TPS/MSPT jitter, ping, bandwidth (KB/s in & out), a 60-point rolling
 * sparkline graph, and a filtered S2C/C2S packet feed via Minecraft 26.2 [GuiGraphicsExtractor].
 */
object NetMonitorHud {
    const val HUD_KEY = "netmonitor"
    const val BOX_WIDTH = 228

    private const val HEADER_H = 13
    private const val METRICS_H = 24
    private const val BUNGEE_H = 12
    private const val SPARK_H = 26
    private const val FEED_HEADER_H = 10
    private const val FEED_ROW_H = 9
    private const val FOOTER_PAD = 4

    private const val BG_COLOR = 0xDD0B0E0D.toInt()
    private const val HEADER_BG = 0xEE101714.toInt()
    private const val GRAPH_BG = 0xCC060908.toInt()
    private const val GRID_LINE = 0x4426382E.toInt()
    private const val BORDER_COLOR = 0xFF00E676.toInt()
    private const val TEXT_PRIMARY = 0xFFE8F5EC.toInt()
    private const val TEXT_MUTED = 0xFF8FA397.toInt()
    private const val COLOR_S2C = 0xFF38BDF8.toInt() // Cyan
    private const val COLOR_C2S = 0xFF00E676.toInt() // Emerald
    private const val COLOR_GOOD = 0xFF00E676.toInt()
    private const val COLOR_WARN = 0xFFFFCA28.toInt()
    private const val COLOR_BAD = 0xFFFF5252.toInt()

    fun computeHeight(config: NetMonitorConfig): Int {
        val bungee = if (config.showBungee) BUNGEE_H else 0
        val spark = if (config.showSparkline) SPARK_H + 4 else 0
        val feed = FEED_HEADER_H + (config.feedLines.coerceIn(3, 12) * FEED_ROW_H)
        return HEADER_H + METRICS_H + bungee + spark + feed + FOOTER_PAD
    }

    fun render(g: GuiGraphicsExtractor, mc: Minecraft, x: Int, y: Int, config: NetMonitorConfig) {
        val font = mc.font
        val w = BOX_WIDTH
        val h = computeHeight(config)
        val x2 = x + w
        val y2 = y + h

        // Panel background + header + 1px emerald border
        g.fill(x, y, x2, y2, BG_COLOR)
        g.fill(x, y, x2, y + HEADER_H, HEADER_BG)
        g.fill(x, y, x2, y + 1, BORDER_COLOR)
        g.fill(x, y2 - 1, x2, y2, BORDER_COLOR)
        g.fill(x, y, x + 1, y2, BORDER_COLOR)
        g.fill(x2 - 1, y, x2, y2, BORDER_COLOR)

        // Header title + status badge
        g.text(font, "NETMONITOR", x + 5, y + 3, BORDER_COLOR, true)
        val badgeText: String
        val badgeColor: Int
        if (config.streamEnabled) {
            val proto = config.streamProtocol.label
            val connMark = if (config.streamProtocol == NetMonitorConfig.StreamProtocol.TCP && !TelemetryStreamer.tcpConnected) "…" else ""
            badgeText = "$proto:${config.streamPort}$connMark"
            badgeColor = if (connMark.isEmpty()) COLOR_S2C else COLOR_WARN
        } else {
            badgeText = "RO · LIVE"
            badgeColor = TEXT_MUTED
        }
        val badgeW = font.width(badgeText)
        g.text(font, badgeText, x2 - badgeW - 5, y + 3, badgeColor, true)

        val m = NetTelemetryCollector.snapshotMetrics()
        var cy = y + HEADER_H + 3

        // Row 1: TPS | MSPT ± jitter | PING
        val tpsColor = when {
            m.serverStalledSec >= 2.5 -> COLOR_BAD
            m.tps >= 18.5 -> COLOR_GOOD
            m.tps >= 15.0 -> COLOR_WARN
            else -> COLOR_BAD
        }
        val tpsStr = if (m.serverStalledSec >= 2.5) {
            String.format(Locale.US, "STALL %.1fs", m.serverStalledSec)
        } else {
            String.format(Locale.US, "TPS %.1f", m.tps)
        }
        g.text(font, tpsStr, x + 5, cy, tpsColor, true)

        val msptStr = String.format(Locale.US, "MSPT %.1f±%.1f", m.msptEst, m.tickJitterMs)
        g.text(font, msptStr, x + 64, cy, TEXT_PRIMARY, true)

        val pingColor = when {
            m.pingMs <= 0 -> TEXT_MUTED
            m.pingMs <= 80 -> COLOR_GOOD
            m.pingMs <= 160 -> COLOR_WARN
            else -> COLOR_BAD
        }
        val pingStr = "${m.pingMs}ms"
        g.text(font, pingStr, x2 - font.width(pingStr) - 5, cy, pingColor, true)
        cy += 11

        // Row 2: Bandwidth IN & OUT + packet rates
        val inKb = m.inBytesPerSec / 1024.0
        val outKb = m.outBytesPerSec / 1024.0
        val inStr = String.format(Locale.US, "IN %.1fKB/s (%.0f/s)", inKb, m.s2cPps)
        val outStr = String.format(Locale.US, "OUT %.1fKB/s (%.0f/s)", outKb, m.c2sPps)
        g.text(font, inStr, x + 5, cy, COLOR_S2C, true)
        g.text(font, outStr, x2 - font.width(outStr) - 5, cy, COLOR_C2S, true)
        cy += 11

        // Row 3 (optional): BungeeCord / Proxy & Protocol State
        if (config.showBungee) {
            val b = m.bungee
            val stateLabel = if (b.state == NetTelemetryCollector.BungeeState.SERVER_SWITCH && b.currentSwitchElapsedMs > 0L) {
                "${b.state.label} ${b.currentSwitchElapsedMs}ms"
            } else {
                "${b.state.label} [${b.protocolPhase}]"
            }
            g.text(font, stateLabel, x + 5, cy, b.state.colorArgb, true)

            val rightInfo = buildString {
                if (b.serverBrand != "-") {
                    append(truncate(b.serverBrand, 14))
                }
                if (b.switchCount > 0) {
                    if (isNotEmpty()) append(" ")
                    append("SW:${b.switchCount}")
                    if (b.lastSwitchMs > 0L) append("(${b.lastSwitchMs}ms)")
                }
            }
            if (rightInfo.isNotEmpty()) {
                g.text(font, rightInfo, x2 - font.width(rightInfo) - 5, cy, TEXT_MUTED, false)
            }
            cy += BUNGEE_H
        }

        // Optional rolling sparkline graph
        if (config.showSparkline) {
            renderSparkline(g, mc, x + 5, cy, w - 10, SPARK_H, config.sparkMetric)
            cy += SPARK_H + 4
        }

        // Feed section divider & column header
        g.fill(x + 4, cy, x2 - 4, cy + 1, GRID_LINE)
        cy += 2
        val modeTag = if (config.feedMode == FeedMode.TOP_RATE) "TOP PACKETS" else "LIVE STREAM"
        val filterTag = buildString {
            if (config.showS2C && config.showC2S) append("S2C+C2S")
            else if (config.showS2C) append("S2C")
            else if (config.showC2S) append("C2S")
            else append("NONE")
            if (config.hideSpam) append(" · -spam")
            if (config.minRatePps > 0.0) append(String.format(Locale.US, " · >=%.0f/s", config.minRatePps))
        }
        g.text(font, modeTag, x + 5, cy, TEXT_MUTED, false)
        g.text(font, filterTag, x2 - font.width(filterTag) - 5, cy, TEXT_MUTED, false)
        cy += FEED_HEADER_H

        // Packet rows
        val maxRows = config.feedLines.coerceIn(3, 12)
        if (config.feedMode == FeedMode.TOP_RATE) {
            val rows = NetTelemetryCollector.topPackets(config, maxRows)
            if (rows.isEmpty()) {
                g.text(font, "Waiting for matching packets...", x + 5, cy, TEXT_MUTED, false)
            } else {
                for (row in rows) {
                    val dirColor = if (row.dir == PacketDir.S2C) COLOR_S2C else COLOR_C2S
                    g.text(font, row.dir.tag, x + 5, cy, dirColor, false)

                    val nameStr = truncate(row.name, 17)
                    g.text(font, nameStr, x + 28, cy, TEXT_PRIMARY, false)

                    val rightStr = String.format(
                        Locale.US,
                        "%.1f/s %s %d",
                        row.ratePps,
                        formatBytes(row.lastSizeBytes),
                        row.totalCount
                    )
                    g.text(font, rightStr, x2 - font.width(rightStr) - 5, cy, TEXT_MUTED, false)
                    cy += FEED_ROW_H
                }
            }
        } else {
            val rows = NetTelemetryCollector.recentPackets(config, maxRows)
            if (rows.isEmpty()) {
                g.text(font, "Waiting for matching packets...", x + 5, cy, TEXT_MUTED, false)
            } else {
                for (row in rows) {
                    val dirColor = if (row.dir == PacketDir.S2C) COLOR_S2C else COLOR_C2S
                    g.text(font, row.dir.tag, x + 5, cy, dirColor, false)

                    val nameStr = truncate(row.name, 20)
                    g.text(font, nameStr, x + 28, cy, TEXT_PRIMARY, false)

                    val rightStr = String.format(Locale.US, "%s %.1f/s", formatBytes(row.bytes), row.ratePps)
                    g.text(font, rightStr, x2 - font.width(rightStr) - 5, cy, TEXT_MUTED, false)
                    cy += FEED_ROW_H
                }
            }
        }
    }

    private fun renderSparkline(
        g: GuiGraphicsExtractor,
        mc: Minecraft,
        gx: Int,
        gy: Int,
        gw: Int,
        gh: Int,
        metric: SparkMetric,
    ) {
        g.fill(gx, gy, gx + gw, gy + gh, GRAPH_BG)
        // Subtle midline
        g.fill(gx, gy + gh / 2, gx + gw, gy + gh / 2 + 1, GRID_LINE)

        val (primary, secondary) = NetTelemetryCollector.copySparklineSeries(metric)
        val count = primary.size
        if (count == 0) {
            g.text(mc.font, metric.label, gx + 3, gy + 2, TEXT_MUTED, false)
            return
        }

        val maxVal = when (metric) {
            SparkMetric.TPS -> 20.0
            else -> {
                var mx = 1.0
                for (v in primary) if (v > mx) mx = v
                if (secondary != null) {
                    for (v in secondary) if (v > mx) mx = v
                }
                mx * 1.1
            }
        }

        val innerH = (gh - 2).coerceAtLeast(4)
        val slotW = gw.toDouble() / NetTelemetryCollector.HISTORY_SIZE.toDouble()
        val offset = NetTelemetryCollector.HISTORY_SIZE - count

        for (i in 0 until count) {
            val bx1 = gx + ((offset + i) * slotW).toInt()
            val bx2 = (gx + ((offset + i + 1) * slotW).toInt()).coerceAtLeast(bx1 + 1).coerceAtMost(gx + gw)

            val norm = (primary[i] / maxVal).coerceIn(0.0, 1.0)
            val barH = (norm * innerH).toInt().coerceAtLeast(if (primary[i] > 0.0) 1 else 0)
            val barColor = when (metric) {
                SparkMetric.BANDWIDTH -> 0xBB38BDF8.toInt()
                SparkMetric.PACKETS -> 0xBB00E676.toInt()
                SparkMetric.TPS -> when {
                    primary[i] >= 18.5 -> 0xCC00E676.toInt()
                    primary[i] >= 15.0 -> 0xCCFFCA28.toInt()
                    else -> 0xCCFF5252.toInt()
                }
                SparkMetric.PING -> when {
                    primary[i] <= 80.0 -> 0xCC00E676.toInt()
                    primary[i] <= 160.0 -> 0xCCFFCA28.toInt()
                    else -> 0xCCFF5252.toInt()
                }
            }
            if (barH > 0) {
                g.fill(bx1, gy + gh - 1 - barH, bx2, gy + gh - 1, barColor)
            }

            // Overlay outbound KB/s bar in emerald when viewing Bandwidth
            if (secondary != null && secondary[i] > 0.0) {
                val normOut = (secondary[i] / maxVal).coerceIn(0.0, 1.0)
                val outH = (normOut * innerH).toInt().coerceAtLeast(1)
                g.fill(bx1, gy + gh - 1 - outH, bx2, gy + gh - 1, 0xCC00E676.toInt())
            }
        }

        // Top-left metric label + peak value
        val peakStr = when (metric) {
            SparkMetric.BANDWIDTH -> String.format(Locale.US, "BW %.1fKB/s", maxVal / 1.1)
            SparkMetric.PACKETS -> String.format(Locale.US, "PKT %.0f/s", maxVal / 1.1)
            SparkMetric.TPS -> "TPS (0-20)"
            SparkMetric.PING -> String.format(Locale.US, "PING %.0fms", maxVal / 1.1)
        }
        g.text(mc.font, peakStr, gx + 3, gy + 2, 0xCCDFEBE3.toInt(), false)
    }

    private fun truncate(s: String, maxLen: Int): String =
        if (s.length <= maxLen) s else s.substring(0, maxLen - 1) + "…"

    private fun formatBytes(bytes: Int): String = when {
        bytes <= 0 -> "0B"
        bytes < 1024 -> "${bytes}B"
        else -> String.format(Locale.US, "%.1fK", bytes / 1024.0)
    }
}
