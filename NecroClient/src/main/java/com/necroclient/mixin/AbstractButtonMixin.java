package com.necroclient.mixin;

import com.necroclient.module.ModuleManager;
import com.necroclient.theme.NecroTheme;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(AbstractButton.class)
public abstract class AbstractButtonMixin extends AbstractWidget {
    protected AbstractButtonMixin(int x, int y, int width, int height, Component message) {
        super(x, y, width, height, message);
    }

    @Inject(method = "extractDefaultSprite", at = @At("HEAD"), cancellable = true)
    private void necroclient$onExtractDefaultSprite(GuiGraphicsExtractor g, CallbackInfo ci) {
        if (!ModuleManager.getInstance().menuOverhaul.isEnabled()) {
            return;
        }

        int x = this.getX();
        int y = this.getY();
        int w = this.getWidth();
        int h = this.getHeight();
        boolean hovered = this.isHoveredOrFocused();
        boolean enabled = this.active;

        int accent = NecroTheme.getAccent();
        int bright = NecroTheme.getAccentBright();
        int dim = NecroTheme.getAccentDim();

        int bg = !enabled
            ? 0xBB030504
            : (hovered ? NecroTheme.withAlpha(accent, 0.22f) : 0xDD060907);
        int border = !enabled
            ? NecroTheme.withAlpha(dim, 0.45f)
            : (hovered ? bright : NecroTheme.withAlpha(accent, 0.72f));

        NecroTheme.drawGlowBox(g, x, y, w, h, bg, border, hovered && enabled);

        if (enabled) {
            // Left accent bar & corner brackets on hover
            g.fill(x + 1, y + 2, x + 3, y + h - 2, hovered ? bright : accent);
            if (hovered) {
                NecroTheme.drawCornerBrackets(g, x - 1, y - 1, w + 2, h + 2, 4, bright);
            }
        }

        ci.cancel();
    }
}
