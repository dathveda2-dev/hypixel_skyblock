package com.necroclient.necroturbo.mixin;

import com.necroclient.necroturbo.TurboConfig;
import net.minecraft.client.CloudStatus;
import net.minecraft.client.renderer.CloudRenderer;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(CloudRenderer.class)
public abstract class CloudRendererMixin {
    @Inject(method = "render", at = @At("HEAD"), cancellable = true)
    private void necroturbo$skipClouds(
        int color, CloudStatus status, float height, int radius, Vec3 camPos, long tick, float partialTick, CallbackInfo ci
    ) {
        if (TurboConfig.frameEnabled && TurboConfig.noClouds) {
            ci.cancel();
        }
    }
}
