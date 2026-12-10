package com.necroclient.illegalmap;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.MapItem;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.TrappedChestBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.saveddata.maps.MapItemSavedData;
import net.minecraft.world.scores.DisplaySlot;
import net.minecraft.world.scores.Objective;
import net.minecraft.world.scores.PlayerScoreEntry;
import net.minecraft.world.scores.PlayerTeam;
import net.minecraft.world.scores.Scoreboard;

import java.util.Locale;

/**
 * Standalone Hypixel SkyBlock IllegalMap Scanner with exact 3-depth doorway geometry
 * verification (eliminating phantom doors) + exact RoomCoreDatabase hashing + Slot-8
 * Magical Map fusion.
 */
public final class IllegalMapScanner {
    public static final int GRID_SIZE = 6;
    public static final int ORIGIN_X = -185;
    public static final int ORIGIN_Z = -185;
    public static final int ROOM_STRIDE = 32;

    public enum RoomType {
        UNKNOWN,
        NORMAL,
        SPAWN,
        BLOOD,
        FAIRY,
        TRAP,
        PUZZLE,
        MINIBOSS
    }

    public enum DoorType {
        NONE,
        NORMAL,
        WITHER,
        BLOOD
    }

    public enum Checkmark {
        NONE,
        WHITE,
        GREEN,
        FAILED
    }

    public static final class RoomCell {
        public boolean loaded;
        public boolean exists;
        public boolean visited;
        public boolean openedOnMap;
        public int roofY = -1;
        public RoomType type = RoomType.UNKNOWN;
        public Checkmark checkmark = Checkmark.NONE;
        public String label = "";
        public int maxSecrets;
        public boolean coreMatched;
        public boolean hasMimic;
        public boolean mergeRight;
        public boolean mergeDown;
    }

    private static final RoomCell[][] GRID = new RoomCell[GRID_SIZE][GRID_SIZE];
    private static final DoorType[][] H_DOORS = new DoorType[GRID_SIZE - 1][GRID_SIZE];
    private static final DoorType[][] V_DOORS = new DoorType[GRID_SIZE][GRID_SIZE - 1];

    private static boolean inDungeon;
    private static ClientLevel lastLevel;
    private static int tickCounter;
    private static boolean mimicDetected;

    static {
        reset();
    }

    private IllegalMapScanner() {}

    public static void reset() {
        for (int x = 0; x < GRID_SIZE; x++) {
            for (int z = 0; z < GRID_SIZE; z++) {
                GRID[x][z] = new RoomCell();
                if (x < GRID_SIZE - 1) H_DOORS[x][z] = DoorType.NONE;
                if (z < GRID_SIZE - 1) V_DOORS[x][z] = DoorType.NONE;
            }
        }
        mimicDetected = false;
    }

    public static RoomCell getCell(int gx, int gz) {
        return GRID[gx][gz];
    }

    public static DoorType getHorizontalDoor(int gx, int gz) {
        return H_DOORS[gx][gz];
    }

    public static DoorType getVerticalDoor(int gx, int gz) {
        return V_DOORS[gx][gz];
    }

    public static boolean isInDungeon() {
        return inDungeon;
    }

    public static boolean isMimicDetected() {
        return mimicDetected;
    }

    public static void tick(Minecraft client) {
        if (client == null || client.level == null || client.player == null) {
            if (inDungeon) reset();
            inDungeon = false;
            lastLevel = null;
            return;
        }
        if (client.level != lastLevel) {
            lastLevel = client.level;
            reset();
        }
        tickCounter++;
        if (tickCounter % 4 != 0) {
            return;
        }

        boolean nowInDungeon = detectDungeon(client);
        if (!nowInDungeon && inDungeon) {
            reset();
        }
        inDungeon = nowInDungeon;
        if (!inDungeon) {
            return;
        }

        markVisitedRooms(client.level);
        readHotbarDungeonMap(client);
        scanLoadedDungeon(client.level);
    }

    private static void markVisitedRooms(ClientLevel level) {
        for (Player p : level.players()) {
            int gx = (int) Math.round((p.getX() - ORIGIN_X) / (double) ROOM_STRIDE);
            int gz = (int) Math.round((p.getZ() - ORIGIN_Z) / (double) ROOM_STRIDE);
            if (gx >= 0 && gx < GRID_SIZE && gz >= 0 && gz < GRID_SIZE) {
                GRID[gx][gz].visited = true;
            }
        }
    }

    private static void readHotbarDungeonMap(Minecraft client) {
        ItemStack mapStack = client.player.getInventory().getItem(8);
        if (mapStack.isEmpty()) return;
        String stackName = strip(mapStack.getHoverName().getString()).toLowerCase(Locale.ROOT);
        if (!stackName.contains("magical map")) return;

        MapItemSavedData data = MapItem.getSavedData(mapStack, client.level);
        if (data == null || data.colors == null || data.colors.length < 128 * 128) return;
        byte[] colors = data.colors;

        int spawnX = -1, spawnY = -1;
        outer:
        for (int y = 0; y < 128; y++) {
            int row = y * 128;
            for (int x = 0; x < 128; x++) {
                if ((colors[row + x] & 0xFF) == 30) {
                    int w = 0;
                    while (x + w < 128 && (colors[row + x + w] & 0xFF) == 30) w++;
                    if (w >= 14 && w <= 20) {
                        spawnX = x;
                        spawnY = y;
                        break outer;
                    }
                }
            }
        }
        if (spawnX < 0) return;

        int roomPx = 0;
        while (spawnX + roomPx < 128 && (colors[spawnY * 128 + spawnX + roomPx] & 0xFF) == 30) {
            roomPx++;
        }
        if (roomPx < 14 || roomPx > 20) roomPx = 16;
        int stride = roomPx + 4;
        int startX = spawnX % stride;
        int startY = spawnY % stride;

        for (int gx = 0; gx < GRID_SIZE; gx++) {
            for (int gz = 0; gz < GRID_SIZE; gz++) {
                int rx = startX + gx * stride;
                int ry = startY + gz * stride;
                if (rx + roomPx >= 128 || ry + roomPx >= 128) continue;

                int cornerColor = colors[(ry + 2) * 128 + (rx + 2)] & 0xFF;
                if (cornerColor == 0) continue;

                RoomCell cell = GRID[gx][gz];
                RoomType mapType = mapColorToRoomType(cornerColor);
                if (mapType != RoomType.UNKNOWN) {
                    cell.loaded = true;
                    cell.exists = true;
                    cell.openedOnMap = true;
                    cell.type = mapType;
                    if (cell.label.isEmpty() && mapType != RoomType.NORMAL) {
                        cell.label = defaultLabelFor(mapType);
                    }
                } else if (cornerColor == 85) {
                    cell.loaded = true;
                    cell.exists = true;
                }

                // Checkmark detection at room center
                int greenPx = 0, whitePx = 0, redPx = 0;
                int cx = rx + roomPx / 2;
                int cy = ry + roomPx / 2;
                for (int dy = -3; dy <= 3; dy++) {
                    for (int dx = -3; dx <= 3; dx++) {
                        int c = colors[(cy + dy) * 128 + (cx + dx)] & 0xFF;
                        if (c == 30) greenPx++;
                        else if (c == 34) whitePx++;
                        else if (c == 18) redPx++;
                    }
                }
                if (greenPx >= 4 && cell.type != RoomType.SPAWN) {
                    cell.checkmark = Checkmark.GREEN;
                } else if (whitePx >= 4) {
                    cell.checkmark = Checkmark.WHITE;
                } else if (redPx >= 4 && cell.type != RoomType.BLOOD) {
                    cell.checkmark = Checkmark.FAILED;
                }

                // Consensus door & merge detection from 4px gap on the Magical Map
                if (gx < GRID_SIZE - 1 && rx + roomPx + 3 < 128) {
                    int midX = rx + roomPx + 1;
                    int edgeTop = colors[(ry + 2) * 128 + midX] & 0xFF;
                    int edgeBot = colors[(ry + roomPx - 3) * 128 + midX] & 0xFF;
                    if (edgeTop == cornerColor && edgeBot == cornerColor && isRoomMapColor(cornerColor)) {
                        cell.mergeRight = true;
                        H_DOORS[gx][gz] = DoorType.NONE;
                    } else {
                        cell.mergeRight = false;
                        H_DOORS[gx][gz] = sampleMapDoor(colors, rx + roomPx + 1, ry + roomPx / 2, true);
                    }
                }
                if (gz < GRID_SIZE - 1 && ry + roomPx + 3 < 128) {
                    int midY = ry + roomPx + 1;
                    int edgeLeft = colors[midY * 128 + (rx + 2)] & 0xFF;
                    int edgeRight = colors[midY * 128 + (rx + roomPx - 3)] & 0xFF;
                    if (edgeLeft == cornerColor && edgeRight == cornerColor && isRoomMapColor(cornerColor)) {
                        cell.mergeDown = true;
                        V_DOORS[gx][gz] = DoorType.NONE;
                    } else {
                        cell.mergeDown = false;
                        V_DOORS[gx][gz] = sampleMapDoor(colors, rx + roomPx / 2, ry + roomPx + 1, false);
                    }
                }
            }
        }
    }

    /**
     * Requires consensus across the 3x2 center pixels of the 4px map gap so player markers
     * or background noise never create phantom doors.
     */
    private static DoorType sampleMapDoor(byte[] colors, int mx, int my, boolean horizontal) {
        int wither = 0, blood = 0, normal = 0;
        for (int a = -1; a <= 1; a++) {
            for (int b = 0; b <= 1; b++) {
                int x = horizontal ? (mx + b) : (mx + a);
                int y = horizontal ? (my + a) : (my + b);
                if (x < 0 || x >= 128 || y < 0 || y >= 128) continue;
                int c = colors[y * 128 + x] & 0xFF;
                if (c == 119) wither++;
                else if (c == 18) blood++;
                else if (isRoomMapColor(c)) normal++;
            }
        }
        if (blood >= 3) return DoorType.BLOOD;
        if (wither >= 3) return DoorType.WITHER;
        if (normal >= 3) return DoorType.NORMAL;
        return DoorType.NONE;
    }

    private static boolean isRoomMapColor(int c) {
        if (c == 0) return false;
        if (c == 63 || c == 62 || c == 72 || c == 85 || c == 30 || c == 18 || c == 82 || c == 66 || c == 74) {
            return true;
        }
        int base = c >> 2;
        return base == 7 || base == 4 || base == 20 || base == 16 || base == 18 || base == 10 || base == 34;
    }

    private static RoomType mapColorToRoomType(int c) {
        if (c == 85) return RoomType.UNKNOWN;
        if (c == 63 || c == 72) return RoomType.NORMAL;
        if (c == 62) return RoomType.TRAP;
        int base = c >> 2;
        return switch (base) {
            case 7 -> RoomType.SPAWN;
            case 4 -> RoomType.BLOOD;
            case 20 -> RoomType.FAIRY;
            case 16 -> RoomType.PUZZLE;
            case 18 -> RoomType.MINIBOSS;
            case 10, 34 -> RoomType.NORMAL;
            default -> RoomType.UNKNOWN;
        };
    }

    private static String defaultLabelFor(RoomType t) {
        return switch (t) {
            case SPAWN -> "Spawn";
            case BLOOD -> "Blood";
            case FAIRY -> "Fairy";
            case TRAP -> "Trap";
            case PUZZLE -> "Puz";
            case MINIBOSS -> "Mini";
            default -> "";
        };
    }

    private static boolean detectDungeon(Minecraft client) {
        ClientLevel level = client.level;
        if (level == null) return false;

        Scoreboard sb = level.getScoreboard();
        Objective sidebar = sb.getDisplayObjective(DisplaySlot.SIDEBAR);
        if (sidebar != null) {
            String title = strip(sidebar.getDisplayName().getString()).toLowerCase(Locale.ROOT);
            if (title.contains("catacombs") || title.contains("dungeon")) return true;
            for (PlayerScoreEntry entry : sb.listPlayerScores(sidebar)) {
                String lower = extractScoreboardLine(sb, entry).toLowerCase(Locale.ROOT);
                if (lower.contains("the catacombs") || lower.contains("catacombs (") || lower.contains("cleared:") || lower.contains("time elapsed:")) {
                    return true;
                }
            }
        }

        ClientPacketListener conn = client.getConnection();
        if (conn != null) {
            for (PlayerInfo info : conn.getListedOnlinePlayers()) {
                Component disp = info.getTabListDisplayName();
                if (disp == null) continue;
                String line = strip(disp.getString()).toLowerCase(Locale.ROOT);
                if (line.contains("dungeon: catacombs") || line.contains("area: catacombs")) {
                    return true;
                }
            }
        }
        return false;
    }

    private static String extractScoreboardLine(Scoreboard sb, PlayerScoreEntry entry) {
        if (entry.display() != null) return strip(entry.display().getString());
        PlayerTeam team = sb.getPlayersTeam(entry.owner());
        return strip(PlayerTeam.formatNameForTeam(team, entry.ownerName()).getString());
    }

    private static String strip(String s) {
        return s == null ? "" : s.replaceAll("§.", "").trim();
    }

    private static void scanLoadedDungeon(ClientLevel level) {
        boolean mimic = false;

        // 1. Scan loaded rooms using exact RoomCoreDatabase hash first
        for (int gx = 0; gx < GRID_SIZE; gx++) {
            for (int gz = 0; gz < GRID_SIZE; gz++) {
                int cx = ORIGIN_X + gx * ROOM_STRIDE;
                int cz = ORIGIN_Z + gz * ROOM_STRIDE;
                RoomCell cell = GRID[gx][gz];

                LevelChunk chunk = level.getChunkSource().getChunk(cx >> 4, cz >> 4, ChunkStatus.FULL, false);
                if (chunk == null) continue;
                cell.loaded = true;

                int roofY = findRoofY(level, cx, cz);
                if (roofY < 64) continue;
                cell.exists = true;
                cell.roofY = roofY;

                if (!cell.coreMatched) {
                    RoomCoreDatabase.RoomInfo info = RoomCoreDatabase.identify(level, cx, cz);
                    if (info != null) {
                        cell.coreMatched = true;
                        cell.type = info.type();
                        cell.maxSecrets = info.maxSecrets();
                        if (!info.shortLabel().isEmpty()) {
                            cell.label = info.shortLabel();
                        }
                    }
                }

                if (!cell.coreMatched && (!cell.openedOnMap || cell.type == RoomType.UNKNOWN || cell.type == RoomType.PUZZLE)) {
                    classifyRoom(level, cell, cx, cz, roofY);
                }
                checkMimic(level, cell, cx, cz);
                if (cell.hasMimic) mimic = true;
            }
        }

        // 2. Scan merges & doors using strict 3-depth doorway geometry (eliminating phantom doors!)
        for (int gx = 0; gx < GRID_SIZE; gx++) {
            for (int gz = 0; gz < GRID_SIZE; gz++) {
                RoomCell a = GRID[gx][gz];
                if (!a.exists) continue;
                int cx = ORIGIN_X + gx * ROOM_STRIDE;
                int cz = ORIGIN_Z + gz * ROOM_STRIDE;

                if (gx < GRID_SIZE - 1) {
                    RoomCell b = GRID[gx + 1][gz];
                    if (b.exists && (!a.openedOnMap || !b.openedOnMap)) {
                        int mx = cx + ROOM_STRIDE / 2;
                        if (level.getChunkSource().getChunk(mx >> 4, cz >> 4, ChunkStatus.FULL, false) != null) {
                            boolean merged = isMergedByRoof(level, mx, cz, a.roofY, b.roofY, true);
                            a.mergeRight = merged;
                            H_DOORS[gx][gz] = merged ? DoorType.NONE : classifyDoorStrict(level, mx, cz, true);
                        }
                    }
                }
                if (gz < GRID_SIZE - 1) {
                    RoomCell b = GRID[gx][gz + 1];
                    if (b.exists && (!a.openedOnMap || !b.openedOnMap)) {
                        int mz = cz + ROOM_STRIDE / 2;
                        if (level.getChunkSource().getChunk(cx >> 4, mz >> 4, ChunkStatus.FULL, false) != null) {
                            boolean merged = isMergedByRoof(level, cx, mz, a.roofY, b.roofY, false);
                            a.mergeDown = merged;
                            V_DOORS[gx][gz] = merged ? DoorType.NONE : classifyDoorStrict(level, cx, mz, false);
                        }
                    }
                }
            }
        }

        // 3. Propagate Blood Room directly from any detected Red Blood Door
        for (int gx = 0; gx < GRID_SIZE; gx++) {
            for (int gz = 0; gz < GRID_SIZE; gz++) {
                if (gx < GRID_SIZE - 1 && H_DOORS[gx][gz] == DoorType.BLOOD) {
                    markBloodNeighbor(GRID[gx][gz], GRID[gx + 1][gz]);
                }
                if (gz < GRID_SIZE - 1 && V_DOORS[gx][gz] == DoorType.BLOOD) {
                    markBloodNeighbor(GRID[gx][gz], GRID[gx][gz + 1]);
                }
            }
        }

        mimicDetected = mimic;
    }

    private static void markBloodNeighbor(RoomCell a, RoomCell b) {
        boolean aMerged = a.mergeRight || a.mergeDown;
        boolean bMerged = b.mergeRight || b.mergeDown;
        if (a.type == RoomType.BLOOD || b.type == RoomType.BLOOD) return;
        if (a.type == RoomType.FAIRY || a.type == RoomType.SPAWN || aMerged) {
            b.type = RoomType.BLOOD;
            b.label = "Blood";
        } else if (b.type == RoomType.FAIRY || b.type == RoomType.SPAWN || bMerged) {
            a.type = RoomType.BLOOD;
            a.label = "Blood";
        } else if (!b.visited) {
            b.type = RoomType.BLOOD;
            b.label = "Blood";
        } else {
            a.type = RoomType.BLOOD;
            a.label = "Blood";
        }
    }

    private static int findRoofY(ClientLevel level, int cx, int cz) {
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int y = 140; y >= 64; y--) {
            pos.set(cx, y, cz);
            if (!level.getBlockState(pos).isAir()) {
                return y;
            }
        }
        return -1;
    }

    private static boolean isMergedByRoof(ClientLevel level, int mx, int mz, int roofA, int roofB, boolean xAxis) {
        if (roofA < 64 || roofB < 64) return false;
        if (Math.abs(roofA - roofB) > 2) return false;

        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int y = 69; y <= 72; y++) {
            pos.set(mx, y, mz);
            Block b = level.getBlockState(pos).getBlock();
            if (b == Blocks.COAL_BLOCK || b == Blocks.DYED_TERRACOTTA.red()) {
                return false;
            }
        }

        int solidRoof = 0;
        int checkY = Math.min(roofA, roofB);
        for (int off = -10; off <= 10; off += 2) {
            if (Math.abs(off) <= 3) continue;
            int bx = xAxis ? mx : mx + off;
            int bz = xAxis ? mz + off : mz;
            boolean hasSolid = false;
            for (int dy = -1; dy <= 1; dy++) {
                pos.set(bx, checkY + dy, bz);
                if (!level.getBlockState(pos).isAir()) {
                    hasSolid = true;
                    break;
                }
            }
            if (hasSolid) solidRoof++;
        }
        return solidRoof >= 5;
    }

    /**
     * Strict 3-depth Hypixel doorway verification:
     * Every real dungeon door has:
     * - Solid floor at y=68 under (mx, mz)
     * - Solid frame pillars at +/-2 perpendicular to the passage at y=70
     * - Solid lintel/archway above at y=73 or y=74
     * - Either COAL_BLOCK (Wither), RED_TERRACOTTA (Blood), OR open AIR through ALL 3 depth blocks
     *   (-1, 0, +1 along the passage axis) at y=70 and y=71 (prevents 1-block void seam false positives!)
     */
    private static DoorType classifyDoorStrict(ClientLevel level, int mx, int mz, boolean xAxis) {
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();

        // 1. Check solid floor at y=68
        pos.set(mx, 68, mz);
        if (level.getBlockState(pos).isAir()) {
            return DoorType.NONE;
        }

        // 2. Check solid frame pillars at +/- 2 perpendicular to door passage at y=70
        int px1 = xAxis ? mx : mx - 2;
        int pz1 = xAxis ? mz - 2 : mz;
        int px2 = xAxis ? mx : mx + 2;
        int pz2 = xAxis ? mz + 2 : mz;
        pos.set(px1, 70, pz1);
        boolean pillar1 = !level.getBlockState(pos).isAir();
        pos.set(px2, 70, pz2);
        boolean pillar2 = !level.getBlockState(pos).isAir();
        if (!pillar1 || !pillar2) {
            return DoorType.NONE;
        }

        // 3. Check Wither (COAL_BLOCK) or Blood (RED_TERRACOTTA) door fill at center y=69..72
        int witherBlocks = 0;
        int bloodBlocks = 0;
        for (int y = 69; y <= 72; y++) {
            pos.set(mx, y, mz);
            Block b = level.getBlockState(pos).getBlock();
            if (b == Blocks.COAL_BLOCK) witherBlocks++;
            else if (b == Blocks.DYED_TERRACOTTA.red()) bloodBlocks++;
        }
        if (bloodBlocks >= 2) return DoorType.BLOOD;
        if (witherBlocks >= 2) return DoorType.WITHER;

        // 4. Check lintel above doorway at y=73 or y=74
        pos.set(mx, 73, mz);
        boolean lintel = !level.getBlockState(pos).isAir();
        if (!lintel) {
            pos.set(mx, 74, mz);
            lintel = !level.getBlockState(pos).isAir();
        }
        if (!lintel) {
            return DoorType.NONE;
        }

        // 5. Verify passable AIR through ALL 3 depth blocks (-1, 0, +1 along passage) at y=70 & y=71
        for (int d = -1; d <= 1; d++) {
            int dx = xAxis ? mx + d : mx;
            int dz = xAxis ? mz : mz + d;
            pos.set(dx, 70, dz);
            if (!level.getBlockState(pos).isAir()) return DoorType.NONE;
            pos.set(dx, 71, dz);
            if (!level.getBlockState(pos).isAir()) return DoorType.NONE;
        }
        return DoorType.NORMAL;
    }

    private static void classifyRoom(ClientLevel level, RoomCell cell, int cx, int cz, int roofY) {
        int red = 0, pink = 0, purple = 0, gold = 0;
        int tntOrTrap = 0, ice = 0, water = 0, seaLantern = 0, books = 0, ironBars = 0, ironBlock = 0, endPortal = 0, beaconOrEmerald = 0;
        int lava = 0, prismarine = 0, planks = 0, piston = 0, leverOrBtn = 0;

        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        int maxY = Math.min(118, roofY);
        for (int dx = -13; dx <= 13; dx += 2) {
            for (int dz = -13; dz <= 13; dz += 2) {
                for (int y = 66; y <= maxY; y += 3) {
                    pos.set(cx + dx, y, cz + dz);
                    BlockState st = level.getBlockState(pos);
                    if (st.isAir()) continue;
                    Block b = st.getBlock();

                    if (b == Blocks.DYED_TERRACOTTA.red() || b == Blocks.REDSTONE_BLOCK || b == Blocks.WOOL.red() || b == Blocks.NETHERRACK) red++;
                    else if (b == Blocks.EMERALD_BLOCK || b == Blocks.BEACON) beaconOrEmerald++;
                    else if (b == Blocks.DYED_TERRACOTTA.pink() || b == Blocks.STAINED_GLASS.pink() || b == Blocks.WOOL.pink()) pink++;
                    else if (b == Blocks.DYED_TERRACOTTA.purple() || b == Blocks.DYED_TERRACOTTA.magenta() || b == Blocks.WOOL.purple()) purple++;
                    else if (b == Blocks.GOLD_BLOCK || b == Blocks.DYED_TERRACOTTA.yellow()) gold++;
                    else if (b == Blocks.TNT || b == Blocks.TRIPWIRE_HOOK || b == Blocks.DISPENSER) tntOrTrap++;
                    else if (b == Blocks.STICKY_PISTON || b == Blocks.PISTON) piston++;
                    else if (b == Blocks.ICE || b == Blocks.PACKED_ICE || b == Blocks.BLUE_ICE) ice++;
                    else if (b == Blocks.WATER) water++;
                    else if (b == Blocks.LAVA) lava++;
                    else if (b == Blocks.SEA_LANTERN) seaLantern++;
                    else if (b == Blocks.PRISMARINE || b == Blocks.DARK_PRISMARINE || b == Blocks.PRISMARINE_BRICKS) prismarine++;
                    else if (b == Blocks.BOOKSHELF || b == Blocks.LECTERN) books++;
                    else if (b == Blocks.IRON_BARS) ironBars++;
                    else if (b == Blocks.IRON_BLOCK) ironBlock++;
                    else if (b == Blocks.END_PORTAL_FRAME) endPortal++;
                    else if (b == Blocks.OAK_PLANKS || b == Blocks.SPRUCE_PLANKS) planks++;
                    else if (b == Blocks.LEVER || b == Blocks.STONE_BUTTON) leverOrBtn++;
                }
            }
        }

        if (cell.type == RoomType.PUZZLE) {
            cell.label = refinePuzzleLabel(ice, books, water, ironBars, ironBlock, endPortal, seaLantern, planks);
            return;
        }
        if (cell.type == RoomType.BLOOD) {
            cell.label = "Blood";
            return;
        }

        boolean isPuzzle = purple >= 3
            || ice >= 5
            || endPortal >= 2
            || books >= 5
            || (water >= 8 && (piston >= 1 || leverOrBtn >= 1))
            || (ironBars >= 8 && lava >= 1)
            || (ironBlock >= 5 && leverOrBtn >= 1)
            || (seaLantern >= 4 && prismarine >= 4);

        if (pink >= 6) {
            cell.type = RoomType.FAIRY;
            cell.label = "Fairy";
        } else if (beaconOrEmerald >= 1) {
            cell.type = RoomType.SPAWN;
            cell.label = "Spawn";
        } else if (gold >= 4) {
            cell.type = RoomType.MINIBOSS;
            cell.label = "Mini";
        } else if (tntOrTrap >= 5) {
            cell.type = RoomType.TRAP;
            cell.label = "Trap";
        } else if (isPuzzle) {
            cell.type = RoomType.PUZZLE;
            cell.label = refinePuzzleLabel(ice, books, water, ironBars, ironBlock, endPortal, seaLantern, planks);
        } else if (red >= 18) {
            cell.type = RoomType.BLOOD;
            cell.label = "Blood";
        } else if (cell.type == RoomType.UNKNOWN) {
            cell.type = RoomType.NORMAL;
            cell.label = "";
        }
    }

    private static String refinePuzzleLabel(int ice, int books, int water, int ironBars, int ironBlock, int endPortal, int seaLantern, int planks) {
        if (endPortal >= 2) return "TP";
        if (ice >= 5) return "Ice";
        if (books >= 5) return "Quiz";
        if (water >= 8) return "Water";
        if (ironBars >= 8) return "Blaze";
        if (ironBlock >= 5) return "TTT";
        if (seaLantern >= 4) return "Crpr";
        if (planks >= 20) return "Bldr";
        return "Puz";
    }

    private static void checkMimic(ClientLevel level, RoomCell cell, int cx, int cz) {
        if (cell.type == RoomType.TRAP) return;
        int minCx = (cx - 15) >> 4;
        int maxCx = (cx + 15) >> 4;
        int minCz = (cz - 15) >> 4;
        int maxCz = (cz + 15) >> 4;

        for (int chunkX = minCx; chunkX <= maxCx; chunkX++) {
            for (int chunkZ = minCz; chunkZ <= maxCz; chunkZ++) {
                LevelChunk chunk = level.getChunkSource().getChunk(chunkX, chunkZ, ChunkStatus.FULL, false);
                if (chunk == null) continue;
                for (BlockEntity be : chunk.getBlockEntities().values()) {
                    if (be instanceof TrappedChestBlockEntity) {
                        BlockPos bp = be.getBlockPos();
                        if (Math.abs(bp.getX() - cx) <= 15 && Math.abs(bp.getZ() - cz) <= 15) {
                            cell.hasMimic = true;
                            return;
                        }
                    }
                }
            }
        }
    }
}
