package com.necroclient.render;

import com.necroclient.module.ModuleManager;
import com.necroclient.theme.NecroTheme;
import com.necroclient.util.SkyBlockHealthParser;
import net.minecraft.client.Minecraft;
import net.minecraft.gizmos.GizmoStyle;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.phys.Vec3;

/**
 * Renders sleek floating 3D deep-black & emerald health bars above nearby mobs.
 */
public final class MobHealthBarRenderer {
    private MobHealthBarRenderer() {}

    public static void render(Minecraft client) {
        ModuleManager mm = ModuleManager.getInstance();
        if (!mm.mobHealthBars.isEnabled() || client.player == null || client.level == null) {
            return;
        }

        double maxRange = mm.hpBarRange.getValue();
        double maxRangeSq = maxRange * maxRange;
        double barW = mm.hpBarWidth.getValue();
        double barH = 0.14;
        double reachSq = mm.hitboxReach.getValue() * mm.hitboxReach.getValue();

        Vec3 eyePos = client.player.getEyePosition(1.0f);
        Vec3 camPos = eyePos;

        int accent = NecroTheme.getAccent();
        int bright = NecroTheme.getAccentBright();

        for (Entity entity : client.level.entitiesForRendering()) {
            if (!(entity instanceof LivingEntity living) || entity == client.player || entity instanceof ArmorStand || !living.isAlive()) {
                continue;
            }
            if (entity.distanceToSqr(client.player) > maxRangeSq) {
                continue;
            }

            SkyBlockHealthParser.HealthInfo hp = SkyBlockHealthParser.resolve(client, living);
            float hpPct = hp.ratio();
            boolean inReach = entity.getBoundingBox().distanceToSqr(eyePos) <= reachSq
                || ArrowTrajectoryRenderer.isBowTargeted(entity);

            Vec3 center = entity.position().add(0, entity.getBbHeight() + 0.42, 0);
            Vec3 toCam = camPos.subtract(center);
            Vec3 horiz = new Vec3(toCam.x, 0, toCam.z);
            if (horiz.lengthSqr() < 1e-4) continue;
            Vec3 right = new Vec3(-horiz.z, 0, horiz.x).normalize();

            Vec3 bl = center.subtract(right.scale(barW * 0.5)).add(0, -barH * 0.5, 0);
            Vec3 br = center.add(right.scale(barW * 0.5)).add(0, -barH * 0.5, 0);
            Vec3 tr = br.add(0, barH, 0);
            Vec3 tl = bl.add(0, barH, 0);

            int borderCol = inReach ? 0xFFFF2438 : NecroTheme.withAlpha(accent, 0.9f);
            Gizmos.rect(bl, br, tr, tl, GizmoStyle.strokeAndFill(borderCol, 1.6f, 0xCC040705));

            if (hpPct > 0.01f) {
                double pad = 0.03;
                double fillLen = (barW - pad * 2.0) * hpPct;
                Vec3 fbl = bl.add(right.scale(pad)).add(0, 0.02, 0);
                Vec3 fbr = fbl.add(right.scale(fillLen));
                Vec3 ftr = fbr.add(0, barH - 0.04, 0);
                Vec3 ftl = fbl.add(0, barH - 0.04, 0);
                int fillCol = inReach ? 0xEEFF2438 : NecroTheme.withAlpha(bright, 0.92f);
                Gizmos.rect(fbl, fbr, ftr, ftl, GizmoStyle.fill(fillCol));
            }
        }
    }
}
