package com.necroclient.hud;

import com.necroclient.api.NecroAddonRegistry;
import com.necroclient.module.Module;
import com.necroclient.module.ModuleManager;
import com.necroclient.theme.NecroTheme;
import com.necroclient.util.SkyBlockHealthParser;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.EntityHitResult;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Overhauls the in-game HUD with deep-black & neon-green hacker client styling,
 * TargetHUD, MajorEnemyHUD, soft screen-space aura, custom hotbar & crosshair (Vulkan + OpenGL).
 */
public final class NecroHudRenderer {
    private NecroHudRenderer() {}
    private static float smoothSlotOffset = 0.0f;
    private static LivingEntity lastTarget = null;
    private static long lastTargetMs = 0L;
    private static float smoothTargetHp = 1.0f;

    // Recent combat targets (entityId -> lastHitMs) so MajorEnemyHUD tracks the biggest enemy you're fighting
    private static final Map<Integer, Long> RECENT_COMBAT = new LinkedHashMap<>();
    private static float smoothMajorHp = 1.0f;
    private static int lastMajorId = -1;

    public static void setCombatTarget(LivingEntity target) {
        long now = System.currentTimeMillis();
        lastTarget = target;
        lastTargetMs = now;
        if (target != null) {
            RECENT_COMBAT.put(target.getId(), now);
        }
    }

    public static void register() {
        // 1. Replace Hotbar
        HudElementRegistry.replaceElement(VanillaHudElements.HOTBAR, original -> (g, dt) -> {
            ModuleManager mm = ModuleManager.getInstance();
            if (!mm.necroHotbar.isEnabled()) {
                original.extractRenderState(g, dt);
                return;
            }
            renderHotbar(g, dt, mm);
        });

        // 2. Replace Crosshair
        HudElementRegistry.replaceElement(VanillaHudElements.CROSSHAIR, original -> (g, dt) -> {
            ModuleManager mm = ModuleManager.getInstance();
            if (!mm.customCrosshair.isEnabled()) {
                original.extractRenderState(g, dt);
                return;
            }
            renderCrosshair(g, mm);
        });

        // 3. Attach Overlay Elements (OpenGL glow, scanlines, chains, watermark, arraylist, keystrokes)
        HudElementRegistry.addLast(Identifier.parse("necroclient:hud_overhaul"), (g, dt) -> {
            Minecraft client = Minecraft.getInstance();
            if (client == null || client.player == null || client.gui.hud.isHidden()) {
                return;
            }
            ModuleManager mm = ModuleManager.getInstance();

            if (mm.openGlGlow.isEnabled()) {
                renderScreenGlowAndScanlines(g, client, mm);
            }
            if (mm.chainOverlay.isEnabled()) {
                renderCornerChains(g, mm);
            }
            if (mm.arrayListHud.isEnabled()) {
                renderArrayList(g, client, mm);
            }
            if (mm.keystrokesHud.isEnabled()) {
                renderKeystrokes(g, client, mm);
            }
            if (mm.targetHud.isEnabled()) {
                renderTargetHud(g, client, mm);
            }
            if (mm.majorEnemyHud.isEnabled()) {
                renderMajorEnemyHud(g, client, mm);
            }
            NecroAddonRegistry.getInstance().dispatchHud(g, client);
        });
    }

    private static void renderHotbar(GuiGraphicsExtractor g, DeltaTracker dt, ModuleManager mm) {
        Minecraft client = Minecraft.getInstance();
        if (client == null || client.player == null) return;
        Player player = client.player;
        Inventory inv = player.getInventory();

        int w = g.guiWidth();
        int h = g.guiHeight();
        int barW = 182;
        int barH = 22;
        int x = w / 2 - barW / 2;
        int y = h - barH - 2;

        int accent = NecroTheme.getAccent();
        int bright = NecroTheme.getAccentBright();
        int bg = NecroTheme.getPanelBg();

        // Outer neon glow & deep black frame
        NecroTheme.drawGlowBox(g, x, y, barW, barH, bg, NecroTheme.withAlpha(accent, 0.85f), mm.hotbarGlow.getValue());
        if (mm.hotbarChainCorners.getValue()) {
            NecroTheme.drawCornerBrackets(g, x - 2, y - 2, barW + 4, barH + 4, 6, bright);
        }

        int selected = inv.getSelectedSlot();
        float targetOffset = selected * 20.0f;
        smoothSlotOffset += (targetOffset - smoothSlotOffset) * 0.35f;
        if (Math.abs(targetOffset - smoothSlotOffset) < 0.1f) {
            smoothSlotOffset = targetOffset;
        }
        int selX = x + 1 + Math.round(smoothSlotOffset);
        int selY = y + 1;
        if (mm.hotbarGlow.getValue()) {
            g.fill(selX - 1, selY - 1, selX + 21, selY + 21, NecroTheme.withAlpha(accent, 0.24f));
        }
        g.fill(selX, selY, selX + 20, selY + 20, 0xCC061A0D);
        g.outline(selX, selY, 20, 20, bright);
        g.fill(selX + 2, selY, selX + 18, selY + 2, bright);

        for (int slot = 0; slot < 9; slot++) {
            int sx = x + 1 + slot * 20;
            int sy = y + 1;
            if (slot != selected) {
                g.fill(sx + 1, sy + 1, sx + 19, sy + 19, 0x88030504);
                g.outline(sx + 1, sy + 1, 18, 18, NecroTheme.withAlpha(NecroTheme.getAccentDim(), 0.7f));
            }

            ItemStack stack = inv.getItem(slot);
            if (!stack.isEmpty()) {
                g.item(stack, sx + 2, sy + 2);
                g.itemDecorations(client.font, stack, sx + 2, sy + 2);
            }
        }

        // Offhand slot
        ItemStack offhand = player.getOffhandItem();
        if (!offhand.isEmpty()) {
            int ox = x - 28;
            int oy = y;
            NecroTheme.drawGlowBox(g, ox, oy, 22, 22, bg, NecroTheme.withAlpha(accent, 0.85f), mm.hotbarGlow.getValue());
            g.item(offhand, ox + 3, oy + 3);
            g.itemDecorations(client.font, offhand, ox + 3, oy + 3);
        }

        // Custom Neon Green XP Bar
        if (mm.hotbarXpBar.getValue() && !player.isSpectator()) {
            int xpY = y - 7;
            int xpW = barW;
            int xpH = 4;
            g.fill(x, xpY, x + xpW, xpY + xpH, 0xDD030504);
            g.outline(x, xpY, xpW, xpH, NecroTheme.withAlpha(NecroTheme.getAccentDim(), 0.9f));
            int fillW = Math.round(player.experienceProgress * (xpW - 2));
            if (fillW > 0) {
                g.fillGradient(x + 1, xpY + 1, x + 1 + fillW, xpY + xpH - 1, bright, accent);
            }
            if (player.experienceLevel > 0) {
                String lvl = String.valueOf(player.experienceLevel);
                int tw = client.font.width(lvl);
                int lx = w / 2 - tw / 2;
                int ly = xpY - 9;
                g.text(client.font, lvl, lx + 1, ly + 1, 0xFF000000, false);
                g.text(client.font, lvl, lx, ly, bright, false);
            }
        }
    }

    private static void renderCrosshair(GuiGraphicsExtractor g, ModuleManager mm) {
        Minecraft client = Minecraft.getInstance();
        if (client == null || client.player == null) return;

        int cx = g.guiWidth() / 2;
        int cy = g.guiHeight() / 2;
        int size = mm.crosshairSize.getInt();
        int gap = 3;
        if (mm.crosshairDynamic.getValue()) {
            double speed = client.player.getDeltaMovement().horizontalDistance();
            gap += (int) Math.min(6, Math.round(speed * 18.0));
        }

        int accent = NecroTheme.getAccent();
        int bright = NecroTheme.getAccentBright();
        int black = 0xEE020403;
        String style = mm.crosshairStyle.getValue();

        // Center dot
        g.fill(cx - 1, cy - 1, cx + 2, cy + 2, black);
        g.fill(cx, cy, cx + 1, cy + 1, bright);

        if ("Diamond".equals(style)) {
            int d = gap + size / 2;
            g.fill(cx - d - 1, cy - 1, cx - d + 2, cy + 2, accent);
            g.fill(cx + d - 1, cy - 1, cx + d + 2, cy + 2, accent);
            g.fill(cx - 1, cy - d - 1, cx + 2, cy - d + 2, accent);
            g.fill(cx - 1, cy + d - 1, cx + 2, cy + d + 2, accent);
        } else {
            // Top
            g.fill(cx - 1, cy - gap - size - 1, cx + 2, cy - gap + 1, black);
            g.fill(cx, cy - gap - size, cx + 1, cy - gap, accent);
            // Bottom
            g.fill(cx - 1, cy + gap, cx + 2, cy + gap + size + 2, black);
            g.fill(cx, cy + gap + 1, cx + 1, cy + gap + size + 1, accent);
            // Left
            g.fill(cx - gap - size - 1, cy - 1, cx - gap + 1, cy + 2, black);
            g.fill(cx - gap - size, cy, cx - gap, cy + 1, accent);
            // Right
            g.fill(cx + gap, cy - 1, cx + gap + size + 2, cy + 2, black);
            g.fill(cx + gap + 1, cy, cx + gap + size + 1, cy + 1, accent);

            if ("Brackets".equals(style)) {
                int b = gap + size;
                NecroTheme.drawCornerBrackets(g, cx - b, cy - b, b * 2 + 1, b * 2 + 1, 3, bright);
            }
        }
    }

    private static void renderScreenGlowAndScanlines(GuiGraphicsExtractor g, Minecraft client, ModuleManager mm) {
        int w = g.guiWidth();
        int h = g.guiHeight();
        int accent = NecroTheme.getAccent();

        float edge = mm.edgeGlowIntensity.getFloat();
        if (edge > 0.01f) {
            int topGlow = NecroTheme.withAlpha(accent, edge * 0.14f);
            int botGlow = NecroTheme.withAlpha(accent, edge * 0.18f);
            g.fillGradient(0, 0, w, 16, topGlow, 0x00000000);
            g.fillGradient(0, h - 20, w, h, 0x00000000, botGlow);
        }

        float playerHpRatio = client.player.getHealth() / Math.max(1.0f, client.player.getMaxHealth());
        if (mm.lowHpPulse.getValue() && playerHpRatio <= 0.30f) {
            float p = 0.25f + 0.30f * NecroTheme.pulse(5.0);
            int danger = NecroTheme.withAlpha(0xFFFF1E38, p * 0.45f);
            g.fillGradient(0, 0, w, 28, danger, 0x00000000);
            g.fillGradient(0, h - 28, w, h, 0x00000000, danger);
        }
    }

    private static void renderTargetHud(GuiGraphicsExtractor g, Minecraft client, ModuleManager mm) {
        if (client.hitResult instanceof EntityHitResult ehr && ehr.getEntity() instanceof LivingEntity living && living.isAlive()) {
            lastTarget = living;
            lastTargetMs = System.currentTimeMillis();
        }
        if (lastTarget == null || !lastTarget.isAlive() || (System.currentTimeMillis() - lastTargetMs) > 4500L) {
            lastTarget = null;
            return;
        }
        if (client.player == null || lastTarget.distanceToSqr(client.player) > 64.0 * 64.0) {
            return;
        }

        SkyBlockHealthParser.HealthInfo hp = SkyBlockHealthParser.resolve(client, lastTarget);

        int w = g.guiWidth();
        int h = g.guiHeight();
        int cardW = 166;
        int cardH = 36;
        int[] tpos = mm.getHudPos("targethud", w / 2 + 18, h / 2 + 18);
        int x = tpos[0];
        int y = tpos[1];

        int accent = NecroTheme.getAccent();
        int bright = NecroTheme.getAccentBright();
        NecroTheme.drawGlowBox(g, x, y, cardW, cardH, NecroTheme.getPanelBg(), NecroTheme.withAlpha(accent, 0.85f), true);
        NecroTheme.drawCornerBrackets(g, x - 2, y - 2, cardW + 4, cardH + 4, 4, bright);

        String name = hp.cleanName();
        if (name.length() > 21) name = name.substring(0, 21);
        g.text(client.font, name, x + 6, y + 5, bright, false);

        if (mm.targetHudDistance.getValue()) {
            String distStr = String.format("%.1fm", Math.sqrt(lastTarget.distanceToSqr(client.player)));
            g.text(client.font, distStr, x + cardW - 6 - client.font.width(distStr), y + 5, NecroTheme.TEXT_MUTED, false);
        }

        float ratio = hp.ratio();
        smoothTargetHp += (ratio - smoothTargetHp) * 0.22f;

        int barX = x + 6;
        int barY = y + 19;
        int barW = cardW - 12;
        int barH = 10;
        g.fill(barX, barY, barX + barW, barY + barH, 0xCC040805);
        g.outline(barX, barY, barW, barH, NecroTheme.withAlpha(NecroTheme.getAccentDim(), 0.9f));

        int fillW = Math.round(smoothTargetHp * (barW - 2));
        if (fillW > 0) {
            int barCol = ratio < 0.30f ? 0xFFFF3344 : accent;
            int barHi = ratio < 0.30f ? 0xFFFF7788 : bright;
            g.fillGradient(barX + 1, barY + 1, barX + 1 + fillW, barY + barH - 1, barHi, barCol);
        }

        String hpStr = hp.formatted() + " ❤";
        g.centeredText(client.font, hpStr, barX + barW / 2, barY + 1, NecroTheme.TEXT_WHITE);
    }

    private record MajorCandidate(LivingEntity entity, SkyBlockHealthParser.HealthInfo hp, int tier, String badge) {}

    private static void renderMajorEnemyHud(GuiGraphicsExtractor g, Minecraft client, ModuleManager mm) {
        if (client.player == null || client.level == null) return;

        long now = System.currentTimeMillis();
        // Prune stale combat records older than 12s
        Iterator<Map.Entry<Integer, Long>> it = RECENT_COMBAT.entrySet().iterator();
        while (it.hasNext()) {
            if (now - it.next().getValue() > 12_000L) {
                it.remove();
            }
        }

        double range = mm.majorEnemyRange.getValue();
        double rangeSq = range * range;
        MajorCandidate best = null;

        for (Entity e : client.level.entitiesForRendering()) {
            if (!(e instanceof LivingEntity living) || e == client.player || e instanceof ArmorStand || e instanceof Player || !living.isAlive()) {
                continue;
            }
            if (e.distanceToSqr(client.player) > rangeSq) continue;

            boolean foughtRecently = RECENT_COMBAT.containsKey(e.getId());
            SkyBlockHealthParser.HealthInfo hp = SkyBlockHealthParser.resolve(client, living);
            String lower = hp.cleanName().toLowerCase(Locale.ROOT);

            int tier = 0;
            String badge = "MAJOR";
            if (isMajorBoss(lower)) {
                tier = 4;
                badge = isSlayerName(lower) ? "SLAYER" : "BOSS";
            } else if (isMinibossOrStarred(hp.cleanName(), lower)) {
                tier = 3;
                badge = "MINIBOSS";
            } else if (foughtRecently) {
                tier = 2;
                badge = "COMBAT";
            } else if (!RECENT_COMBAT.isEmpty() && hp.isSkyblock() && hp.max() >= 5000.0 && e.distanceToSqr(client.player) <= 26.0 * 26.0) {
                tier = 1;
                badge = "MAJOR";
            }

            if (tier == 0) continue;

            // Boost priority slightly if player actively hit this major enemy
            int effectiveTier = tier * 2 + (foughtRecently ? 1 : 0);
            if (best == null
                || effectiveTier > (best.tier() * 2 + (RECENT_COMBAT.containsKey(best.entity().getId()) ? 1 : 0))
                || (effectiveTier == (best.tier() * 2 + (RECENT_COMBAT.containsKey(best.entity().getId()) ? 1 : 0)) && hp.max() > best.hp().max())) {
                best = new MajorCandidate(living, hp, tier, badge);
            }
        }

        if (best == null) {
            lastMajorId = -1;
            return;
        }

        float ratio = best.hp().ratio();
        if (best.entity().getId() != lastMajorId) {
            lastMajorId = best.entity().getId();
            smoothMajorHp = ratio;
        } else {
            smoothMajorHp += (ratio - smoothMajorHp) * 0.20f;
        }

        int w = g.guiWidth();
        int cardW = 224;
        int cardH = 34;
        int[] mpos = mm.getHudPos("majorhud", (w - cardW) / 2, 26);
        int x = mpos[0];
        int y = mpos[1];

        int accent = best.tier() >= 4 ? 0xFFFF2E4C : (best.tier() == 3 ? 0xFFFFB82E : NecroTheme.getAccent());
        int bright = best.tier() >= 4 ? 0xFFFF7A8F : (best.tier() == 3 ? 0xFFFFE07A : NecroTheme.getAccentBright());

        NecroTheme.drawGlowBox(g, x, y, cardW, cardH, NecroTheme.getPanelBg(), NecroTheme.withAlpha(accent, 0.90f), true);
        NecroTheme.drawCornerBrackets(g, x - 2, y - 2, cardW + 4, cardH + 4, 5, bright);

        // Badge pill on left
        String badgeText = "[" + best.badge() + "]";
        g.text(client.font, badgeText, x + 6, y + 4, bright, false);

        // Enemy name
        String name = best.hp().cleanName();
        if (name.length() > 22) name = name.substring(0, 22);
        int nameX = x + 10 + client.font.width(badgeText);
        g.text(client.font, name, nameX, y + 4, NecroTheme.TEXT_WHITE, false);

        // Distance on right
        String distStr = String.format("%.0fm", Math.sqrt(best.entity().distanceToSqr(client.player)));
        g.text(client.font, distStr, x + cardW - 6 - client.font.width(distStr), y + 4, NecroTheme.TEXT_MUTED, false);

        // Health bar
        int barX = x + 6;
        int barY = y + 17;
        int barW = cardW - 12;
        int barH = 11;
        g.fill(barX, barY, barX + barW, barY + barH, 0xDD040805);
        g.outline(barX, barY, barW, barH, NecroTheme.withAlpha(accent, 0.85f));

        int fillW = Math.round(smoothMajorHp * (barW - 2));
        if (fillW > 0) {
            g.fillGradient(barX + 1, barY + 1, barX + 1 + fillW, barY + barH - 1, bright, accent);
        }

        int pct = Math.round(ratio * 100.0f);
        String hpLabel = best.hp().formatted() + " ❤  (" + pct + "%)";
        g.centeredText(client.font, hpLabel, barX + barW / 2, barY + 2, NecroTheme.TEXT_WHITE);
    }

    private static boolean isSlayerName(String lower) {
        return lower.contains("revenant horror")
            || lower.contains("atoned horror")
            || lower.contains("tarantula broodfather")
            || lower.contains("sven packmaster")
            || lower.contains("voidgloom seraph")
            || lower.contains("inferno demonlord")
            || lower.contains("riftstalker bloodfiend");
    }

    private static boolean isMajorBoss(String lower) {
        return isSlayerName(lower)
            || lower.contains("necron")
            || lower.contains("storm")
            || lower.contains("goldor")
            || lower.contains("maxor")
            || lower.contains("wither king")
            || lower.contains("sadan")
            || lower.contains("livid")
            || lower.contains("thorn")
            || lower.contains("professor")
            || lower.contains("scarf")
            || lower.contains("bonzo")
            || lower.contains("kuudra")
            || lower.contains("ashfang")
            || lower.contains("mage outlaw")
            || lower.contains("barbarian duke")
            || lower.contains("bladesoul")
            || lower.contains("magma boss")
            || lower.contains("dragon")
            || lower.contains("lord jawbus")
            || lower.contains("thunder")
            || lower.contains("minos inquisitor")
            || lower.contains("arachne")
            || lower.contains("headless horseman");
    }

    private static boolean isMinibossOrStarred(String raw, String lower) {
        return raw.contains("☠")
            || raw.contains("﴾")
            || lower.contains("shadow assassin")
            || lower.contains("lost adventurer")
            || lower.contains("angry archaeologist")
            || lower.contains("frozen adventurer")
            || lower.contains("king midas")
            || lower.contains("gaia construct")
            || lower.contains("minos champion");
    }

    private static void renderCornerChains(GuiGraphicsExtractor g, ModuleManager mm) {
        int w = g.guiWidth();
        int links = mm.chainLinks.getInt();
        boolean swing = mm.chainSwing.getValue();
        int accent = NecroTheme.getAccent();
        // Top-left & top-right hanging chains
        NecroTheme.drawHangingChain(g, 14, 0, Math.max(3, links - 2), 9, swing ? 0.0f : 0f, accent, NecroTheme.DEEP_BLACK);
        NecroTheme.drawHangingChain(g, w - 14, 0, Math.max(3, links - 2), 9, swing ? 1.8f : 0f, accent, NecroTheme.DEEP_BLACK);
    }

    private static void renderArrayList(GuiGraphicsExtractor g, Minecraft client, ModuleManager mm) {
        Font font = client.font;
        int screenW = g.guiWidth();
        List<Module> active = new ArrayList<>();
        for (Module m : mm.getModules()) {
            if (m.isEnabled()) active.add(m);
        }
        if (mm.arrayListSort.getValue()) {
            active.sort(Comparator.comparingInt((Module m) -> font.width(m.getName())).reversed());
        }

        int accent = NecroTheme.getAccent();
        int bright = NecroTheme.getAccentBright();
        int[] apos = mm.getHudPos("modulelist", screenW - 110, 8);
        int y = apos[1];
        int rightX = apos[0] + 96;

        for (int i = 0; i < active.size(); i++) {
            Module m = active.get(i);
            String name = m.getName();
            int tw = font.width(name);
            int bx = rightX - tw - 10;
            int bw = tw + 10;
            int bh = 12;

            g.fill(bx, y, bx + bw, y + bh, NecroTheme.withAlpha(NecroTheme.PANEL_BLACK, 0.82f));
            if (mm.arrayListGlowBar.getValue()) {
                g.fill(bx + bw - 2, y, bx + bw, y + bh, (i % 2 == 0) ? bright : accent);
            }
            g.text(font, name, bx + 4, y + 2, (i % 2 == 0) ? bright : NecroTheme.TEXT_WHITE, false);
            y += bh;
        }
    }

    private static void renderKeystrokes(GuiGraphicsExtractor g, Minecraft client, ModuleManager mm) {
        Font font = client.font;
        int[] kpos = mm.getHudPos("keystrokes", 26, 12);
        int x = kpos[0];
        int y = kpos[1];
        int s = 18;
        int gap = 2;

        drawKey(g, font, "W", x + s + gap, y, s, s, client.options.keyUp.isDown());
        drawKey(g, font, "A", x, y + s + gap, s, s, client.options.keyLeft.isDown());
        drawKey(g, font, "S", x + s + gap, y + s + gap, s, s, client.options.keyDown.isDown());
        drawKey(g, font, "D", x + (s + gap) * 2, y + s + gap, s, s, client.options.keyRight.isDown());

        if (mm.keystrokesMouse.getValue()) {
            int my = y + (s + gap) * 2;
            int mw = (s * 3 + gap * 2 - gap) / 2;
            drawKey(g, font, "LMB", x, my, mw, 15, client.options.keyAttack.isDown());
            drawKey(g, font, "RMB", x + mw + gap, my, mw, 15, client.options.keyUse.isDown());
            drawKey(g, font, "SPACE", x, my + 17, s * 3 + gap * 2, 13, client.options.keyJump.isDown());
        }
    }

    private static void drawKey(GuiGraphicsExtractor g, Font font, String label, int x, int y, int w, int h, boolean pressed) {
        int accent = NecroTheme.getAccent();
        int bg = pressed ? NecroTheme.withAlpha(accent, 0.35f) : NecroTheme.getPanelBg();
        int border = pressed ? NecroTheme.getAccentBright() : NecroTheme.withAlpha(NecroTheme.getAccentDim(), 0.9f);
        g.fill(x, y, x + w, y + h, bg);
        g.outline(x, y, w, h, border);
        int tw = font.width(label);
        g.text(font, label, x + (w - tw) / 2, y + (h - 7) / 2, pressed ? NecroTheme.getAccentBright() : NecroTheme.TEXT_WHITE, false);
    }
}
