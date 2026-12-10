package com.necroclient.render;

import com.necroclient.module.ModuleManager;
import com.necroclient.theme.NecroTheme;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.gizmos.GizmoStyle;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Renders subtle sky rings (no crosshair lines) and pulsing target block outline.
 * 100% Blaze3D Gizmos (Vulkan + OpenGL compatible).
 */
public final class SkyAtmosphereRenderer {
    private SkyAtmosphereRenderer() {}

    public static void render(Minecraft client) {
        ModuleManager mm = ModuleManager.getInstance();
        if (client.player == null || client.level == null) {
            return;
        }

        if (mm.skyAtmosphere.isEnabled()) {
            renderSkyRings(client, mm);
        }
        if (mm.targetOutline.isEnabled()) {
            renderTargetOutline(client, mm);
        }
    }

    private static void renderSkyRings(Minecraft client, ModuleManager mm) {
        Vec3 pos = client.player.position();
        double radius = mm.skyGridRadius.getValue();
        float alpha = mm.skyAuroraAlpha.getFloat();
        double skyY = mm.handsSkyHeight.getValue() + 18.0;

        int accent = NecroTheme.getAccent();
        int ringColor = NecroTheme.withAlpha(accent, alpha * 0.45f);
        int dimRingColor = NecroTheme.withAlpha(NecroTheme.getAccentDim(), alpha * 0.35f);

        Vec3 center = new Vec3(pos.x, skyY, pos.z);
        Gizmos.circle(center, (float) radius, GizmoStyle.stroke(ringColor, 1.6f));
        Gizmos.circle(center, (float) (radius * 0.65), GizmoStyle.stroke(dimRingColor, 1.2f));
    }

    private static void renderTargetOutline(Minecraft client, ModuleManager mm) {
        HitResult hit = client.hitResult;
        if (hit instanceof BlockHitResult bhr && hit.getType() == HitResult.Type.BLOCK) {
            BlockPos bp = bhr.getBlockPos();
            float width = mm.targetLineWidth.getFloat();
            float pulse = mm.targetPulse.getValue() ? (0.55f + 0.45f * NecroTheme.pulse(3.5)) : 0.90f;
            int stroke = NecroTheme.withAlpha(NecroTheme.getAccent(), pulse);
            int fill = NecroTheme.withAlpha(NecroTheme.getAccentDim(), 0.22f * pulse);
            Gizmos.cuboid(bp, GizmoStyle.strokeAndFill(stroke, width, fill));
        }
    }
}
