package com.necroclient.autoexperiments;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Hypixel SkyBlock Experimentation Table auto-solver for Chronomatron and Ultrasequencer.
 * Supports both 5-row (45-slot) and 6-row (54-slot) tiers, clicks sequentially with natural
 * randomized per-click delays, and fails/stops once max bonus Superpairs clicks are earned.
 */
public final class ExperimentSolver {
    public record Config(
        boolean chronomatron,
        boolean ultrasequencer,
        int clickDelayMs,
        int delayJitterMs,
        int chronoMaxRound,
        int ultraMaxRound,
        int serumCount,
        boolean closeOnMax
    ) {}

    private enum Mode { NONE, CHRONOMATRON, ULTRASEQUENCER }
    private enum Phase { UNKNOWN, REMEMBER, CLICK }

    private static Mode activeMode = Mode.NONE;
    private static Phase lastPhase = Phase.UNKNOWN;
    private static int activeContainerId = -1;

    // Chronomatron state
    private static final List<Integer> CHRONO_ORDER = new ArrayList<>();
    private static int lastLitSlot = -1;

    // Ultrasequencer state (1-indexed order -> slot index)
    private static final Map<Integer, Integer> ULTRA_ORDER = new HashMap<>();

    // Shared round/click state
    private static int clickIndex = 0;
    private static int completedRounds = 0;
    private static boolean shouldFailThisRound = false;
    private static boolean failClicked = false;
    private static long nextAllowedClickMs = 0L;

    private ExperimentSolver() {}

    public static void reset() {
        activeMode = Mode.NONE;
        lastPhase = Phase.UNKNOWN;
        activeContainerId = -1;
        CHRONO_ORDER.clear();
        ULTRA_ORDER.clear();
        lastLitSlot = -1;
        clickIndex = 0;
        completedRounds = 0;
        shouldFailThisRound = false;
        failClicked = false;
        nextAllowedClickMs = 0L;
    }

    public static void tick(Minecraft mc, Config cfg) {
        if (mc == null || mc.player == null || mc.gameMode == null) {
            reset();
            return;
        }
        if (!(mc.gui.screen() instanceof AbstractContainerScreen<?> screen)) {
            if (activeMode != Mode.NONE) reset();
            return;
        }

        AbstractContainerMenu menu = screen.getMenu();
        int containerSlots = menu.slots.size() - 36;
        if (containerSlots != 45 && containerSlots != 54) {
            if (activeMode != Mode.NONE) reset();
            return;
        }

        String title = screen.getTitle().getString().replaceAll("§.", "").trim();
        Mode detected = Mode.NONE;
        if (cfg.chronomatron() && title.startsWith("Chronomatron (")) {
            detected = Mode.CHRONOMATRON;
        } else if (cfg.ultrasequencer() && title.startsWith("Ultrasequencer (")) {
            detected = Mode.ULTRASEQUENCER;
        }

        if (detected == Mode.NONE) {
            if (activeMode != Mode.NONE) reset();
            return;
        }

        if (detected != activeMode || menu.containerId != activeContainerId) {
            reset();
            activeMode = detected;
            activeContainerId = menu.containerId;
        }

        int statusSlot = containerSlots - 5; // 40 for 5-row, 49 for 6-row
        int maxGridSlot = containerSlots - 10; // 35 for 5-row, 44 for 6-row
        ItemStack statusStack = menu.slots.get(statusSlot).getItem();

        Phase phase = Phase.UNKNOWN;
        if (statusStack.is(Items.GLOWSTONE)) {
            phase = Phase.REMEMBER;
        } else if (statusStack.is(Items.CLOCK)) {
            phase = Phase.CLICK;
        }

        if (detected == Mode.CHRONOMATRON) {
            tickChronomatron(mc, menu, phase, maxGridSlot, cfg);
        } else {
            tickUltrasequencer(mc, menu, phase, maxGridSlot, cfg);
        }

        if (phase != Phase.UNKNOWN) {
            lastPhase = phase;
        }
    }

    private static void tickChronomatron(Minecraft mc, AbstractContainerMenu menu, Phase phase, int maxGridSlot, Config cfg) {
        int maxRound = Math.max(1, cfg.chronoMaxRound() - cfg.serumCount());

        if (phase == Phase.REMEMBER) {
            if (lastPhase != Phase.REMEMBER) {
                if (lastPhase == Phase.CLICK && !CHRONO_ORDER.isEmpty() && clickIndex >= CHRONO_ORDER.size()) {
                    completedRounds = Math.max(completedRounds, CHRONO_ORDER.size());
                }
                CHRONO_ORDER.clear();
                lastLitSlot = -1;
                clickIndex = 0;
                failClicked = false;

                if (completedRounds >= maxRound) {
                    if (cfg.closeOnMax()) {
                        mc.player.closeContainer();
                        reset();
                        return;
                    }
                    shouldFailThisRound = true;
                }
            }

            // In Hypixel Chronomatron, lit buttons turn from stained_glass -> terracotta (and/or gain glint)
            int litSlot = -1;
            for (int i = 10; i <= maxGridSlot; i++) {
                int col = i % 9;
                if (col == 0 || col == 8) continue;
                ItemStack st = menu.slots.get(i).getItem();
                if (!st.isEmpty() && (isTerracotta(st) || st.hasFoil())) {
                    litSlot = i;
                    break;
                }
            }

            if (litSlot == -1) {
                lastLitSlot = -1;
            } else if (litSlot != lastLitSlot) {
                CHRONO_ORDER.add(litSlot);
                lastLitSlot = litSlot;
                if (CHRONO_ORDER.size() > maxRound) {
                    if (cfg.closeOnMax()) {
                        mc.player.closeContainer();
                        reset();
                        return;
                    }
                    shouldFailThisRound = true;
                }
            }
            return;
        }

        if (phase == Phase.CLICK) {
            if (lastPhase != Phase.CLICK) {
                clickIndex = 0;
                failClicked = false;
                // Slightly longer human reaction time when CLICK phase first starts
                scheduleNextClick(cfg.clickDelayMs() + 140, cfg.delayJitterMs());
            }

            long now = System.currentTimeMillis();
            if (now < nextAllowedClickMs) return;

            if (shouldFailThisRound || CHRONO_ORDER.size() > maxRound) {
                if (cfg.closeOnMax()) {
                    mc.player.closeContainer();
                    reset();
                    return;
                }
                if (!failClicked) {
                    int correctSlot = CHRONO_ORDER.isEmpty() ? -1 : CHRONO_ORDER.get(0);
                    int wrongSlot = findWrongChronoSlot(menu, maxGridSlot, correctSlot);
                    if (wrongSlot != -1) {
                        clickSlot(mc, menu, wrongSlot);
                        failClicked = true;
                    } else {
                        mc.player.closeContainer();
                        reset();
                    }
                }
                return;
            }

            if (clickIndex < CHRONO_ORDER.size()) {
                int targetSlot = CHRONO_ORDER.get(clickIndex);
                clickSlot(mc, menu, targetSlot);
                clickIndex++;
                scheduleNextClick(cfg.clickDelayMs(), cfg.delayJitterMs());
            }
        }
    }

    private static void tickUltrasequencer(Minecraft mc, AbstractContainerMenu menu, Phase phase, int maxGridSlot, Config cfg) {
        int maxRound = Math.max(1, cfg.ultraMaxRound() - cfg.serumCount());

        if (phase == Phase.REMEMBER) {
            if (lastPhase != Phase.REMEMBER) {
                if (lastPhase == Phase.CLICK && !ULTRA_ORDER.isEmpty() && clickIndex >= ULTRA_ORDER.size()) {
                    completedRounds = Math.max(completedRounds, ULTRA_ORDER.size());
                }
                ULTRA_ORDER.clear();
                clickIndex = 0;
                failClicked = false;

                if (completedRounds >= maxRound) {
                    if (cfg.closeOnMax()) {
                        mc.player.closeContainer();
                        reset();
                        return;
                    }
                    shouldFailThisRound = true;
                }
            }

            // Scan grid slots 9..maxGridSlot for numbered Ultrasequencer items (skip glass/panes)
            for (int i = 9; i <= maxGridSlot; i++) {
                ItemStack st = menu.slots.get(i).getItem();
                if (st.isEmpty() || isGlassOrPane(st)) continue;
                int order = parseUltraOrder(st);
                if (order >= 1 && order <= 36) {
                    ULTRA_ORDER.put(order, i);
                }
            }

            if (ULTRA_ORDER.size() > maxRound) {
                if (cfg.closeOnMax()) {
                    mc.player.closeContainer();
                    reset();
                    return;
                }
                shouldFailThisRound = true;
            }
            return;
        }

        if (phase == Phase.CLICK) {
            if (lastPhase != Phase.CLICK) {
                clickIndex = 0;
                failClicked = false;
                // Natural reaction delay before clicking #1
                scheduleNextClick(cfg.clickDelayMs() + 140, cfg.delayJitterMs());
            }

            long now = System.currentTimeMillis();
            if (now < nextAllowedClickMs) return;

            if (shouldFailThisRound || ULTRA_ORDER.size() > maxRound) {
                if (cfg.closeOnMax()) {
                    mc.player.closeContainer();
                    reset();
                    return;
                }
                if (!failClicked) {
                    int correctFirst = ULTRA_ORDER.getOrDefault(1, -1);
                    int wrongSlot = findWrongUltraSlot(maxGridSlot, correctFirst);
                    if (wrongSlot != -1) {
                        clickSlot(mc, menu, wrongSlot);
                        failClicked = true;
                    } else {
                        mc.player.closeContainer();
                        reset();
                    }
                }
                return;
            }

            if (clickIndex < ULTRA_ORDER.size()) {
                Integer targetSlot = ULTRA_ORDER.get(clickIndex + 1);
                if (targetSlot != null) {
                    clickSlot(mc, menu, targetSlot);
                    clickIndex++;
                    scheduleNextClick(cfg.clickDelayMs(), cfg.delayJitterMs());
                }
            }
        }
    }

    private static int parseUltraOrder(ItemStack st) {
        String cleanName = st.getHoverName().getString().replaceAll("§.", "").trim();
        if (!cleanName.isEmpty() && cleanName.length() <= 2) {
            boolean allDigits = true;
            for (int i = 0; i < cleanName.length(); i++) {
                if (!Character.isDigit(cleanName.charAt(i))) {
                    allDigits = false;
                    break;
                }
            }
            if (allDigits) {
                try {
                    return Integer.parseInt(cleanName);
                } catch (NumberFormatException ignored) {}
            }
        }
        return st.getCount();
    }

    private static int findWrongChronoSlot(AbstractContainerMenu menu, int maxGridSlot, int correctSlot) {
        Item correctItem = (correctSlot >= 0 && correctSlot < menu.slots.size())
            ? menu.slots.get(correctSlot).getItem().getItem()
            : null;
        for (int i = 10; i <= maxGridSlot; i++) {
            int col = i % 9;
            if (col == 0 || col == 8) continue;
            ItemStack st = menu.slots.get(i).getItem();
            if (st.isEmpty() || isGlassPane(st)) continue;
            if (correctItem != null && st.getItem() == correctItem) continue;
            return i;
        }
        return -1;
    }

    private static int findWrongUltraSlot(int maxGridSlot, int avoidSlot) {
        Integer second = ULTRA_ORDER.get(2);
        if (second != null && second != avoidSlot) return second;
        for (int i = 9; i <= maxGridSlot; i++) {
            if (i != avoidSlot) return i;
        }
        return -1;
    }

    private static boolean isTerracotta(ItemStack st) {
        String path = BuiltInRegistries.ITEM.getKey(st.getItem()).getPath();
        return path.endsWith("_terracotta") || path.equals("terracotta");
    }

    private static boolean isGlassPane(ItemStack st) {
        String path = BuiltInRegistries.ITEM.getKey(st.getItem()).getPath();
        return path.endsWith("_glass_pane") || path.equals("glass_pane");
    }

    private static boolean isGlassOrPane(ItemStack st) {
        String path = BuiltInRegistries.ITEM.getKey(st.getItem()).getPath();
        return path.endsWith("_glass_pane") || path.equals("glass_pane")
            || path.endsWith("_stained_glass") || path.equals("glass");
    }

    private static void clickSlot(Minecraft mc, AbstractContainerMenu menu, int slotIndex) {
        if (slotIndex < 0 || slotIndex >= menu.slots.size()) return;
        Slot slot = menu.slots.get(slotIndex);
        mc.gameMode.handleContainerInput(menu.containerId, slot.index, 2, ContainerInput.CLONE, mc.player);
    }

    private static void scheduleNextClick(int baseDelayMs, int jitterMs) {
        int j = Math.max(0, jitterMs);
        int offset = (j > 0) ? ThreadLocalRandom.current().nextInt(-j, j + 1) : 0;
        int delay = Math.max(100, baseDelayMs + offset);
        nextAllowedClickMs = System.currentTimeMillis() + delay;
    }
}
