package com.necroclient.theme;

import com.necroclient.module.ModuleManager;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/**
 * Deep-black & neon-green hacker client palette and 2D/chain drawing helpers.
 */
public final class NecroTheme {
    private NecroTheme() {}

    // Deep Black surfaces
    public static final int DEEP_BLACK = 0xFF030504;
    public static final int PANEL_BLACK = 0xFF060907;
    public static final int HEADER_BLACK = 0xFF0A100C;
    public static final int SLOT_BLACK = 0xFF080D0A;
    public static final int TEXT_WHITE = 0xFFE8F5EC;
    public static final int TEXT_MUTED = 0xFF7B9985;

    public static int withAlpha(int argb, float alpha) {
        int a = Math.max(0, Math.min(255, Math.round(alpha * 255.0f)));
        return (a << 24) | (argb & 0x00FFFFFF);
    }

    public static int withAlphaInt(int argb, int alpha255) {
        int a = Math.max(0, Math.min(255, alpha255));
        return (a << 24) | (argb & 0x00FFFFFF);
    }

    public static int getPanelBg() {
        float op = ModuleManager.getInstance().bgOpacity.getFloat();
        return withAlpha(PANEL_BLACK, op);
    }

    public static int getAccent() {
        String mode = ModuleManager.getInstance().paletteMode.getValue();
        return switch (mode) {
            case "Neon Green" -> 0xFF00FF66;
            case "Mint" -> 0xFF00FFA3;
            case "Lime" -> 0xFF66FF00;
            default -> 0xFF10E858; // Emerald
        };
    }

    public static int getAccentDim() {
        String mode = ModuleManager.getInstance().paletteMode.getValue();
        return switch (mode) {
            case "Neon Green" -> 0xFF005E26;
            case "Mint" -> 0xFF005C3B;
            case "Lime" -> 0xFF286600;
            default -> 0xFF075923;
        };
    }

    public static int getAccentBright() {
        String mode = ModuleManager.getInstance().paletteMode.getValue();
        return switch (mode) {
            case "Neon Green" -> 0xFF5CFF9D;
            case "Mint" -> 0xFF6BFFCA;
            case "Lime" -> 0xFFA6FF5E;
            default -> 0xFF5AFF8C;
        };
    }

    public static float pulse(double speed) {
        double t = System.currentTimeMillis() * 0.001 * speed;
        return (float) (0.5 + 0.5 * Math.sin(t));
    }

    public static void drawGlowBox(GuiGraphicsExtractor g, int x, int y, int w, int h, int bgColor, int borderColor, boolean outerGlow) {
        if (outerGlow) {
            g.fill(x - 2, y - 2, x + w + 2, y + h + 2, withAlpha(borderColor, 0.14f));
            g.fill(x - 1, y - 1, x + w + 1, y + h + 1, withAlpha(borderColor, 0.28f));
        }
        g.fill(x, y, x + w, y + h, bgColor);
        g.outline(x, y, w, h, borderColor);
    }

    public static void drawCornerBrackets(GuiGraphicsExtractor g, int x, int y, int w, int h, int len, int color) {
        // Top-left
        g.fill(x, y, x + len, y + 1, color);
        g.fill(x, y, x + 1, y + len, color);
        // Top-right
        g.fill(x + w - len, y, x + w, y + 1, color);
        g.fill(x + w - 1, y, x + w, y + len, color);
        // Bottom-left
        g.fill(x, y + h - 1, x + len, y + h, color);
        g.fill(x, y + h - len, x + 1, y + h, color);
        // Bottom-right
        g.fill(x + w - len, y + h - 1, x + w, y + h, color);
        g.fill(x + w - 1, y + h - len, x + w, y + h, color);
    }

    /**
     * Draws a stylized holographic chain hanging vertically from (cx, topY).
     */
    public static void drawHangingChain(GuiGraphicsExtractor g, int cx, int topY, int links, int linkH, float swingPhase, int accent, int darkCore) {
        double t = System.currentTimeMillis() * 0.0022;
        for (int i = 0; i < links; i++) {
            float sway = swingPhase == 0 ? 0f : (float) Math.sin(t + swingPhase + i * 0.45) * (1.2f + i * 0.45f);
            int lx = Math.round(cx + sway);
            int ly = topY + i * (linkH - 2);
            boolean wide = (i % 2 == 0);
            int halfW = wide ? 4 : 2;

            // Subtle neon glow behind link
            g.fill(lx - halfW - 1, ly, lx + halfW + 1, ly + linkH, withAlpha(accent, 0.16f));
            // Outer neon green link
            g.outline(lx - halfW, ly, halfW * 2, linkH, withAlpha(accent, 0.90f));
            // Deep black inner core
            if (halfW > 2) {
                g.fill(lx - halfW + 1, ly + 1, lx + halfW - 1, ly + linkH - 1, darkCore);
            }
            // Inner bright glint on alternating links
            if (!wide) {
                g.fill(lx, ly + 1, lx + 1, ly + linkH - 1, withAlpha(getAccentBright(), 0.85f));
            }
        }
        // Glowing terminal claw/shackle at the bottom of the chain
        float endSway = swingPhase == 0 ? 0f : (float) Math.sin(t + swingPhase + links * 0.45) * (1.2f + links * 0.45f);
        int ex = Math.round(cx + endSway);
        int ey = topY + links * (linkH - 2);
        g.fill(ex - 4, ey, ex + 4, ey + 6, withAlpha(accent, 0.28f));
        g.outline(ex - 3, ey, 6, 6, accent);
        g.fill(ex - 1, ey + 6, ex + 1, ey + 9, getAccentBright());
    }

    public static void drawScanlines(GuiGraphicsExtractor g, int width, int height, float opacity) {
        if (opacity <= 0.005f) return;
        int color = withAlpha(0xFF001408, opacity);
        for (int y = 0; y < height; y += 3) {
            g.fill(0, y, width, y + 1, color);
        }
    }
}
