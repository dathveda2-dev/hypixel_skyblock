package com.necroclient.mixin;

import com.necroclient.gui.NecroClickGuiScreen;
import com.necroclient.module.ModuleManager;
import com.necroclient.render.EntityEspRenderer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Minecraft.class)
public abstract class MinecraftPauseMixin {
    @Shadow
    @Final
    public Gui gui;

    @Shadow
    public abstract void setScreenAndShow(Screen screen);

    @Inject(method = "pauseGame", at = @At("HEAD"), cancellable = true)
    private void necroclient$onPauseGame(boolean pauseOnly, CallbackInfo ci) {
        if (this.gui.screen() == null && ModuleManager.getInstance().escClickGui.isEnabled()) {
            this.setScreenAndShow(new NecroClickGuiScreen(!pauseOnly));
            ci.cancel();
        }
    }

    @Inject(method = "shouldEntityAppearGlowing", at = @At("HEAD"), cancellable = true)
    private void necroclient$espShouldGlow(Entity entity, CallbackInfoReturnable<Boolean> cir) {
        Minecraft self = (Minecraft) (Object) this;
        if (EntityEspRenderer.getGlowColor(self, entity) >= 0) {
            cir.setReturnValue(true);
        }
    }
}
