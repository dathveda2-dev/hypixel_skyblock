package com.necroclient.gui;

import com.necroclient.module.Module;
import com.necroclient.module.ModuleCategory;
import com.necroclient.module.ModuleManager;
import com.necroclient.module.setting.BoolSetting;
import com.necroclient.module.setting.ModeSetting;
import com.necroclient.module.setting.Setting;
import com.necroclient.module.setting.SliderSetting;
import com.necroclient.theme.NecroTheme;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.options.OptionsScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

import java.util.*;

/**
 * Hacker-client ClickGUI that replaces the ESC pause menu.
 * Features draggable category panels, inline module settings, hanging holo chains,
 * deep-black & neon-green styling, and a bottom system dock.
 */
public class NecroClickGuiScreen extends Screen {
    private static final Map<ModuleCategory, int[]> PANEL_POSITIONS = new EnumMap<>(ModuleCategory.class);
    private static final Map<ModuleCategory, Double> PANEL_SCROLLS = new EnumMap<>(ModuleCategory.class);
    private static final int PANEL_W = 108;
    private static final int HEADER_H = 18;
    private static final int BOTTOM_CLEARANCE = 58;

    private final boolean pauseGameInSp;
    private ModuleCategory draggingCategory = null;
    private int dragOffsetX = 0;
    private int dragOffsetY = 0;

    private SliderSetting draggingSlider = null;
    private int sliderTrackX = 0;
    private int sliderTrackW = 0;

    private String hoveredDescription = null;

    public NecroClickGuiScreen(boolean pauseGameInSp) {
        super(Component.literal("NecroClient Module Matrix"));
        this.pauseGameInSp = pauseGameInSp;
    }

    @Override
    public boolean isPauseScreen() {
        return pauseGameInSp && ModuleManager.getInstance().menuPauseSp.getValue();
    }

    @Override
    protected void init() {
        super.init();
        if (PANEL_POSITIONS.isEmpty()) {
            resetPanelLayout();
        }
    }

    private void resetPanelLayout() {
        ModuleCategory[] cats = ModuleCategory.values();
        int panelW = 108;
        int gap = 6;
        int totalW = cats.length * panelW + (cats.length - 1) * gap;
        int startX = Math.max(8, (this.width - totalW) / 2);
        int startY = 34;
        for (int i = 0; i < cats.length; i++) {
            PANEL_POSITIONS.put(cats[i], new int[]{startX + i * (panelW + gap), startY});
        }
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
        // Deep black cyber backdrop
        g.fill(0, 0, this.width, this.height, 0xCC020403);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
        ModuleManager mm = ModuleManager.getInstance();
        int accent = NecroTheme.getAccent();
        int bright = NecroTheme.getAccentBright();
        int dim = NecroTheme.getAccentDim();

        // 1. Subtle grid backdrop
        if (mm.menuGridBackdrop.getValue()) {
            int gridColor = NecroTheme.withAlpha(dim, 0.25f);
            int step = 24;
            int offset = (int) ((System.currentTimeMillis() / 60L) % step);
            for (int x = 0; x < this.width; x += step) {
                g.fill(x, 0, x + 1, this.height, gridColor);
            }
            for (int y = offset; y < this.height; y += step) {
                g.fill(0, y, this.width, y + 1, gridColor);
            }
        }

        // 2. Hanging holographic chains across top edge
        if (mm.menuHoloChains.getValue()) {
            int[] chainXs = {22, 62, this.width / 2 - 140, this.width / 2 + 140, this.width - 62, this.width - 22};
            for (int i = 0; i < chainXs.length; i++) {
                if (chainXs[i] > 8 && chainXs[i] < this.width - 8) {
                    NecroTheme.drawHangingChain(g, chainXs[i], 0, 5 + (i % 2) * 2, 9, i * 1.1f, accent, NecroTheme.DEEP_BLACK);
                }
            }
        }

        // 3. Top Header Banner
        int headerW = Math.min(420, this.width - 40);
        int headerX = (this.width - headerW) / 2;
        NecroTheme.drawGlowBox(g, headerX, 6, headerW, 20, NecroTheme.DEEP_BLACK, accent, true);
        NecroTheme.drawCornerBrackets(g, headerX - 2, 4, headerW + 4, 24, 5, bright);
        String headerTitle = "NECROCLIENT  //  VULKAN + OPENGL";
        g.centeredText(this.font, headerTitle, this.width / 2, 12, bright);

        // 4. Category Panels
        hoveredDescription = null;
        int panelW = 108;
        for (ModuleCategory cat : ModuleCategory.values()) {
            int[] pos = PANEL_POSITIONS.computeIfAbsent(cat, c -> new int[]{20, 36});
            int px = Math.max(4, Math.min(this.width - panelW - 4, pos[0]));
            int py = Math.max(28, Math.min(this.height - 60, pos[1]));
            pos[0] = px;
            pos[1] = py;

            renderCategoryPanel(g, cat, px, py, panelW, mouseX, mouseY, accent, bright, dim);
        }

        // 5. Tooltip bar if hovering a module
        if (hoveredDescription != null) {
            int tw = this.font.width(hoveredDescription) + 12;
            int tx = (this.width - tw) / 2;
            int ty = this.height - 52;
            NecroTheme.drawGlowBox(g, tx, ty, tw, 14, NecroTheme.DEEP_BLACK, dim, false);
            g.centeredText(this.font, hoveredDescription, this.width / 2, ty + 3, NecroTheme.TEXT_WHITE);
        }

        // 6. Bottom System Dock (Resume, Options, Vanilla ESC, Disconnect)
        renderBottomDock(g, mouseX, mouseY, accent, bright);

        super.extractRenderState(g, mouseX, mouseY, partialTick);
    }

    private int computeContentHeight(List<Module> mods) {
        int bodyH = 4;
        for (Module m : mods) {
            bodyH += 16;
            if (m.isExpanded()) {
                bodyH += m.getSettings().size() * 16 + 2;
            }
        }
        return bodyH;
    }

    private int computeVisibleBodyHeight(int py, int contentH) {
        int maxBodyH = Math.max(48, (this.height - BOTTOM_CLEARANCE) - (py + HEADER_H));
        return Math.min(contentH, maxBodyH);
    }

    private double getClampedScroll(ModuleCategory cat, int contentH, int visibleBodyH) {
        double maxScroll = Math.max(0.0, contentH - visibleBodyH);
        double cur = PANEL_SCROLLS.getOrDefault(cat, 0.0);
        double clamped = Math.max(0.0, Math.min(maxScroll, cur));
        PANEL_SCROLLS.put(cat, clamped);
        return clamped;
    }

    private void renderCategoryPanel(
        GuiGraphicsExtractor g, ModuleCategory cat,
        int px, int py, int panelW, int mouseX, int mouseY,
        int accent, int bright, int dim
    ) {
        List<Module> mods = ModuleManager.getInstance().getByCategory(cat);
        int contentH = computeContentHeight(mods);
        int visibleBodyH = computeVisibleBodyHeight(py, contentH);
        double scroll = getClampedScroll(cat, contentH, visibleBodyH);
        boolean scrollable = contentH > visibleBodyH;
        int contentW = scrollable ? panelW - 4 : panelW;

        // Panel frame (clamped so it never overflows off-screen)
        NecroTheme.drawGlowBox(g, px, py, panelW, HEADER_H + visibleBodyH, NecroTheme.getPanelBg(), NecroTheme.withAlpha(accent, 0.85f), true);
        // Header bar
        g.fill(px + 1, py + 1, px + panelW - 1, py + HEADER_H, NecroTheme.HEADER_BLACK);
        g.fill(px + 1, py + HEADER_H - 1, px + panelW - 1, py + HEADER_H, accent);
        g.text(this.font, cat.getTitle(), px + 6, py + 5, bright, false);
        String countStr = String.valueOf(mods.size());
        g.text(this.font, countStr, px + panelW - 6 - this.font.width(countStr), py + 5, NecroTheme.TEXT_MUTED, false);

        int bodyTop = py + HEADER_H;
        int bodyBottom = bodyTop + visibleBodyH;
        boolean mouseInBody = mouseX >= px + 1 && mouseX <= px + panelW - 1 && mouseY >= bodyTop && mouseY <= bodyBottom;

        g.enableScissor(px + 1, bodyTop, px + panelW - 1, bodyBottom);

        int cy = bodyTop + 2 - (int) Math.round(scroll);
        for (Module m : mods) {
            if (cy + 15 >= bodyTop && cy <= bodyBottom) {
                boolean hovered = mouseInBody && mouseX >= px + 2 && mouseX <= px + contentW - 2 && mouseY >= cy && mouseY < cy + 15;
                if (hovered) {
                    hoveredDescription = m.getDescription() + "  [L-Click: Toggle | R-Click: Config" + (scrollable ? " | Scroll]" : "]");
                }

                int rowBg = m.isEnabled()
                    ? (hovered ? NecroTheme.withAlpha(accent, 0.28f) : NecroTheme.withAlpha(accent, 0.16f))
                    : (hovered ? 0x66121C15 : 0x00000000);
                if (rowBg != 0) {
                    g.fill(px + 2, cy, px + contentW - 2, cy + 15, rowBg);
                }
                if (m.isEnabled()) {
                    g.fill(px + 2, cy, px + 4, cy + 15, bright);
                }

                int nameColor = m.isEnabled() ? bright : NecroTheme.TEXT_WHITE;
                g.text(this.font, m.getName(), px + 7, cy + 4, nameColor, false);

                if (!m.getSettings().isEmpty()) {
                    String arrow = m.isExpanded() ? "v" : ">";
                    g.text(this.font, arrow, px + contentW - 10, cy + 4, m.isEnabled() ? accent : NecroTheme.TEXT_MUTED, false);
                }
            }
            cy += 16;

            if (m.isExpanded()) {
                for (Setting<?> s : m.getSettings()) {
                    if (cy + 15 >= bodyTop && cy <= bodyBottom) {
                        if (mouseInBody && mouseX >= px + 4 && mouseX <= px + contentW - 4 && mouseY >= cy && mouseY < cy + 15) {
                            hoveredDescription = s.getDescription();
                        }
                        renderSettingRow(g, s, px + 4, cy, contentW - 8, mouseX, mouseY, accent, bright, dim);
                    }
                    cy += 16;
                }
                cy += 2;
            }
        }

        // Scrollbar indicator when panel content exceeds available height
        if (scrollable) {
            int trackX = px + panelW - 4;
            int trackTop = bodyTop + 2;
            int trackH = Math.max(8, visibleBodyH - 4);
            g.fill(trackX, trackTop, trackX + 2, trackTop + trackH, 0x55102418);

            double maxScroll = Math.max(1.0, contentH - visibleBodyH);
            int thumbH = Math.max(14, (int) Math.round(trackH * ((double) visibleBodyH / contentH)));
            int thumbY = trackTop + (int) Math.round((trackH - thumbH) * (scroll / maxScroll));
            g.fill(trackX, thumbY, trackX + 2, thumbY + thumbH, bright);
        }

        g.disableScissor();
    }

    private void renderSettingRow(
        GuiGraphicsExtractor g, Setting<?> s,
        int x, int y, int w, int mouseX, int mouseY,
        int accent, int bright, int dim
    ) {
        g.fill(x, y, x + w, y + 15, 0xAA040805);
        g.fill(x, y, x + 1, y + 15, dim);

        if (s instanceof BoolSetting bs) {
            g.text(this.font, s.getName(), x + 4, y + 4, NecroTheme.TEXT_MUTED, false);
            boolean val = bs.getValue();
            int bx = x + w - 12;
            int by = y + 3;
            g.outline(bx, by, 9, 9, val ? bright : dim);
            if (val) {
                g.fill(bx + 2, by + 2, bx + 7, by + 7, accent);
            }
        } else if (s instanceof SliderSetting ss) {
            double norm = ss.getNormalized();
            int fillW = (int) Math.round(norm * (w - 2));
            if (fillW > 0) {
                g.fill(x + 1, y + 1, x + 1 + fillW, y + 14, NecroTheme.withAlpha(accent, 0.25f));
                g.fill(x + 1, y + 13, x + 1 + fillW, y + 14, bright);
            }
            String valStr = ss.getStep() >= 1.0
                ? String.valueOf(ss.getInt())
                : String.format(Locale.ROOT, "%.2f", ss.getValue());
            g.text(this.font, s.getName(), x + 4, y + 4, NecroTheme.TEXT_WHITE, false);
            g.text(this.font, valStr, x + w - 3 - this.font.width(valStr), y + 4, bright, false);
        } else if (s instanceof ModeSetting ms) {
            g.text(this.font, s.getName(), x + 4, y + 4, NecroTheme.TEXT_MUTED, false);
            String val = ms.getValue();
            g.text(this.font, val, x + w - 3 - this.font.width(val), y + 4, bright, false);
        }
    }

    private record DockButton(String label, int x, int y, int w, int h, Runnable action) {}

    private List<DockButton> buildDockButtons() {
        String[] labels = {"RESUME", "HUD LAYOUT", "OPTIONS", "VANILLA ESC", "DISCONNECT"};
        int btnW = 78;
        int btnH = 20;
        int gap = 6;
        int totalW = labels.length * btnW + (labels.length - 1) * gap;
        int startX = (this.width - totalW) / 2;
        int y = this.height - 30;

        Minecraft mc = this.minecraft;
        List<DockButton> buttons = new ArrayList<>();
        buttons.add(new DockButton(labels[0], startX, y, btnW, btnH, this::onClose));
        buttons.add(new DockButton(labels[1], startX + (btnW + gap), y, btnW, btnH, () -> {
            if (mc != null) mc.gui.setScreen(new HudEditScreen());
        }));
        buttons.add(new DockButton(labels[2], startX + (btnW + gap) * 2, y, btnW, btnH, () -> {
            if (mc != null) mc.gui.setScreen(new OptionsScreen(this, mc.options, false));
        }));
        buttons.add(new DockButton(labels[3], startX + (btnW + gap) * 3, y, btnW, btnH, () -> {
            if (mc != null) mc.gui.setScreen(new PauseScreen(true));
        }));
        buttons.add(new DockButton(labels[4], startX + (btnW + gap) * 4, y, btnW, btnH, () -> {
            if (mc != null) {
                if (mc.isLocalServer()) {
                    mc.disconnectWithSavingScreen();
                } else {
                    mc.disconnectFromWorld(Component.translatable("menu.disconnected"));
                }
            }
        }));
        return buttons;
    }

    private void renderBottomDock(GuiGraphicsExtractor g, int mouseX, int mouseY, int accent, int bright) {
        for (DockButton b : buildDockButtons()) {
            boolean hov = mouseX >= b.x && mouseX <= b.x + b.w && mouseY >= b.y && mouseY <= b.y + b.h;
            int bg = hov ? NecroTheme.withAlpha(accent, 0.25f) : NecroTheme.DEEP_BLACK;
            int border = hov ? bright : NecroTheme.withAlpha(accent, 0.75f);
            NecroTheme.drawGlowBox(g, b.x, b.y, b.w, b.h, bg, border, hov);
            g.centeredText(this.font, b.label, b.x + b.w / 2, b.y + 6, hov ? bright : NecroTheme.TEXT_WHITE);
        }
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean isFocused) {
        double mx = event.x();
        double my = event.y();
        int btn = event.button();

        // Check bottom dock
        if (btn == 0) {
            for (DockButton b : buildDockButtons()) {
                if (mx >= b.x && mx <= b.x + b.w && my >= b.y && my <= b.y + b.h) {
                    b.action.run();
                    return true;
                }
            }
        }

        // Check category panels
        ModuleCategory[] cats = ModuleCategory.values();
        for (int i = cats.length - 1; i >= 0; i--) {
            ModuleCategory cat = cats[i];
            int[] pos = PANEL_POSITIONS.get(cat);
            if (pos == null) continue;
            int px = pos[0];
            int py = pos[1];

            // Header drag
            if (btn == 0 && mx >= px && mx <= px + PANEL_W && my >= py && my <= py + HEADER_H) {
                draggingCategory = cat;
                dragOffsetX = (int) mx - px;
                dragOffsetY = (int) my - py;
                return true;
            }

            List<Module> mods = ModuleManager.getInstance().getByCategory(cat);
            int contentH = computeContentHeight(mods);
            int visibleBodyH = computeVisibleBodyHeight(py, contentH);
            double scroll = getClampedScroll(cat, contentH, visibleBodyH);
            boolean scrollable = contentH > visibleBodyH;
            int contentW = scrollable ? PANEL_W - 4 : PANEL_W;

            int bodyTop = py + HEADER_H;
            int bodyBottom = bodyTop + visibleBodyH;
            if (mx < px || mx > px + PANEL_W || my < bodyTop || my > bodyBottom) {
                continue;
            }

            int cy = bodyTop + 2 - (int) Math.round(scroll);
            for (Module m : mods) {
                if (mx >= px + 2 && mx <= px + contentW - 2 && my >= cy && my < cy + 15) {
                    if (btn == 0) {
                        m.toggle();
                        ModuleManager.getInstance().save();
                    } else if (btn == 1) {
                        m.toggleExpanded();
                    }
                    return true;
                }
                cy += 16;

                if (m.isExpanded()) {
                    for (Setting<?> s : m.getSettings()) {
                        int sx = px + 4;
                        int sw = contentW - 8;
                        if (mx >= sx && mx <= sx + sw && my >= cy && my < cy + 15) {
                            if (s instanceof BoolSetting bs && btn == 0) {
                                bs.toggle();
                                ModuleManager.getInstance().save();
                            } else if (s instanceof ModeSetting ms) {
                                ms.cycle(btn == 1 ? -1 : 1);
                                ModuleManager.getInstance().save();
                            } else if (s instanceof SliderSetting ss && btn == 0) {
                                draggingSlider = ss;
                                sliderTrackX = sx + 1;
                                sliderTrackW = sw - 2;
                                ss.setFromNormalized((mx - sliderTrackX) / sliderTrackW);
                                ModuleManager.getInstance().save();
                            }
                            return true;
                        }
                        cy += 16;
                    }
                    cy += 2;
                }
            }
        }

        return super.mouseClicked(event, isFocused);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        ModuleCategory[] cats = ModuleCategory.values();
        for (int i = cats.length - 1; i >= 0; i--) {
            ModuleCategory cat = cats[i];
            int[] pos = PANEL_POSITIONS.get(cat);
            if (pos == null) continue;
            int px = pos[0];
            int py = pos[1];

            List<Module> mods = ModuleManager.getInstance().getByCategory(cat);
            int contentH = computeContentHeight(mods);
            int visibleBodyH = computeVisibleBodyHeight(py, contentH);
            if (mouseX >= px && mouseX <= px + PANEL_W && mouseY >= py && mouseY <= py + HEADER_H + visibleBodyH) {
                double maxScroll = Math.max(0.0, contentH - visibleBodyH);
                if (maxScroll > 0.0) {
                    double cur = PANEL_SCROLLS.getOrDefault(cat, 0.0);
                    double next = Math.max(0.0, Math.min(maxScroll, cur - scrollY * 18.0));
                    PANEL_SCROLLS.put(cat, next);
                    return true;
                }
            }
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double deltaX, double deltaY) {
        if (draggingCategory != null && event.button() == 0) {
            int[] pos = PANEL_POSITIONS.get(draggingCategory);
            if (pos != null) {
                pos[0] = (int) event.x() - dragOffsetX;
                pos[1] = (int) event.y() - dragOffsetY;
            }
            return true;
        }
        if (draggingSlider != null && event.button() == 0 && sliderTrackW > 0) {
            draggingSlider.setFromNormalized((event.x() - sliderTrackX) / sliderTrackW);
            return true;
        }
        return super.mouseDragged(event, deltaX, deltaY);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        if (draggingSlider != null) {
            ModuleManager.getInstance().save();
            draggingSlider = null;
        }
        draggingCategory = null;
        return super.mouseReleased(event);
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (event.key() == GLFW.GLFW_KEY_ESCAPE || event.key() == GLFW.GLFW_KEY_RIGHT_SHIFT) {
            this.onClose();
            return true;
        }
        return super.keyPressed(event);
    }
}
