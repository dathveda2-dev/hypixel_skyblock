package com.necroclient.mixin;

import com.necroclient.module.ModuleManager;
import com.necroclient.theme.NecroTheme;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.tooltip.TooltipRenderUtil;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(TooltipRenderUtil.class)
public abstract class TooltipRenderUtilMixin {
    @Inject(method = "extractTooltipBackground", at = @At("HEAD"), cancellable = true)
    private static void necroclient$onExtractTooltipBg(
        GuiGraphicsExtractor g, int x, int y, int width, int height, Identifier style, CallbackInfo ci
    ) {
        ModuleManager mm = ModuleManager.getInstance();
        if (!mm.necroTooltips.isEnabled()) {
            return;
        }

        int pad = 3;
        int bx = x - pad;
        int by = y - pad;
        int bw = width + pad * 2;
        int bh = height + pad * 2;

        int accent = NecroTheme.getAccent();
        int bright = NecroTheme.getAccentBright();
        NecroTheme.drawGlowBox(g, bx, by, bw, bh, 0xEE040705, NecroTheme.withAlpha(accent, 0.88f), true);

        if (mm.tooltipBrackets.getValue()) {
            NecroTheme.drawCornerBrackets(g, bx - 1, by - 1, bw + 2, bh + 2, 4, bright);
        }

        ci.cancel();
    }
}
