package com.necroclient.necroturbo;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

/**
 * Standalone Fabric 26.2 entrypoint for NecroTurbo.
 * Automatically hooks into NecroClient's ClickGUI when installed, and also provides /necroturbo commands.
 */
public class NecroTurboMod implements ClientModInitializer {
    public static final String MOD_ID = "necroturbo";
    private static volatile boolean hookedIntoNecroClient = false;

    public static void markHookedByNecroClient() {
        hookedIntoNecroClient = true;
    }

    @Override
    public void onInitializeClient() {
        ClientCommandRegistrationCallback.EVENT.register((dispatcher, registryAccess) ->
            dispatcher.register(ClientCommands.literal("necroturbo")
                .executes(ctx -> {
                    sendChat("§8[§aNecroTurbo§8] §fCulled last frame: §a"
                        + TurboConfig.lastCulledEntities + " §7entities, §a"
                        + TurboConfig.lastCulledBlockEntities + " §7block-entities. "
                        + (hookedIntoNecroClient ? "§7(Configure in NecroClient GUI)" : "§7Use /necroturbo extreme|balanced|off"));
                    return 1;
                })
                .then(ClientCommands.literal("extreme")
                    .executes(ctx -> {
                        TurboConfig.frameEnabled = true;
                        TurboConfig.cullingEnabled = true;
                        TurboConfig.particlesEnabled = true;
                        TurboConfig.halfFrameEntityCut = true;
                        TurboConfig.halfFrameBlockEntCut = true;
                        TurboConfig.motionDetailDrop = true;
                        TurboConfig.noEntityShadows = true;
                        TurboConfig.particleCapPerTick = 40;
                        sendChat("§8[§aNecroTurbo§8] §aEXTREME preset active §7(Half-Frame Cut + Aggressive Culling)");
                        return 1;
                    })
                )
                .then(ClientCommands.literal("balanced")
                    .executes(ctx -> {
                        TurboConfig.frameEnabled = true;
                        TurboConfig.cullingEnabled = true;
                        TurboConfig.particlesEnabled = true;
                        TurboConfig.halfFrameEntityCut = false;
                        TurboConfig.halfFrameBlockEntCut = false;
                        TurboConfig.motionDetailDrop = true;
                        TurboConfig.noEntityShadows = true;
                        TurboConfig.particleCapPerTick = 120;
                        sendChat("§8[§aNecroTurbo§8] §aBALANCED preset active §7(Zero-Flicker + SkyBlock Culling)");
                        return 1;
                    })
                )
                .then(ClientCommands.literal("off")
                    .executes(ctx -> {
                        TurboConfig.frameEnabled = false;
                        TurboConfig.cullingEnabled = false;
                        TurboConfig.particlesEnabled = false;
                        sendChat("§8[§aNecroTurbo§8] §cAll optimizations disabled.");
                        return 1;
                    })
                )
            )
        );

        ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            if (!hookedIntoNecroClient) {
                TurboConfig.onClientTick(mc);
            }
        });
    }

    private static void sendChat(String msg) {
        Minecraft mc = Minecraft.getInstance();
        if (mc != null && mc.player != null) {
            mc.player.sendSystemMessage(Component.literal(msg));
        }
    }
}
