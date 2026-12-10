package com.necroclient.netmonitor

import com.mojang.brigadier.arguments.IntegerArgumentType
import com.necroclient.module.Module
import net.fabricmc.api.ClientModInitializer
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback
import net.fabricmc.fabric.api.client.command.v2.ClientCommands
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents
import net.minecraft.client.Minecraft
import net.minecraft.network.chat.Component
import java.util.Locale

/**
 * Standalone Fabric 26.2 client entrypoint for NecroNetMonitor.
 * Automatically integrates with NecroClient when present via [NecroNetMonitorAddon],
 * and also provides `/netmon` client commands and standalone tick fallback.
 */
class NecroNetMonitorMod : ClientModInitializer {
    override fun onInitializeClient() {
        ClientCommandRegistrationCallback.EVENT.register { dispatcher, _ ->
            dispatcher.register(
                ClientCommands.literal("netmon")
                    .executes {
                        val mod = necroModule
                        if (mod != null) {
                            mod.toggle()
                            sendChat("§8[§aNetMon§8] §f${if (mod.isEnabled) "§aEnabled" else "§cDisabled"} §7(Configure in NecroClient ClickGUI -> HUD)")
                        } else {
                            standaloneEnabled = !standaloneEnabled
                            NetTelemetryCollector.active.set(standaloneEnabled)
                            sendChat("§8[§aNetMon§8] §f${if (standaloneEnabled) "§aEnabled" else "§cDisabled"}")
                        }
                        1
                    }
                    .then(
                        ClientCommands.literal("stats").executes {
                            val m = NetTelemetryCollector.snapshotMetrics()
                            sendChat(
                                String.format(
                                    Locale.US,
                                    "§8[§aNetMon§8] §fTPS: §a%.1f §7(MSPT %.1f±%.1fms) §7| §fPing: §e%dms §7| §bIN %.1fKB/s (%.0f/s) §7| §aOUT %.1fKB/s (%.0f/s)",
                                    m.tps, m.msptEst, m.tickJitterMs, m.pingMs,
                                    m.inBytesPerSec / 1024.0, m.s2cPps,
                                    m.outBytesPerSec / 1024.0, m.c2sPps
                                )
                            )
                            1
                        }
                    )
                    .then(
                        ClientCommands.literal("spam").executes {
                            standaloneConfig = standaloneConfig.copy(hideSpam = !standaloneConfig.hideSpam)
                            sendChat("§8[§aNetMon§8] §fHideSpam: ${if (standaloneConfig.hideSpam) "§aON" else "§cOFF"}" +
                                if (hookedIntoNecroClient) " §7(Use ClickGUI when NecroClient is active)" else "")
                            1
                        }
                    )
                    .then(
                        ClientCommands.literal("stream")
                            .executes {
                                standaloneConfig = standaloneConfig.copy(streamEnabled = !standaloneConfig.streamEnabled)
                                TelemetryStreamer.configure(
                                    standaloneConfig.streamEnabled,
                                    standaloneConfig.streamProtocol,
                                    standaloneConfig.streamPort
                                )
                                sendChat(
                                    "§8[§aNetMon§8] §fRust Stream: ${if (standaloneConfig.streamEnabled) "§aON" else "§cOFF"} " +
                                        "§7(127.0.0.1:${standaloneConfig.streamPort} ${standaloneConfig.streamProtocol.label})"
                                )
                                1
                            }
                            .then(
                                ClientCommands.literal("udp").executes {
                                    standaloneConfig = standaloneConfig.copy(streamEnabled = true, streamProtocol = NetMonitorConfig.StreamProtocol.UDP)
                                    TelemetryStreamer.configure(true, NetMonitorConfig.StreamProtocol.UDP, standaloneConfig.streamPort)
                                    sendChat("§8[§aNetMon§8] §fRust Stream: §aUDP §7-> 127.0.0.1:${standaloneConfig.streamPort}")
                                    1
                                }
                            )
                            .then(
                                ClientCommands.literal("tcp").executes {
                                    standaloneConfig = standaloneConfig.copy(streamEnabled = true, streamProtocol = NetMonitorConfig.StreamProtocol.TCP)
                                    TelemetryStreamer.configure(true, NetMonitorConfig.StreamProtocol.TCP, standaloneConfig.streamPort)
                                    sendChat("§8[§aNetMon§8] §fRust Stream: §aTCP §7-> 127.0.0.1:${standaloneConfig.streamPort}")
                                    1
                                }
                            )
                            .then(
                                ClientCommands.argument("port", IntegerArgumentType.integer(1024, 65535)).executes { ctx ->
                                    val p = IntegerArgumentType.getInteger(ctx, "port")
                                    standaloneConfig = standaloneConfig.copy(streamPort = p)
                                    TelemetryStreamer.configure(standaloneConfig.streamEnabled, standaloneConfig.streamProtocol, p)
                                    sendChat("§8[§aNetMon§8] §fRust Stream Port: §b$p")
                                    1
                                }
                            )
                    )
                    .then(
                        ClientCommands.literal("bungee").executes {
                            val b = NetTelemetryCollector.snapshotMetrics().bungee
                            sendChat(
                                "§8[§aNetMon§8] §fBungee: §e${b.state.label} §7[§b${b.protocolPhase}§7] | §fBrand: §a${b.serverBrand} " +
                                    "§7| §fSwitches: §e${b.switchCount} §7(last ${b.lastSwitchMs}ms) | §fChan: §7${b.lastPluginChannel}"
                            )
                            1
                        }
                    )
                    .then(
                        ClientCommands.literal("reset").executes {
                            NetTelemetryCollector.resetStats()
                            sendChat("§8[§aNetMon§8] §fTelemetry counters & history reset.")
                            1
                        }
                    )
            )
        }

        ClientTickEvents.END_CLIENT_TICK.register { mc ->
            if (hookedIntoNecroClient) return@register
            NetTelemetryCollector.active.set(standaloneEnabled)
            if (!standaloneEnabled) {
                TelemetryStreamer.configure(false, NetMonitorConfig.StreamProtocol.UDP, 25599)
                return@register
            }
            NetTelemetryCollector.tick(mc, standaloneConfig)
        }
    }

    companion object {
        const val MOD_ID = "necronetmonitor"

        @Volatile
        private var hookedIntoNecroClient: Boolean = false

        @Volatile
        private var necroModule: Module? = null

        @Volatile
        private var standaloneEnabled: Boolean = true

        @Volatile
        private var standaloneConfig: NetMonitorConfig = NetMonitorConfig()

        fun markHookedByNecroClient() {
            hookedIntoNecroClient = true
        }

        fun attachNecroModule(module: Module) {
            necroModule = module
        }

        private fun sendChat(msg: String) {
            val mc = Minecraft.getInstance()
            mc.player?.sendSystemMessage(Component.literal(msg))
        }
    }
}
