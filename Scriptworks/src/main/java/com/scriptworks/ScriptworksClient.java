package com.scriptworks;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gizmos.GizmoStyle;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.lwjgl.glfw.GLFW;

import java.util.Locale;
import java.util.Set;

public class ScriptworksClient implements ClientModInitializer {
    public static final String MOD_ID = "scriptworks";
    private static ScriptworksClient instance;

    private boolean active = false;
    private final ScriptEngine scriptEngine = new ScriptEngine();
    private BlockPos lastUnderPos = null;

    // Hotkey toggle
    private KeyMapping toggleKeyBinding;

    // Runtime tracking
    private long activeStartTime = 0;

    // Stuck detection
    private Vec3 lastStuckPos = null;
    private int stuckTicks = 0;

    public static ScriptworksClient getInstance() {
        return instance;
    }

    public ScriptEngine getScriptEngine() {
        return scriptEngine;
    }

    public boolean isActive() {
        return active;
    }

    public String getFormattedUptime() {
        if (!active || activeStartTime == 0) {
            return "00:00:00";
        }
        long diff = (System.currentTimeMillis() - activeStartTime) / 1000;
        long h = diff / 3600;
        long m = (diff % 3600) / 60;
        long s = diff % 60;
        return String.format(Locale.ROOT, "%02d:%02d:%02d", h, m, s);
    }

    public boolean startScript(String scriptName, String scriptContent) {
        Minecraft client = Minecraft.getInstance();
        this.active = true;
        this.lastUnderPos = null;
        this.activeStartTime = System.currentTimeMillis();
        this.stuckTicks = 0;
        this.lastStuckPos = null;
        HudConfig.getInstance().setActiveScript(scriptName);

        scriptEngine.compileAndLoad(scriptContent);

        if (client != null && client.player != null) {
            client.player.sendSystemMessage(
                Component.literal("§d[Scriptworks] 🌸 Executing script §e" + scriptName + " §a🍃")
            );
        }
        return true;
    }

    public boolean toggleActive() {
        if (this.active) {
            disengage(Minecraft.getInstance(), "Script stopped by user.");
            return false;
        } else {
            String currentName = HudConfig.getInstance().getActiveScript();
            String content = ScriptManager.getInstance().getScript(currentName);
            if (content == null) {
                // Fallback to first script if current not found
                var names = ScriptManager.getInstance().getScriptNames();
                if (!names.isEmpty()) {
                    currentName = names.get(0);
                    content = ScriptManager.getInstance().getScript(currentName);
                }
            }

            if (content != null) {
                return startScript(currentName, content);
            } else {
                Minecraft client = Minecraft.getInstance();
                if (client != null && client.player != null) {
                    client.player.sendSystemMessage(
                        Component.literal("§c[Scriptworks] No active script found! Open /scriptworks to select or create a script.")
                    );
                }
                return false;
            }
        }
    }

    public void disengage(Minecraft client, String reason) {
        this.active = false;
        this.lastUnderPos = null;
        this.activeStartTime = 0;
        this.stuckTicks = 0;
        this.lastStuckPos = null;

        this.scriptEngine.triggerStop(client);
        this.scriptEngine.reset(client);

        if (reason != null && client != null && client.player != null) {
            client.player.sendSystemMessage(Component.literal("§d[Scriptworks] ✿ " + reason));
        }
    }

    @Override
    public void onInitializeClient() {
        instance = this;

        // Initialize configs and script manager
        HudConfig.getInstance();
        ScriptManager.getInstance();

        // Register toggle keybind (default 'H', rebindable in Controls)
        toggleKeyBinding = KeyMappingHelper.registerKeyMapping(new KeyMapping(
            "key.scriptworks.toggle",
            InputConstants.Type.KEYSYM,
            GLFW.GLFW_KEY_H,
            KeyMapping.Category.MISC
        ));

        // Register client commands
        ClientCommandRegistrationCallback.EVENT.register((dispatcher, registryAccess) -> {
            // /scriptworks or /sw opens the executor GUI
            dispatcher.register(ClientCommands.literal("scriptworks")
                .executes(context -> {
                    Minecraft client = Minecraft.getInstance();
                    client.execute(() -> {
                        client.gui.setScreen(new ScriptworksExecutorScreen());
                    });
                    return 1;
                })
            );

            dispatcher.register(ClientCommands.literal("sw")
                .executes(context -> {
                    Minecraft client = Minecraft.getInstance();
                    client.execute(() -> {
                        client.gui.setScreen(new ScriptworksExecutorScreen());
                    });
                    return 1;
                })
            );

            // /togglefarm toggles active script (backwards-compatible with previous user command)
            dispatcher.register(ClientCommands.literal("togglefarm")
                .executes(context -> {
                    boolean state = toggleActive();
                    context.getSource().sendFeedback(
                        Component.literal("§d[Scriptworks] 🌸 Script " + (state ? "§aRUNNING 🍃" : "§cSTOPPED ✿"))
                    );
                    return 1;
                })
            );
        });

        // Register client tick event
        ClientTickEvents.END_CLIENT_TICK.register(this::onClientTick);

        // Register on-screen HUD (Catppuccin Pastel Floral Theme)
        HudElementRegistry.addLast(Identifier.parse("scriptworks:hud"), (graphicsExtractor, deltaTracker) -> {
            HudConfig hudConfig = HudConfig.getInstance();
            if (!hudConfig.isHudEnabled()) {
                return;
            }
            Minecraft client = Minecraft.getInstance();
            if (client == null || client.player == null) {
                return;
            }

            int hx = hudConfig.getHudX();
            int hy = hudConfig.getHudY();

            // Background card & top accent bar (Catppuccin Mocha)
            graphicsExtractor.fill(hx - 4, hy - 4, hx + 164, hy + 50, CatppuccinTheme.BASE);
            graphicsExtractor.fill(hx - 4, hy - 4, hx + 164, hy - 2, active ? CatppuccinTheme.MINT : CatppuccinTheme.SAKURA);

            graphicsExtractor.text(client.font, "🌸 Scriptworks 🌿", hx, hy, CatppuccinTheme.SAKURA);
            graphicsExtractor.text(client.font, "Status: " + (active ? "§aRUNNING 🍃" : "§cIDLE ✿"), hx, hy + 11, CatppuccinTheme.TEXT);
            graphicsExtractor.text(client.font, "Script: §b" + hudConfig.getActiveScript(), hx, hy + 22, CatppuccinTheme.SKY);
            graphicsExtractor.text(client.font, "Speed: §e" + String.format(Locale.ROOT, "%.1f", hudConfig.getFarmSpeed()) + " 🌾", hx, hy + 33, CatppuccinTheme.SUBTEXT_0);
            graphicsExtractor.text(client.font, "Uptime: §f" + getFormattedUptime() + " ☁", hx, hy + 42, CatppuccinTheme.SUBTEXT_1);
        });

        // Register World Block Markers: sleek, minimal marker on the currently locked target block only
        LevelRenderEvents.BEFORE_GIZMOS.register(context -> {
            if (!HudConfig.getInstance().isMarkersEnabled() || !active) {
                return;
            }
            Minecraft client = Minecraft.getInstance();
            if (client == null || client.player == null || client.level == null) {
                return;
            }

            BlockPos targetPos = scriptEngine.getLockedMiningPos();
            if (targetPos != null) {
                boolean isTitanium = scriptEngine.isCurrentTargetTitanium();
                int outlineColor = isTitanium ? CatppuccinTheme.ROSE : CatppuccinTheme.MINT;
                int fillColor = isTitanium ? 0x33FF9EBA : 0x22A6F3A6;
                Gizmos.cuboid(targetPos, GizmoStyle.strokeAndFill(outlineColor, 2.0f, fillColor));
            }
        });
    }

    private void onClientTick(Minecraft client) {
        if (client == null || client.player == null) {
            return;
        }

        // Check hotkey toggle
        while (toggleKeyBinding.consumeClick()) {
            boolean state = toggleActive();
            client.player.sendSystemMessage(
                Component.literal("§d[Scriptworks] 🌸 Script " + (state ? "§aRUNNING 🍃" : "§cSTOPPED ✿"))
            );
        }

        if (!active || client.level == null) {
            return;
        }

        // Check if player is removed / dead
        if (client.player.isRemoved()) {
            disengage(client, "Player removed, automation stopped.");
            return;
        }

        // Stuck detection
        if (HudConfig.getInstance().isStuckDetection() && scriptEngine.isMoving()) {
            Vec3 pos = client.player.position();
            if (lastStuckPos != null && pos.distanceToSqr(lastStuckPos) < 0.005) {
                stuckTicks++;
                if (stuckTicks >= 35) { // ~1.75 seconds stuck while moving
                    scriptEngine.triggerStuck(client);
                    return;
                }
            } else {
                stuckTicks = 0;
                lastStuckPos = pos;
            }
        } else {
            stuckTicks = 0;
            lastStuckPos = null;
        }

        // Robust underfoot block detection (handles farmland Y-offset, speed momentum, edges)
        BlockPos feetPos = client.player.blockPosition();
        BlockPos feetBelow = feetPos.below();
        BlockPos onPos = client.player.getOnPos();
        BlockPos exactBelow = BlockPos.containing(client.player.getX(), client.player.getY() - 0.2, client.player.getZ());

        // Find candidate block position prioritizing scripted blocks
        BlockPos targetPos = null;
        Identifier targetId = null;

        BlockPos[] candidates = new BlockPos[] { onPos, feetBelow, exactBelow, feetPos };
        for (BlockPos candidate : candidates) {
            BlockState bstate = client.level.getBlockState(candidate);
            if (!bstate.isAir()) {
                Identifier id = BuiltInRegistries.BLOCK.getKey(bstate.getBlock());
                if (scriptEngine.hasTrigger(id)) {
                    targetPos = candidate;
                    targetId = id;
                    break;
                }
            }
        }

        // True void emergency stop: only trigger if player falls below Y=0 (void drop)
        if (client.player.getY() < 0) {
            scriptEngine.triggerFalling(client);
            return;
        }

        // Step onto new block position
        if (targetPos != null && !targetPos.equals(lastUnderPos)) {
            lastUnderPos = targetPos;
            scriptEngine.triggerBlock(targetId);
        }

        // Crosshair looking_at detection
        if (client.hitResult instanceof net.minecraft.world.phys.BlockHitResult bhr) {
            BlockState hitState = client.level.getBlockState(bhr.getBlockPos());
            if (!hitState.isAir()) {
                Identifier hitId = BuiltInRegistries.BLOCK.getKey(hitState.getBlock());
                if (scriptEngine.hasLookingAtTrigger(hitId)) {
                    scriptEngine.triggerLookingAt(hitId);
                }
            }
        }

        // Update movement stall tracking for farming and navigation macros
        scriptEngine.updateStallTracking(client);

        // Execute active script step and handle timed releases
        scriptEngine.tick(client);
    }
}
