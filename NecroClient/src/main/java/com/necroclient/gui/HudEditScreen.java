package com.necroclient.gui;

import com.necroclient.api.NecroAddonRegistry;
import com.necroclient.module.ModuleManager;
import com.necroclient.theme.NecroTheme;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;

/**
 * Interactive drag-and-drop HUD Layout Editor for NecroClient UI elements and installed addons.
 * Accessible from the ESC bottom dock ("HUD LAYOUT") or via /necro hud.
 */
public class HudEditScreen extends Screen {
    private record HudBox(String key, String label, int defX, int defY, int w, int h) {}

    private String draggingKey = null;
    private int dragOffX = 0;
    private int dragOffY = 0;

    public HudEditScreen() {
        super(Component.literal("NecroClient HUD Editor"));
    }

    private List<HudBox> getBoxes() {
        List<HudBox> boxes = new ArrayList<>();
        boxes.add(new HudBox("keystrokes", "KEYSTROKES", 26, 12, 60, 72));
        boxes.add(new HudBox("targethud", "TARGET HUD", this.width / 2 + 18, this.height / 2 + 18, 166, 36));
        boxes.add(new HudBox("majorhud", "MAJOR ENEMY HUD", (this.width - 224) / 2, 26, 224, 34));
        boxes.add(new HudBox("modulelist", "MODULE LIST", this.width - 110, 8, 96, 84));
        for (NecroAddonRegistry.HudBoxSpec spec : NecroAddonRegistry.getInstance().getHudBoxes()) {
            boxes.add(new HudBox(spec.key(), spec.label(), spec.defX(), spec.defY(), spec.width().getAsInt(), spec.height().getAsInt()));
        }
        return boxes;
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
        g.fill(0, 0, this.width, this.height, 0x88020503);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
        ModuleManager mm = ModuleManager.getInstance();
        int accent = NecroTheme.getAccent();
        int bright = NecroTheme.getAccentBright();

        // Top instruction banner
        String title = "DRAG HUD ELEMENTS TO MOVE  |  ESC TO SAVE";
        int bw = this.font.width(title) + 20;
        int bx = (this.width - bw) / 2;
        NecroTheme.drawGlowBox(g, bx, 6, bw, 18, NecroTheme.DEEP_BLACK, accent, true);
        g.centeredText(this.font, title, this.width / 2, 11, bright);

        for (HudBox box : getBoxes()) {
            int[] pos = mm.getHudPos(box.key(), box.defX(), box.defY());
            int x = Math.max(2, Math.min(this.width - box.w() - 2, pos[0]));
            int y = Math.max(2, Math.min(this.height - box.h() - 2, pos[1]));
            pos[0] = x;
            pos[1] = y;

            boolean hov = mouseX >= x && mouseX <= x + box.w() && mouseY >= y && mouseY <= y + box.h();
            boolean dragging = box.key().equals(draggingKey);

            int fill = dragging ? NecroTheme.withAlpha(accent, 0.35f) : (hov ? NecroTheme.withAlpha(accent, 0.22f) : 0xAA08100B);
            int border = (dragging || hov) ? bright : accent;
            g.fill(x, y, x + box.w(), y + box.h(), fill);
            g.outline(x, y, box.w(), box.h(), border);
            NecroTheme.drawCornerBrackets(g, x - 1, y - 1, box.w() + 2, box.h() + 2, 4, bright);
            g.centeredText(this.font, box.label(), x + box.w() / 2, y + box.h() / 2 - 4, dragging ? bright : NecroTheme.TEXT_WHITE);
        }

        // Bottom buttons: RESET & DONE
        int btnW = 90;
        int btnH = 20;
        int rx = this.width / 2 - btnW - 6;
        int dx = this.width / 2 + 6;
        int by = this.height - 30;
        drawBtn(g, "RESET LAYOUT", rx, by, btnW, btnH, mouseX, mouseY, accent, bright);
        drawBtn(g, "DONE", dx, by, btnW, btnH, mouseX, mouseY, accent, bright);

        super.extractRenderState(g, mouseX, mouseY, partialTick);
    }

    private void drawBtn(GuiGraphicsExtractor g, String label, int x, int y, int w, int h, int mx, int my, int accent, int bright) {
        boolean hov = mx >= x && mx <= x + w && my >= y && my <= y + h;
        NecroTheme.drawGlowBox(g, x, y, w, h, hov ? NecroTheme.withAlpha(accent, 0.28f) : NecroTheme.DEEP_BLACK, hov ? bright : accent, hov);
        g.centeredText(this.font, label, x + w / 2, y + 6, hov ? bright : NecroTheme.TEXT_WHITE);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean isFocused) {
        if (event.button() != 0) return super.mouseClicked(event, isFocused);
        double mx = event.x();
        double my = event.y();

        int btnW = 90;
        int btnH = 20;
        int rx = this.width / 2 - btnW - 6;
        int dx = this.width / 2 + 6;
        int by = this.height - 30;
        if (mx >= rx && mx <= rx + btnW && my >= by && my <= by + btnH) {
            ModuleManager.getInstance().resetHudPositions();
            return true;
        }
        if (mx >= dx && mx <= dx + btnW && my >= by && my <= by + btnH) {
            ModuleManager.getInstance().save();
            this.onClose();
            return true;
        }

        ModuleManager mm = ModuleManager.getInstance();
        for (HudBox box : getBoxes()) {
            int[] pos = mm.getHudPos(box.key(), box.defX(), box.defY());
            if (mx >= pos[0] && mx <= pos[0] + box.w() && my >= pos[1] && my <= pos[1] + box.h()) {
                draggingKey = box.key();
                dragOffX = (int) mx - pos[0];
                dragOffY = (int) my - pos[1];
                return true;
            }
        }
        return super.mouseClicked(event, isFocused);
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double deltaX, double deltaY) {
        if (draggingKey != null && event.button() == 0) {
            int nx = (int) event.x() - dragOffX;
            int ny = (int) event.y() - dragOffY;
            ModuleManager.getInstance().setHudPos(draggingKey, nx, ny);
            return true;
        }
        return super.mouseDragged(event, deltaX, deltaY);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        if (draggingKey != null) {
            ModuleManager.getInstance().save();
            draggingKey = null;
            return true;
        }
        return super.mouseReleased(event);
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (event.key() == GLFW.GLFW_KEY_ESCAPE) {
            ModuleManager.getInstance().save();
            this.onClose();
            return true;
        }
        return super.keyPressed(event);
    }
}
