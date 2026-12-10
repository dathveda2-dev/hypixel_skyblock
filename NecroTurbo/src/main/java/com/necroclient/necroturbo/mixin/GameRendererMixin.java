package com.necroclient.necroturbo.mixin;

import com.necroclient.necroturbo.TurboConfig;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(GameRenderer.class)
public abstract class GameRendererMixin {
    @Inject(method = "render", at = @At("HEAD"))
    private void necroturbo$onFrameStart(DeltaTracker deltaTracker, boolean renderLevel, CallbackInfo ci) {
        TurboConfig.onFrameStart(Minecraft.getInstance());
    }
}
