package com.necroclient.necroturbo.mixin;

import com.necroclient.necroturbo.TurboConfig;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(EntityRenderer.class)
public abstract class EntityRendererMixin<T extends Entity, S extends EntityRenderState> {
    @Inject(method = "getShadowRadius", at = @At("HEAD"), cancellable = true)
    private void necroturbo$disableShadow(S state, CallbackInfoReturnable<Float> cir) {
        if ((TurboConfig.cullingEnabled && TurboConfig.noEntityShadows) || TurboConfig.isMotionDropping()) {
            cir.setReturnValue(0.0f);
        }
    }

    @Inject(method = "shouldShowName", at = @At("HEAD"), cancellable = true)
    private void necroturbo$cullNametag(T entity, double distSq, CallbackInfoReturnable<Boolean> cir) {
        if (!TurboConfig.cullingEnabled) return;
        double maxD = TurboConfig.nametagMaxDist;
        if (distSq > maxD * maxD || TurboConfig.isMotionDropping()) {
            cir.setReturnValue(false);
        }
    }
}
