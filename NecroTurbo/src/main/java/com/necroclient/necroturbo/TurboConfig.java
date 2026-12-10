package com.necroclient.necroturbo;

import net.minecraft.client.Minecraft;
import net.minecraft.world.phys.Vec3;

/**
 * Zero-allocation runtime state & live settings for NecroTurbo.
 * Every optimization has its own toggle/slider synced from NecroClient's ClickGUI (or standalone defaults).
 */
public final class TurboConfig {
    // --- Module 1: TurboFrame (Frame-Cutting, Interleaving & Latency) ---
    public static volatile boolean frameEnabled = true;
    public static volatile boolean halfFrameEntityCut = false;     // Opt-in: drops distant entities on odd frames
    public static volatile boolean halfFrameBlockEntCut = false;   // Opt-in: drops distant block entities on odd frames
    public static volatile boolean halfRateParticleTick = true;    // Ticks particles at 10Hz instead of 20Hz (zero flicker)
    public static volatile boolean motionDetailDrop = true;        // DIY VRS: drops distant detail during fast camera turns
    public static volatile double motionThreshold = 10.0;          // Degrees/tick to trigger fast-turn detail drop
    public static volatile int unfocusedFps = 15;                  // FPS cap when window is unfocused (0 = disabled)
    public static volatile boolean noWeather = true;               // Skip rain/snow render pass
    public static volatile boolean noClouds = true;                // Skip cloud render pass

    // --- Module 2: TurboCulling (SkyBlock & Entity/BlockEntity Culling) ---
    public static volatile boolean cullingEnabled = true;
    public static volatile boolean hideArmorStands = true;         // Cull invisible SkyBlock hologram armor stands beyond distance
    public static volatile double armorStandDist = 16.0;           // Max render distance for armor stands (blocks)
    public static volatile double entityMaxDist = 48.0;            // Max render distance for non-player mobs (blocks)
    public static volatile boolean hideDeadEntities = true;        // Skip dying/dead entity animations
    public static volatile boolean hideXpOrbs = true;              // Skip rendering XP orbs
    public static volatile boolean hideItemDrops = false;          // Optionally hide all dropped items
    public static volatile double itemDropDist = 24.0;             // Max render distance for dropped items (blocks)
    public static volatile boolean noEntityShadows = true;         // Disable all entity ground shadows
    public static volatile double nametagMaxDist = 20.0;           // Max distance for floating nametags (blocks)
    public static volatile double skullMaxDist = 24.0;             // Max distance for SkullBlockEntity (SkyBlock heads/minions)
    public static volatile double blockEntityDist = 40.0;          // Max distance for chests/signs/banners/beacons
    public static volatile boolean behindBackCull = true;          // Dot-product back-cone culling behind camera

    // --- Module 3: TurboParticles (Particle Budget & Spam Killer) ---
    public static volatile boolean particlesEnabled = true;
    public static volatile int particleCapPerTick = 120;           // Max new particles per tick (0 = disable all)
    public static volatile double particleMaxDist = 24.0;          // Max spawn distance from player (blocks)
    public static volatile boolean blockExplosions = true;         // Block explosion/smoke/poof spam
    public static volatile boolean blockSpellSpam = true;          // Block enchant/witch/portal/flame/dripping spam
    public static volatile boolean blockBlockBreak = false;        // Optionally block block-break debris (powder mining)

    // --- Per-frame / per-tick runtime telemetry ---
    public static long frameCounter = 0L;
    public static long tickCounter = 0L;
    public static int particlesSpawnedThisTick = 0;
    public static int culledEntitiesThisFrame = 0;
    public static int culledBlockEntitiesThisFrame = 0;
    public static int lastCulledEntities = 0;
    public static int lastCulledBlockEntities = 0;

    private static float lastYaw = 0f;
    private static float lastPitch = 0f;
    private static boolean hasLastRot = false;
    private static long motionDropUntilMs = 0L;

    // Cached camera basis for fast behind-back culling
    public static double camX, camY, camZ;
    public static double camLookX, camLookY, camLookZ;
    public static boolean hasCamera = false;

    private TurboConfig() {}

    public static void onFrameStart(Minecraft mc) {
        frameCounter++;
        lastCulledEntities = culledEntitiesThisFrame;
        lastCulledBlockEntities = culledBlockEntitiesThisFrame;
        culledEntitiesThisFrame = 0;
        culledBlockEntitiesThisFrame = 0;

        if (mc != null && mc.player != null) {
            Vec3 eye = mc.player.getEyePosition(1.0f);
            Vec3 look = mc.player.getLookAngle();
            camX = eye.x;
            camY = eye.y;
            camZ = eye.z;
            camLookX = look.x;
            camLookY = look.y;
            camLookZ = look.z;
            hasCamera = true;
        } else {
            hasCamera = false;
        }
    }

    public static void onClientTick(Minecraft mc) {
        tickCounter++;
        particlesSpawnedThisTick = 0;

        if (mc == null || mc.player == null) {
            hasLastRot = false;
            return;
        }

        float yaw = mc.player.getYRot();
        float pitch = mc.player.getXRot();
        if (hasLastRot && frameEnabled && motionDetailDrop) {
            float dyaw = Math.abs(yaw - lastYaw);
            if (dyaw > 180f) dyaw = 360f - dyaw;
            float dpitch = Math.abs(pitch - lastPitch);
            if (dyaw + dpitch >= motionThreshold) {
                motionDropUntilMs = System.currentTimeMillis() + 160L;
            }
        }
        lastYaw = yaw;
        lastPitch = pitch;
        hasLastRot = true;
    }

    public static boolean isMotionDropping() {
        return frameEnabled && motionDetailDrop && System.currentTimeMillis() < motionDropUntilMs;
    }

    public static boolean isOddFrame() {
        return (frameCounter & 1L) == 1L;
    }

    public static boolean isBehindCamera(double x, double y, double z, double minDistSq) {
        if (!hasCamera) return false;
        double dx = x - camX;
        double dy = y - camY;
        double dz = z - camZ;
        double distSq = dx * dx + dy * dy + dz * dz;
        if (distSq < minDistSq) return false;
        double dot = dx * camLookX + dy * camLookY + dz * camLookZ;
        // Behind camera cone (~105 deg off-axis)
        return dot < -0.25 * Math.sqrt(distSq);
    }
}
