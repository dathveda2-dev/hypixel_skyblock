package com.necroclient.illegalmap;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

/**
 * Standalone Fabric 26.2 entrypoint for IllegalMap.
 * If NecroClient is installed, NecroIllegalMapAddon hooks directly into NecroClient's
 * ClickGUI, HUD Layout Editor, and config system so nothing renders twice.
 */
public class IllegalMapMod implements ClientModInitializer {
    public static final String MOD_ID = "illegalmap";

    private static volatile boolean hookedIntoNecroClient = false;
    private static boolean standaloneEnabled = true;
    private static boolean standaloneAlwaysShow = false;

    public static void markHookedByNecroClient() {
        hookedIntoNecroClient = true;
    }

    @Override
    public void onInitializeClient() {
        // Standalone /illegalmap toggle command (works with or without NecroClient)
        ClientCommandRegistrationCallback.EVENT.register((dispatcher, registryAccess) ->
            dispatcher.register(ClientCommands.literal("illegalmap")
                .executes(ctx -> {
                    standaloneEnabled = !standaloneEnabled;
                    Minecraft mc = Minecraft.getInstance();
                    if (mc != null && mc.player != null) {
                        mc.player.sendSystemMessage(Component.literal(
                            "§8[§aIllegalMap§8] §f" + (standaloneEnabled ? "§aEnabled" : "§cDisabled")
                        ));
                    }
                    return 1;
                })
                .then(ClientCommands.literal("preview")
                    .executes(ctx -> {
                        standaloneAlwaysShow = !standaloneAlwaysShow;
                        return 1;
                    })
                )
            )
        );

        // Standalone tick & HUD rendering (automatically yields when hooked into NecroClient)
        ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            if (hookedIntoNecroClient || !standaloneEnabled) return;
            IllegalMapScanner.tick(mc);
        });

        HudElementRegistry.addLast(Identifier.parse("illegalmap:standalone_hud"), (g, dt) -> {
            if (hookedIntoNecroClient || !standaloneEnabled) return;
            Minecraft mc = Minecraft.getInstance();
            if (mc == null || mc.player == null || mc.gui.hud.isHidden()) return;
            IllegalMapRenderer.render(g, mc, 8, 10, 1.0, true, true, standaloneAlwaysShow);
        });
    }
}
