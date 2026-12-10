package com.necroclient.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import com.necroclient.module.ModuleManager;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(GameRenderer.class)
public abstract class GameRendererMixin {
    @Inject(method = "bobHurt", at = @At("HEAD"), cancellable = true)
    private void necroclient$onBobHurt(CameraRenderState state, PoseStack poseStack, CallbackInfo ci) {
        ModuleManager mm = ModuleManager.getInstance();
        if (mm.cleanCamera.isEnabled() && mm.noHurtCam.getValue()) {
            ci.cancel();
        }
    }

    @Inject(method = "nightVisionScale", at = @At("HEAD"), cancellable = true)
    private static void necroclient$onNightVisionScale(LivingEntity entity, float partialTick, CallbackInfoReturnable<Float> cir) {
        if (ModuleManager.getInstance().fullbright.isEnabled()) {
            cir.setReturnValue(1.0f);
        }
    }
}
