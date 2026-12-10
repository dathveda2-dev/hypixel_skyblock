package com.necroclient.autoexperiments.fishing

import com.mojang.brigadier.CommandDispatcher
import com.necroclient.api.NecroAddonRegistry
import com.necroclient.module.Module
import com.necroclient.module.ModuleCategory
import com.necroclient.module.ModuleManager
import com.necroclient.module.setting.BoolSetting
import com.necroclient.module.setting.ModeSetting
import com.necroclient.module.setting.SliderSetting
import net.fabricmc.fabric.api.client.command.v2.ClientCommands
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource
import net.minecraft.client.Minecraft
import net.minecraft.network.chat.Component
import java.util.Locale

/**
 * Kotlin bridge registering the AutoFishing module (with full NecroClient ClickGUI options +
 * draggable HUD) and standalone `/autofish` client commands.
 */
object NecroAutoFishingFeature {
    private var necroModule: Module? = null
    private var detectModeSetting: ModeSetting? = null
    private var lavaFishingSetting: BoolSetting? = null
    private var slugModeSetting: BoolSetting? = null
    private var weaponKillSetting: BoolSetting? = null

    // Standalone fallback state (used when NecroClient is not installed)
    @Volatile
    private var standaloneEnabled: Boolean = false
    private var standaloneConfig: AutoFishingConfig = AutoFishingConfig()

    @JvmStatic
    fun registerWithNecroClient(registry: NecroAddonRegistry) {
        val mod = registry.registerModule(
            Module(
                "AutoFishing",
                "Kotlin SkyBlock AutoFisher (Hypixel !!! stand, lava/slug mode, anti-AFK, SC guard, HUD)",
                ModuleCategory.CLIENT,
                false
            )
        )
        necroModule = mod

        // Detection & Mode
        val detectMode = mod.addSetting(
            ModeSetting("DetectMode", "Bite detection engine", "Auto", "Auto", "ArmorStand", "Bobber", "Hybrid")
        )
        detectModeSetting = detectMode
        val lavaFishing = mod.addSetting(
            BoolSetting("LavaFishing", "Crimson Isle lava mode (ignores lava bounce)", false)
        )
        lavaFishingSetting = lavaFishing
        val slugMode = mod.addSetting(
            BoolSetting("SlugMode", "Wait minimum seconds before reeling (Slugfish Trophy Fish)", false)
        )
        slugModeSetting = slugMode
        val slugWaitSec = mod.addSetting(
            SliderSetting("SlugWait", "Minimum cast duration in SlugMode (sec)", 20.0, 10.0, 35.0, 1.0)
        )

        // Timing & Humanization
        val reelDelay = mod.addSetting(
            SliderSetting("ReelDelay", "Base reaction delay before reeling in (ms)", 180.0, 50.0, 800.0, 10.0)
        )
        val recastDelay = mod.addSetting(
            SliderSetting("RecastDelay", "Base delay after reeling before recasting (ms)", 320.0, 100.0, 1500.0, 20.0)
        )
        val delayJitter = mod.addSetting(
            SliderSetting("DelayJitter", "Random +/- timing variance (ms)", 85.0, 0.0, 250.0, 5.0)
        )
        val maxCastSec = mod.addSetting(
            SliderSetting("MaxCastTime", "Auto-recast timeout if cast stalls (sec)", 45.0, 15.0, 120.0, 5.0)
        )
        val bobberDip = mod.addSetting(
            SliderSetting("BobberDip", "Bobber downward velocity threshold", 0.08, 0.02, 0.25, 0.01)
        )

        // Rod & Safety
        val autoCast = mod.addSetting(
            BoolSetting("AutoCast", "Automatically cast & recast fishing rod", true)
        )
        val autoRodSwap = mod.addSetting(
            BoolSetting("AutoRodSwap", "Auto-select fishing rod from hotbar", true)
        )
        val pauseInGui = mod.addSetting(
            BoolSetting("PauseInGui", "Pause auto-fishing while any GUI/chat is open", true)
        )
        val stopOnMove = mod.addSetting(
            BoolSetting("StopOnMove", "Pause while actively walking/moving", false)
        )

        // Anti-AFK
        val antiAfkMode = mod.addSetting(
            ModeSetting("AntiAfk", "Subtle anti-AFK movement mode", "MicroLook", "Off", "MicroLook", "StrafeTap", "Both")
        )
        val lookJitter = mod.addSetting(
            SliderSetting("LookJitter", "Max Anti-AFK micro-look offset (degrees)", 2.5, 0.5, 8.0, 0.5)
        )
        val afkInterval = mod.addSetting(
            SliderSetting("AfkInterval", "Seconds between Anti-AFK micro-nudges", 18.0, 5.0, 60.0, 1.0)
        )

        // Sea Creature Guard, Weapon Swap & Feedback
        val pauseOnSc = mod.addSetting(
            BoolSetting("PauseOnSC", "Pause recasting when a Sea Creature/mob is nearby", true)
        )
        val scRadius = mod.addSetting(
            SliderSetting("SCRadius", "Sea Creature proximity radius (blocks)", 6.0, 3.0, 14.0, 0.5)
        )
        val weaponKill = mod.addSetting(
            BoolSetting("WeaponKill", "Swap to weapon slot and right-click via keyUse", false)
        )
        weaponKillSetting = weaponKill
        val weaponTrigger = mod.addSetting(
            ModeSetting("WeaponTrig", "When to trigger weapon swap & right-click", "OnSC", "OnSC", "EveryCatch", "Both")
        )
        val weaponSlot = mod.addSetting(
            SliderSetting("WeaponSlot", "Hotbar slot (1-9) of your weapon", 1.0, 1.0, 9.0, 1.0)
        )
        val weaponClicks = mod.addSetting(
            SliderSetting("WeaponClicks", "Right-click count with weapon per trigger", 2.0, 1.0, 8.0, 1.0)
        )
        val weaponDelay = mod.addSetting(
            SliderSetting("WeaponDelay", "Delay between weapon right-clicks (ms)", 260.0, 120.0, 1000.0, 20.0)
        )
        val weaponLookDown = mod.addSetting(
            BoolSetting("LookDown", "Smoothly GCD-look down while clicking weapon (e.g. Hyperion)", false)
        )
        val alertSound = mod.addSetting(
            BoolSetting("AlertSound", "Play audio ping on bite & Sea Creature alert", true)
        )
        val showHud = mod.addSetting(
            BoolSetting("ShowHud", "Render draggable AutoFishing status HUD", true)
        )

        fun snapshotConfig(): AutoFishingConfig = AutoFishingConfig(
            detectMode = AutoFishingConfig.DetectMode.fromLabel(detectMode.value),
            lavaFishing = lavaFishing.value,
            slugMode = slugMode.value,
            slugWaitSec = slugWaitSec.value,
            reelDelayMs = reelDelay.int,
            recastDelayMs = recastDelay.int,
            delayJitterMs = delayJitter.int,
            maxCastSec = maxCastSec.int,
            bobberDipThreshold = bobberDip.value,
            autoCast = autoCast.value,
            autoRodSwap = autoRodSwap.value,
            pauseInGui = pauseInGui.value,
            stopOnMove = stopOnMove.value,
            antiAfkMode = AutoFishingConfig.AntiAfkMode.fromLabel(antiAfkMode.value),
            lookJitterDeg = lookJitter.value,
            afkIntervalSec = afkInterval.int,
            pauseOnSeaCreature = pauseOnSc.value,
            seaCreatureRadius = scRadius.value,
            weaponKill = weaponKill.value,
            weaponTrigger = AutoFishingConfig.WeaponTrigger.fromLabel(weaponTrigger.value),
            weaponSlot = weaponSlot.int,
            weaponClicks = weaponClicks.int,
            weaponDelayMs = weaponDelay.int,
            weaponLookDown = weaponLookDown.value,
            alertSound = alertSound.value,
            showHud = showHud.value,
        )

        registry.registerHudBox(
            AutoFishingHud.HUD_KEY,
            "AutoFishing",
            8,
            190,
            AutoFishingHud.BOX_WIDTH,
            AutoFishingHud.BOX_HEIGHT
        )

        registry.registerTickListener { mc ->
            if (!mod.isEnabled) {
                AutoFishingEngine.reset(mc)
                return@registerTickListener
            }
            AutoFishingEngine.tick(mc, snapshotConfig())
        }

        registry.registerHudRenderer { g, mc ->
            if (!mod.isEnabled || !showHud.value) return@registerHudRenderer
            val pos = ModuleManager.getInstance().getHudPos(AutoFishingHud.HUD_KEY, 8, 190)
            AutoFishingHud.render(g, mc, pos[0], pos[1], snapshotConfig())
        }
    }

    @JvmStatic
    fun tickStandalone(mc: Minecraft, hookedIntoNecroClient: Boolean) {
        if (hookedIntoNecroClient) return
        if (!standaloneEnabled) {
            AutoFishingEngine.reset(mc)
            return
        }
        AutoFishingEngine.tick(mc, standaloneConfig)
    }

    @JvmStatic
    fun registerCommands(dispatcher: CommandDispatcher<FabricClientCommandSource>, hookedIntoNecroClient: () -> Boolean) {
        dispatcher.register(
            ClientCommands.literal("autofish")
                .executes {
                    val mod = necroModule
                    if (mod != null) {
                        mod.toggle()
                        sendChat("§8[§aAutoFish§8] §f${if (mod.isEnabled) "§aEnabled" else "§cDisabled"} §7(Configure options in NecroClient ClickGUI)")
                    } else {
                        standaloneEnabled = !standaloneEnabled
                        sendChat("§8[§aAutoFish§8] §f${if (standaloneEnabled) "§aEnabled" else "§cDisabled"}")
                    }
                    1
                }
                .then(
                    ClientCommands.literal("mode").executes {
                        val setting = detectModeSetting
                        if (setting != null) {
                            setting.cycle(1)
                            sendChat("§8[§aAutoFish§8] §fDetectMode: §a${setting.value}")
                        } else {
                            val modes = AutoFishingConfig.DetectMode.entries
                            val next = modes[(standaloneConfig.detectMode.ordinal + 1) % modes.size]
                            standaloneConfig = standaloneConfig.copy(detectMode = next)
                            sendChat("§8[§aAutoFish§8] §fDetectMode: §a${next.label}")
                        }
                        1
                    }
                )
                .then(
                    ClientCommands.literal("slug").executes {
                        val setting = slugModeSetting
                        if (setting != null) {
                            setting.setValue(!setting.value)
                            sendChat("§8[§aAutoFish§8] §fSlugMode (20s wait): ${if (setting.value) "§aON" else "§cOFF"}")
                        } else {
                            standaloneConfig = standaloneConfig.copy(slugMode = !standaloneConfig.slugMode)
                            sendChat("§8[§aAutoFish§8] §fSlugMode (20s wait): ${if (standaloneConfig.slugMode) "§aON" else "§cOFF"}")
                        }
                        1
                    }
                )
                .then(
                    ClientCommands.literal("lava").executes {
                        val setting = lavaFishingSetting
                        if (setting != null) {
                            setting.setValue(!setting.value)
                            sendChat("§8[§aAutoFish§8] §fLavaFishing: ${if (setting.value) "§aON" else "§cOFF"}")
                        } else {
                            standaloneConfig = standaloneConfig.copy(lavaFishing = !standaloneConfig.lavaFishing)
                            sendChat("§8[§aAutoFish§8] §fLavaFishing: ${if (standaloneConfig.lavaFishing) "§aON" else "§cOFF"}")
                        }
                        1
                    }
                )
                .then(
                    ClientCommands.literal("weapon").executes {
                        val setting = weaponKillSetting
                        if (setting != null) {
                            setting.setValue(!setting.value)
                            sendChat("§8[§aAutoFish§8] §fWeaponKill: ${if (setting.value) "§aON" else "§cOFF"}")
                        } else {
                            standaloneConfig = standaloneConfig.copy(weaponKill = !standaloneConfig.weaponKill)
                            sendChat("§8[§aAutoFish§8] §fWeaponKill (Slot ${standaloneConfig.weaponSlot}): ${if (standaloneConfig.weaponKill) "§aON" else "§cOFF"}")
                        }
                        1
                    }
                )
                .then(
                    ClientCommands.literal("stats").executes {
                        val cph = String.format(Locale.US, "%.1f", AutoFishingEngine.catchesPerHour())
                        sendChat("§8[§aAutoFish§8] §fState: §e${AutoFishingEngine.state.label} §7| §fCatches: §a${AutoFishingEngine.totalCatches} §7(§b$cph/hr§7) §7| §fLast: §f${AutoFishingEngine.lastBiteSource}")
                        1
                    }
                )
                .then(
                    ClientCommands.literal("reset").executes {
                        AutoFishingEngine.resetStats()
                        sendChat("§8[§aAutoFish§8] §fSession stats reset.")
                        1
                    }
                )
        )
    }

    private fun sendChat(msg: String) {
        val mc = Minecraft.getInstance()
        mc.player?.sendSystemMessage(Component.literal(msg))
    }
}
