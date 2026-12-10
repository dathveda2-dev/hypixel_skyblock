package com.scriptworks;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.MultiLineEditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

import java.util.*;

public class ScriptworksExecutorScreen extends Screen {
    public enum ViewMode {
        EXECUTOR,
        SETTINGS,
        DOCS
    }

    private ViewMode viewMode = ViewMode.EXECUTOR;
    private String selectedScriptName = "Garden_Farming";
    private MultiLineEditBox codeEditor;
    private EditBox scriptNameBox;
    private EditBox speedInputBox;
    private int scriptListPage = 0;

    // Docs pagination
    private int docsPage = 0;
    private static final int TOTAL_DOCS_PAGES = 5;

    // HUD Positioning
    private boolean isPositioningHud = false;

    public ScriptworksExecutorScreen() {
        super(Component.literal("✿ Scriptworks Executor 🌿"));
        this.selectedScriptName = HudConfig.getInstance().getActiveScript();
    }

    @Override
    protected void init() {
        super.init();
        ScriptManager.getInstance().reload();
        rebuildUI();
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
        int sidebarW = 142;
        int sidebarX = 8;
        int topY = 28;
        if (mouseX >= sidebarX && mouseX <= sidebarX + sidebarW + 10 && mouseY >= topY && mouseY <= this.height - 40) {
            List<String> scriptNames = ScriptManager.getInstance().getScriptNames();
            int maxVisibleScripts = Math.max(1, (this.height - topY - 90) / 20);
            int totalPages = Math.max(1, (int) Math.ceil((double) scriptNames.size() / maxVisibleScripts));
            if (verticalAmount < 0 && scriptListPage < totalPages - 1) {
                scriptListPage++;
                rebuildUI();
                return true;
            } else if (verticalAmount > 0 && scriptListPage > 0) {
                scriptListPage--;
                rebuildUI();
                return true;
            }
        }
        return super.mouseScrolled(mouseX, mouseY, horizontalAmount, verticalAmount);
    }

    private void rebuildUI() {
        this.clearWidgets();

        if (isPositioningHud) {
            this.addRenderableWidget(PastelButton.mint(this.width / 2 - 80, this.height - 30, 160, 20, "✔ Done Placing HUD", b -> {
                isPositioningHud = false;
                rebuildUI();
            }));
            return;
        }

        if (viewMode == ViewMode.SETTINGS) {
            buildSettingsUI();
            return;
        }

        if (viewMode == ViewMode.DOCS) {
            buildDocsUI();
            return;
        }

        buildExecutorUI();
    }

    private void buildExecutorUI() {
        int sidebarW = 142;
        int sidebarX = 8;
        int topY = 28;
        int editorX = sidebarX + sidebarW + 8;
        int contentW = this.width - editorX - 10;
        // Leave room for: top title (28px), file name box (20px), editor, pills (16px), status bar (14px), buttons (20px)
        int contentH = Math.max(60, this.height - topY - 82);

        // Sidebar: Saved Scripts
        List<String> scriptNames = ScriptManager.getInstance().getScriptNames();
        if (!scriptNames.contains(selectedScriptName) && !scriptNames.isEmpty()) {
            selectedScriptName = scriptNames.get(0);
        }

        int scriptListY = topY + 16;
        int maxVisibleScripts = Math.max(1, (this.height - topY - 90) / 20);
        int totalPages = Math.max(1, (int) Math.ceil((double) scriptNames.size() / maxVisibleScripts));
        if (scriptListPage >= totalPages) scriptListPage = totalPages - 1;
        if (scriptListPage < 0) scriptListPage = 0;
        int startIdx = scriptListPage * maxVisibleScripts;

        for (int i = 0; i < maxVisibleScripts && (startIdx + i) < scriptNames.size(); i++) {
            String name = scriptNames.get(startIdx + i);
            boolean isSel = name.equals(selectedScriptName);
            String displayName = name.length() > 16 ? name.substring(0, 14) + ".." : name;
            String label = (isSel ? "🌸 " : "📄 ") + displayName;
            PastelButton btn = isSel 
                ? PastelButton.selectedScript(sidebarX, scriptListY + i * 20, sidebarW, 19, label, b -> {})
                : PastelButton.unselectedScript(sidebarX, scriptListY + i * 20, sidebarW, 19, label, b -> {
                    saveCurrentBuffer();
                    selectedScriptName = name;
                    HudConfig.getInstance().setActiveScript(name);
                    rebuildUI();
                });
            this.addRenderableWidget(btn);
        }

        // Sidebar script list pagination if scripts exceed page
        if (totalPages > 1) {
            this.addRenderableWidget(PastelButton.lavender(sidebarX + sidebarW - 32, topY - 1, 14, 13, "◀", b -> {
                if (scriptListPage > 0) {
                    scriptListPage--;
                    rebuildUI();
                }
            }));
            this.addRenderableWidget(PastelButton.lavender(sidebarX + sidebarW - 16, topY - 1, 14, 13, "▶", b -> {
                if (scriptListPage < totalPages - 1) {
                    scriptListPage++;
                    rebuildUI();
                }
            }));
        }

        // Sidebar bottom buttons
        int sbBottomY = this.height - 48;
        this.addRenderableWidget(PastelButton.mint(sidebarX, sbBottomY, (sidebarW - 4) / 2, 18, "+ New", b -> {
            saveCurrentBuffer();
            String newName = "Script_" + (ScriptManager.getInstance().getScriptNames().size() + 1);
            ScriptManager.getInstance().saveScript(newName, "# 🌸 Scriptworks Routine\n");
            selectedScriptName = newName;
            HudConfig.getInstance().setActiveScript(newName);
            rebuildUI();
        }));

        this.addRenderableWidget(PastelButton.rose(sidebarX + (sidebarW - 4) / 2 + 4, sbBottomY, (sidebarW - 4) / 2, 18, "🗑 Del", b -> {
            if (ScriptManager.getInstance().getScriptNames().size() > 1) {
                ScriptManager.getInstance().deleteScript(selectedScriptName);
                List<String> rem = ScriptManager.getInstance().getScriptNames();
                selectedScriptName = rem.isEmpty() ? "Default" : rem.get(0);
                HudConfig.getInstance().setActiveScript(selectedScriptName);
                rebuildUI();
            }
        }));

        this.addRenderableWidget(PastelButton.peach(sidebarX, sbBottomY + 22, (sidebarW - 4) / 2, 18, "⚙ Opts", b -> {
            saveCurrentBuffer();
            viewMode = ViewMode.SETTINGS;
            rebuildUI();
        }));

        this.addRenderableWidget(PastelButton.sky(sidebarX + (sidebarW - 4) / 2 + 4, sbBottomY + 22, (sidebarW - 4) / 2, 18, "? Docs", b -> {
            saveCurrentBuffer();
            viewMode = ViewMode.DOCS;
            rebuildUI();
        }));

        // Script Name input box
        int nameBoxW = Math.min(180, contentW - 50);
        scriptNameBox = new EditBox(this.font, editorX + 46, topY + 2, nameBoxW - 4, 16, Component.literal("Name"));
        scriptNameBox.setValue(selectedScriptName != null ? selectedScriptName : "Script");
        scriptNameBox.setBordered(false);
        scriptNameBox.setTextColor(CatppuccinTheme.TEXT);
        this.addRenderableWidget(scriptNameBox);

        // Code Editor - Sleek dark slate canvas with crisp white text
        String scriptContent = ScriptManager.getInstance().getScript(selectedScriptName);
        if (scriptContent == null) scriptContent = "";

        codeEditor = MultiLineEditBox.builder()
            .setX(editorX + 4)
            .setY(topY + 24)
            .setTextColor(CatppuccinTheme.TEXT)
            .setTextShadow(true)
            .setCursorColor(CatppuccinTheme.SAKURA)
            .setShowBackground(false)
            .build(this.font, contentW - 8, contentH - 4, Component.literal("Code"));
        codeEditor.setValue(scriptContent);
        this.addRenderableWidget(codeEditor);

        // Autocomplete & Quick Snippet Pills
        int pillY = topY + 22 + contentH + 4;
        String[] samplePills = new String[] {
            "wait(50)", "bot.hold(\"attack\")", "bot.lookAt(ore)", "bot.findNearestOre()", "bot.release(\"all\")", "print(\"\")"
        };
        int px = editorX;
        for (String pill : samplePills) {
            int pw = this.font.width(pill) + 8;
            if (px + pw > this.width - 10) break;
            this.addRenderableWidget(PastelButton.lavender(px, pillY, pw, 14, pill, b -> {
                insertTextIntoEditor(pill + " ");
            }));
            px += pw + 3;
        }

        // Action Toolbar (Buttons at the very bottom, dynamically scaled to avoid overlap)
        int btnY = this.height - 22;
        int numBtns = 6;
        int gap = 3;
        int btnW = Math.max(46, (contentW - (numBtns - 1) * gap) / numBtns);
        int bx = editorX;

        // ▶ Execute
        this.addRenderableWidget(PastelButton.mint(bx, btnY, btnW, 18, "▶ Run", b -> {
            saveCurrentBuffer();
            String content = codeEditor.getValue();
            ScriptworksClient.getInstance().startScript(selectedScriptName, content);
        }));
        bx += btnW + gap;

        // ⏹ Stop
        this.addRenderableWidget(PastelButton.rose(bx, btnY, btnW, 18, "⏹ Stop", b -> {
            ScriptworksClient.getInstance().disengage(Minecraft.getInstance(), "Script stopped from Executor.");
        }));
        bx += btnW + gap;

        // 📋 Paste
        this.addRenderableWidget(PastelButton.lavender(bx, btnY, btnW, 18, "📋 Paste", b -> {
            Minecraft mc = Minecraft.getInstance();
            String clipboard = mc.keyboardHandler.getClipboard();
            if (clipboard != null && !clipboard.isEmpty()) {
                codeEditor.setValue(clipboard);
                saveCurrentBuffer();
            }
        }));
        bx += btnW + gap;

        // 💾 Save
        this.addRenderableWidget(PastelButton.peach(bx, btnY, btnW, 18, "💾 Save", b -> {
            saveCurrentBuffer();
        }));
        bx += btnW + gap;

        // 📋 Copy
        this.addRenderableWidget(PastelButton.sky(bx, btnY, btnW, 18, "📋 Copy", b -> {
            Minecraft mc = Minecraft.getInstance();
            mc.keyboardHandler.setClipboard(codeEditor.getValue());
        }));
        bx += btnW + gap;

        // 🗑 Clear
        this.addRenderableWidget(PastelButton.generic(bx, btnY, btnW, 18, "🗑 Clear", b -> {
            codeEditor.setValue("");
        }));
    }

    private void buildSettingsUI() {
        int centerX = this.width / 2;
        int startY = 36;

        HudConfig hud = HudConfig.getInstance();

        speedInputBox = new EditBox(this.font, centerX - 40, startY + 18, 80, 20, Component.literal("Speed"));
        speedInputBox.setValue(String.format(Locale.ROOT, "%.1f", hud.getFarmSpeed()));
        this.addRenderableWidget(speedInputBox);

        this.addRenderableWidget(PastelButton.peach(centerX + 45, startY + 18, 75, 20, "✔ Save Speed", b -> {
            try {
                double spd = Double.parseDouble(speedInputBox.getValue());
                hud.setFarmSpeed(spd);
            } catch (NumberFormatException ignored) {}
        }));

        String hudLabel = hud.isHudEnabled() ? "✔ HUD: ENABLED 🍃" : "✖ HUD: DISABLED ✿";
        this.addRenderableWidget(PastelButton.sakura(centerX - 120, startY + 50, 240, 20, hudLabel, b -> {
            hud.setHudEnabled(!hud.isHudEnabled());
            rebuildUI();
        }));

        String espLabel = hud.isMarkersEnabled() ? "✔ World Markers (Gizmos): ON 🌸" : "✖ World Markers: OFF ✿";
        this.addRenderableWidget(PastelButton.mint(centerX - 120, startY + 75, 240, 20, espLabel, b -> {
            hud.setMarkersEnabled(!hud.isMarkersEnabled());
            rebuildUI();
        }));

        String stuckLabel = hud.isStuckDetection() ? "✔ Stuck Detection: ON 🍃" : "✖ Stuck Detection: OFF ✿";
        this.addRenderableWidget(PastelButton.lavender(centerX - 120, startY + 100, 240, 20, stuckLabel, b -> {
            hud.setStuckDetection(!hud.isStuckDetection());
            rebuildUI();
        }));

        this.addRenderableWidget(PastelButton.sky(centerX - 120, startY + 125, 240, 20, "✥ Reposition HUD On-Screen", b -> {
            isPositioningHud = true;
            rebuildUI();
        }));

        this.addRenderableWidget(PastelButton.generic(centerX - 120, this.height - 32, 240, 20, "◀ Return to Script Executor", b -> {
            viewMode = ViewMode.EXECUTOR;
            rebuildUI();
        }));
    }

    private void buildDocsUI() {
        int centerX = this.width / 2;

        if (docsPage > 0) {
            this.addRenderableWidget(PastelButton.lavender(centerX - 140, this.height - 32, 60, 20, "◀ Prev", b -> {
                docsPage--;
                rebuildUI();
            }));
        }

        if (docsPage < TOTAL_DOCS_PAGES - 1) {
            this.addRenderableWidget(PastelButton.lavender(centerX + 80, this.height - 32, 60, 20, "Next ▶", b -> {
                docsPage++;
                rebuildUI();
            }));
        }

        this.addRenderableWidget(PastelButton.generic(centerX - 70, this.height - 32, 140, 20, "◀ Back to Editor", b -> {
            viewMode = ViewMode.EXECUTOR;
            rebuildUI();
        }));
    }

    private void insertTextIntoEditor(String text) {
        if (codeEditor != null) {
            String current = codeEditor.getValue();
            codeEditor.setValue(current + (current.isEmpty() || current.endsWith("\n") ? "" : "\n") + text);
        }
    }

    private void saveCurrentBuffer() {
        if (codeEditor != null && selectedScriptName != null) {
            String newName = scriptNameBox != null ? ScriptManager.sanitizeName(scriptNameBox.getValue()) : selectedScriptName;
            if (!newName.isEmpty()) {
                if (!newName.equals(selectedScriptName)) {
                    ScriptManager.getInstance().deleteScript(selectedScriptName);
                    selectedScriptName = newName;
                    HudConfig.getInstance().setActiveScript(newName);
                }
                ScriptManager.getInstance().saveScript(selectedScriptName, codeEditor.getValue());
            }
        }
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        if (isPositioningHud) {
            super.extractRenderState(graphics, mouseX, mouseY, partialTick);
            HudConfig hud = HudConfig.getInstance();
            int hx = hud.getHudX();
            int hy = hud.getHudY();
            boolean active = ScriptworksClient.getInstance().isActive();

            graphics.fill(hx - 4, hy - 4, hx + 164, hy + 50, CatppuccinTheme.CARD_BG);
            graphics.fill(hx - 4, hy - 4, hx + 164, hy - 2, active ? CatppuccinTheme.MINT : CatppuccinTheme.SAKURA);
            graphics.text(this.font, "🌸 Scriptworks 🌿", hx, hy, CatppuccinTheme.SAKURA);
            graphics.text(this.font, "Status: " + (active ? "§aRUNNING 🍃" : "§cIDLE ✿"), hx, hy + 11, CatppuccinTheme.TEXT);
            graphics.text(this.font, "Script: §b" + hud.getActiveScript(), hx, hy + 22, CatppuccinTheme.SKY);
            graphics.text(this.font, "Speed: §e" + String.format(Locale.ROOT, "%.1f", hud.getFarmSpeed()) + " 🌾", hx, hy + 33, CatppuccinTheme.SUBTEXT_0);
            graphics.text(this.font, "Uptime: §f00:00:00 ☁", hx, hy + 42, CatppuccinTheme.SUBTEXT_1);

            int centerX = this.width / 2;
            graphics.text(this.font, "§eClick anywhere on screen to reposition the HUD overlay!", centerX - 140, 20, CatppuccinTheme.TEXT);
            return;
        }

        // 1. Fill entire screen background with clean slate
        graphics.fill(0, 0, this.width, this.height, CatppuccinTheme.BASE);

        if (viewMode == ViewMode.EXECUTOR) {
            int sidebarW = 142;
            int sidebarX = 8;
            int topY = 28;
            int editorX = sidebarX + sidebarW + 8;
            int contentW = this.width - editorX - 10;
            int contentH = Math.max(60, this.height - topY - 82);

            // 2. Pre-fill the Sidebar Background BEFORE buttons are rendered!
            graphics.fill(sidebarX - 3, topY - 3, sidebarX + sidebarW + 3, this.height - 5, CatppuccinTheme.SIDEBAR_BG);

            // Sidebar enclosing glowing pastel border
            graphics.fill(sidebarX - 3, topY - 3, sidebarX + sidebarW + 3, topY - 1, CatppuccinTheme.SAKURA);
            graphics.fill(sidebarX - 3, this.height - 6, sidebarX + sidebarW + 3, this.height - 5, CatppuccinTheme.SAKURA);
            graphics.fill(sidebarX - 3, topY - 3, sidebarX - 2, this.height - 5, CatppuccinTheme.SAKURA);
            graphics.fill(sidebarX + sidebarW + 2, topY - 3, sidebarX + sidebarW + 3, this.height - 5, CatppuccinTheme.SAKURA);

            // Bright Header strip for SAVED SCRIPTS
            graphics.fill(sidebarX - 2, topY - 2, sidebarX + sidebarW + 2, topY + 13, 0xFF4D5374);
            graphics.fill(sidebarX - 2, topY + 13, sidebarX + sidebarW + 2, topY + 14, CatppuccinTheme.SAKURA);
            List<String> allScripts = ScriptManager.getInstance().getScriptNames();
            int maxVis = Math.max(1, (this.height - topY - 90) / 20);
            int totalPgs = Math.max(1, (int) Math.ceil((double) allScripts.size() / maxVis));
            String headerTitle = totalPgs > 1 ? String.format(Locale.ROOT, "✿ SCRIPTS (%d/%d)", scriptListPage + 1, totalPgs) : "✿ SAVED SCRIPTS";
            graphics.text(this.font, headerTitle, sidebarX + 4, topY + 2, 0xFFFFFFFF, true);

            // 3. Pre-fill Code Editor with sleek dark container (NOT black, NOT baby blue on the whole editor)
            graphics.fill(editorX, topY + 22, editorX + contentW, topY + 22 + contentH, 0xFF1E2130);

            // Script name input box container (Classic slate card)
            int nameBoxW = Math.min(180, contentW - 50);
            graphics.fill(editorX + 44, topY, editorX + 44 + nameBoxW, topY + 19, 0xFF434966);
            graphics.fill(editorX + 44, topY + 18, editorX + 44 + nameBoxW, topY + 19, CatppuccinTheme.SAKURA);
        }

        // 4. Render Widgets (Baby Blue script buttons, Editor text, EditBoxes, Navigation arrows) ON TOP of background fills
        super.extractRenderState(graphics, mouseX, mouseY, partialTick);

        // Top Header Banner (Luminous pastel bar)
        graphics.fill(0, 0, this.width, 24, CatppuccinTheme.MANTLE);
        graphics.fill(0, 23, this.width, 24, CatppuccinTheme.SAKURA);
        graphics.text(this.font, "✿ Scriptworks Executor 🌿", 10, 7, CatppuccinTheme.SAKURA);

        if (viewMode == ViewMode.EXECUTOR) {
            int sidebarW = 142;
            int sidebarX = 8;
            int topY = 28;
            int editorX = sidebarX + sidebarW + 8;
            int contentW = this.width - editorX - 10;
            int contentH = Math.max(60, this.height - topY - 82);

            // Script name label
            graphics.text(this.font, "File:", editorX + 4, topY + 5, CatppuccinTheme.TEXT);

            // 1px framing border for the code block
            graphics.fill(editorX, topY + 22, editorX + contentW, topY + 23, CatppuccinTheme.SURFACE_2);
            graphics.fill(editorX, topY + 21 + contentH, editorX + contentW, topY + 22 + contentH, CatppuccinTheme.SURFACE_2);
            graphics.fill(editorX, topY + 22, editorX + 1, topY + 22 + contentH, CatppuccinTheme.SURFACE_2);
            graphics.fill(editorX + contentW - 1, topY + 22, editorX + contentW, topY + 22 + contentH, CatppuccinTheme.SURFACE_2);

            // Clean Dedicated Status & Metadata Bar (Placed cleanly above buttons, NO OVERLAP)
            int statusY = topY + 22 + contentH + 20;
            graphics.fill(editorX, statusY, editorX + contentW, statusY + 12, CatppuccinTheme.CARD_BG);
            graphics.fill(editorX, statusY, editorX + contentW, statusY + 1, CatppuccinTheme.SURFACE_2);

            boolean running = ScriptworksClient.getInstance().isActive();
            String statusText = running ? "● RUNNING (" + HudConfig.getInstance().getActiveScript() + ") 🍃" : "○ IDLE ✿";
            int statusColor = running ? CatppuccinTheme.MINT : CatppuccinTheme.SUBTEXT_0;
            graphics.text(this.font, statusText, editorX + 4, statusY + 2, statusColor);

            if (codeEditor != null) {
                String val = codeEditor.getValue();
                int lines = val.isEmpty() ? 1 : val.split("\n", -1).length;
                int chars = val.length();
                String meta = "Lines: " + lines + " | Chars: " + chars;
                int metaW = this.font.width(meta);
                graphics.text(this.font, meta, editorX + contentW - metaW - 4, statusY + 2, CatppuccinTheme.OVERLAY_0);
            }
        } else if (viewMode == ViewMode.SETTINGS) {
            int centerX = this.width / 2;
            graphics.text(this.font, "⚙ Scriptworks Settings", centerX - 60, 32, CatppuccinTheme.PEACH);
            graphics.text(this.font, "Base Farm Speed:", centerX - 120, 58, CatppuccinTheme.TEXT);
        } else if (viewMode == ViewMode.DOCS) {
            renderDocsContent(graphics);
        }
    }

    private void renderDocsContent(GuiGraphicsExtractor graphics) {
        int cx = this.width / 2;
        int startY = 32;
        int cardW = Math.min(430, this.width - 30);
        int cardX = cx - cardW / 2;

        graphics.fill(cardX, startY, cardX + cardW, this.height - 40, CatppuccinTheme.CARD_BG);
        graphics.fill(cardX, startY, cardX + cardW, startY + 2, CatppuccinTheme.SKY);

        String pageTitle = "📖 Documentation & Scripting Guide (Page " + (docsPage + 1) + "/" + TOTAL_DOCS_PAGES + ")";
        graphics.text(this.font, pageTitle, cardX + 12, startY + 6, CatppuccinTheme.SKY);

        int textY = startY + 20;
        int lineGap = 10;

        if (docsPage == 0) {
            graphics.text(this.font, "§e✦ Welcome to Scriptworks! 🌸", cardX + 12, textY, CatppuccinTheme.TEXT); textY += lineGap + 2;
            graphics.text(this.font, "Roblox-style open script executor for Minecraft 26.2.", cardX + 12, textY, CatppuccinTheme.SUBTEXT_1); textY += lineGap;
            graphics.text(this.font, "Paste scripts, write macros, and press ▶ Run!", cardX + 12, textY, CatppuccinTheme.SUBTEXT_1); textY += lineGap * 2;

            graphics.text(this.font, "§a✦ Controls & Hotkeys: 🌿", cardX + 12, textY, CatppuccinTheme.TEXT); textY += lineGap + 2;
            graphics.text(this.font, "• §b/scriptworks§f or §b/sw§f - Open this Executor Screen", cardX + 12, textY, CatppuccinTheme.SUBTEXT_0); textY += lineGap;
            graphics.text(this.font, "• §b/togglefarm§f - Quick toggle running the active script", cardX + 12, textY, CatppuccinTheme.SUBTEXT_0); textY += lineGap;
            graphics.text(this.font, "• §bH Key§f - Default hotkey to run/stop automation", cardX + 12, textY, CatppuccinTheme.SUBTEXT_0); textY += lineGap;
            graphics.text(this.font, "• Scripts stored at: §aconfig/scriptworks/scripts/*.sw", cardX + 12, textY, CatppuccinTheme.SUBTEXT_0);
        } else if (docsPage == 1) {
            graphics.text(this.font, "§e✦ Lua Camera Gliding & Ore Perception: 🌿", cardX + 12, textY, CatppuccinTheme.TEXT); textY += lineGap + 2;
            graphics.text(this.font, "• §blocal ore = bot.findNearestOre({ types = {...}, range = 4.8 })", cardX + 12, textY, CatppuccinTheme.MINT); textY += lineGap;
            graphics.text(this.font, "  Finds closest ore using angular mouse-stroke priority & line-of-sight!", cardX + 16, textY, CatppuccinTheme.SUBTEXT_1); textY += lineGap + 2;
            graphics.text(this.font, "• §bbot.lookAt(ore, { glide = 380, inaccuracy = 0.2 })", cardX + 12, textY, CatppuccinTheme.PEACH); textY += lineGap;
            graphics.text(this.font, "  Glides smoothly via quintic S-curves to geometric face center!", cardX + 16, textY, CatppuccinTheme.SUBTEXT_1); textY += lineGap + 2;
            graphics.text(this.font, "• §bore:isBroken()§f / §bore:isStuck()§f / §bore:isTitaniumSpawn()", cardX + 12, textY, CatppuccinTheme.SAKURA); textY += lineGap;
            graphics.text(this.font, "  Real-time block state and Hypixel break stage watchdog.", cardX + 16, textY, CatppuccinTheme.SUBTEXT_1);
        } else if (docsPage == 2) {
            graphics.text(this.font, "§e✦ Lua Native Coroutines & Flow: 💻", cardX + 12, textY, CatppuccinTheme.TEXT); textY += lineGap + 2;
            graphics.text(this.font, "• §bwait(ms)§f or §bsleep(ms)§f - Yields coroutine cleanly", cardX + 12, textY, CatppuccinTheme.SKY); textY += lineGap;
            graphics.text(this.font, "  Pauses execution without freezing or lagging Minecraft ticks!", cardX + 16, textY, CatppuccinTheme.SUBTEXT_1); textY += lineGap + 2;
            graphics.text(this.font, "• §bwhile bot.isRunning() do ... end", cardX + 12, textY, CatppuccinTheme.MINT); textY += lineGap;
            graphics.text(this.font, "  Main automation loop that exits immediately when stopped.", cardX + 16, textY, CatppuccinTheme.SUBTEXT_1); textY += lineGap + 2;
            graphics.text(this.font, "• §bbot.on(\"standing_on\", function(block) ... end)", cardX + 12, textY, CatppuccinTheme.SAKURA); textY += lineGap;
            graphics.text(this.font, "  Reactive callbacks for navigational pads & obstacle detection.", cardX + 16, textY, CatppuccinTheme.SUBTEXT_1);
        } else if (docsPage == 3) {
            graphics.text(this.font, "§e✦ Input Simulation & Combat: ⚔", cardX + 12, textY, CatppuccinTheme.TEXT); textY += lineGap + 2;
            graphics.text(this.font, "• §bbot.hold(\"attack\")§f / §bbot.release(\"attack\")§f / §bbot.release(\"all\")", cardX + 12, textY, CatppuccinTheme.SKY); textY += lineGap;
            graphics.text(this.font, "• §bbot.click(\"attack\", 100)§f / §bbot.jump()§f / §bbot.selectSlot(1)", cardX + 12, textY, CatppuccinTheme.MINT); textY += lineGap;
            graphics.text(this.font, "• §blocal mob = bot.findNearestEntity({ type = \"hostile\", range = 4.5 })", cardX + 12, textY, CatppuccinTheme.PEACH); textY += lineGap;
            graphics.text(this.font, "• §bbot.resetBreak()§f - Fixes Hypixel block mining desync.", cardX + 12, textY, CatppuccinTheme.SUBTEXT_0);
        } else if (docsPage == 4) {
            graphics.text(this.font, "§e✦ Utilities & Future Pathfinding: 🌾", cardX + 12, textY, CatppuccinTheme.TEXT); textY += lineGap + 2;
            graphics.text(this.font, "• §bprint(\"...\")§f / §blog(\"...\")§f - Output messages to in-game chat", cardX + 12, textY, CatppuccinTheme.SUBTEXT_0); textY += lineGap;
            graphics.text(this.font, "• §bbot.chat(\"/warp garden\")§f - Sends chat message or command", cardX + 12, textY, CatppuccinTheme.SUBTEXT_0); textY += lineGap;
            graphics.text(this.font, "• §bbot.getPosition()§f / §bbot.getYaw()§f / §bbot.getHealth()", cardX + 12, textY, CatppuccinTheme.MINT); textY += lineGap;
            graphics.text(this.font, "• §bbot.pathfindTo(x, y, z)§f - Ready for A* pathfinder!", cardX + 12, textY, CatppuccinTheme.PEACH); textY += lineGap;
        }
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean isFocused) {
        if (isPositioningHud && event.button() == 0) {
            int mx = (int) event.x();
            int my = (int) event.y();
            if (my < this.height - 40) {
                HudConfig.getInstance().setHudPosition(mx, my);
                return true;
            }
        }
        return super.mouseClicked(event, isFocused);
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (event.key() == GLFW.GLFW_KEY_ESCAPE) {
            saveCurrentBuffer();
            if (viewMode != ViewMode.EXECUTOR) {
                viewMode = ViewMode.EXECUTOR;
                rebuildUI();
                return true;
            }
        }
        return super.keyPressed(event);
    }

    @Override
    public void removed() {
        saveCurrentBuffer();
        super.removed();
    }
}
