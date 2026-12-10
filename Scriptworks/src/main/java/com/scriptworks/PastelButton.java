package com.scriptworks;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.input.InputWithModifiers;
import net.minecraft.network.chat.Component;

import java.util.function.Consumer;

public class PastelButton extends AbstractButton {
    private final Consumer<PastelButton> onPress;
    private int accentColor;
    private int customBg = 0;
    private boolean isSelected = false;

    public PastelButton(int x, int y, int width, int height, Component message, int accentColor, Consumer<PastelButton> onPress) {
        super(x, y, width, height, message);
        this.accentColor = accentColor;
        this.onPress = onPress;
    }

    public static PastelButton mint(int x, int y, int w, int h, String label, Consumer<PastelButton> onPress) {
        return new PastelButton(x, y, w, h, Component.literal(label), CatppuccinTheme.MINT, onPress);
    }

    public static PastelButton sakura(int x, int y, int w, int h, String label, Consumer<PastelButton> onPress) {
        return new PastelButton(x, y, w, h, Component.literal(label), CatppuccinTheme.SAKURA, onPress);
    }

    public static PastelButton lavender(int x, int y, int w, int h, String label, Consumer<PastelButton> onPress) {
        return new PastelButton(x, y, w, h, Component.literal(label), CatppuccinTheme.LAVENDER, onPress);
    }

    public static PastelButton peach(int x, int y, int w, int h, String label, Consumer<PastelButton> onPress) {
        return new PastelButton(x, y, w, h, Component.literal(label), CatppuccinTheme.PEACH, onPress);
    }

    public static PastelButton rose(int x, int y, int w, int h, String label, Consumer<PastelButton> onPress) {
        return new PastelButton(x, y, w, h, Component.literal(label), CatppuccinTheme.ROSE, onPress);
    }

    public static PastelButton sage(int x, int y, int w, int h, String label, Consumer<PastelButton> onPress) {
        return new PastelButton(x, y, w, h, Component.literal(label), CatppuccinTheme.SAGE, onPress);
    }

    public static PastelButton butter(int x, int y, int w, int h, String label, Consumer<PastelButton> onPress) {
        return new PastelButton(x, y, w, h, Component.literal(label), CatppuccinTheme.BUTTER, onPress);
    }

    public static PastelButton sky(int x, int y, int w, int h, String label, Consumer<PastelButton> onPress) {
        return new PastelButton(x, y, w, h, Component.literal(label), CatppuccinTheme.SKY, onPress);
    }

    public static PastelButton generic(int x, int y, int w, int h, String label, Consumer<PastelButton> onPress) {
        return new PastelButton(x, y, w, h, Component.literal(label), CatppuccinTheme.SURFACE_2, onPress);
    }

    public static PastelButton selectedScript(int x, int y, int w, int h, String label, Consumer<PastelButton> onPress) {
        PastelButton btn = new PastelButton(x, y, w, h, Component.literal(label), 0xFFFFFFFF, onPress);
        btn.customBg = 0xFF90D0F6; // Luminous Baby Blue active card
        btn.isSelected = true;
        return btn;
    }

    public static PastelButton unselectedScript(int x, int y, int w, int h, String label, Consumer<PastelButton> onPress) {
        PastelButton btn = new PastelButton(x, y, w, h, Component.literal(label), 0xFF4D577B, onPress);
        btn.customBg = 0xFF353C58; // Clean soft dark slate card
        btn.isSelected = false;
        return btn;
    }

    public void setAccentColor(int color) {
        this.accentColor = color;
    }

    public void setCustomBg(int customBg) {
        this.customBg = customBg;
    }

    @Override
    public void onPress(InputWithModifiers input) {
        if (this.onPress != null) {
            this.onPress.accept(this);
        }
    }

    @Override
    public void updateWidgetNarration(net.minecraft.client.gui.narration.NarrationElementOutput narrationElementOutput) {
        this.defaultButtonNarrationText(narrationElementOutput);
    }

    @Override
    protected void extractContents(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        int x = this.getX();
        int y = this.getY();
        int w = this.getWidth();
        int h = this.getHeight();
        boolean hovered = this.isHovered();

        // Background fill
        int bg;
        if (!this.active) {
            bg = 0xFF282C3D;
        } else if (hovered) {
            bg = isSelected ? 0xFF76BAEB : (customBg != 0 ? customBg + 0x00151820 : CatppuccinTheme.SURFACE_1);
        } else if (customBg != 0) {
            bg = customBg;
        } else {
            bg = CatppuccinTheme.SURFACE_0;
        }
        graphics.fill(x + 1, y + 1, x + w - 1, y + h - 1, bg);

        // Glowing pastel border
        int border;
        if (!this.active) {
            border = 0xFF4D5374;
        } else if (hovered) {
            border = 0xFFFFFFFF; // Pure white glow on hover
        } else if (isSelected) {
            border = 0xFFFFFFFF;
        } else {
            border = this.accentColor;
        }

        // Horizontal borders
        graphics.fill(x + 2, y, x + w - 2, y + 1, border);
        graphics.fill(x + 2, y + h - 1, x + w - 2, y + h, border);
        // Vertical borders
        graphics.fill(x, y + 2, x + 1, y + h - 2, border);
        graphics.fill(x + w - 1, y + 2, x + w, y + h - 2, border);
        // Corner dots
        graphics.fill(x + 1, y + 1, x + 2, y + 2, border);
        graphics.fill(x + w - 2, y + 1, x + w - 1, y + 2, border);
        graphics.fill(x + 1, y + h - 2, x + 2, y + h - 1, border);
        graphics.fill(x + w - 2, y + h - 2, x + w - 1, y + h - 1, border);

        // Highlight strip on left edge for selected script
        if (isSelected) {
            graphics.fill(x + 1, y + 2, x + 4, y + h - 2, CatppuccinTheme.SAKURA);
        }

        // Crystal-sharp typography with maximum contrast
        Minecraft client = Minecraft.getInstance();
        Font font = client.font;
        int textColor;
        boolean shadow;

        if (!this.active) {
            textColor = 0xFF858DAF;
            shadow = false;
        } else if (isSelected) {
            textColor = 0xFF0B1728; // Deep midnight navy ink for crisp 12:1 readability on Baby Blue!
            shadow = false;
        } else {
            textColor = 0xFFFFFFFF; // Crisp white for dark slate and pastel cards
            shadow = true;
        }

        int textW = font.width(this.getMessage());
        int textX = x + (w - textW) / 2;
        int textY = y + (h - 8) / 2;
        graphics.text(font, this.getMessage(), textX, textY, textColor, shadow);
    }
}
