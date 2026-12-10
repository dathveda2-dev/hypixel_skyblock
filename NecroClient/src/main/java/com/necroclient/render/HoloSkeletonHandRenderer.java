package com.necroclient.render;

import com.necroclient.module.ModuleManager;
import com.necroclient.theme.NecroTheme;
import net.minecraft.client.Minecraft;
import net.minecraft.gizmos.GizmoStyle;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.world.phys.Vec3;

/**
 * Renders colossal, world-anchored holographic skeleton arms fading in from the unreachable sky.
 * Features real skeletal anatomy, vivid neon-green highlighting, drifting solar-heatspot clouds,
 * and custom static gem-holding hands cradling glowing gems of varied sizes, shapes, and colors.
 */
public final class HoloSkeletonHandRenderer {
    private HoloSkeletonHandRenderer() {}

    private static final int CELL_SIZE = 150;
    private static final int CELL_RADIUS = 2;

    // Anatomical finger layout across palm: Thumb, Index, Middle, Ring, Pinky
    private static final double[] FINGER_X = {-1.25, -0.72, -0.14, 0.44, 0.98};
    private static final double[] FINGER_Z = {0.48, 0.04, -0.05, 0.02, 0.14};
    private static final double[] FINGER_LEN = {0.72, 1.04, 1.18, 1.05, 0.80};
    private static final double[] FINGER_SPREAD = {-0.52, -0.16, 0.0, 0.15, 0.30};

    // Gem color palettes: {coreEdge, brightHighlight}
    private static final int[][] GEM_PALETTES = {
        {0xFFFF2455, 0xFFFF9EB8}, // Ruby Crimson
        {0xFFB44CFF, 0xFFE6BAFF}, // Amethyst Violet
        {0xFF00E5FF, 0xFFA3FAFF}, // Sapphire Cyan
        {0xFFFFB800, 0xFFFFE68C}, // Solar Amber
        {0xFF00FF88, 0xFFADFFD8}  // Radiant Emerald
    };

    public static void render(Minecraft client) {
        ModuleManager mm = ModuleManager.getInstance();
        if (!mm.holoSkyHands.isEnabled() || client.player == null || client.level == null) {
            return;
        }

        Vec3 playerPos = client.player.position();
        double density = mm.handsDensity.getValue();
        double scale = mm.handsScale.getValue();
        double skyYBase = mm.handsSkyHeight.getValue();
        double reachDown = mm.handsReachLength.getValue();
        double swaySpeed = mm.handsSwaySpeed.getValue();
        float glowIntensity = mm.handsGlowPulse.getFloat();
        boolean solarClouds = mm.handsCoreFill.getValue();

        double time = System.currentTimeMillis() * 0.001 * swaySpeed;
        int accent = NecroTheme.getAccent();
        int bright = NecroTheme.getAccentBright();
        int dim = NecroTheme.getAccentDim();

        int pCellX = Math.floorDiv((int) Math.floor(playerPos.x), CELL_SIZE);
        int pCellZ = Math.floorDiv((int) Math.floor(playerPos.z), CELL_SIZE);

        for (int cx = pCellX - CELL_RADIUS; cx <= pCellX + CELL_RADIUS; cx++) {
            for (int cz = pCellZ - CELL_RADIUS; cz <= pCellZ + CELL_RADIUS; cz++) {
                long seed = hashCell(cx, cz);
                if (rand01(seed, 0) > density) {
                    continue;
                }

                double worldX = cx * CELL_SIZE + (0.20 + 0.60 * rand01(seed, 1)) * CELL_SIZE;
                double worldZ = cz * CELL_SIZE + (0.20 + 0.60 * rand01(seed, 2)) * CELL_SIZE;
                double dx = worldX - playerPos.x;
                double dz = worldZ - playerPos.z;
                double distSq = dx * dx + dz * dz;
                double maxArmDist = mm.effectRange.isEnabled() ? mm.armsMaxDist.getValue() : 280.0;
                if (distSq < 42.0 * 42.0 || distSq > maxArmDist * maxArmDist) {
                    continue;
                }

                double yaw = rand01(seed, 3) * Math.PI * 2.0;
                double skyY = skyYBase + (rand01(seed, 4) - 0.3) * 36.0;
                double armReach = reachDown * (0.85 + 0.30 * rand01(seed, 5));
                double phase = rand01(seed, 6) * Math.PI * 2.0;

                boolean holdsGem = rand01(seed, 7) < 0.45;
                int gemShape = (int) (rand01(seed, 8) * 3.0) % 3;
                int gemColorIdx = (int) (rand01(seed, 9) * GEM_PALETTES.length) % GEM_PALETTES.length;
                double gemSizeFactor = 0.90 + 0.85 * rand01(seed, 10);

                renderColossalArm(
                    worldX, skyY, worldZ,
                    armReach, yaw, scale, time, phase,
                    glowIntensity, solarClouds, accent, bright, dim,
                    holdsGem, gemShape, gemColorIdx, gemSizeFactor
                );
            }
        }
    }

    private static void renderColossalArm(
        double worldX, double skyY, double worldZ,
        double armReach, double yaw, double scale,
        double time, double phase, float glowIntensity, boolean solarClouds,
        int accent, int bright, int dim,
        boolean holdsGem, int gemShape, int gemColorIdx, double gemSizeFactor
    ) {
        double swayX = holdsGem ? 0.0 : Math.sin(time * 0.55 + phase) * 1.4 * scale;
        double swayZ = holdsGem ? 0.0 : Math.cos(time * 0.48 + phase) * 1.4 * scale;

        Vec3 skyOrigin = new Vec3(worldX, skyY, worldZ);
        double upperLen = armReach * 0.44;
        double foreLen = armReach * 0.42;

        // Highlighted neon colors for clear sky contrast
        int brightCol = NecroTheme.withAlpha(bright, Math.min(1.0f, 0.98f * glowIntensity));
        int edgeCol = NecroTheme.withAlpha(accent, Math.min(1.0f, 0.94f * glowIntensity));
        int fillCol = NecroTheme.withAlpha(dim, Math.min(0.75f, 0.52f * glowIntensity));

        // 1. Humerus (Upper Arm) — fades smoothly in from 8% alpha at upper sky
        Vec3 elbowLocal = new Vec3(swayX * 0.4, -upperLen, swayZ * 0.4 + 2.0 * scale);
        Vec3 elbow = skyOrigin.add(rotateY(elbowLocal, yaw));
        drawSegmentedTaperedBone(skyOrigin, elbow, 0.34 * scale, 0.28 * scale, 4, 0.08f, 0.95f, glowIntensity, accent, dim, solarClouds, time, phase);

        Gizmos.circle(elbow, (float) (0.76 * scale), GizmoStyle.stroke(brightCol, 2.4f));

        // 2. Forearm: 2 Anatomical Bones (Radius & Ulna)
        Vec3 wristLocal = new Vec3(swayX, -upperLen - foreLen, swayZ - 1.1 * scale);
        Vec3 wrist = skyOrigin.add(rotateY(wristLocal, yaw));

        Vec3 ulnaElbow = elbow.add(rotateY(new Vec3(0.32 * scale, 0.08 * scale, -0.08 * scale), yaw));
        Vec3 ulnaWrist = wrist.add(rotateY(new Vec3(0.34 * scale, 0, 0.06 * scale), yaw));
        drawCurvedForearmBone(ulnaElbow, ulnaWrist, 0.22 * scale, 0.12 * scale, rotateY(new Vec3(0.28 * scale, 0, -0.18 * scale), yaw), edgeCol, fillCol, solarClouds, time, phase + 0.7);

        Vec3 radiusElbow = elbow.add(rotateY(new Vec3(-0.28 * scale, -0.05 * scale, 0.08 * scale), yaw));
        Vec3 radiusWrist = wrist.add(rotateY(new Vec3(-0.40 * scale, 0, 0.10 * scale), yaw));
        drawCurvedForearmBone(radiusElbow, radiusWrist, 0.14 * scale, 0.24 * scale, rotateY(new Vec3(-0.34 * scale, 0, 0.18 * scale), yaw), edgeCol, fillCol, solarClouds, time, phase + 1.4);

        // 3. Wrist Carpal Arch
        Gizmos.circle(wrist, (float) (0.88 * scale), GizmoStyle.stroke(brightCol, 2.5f));
        Vec3 carpalMid = wrist.add(0, -0.22 * scale, 0);
        Gizmos.circle(carpalMid, (float) (0.76 * scale), GizmoStyle.stroke(edgeCol, 2.0f));

        // 4. Hand: either Blender-sculpted Static Gem-Grasping Hand or Reaching Hand
        double handScale = scale * Math.max(0.95, Math.min(1.6, armReach / 55.0));
        if (holdsGem) {
            ObjMeshLoader.MeshData handMesh = ObjMeshLoader.load("/assets/necroclient/models/grasping_hand.obj");
            handMesh.render(wrist, yaw, handScale, fillCol, brightCol, 2.5f);

            // Render big, clean Minecraft-style gem gripped tightly inside the closed hand
            Vec3 gemCenter = wrist.add(rotateY(new Vec3(0.0, -2.65 * handScale, 1.15 * handScale), yaw));
            double safeGemScale = handScale * (0.90 + 0.16 * (gemSizeFactor - 0.90));
            renderGlowingGem(gemCenter, safeGemScale, gemShape, gemColorIdx, yaw, glowIntensity);
        } else {
            double tilt = 0.22 + 0.06 * Math.sin(time * 0.6 + phase);
            Vec3[] knuckles = new Vec3[5];

            for (int f = 0; f < 5; f++) {
                double lx = FINGER_X[f] * 1.12 * handScale;
                double ly = (f == 0 ? -1.15 : -2.15) * handScale;
                double lz = FINGER_Z[f] * handScale + (f == 0 ? 0.58 * handScale : 0.0);

                Vec3 knuckle = wrist.add(rotateY(rotateX(new Vec3(lx, ly, lz), tilt), yaw));
                knuckles[f] = knuckle;

                Vec3 metaStart = wrist.lerp(ulnaWrist, f / 4.0).lerp(radiusWrist, 1.0 - f / 4.0);
                drawAnatomicalBone(metaStart, knuckle, 0.14 * handScale, 0.16 * handScale, brightCol, fillCol, solarClouds, time, phase + f, 2.4f);
                Gizmos.circle(knuckle, (float) (0.24 * handScale), GizmoStyle.stroke(brightCol, 2.2f));

                int phalanges = (f == 0) ? 2 : 3;
                Vec3 curr = knuckle;
                double segLen = FINGER_LEN[f] * handScale;
                double baseCurl = 0.24 + 0.18 * Math.sin(time * 0.9 + phase + f * 0.45);

                for (int p = 0; p < phalanges; p++) {
                    double segScale = p == 0 ? 1.0 : (p == 1 ? 0.78 : 0.58);
                    double curlAngle = tilt + baseCurl * (p + 1) * 0.62;
                    double spreadAngle = FINGER_SPREAD[f] * (1.0 - p * 0.22);

                    Vec3 dirLocal = new Vec3(
                        Math.sin(spreadAngle) * 0.42,
                        -Math.cos(curlAngle),
                        Math.sin(curlAngle) * (f == 0 ? -0.68 : 0.90)
                    ).normalize().scale(segLen * segScale);

                    Vec3 next = curr.add(rotateY(dirLocal, yaw));
                    double rStart = (0.13 - p * 0.025) * handScale;
                    double rEnd = (0.10 - p * 0.022) * handScale;
                    drawAnatomicalBone(curr, next, rStart, rEnd, brightCol, fillCol, solarClouds, time, phase + f + p, 2.4f);
                    Gizmos.circle(next, (float) (rEnd * 1.25), GizmoStyle.stroke(brightCol, 2.0f));
                    curr = next;
                }
            }

            for (int f = 1; f < 4; f++) {
                Gizmos.line(knuckles[f], knuckles[f + 1], brightCol, 2.4f);
                Gizmos.rect(wrist, knuckles[f], knuckles[f + 1], wrist, GizmoStyle.fill(NecroTheme.withAlpha(accent, 0.18f * glowIntensity)));
                if (solarClouds) {
                    drawSolarCloudPatch(knuckles[f].lerp(wrist, 0.5), 0.75 * handScale, time, phase + f * 1.3, accent, bright, glowIntensity);
                }
            }
            Gizmos.line(knuckles[0], knuckles[1], brightCol, 2.0f);
        }

        if (solarClouds) {
            drawSolarCloudPatch(skyOrigin.lerp(elbow, 0.25), 3.6 * scale, time * 0.4, phase, accent, bright, glowIntensity * 0.65f);
            drawSolarCloudPatch(elbow.lerp(wrist, 0.5), 2.4 * scale, time * 0.4, phase + 2.1, accent, bright, glowIntensity * 0.55f);
        }
    }

    /**
     * Renders a Blender-sculpted, multi-faceted glowing gem in 3 distinct shapes and 5 colors.
     */
    private static void renderGlowingGem(Vec3 center, double size, int shape, int colorIdx, double yaw, float glowIntensity) {
        int[] pal = GEM_PALETTES[colorIdx];
        int coreCol = pal[0];
        int brightCol = pal[1];

        int faceFill = NecroTheme.withAlpha(coreCol, 0.45f * glowIntensity);
        int innerGlowFill = NecroTheme.withAlpha(brightCol, 0.22f * glowIntensity);
        int edgeStroke = NecroTheme.withAlpha(brightCol, 0.98f * glowIntensity);
        int auraStroke = NecroTheme.withAlpha(coreCol, 0.55f * glowIntensity);

        // Outer halo aura
        Gizmos.circle(center, (float) (size * 1.75), GizmoStyle.stroke(auraStroke, 2.2f));
        Gizmos.circle(center, (float) (size * 1.35), GizmoStyle.fill(innerGlowFill));

        String modelPath = switch (shape) {
            case 0 -> "/assets/necroclient/models/gem_emerald.obj";
            case 1 -> "/assets/necroclient/models/gem_diamond.obj";
            default -> "/assets/necroclient/models/gem_prism.obj";
        };
        ObjMeshLoader.MeshData gemMesh = ObjMeshLoader.load(modelPath);
        gemMesh.render(center, yaw, size, faceFill, edgeStroke, 2.4f);
    }

    private static void drawSegmentedTaperedBone(
        Vec3 start, Vec3 end, double rStart, double rEnd, int segments,
        float alphaStart, float alphaEnd, float glowIntensity,
        int accent, int dim, boolean solarClouds, double time, double phase
    ) {
        Vec3 prev = start;
        for (int i = 1; i <= segments; i++) {
            double t0 = (i - 1) / (double) segments;
            double t1 = i / (double) segments;
            Vec3 next = start.lerp(end, t1);
            float a = (float) (alphaStart + (alphaEnd - alphaStart) * ((t0 + t1) * 0.5)) * glowIntensity;
            int edge = NecroTheme.withAlpha(accent, Math.min(1.0f, a));
            int fill = NecroTheme.withAlpha(dim, Math.min(0.75f, a * 0.55f));
            double r0 = rStart + (rEnd - rStart) * t0;
            double r1 = rStart + (rEnd - rStart) * t1;
            drawAnatomicalBone(prev, next, r0, r1, edge, fill, solarClouds && i > 1, time, phase + i, 2.1f);
            prev = next;
        }
    }

    private static void drawCurvedForearmBone(
        Vec3 start, Vec3 end, double rStart, double rEnd, Vec3 bowOffset,
        int edgeColor, int fillColor, boolean solarClouds, double time, double phase
    ) {
        Vec3 mid = start.lerp(end, 0.5).add(bowOffset);
        double rMid = (rStart + rEnd) * 0.46;
        drawAnatomicalBone(start, mid, rStart, rMid, edgeColor, fillColor, solarClouds, time, phase, 2.2f);
        drawAnatomicalBone(mid, end, rMid, rEnd, edgeColor, fillColor, solarClouds, time, phase + 0.5, 2.2f);
    }

    private static void drawAnatomicalBone(
        Vec3 a, Vec3 b, double rA, double rB,
        int edgeColor, int fillColor, boolean solarClouds, double time, double phase, float strokeWidth
    ) {
        Vec3 dir = b.subtract(a);
        double len = dir.length();
        if (len < 1e-4) return;
        Vec3 n = dir.scale(1.0 / len);

        Vec3 up = Math.abs(n.y) < 0.9 ? new Vec3(0, 1, 0) : new Vec3(1, 0, 0);
        Vec3 u = n.cross(up).normalize();
        Vec3 v = n.cross(u).normalize();

        final int sides = 6;
        Vec3[] ringA = new Vec3[sides];
        Vec3[] ringB = new Vec3[sides];
        for (int i = 0; i < sides; i++) {
            double ang = (Math.PI * 2.0 * i) / sides;
            double cos = Math.cos(ang);
            double sin = Math.sin(ang);
            Vec3 radial = u.scale(cos).add(v.scale(sin));
            ringA[i] = a.add(radial.scale(rA));
            ringB[i] = b.add(radial.scale(rB));
        }

        for (int i = 0; i < sides; i++) {
            int next = (i + 1) % sides;
            Gizmos.line(ringA[i], ringB[i], edgeColor, strokeWidth);
            Gizmos.rect(ringA[i], ringA[next], ringB[next], ringB[i], GizmoStyle.fill(fillColor));
        }

        if (solarClouds) {
            double drift = 0.5 + 0.35 * Math.sin(time * 0.35 + phase);
            Vec3 spotCenter = a.lerp(b, drift);
            int spotCol = NecroTheme.withAlpha(NecroTheme.getAccentBright(), 0.24f);
            Gizmos.circle(spotCenter, (float) ((rA + rB) * 0.72), GizmoStyle.fill(spotCol));
        }
    }

    private static void drawSolarCloudPatch(
        Vec3 center, double radius, double time, double phase,
        int accent, int bright, float intensity
    ) {
        double ox = Math.sin(time * 0.35 + phase) * radius * 0.45;
        double oy = Math.cos(time * 0.25 + phase * 1.3) * radius * 0.35;
        double oz = Math.sin(time * 0.30 + phase * 0.7) * radius * 0.45;
        Vec3 c1 = center.add(ox, oy, oz);
        Vec3 c2 = center.add(-ox * 0.7, oy * 0.5, -oz * 0.7);

        Gizmos.circle(c1, (float) radius, GizmoStyle.fill(NecroTheme.withAlpha(accent, 0.15f * intensity)));
        Gizmos.circle(c2, (float) (radius * 0.68), GizmoStyle.fill(NecroTheme.withAlpha(bright, 0.20f * intensity)));
    }

    private static long hashCell(int cx, int cz) {
        long h = (cx * 341873128712L) ^ (cz * 132897987541L) ^ 0x9E3779B97F4A7C15L;
        h = (h ^ (h >>> 30)) * 0xBF58476D1CE4E5B9L;
        h = (h ^ (h >>> 27)) * 0x94D049BB133111EBL;
        return h ^ (h >>> 31);
    }

    private static double rand01(long seed, int salt) {
        long z = seed + salt * 0x9E3779B97F4A7C15L;
        z = (z ^ (z >>> 30)) * 0xBF58476D1CE4E5B9L;
        z = (z ^ (z >>> 27)) * 0x94D049BB133111EBL;
        z ^= (z >>> 31);
        return ((z >>> 11) & 0x1FFFFFFFFFFFFFL) / (double) (1L << 53);
    }

    private static Vec3 rotateY(Vec3 v, double angle) {
        double c = Math.cos(angle);
        double s = Math.sin(angle);
        return new Vec3(v.x * c - v.z * s, v.y, v.x * s + v.z * c);
    }

    private static Vec3 rotateX(Vec3 v, double angle) {
        double c = Math.cos(angle);
        double s = Math.sin(angle);
        return new Vec3(v.x, v.y * c - v.z * s, v.y * s + v.z * c);
    }
}
