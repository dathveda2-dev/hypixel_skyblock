package com.necroclient.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import com.necroclient.module.ModuleManager;
import net.minecraft.client.renderer.ScreenEffectRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ScreenEffectRenderer.class)
public abstract class ScreenEffectRendererMixin {
    @Inject(method = "submitFire", at = @At("HEAD"))
    private static void necroclient$onSubmitFire(
        PoseStack poseStack, SubmitNodeCollector collector, TextureAtlasSprite sprite, CallbackInfo ci
    ) {
        ModuleManager mm = ModuleManager.getInstance();
        if (mm.cleanCamera.isEnabled() && mm.lowFire.getValue()) {
            poseStack.translate(0.0f, -0.32f, 0.0f);
        }
    }
}
