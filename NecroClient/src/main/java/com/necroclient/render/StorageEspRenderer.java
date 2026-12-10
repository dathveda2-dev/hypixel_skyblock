package com.necroclient.render;

import com.necroclient.module.ModuleManager;
import com.necroclient.theme.NecroTheme;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.gizmos.GizmoStyle;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.entity.EnderChestBlockEntity;
import net.minecraft.world.level.block.entity.ShulkerBoxBlockEntity;
import net.minecraft.world.level.block.entity.SkullBlockEntity;
import net.minecraft.world.level.block.entity.TrappedChestBlockEntity;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Scans loaded chunk block entities sent by the server and highlights
 * chests, ender chests, shulkers, barrels, and skulls (e.g. dungeon secrets).
 */
public final class StorageEspRenderer {
    private StorageEspRenderer() {}

    public static void render(Minecraft client) {
        ModuleManager mm = ModuleManager.getInstance();
        if (!mm.storageEsp.isEnabled() || client.player == null || client.level == null) {
            return;
        }

        double range = mm.storageRange.getValue();
        double rangeSq = range * range;
        boolean showChests = mm.storageChests.getValue();
        boolean showEnder = mm.storageEnder.getValue();
        boolean showSkulls = mm.storageSkulls.getValue();
        boolean tracers = mm.storageTracers.getValue();

        int chunkRadius = Math.min(6, (int) Math.ceil(range / 16.0));
        int playerCx = client.player.chunkPosition().x();
        int playerCz = client.player.chunkPosition().z();
        Vec3 playerPos = client.player.position();

        float partialTick = client.getDeltaTracker().getGameTimeDeltaPartialTick(true);
        Vec3 camOrigin = client.player.getEyePosition(partialTick)
            .add(client.player.getViewVector(partialTick).scale(1.2));

        for (int dx = -chunkRadius; dx <= chunkRadius; dx++) {
            for (int dz = -chunkRadius; dz <= chunkRadius; dz++) {
                LevelChunk chunk = client.level.getChunkSource().getChunk(playerCx + dx, playerCz + dz, ChunkStatus.FULL, false);
                if (chunk == null) continue;

                for (BlockEntity be : chunk.getBlockEntities().values()) {
                    BlockPos pos = be.getBlockPos();
                    double distSq = playerPos.distanceToSqr(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5);
                    if (distSq > rangeSq) continue;

                    int stroke = 0;
                    int fill = 0;
                    AABB box = null;

                    if (be instanceof TrappedChestBlockEntity && showChests) {
                        stroke = 0xFFFF5533;
                        fill = 0x26FF5533;
                        box = new AABB(pos).deflate(0.06);
                    } else if ((be instanceof ChestBlockEntity || be instanceof BarrelBlockEntity) && showChests) {
                        stroke = 0xFFFFB830;
                        fill = 0x22FFB830;
                        box = new AABB(pos).deflate(0.06);
                    } else if ((be instanceof EnderChestBlockEntity || be instanceof ShulkerBoxBlockEntity) && showEnder) {
                        stroke = 0xFFB44CFF;
                        fill = 0x26B44CFF;
                        box = new AABB(pos).deflate(0.06);
                    } else if (be instanceof SkullBlockEntity && showSkulls) {
                        stroke = NecroTheme.withAlpha(NecroTheme.getAccentBright(), 0.95f);
                        fill = NecroTheme.withAlpha(NecroTheme.getAccent(), 0.24f);
                        box = new AABB(pos.getX() + 0.22, pos.getY(), pos.getZ() + 0.22, pos.getX() + 0.78, pos.getY() + 0.55, pos.getZ() + 0.78);
                    }

                    if (box == null) continue;

                    Gizmos.cuboid(box, GizmoStyle.strokeAndFill(stroke, 1.8f, fill)).setAlwaysOnTop();
                    if (tracers) {
                        Gizmos.line(camOrigin, box.getCenter(), NecroTheme.withAlpha(stroke, 0.65f), 1.2f).setAlwaysOnTop();
                    }
                }
            }
        }
    }
}
