package com.necroclient.render;

import com.necroclient.module.ModuleManager;
import com.necroclient.theme.NecroTheme;
import net.minecraft.client.Minecraft;
import net.minecraft.gizmos.GizmoStyle;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Renders smooth 3D entity hitboxes that turn red ONLY when:
 * 1) The entity is within melee reach AND you are looking directly at it, OR
 * 2) A Shortbow / Terminator trajectory line crosses its hitbox.
 * 100% Blaze3D Gizmos (Native Vulkan + OpenGL compatible).
 */
public final class EntityHitboxRenderer {
    private EntityHitboxRenderer() {}

    public static void render(Minecraft client) {
        ModuleManager mm = ModuleManager.getInstance();
        if (!mm.entityHitboxes.isEnabled() || client.player == null || client.level == null) {
            return;
        }

        double reach = mm.hitboxReach.getValue();
        double reachSq = reach * reach;
        double maxRange = mm.hitboxMaxRange.getValue();
        double maxRangeSq = maxRange * maxRange;
        float lineWidth = mm.hitboxLineWidth.getFloat();
        boolean showPlayers = mm.hitboxPlayers.getValue();
        boolean showMobs = mm.hitboxMobs.getValue();

        float partialTick = client.getDeltaTracker().getGameTimeDeltaPartialTick(true);
        Vec3 eyePos = client.player.getEyePosition(partialTick);
        Vec3 lookVec = client.player.getViewVector(partialTick).normalize();
        Vec3 reachEnd = eyePos.add(lookVec.scale(reach));

        int greenStroke = NecroTheme.withAlpha(NecroTheme.getAccent(), 0.78f);
        int greenFill = NecroTheme.withAlpha(NecroTheme.getAccentDim(), 0.12f);
        int redStroke = 0xFFFF2438;
        int redFill = 0x2EFF2438;

        for (Entity entity : client.level.entitiesForRendering()) {
            if (!(entity instanceof LivingEntity living) || entity == client.player || !living.isAlive()) {
                continue;
            }
            boolean isPlayer = entity instanceof Player;
            if (isPlayer && !showPlayers) continue;
            if (!isPlayer && !showMobs) continue;

            if (entity.distanceToSqr(client.player) > maxRangeSq) {
                continue;
            }

            Vec3 interpOffset = entity.getPosition(partialTick).subtract(entity.position());
            AABB box = entity.getBoundingBox().move(interpOffset);

            // Turn red ONLY when looking at entity within reach, OR when a bow trajectory line crosses it
            boolean inReachAndAimed = box.distanceToSqr(eyePos) <= reachSq
                && box.inflate(0.10).clip(eyePos, reachEnd).isPresent();
            boolean bowCrossed = ArrowTrajectoryRenderer.isBowTargeted(entity);
            boolean highlightRed = inReachAndAimed || bowCrossed;

            Gizmos.cuboid(
                box,
                GizmoStyle.strokeAndFill(
                    highlightRed ? redStroke : greenStroke,
                    highlightRed ? lineWidth + 0.6f : lineWidth,
                    highlightRed ? redFill : greenFill
                )
            );
        }
    }
}
