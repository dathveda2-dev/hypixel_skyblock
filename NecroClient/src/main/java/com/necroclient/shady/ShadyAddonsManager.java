package com.necroclient.shady;

import com.necroclient.module.ModuleManager;
import com.necroclient.theme.NecroTheme;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.gizmos.GizmoStyle;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.network.chat.Component;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.monster.EnderMan;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.entity.SkullBlockEntity;
import net.minecraft.world.level.block.entity.TrappedChestBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Clean, zero-telemetry port of ShadyAddons features for NecroClient:
 * GemstoneESP, MobESP, StonklessStonk, GhostBlocks, AutoCloseChest,
 * AutoMelody, TerminalSolvers, AutoTerminals, and AutoGG.
 */
public final class ShadyAddonsManager {
    private static final List<BlockPos> GEMSTONE_CACHE = new ArrayList<>();
    private static final Map<BlockPos, Integer> GEMSTONE_COLORS = new HashMap<>();
    private static int gemScanTick = 0;

    private static long lastTerminalClickMs = 0L;
    private static long lastAutoGgMs = 0L;

    private static final boolean[] MELODY_CLICKED = new boolean[7];
    private static final boolean[] MELODY_HAD_ABOVE = new boolean[7];
    private static final boolean[] MELODY_BEAT_READY = new boolean[7];
    private static final long[] MELODY_LAST_CLICK_MS = new long[7];
    private static int lastMelodyBoardMask = -1;
    private static final Set<Integer> SOLVED_SLOTS = new HashSet<>();
    private static int nextOrderSlot = -1;

    private ShadyAddonsManager() {}

    public static void tick(Minecraft mc) {
        if (mc == null || mc.player == null || mc.level == null) return;
        ModuleManager mm = ModuleManager.getInstance();
        if (!mm.shadyAddons.isEnabled()) {
            SOLVED_SLOTS.clear();
            nextOrderSlot = -1;
            resetMelodyState();
            return;
        }

        if (mm.shadyGemstoneEsp.getValue()) {
            gemScanTick++;
            if (gemScanTick % 15 == 0) {
                scanGemstones(mc, mm.shadyGemstoneRange.getValue().intValue());
            }
        }

        tickContainers(mc, mm);
    }

    public static void renderWorld(Minecraft mc) {
        ModuleManager mm = ModuleManager.getInstance();
        if (!mm.shadyAddons.isEnabled() || mc.player == null || mc.level == null) return;

        if (mm.shadyGemstoneEsp.getValue()) {
            for (BlockPos pos : GEMSTONE_CACHE) {
                Integer col = GEMSTONE_COLORS.get(pos);
                if (col == null) continue;
                Gizmos.cuboid(new AABB(pos).deflate(0.04), GizmoStyle.strokeAndFill(col, 1.8f, (col & 0x00FFFFFF) | 0x22000000)).setAlwaysOnTop();
            }
        }

        if (mm.shadyMobEsp.getValue()) {
            double maxSq = 64.0 * 64.0;
            for (Entity e : mc.level.entitiesForRendering()) {
                if (!(e instanceof LivingEntity living) || e == mc.player || !living.isAlive()) continue;
                if (e.distanceToSqr(mc.player) > maxSq) continue;
                int color = classifySkyblockMob(e);
                if (color != 0) {
                    Gizmos.cuboid(e.getBoundingBox(), GizmoStyle.strokeAndFill(color, 2.0f, (color & 0x00FFFFFF) | 0x24000000)).setAlwaysOnTop();
                }
            }
        }

        if (mm.shadyStonkless.getValue() && mc.player.isCrouching()) {
            renderStonklessTargets(mc);
        }
    }

    private static int classifySkyblockMob(Entity e) {
        if (e instanceof Creeper && e.isInvisible()) return 0xFF38FF88; // Sneaky Creeper / Ghost
        if (e instanceof EnderMan && e.hasCustomName()) return 0xFFB84CFF;
        if (!e.hasCustomName() || e.getCustomName() == null) return 0;
        String name = e.getCustomName().getString();
        if (name.contains("Voidgloom") || name.contains("Inferno") || name.contains("Revenant") || name.contains("Tarantula") || name.contains("Sven")) {
            return 0xFFFF2E4C;
        }
        if (name.contains("✯") || name.contains("☠") || name.contains("Shadow Assassin") || name.contains("Lost Adventurer")) {
            return 0xFFFFC82E;
        }
        return 0;
    }

    private static void scanGemstones(Minecraft mc, int radius) {
        GEMSTONE_CACHE.clear();
        GEMSTONE_COLORS.clear();
        BlockPos origin = mc.player.blockPosition();
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        int rY = Math.min(18, radius);

        for (int dx = -radius; dx <= radius; dx++) {
            for (int dy = -rY; dy <= rY; dy++) {
                for (int dz = -radius; dz <= radius; dz++) {
                    pos.set(origin.getX() + dx, origin.getY() + dy, origin.getZ() + dz);
                    Block b = mc.level.getBlockState(pos).getBlock();
                    int col = gemstoneColor(b);
                    if (col != 0) {
                        BlockPos immutable = pos.immutable();
                        GEMSTONE_CACHE.add(immutable);
                        GEMSTONE_COLORS.put(immutable, col);
                    }
                }
            }
        }
    }

    private static int gemstoneColor(Block b) {
        if (b == Blocks.STAINED_GLASS.red() || b == Blocks.STAINED_GLASS_PANE.red()) return 0xFFFF2438;       // Ruby
        if (b == Blocks.STAINED_GLASS.orange() || b == Blocks.STAINED_GLASS_PANE.orange()) return 0xFFFF8C24; // Amber
        if (b == Blocks.STAINED_GLASS.yellow() || b == Blocks.STAINED_GLASS_PANE.yellow()) return 0xFFFFE02E; // Topaz
        if (b == Blocks.STAINED_GLASS.lime() || b == Blocks.STAINED_GLASS_PANE.lime()) return 0xFF38FF58;     // Jade
        if (b == Blocks.STAINED_GLASS.lightBlue() || b == Blocks.STAINED_GLASS_PANE.lightBlue()) return 0xFF38D4FF; // Sapphire
        if (b == Blocks.STAINED_GLASS.purple() || b == Blocks.STAINED_GLASS_PANE.purple()) return 0xFFA84CFF; // Amethyst
        if (b == Blocks.STAINED_GLASS.magenta() || b == Blocks.STAINED_GLASS_PANE.magenta()) return 0xFFFF4CD8; // Jasper
        return 0;
    }

    private static void renderStonklessTargets(Minecraft mc) {
        Vec3 eye = mc.player.getEyePosition(1.0f);
        int cx = mc.player.chunkPosition().x();
        int cz = mc.player.chunkPosition().z();
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                LevelChunk chunk = mc.level.getChunkSource().getChunk(cx + dx, cz + dz, ChunkStatus.FULL, false);
                if (chunk == null) continue;
                for (BlockEntity be : chunk.getBlockEntities().values()) {
                    if (!(be instanceof ChestBlockEntity || be instanceof TrappedChestBlockEntity || be instanceof SkullBlockEntity)) {
                        continue;
                    }
                    BlockPos bp = be.getBlockPos();
                    if (eye.distanceToSqr(bp.getX() + 0.5, bp.getY() + 0.5, bp.getZ() + 0.5) > 25.0) continue;
                    int col = NecroTheme.withAlpha(NecroTheme.getAccentBright(), 0.95f);
                    Gizmos.cuboid(new AABB(bp).deflate(0.05), GizmoStyle.strokeAndFill(col, 2.2f, NecroTheme.withAlpha(NecroTheme.getAccent(), 0.25f))).setAlwaysOnTop();
                }
            }
        }
    }

    public static void createGhostBlock(Minecraft mc) {
        ModuleManager mm = ModuleManager.getInstance();
        if (!mm.shadyAddons.isEnabled() || !mm.shadyGhostBlocks.getValue()) return;
        if (mc.player == null || mc.level == null) return;
        HitResult hit = mc.hitResult;
        if (hit instanceof BlockHitResult bhr && hit.getType() == HitResult.Type.BLOCK) {
            BlockPos pos = bhr.getBlockPos();
            BlockState st = mc.level.getBlockState(pos);
            if (!st.isAir() && !st.is(Blocks.BEDROCK) && !st.is(Blocks.CHEST) && !st.is(Blocks.TRAPPED_CHEST)) {
                mc.level.setBlock(pos, Blocks.AIR.defaultBlockState(), 3);
                mc.player.swing(InteractionHand.MAIN_HAND);
            }
        }
    }

    public static void onChatMessage(Component message) {
        if (message == null) return;
        ModuleManager mm = ModuleManager.getInstance();
        if (!mm.shadyAddons.isEnabled() || !mm.shadyAutoGg.getValue()) return;

        String raw = message.getString();
        if (raw.contains("Extra Stats") || raw.contains("1st Place") || raw.contains("Reward Summary")) {
            long now = System.currentTimeMillis();
            if (now - lastAutoGgMs > 8000L) {
                lastAutoGgMs = now;
                Minecraft mc = Minecraft.getInstance();
                if (mc != null && mc.getConnection() != null) {
                    mc.execute(() -> {
                        if (mc.getConnection() != null) {
                            mc.getConnection().sendChat("gg");
                        }
                    });
                }
            }
        }
    }

    private static void tickContainers(Minecraft mc, ModuleManager mm) {
        SOLVED_SLOTS.clear();
        nextOrderSlot = -1;

        if (!(mc.gui.screen() instanceof AbstractContainerScreen<?> screen)) {
            resetMelodyState();
            return;
        }
        AbstractContainerMenu menu = screen.getMenu();
        String title = screen.getTitle().getString();
        String cleanTitle = title.replaceAll("§.", "").trim();

        // 1. AutoCloseChest (secret chests)
        if (mm.shadyAutoCloseChest.getValue() && menu instanceof ChestMenu && "Chest".equals(cleanTitle)) {
            resetMelodyState();
            mc.player.closeContainer();
            return;
        }

        // 2. AutoMelody (Harp)
        if (mm.shadyAutoMelody.getValue() && cleanTitle.startsWith("Harp - ")) {
            processMelodyBoard(mc, menu);
            return;
        } else {
            resetMelodyState();
        }

        // 3. TerminalSolvers + AutoTerminals
        if (!mm.shadyTerminalSolvers.getValue() && !mm.shadyAutoTerminals.getValue()) {
            return;
        }
        solveTerminalMenu(mc, mm, menu, title);
    }

    private static void resetMelodyState() {
        Arrays.fill(MELODY_CLICKED, false);
        Arrays.fill(MELODY_HAD_ABOVE, false);
        Arrays.fill(MELODY_BEAT_READY, false);
        Arrays.fill(MELODY_LAST_CLICK_MS, 0L);
        lastMelodyBoardMask = -1;
    }

    public static void onContainerSetSlot(int containerId, int slot, ItemStack item) {
        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.player == null || mc.gameMode == null) return;
        ModuleManager mm = ModuleManager.getInstance();
        if (!mm.shadyAddons.isEnabled() || !mm.shadyAutoMelody.getValue()) return;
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
        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.player == null || mc.gameMode == null) return;
        ModuleManager mm = ModuleManager.getInstance();
        if (!mm.shadyAddons.isEnabled() || !mm.shadyAutoMelody.getValue()) return;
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

    private static void solveTerminalMenu(Minecraft mc, ModuleManager mm, AbstractContainerMenu menu, String title) {
        int containerSlots = Math.max(0, menu.slots.size() - 36);
        if (containerSlots == 0) return;

        if (title.startsWith("Click in order!")) {
            List<Slot> numbered = new ArrayList<>();
            for (int i = 0; i < containerSlots; i++) {
                Slot s = menu.slots.get(i);
                ItemStack st = s.getItem();
                if (st.getItem() == Blocks.STAINED_GLASS_PANE.red().asItem()) {
                    numbered.add(s);
                }
            }
            numbered.sort(Comparator.comparingInt(s -> s.getItem().getCount()));
            if (!numbered.isEmpty()) {
                nextOrderSlot = numbered.get(0).index;
                SOLVED_SLOTS.add(nextOrderSlot);
            }
        } else if (title.startsWith("Correct all the panes!")) {
            for (int i = 0; i < containerSlots; i++) {
                Slot s = menu.slots.get(i);
                if (s.getItem().getItem() == Blocks.STAINED_GLASS_PANE.red().asItem()) {
                    SOLVED_SLOTS.add(s.index);
                }
            }
        } else if (title.startsWith("Select all the ")) {
            String lower = title.toLowerCase(Locale.ROOT);
            for (int i = 0; i < containerSlots; i++) {
                Slot s = menu.slots.get(i);
                ItemStack st = s.getItem();
                if (st.isEmpty() || st.hasFoil()) continue;
                String itemName = st.getHoverName().getString().toLowerCase(Locale.ROOT);
                for (DyeColor dc : DyeColor.values()) {
                    String colorWord = dc.getName().replace('_', ' ');
                    if (lower.contains(colorWord) && itemName.contains(colorWord)) {
                        SOLVED_SLOTS.add(s.index);
                        break;
                    }
                }
            }
        }

        if (mm.shadyAutoTerminals.getValue() && !SOLVED_SLOTS.isEmpty()) {
            long now = System.currentTimeMillis();
            long delay = mm.shadyTerminalDelay.getValue().longValue();
            if (now - lastTerminalClickMs >= delay) {
                int slotIdx = nextOrderSlot >= 0 ? nextOrderSlot : SOLVED_SLOTS.iterator().next();
                mc.gameMode.handleContainerInput(menu.containerId, slotIdx, 0, ContainerInput.PICKUP, mc.player);
                lastTerminalClickMs = now;
            }
        }
    }

    public static void renderSolvedSlotOverlay(GuiGraphicsExtractor g, Slot slot) {
        ModuleManager mm = ModuleManager.getInstance();
        if (!mm.shadyAddons.isEnabled() || !mm.shadyTerminalSolvers.getValue()) return;
        if (!SOLVED_SLOTS.contains(slot.index)) return;

        int col = (slot.index == nextOrderSlot) ? 0xAA00FF88 : 0x8822E070;
        g.fill(slot.x, slot.y, slot.x + 16, slot.y + 16, col);
    }
}
