package com.necroclient.necroturbo.mixin;

import com.mojang.blaze3d.platform.FramerateLimitTracker;
import com.necroclient.necroturbo.TurboConfig;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(FramerateLimitTracker.class)
public abstract class FramerateLimitTrackerMixin {
    @Inject(method = "getFramerateLimit", at = @At("HEAD"), cancellable = true)
    private void necroturbo$capUnfocusedFps(CallbackInfoReturnable<Integer> cir) {
        if (!TurboConfig.frameEnabled || TurboConfig.unfocusedFps <= 0) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc != null && !mc.isWindowActive()) {
            cir.setReturnValue(TurboConfig.unfocusedFps);
        }
    }
}
