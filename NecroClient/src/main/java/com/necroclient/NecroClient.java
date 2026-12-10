package com.necroclient;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.necroclient.api.NecroAddon;
import com.necroclient.api.NecroAddonRegistry;
import com.necroclient.gui.HudEditScreen;
import com.necroclient.gui.NecroClickGuiScreen;
import net.fabricmc.loader.api.FabricLoader;
import com.necroclient.hud.NecroHudRenderer;
import com.necroclient.module.ModuleManager;
import com.necroclient.render.ArrowTrajectoryRenderer;
import com.necroclient.render.BlockEspRenderer;
import com.necroclient.render.DropBeamRenderer;
import com.necroclient.render.EntityEspRenderer;
import com.necroclient.render.EntityHitboxRenderer;
import com.necroclient.render.ExplosionEffectRenderer;
import com.necroclient.render.HitSparkRenderer;
import com.necroclient.render.HoloSkeletonHandRenderer;
import com.necroclient.render.MobHealthBarRenderer;
import com.necroclient.render.SkeletonWingsRenderer;
import com.necroclient.render.SkyAtmosphereRenderer;
import com.necroclient.render.StorageEspRenderer;
import com.necroclient.render.TrailRenderer;
import com.necroclient.render.WaypointRenderer;
import com.necroclient.shady.ShadyAddonsManager;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import org.lwjgl.glfw.GLFW;

import java.util.Locale;

public class NecroClient implements ClientModInitializer {
    public static final String MOD_ID = "necroclient";
    private KeyMapping clickGuiKey;
    private KeyMapping ghostBlockKey;
    private double lastSyncedMasterVol = -1.0;

    @Override
    public void onInitializeClient() {
        // Discover and register external Fabric addons before loading saved config
        NecroAddonRegistry addons = NecroAddonRegistry.getInstance();
        for (NecroAddon addon : FabricLoader.getInstance().getEntrypoints("necroclient-addon", NecroAddon.class)) {
            try {
                addon.onRegister(addons);
                addons.markAddonLoaded(addon.getAddonId());
            } catch (Exception e) {
                e.printStackTrace();
            }
        }

        ModuleManager.getInstance().load();

        // Keybind (Right Shift) to open Module Matrix anytime
        clickGuiKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(
            "key.necroclient.clickgui",
            InputConstants.Type.KEYSYM,
            GLFW.GLFW_KEY_RIGHT_SHIFT,
            KeyMapping.Category.MISC
        ));
        ghostBlockKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(
            "key.necroclient.ghostblock",
            InputConstants.Type.KEYSYM,
            GLFW.GLFW_KEY_G,
            KeyMapping.Category.MISC
        ));

        ClientReceiveMessageEvents.GAME.register((message, overlay) -> ShadyAddonsManager.onChatMessage(message));

        // Client commands: /necro, /necro esp ..., /necro wp ...
        ClientCommandRegistrationCallback.EVENT.register((dispatcher, registryAccess) ->
            dispatcher.register(ClientCommands.literal("necro")
                .executes(ctx -> {
                    Minecraft mc = Minecraft.getInstance();
                    mc.execute(() -> mc.gui.setScreen(new NecroClickGuiScreen(false)));
                    return 1;
                })
                .then(ClientCommands.literal("hud")
                    .executes(ctx -> {
                        Minecraft mc = Minecraft.getInstance();
                        mc.execute(() -> mc.gui.setScreen(new HudEditScreen()));
                        return 1;
                    })
                )
                .then(ClientCommands.literal("esp")
                    .then(ClientCommands.literal("add")
                        .then(ClientCommands.argument("block", StringArgumentType.greedyString())
                            .executes(ctx -> {
                                String block = StringArgumentType.getString(ctx, "block");
                                ModuleManager mm = ModuleManager.getInstance();
                                mm.blockEsp.setEnabled(true);
                                mm.blockEspCustom.setValue(true);
                                boolean added = mm.addCustomEspBlock(block);
                                BlockEspRenderer.forceRescan();
                                sendChat(added ? "Added to BlockESP: §a" + block : "Already in BlockESP: §e" + block);
                                return 1;
                            })
                        )
                    )
                    .then(ClientCommands.literal("remove")
                        .then(ClientCommands.argument("block", StringArgumentType.greedyString())
                            .executes(ctx -> {
                                String block = StringArgumentType.getString(ctx, "block");
                                boolean removed = ModuleManager.getInstance().removeCustomEspBlock(block);
                                BlockEspRenderer.forceRescan();
                                sendChat(removed ? "Removed from BlockESP: §c" + block : "Not in BlockESP: §7" + block);
                                return 1;
                            })
                        )
                    )
                    .then(ClientCommands.literal("addtarget")
                        .executes(ctx -> {
                            Minecraft mc = Minecraft.getInstance();
                            if (mc.level != null && mc.hitResult instanceof BlockHitResult bhr && mc.hitResult.getType() == HitResult.Type.BLOCK) {
                                Block b = mc.level.getBlockState(bhr.getBlockPos()).getBlock();
                                String id = BuiltInRegistries.BLOCK.getKey(b).toString();
                                ModuleManager mm = ModuleManager.getInstance();
                                mm.blockEsp.setEnabled(true);
                                mm.blockEspCustom.setValue(true);
                                mm.addCustomEspBlock(id);
                                BlockEspRenderer.forceRescan();
                                sendChat("Added targeted block to BlockESP: §a" + id);
                            } else {
                                sendChat("§cLook at a block first to add it to BlockESP.");
                            }
                            return 1;
                        })
                    )
                    .then(ClientCommands.literal("removetarget")
                        .executes(ctx -> {
                            Minecraft mc = Minecraft.getInstance();
                            if (mc.level != null && mc.hitResult instanceof BlockHitResult bhr && mc.hitResult.getType() == HitResult.Type.BLOCK) {
                                Block b = mc.level.getBlockState(bhr.getBlockPos()).getBlock();
                                String id = BuiltInRegistries.BLOCK.getKey(b).toString();
                                boolean removed = ModuleManager.getInstance().removeCustomEspBlock(id);
                                BlockEspRenderer.forceRescan();
                                sendChat(removed ? "Removed targeted block: §c" + id : "§7Not in BlockESP: " + id);
                            } else {
                                sendChat("§cLook at a block first.");
                            }
                            return 1;
                        })
                    )
                    .then(ClientCommands.literal("list")
                        .executes(ctx -> {
                            var set = ModuleManager.getInstance().getCustomEspBlocks();
                            sendChat(set.isEmpty() ? "§7Custom BlockESP list is empty. Use /necro esp addtarget" : "§aCustom BlockESP: §f" + String.join(", ", set));
                            return 1;
                        })
                    )
                    .then(ClientCommands.literal("clear")
                        .executes(ctx -> {
                            ModuleManager.getInstance().clearCustomEspBlocks();
                            BlockEspRenderer.forceRescan();
                            sendChat("§cCleared custom BlockESP list.");
                            return 1;
                        })
                    )
                    .then(ClientCommands.literal("only")
                        .then(ClientCommands.argument("preset", StringArgumentType.word())
                            .executes(ctx -> applyEspOnlyPreset(StringArgumentType.getString(ctx, "preset")))
                        )
                    )
                )
                .then(ClientCommands.literal("wp")
                    .then(ClientCommands.literal("add")
                        .then(ClientCommands.argument("name", StringArgumentType.greedyString())
                            .executes(ctx -> {
                                Minecraft mc = Minecraft.getInstance();
                                if (mc.player != null) {
                                    String name = StringArgumentType.getString(ctx, "name");
                                    ModuleManager.getInstance().waypoints.setEnabled(true);
                                    WaypointRenderer.add(name, mc.player.blockPosition());
                                    sendChat("Added waypoint §a" + name + " §7at " + mc.player.blockPosition().toShortString());
                                }
                                return 1;
                            })
                        )
                    )
                    .then(ClientCommands.literal("remove")
                        .then(ClientCommands.argument("name", StringArgumentType.greedyString())
                            .executes(ctx -> {
                                String name = StringArgumentType.getString(ctx, "name");
                                boolean ok = WaypointRenderer.remove(name);
                                sendChat(ok ? "Removed waypoint §c" + name : "§7Waypoint not found: " + name);
                                return 1;
                            })
                        )
                    )
                    .then(ClientCommands.literal("list")
                        .executes(ctx -> {
                            var all = WaypointRenderer.getAll();
                            sendChat(all.isEmpty() ? "§7No waypoints set. Use /necro wp add <name>" : "§aWaypoints: §f" + String.join(", ", all.keySet()));
                            return 1;
                        })
                    )
                    .then(ClientCommands.literal("clear")
                        .executes(ctx -> {
                            WaypointRenderer.clear();
                            sendChat("§cCleared all waypoints.");
                            return 1;
                        })
                    )
                )
            )
        );

        ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            if (mc == null || mc.player == null) return;
            ModuleManager mm = ModuleManager.getInstance();
            if (mm.soundFilter.isEnabled()) {
                double mv = mm.masterVolume.getValue();
                if (Math.abs(mv - lastSyncedMasterVol) > 0.005) {
                    lastSyncedMasterVol = mv;
                    mc.options.getSoundSourceOptionInstance(SoundSource.MASTER).set(mv);
                }
            }
            NecroAddonRegistry.getInstance().dispatchTick(mc);
            BlockEspRenderer.tick(mc);
            ShadyAddonsManager.tick(mc);
            while (ghostBlockKey.consumeClick()) {
                ShadyAddonsManager.createGhostBlock(mc);
            }
            while (clickGuiKey.consumeClick()) {
                if (mc.gui.screen() == null) {
                    mc.gui.setScreen(new NecroClickGuiScreen(false));
                }
            }
        });

        // Register HUD overhaul (Hotbar, Crosshair, TargetHUD, ScreenAura, Chains, ArrayList, Keystrokes)
        NecroHudRenderer.register();

        // Spawn hit sparks + custom hit sound + track TargetHUD target when attacking entities
        AttackEntityCallback.EVENT.register((player, world, hand, entity, hitResult) -> {
            if (world.isClientSide() && player == Minecraft.getInstance().player) {
                HitSparkRenderer.spawnBurst(entity);
                ExplosionEffectRenderer.playHitSound(entity);
                if (entity instanceof LivingEntity living) {
                    NecroHudRenderer.setCombatTarget(living);
                }
            }
            return InteractionResult.PASS;
        });

        // Register 3D Blaze3D/Gizmo world renderers (100% Native Vulkan + OpenGL compatible)
        LevelRenderEvents.BEFORE_GIZMOS.register(context -> {
            Minecraft mc = Minecraft.getInstance();
            if (mc == null || mc.player == null || mc.level == null) return;
            HoloSkeletonHandRenderer.render(mc);
            ArrowTrajectoryRenderer.render(mc);
            EntityHitboxRenderer.render(mc);
            EntityEspRenderer.render(mc);
            BlockEspRenderer.render(mc);
            StorageEspRenderer.render(mc);
            WaypointRenderer.render(mc);
            ShadyAddonsManager.renderWorld(mc);
            DropBeamRenderer.render(mc);
            MobHealthBarRenderer.render(mc);
            TrailRenderer.render(mc);
            HitSparkRenderer.render(mc);
            ExplosionEffectRenderer.render(mc);
            SkeletonWingsRenderer.render(mc);
            SkyAtmosphereRenderer.render(mc);
            NecroAddonRegistry.getInstance().dispatchWorld(mc);
        });
    }

    private static int applyEspOnlyPreset(String rawPreset) {
        ModuleManager mm = ModuleManager.getInstance();
        String p = rawPreset.toLowerCase(Locale.ROOT);
        switch (p) {
            case "titanium", "mithril", "gemstones", "chests", "skulls", "levers", "shrooms", "custom" -> {
                mm.blockEsp.setEnabled(true);
                mm.blockEspTitanium.setValue("titanium".equals(p));
                mm.blockEspMithril.setValue("mithril".equals(p));
                mm.blockEspGemstones.setValue("gemstones".equals(p));
                mm.blockEspChests.setValue("chests".equals(p));
                mm.blockEspSkulls.setValue("skulls".equals(p));
                mm.blockEspLevers.setValue("levers".equals(p));
                mm.blockEspShrooms.setValue("shrooms".equals(p));
                mm.blockEspCustom.setValue("custom".equals(p));
                mm.save();
                BlockEspRenderer.forceRescan();
                sendChat("BlockESP set to ONLY: §a" + p);
            }
            case "bats", "players", "invis", "starred", "slayers", "specials" -> {
                mm.entityEsp.setEnabled(true);
                mm.espPlayers.setValue("players".equals(p));
                mm.espInvis.setValue("invis".equals(p));
                mm.espBats.setValue("bats".equals(p));
                mm.espStarred.setValue("starred".equals(p));
                mm.espSlayers.setValue("slayers".equals(p));
                mm.espSkyblockSpecials.setValue("specials".equals(p));
                mm.save();
                sendChat("EntityESP set to ONLY: §a" + p);
            }
            default -> sendChat("§cUnknown preset. Use: titanium, mithril, gemstones, chests, skulls, levers, shrooms, custom, bats, players, invis, starred, slayers, specials");
        }
        return 1;
    }

    private static void sendChat(String msg) {
        Minecraft mc = Minecraft.getInstance();
        if (mc != null && mc.player != null) {
            mc.player.sendSystemMessage(Component.literal("§8[§aNecro§8] §f" + msg));
        }
    }
}
