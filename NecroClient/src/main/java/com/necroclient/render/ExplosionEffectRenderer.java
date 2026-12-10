package com.necroclient.render;

import com.necroclient.module.ModuleManager;
import com.necroclient.theme.NecroTheme;
import net.minecraft.client.Minecraft;
import net.minecraft.gizmos.GizmoStyle;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Custom 3D Explosion Animation replacing ugly vanilla gray smoke puffs.
 * Triggers on both vanilla explosions and Hypixel SkyBlock explosion particles
 * (Hyperion Wither Impact, Spirit Sceptre, Superboom TNT, Explosive Bow).
 * 100% Blaze3D Gizmos (Native Vulkan + OpenGL compatible).
 */
public final class ExplosionEffectRenderer {
    private static final class Shrapnel {
        Vec3 pos;
        Vec3 vel;
        final boolean bright;

        Shrapnel(Vec3 pos, Vec3 vel, boolean bright) {
            this.pos = pos;
            this.vel = vel;
            this.bright = bright;
        }
    }

    private static final class ExplosionAnim {
        final Vec3 center;
        final double radius;
        final long createdMs;
        final double tiltYaw;
        final double tiltPitch;
        final List<Shrapnel> sparks;

        ExplosionAnim(Vec3 center, double radius, long createdMs, double tiltYaw, double tiltPitch, List<Shrapnel> sparks) {
            this.center = center;
            this.radius = radius;
            this.createdMs = createdMs;
            this.tiltYaw = tiltYaw;
            this.tiltPitch = tiltPitch;
            this.sparks = sparks;
        }
    }

    public static final SoundEvent CRYSTAL_EXPLOSION_SOUND =
        SoundEvent.createVariableRangeEvent(Identifier.parse("necroclient:crystal_explosion"));

    // Thread-safe list because Netty IO thread calls spawn() while Render thread calls render()
    private static final CopyOnWriteArrayList<ExplosionAnim> EXPLOSIONS = new CopyOnWriteArrayList<>();
    private static volatile long lastFrameMs = System.currentTimeMillis();
    private static volatile long lastSoundMs = 0L;

    private ExplosionEffectRenderer() {}

    public static void playCrystalSound(Vec3 pos) {
        ModuleManager mm = ModuleManager.getInstance();
        if (!mm.explosionAudio.isEnabled() || !mm.explosionCrystalSound.getValue() || pos == null) {
            return;
        }
        float vol = mm.explosionSoundVol.getFloat();
        if (vol <= 0.01f) return;

        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.player == null || mc.level == null) return;

        double maxDist = mm.explosionHearDist.getValue();
        if (mc.player.position().distanceToSqr(pos) > maxDist * maxDist) {
            return;
        }

        long now = System.currentTimeMillis();
        if (now - lastSoundMs < 75L) {
            return;
        }
        lastSoundMs = now;
        float basePitch = mm.explosionSoundPitch.getFloat();
        float pitch = Math.max(0.5f, Math.min(2.0f, basePitch * (0.94f + ThreadLocalRandom.current().nextFloat() * 0.14f)));
        mc.execute(() -> {
            if (mc.level != null) {
                mc.level.playLocalSound(pos.x, pos.y, pos.z, CRYSTAL_EXPLOSION_SOUND, SoundSource.PLAYERS, vol, pitch, false);
            }
        });
    }

    public static void playHitSound(Entity target) {
        ModuleManager mm = ModuleManager.getInstance();
        if (!mm.hitSounds.isEnabled() || target == null) return;
        float vol = mm.hitSoundVol.getFloat();
        if (vol <= 0.01f) return;

        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.level == null) return;

        float pitch = mm.hitSoundPitch.getFloat();
        String style = mm.hitSoundStyle.getValue();
        SoundEvent sound = switch (style) {
            case "Crystal" -> CRYSTAL_EXPLOSION_SOUND;
            case "Bell" -> SoundEvents.NOTE_BLOCK_BELL.value();
            case "XP" -> SoundEvents.EXPERIENCE_ORB_PICKUP;
            default -> SoundEvents.AMETHYST_BLOCK_CHIME;
        };
        Vec3 p = target.position();
        mc.execute(() -> {
            if (mc.level != null) {
                mc.level.playLocalSound(p.x, p.y, p.z, sound, SoundSource.PLAYERS, vol, pitch, false);
            }
        });
    }

    public static void spawn(Vec3 center, float power) {
        ModuleManager mm = ModuleManager.getInstance();
        if (!mm.customExplosions.isEnabled() || center == null) {
            return;
        }

        Minecraft mc = Minecraft.getInstance();
        if (mc != null && mc.player != null) {
            double maxDist = mm.explosionRenderDist.getValue();
            if (mm.effectRange.isEnabled()) {
                maxDist = Math.min(maxDist, mm.globalEffectDist.getValue());
            }
            if (mc.player.position().distanceToSqr(center) > maxDist * maxDist) {
                playCrystalSound(center);
                return;
            }
        }

        long now = System.currentTimeMillis();
        for (ExplosionAnim ex : EXPLOSIONS) {
            if ((now - ex.createdMs) < 90L && ex.center.distanceToSqr(center) < 2.25) {
                return;
            }
        }

        ThreadLocalRandom rng = ThreadLocalRandom.current();
        double baseRadius = Math.max(1.8, Math.min(6.5, power)) * mm.explosionScale.getValue();
        double tiltYaw = rng.nextDouble(0.0, Math.PI * 2.0);
        double tiltPitch = rng.nextDouble(-0.55, 0.55);

        List<Shrapnel> sparks = new ArrayList<>();
        if (mm.explosionSparks.getValue()) {
            int count = 22;
            for (int i = 0; i < count; i++) {
                double theta = rng.nextDouble(0.0, Math.PI * 2.0);
                double phi = rng.nextDouble(-0.35, 0.90) * Math.PI * 0.5;
                double spd = (4.5 + rng.nextDouble(0.0, 5.5)) * (baseRadius / 3.0);
                Vec3 vel = new Vec3(
                    Math.cos(theta) * Math.cos(phi) * spd,
                    Math.sin(phi) * spd + 1.4,
                    Math.sin(theta) * Math.cos(phi) * spd
                );
                sparks.add(new Shrapnel(center, vel, i % 3 == 0));
            }
        }

        EXPLOSIONS.add(new ExplosionAnim(center, baseRadius, now, tiltYaw, tiltPitch, sparks));
        while (EXPLOSIONS.size() > 14) {
            EXPLOSIONS.remove(0);
        }
        playCrystalSound(center);
    }

    public static void render(Minecraft client) {
        ModuleManager mm = ModuleManager.getInstance();
        long now = System.currentTimeMillis();
        float dt = Math.min(0.05f, Math.max(0.001f, (now - lastFrameMs) / 1000.0f));
        lastFrameMs = now;

        if (!mm.customExplosions.isEnabled() || client.player == null || client.level == null) {
            EXPLOSIONS.clear();
            return;
        }

        String style = mm.explosionStyle.getValue();
        boolean isVoid = "VoidImplosion".equals(style);

        for (ExplosionAnim ex : EXPLOSIONS) {
            float age = (now - ex.createdMs) / 520.0f;
            if (age >= 1.0f) {
                EXPLOSIONS.remove(ex);
                continue;
            }

            // Ease-out cubic expansion (VoidImplosion briefly contracts then snaps outward!)
            float expand;
            if (isVoid && age < 0.22f) {
                float u = age / 0.22f;
                expand = 0.45f * (1.0f - u * 0.85f);
            } else {
                float u = isVoid ? (age - 0.22f) / 0.78f : age;
                expand = 1.0f - (float) Math.pow(1.0f - u, 3.0);
            }
            float fade = (float) Math.pow(1.0f - age, 1.35);

            int coreCol = resolveCoreColor(style, age, fade);
            int midCol = resolveMidColor(style, age, fade);
            int outerCol = resolveOuterColor(style, age, fade);

            double r = ex.radius * (0.18 + 1.25 * expand);

            // 1. Primary horizontal shockwave ring + secondary inner wave
            Gizmos.circle(ex.center, (float) r, GizmoStyle.stroke(midCol, 3.2f * fade + 0.8f));
            Gizmos.circle(ex.center, (float) (r * 0.72), GizmoStyle.stroke(coreCol, 2.2f * fade + 0.5f));
            if (age < 0.65f) {
                Gizmos.circle(ex.center.add(0, 0.15 + expand * 0.85, 0), (float) (r * 0.52), GizmoStyle.stroke(outerCol, 1.8f * fade + 0.4f));
            }

            // 2. Tilted 3D plasma shockwave ring (different random 3D angle per explosion)
            drawTiltedRing(ex.center, r * 0.92, ex.tiltYaw + age * 1.1, ex.tiltPitch, 18, coreCol, 2.4f * fade + 0.6f);

            // 3. Blazing expanding octahedron core flash (first 55% of animation)
            if (age < 0.55f) {
                float coreFade = 1.0f - (age / 0.55f);
                double coreR = ex.radius * (0.20 + 0.55 * expand);
                drawOctahedronCore(ex.center, coreR, ex.tiltYaw + age * 3.0, coreCol, NecroTheme.withAlpha(midCol, coreFade * 0.24f), 2.4f * coreFade + 0.6f);
            }

            // 4. Vertical energy spike flash at epicenter (first 40%)
            if (age < 0.40f) {
                float spikeFade = 1.0f - (age / 0.40f);
                double h = ex.radius * (0.7 + 0.9 * expand);
                Gizmos.line(ex.center.add(0, -h * 0.35, 0), ex.center.add(0, h, 0), NecroTheme.withAlpha(coreCol, spikeFade), 3.5f * spikeFade + 1.0f);
            }

            // 5. High-velocity radial shrapnel streaks
            for (Shrapnel s : ex.sparks) {
                Vec3 prev = s.pos;
                s.vel = s.vel.multiply(0.92, 0.92, 0.92).add(0, -10.5 * dt, 0);
                s.pos = s.pos.add(s.vel.scale(dt));
                Vec3 tail = prev.lerp(s.pos, -1.8);
                int scol = s.bright ? coreCol : midCol;
                Gizmos.line(tail, s.pos, scol, 2.4f * fade + 0.5f);
                Gizmos.point(s.pos, coreCol, 3.0f * fade + 0.8f);
            }
        }
    }

    private static void drawTiltedRing(Vec3 center, double radius, double yaw, double pitch, int segs, int color, float width) {
        double cosY = Math.cos(yaw);
        double sinY = Math.sin(yaw);
        double cosP = Math.cos(pitch);
        double sinP = Math.sin(pitch);

        Vec3 prev = null;
        Vec3 first = null;
        for (int i = 0; i <= segs; i++) {
            double a = (Math.PI * 2.0 * i) / segs;
            double lx = Math.cos(a) * radius;
            double lz = Math.sin(a) * radius;
            // Apply pitch around X, then yaw around Y
            double py = -lz * sinP;
            double pz = lz * cosP;
            double wx = lx * cosY - pz * sinY;
            double wz = lx * sinY + pz * cosY;
            Vec3 pt = center.add(wx, py, wz);
            if (prev != null) {
                Gizmos.line(prev, pt, color, width);
            } else {
                first = pt;
            }
            prev = pt;
        }
        if (prev != null && first != null) {
            Gizmos.line(prev, first, color, width);
        }
    }

    private static void drawOctahedronCore(Vec3 center, double r, double rot, int edgeCol, int fillCol, float width) {
        Vec3 top = center.add(0, r * 1.15, 0);
        Vec3 bot = center.add(0, -r * 1.15, 0);
        Vec3[] eq = new Vec3[4];
        for (int i = 0; i < 4; i++) {
            double a = rot + i * (Math.PI * 0.5);
            eq[i] = center.add(Math.cos(a) * r, 0, Math.sin(a) * r);
        }
        for (int i = 0; i < 4; i++) {
            int next = (i + 1) % 4;
            Gizmos.line(top, eq[i], edgeCol, width);
            Gizmos.line(bot, eq[i], edgeCol, width);
            Gizmos.line(eq[i], eq[next], edgeCol, width);
            Gizmos.rect(top, eq[i], eq[next], top, GizmoStyle.fill(fillCol));
            Gizmos.rect(bot, eq[next], eq[i], bot, GizmoStyle.fill(fillCol));
        }
    }

    private static int resolveCoreColor(String style, float age, float fade) {
        int rgb = switch (style) {
            case "NecroPulse" -> age < 0.30f ? 0xFFFFFF : (NecroTheme.getAccentBright() & 0x00FFFFFF);
            case "VoidImplosion" -> age < 0.35f ? 0xFFFFFF : 0xF0A8FF;
            default -> age < 0.28f ? 0xFFFFFF : 0xFFE878; // PlasmaNova white-hot -> gold
        };
        return NecroTheme.withAlpha(0xFF000000 | rgb, Math.min(1.0f, fade * 1.15f));
    }

    private static int resolveMidColor(String style, float age, float fade) {
        int rgb = switch (style) {
            case "NecroPulse" -> NecroTheme.getAccent() & 0x00FFFFFF;
            case "VoidImplosion" -> age < 0.50f ? 0xC84CFF : 0x38D4FF;
            default -> age < 0.45f ? 0xFF7B1A : 0xFF2E14; // Molten orange -> crimson
        };
        return NecroTheme.withAlpha(0xFF000000 | rgb, fade * 0.95f);
    }

    private static int resolveOuterColor(String style, float age, float fade) {
        int rgb = switch (style) {
            case "NecroPulse" -> NecroTheme.getAccentDim() & 0x00FFFFFF;
            case "VoidImplosion" -> 0x5A189A;
            default -> 0xB81400;
        };
        return NecroTheme.withAlpha(0xFF000000 | rgb, fade * 0.72f);
    }
}
