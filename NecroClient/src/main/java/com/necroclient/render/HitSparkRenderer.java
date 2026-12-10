package com.necroclient.render;

import com.necroclient.module.ModuleManager;
import com.necroclient.theme.NecroTheme;
import net.minecraft.client.Minecraft;
import net.minecraft.gizmos.GizmoStyle;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Renders 3D spark bursts & expanding impact shockwave rings when attacking entities.
 * 100% Blaze3D Gizmos (Native Vulkan + OpenGL compatible).
 */
public final class HitSparkRenderer {
    private HitSparkRenderer() {}

    private static final class Spark {
        Vec3 pos;
        Vec3 vel;
        final long createdMs;
        final boolean bright;

        Spark(Vec3 pos, Vec3 vel, long createdMs, boolean bright) {
            this.pos = pos;
            this.vel = vel;
            this.createdMs = createdMs;
            this.bright = bright;
        }
    }

    private static final class Shockwave {
        final Vec3 pos;
        final long createdMs;

        Shockwave(Vec3 pos, long createdMs) {
            this.pos = pos;
            this.createdMs = createdMs;
        }
    }

    private static final List<Spark> SPARKS = new ArrayList<>();
    private static final List<Shockwave> WAVES = new ArrayList<>();
    private static long lastFrameMs = System.currentTimeMillis();

    public static void spawnBurst(Entity target) {
        ModuleManager mm = ModuleManager.getInstance();
        if (!mm.hitSparks.isEnabled() || target == null) return;

        int count = mm.sparkCount.getInt();
        double speed = mm.sparkSpeed.getValue();
        Vec3 center = target.position().add(0, target.getBbHeight() * 0.55, 0);
        long now = System.currentTimeMillis();
        ThreadLocalRandom rng = ThreadLocalRandom.current();

        for (int i = 0; i < count; i++) {
            double theta = rng.nextDouble() * Math.PI * 2.0;
            double phi = rng.nextDouble(-0.4, 0.85) * Math.PI * 0.5;
            double spd = speed * rng.nextDouble(0.55, 1.25);
            Vec3 vel = new Vec3(
                Math.cos(theta) * Math.cos(phi) * spd,
                Math.sin(phi) * spd + 1.2,
                Math.sin(theta) * Math.cos(phi) * spd
            );
            SPARKS.add(new Spark(center, vel, now, i % 3 == 0));
        }

        if (mm.hitShockwave.getValue()) {
            WAVES.add(new Shockwave(target.position().add(0, 0.12, 0), now));
        }
    }

    public static void render(Minecraft client) {
        ModuleManager mm = ModuleManager.getInstance();
        long now = System.currentTimeMillis();
        float dt = Math.min(0.05f, Math.max(0.001f, (now - lastFrameMs) / 1000.0f));
        lastFrameMs = now;

        if (!mm.hitSparks.isEnabled() || client.player == null || client.level == null) {
            SPARKS.clear();
            WAVES.clear();
            return;
        }

        int accent = NecroTheme.getAccent();
        int bright = NecroTheme.getAccentBright();

        Iterator<Spark> it = SPARKS.iterator();
        while (it.hasNext()) {
            Spark s = it.next();
            float age = (now - s.createdMs) / 420.0f;
            if (age >= 1.0f) {
                it.remove();
                continue;
            }

            Vec3 prev = s.pos;
            s.vel = s.vel.multiply(0.94, 0.94, 0.94).add(0, -9.5 * dt, 0);
            s.pos = s.pos.add(s.vel.scale(dt));

            Vec3 tail = prev.lerp(s.pos, -1.6);
            float alpha = 1.0f - age;
            int col = NecroTheme.withAlpha(s.bright ? bright : accent, alpha);
            Gizmos.line(tail, s.pos, col, 2.4f);
            Gizmos.point(s.pos, NecroTheme.withAlpha(bright, alpha), 3.2f * alpha + 1.0f);
        }

        Iterator<Shockwave> wit = WAVES.iterator();
        while (wit.hasNext()) {
            Shockwave w = wit.next();
            float age = (now - w.createdMs) / 340.0f;
            if (age >= 1.0f) {
                wit.remove();
                continue;
            }
            float radius = 0.25f + age * 1.65f;
            float alpha = (1.0f - age) * 0.92f;
            Gizmos.circle(w.pos, radius, GizmoStyle.stroke(NecroTheme.withAlpha(bright, alpha), 2.5f));
            Gizmos.circle(w.pos.add(0, age * 0.45, 0), radius * 0.65f, GizmoStyle.stroke(NecroTheme.withAlpha(accent, alpha * 0.7f), 1.6f));
        }
    }
}
