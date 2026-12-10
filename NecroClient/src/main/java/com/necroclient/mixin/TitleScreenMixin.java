package com.necroclient.mixin;

import com.necroclient.module.ModuleManager;
import com.necroclient.theme.NecroTheme;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(TitleScreen.class)
public abstract class TitleScreenMixin extends Screen {
    protected TitleScreenMixin(Component title) {
        super(title);
    }

    @Inject(method = "extractBackground", at = @At("RETURN"))
    private void necroclient$onExtractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick, CallbackInfo ci) {
        if (!ModuleManager.getInstance().menuOverhaul.isEnabled()) {
            return;
        }
        int accent = NecroTheme.getAccent();
        // Deep-black & emerald atmosphere tint over the start menu panorama
        g.fillGradient(0, 0, this.width, this.height, 0xBB020503, 0xDD030805);
        g.fillGradient(0, this.height / 2, this.width, this.height, 0x00000000, NecroTheme.withAlpha(accent, 0.14f));
        g.fill(0, 0, this.width, 1, NecroTheme.withAlpha(accent, 0.55f));
        g.fill(0, this.height - 1, this.width, this.height, NecroTheme.withAlpha(accent, 0.55f));

        // Hanging holo chains in the start menu top corners
        NecroTheme.drawHangingChain(g, 20, 0, 6, 9, 0.0f, accent, NecroTheme.DEEP_BLACK);
        NecroTheme.drawHangingChain(g, this.width - 20, 0, 6, 9, 1.5f, accent, NecroTheme.DEEP_BLACK);
    }
}
