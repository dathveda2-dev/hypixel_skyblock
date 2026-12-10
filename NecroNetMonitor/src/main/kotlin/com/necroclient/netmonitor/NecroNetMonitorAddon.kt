package com.necroclient.netmonitor

import com.necroclient.api.NecroAddon
import com.necroclient.api.NecroAddonRegistry
import com.necroclient.module.Module
import com.necroclient.module.ModuleCategory
import com.necroclient.module.ModuleManager
import com.necroclient.module.setting.BoolSetting
import com.necroclient.module.setting.ModeSetting
import com.necroclient.module.setting.SliderSetting

/**
 * NecroClient addon entrypoint ("necroclient-addon") for NecroNetMonitor.
 * Registers the toggleable ClickGUI module, filter controls, localhost Rust streamer
 * toggles, and draggable HUD box inside NecroClient.
 */
class NecroNetMonitorAddon : NecroAddon {
    override fun getAddonId(): String = "necronetmonitor"

    override fun onRegister(registry: NecroAddonRegistry) {
        NecroNetMonitorMod.markHookedByNecroClient()

        val mod = registry.registerModule(
            Module(
                "NetMonitor",
                "Read-only S2C/C2S packet inspector, TPS/MSPT jitter, ping, bandwidth sparkline & optional Rust TUI stream",
                ModuleCategory.HUD,
                true
            )
        )
        NecroNetMonitorMod.attachNecroModule(mod)

        val showS2C = mod.addSetting(BoolSetting("ShowS2C", "Show inbound (server-to-client) packets", true))
        val showC2S = mod.addSetting(BoolSetting("ShowC2S", "Show outbound (client-to-server) packets", true))
        val hideSpam = mod.addSetting(BoolSetting("HideSpam", "Hide high-frequency spam packets (keepalive, chunks, entity move)", true))
        val minRate = mod.addSetting(SliderSetting("MinRate", "Minimum packet rate threshold (packets/sec)", 0.0, 0.0, 50.0, 1.0))
        val feedLines = mod.addSetting(SliderSetting("FeedLines", "Number of packet rows displayed in HUD", 6.0, 3.0, 12.0, 1.0))
        val feedMode = mod.addSetting(ModeSetting("FeedMode", "HUD list ordering", "TopRate", "TopRate", "LiveFeed"))
        val showSparkline = mod.addSetting(BoolSetting("Sparkline", "Show rolling 30s sparkline graph in HUD", true))
        val sparkMetric = mod.addSetting(ModeSetting("SparkMetric", "Metric plotted on rolling sparkline", "Bandwidth", "Bandwidth", "Packets", "TPS", "Ping"))
        val showBungee = mod.addSetting(BoolSetting("BungeeState", "Show BungeeCord/proxy state, protocol phase & server switches in HUD", true))
        val showHud = mod.addSetting(BoolSetting("ShowHud", "Render draggable NetMonitor HUD box", true))
        val rustStream = mod.addSetting(BoolSetting("RustStream", "Stream read-only NDJSON telemetry to local Rust viewer (127.0.0.1)", false))
        val streamProto = mod.addSetting(ModeSetting("StreamProto", "Localhost transport for Rust viewer", "UDP", "UDP", "TCP"))
        val streamPort = mod.addSetting(SliderSetting("StreamPort", "Localhost port for Rust viewer", 25599.0, 25590.0, 25620.0, 1.0))

        fun snapshotConfig(): NetMonitorConfig = NetMonitorConfig(
            showS2C = showS2C.value,
            showC2S = showC2S.value,
            hideSpam = hideSpam.value,
            minRatePps = minRate.value,
            feedLines = feedLines.int,
            feedMode = NetMonitorConfig.FeedMode.fromLabel(feedMode.value),
            showSparkline = showSparkline.value,
            sparkMetric = NetMonitorConfig.SparkMetric.fromLabel(sparkMetric.value),
            showBungee = showBungee.value,
            showHud = showHud.value,
            streamEnabled = rustStream.value,
            streamProtocol = NetMonitorConfig.StreamProtocol.fromLabel(streamProto.value),
            streamPort = streamPort.int,
        )

        registry.registerHudBox(
            NetMonitorHud.HUD_KEY,
            "NetMonitor",
            8,
            84,
            { NetMonitorHud.BOX_WIDTH },
            { NetMonitorHud.computeHeight(snapshotConfig()) }
        )

        registry.registerTickListener { mc ->
            val enabled = mod.isEnabled
            NetTelemetryCollector.active.set(enabled)
            if (!enabled) {
                TelemetryStreamer.configure(false, NetMonitorConfig.StreamProtocol.UDP, 25599)
                return@registerTickListener
            }
            NetTelemetryCollector.tick(mc, snapshotConfig())
        }

        registry.registerHudRenderer { g, mc ->
            if (!mod.isEnabled || !showHud.value) return@registerHudRenderer
            val cfg = snapshotConfig()
            val pos = ModuleManager.getInstance().getHudPos(NetMonitorHud.HUD_KEY, 8, 84)
            NetMonitorHud.render(g, mc, pos[0], pos[1], cfg)
        }
    }
}
