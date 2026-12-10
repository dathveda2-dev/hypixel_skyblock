package com.necroclient.render;

import com.necroclient.module.ModuleManager;
import com.necroclient.theme.NecroTheme;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gizmos.GizmoStyle;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.entity.SkullBlockEntity;
import net.minecraft.world.level.block.entity.TrappedChestBlockEntity;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Customizable Block ESP + Hypixel SkyBlock Block ESP (Titanium, Mithril, Gemstones,
 * Secret Chests/Skulls/Levers, Glowing Mushrooms, and arbitrary user-chosen block IDs).
 * Uses throttled scanning and Blaze3D Gizmos for full Native Vulkan + OpenGL compatibility.
 */
public final class BlockEspRenderer {
    private record MatchedBlock(BlockPos pos, int strokeColor, int fillColor, boolean isSkull) {}

    private static final List<MatchedBlock> CACHE = new ArrayList<>();
    private static int scanTick = 0;

    private BlockEspRenderer() {}

    public static void forceRescan() {
        scanTick = 0;
    }

    public static void tick(Minecraft client) {
        ModuleManager mm = ModuleManager.getInstance();
        if (!mm.blockEsp.isEnabled() || client.player == null || client.level == null) {
            CACHE.clear();
            return;
        }
        if (scanTick++ % 8 != 0) {
            return;
        }
        scan(client, mm);
    }

    private static void scan(Minecraft client, ModuleManager mm) {
        CACHE.clear();

        int radius = mm.blockEspRange.getInt();
        int rY = Math.min(28, radius);
        BlockPos origin = client.player.blockPosition();

        boolean titanium = mm.blockEspTitanium.getValue();
        boolean mithril = mm.blockEspMithril.getValue();
        boolean gemstones = mm.blockEspGemstones.getValue();
        boolean chests = mm.blockEspChests.getValue();
        boolean skulls = mm.blockEspSkulls.getValue();
        boolean levers = mm.blockEspLevers.getValue();
        boolean shrooms = mm.blockEspShrooms.getValue();
        boolean custom = mm.blockEspCustom.getValue();

        // Resolve user's custom block IDs into Block objects once per scan
        Set<Block> customBlocks = Set.of();
        if (custom && !mm.getCustomEspBlocks().isEmpty()) {
            Set<Block> resolved = new HashSet<>();
            for (String rawId : mm.getCustomEspBlocks()) {
                Identifier id = Identifier.tryParse(rawId);
                if (id != null && BuiltInRegistries.BLOCK.containsKey(id)) {
                    resolved.add(BuiltInRegistries.BLOCK.getValue(id));
                }
            }
            customBlocks = resolved;
        }

        boolean needsBlockScan = titanium || mithril || gemstones || levers || shrooms || !customBlocks.isEmpty();
        int maxResults = 650;

        // 1. Fast chunk block-entity scan for Secret Chests & Secret Skulls
        if (chests || skulls) {
            int chunkRadius = Math.min(5, (int) Math.ceil(radius / 16.0));
            int pcx = client.player.chunkPosition().x();
            int pcz = client.player.chunkPosition().z();
            double rangeSq = (double) radius * radius;
            Vec3 playerPos = client.player.position();

            for (int cx = pcx - chunkRadius; cx <= pcx + chunkRadius; cx++) {
                for (int cz = pcz - chunkRadius; cz <= pcz + chunkRadius; cz++) {
                    LevelChunk chunk = client.level.getChunkSource().getChunk(cx, cz, ChunkStatus.FULL, false);
                    if (chunk == null) continue;
                    for (BlockEntity be : chunk.getBlockEntities().values()) {
                        BlockPos pos = be.getBlockPos();
                        if (playerPos.distanceToSqr(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5) > rangeSq) {
                            continue;
                        }
                        if (chests && be instanceof TrappedChestBlockEntity) {
                            CACHE.add(new MatchedBlock(pos.immutable(), 0xFFFF5533, 0x28FF5533, false));
                        } else if (chests && (be instanceof ChestBlockEntity || be instanceof BarrelBlockEntity)) {
                            CACHE.add(new MatchedBlock(pos.immutable(), 0xFFFFB830, 0x24FFB830, false));
                        } else if (skulls && be instanceof SkullBlockEntity) {
                            int accent = NecroTheme.getAccentBright();
                            CACHE.add(new MatchedBlock(pos.immutable(), accent, NecroTheme.withAlpha(accent, 0.25f), true));
                        }
                        if (CACHE.size() >= maxResults) return;
                    }
                }
            }
        }

        // 2. Volume scan for Titanium, Mithril, Gemstones, Levers, Mushrooms & Custom Blocks
        if (!needsBlockScan) return;

        BlockPos.MutableBlockPos mpos = new BlockPos.MutableBlockPos();
        int ox = origin.getX();
        int oy = origin.getY();
        int oz = origin.getZ();

        for (int dx = -radius; dx <= radius; dx++) {
            for (int dy = -rY; dy <= rY; dy++) {
                for (int dz = -radius; dz <= radius; dz++) {
                    mpos.set(ox + dx, oy + dy, oz + dz);
                    Block b = client.level.getBlockState(mpos).getBlock();
                    if (b == Blocks.AIR || b == Blocks.STONE || b == Blocks.DEEPSLATE || b == Blocks.BEDROCK) {
                        continue;
                    }

                    int col = classifyBlock(b, titanium, mithril, gemstones, levers, shrooms, customBlocks);
                    if (col != 0) {
                        CACHE.add(new MatchedBlock(mpos.immutable(), col, (col & 0x00FFFFFF) | 0x24000000, false));
                        if (CACHE.size() >= maxResults) return;
                    }
                }
            }
        }
    }

    private static int classifyBlock(
        Block b,
        boolean titanium, boolean mithril, boolean gemstones,
        boolean levers, boolean shrooms, Set<Block> customBlocks
    ) {
        if (!customBlocks.isEmpty() && customBlocks.contains(b)) {
            return 0xFF00FF88; // Bright custom-block emerald
        }
        if (titanium && b == Blocks.POLISHED_DIORITE) {
            return 0xFFE8FAFF; // Ice-white Titanium
        }
        if (mithril && isMithril(b)) {
            return 0xFF28E0D8; // Aqua Mithril
        }
        if (gemstones) {
            int g = gemstoneColor(b);
            if (g != 0) return g;
        }
        if (levers && (b == Blocks.LEVER || b == Blocks.STONE_BUTTON)) {
            return 0xFFFFE042; // Secret Lever/Button gold
        }
        if (shrooms && (b == Blocks.BROWN_MUSHROOM || b == Blocks.RED_MUSHROOM)) {
            return 0xFFB85CFF; // Glowing Mushroom purple
        }
        return 0;
    }

    private static boolean isMithril(Block b) {
        return b == Blocks.PRISMARINE
            || b == Blocks.PRISMARINE_BRICKS
            || b == Blocks.DARK_PRISMARINE
            || b == Blocks.WOOL.lightBlue()
            || b == Blocks.WOOL.gray()
            || b == Blocks.DYED_TERRACOTTA.cyan();
    }

    private static int gemstoneColor(Block b) {
        if (b == Blocks.STAINED_GLASS.red() || b == Blocks.STAINED_GLASS_PANE.red()) return 0xFFFF2438;           // Ruby
        if (b == Blocks.STAINED_GLASS.orange() || b == Blocks.STAINED_GLASS_PANE.orange()) return 0xFFFF8C24;     // Amber
        if (b == Blocks.STAINED_GLASS.yellow() || b == Blocks.STAINED_GLASS_PANE.yellow()) return 0xFFFFE02E;     // Topaz
        if (b == Blocks.STAINED_GLASS.lime() || b == Blocks.STAINED_GLASS_PANE.lime()) return 0xFF38FF58;         // Jade
        if (b == Blocks.STAINED_GLASS.lightBlue() || b == Blocks.STAINED_GLASS_PANE.lightBlue()) return 0xFF38D4FF; // Sapphire
        if (b == Blocks.STAINED_GLASS.purple() || b == Blocks.STAINED_GLASS_PANE.purple()) return 0xFFA84CFF;     // Amethyst
        if (b == Blocks.STAINED_GLASS.magenta() || b == Blocks.STAINED_GLASS_PANE.magenta()) return 0xFFFF4CD8;   // Jasper
        if (b == Blocks.STAINED_GLASS.white() || b == Blocks.STAINED_GLASS_PANE.white()) return 0xFFF2F8FF;       // Opal
        if (b == Blocks.STAINED_GLASS.blue() || b == Blocks.STAINED_GLASS_PANE.blue()) return 0xFF3B82FF;         // Aquamarine
        if (b == Blocks.STAINED_GLASS.green() || b == Blocks.STAINED_GLASS_PANE.green()) return 0xFF2ECC40;       // Peridot
        if (b == Blocks.STAINED_GLASS.brown() || b == Blocks.STAINED_GLASS_PANE.brown()) return 0xFFC68642;       // Citrine
        if (b == Blocks.STAINED_GLASS.black() || b == Blocks.STAINED_GLASS_PANE.black()) return 0xFF8892A0;       // Onyx
        return 0;
    }

    public static void render(Minecraft client) {
        ModuleManager mm = ModuleManager.getInstance();
        if (!mm.blockEsp.isEnabled() || client.player == null || client.level == null || CACHE.isEmpty()) {
            return;
        }

        boolean tracers = mm.blockEspTracers.getValue();
        float partialTick = client.getDeltaTracker().getGameTimeDeltaPartialTick(true);
        Vec3 camOrigin = client.player.getEyePosition(partialTick)
            .add(client.player.getViewVector(partialTick).scale(1.2));

        for (MatchedBlock mb : CACHE) {
            BlockPos pos = mb.pos();
            AABB box = mb.isSkull()
                ? new AABB(pos.getX() + 0.22, pos.getY(), pos.getZ() + 0.22, pos.getX() + 0.78, pos.getY() + 0.55, pos.getZ() + 0.78)
                : new AABB(pos).deflate(0.04);

            Gizmos.cuboid(box, GizmoStyle.strokeAndFill(mb.strokeColor(), 1.9f, mb.fillColor())).setAlwaysOnTop();
            if (tracers) {
                Gizmos.line(camOrigin, box.getCenter(), NecroTheme.withAlpha(mb.strokeColor(), 0.65f), 1.2f).setAlwaysOnTop();
            }
        }
    }
}
