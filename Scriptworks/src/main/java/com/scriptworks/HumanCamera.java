package com.scriptworks;

import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;

import java.util.Random;

public class HumanCamera {
    private static final Random random = new Random();

    // Glide state
    private boolean gliding = false;
    private float startYaw;
    private float startPitch;
    private float targetYaw;
    private float targetPitch;
    private long startTime;
    private long durationMs;
    private float inaccuracy;
    private float overshoot;

    // Stable anchor & continuous human micro-tremor (while mining / holding crosshair)
    private float anchorYaw;
    private float anchorPitch;
    private boolean hasAnchor = false;
    private double driftPhaseYaw = 0;
    private double driftPhasePitch = 0;

    public synchronized void startGlide(Minecraft client, float toYaw, float toPitch, long durationMs, float inaccuracy) {
        if (client == null || client.player == null) return;
        this.startYaw = client.player.getYRot();
        this.startPitch = client.player.getXRot();

        // Calculate shortest angular path for yaw (-180 to 180 wrapping)
        float diffYaw = Mth.wrapDegrees(toYaw - this.startYaw);
        this.targetYaw = this.startYaw + diffYaw;
        this.targetPitch = Mth.clamp(toPitch, -90f, 90f);

        // Subtle inaccuracy introduces realistic micro-offset (strictly bounded to block face)
        if (inaccuracy > 0) {
            float maxOffset = Math.min(inaccuracy * 0.15f, 0.12f);
            float noiseYaw = (float) (random.nextGaussian() * maxOffset);
            float noisePitch = (float) (random.nextGaussian() * maxOffset * 0.7f);
            this.targetYaw += noiseYaw;
            this.targetPitch = Mth.clamp(this.targetPitch + noisePitch, -90f, 90f);
        }

        // Realistic human turning speed: minimum 280ms for micro-movements, scale with angular distance
        float totalAngle = Math.abs(diffYaw) + Math.abs(toPitch - startPitch);
        long humanMin = (long) (280 + Math.sqrt(totalAngle) * 30.0);
        long chosenDuration = durationMs > 0 ? durationMs : humanMin;
        this.durationMs = Math.max(200, chosenDuration);

        this.startTime = System.currentTimeMillis();
        this.inaccuracy = inaccuracy;
        // Minor human overshoot on wider turns (> 20 deg)
        this.overshoot = Math.abs(diffYaw) > 20f ? 0.02f : 0.0f;
        this.hasAnchor = false;
        this.gliding = true;
    }

    public synchronized void startGlideWithAlt(Minecraft client, float toYaw, float toPitch, Float altYaw, Float altPitch, long durationMs, float inaccuracy) {
        // Forward directly to standard glide without mid-flight mind-changes
        startGlide(client, toYaw, toPitch, durationMs, inaccuracy);
    }

    /**
     * Exponentially smooth real-time target tracking (for moving/flying pests or entities).
     * Clamps angular velocity to realistic human mouse speeds while tracking continuously
     * without restarting ease-in curves or accumulating random drift.
     */
    public synchronized void trackTarget(Minecraft client, float toYaw, float toPitch) {
        if (client == null || client.player == null) return;
        this.gliding = false;
        this.hasAnchor = false;

        float curYaw = client.player.getYRot();
        float curPitch = client.player.getXRot();

        float diffYaw = Mth.wrapDegrees(toYaw - curYaw);
        float diffPitch = toPitch - curPitch;

        float stepYaw = Mth.clamp(diffYaw * 0.45f, -35f, 35f);
        float stepPitch = Mth.clamp(diffPitch * 0.45f, -30f, 30f);

        client.player.setYRot(curYaw + stepYaw);
        client.player.setXRot(Mth.clamp(curPitch + stepPitch, -90f, 90f));
    }

    public synchronized void tick(Minecraft client) {
        if (client == null || client.player == null) return;

        long now = System.currentTimeMillis();

        if (gliding) {
            long elapsed = now - startTime;
            float t = Math.min(1.0f, (float) elapsed / (float) durationMs);

            // Quintic ease-in-out S-curve for human muscle acceleration and deceleration
            float smoothT = t * t * t * (t * (t * 6f - 15f) + 10f);

            // Human overshoot wave during mid-turn
            if (overshoot > 0 && t > 0.3f && t < 0.92f) {
                float overshootWave = (float) Math.sin((t - 0.3f) / 0.62f * Math.PI) * overshoot;
                smoothT += overshootWave;
            }

            // Subtle micro-tremor that settles smoothly as crosshair locks onto center
            float tremor = (1.0f - t) * (inaccuracy * 0.04f);
            float jitterYaw = tremor > 0 ? (float) (random.nextGaussian() * tremor) : 0;
            float jitterPitch = tremor > 0 ? (float) (random.nextGaussian() * tremor) : 0;

            float currentYaw = startYaw + (targetYaw - startYaw) * smoothT + jitterYaw;
            float currentPitch = Mth.clamp(startPitch + (targetPitch - startPitch) * smoothT + jitterPitch, -90f, 90f);

            client.player.setYRot(currentYaw);
            client.player.setXRot(currentPitch);

            if (t >= 1.0f) {
                gliding = false;
                client.player.setYRot(targetYaw);
                client.player.setXRot(targetPitch);
                this.anchorYaw = targetYaw;
                this.anchorPitch = targetPitch;
                this.hasAnchor = true;
            }
        } else {
            // Natural human hand micro-tremor while mining or holding attack:
            // Firmly anchored to target face center - NEVER drifts off the block!
            boolean isAttacking = client.options != null && client.options.keyAttack.isDown();
            if (isAttacking) {
                if (!hasAnchor) {
                    anchorYaw = client.player.getYRot();
                    anchorPitch = client.player.getXRot();
                    hasAnchor = true;
                }
                driftPhaseYaw += 0.05;
                driftPhasePitch += 0.04;

                // Tiny physiological hand tremor bounded to +/- 0.015 degrees around block center
                float microYaw = (float) (Math.sin(driftPhaseYaw) * 0.015);
                float microPitch = (float) (Math.cos(driftPhasePitch) * 0.012);

                client.player.setYRot(anchorYaw + microYaw);
                client.player.setXRot(Mth.clamp(anchorPitch + microPitch, -90f, 90f));
            } else {
                hasAnchor = false;
            }
        }
    }

    public synchronized boolean isGliding() {
        return gliding;
    }

    public synchronized long getRemainingGlideMs() {
        if (!gliding) return 0;
        long elapsed = System.currentTimeMillis() - startTime;
        return Math.max(0, durationMs - elapsed);
    }

    public synchronized void stop() {
        this.gliding = false;
        this.hasAnchor = false;
    }
}
