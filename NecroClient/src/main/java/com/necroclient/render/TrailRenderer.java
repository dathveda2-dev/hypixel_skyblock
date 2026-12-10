package com.necroclient.render;

import com.necroclient.module.ModuleManager;
import com.necroclient.theme.NecroTheme;
import net.minecraft.client.Minecraft;
import net.minecraft.gizmos.GizmoStyle;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Renders dynamic "Hot Cut" molten sword/ability slashes that change angle on every swing
 * and subtly vary in size, plus fading sprint/landing footstep rings.
 * 100% Blaze3D Gizmos (Native Vulkan + OpenGL compatible).
 */
public final class TrailRenderer {
    private TrailRenderer() {}

    private static final class Ring {
        final Vec3 pos;
        final long createdMs;
        final float maxRadius;

        Ring(Vec3 pos, long createdMs, float maxRadius) {
            this.pos = pos;
            this.createdMs = createdMs;
            this.maxRadius = maxRadius;
        }
    }

    private static final class HotCut {
        final Vec3 origin;
        final Vec3 forward;
        final Vec3 right;
        final Vec3 up;
        final double rollAngle;
        final double pitchTilt;
        final double sizeScale;
        final double arcSpan;
        final boolean reverseDir;
        final long createdMs;

        HotCut(
            Vec3 origin, Vec3 forward, Vec3 right, Vec3 up,
            double rollAngle, double pitchTilt, double sizeScale, double arcSpan,
            boolean reverseDir, long createdMs
        ) {
            this.origin = origin;
            this.forward = forward;
            this.right = right;
            this.up = up;
            this.rollAngle = rollAngle;
            this.pitchTilt = pitchTilt;
            this.sizeScale = sizeScale;
            this.arcSpan = arcSpan;
            this.reverseDir = reverseDir;
            this.createdMs = createdMs;
        }
    }

    private static final List<Ring> RINGS = new ArrayList<>();
    private static final List<HotCut> CUTS = new ArrayList<>();
    private static boolean wasOnGround = true;
    private static long lastStepMs = 0L;

    // Swing edge detection so every new swing spawns a fresh angled Hot Cut
    private static boolean wasSwinging = false;
    private static float lastAttackAnim = 0.0f;
    private static double lastRollAngle = 0.0;
    private static long lastCutMs = 0L;

    public static void render(Minecraft client) {
        ModuleManager mm = ModuleManager.getInstance();
        if (!mm.trails.isEnabled() || client.player == null || client.level == null) {
            CUTS.clear();
            RINGS.clear();
            return;
        }

        long now = System.currentTimeMillis();
        int accent = NecroTheme.getAccent();

        // 1. Footstep & Landing Rings
        if (mm.stepRings.getValue()) {
            boolean onGround = client.player.onGround();
            if (onGround && !wasOnGround) {
                RINGS.add(new Ring(client.player.position().add(0, 0.04, 0), now, 1.35f));
            } else if (onGround && client.player.isSprinting() && now - lastStepMs > 220L) {
                lastStepMs = now;
                RINGS.add(new Ring(client.player.position().add(0, 0.03, 0), now, 0.72f));
            }
            wasOnGround = onGround;

            Iterator<Ring> it = RINGS.iterator();
            while (it.hasNext()) {
                Ring r = it.next();
                float age = (now - r.createdMs) / 550.0f;
                if (age >= 1.0f) {
                    it.remove();
                    continue;
                }
                float radius = 0.25f + age * r.maxRadius;
                float alpha = (1.0f - age) * 0.85f;
                Gizmos.circle(r.pos, radius, GizmoStyle.stroke(NecroTheme.withAlpha(accent, alpha), 2.0f));
            }
        }

        // 2. Dynamic Molten "Hot Cut" Sweep Animation (disabled while holding a bow/crossbow)
        if (mm.swingArc.getValue()) {
            var heldItem = client.player.getMainHandItem().getItem();
            boolean holdingBow = heldItem instanceof BowItem || heldItem instanceof CrossbowItem;
            boolean swinging = client.player.swinging;
            float anim = client.player.attackAnim;

            // Detect start of a new swing (rising edge or attackAnim reset)
            boolean newSwing = !holdingBow && ((swinging && !wasSwinging) || (swinging && anim < lastAttackAnim - 0.25f));
            if (newSwing && (now - lastCutMs) > 65L) {
                spawnHotCut(client, mm, now);
                lastCutMs = now;
            }
            wasSwinging = swinging;
            lastAttackAnim = anim;

            renderHotCuts(mm, now);
        } else {
            CUTS.clear();
        }
    }

    private static void spawnHotCut(Minecraft client, ModuleManager mm, long now) {
        ThreadLocalRandom rng = ThreadLocalRandom.current();
        float partialTick = client.getDeltaTracker().getGameTimeDeltaPartialTick(true);

        Vec3 eye = client.player.getEyePosition(partialTick);
        Vec3 forward = client.player.getViewVector(partialTick).normalize();
        Vec3 right = forward.cross(new Vec3(0, 1, 0));
        if (right.lengthSqr() < 1e-4) right = new Vec3(1, 0, 0);
        right = right.normalize();
        Vec3 up = right.cross(forward).normalize();

        // Always pick a noticeably different slash roll angle (>= 40 deg away from previous)
        double roll;
        int attempts = 0;
        do {
            roll = rng.nextDouble(-Math.PI, Math.PI);
            attempts++;
        } while (attempts < 8 && angleDelta(roll, lastRollAngle) < Math.toRadians(42.0));
        lastRollAngle = roll;

        // Subtle pitch tilt & minimal size variation (0.92x - 1.10x)
        double pitchTilt = rng.nextDouble(-0.18, 0.18);
        double baseScale = mm.slashScale.getValue();
        double sizeScale = baseScale * rng.nextDouble(0.92, 1.10);
        double arcSpan = rng.nextDouble(1.65, 2.05);
        boolean reverseDir = rng.nextBoolean();

        Vec3 origin = eye.add(forward.scale(1.38)).add(up.scale(-0.14));
        CUTS.add(new HotCut(origin, forward, right, up, roll, pitchTilt, sizeScale, arcSpan, reverseDir, now));
        if (CUTS.size() > 6) {
            CUTS.remove(0);
        }
    }

    private static void renderHotCuts(ModuleManager mm, long now) {
        String style = mm.slashStyle.getValue();
        Iterator<HotCut> it = CUTS.iterator();
        while (it.hasNext()) {
            HotCut c = it.next();
            float age = (now - c.createdMs) / 270.0f;
            if (age >= 1.0f) {
                it.remove();
                continue;
            }

            // Whip ease-out sweep head + cooling fade
            float sweepHead = 1.0f - (float) Math.pow(1.0f - Math.min(1.0f, age * 2.4f), 3.0);
            float fade = (float) Math.pow(1.0f - age, 1.35);

            // Rotate the slash plane by rollAngle around forward
            double cosR = Math.cos(c.rollAngle);
            double sinR = Math.sin(c.rollAngle);
            Vec3 slashRight = c.right.scale(cosR).add(c.up.scale(sinR));
            Vec3 slashUp = c.up.scale(cosR).subtract(c.right.scale(sinR));
            Vec3 slashFwd = c.forward.add(slashUp.scale(c.pitchTilt)).normalize();

            int coreCol = resolveCoreColor(style, age, fade);
            int midCol = resolveMidColor(style, age, fade);
            int outerCol = resolveOuterColor(style, age, fade);
            int ribbonFill = NecroTheme.withAlpha(midCol, fade * 0.34f);

            int segs = 14;
            double radius = 1.05 * c.sizeScale;
            double halfSpan = c.arcSpan * 0.5;
            double startAng = c.reverseDir ? halfSpan : -halfSpan;
            double endAng = c.reverseDir ? -halfSpan : halfSpan;

            Vec3 prevOuter = null;
            Vec3 prevCore = null;
            Vec3 prevInner = null;

            for (int i = 0; i <= segs; i++) {
                float t = i / (float) segs;
                if (t > sweepHead) break;

                double ang = startAng + (endAng - startAng) * t;
                // Crescent blade thickness: razor-sharp tips, hottest/thickest in center
                double bladeProfile = Math.sin(t * Math.PI);
                double width = (0.19 * c.sizeScale) * (0.20 + 0.80 * bladeProfile) * (1.0 - age * 0.35);

                double sinA = Math.sin(ang);
                double cosA = Math.cos(ang);

                Vec3 radial = slashRight.scale(sinA).add(slashFwd.scale((cosA - 0.68) * 0.62));
                Vec3 ptCore = c.origin.add(radial.scale(radius));
                Vec3 ptOuter = c.origin.add(radial.scale(radius + width * 0.85));
                Vec3 ptInner = c.origin.add(radial.scale(radius - width * 1.15));

                if (prevCore != null) {
                    // Molten crescent blade fill
                    Gizmos.rect(prevInner, prevOuter, ptOuter, ptInner, GizmoStyle.fill(ribbonFill));
                    // Blazing white-hot inner edge
                    Gizmos.line(prevCore, ptCore, coreCol, (float) (3.4 * bladeProfile + 1.0));
                    // Searing leading edge & molten trailing edge
                    Gizmos.line(prevOuter, ptOuter, midCol, (float) (2.2 * bladeProfile + 0.8));
                    Gizmos.line(prevInner, ptInner, outerCol, (float) (1.5 * bladeProfile + 0.5));
                }

                // Micro heat embers shedding off the sweeping blade edge
                if (i % 3 == 1 && age < 0.75f) {
                    Vec3 emberPos = ptOuter.add(radial.scale(0.08 + age * 0.35)).add(0, -age * 0.12, 0);
                    Gizmos.point(emberPos, coreCol, 2.8f * fade + 0.6f);
                }

                prevOuter = ptOuter;
                prevCore = ptCore;
                prevInner = ptInner;
            }
        }
    }

    private static int resolveCoreColor(String style, float age, float fade) {
        // Shifts from white-hot to warm gold/mint/lavender as it cools
        int rgb = switch (style) {
            case "EmeraldCut" -> age < 0.35f ? 0xFFFFFF : 0x8CFFBF;
            case "VoidCut" -> age < 0.35f ? 0xFFFFFF : 0xF0A8FF;
            default -> age < 0.30f ? 0xFFFFFF : 0xFFE885; // HotCut white-hot -> gold
        };
        return NecroTheme.withAlpha(0xFF000000 | rgb, Math.min(1.0f, fade * 1.15f));
    }

    private static int resolveMidColor(String style, float age, float fade) {
        int rgb = switch (style) {
            case "EmeraldCut" -> age < 0.45f ? 0x00FF88 : 0x08B850;
            case "VoidCut" -> age < 0.45f ? 0xD44CFF : 0x8024CC;
            default -> age < 0.45f ? 0xFF7B1A : 0xFF3300; // HotCut molten orange -> crimson
        };
        return NecroTheme.withAlpha(0xFF000000 | rgb, fade * 0.95f);
    }

    private static int resolveOuterColor(String style, float age, float fade) {
        int rgb = switch (style) {
            case "EmeraldCut" -> 0x056B30;
            case "VoidCut" -> 0x4A0E8F;
            default -> 0xCC1400; // Deep ember red
        };
        return NecroTheme.withAlpha(0xFF000000 | rgb, fade * 0.72f);
    }

    private static double angleDelta(double a, double b) {
        double d = Math.abs(a - b) % (Math.PI * 2.0);
        return d > Math.PI ? (Math.PI * 2.0 - d) : d;
    }
}
