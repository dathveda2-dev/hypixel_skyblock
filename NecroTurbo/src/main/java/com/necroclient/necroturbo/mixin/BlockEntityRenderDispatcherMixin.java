package com.necroclient.necroturbo.mixin;

import com.necroclient.necroturbo.TurboConfig;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderDispatcher;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.SkullBlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(BlockEntityRenderDispatcher.class)
public abstract class BlockEntityRenderDispatcherMixin {
    @Inject(method = "tryExtractRenderState", at = @At("HEAD"), cancellable = true)
    private <E extends BlockEntity, S extends BlockEntityRenderState> void necroturbo$cullBlockEntity(
        E blockEntity,
        float partialTick,
        ModelFeatureRenderer.CrumblingOverlay crumblingOverlay,
        boolean flag,
        CallbackInfoReturnable<S> cir
    ) {
        if (blockEntity == null || !TurboConfig.hasCamera) return;
        BlockPos pos = blockEntity.getBlockPos();
        double bx = pos.getX() + 0.5;
        double by = pos.getY() + 0.5;
        double bz = pos.getZ() + 0.5;
        double dx = bx - TurboConfig.camX;
        double dy = by - TurboConfig.camY;
        double dz = bz - TurboConfig.camZ;
        double distSq = dx * dx + dy * dy + dz * dz;

        if (TurboConfig.cullingEnabled) {
            if (blockEntity instanceof SkullBlockEntity) {
                double maxSkull = TurboConfig.skullMaxDist;
                if (distSq > maxSkull * maxSkull) {
                    TurboConfig.culledBlockEntitiesThisFrame++;
                    cir.setReturnValue(null);
                    return;
                }
            }

            double maxBe = TurboConfig.blockEntityDist;
            if (distSq > maxBe * maxBe) {
                TurboConfig.culledBlockEntitiesThisFrame++;
                cir.setReturnValue(null);
                return;
            }

            if (TurboConfig.behindBackCull && TurboConfig.isBehindCamera(bx, by, bz, 36.0)) {
                TurboConfig.culledBlockEntitiesThisFrame++;
                cir.setReturnValue(null);
                return;
            }
        }

        if (TurboConfig.frameEnabled) {
            if (TurboConfig.isMotionDropping() && distSq > 16.0 * 16.0) {
                TurboConfig.culledBlockEntitiesThisFrame++;
                cir.setReturnValue(null);
                return;
            }
            if (TurboConfig.halfFrameBlockEntCut && TurboConfig.isOddFrame() && distSq > 12.0 * 12.0) {
                TurboConfig.culledBlockEntitiesThisFrame++;
                cir.setReturnValue(null);
            }
        }
    }
}
