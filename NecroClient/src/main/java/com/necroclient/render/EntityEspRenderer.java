package com.necroclient.render;

import com.necroclient.module.ModuleManager;
import com.necroclient.theme.NecroTheme;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.gizmos.GizmoStyle;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ambient.Bat;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.monster.Ghast;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

/**
 * Reliable Player & Hypixel SkyBlock Entity ESP.
 * Uses Minecraft 26.2 Blaze3D Gizmos + native Glow Outline so it works on both
 * Native Vulkan and OpenGL backends with smooth partialTick interpolation.
 */
public final class EntityEspRenderer {
    private EntityEspRenderer() {}

    public record EspMatch(int strokeColor, int fillColor, String tag) {}

    public static void render(Minecraft client) {
        ModuleManager mm = ModuleManager.getInstance();
        if (!mm.entityEsp.isEnabled() || client.player == null || client.level == null) {
            return;
        }

        double range = mm.espRange.getValue();
        double rangeSq = range * range;
        boolean tracers = mm.espTracers.getValue();
        boolean labels = mm.espLabels.getValue();

        float partialTick = client.getDeltaTracker().getGameTimeDeltaPartialTick(true);
        Vec3 camOrigin = client.player.getEyePosition(partialTick)
            .add(client.player.getViewVector(partialTick).scale(1.2));

        Set<Integer> renderedIds = new HashSet<>();

        // 1. Explicitly iterate all loaded players first so Player ESP never misses anyone
        if (mm.espPlayers.getValue() || mm.espInvis.getValue()) {
            for (Player player : client.level.players()) {
                if (player == client.player || !player.isAlive()) continue;
                if (player.distanceToSqr(client.player) > rangeSq) continue;
                EspMatch match = classify(client, player, mm);
                if (match != null) {
                    renderedIds.add(player.getId());
                    drawEsp(client, player, match, partialTick, camOrigin, tracers, labels);
                }
            }
        }

        // 2. Iterate all other entities (Dungeon Bats, Starred Mobs, Slayers, SkyBlock Specials)
        for (Entity entity : client.level.entitiesForRendering()) {
            if (entity == client.player || renderedIds.contains(entity.getId())) continue;
            if (entity.distanceToSqr(client.player) > rangeSq) continue;
            if (entity instanceof LivingEntity living && !living.isAlive()) continue;

            EspMatch match = classify(client, entity, mm);
            if (match == null) continue;

            renderedIds.add(entity.getId());
            drawEsp(client, entity, match, partialTick, camOrigin, tracers, labels);
        }
    }

    private static void drawEsp(
        Minecraft client, Entity entity, EspMatch match,
        float partialTick, Vec3 camOrigin, boolean tracers, boolean labels
    ) {
        Vec3 interpOffset = entity.getPosition(partialTick).subtract(entity.position());
        AABB box = entity.getBoundingBox().move(interpOffset).inflate(0.04);

        Gizmos.cuboid(box, GizmoStyle.strokeAndFill(match.strokeColor(), 2.2f, match.fillColor())).setAlwaysOnTop();

        if (labels) {
            double dist = Math.sqrt(entity.distanceToSqr(client.player));
            String text = match.tag() + " [" + (int) Math.round(dist) + "m]";
            Gizmos.billboardTextOverMob(entity, 0, text, match.strokeColor(), 0.72f).setAlwaysOnTop();
        }

        if (tracers) {
            Gizmos.line(camOrigin, box.getCenter(), NecroTheme.withAlpha(match.strokeColor(), 0.72f), 1.4f).setAlwaysOnTop();
        }
    }

    /**
     * Used by both Gizmo rendering and native Glow Outline mixins (Vulkan + OpenGL).
     */
    public static EspMatch classify(Minecraft client, Entity entity, ModuleManager mm) {
        if (entity == null || client == null || client.player == null || entity == client.player) {
            return null;
        }
        double range = mm.espRange.getValue();
        if (entity.distanceToSqr(client.player) > range * range) {
            return null;
        }

        // Players (and Shadow Assassins / Dungeon Player-model minibosses)
        if (entity instanceof Player player) {
            String pName = player.getName().getString();
            boolean isDungeonBossPlayer = isDungeonPlayerMiniboss(pName);

            if (isDungeonBossPlayer && mm.espStarred.getValue()) {
                return new EspMatch(0xFFFFC82E, 0x26FFC82E, pName);
            }

            if (mm.espIgnoreNpcs.getValue() && isLikelyHypixelNpc(client, player)) {
                return null;
            }

            if (player.isInvisible()) {
                if (mm.espInvis.getValue()) {
                    return new EspMatch(0xFFFF2EE6, 0x2AFF2EE6, pName + " (INVIS)");
                }
                return null;
            }
            if (mm.espPlayers.getValue()) {
                return new EspMatch(0xFF00FFD0, 0x2400FFD0, pName);
            }
            return null;
        }

        // Dungeon Secret Bats
        if (entity instanceof Bat && mm.espBats.getValue()) {
            int batStroke = NecroTheme.withAlpha(NecroTheme.getAccentBright(), 0.98f);
            int batFill = NecroTheme.withAlpha(NecroTheme.getAccent(), 0.28f);
            return new EspMatch(batStroke, batFill, "Secret Bat");
        }

        // Invisible Sneaky Creepers / Ghosts
        if (entity instanceof Creeper && entity.isInvisible() && (mm.espInvis.getValue() || mm.espSkyblockSpecials.getValue())) {
            return new EspMatch(0xFF38FF88, 0x2838FF88, "Ghost/Creeper");
        }

        // Powder Ghasts in Dwarven Mines
        if (entity instanceof Ghast && mm.espSkyblockSpecials.getValue()) {
            return new EspMatch(0xFFFFAA00, 0x26FFAA00, "Powder Ghast");
        }

        // Custom-named Hypixel SkyBlock entities (including ArmorStand nametags / Wither Keys / Pests / Slayers)
        String rawName = getCleanName(entity);
        if (rawName.isEmpty()) {
            return null;
        }

        // Wither Key / Blood Key (usually ArmorStands in Dungeons)
        if (mm.espSkyblockSpecials.getValue() && (rawName.contains("Wither Key") || rawName.contains("Blood Key"))) {
            int col = rawName.contains("Blood") ? 0xFFFF2438 : 0xFF38FFD0;
            return new EspMatch(col, (col & 0x00FFFFFF) | 0x30000000, rawName);
        }

        if (entity instanceof ArmorStand) {
            return null;
        }

        // Slayer Bosses
        if (mm.espSlayers.getValue() && isSlayerBoss(rawName)) {
            return new EspMatch(0xFFFF2438, 0x2AFF2438, trimLabel(rawName));
        }

        // Starred Dungeon Mobs & Minibosses
        if (mm.espStarred.getValue() && isStarredOrMiniboss(rawName)) {
            return new EspMatch(0xFFFFC82E, 0x24FFC82E, trimLabel(rawName));
        }

        // SkyBlock Special Mobs (Goblins, Pests, Pelts, Treasure Hoarders, Star Sentries, Mimic)
        if (mm.espSkyblockSpecials.getValue() && isSkyblockSpecial(rawName)) {
            return new EspMatch(0xFF38D4FF, 0x2638D4FF, trimLabel(rawName));
        }

        return null;
    }

    public static int getGlowColor(Minecraft client, Entity entity) {
        ModuleManager mm = ModuleManager.getInstance();
        if (!mm.entityEsp.isEnabled() || !mm.espGlow.getValue()) {
            return -1;
        }
        EspMatch match = classify(client, entity, mm);
        return match != null ? (match.strokeColor() & 0x00FFFFFF) : -1;
    }

    private static boolean isLikelyHypixelNpc(Minecraft client, Player player) {
        // Real Minecraft player UUIDs are version 4; Hypixel hub NPCs use version 2 UUIDs or are absent from tab list
        if (player.getUUID().version() == 2) {
            return true;
        }
        String name = player.getName().getString();
        if (name.isEmpty() || name.startsWith("CIT-") || name.contains("[NPC]")) {
            return true;
        }
        ClientPacketListener conn = client.getConnection();
        if (conn != null && conn.getPlayerInfo(player.getUUID()) == null) {
            // If they aren't in tab list AND have a non-v4 UUID, almost certainly an NPC
            return player.getUUID().version() != 4;
        }
        return false;
    }

    private static boolean isDungeonPlayerMiniboss(String name) {
        return name.contains("Shadow Assassin")
            || name.contains("Lost Adventurer")
            || name.contains("Angry Archaeologist")
            || name.contains("Frozen Adventurer")
            || name.contains("King Midas");
    }

    private static boolean isSlayerBoss(String name) {
        return name.contains("Revenant Horror")
            || name.contains("Atoned Horror")
            || name.contains("Tarantula Broodfather")
            || name.contains("Sven Packmaster")
            || name.contains("Voidgloom Seraph")
            || name.contains("Inferno Demonlord")
            || name.contains("Riftstalker Bloodfiend");
    }

    private static boolean isStarredOrMiniboss(String name) {
        return name.contains("✯")
            || name.contains("☠")
            || name.contains("﴾")
            || isDungeonPlayerMiniboss(name);
    }

    private static boolean isSkyblockSpecial(String name) {
        String lower = name.toLowerCase(Locale.ROOT);
        return lower.contains("golden goblin")
            || lower.contains("diamond goblin")
            || lower.contains("powder ghast")
            || lower.contains("treasure hoarder")
            || lower.contains("star sentry")
            || lower.contains("pest")
            || lower.contains("fly") && lower.contains("❤")
            || lower.contains("beetle") && lower.contains("❤")
            || lower.contains("mosquito") && lower.contains("❤")
            || lower.contains("cricket") && lower.contains("❤")
            || lower.contains("earthworm") && lower.contains("❤")
            || lower.contains("locust") && lower.contains("❤")
            || lower.contains("mite") && lower.contains("❤")
            || lower.contains("moth") && lower.contains("❤")
            || lower.contains("slug") && lower.contains("❤")
            || lower.contains("rat") && lower.contains("❤")
            || lower.contains("trackable")
            || lower.contains("untrackable")
            || lower.contains("undetected")
            || lower.contains("endangered")
            || lower.contains("elusive")
            || lower.contains("mimic");
    }

    private static String getCleanName(Entity entity) {
        if (!entity.hasCustomName() || entity.getCustomName() == null) {
            return "";
        }
        return entity.getCustomName().getString().replaceAll("§.", "").trim();
    }

    private static String trimLabel(String s) {
        return s.length() > 24 ? s.substring(0, 24) : s;
    }
}
