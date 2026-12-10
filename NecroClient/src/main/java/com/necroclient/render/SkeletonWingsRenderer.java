package com.necroclient.render;

import com.necroclient.module.ModuleManager;
import com.necroclient.theme.NecroTheme;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/**
 * Renders Blender-sculpted 3D holographic skeleton wings attached to the player's back.
 */
public final class SkeletonWingsRenderer {
    private SkeletonWingsRenderer() {}

    public static void render(Minecraft client) {
        ModuleManager mm = ModuleManager.getInstance();
        if (!mm.skeletonWings.isEnabled() || client.player == null || client.level == null) {
            return;
        }
        if (client.options.getCameraType().isFirstPerson() && !mm.wingsFirstPerson.getValue()) {
            return;
        }

        double scale = mm.wingsScale.getValue();
        double flapSpeed = mm.wingsFlapSpeed.getValue();
        boolean activeMove = client.player.isSprinting() || !client.player.onGround();
        double time = System.currentTimeMillis() * 0.001 * flapSpeed * (activeMove ? 1.8 : 1.0);

        float partialTick = client.getDeltaTracker().getGameTimeDeltaPartialTick(true);
        float flap = (float) Math.sin(time * 2.2) * (activeMove ? 0.24f : 0.11f);
        float bodyYawDeg = Mth.rotLerp(partialTick, client.player.yBodyRotO, client.player.yBodyRot);
        double bodyYawRad = Math.toRadians(bodyYawDeg);

        // Mount on player's upper back (world back = (+sin(yaw), 0, -cos(yaw)))
        double backX = Math.sin(bodyYawRad) * 0.18;
        double backZ = -Math.cos(bodyYawRad) * 0.18;
        Vec3 pos = client.player.getPosition(partialTick);
        Vec3 mount = pos.add(backX, client.player.isCrouching() ? 1.10 : 1.32, backZ);

        int accent = NecroTheme.getAccent();
        int bright = NecroTheme.getAccentBright();
        int dim = NecroTheme.getAccentDim();
        int fillCol = NecroTheme.withAlpha(dim, 0.45f);
        int edgeCol = NecroTheme.withAlpha(bright, 0.95f);

        ObjMeshLoader.MeshData wing = ObjMeshLoader.load("/assets/necroclient/models/skeleton_wing.obj");

        // Left wing (+X) & Right wing (-X) with symmetrical backward sweep & flap
        double leftYaw = bodyYawRad - 0.20 - flap;
        double rightYaw = bodyYawRad + 0.20 + flap;

        wing.renderTransformed(mount, leftYaw, scale, scale, scale, fillCol, NecroTheme.withAlpha(accent, 0.95f), 2.2f);
        wing.renderTransformed(mount, rightYaw, -scale, scale, scale, fillCol, edgeCol, 2.2f);
    }
}
