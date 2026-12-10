package com.necroclient.ct26;

import com.mojang.brigadier.arguments.StringArgumentType;
import com.necroclient.ct26.engine.CtModuleImporter;
import com.necroclient.ct26.engine.CtRuntime;
import com.necroclient.ct26.engine.CtTrigger;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.client.message.v1.ClientSendMessageEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

import java.util.Arrays;

/**
 * Clean, Anti-RAT Sandboxed ChatTriggers 26.2 port for Minecraft 26.2 (Native Vulkan + OpenGL).
 * Works standalone AND automatically hooks into NecroClient when installed.
 */
public class ChatTriggers26Mod implements ClientModInitializer {
    public static final String MOD_ID = "chattriggers26";

    private static volatile boolean enabled = true;
    private static ClientLevel lastLevel = null;

    public static void setEnabled(boolean value) {
        enabled = value;
    }

    public static boolean isEnabled() {
        return enabled;
    }

    @Override
    public void onInitializeClient() {
        CtRuntime rt = CtRuntime.getInstance();
        rt.reloadAll();

        // /ct command suite (load, modules, sandbox, help)
        ClientCommandRegistrationCallback.EVENT.register((dispatcher, registryAccess) -> {
            var ctNode = ClientCommands.literal("ct")
                .executes(ctx -> {
                    sendHelp();
                    return 1;
                })
                .then(ClientCommands.literal("load")
                    .executes(ctx -> {
                        int count = rt.reloadAll();
                        send("Reloaded §a" + count + " §fmodule(s) from §7config/ChatTriggers/modules/");
                        return 1;
                    })
                )
                .then(ClientCommands.literal("reload")
                    .executes(ctx -> {
                        int count = rt.reloadAll();
                        send("Reloaded §a" + count + " §fmodule(s).");
                        return 1;
                    })
                )
                .then(ClientCommands.literal("import")
                    .then(ClientCommands.argument("module", StringArgumentType.word())
                        .executes(ctx -> {
                            String mod = StringArgumentType.getString(ctx, "module");
                            CtModuleImporter.importModuleAsync(mod);
                            return 1;
                        })
                    )
                )
                .then(ClientCommands.literal("delete")
                    .then(ClientCommands.argument("module", StringArgumentType.word())
                        .executes(ctx -> {
                            String mod = StringArgumentType.getString(ctx, "module");
                            boolean ok = CtModuleImporter.deleteModule(mod);
                            send(ok ? "Deleted module §c" + mod : "§cModule not found: " + mod);
                            return 1;
                        })
                    )
                )
                .then(ClientCommands.literal("modules")
                    .executes(ctx -> {
                        var mods = rt.getLoadedModules();
                        if (mods.isEmpty()) {
                            send("§7No modules loaded. Put JS modules in §fconfig/ChatTriggers/modules/");
                        } else {
                            send("Loaded modules (§a" + mods.size() + "§f): §a" + String.join("§7, §a", mods));
                        }
                        return 1;
                    })
                )
                .then(ClientCommands.literal("run")
                    .then(ClientCommands.argument("cmd", StringArgumentType.greedyString())
                        .executes(ctx -> {
                            String raw = StringArgumentType.getString(ctx, "cmd").trim();
                            String[] parts = raw.split("\\s+");
                            String name = parts[0];
                            String[] args = parts.length > 1 ? Arrays.copyOfRange(parts, 1, parts.length) : new String[0];
                            if (!rt.dispatchCommand(name, args)) {
                                send("§cNo CT26 command registered with name: " + name);
                            }
                            return 1;
                        })
                    )
                )
                .then(ClientCommands.literal("help")
                    .executes(ctx -> {
                        sendHelp();
                        return 1;
                    })
                );
            dispatcher.register(ctNode);

            // Also register any already-loaded JS module commands directly as client commands
            for (CtTrigger t : rt.getTriggers()) {
                if ("command".equals(t.type) && t.getCommandName() != null) {
                    String cmdName = t.getCommandName();
                    dispatcher.register(ClientCommands.literal(cmdName)
                        .executes(ctx -> {
                            rt.dispatchCommand(cmdName, new String[0]);
                            return 1;
                        })
                        .then(ClientCommands.argument("args", StringArgumentType.greedyString())
                            .executes(ctx -> {
                                String raw = StringArgumentType.getString(ctx, "args").trim();
                                rt.dispatchCommand(cmdName, raw.isEmpty() ? new String[0] : raw.split("\\s+"));
                                return 1;
                            })
                        )
                    );
                }
            }
        });

        // Intercept dynamic JS module commands even after /ct load without restarting!
        ClientSendMessageEvents.ALLOW_COMMAND.register(command -> {
            if (!enabled || command == null || command.isBlank()) return true;
            String[] parts = command.trim().split("\\s+");
            String name = parts[0];
            String[] args = parts.length > 1 ? Arrays.copyOfRange(parts, 1, parts.length) : new String[0];
            if (rt.dispatchCommand(name, args)) {
                return false; // Handled locally by CT26 JS module, don't send to server!
            }
            return true;
        });

        // Chat & ActionBar triggers (with cancel(event) support!)
        ClientReceiveMessageEvents.ALLOW_GAME.register((message, overlay) -> {
            if (!enabled) return true;
            return !rt.onChat(message, overlay);
        });

        // Tick, Step, WorldLoad, WorldUnload
        ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            if (!enabled || mc == null) return;
            if (mc.level != lastLevel) {
                if (lastLevel != null) rt.dispatchSimple("worldUnload");
                lastLevel = mc.level;
                if (lastLevel != null) rt.dispatchSimple("worldLoad");
            }
            if (mc.player != null && mc.level != null) {
                rt.onTick();
            }
        });

        // 2D HUD Overlay triggers (Vulkan + OpenGL native via GuiGraphicsExtractor)
        HudElementRegistry.addLast(Identifier.parse("chattriggers26:overlay"), (g, dt) -> {
            if (!enabled) return;
            Minecraft mc = Minecraft.getInstance();
            if (mc == null || mc.player == null || mc.gui.hud.isHidden()) return;
            rt.onRenderOverlay(g);
        });

        // 3D World triggers (Vulkan + OpenGL native via Blaze3D Gizmos)
        LevelRenderEvents.BEFORE_GIZMOS.register(ctx -> {
            if (!enabled) return;
            Minecraft mc = Minecraft.getInstance();
            if (mc == null || mc.player == null || mc.level == null) return;
            float pt = mc.getDeltaTracker().getGameTimeDeltaPartialTick(true);
            rt.onRenderWorld(pt);
        });
    }

    private static void sendHelp() {
        send("§aChatTriggers 26.2 §7(Sandboxed | Vulkan + OpenGL)");
        send("§f/ct import <name> §7- Download & install a module from chattriggers.com");
        send("§f/ct delete <name> §7- Delete an installed module");
        send("§f/ct load §7- Hot-reload all JS modules in config/ChatTriggers/modules/");
        send("§f/ct modules §7- List loaded modules");
        send("§f/ct run <cmd> [args] §7- Run a module command");
        send("§7Anti-RAT Sandbox: §a" + (CtRuntime.getInstance().isSandboxEnabled() ? "ON" : "OFF"));
    }

    private static void send(String msg) {
        Minecraft mc = Minecraft.getInstance();
        if (mc != null && mc.player != null) {
            mc.player.sendSystemMessage(Component.literal("§8[§aCT26§8] §f" + msg));
        }
    }
}
