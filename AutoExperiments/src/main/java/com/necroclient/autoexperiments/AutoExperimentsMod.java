package com.necroclient.autoexperiments;

import com.necroclient.autoexperiments.fishing.NecroAutoFishingFeature;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

/**
 * Standalone Fabric 26.2 entrypoint for AutoExperiments.
 * Automatically yields to NecroAutoExperimentsAddon when NecroClient is installed.
 */
public class AutoExperimentsMod implements ClientModInitializer {
    public static final String MOD_ID = "autoexperiments";

    private static volatile boolean hookedIntoNecroClient = false;
    private static boolean standaloneEnabled = true;
    private static boolean standaloneCloseOnMax = false;
    private static int standaloneSerums = 0;

    public static void markHookedByNecroClient() {
        hookedIntoNecroClient = true;
    }

    @Override
    public void onInitializeClient() {
        ClientCommandRegistrationCallback.EVENT.register((dispatcher, registryAccess) -> {
            dispatcher.register(ClientCommands.literal("autoexp")
                .executes(ctx -> {
                    standaloneEnabled = !standaloneEnabled;
                    sendChat("§8[§aAutoExp§8] §f" + (standaloneEnabled ? "§aEnabled" : "§cDisabled")
                        + (hookedIntoNecroClient ? " §7(Configure in NecroClient GUI)" : ""));
                    return 1;
                })
                .then(ClientCommands.literal("failmode")
                    .executes(ctx -> {
                        standaloneCloseOnMax = !standaloneCloseOnMax;
                        sendChat("§8[§aAutoExp§8] §fOn Max Bonus: "
                            + (standaloneCloseOnMax ? "§aInstant Close" : "§eClick Wrong Slot (Fail)"));
                        return 1;
                    })
                )
                .then(ClientCommands.literal("serum")
                    .executes(ctx -> {
                        standaloneSerums = (standaloneSerums + 1) % 4;
                        sendChat("§8[§aAutoExp§8] §fMetaphysical Serums: §a" + standaloneSerums
                            + " §7(Stops after round " + (9 - standaloneSerums) + ")");
                        return 1;
                    })
                )
            );
            NecroAutoFishingFeature.registerCommands(dispatcher, () -> hookedIntoNecroClient);
        });

        ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            NecroAutoFishingFeature.tickStandalone(mc, hookedIntoNecroClient);
            if (hookedIntoNecroClient) return;
            if (!standaloneEnabled) {
                ExperimentSolver.reset();
                return;
            }
            ExperimentSolver.tick(mc, new ExperimentSolver.Config(
                true, true, 340, 90, 9, 9, standaloneSerums, standaloneCloseOnMax
            ));
        });
    }

    private static void sendChat(String msg) {
        Minecraft mc = Minecraft.getInstance();
        if (mc != null && mc.player != null) {
            mc.player.sendSystemMessage(Component.literal(msg));
        }
    }
}
