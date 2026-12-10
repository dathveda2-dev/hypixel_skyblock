package com.necroclient.autoutils;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.Arrays;

/**
 * Automated Hypixel SkyBlock Harp (AutoMelody) solver.
 * Hooks into both client ticks and container slot/content packets for sub-tick note clicks.
 */
public final class HarpSolver {
    private static volatile boolean enabled = false;

    private static final boolean[] MELODY_CLICKED = new boolean[7];
    private static final boolean[] MELODY_HAD_ABOVE = new boolean[7];
    private static final boolean[] MELODY_BEAT_READY = new boolean[7];
    private static final long[] MELODY_LAST_CLICK_MS = new long[7];
    private static int lastMelodyBoardMask = -1;

    private HarpSolver() {}

    public static void setEnabled(boolean value) {
        if (!value && enabled) {
            reset();
        }
        enabled = value;
    }

    public static boolean isEnabled() {
        return enabled;
    }

    public static void reset() {
        Arrays.fill(MELODY_CLICKED, false);
        Arrays.fill(MELODY_HAD_ABOVE, false);
        Arrays.fill(MELODY_BEAT_READY, false);
        Arrays.fill(MELODY_LAST_CLICK_MS, 0L);
        lastMelodyBoardMask = -1;
    }

    public static void tick(Minecraft mc) {
        if (!enabled || mc == null || mc.player == null || mc.gameMode == null) {
            reset();
            return;
        }
        if (!(mc.gui.screen() instanceof AbstractContainerScreen<?> screen)) {
            reset();
            return;
        }
        String cleanTitle = screen.getTitle().getString().replaceAll("§.", "").trim();
        if (!cleanTitle.startsWith("Harp - ")) {
            reset();
            return;
        }
        processMelodyBoard(mc, screen.getMenu());
    }

    public static void onContainerSetSlot(int containerId, int slot, ItemStack item) {
        if (!enabled) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.player == null || mc.gameMode == null) return;
        if (!(mc.gui.screen() instanceof AbstractContainerScreen<?> screen)) return;
        AbstractContainerMenu menu = screen.getMenu();
        if (menu.containerId != containerId || menu.slots.size() < 45) return;
        String cleanTitle = screen.getTitle().getString().replaceAll("§.", "").trim();
        if (!cleanTitle.startsWith("Harp - ")) return;

        long now = System.currentTimeMillis();
        if (slot >= 0 && slot < 36) {
            if (slot >= 28 && slot <= 34) {
                int col = slot - 28;
                if (MELODY_CLICKED[col] && (now - MELODY_LAST_CLICK_MS[col] < 70L)
                    && item != null && !item.isEmpty() && item.is(ItemTags.WOOL)) {
                    MELODY_HAD_ABOVE[col] = true;
                }
            }
            armMelodyBeatIfEligible(now);
            return;
        }

        if (slot >= 37 && slot <= 43) {
            int col = slot - 37;
            boolean isQuartz = item != null && !item.isEmpty() && item.is(Items.QUARTZ_BLOCK);
            if (!isQuartz) {
                MELODY_CLICKED[col] = false;
                MELODY_HAD_ABOVE[col] = false;
                MELODY_BEAT_READY[col] = false;
            } else if (!MELODY_CLICKED[col] || MELODY_BEAT_READY[col]) {
                clickMelodySlot(mc, menu, col, now);
            }
        }
    }

    public static void onContainerContent(int containerId) {
        if (!enabled) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.player == null || mc.gameMode == null) return;
        if (!(mc.gui.screen() instanceof AbstractContainerScreen<?> screen)) return;
        AbstractContainerMenu menu = screen.getMenu();
        if (menu.containerId != containerId || menu.slots.size() < 45) return;
        String cleanTitle = screen.getTitle().getString().replaceAll("§.", "").trim();
        if (!cleanTitle.startsWith("Harp - ")) return;

        armMelodyBeatIfEligible(System.currentTimeMillis());
        processMelodyBoard(mc, menu);
    }

    private static void armMelodyBeatIfEligible(long now) {
        for (int col = 0; col < 7; col++) {
            if (MELODY_CLICKED[col] && MELODY_HAD_ABOVE[col] && (now - MELODY_LAST_CLICK_MS[col] >= 70L)) {
                MELODY_BEAT_READY[col] = true;
            }
        }
    }

    private static void processMelodyBoard(Minecraft mc, AbstractContainerMenu menu) {
        if (mc.gameMode == null || mc.player == null || menu.slots.size() < 45) return;
        long now = System.currentTimeMillis();

        int boardMask = 0;
        for (int r = 0; r < 4; r++) {
            for (int col = 0; col < 7; col++) {
                ItemStack st = menu.slots.get(r * 9 + 1 + col).getItem();
                if (!st.isEmpty() && st.is(ItemTags.WOOL)) {
                    boardMask |= (1 << (r * 7 + col));
                }
            }
        }
        if (lastMelodyBoardMask != -1 && boardMask != lastMelodyBoardMask) {
            armMelodyBeatIfEligible(now);
        }
        lastMelodyBoardMask = boardMask;

        for (int col = 0; col < 7; col++) {
            ItemStack stack = menu.slots.get(37 + col).getItem();
            boolean isQuartz = !stack.isEmpty() && stack.is(Items.QUARTZ_BLOCK);
            if (!isQuartz) {
                MELODY_CLICKED[col] = false;
                MELODY_HAD_ABOVE[col] = false;
                MELODY_BEAT_READY[col] = false;
            } else if (!MELODY_CLICKED[col] || MELODY_BEAT_READY[col]) {
                clickMelodySlot(mc, menu, col, now);
            }
        }
    }

    private static void clickMelodySlot(Minecraft mc, AbstractContainerMenu menu, int col, long now) {
        Slot slot = menu.slots.get(37 + col);
        mc.gameMode.handleContainerInput(menu.containerId, slot.index, 2, ContainerInput.CLONE, mc.player);
        MELODY_CLICKED[col] = true;
        MELODY_BEAT_READY[col] = false;
        MELODY_LAST_CLICK_MS[col] = now;
        ItemStack above = menu.slots.get(28 + col).getItem();
        MELODY_HAD_ABOVE[col] = !above.isEmpty() && above.is(ItemTags.WOOL);
    }
}
