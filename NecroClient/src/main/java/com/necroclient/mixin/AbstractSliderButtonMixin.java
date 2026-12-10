package com.necroclient.mixin;

import com.necroclient.module.ModuleManager;
import com.necroclient.theme.NecroTheme;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(AbstractSliderButton.class)
public abstract class AbstractSliderButtonMixin extends AbstractWidget {
    @Shadow
    protected double value;

    protected AbstractSliderButtonMixin(int x, int y, int width, int height, Component message) {
        super(x, y, width, height, message);
    }

    @Shadow
    protected abstract void handleCursor(GuiGraphicsExtractor g);

    @Inject(method = "extractWidgetRenderState", at = @At("HEAD"), cancellable = true)
    private void necroclient$onExtractSlider(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick, CallbackInfo ci) {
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

        int border = !enabled
            ? NecroTheme.withAlpha(dim, 0.45f)
            : (hovered ? bright : NecroTheme.withAlpha(accent, 0.72f));

        NecroTheme.drawGlowBox(g, x, y, w, h, 0xDD050806, border, hovered && enabled);

        // Progress fill
        int innerW = Math.max(0, w - 2);
        int fillW = (int) Math.round(Math.max(0.0, Math.min(1.0, this.value)) * innerW);
        if (fillW > 0) {
            g.fill(x + 1, y + 1, x + 1 + fillW, y + h - 1, NecroTheme.withAlpha(accent, hovered ? 0.28f : 0.18f));
            g.fill(x + 1, y + h - 3, x + 1 + fillW, y + h - 1, hovered ? bright : accent);
        }

        // Slider handle
        int handleX = x + 1 + Math.max(0, Math.min(innerW - 6, (int) Math.round(this.value * (innerW - 6))));
        g.fill(handleX, y + 2, handleX + 6, y + h - 2, hovered ? bright : accent);
        g.outline(handleX, y + 2, 6, h - 4, NecroTheme.DEEP_BLACK);

        // Label
        Minecraft mc = Minecraft.getInstance();
        if (mc != null) {
            Font font = mc.font;
            int textColor = enabled ? (hovered ? bright : NecroTheme.TEXT_WHITE) : NecroTheme.TEXT_MUTED;
            g.centeredText(font, this.getMessage(), x + w / 2, y + (h - 8) / 2, textColor);
        }

        this.handleCursor(g);
        ci.cancel();
    }
}
