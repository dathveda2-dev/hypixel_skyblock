package com.necroclient.mixin;

import com.necroclient.module.ModuleManager;
import com.necroclient.theme.NecroTheme;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.BossHealthOverlay;
import net.minecraft.world.BossEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(BossHealthOverlay.class)
public abstract class BossHealthOverlayMixin {
    @Inject(
        method = "extractBar(Lnet/minecraft/client/gui/GuiGraphicsExtractor;IILnet/minecraft/world/BossEvent;)V",
        at = @At("HEAD"),
        cancellable = true
    )
    private void necroclient$onExtractBar(GuiGraphicsExtractor g, int x, int y, BossEvent event, CallbackInfo ci) {
        ModuleManager mm = ModuleManager.getInstance();
        if (!mm.necroBossBar.isEnabled()) {
            return;
        }

        int barW = 182;
        int barH = 6;
        int accent = NecroTheme.getAccent();
        int bright = NecroTheme.getAccentBright();
        float pulse = mm.bossBarPulse.getValue() ? (0.65f + 0.35f * NecroTheme.pulse(3.0)) : 0.85f;
        int borderColor = NecroTheme.withAlpha(accent, pulse);

        // Deep black frame with neon green glow
        NecroTheme.drawGlowBox(g, x, y, barW, barH, NecroTheme.DEEP_BLACK, borderColor, mm.bossBarPulse.getValue());

        // Progress fill
        float progress = Math.max(0.0f, Math.min(1.0f, event.getProgress()));
        int fillW = Math.round(progress * (barW - 2));
        if (fillW > 0) {
            g.fillGradient(x + 1, y + 1, x + 1 + fillW, y + barH - 1, bright, accent);
        }

        // Stylized chain-link endcaps
        if (mm.bossBarChains.getValue()) {
            g.outline(x - 6, y - 1, 5, barH + 2, borderColor);
            g.fill(x - 5, y, x - 2, y + barH, NecroTheme.DEEP_BLACK);
            g.outline(x + barW + 1, y - 1, 5, barH + 2, borderColor);
            g.fill(x + barW + 2, y, x + barW + 5, y + barH, NecroTheme.DEEP_BLACK);
        }

        ci.cancel();
    }
}
