package com.necroclient.render;

import com.necroclient.module.ModuleManager;
import com.necroclient.theme.NecroTheme;
import net.minecraft.client.Minecraft;
import net.minecraft.gizmos.GizmoStyle;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Hypixel SkyBlock Shortbow & Terminator Suite:
 * - Instant max-charge (3.0 b/t) arrow arc preview whenever holding any bow
 * - 3-line fan when holding Terminator (or Runaan's), 5-line fan for Hurricane
 * - Terminator Salvation laser preview line
 * - Juju / Explosive AoE splash ring at impact point
 * - Direct entity hit detection (turns arc crimson & highlights target + distance tag)
 * - Glowing neon trails behind in-flight arrows
 * 100% Blaze3D Gizmos (Native Vulkan + OpenGL compatible).
 */
public final class ArrowTrajectoryRenderer {
    private static final double FULL_CHARGE_SPEED = 3.0;
    private static final double ARROW_DRAG = 0.99;
    private static final double ARROW_GRAVITY = 0.05;

    private static final class ArrowHistory {
        final List<Vec3> points = new ArrayList<>();
        long lastSeenMs;
    }

    private static final Map<Integer, ArrowHistory> ARROW_TRAILS = new HashMap<>();
    private static final Set<Integer> BOW_HIT_ENTITY_IDS = new HashSet<>();

    private ArrowTrajectoryRenderer() {}

    public static boolean isBowTargeted(Entity entity) {
        return entity != null && BOW_HIT_ENTITY_IDS.contains(entity.getId());
    }

    public static void render(Minecraft client) {
        BOW_HIT_ENTITY_IDS.clear();
        ModuleManager mm = ModuleManager.getInstance();
        if (!mm.bowTrajectory.isEnabled() || client.player == null || client.level == null) {
            ARROW_TRAILS.clear();
            return;
        }

        // 1. Live in-flight arrow trails (even right after switching slots)
        if (mm.bowArrowTrails.getValue()) {
            renderFlightTrails(client);
        } else {
            ARROW_TRAILS.clear();
        }

        // 2. Check if player is holding a bow
        ItemStack held = client.player.getMainHandItem();
        if (!(held.getItem() instanceof BowItem)) {
            held = client.player.getOffhandItem();
            if (!(held.getItem() instanceof BowItem)) {
                return;
            }
        }

        String itemName = held.getHoverName().getString().replaceAll("§.", "").toLowerCase(Locale.ROOT);
        boolean isTerminator = itemName.contains("terminator");
        boolean isRunaan = itemName.contains("runaan");
        boolean isHurricane = itemName.contains("hurricane");
        boolean hasSplash = itemName.contains("juju") || itemName.contains("explosive") || isTerminator;

        float partialTick = client.getDeltaTracker().getGameTimeDeltaPartialTick(true);
        Vec3 eye = client.player.getEyePosition(partialTick);
        Vec3 look = client.player.getViewVector(partialTick).normalize();
        Vec3 right = look.cross(new Vec3(0, 1, 0));
        if (right.lengthSqr() < 1e-4) right = new Vec3(1, 0, 0);
        right = right.normalize();

        // Slight downward + right offset so the preview doesn't obscure crosshair center
        Vec3 startPos = eye.add(0, -0.10, 0).add(right.scale(0.08));

        int maxTicks = mm.bowMaxTicks.getInt();
        float lineWidth = mm.bowLineWidth.getFloat();
        boolean impactMarker = mm.bowImpactMarker.getValue();
        boolean entityCheck = mm.bowEntityCheck.getValue();
        boolean distTag = mm.bowDistTag.getValue();
        boolean splashRing = mm.bowSplashRing.getValue() && hasSplash;

        // Pre-collect nearby living entities once per frame
        List<LivingEntity> candidates = List.of();
        if (entityCheck) {
            candidates = new ArrayList<>();
            double maxDistSq = 150.0 * 150.0;
            for (Entity e : client.level.entitiesForRendering()) {
                if (e instanceof LivingEntity living && e != client.player && living.isAlive()) {
                    if (e.distanceToSqr(client.player) <= maxDistSq) {
                        candidates.add(living);
                    }
                }
            }
        }

        int centerColor = NecroTheme.getAccentBright();
        int sideColor = NecroTheme.getAccent();
        double spreadRad = Math.toRadians(mm.bowTermSpread.getValue());

        if (isTerminator || isRunaan) {
            traceArrow(client, startPos, look, maxTicks, lineWidth, centerColor, impactMarker, splashRing, distTag, candidates);
            traceArrow(client, startPos, rotateYaw(look, -spreadRad), maxTicks, lineWidth * 0.85f, sideColor, impactMarker, false, false, candidates);
            traceArrow(client, startPos, rotateYaw(look, spreadRad), maxTicks, lineWidth * 0.85f, sideColor, impactMarker, false, false, candidates);

            // Terminator Salvation Beam laser line preview
            if (isTerminator && mm.bowSalvationBeam.getValue()) {
                Vec3 beamEnd = eye.add(look.scale(32.0));
                BlockHitResult beamClip = client.level.clip(new ClipContext(
                    eye, beamEnd, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, client.player
                ));
                if (beamClip.getType() != HitResult.Type.MISS) {
                    beamEnd = beamClip.getLocation();
                }
                Gizmos.line(startPos, beamEnd, 0x99FF3864, 1.4f);
            }
        } else if (isHurricane) {
            traceArrow(client, startPos, look, maxTicks, lineWidth, centerColor, impactMarker, false, distTag, candidates);
            traceArrow(client, startPos, rotateYaw(look, -spreadRad), maxTicks, lineWidth * 0.8f, sideColor, impactMarker, false, false, candidates);
            traceArrow(client, startPos, rotateYaw(look, spreadRad), maxTicks, lineWidth * 0.8f, sideColor, impactMarker, false, false, candidates);
            traceArrow(client, startPos, rotateYaw(look, -spreadRad * 2.0), maxTicks, lineWidth * 0.7f, sideColor, false, false, false, candidates);
            traceArrow(client, startPos, rotateYaw(look, spreadRad * 2.0), maxTicks, lineWidth * 0.7f, sideColor, false, false, false, candidates);
        } else {
            traceArrow(client, startPos, look, maxTicks, lineWidth, centerColor, impactMarker, splashRing, distTag, candidates);
        }
    }

    private static void renderFlightTrails(Minecraft client) {
        long now = System.currentTimeMillis();
        float partialTick = client.getDeltaTracker().getGameTimeDeltaPartialTick(true);

        double trailDist = ModuleManager.getInstance().effectRange.isEnabled()
            ? ModuleManager.getInstance().globalEffectDist.getValue()
            : 140.0;
        double trailDistSq = trailDist * trailDist;

        for (Entity e : client.level.entitiesForRendering()) {
            if (!(e instanceof AbstractArrow arrow) || !arrow.isAlive()) continue;
            if (arrow.distanceToSqr(client.player) > trailDistSq) continue;
            if (arrow.getDeltaMovement().lengthSqr() < 0.01) continue;

            ArrowHistory hist = ARROW_TRAILS.computeIfAbsent(arrow.getId(), k -> new ArrowHistory());
            hist.lastSeenMs = now;
            Vec3 pos = arrow.getPosition(partialTick);
            if (hist.points.isEmpty() || hist.points.get(hist.points.size() - 1).distanceToSqr(pos) > 0.04) {
                hist.points.add(pos);
                if (hist.points.size() > 18) {
                    hist.points.remove(0);
                }
            }
        }

        int bright = NecroTheme.getAccentBright();
        Iterator<Map.Entry<Integer, ArrowHistory>> it = ARROW_TRAILS.entrySet().iterator();
        while (it.hasNext()) {
            ArrowHistory h = it.next().getValue();
            if (now - h.lastSeenMs > 450L) {
                it.remove();
                continue;
            }
            float ageFade = 1.0f - Math.min(1.0f, (now - h.lastSeenMs) / 450.0f);
            int n = h.points.size();
            for (int i = 1; i < n; i++) {
                float t = i / (float) n;
                int col = NecroTheme.withAlpha(bright, t * ageFade * 0.90f);
                Gizmos.line(h.points.get(i - 1), h.points.get(i), col, 2.2f * t + 0.6f);
            }
        }
    }

    private static void traceArrow(
        Minecraft client,
        Vec3 startPos,
        Vec3 dir,
        int maxTicks,
        float lineWidth,
        int baseColor,
        boolean impactMarker,
        boolean splashRing,
        boolean distTag,
        List<LivingEntity> candidates
    ) {
        Vec3 pos = startPos;
        Vec3 vel = dir.normalize().scale(FULL_CHARGE_SPEED);

        List<Vec3> points = new ArrayList<>(maxTicks + 1);
        points.add(pos);

        Vec3 hitPos = null;
        LivingEntity hitEntity = null;

        for (int tick = 0; tick < maxTicks; tick++) {
            Vec3 next = pos.add(vel);

            BlockHitResult blockHit = client.level.clip(new ClipContext(
                pos, next, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, client.player
            ));
            Vec3 segmentEnd = (blockHit.getType() != HitResult.Type.MISS) ? blockHit.getLocation() : next;

            double bestDistSq = pos.distanceToSqr(segmentEnd);
            LivingEntity closestEnt = null;
            Vec3 closestEntHit = null;

            if (!candidates.isEmpty()) {
                for (LivingEntity e : candidates) {
                    AABB bb = e.getBoundingBox().inflate(0.30);
                    Optional<Vec3> clip = bb.clip(pos, segmentEnd);
                    if (clip.isPresent()) {
                        double dSq = pos.distanceToSqr(clip.get());
                        if (dSq < bestDistSq) {
                            bestDistSq = dSq;
                            closestEnt = e;
                            closestEntHit = clip.get();
                        }
                    }
                }
            }

            if (closestEnt != null) {
                points.add(closestEntHit);
                hitPos = closestEntHit;
                hitEntity = closestEnt;
                BOW_HIT_ENTITY_IDS.add(closestEnt.getId());
                break;
            }

            if (blockHit.getType() != HitResult.Type.MISS) {
                points.add(segmentEnd);
                hitPos = segmentEnd;
                break;
            }

            points.add(next);
            pos = next;
            vel = vel.scale(ARROW_DRAG).add(0, -ARROW_GRAVITY, 0);
        }

        int lineColor = (hitEntity != null) ? 0xFFFF2E4C : baseColor;

        int segCount = points.size() - 1;
        for (int i = 0; i < segCount; i++) {
            float progress = i / (float) Math.max(1, segCount);
            float alpha = Math.max(0.22f, 0.95f - progress * 0.65f);
            Gizmos.line(points.get(i), points.get(i + 1), NecroTheme.withAlpha(lineColor, alpha), lineWidth);
        }

        if (hitPos != null) {
            if (impactMarker) {
                if (hitEntity != null) {
                    int red = 0xFFFF2E4C;
                    Gizmos.point(hitPos, red, 5.2f).setAlwaysOnTop();
                    Gizmos.cuboid(hitEntity.getBoundingBox().inflate(0.06), GizmoStyle.strokeAndFill(red, 2.2f, 0x26FF2E4C)).setAlwaysOnTop();
                } else {
                    float pulse = 0.28f + 0.08f * NecroTheme.pulse(4.0);
                    Gizmos.circle(hitPos.add(0, 0.03, 0), pulse, GizmoStyle.stroke(NecroTheme.withAlpha(lineColor, 0.92f), 2.0f));
                    Gizmos.point(hitPos, lineColor, 4.0f);
                }
            }
            if (splashRing) {
                Gizmos.circle(hitPos.add(0, 0.05, 0), 2.5f, GizmoStyle.stroke(NecroTheme.withAlpha(lineColor, 0.45f), 1.4f));
            }
            if (distTag) {
                int dist = (int) Math.round(startPos.distanceTo(hitPos));
                String tag = (hitEntity != null)
                    ? "HIT " + dist + "m"
                    : dist + "m";
                Gizmos.billboardText(tag, hitPos.add(0, 0.45, 0), net.minecraft.gizmos.TextGizmo.Style.whiteAndCentered().withScale(0.65f)).setAlwaysOnTop();
            }
        }
    }

    private static Vec3 rotateYaw(Vec3 v, double yawRad) {
        if (yawRad == 0.0) return v;
        double cos = Math.cos(yawRad);
        double sin = Math.sin(yawRad);
        return new Vec3(
            v.x * cos - v.z * sin,
            v.y,
            v.x * sin + v.z * cos
        ).normalize();
    }
}
