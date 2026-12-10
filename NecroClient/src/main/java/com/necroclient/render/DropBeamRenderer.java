package com.necroclient.render;

import com.necroclient.module.ModuleManager;
import com.necroclient.theme.NecroTheme;
import net.minecraft.client.Minecraft;
import net.minecraft.gizmos.GizmoStyle;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.phys.Vec3;

/**
 * Renders vertical 3D rarity-colored neon beams on dropped items for instant SkyBlock drop visibility.
 */
public final class DropBeamRenderer {
    private DropBeamRenderer() {}

    public static void render(Minecraft client) {
        ModuleManager mm = ModuleManager.getInstance();
        if (!mm.dropBeams.isEnabled() || client.player == null || client.level == null) {
            return;
        }

        double height = mm.dropBeamHeight.getValue();
        boolean rings = mm.dropBeamRings.getValue();

        for (Entity entity : client.level.entitiesForRendering()) {
            if (!(entity instanceof ItemEntity item) || !item.isAlive()) {
                continue;
            }
            double maxDist = mm.effectRange.isEnabled() ? mm.dropBeamDist.getValue() : 48.0;
            if (item.distanceToSqr(client.player) > maxDist * maxDist) {
                continue;
            }

            int color = resolveRarityColor(item.getItem());
            Vec3 base = item.position().add(0, 0.08, 0);
            Vec3 top = base.add(0, height, 0);

            Gizmos.line(base, top, NecroTheme.withAlpha(color, 0.85f), 2.5f);
            Gizmos.line(base, base.add(0, height * 0.45, 0), NecroTheme.withAlpha(color, 0.98f), 4.0f);

            if (rings) {
                float pulse = 0.35f + 0.10f * NecroTheme.pulse(3.5);
                Gizmos.circle(base, pulse, GizmoStyle.stroke(NecroTheme.withAlpha(color, 0.9f), 2.0f));
            }
        }
    }

    private static int resolveRarityColor(ItemStack stack) {
        String raw = stack.getHoverName().getString();
        // Check SkyBlock rarity color codes if present in display name
        if (raw.contains("§6")) return 0xFFFFB800; // Legendary
        if (raw.contains("§d")) return 0xFFFF44CC; // Mythic
        if (raw.contains("§b")) return 0xFF00FFFF; // Divine
        if (raw.contains("§5")) return 0xFFB84DFF; // Epic
        if (raw.contains("§9")) return 0xFF3B82FF; // Rare
        if (raw.contains("§a")) return 0xFF00FF66; // Uncommon
        if (raw.contains("§c")) return 0xFFFF3344; // Special

        Rarity r = stack.getRarity();
        return switch (r) {
            case UNCOMMON -> 0xFF00FF66;
            case RARE -> 0xFF00D0FF;
            case EPIC -> 0xFFB84DFF;
            default -> 0xFFD0DCD4;
        };
    }
}
