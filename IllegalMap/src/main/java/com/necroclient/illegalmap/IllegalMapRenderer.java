package com.necroclient.illegalmap;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.world.entity.player.Player;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.Queue;

/**
 * Clean, classic SkyBlock dungeon map renderer (works both standalone and hooked into NecroClient).
 * 100% Native Vulkan + OpenGL via GuiGraphicsExtractor.
 */
public final class IllegalMapRenderer {
    private IllegalMapRenderer() {}

    public static int computeBoxSize(double scale) {
        int cellSize = (int) Math.round(18 * scale);
        int gap = Math.max(3, (int) Math.round(4 * scale));
        int pad = 6;
        int gridPx = IllegalMapScanner.GRID_SIZE * cellSize + (IllegalMapScanner.GRID_SIZE - 1) * gap;
        return gridPx + pad * 2;
    }

    public static void render(
        GuiGraphicsExtractor g, Minecraft client,
        int x0, int y0, double scale,
        boolean showLabels, boolean showPlayers, boolean alwaysShow
    ) {
        if (client.player == null || client.level == null) return;
        if (!IllegalMapScanner.isInDungeon() && !alwaysShow) return;

        int cellSize = (int) Math.round(18 * scale);
        int gap = Math.max(3, (int) Math.round(4 * scale));
        int stride = cellSize + gap;
        int pad = 6;
        int gridPx = IllegalMapScanner.GRID_SIZE * cellSize + (IllegalMapScanner.GRID_SIZE - 1) * gap;
        int boxW = gridPx + pad * 2;
        int boxH = gridPx + pad * 2;

        // Solid dark backdrop
        g.fill(x0, y0, x0 + boxW, y0 + boxH, 0xEE101010);

        int gx0 = x0 + pad;
        int gy0 = y0 + pad;

        // 0. Pre-compute connected room groups so checkmark & opened state apply uniformly
        IllegalMapScanner.Checkmark[][] groupChecks = new IllegalMapScanner.Checkmark[IllegalMapScanner.GRID_SIZE][IllegalMapScanner.GRID_SIZE];
        boolean[][] groupOpened = new boolean[IllegalMapScanner.GRID_SIZE][IllegalMapScanner.GRID_SIZE];
        List<List<int[]>> allGroups = new ArrayList<>();
        boolean[][] seenPre = new boolean[IllegalMapScanner.GRID_SIZE][IllegalMapScanner.GRID_SIZE];
        for (int gx = 0; gx < IllegalMapScanner.GRID_SIZE; gx++) {
            for (int gz = 0; gz < IllegalMapScanner.GRID_SIZE; gz++) {
                if (seenPre[gx][gz] || !IllegalMapScanner.getCell(gx, gz).exists) continue;
                List<int[]> group = collectRoomGroup(gx, gz, seenPre);
                if (group.size() == 1 && gx == 5 && gz == 5
                    && IllegalMapScanner.getHorizontalDoor(4, 5) == IllegalMapScanner.DoorType.NONE
                    && IllegalMapScanner.getVerticalDoor(5, 4) == IllegalMapScanner.DoorType.NONE) {
                    continue;
                }
                allGroups.add(group);
                IllegalMapScanner.Checkmark bestCheck = IllegalMapScanner.Checkmark.NONE;
                boolean anyOpened = false;
                for (int[] c : group) {
                    IllegalMapScanner.RoomCell rc = IllegalMapScanner.getCell(c[0], c[1]);
                    if (rc.visited || rc.openedOnMap) anyOpened = true;
                    if (rc.checkmark == IllegalMapScanner.Checkmark.GREEN) bestCheck = IllegalMapScanner.Checkmark.GREEN;
                    else if (rc.checkmark == IllegalMapScanner.Checkmark.FAILED && bestCheck != IllegalMapScanner.Checkmark.GREEN) bestCheck = IllegalMapScanner.Checkmark.FAILED;
                    else if (rc.checkmark == IllegalMapScanner.Checkmark.WHITE && bestCheck == IllegalMapScanner.Checkmark.NONE) bestCheck = IllegalMapScanner.Checkmark.WHITE;
                }
                for (int[] c : group) {
                    groupChecks[c[0]][c[1]] = bestCheck;
                    groupOpened[c[0]][c[1]] = anyOpened;
                }
            }
        }

        // 1. Rooms & merged connectors (including 2x2 center fill)
        for (int gx = 0; gx < IllegalMapScanner.GRID_SIZE; gx++) {
            for (int gz = 0; gz < IllegalMapScanner.GRID_SIZE; gz++) {
                IllegalMapScanner.RoomCell cell = IllegalMapScanner.getCell(gx, gz);
                if (!cell.exists || groupChecks[gx][gz] == null) continue;

                int rx = gx0 + gx * stride;
                int ry = gy0 + gz * stride;
                int col = colorForRoom(cell.type, groupOpened[gx][gz], groupChecks[gx][gz]);

                g.fill(rx, ry, rx + cellSize, ry + cellSize, col);

                if (cell.mergeRight && gx + 1 < IllegalMapScanner.GRID_SIZE && groupChecks[gx + 1][gz] != null) {
                    g.fill(rx + cellSize, ry, rx + stride, ry + cellSize, col);
                }
                if (cell.mergeDown && gz + 1 < IllegalMapScanner.GRID_SIZE && groupChecks[gx][gz + 1] != null) {
                    g.fill(rx, ry + cellSize, rx + cellSize, ry + stride, col);
                }
                if (cell.mergeRight && cell.mergeDown
                    && gx + 1 < IllegalMapScanner.GRID_SIZE
                    && gz + 1 < IllegalMapScanner.GRID_SIZE
                    && IllegalMapScanner.getCell(gx + 1, gz).mergeDown
                    && IllegalMapScanner.getCell(gx, gz + 1).mergeRight) {
                    g.fill(rx + cellSize, ry + cellSize, rx + stride, ry + stride, col);
                }
            }
        }

        // 2. Doors (strictly verified, color-matched to special rooms, Black Wither, Red Blood)
        int doorLen = Math.max(5, cellSize / 3);
        int doorOff = (cellSize - doorLen) / 2;
        for (int gx = 0; gx < IllegalMapScanner.GRID_SIZE; gx++) {
            for (int gz = 0; gz < IllegalMapScanner.GRID_SIZE; gz++) {
                int rx = gx0 + gx * stride;
                int ry = gy0 + gz * stride;
                IllegalMapScanner.RoomCell a = IllegalMapScanner.getCell(gx, gz);

                if (gx < IllegalMapScanner.GRID_SIZE - 1) {
                    IllegalMapScanner.DoorType dt = IllegalMapScanner.getHorizontalDoor(gx, gz);
                    if (dt != IllegalMapScanner.DoorType.NONE && groupChecks[gx][gz] != null && groupChecks[gx + 1][gz] != null) {
                        IllegalMapScanner.RoomCell b = IllegalMapScanner.getCell(gx + 1, gz);
                        int col = colorForDoor(dt, a, b);
                        g.fill(rx + cellSize, ry + doorOff, rx + stride, ry + doorOff + doorLen, col);
                    }
                }
                if (gz < IllegalMapScanner.GRID_SIZE - 1) {
                    IllegalMapScanner.DoorType dt = IllegalMapScanner.getVerticalDoor(gx, gz);
                    if (dt != IllegalMapScanner.DoorType.NONE && groupChecks[gx][gz] != null && groupChecks[gx][gz + 1] != null) {
                        IllegalMapScanner.RoomCell b = IllegalMapScanner.getCell(gx, gz + 1);
                        int col = colorForDoor(dt, a, b);
                        g.fill(rx + doorOff, ry + cellSize, rx + doorOff + doorLen, ry + stride, col);
                    }
                }
            }
        }

        // 3. One crisp checkmark + puzzle name / maxSecrets per connected room group
        Font font = client.font;
        for (List<int[]> group : allGroups) {
            int gx = group.get(0)[0];
            int gz = group.get(0)[1];
            IllegalMapScanner.RoomCell root = IllegalMapScanner.getCell(gx, gz);

            int topGx = gx, topGz = gz;
            int sumX = 0, sumY = 0;
            boolean groupMimic = false;
            int groupMaxSecrets = 0;
            String groupLabel = "";
            IllegalMapScanner.Checkmark groupCheck = groupChecks[gx][gz];

            for (int[] coords : group) {
                if (coords[1] < topGz || (coords[1] == topGz && coords[0] < topGx)) {
                    topGx = coords[0];
                    topGz = coords[1];
                }
                sumX += gx0 + coords[0] * stride + cellSize / 2;
                sumY += gy0 + coords[1] * stride + cellSize / 2;
                IllegalMapScanner.RoomCell c = IllegalMapScanner.getCell(coords[0], coords[1]);
                if (c.hasMimic) groupMimic = true;
                if (c.maxSecrets > groupMaxSecrets) groupMaxSecrets = c.maxSecrets;
                if (groupLabel.isEmpty() && !c.label.isEmpty() && c.type == IllegalMapScanner.RoomType.PUZZLE) {
                    groupLabel = c.label;
                }
            }

            int cx = gx0 + topGx * stride + cellSize / 2;
            int cy = gy0 + topGz * stride + cellSize / 2;
            int midX = sumX / group.size();
            int midY = sumY / group.size();

            if (groupCheck != IllegalMapScanner.Checkmark.NONE) {
                drawCrispCheckmark(g, cx, cy, groupCheck);
            }

            if (showLabels) {
                if (root.type == IllegalMapScanner.RoomType.PUZZLE && !groupLabel.isEmpty()) {
                    int tw = font.width(groupLabel);
                    int ly = (groupCheck != IllegalMapScanner.Checkmark.NONE) ? (midY + 3) : (midY - 4);
                    g.text(font, groupLabel, midX - tw / 2, ly, 0xFFFFFFFF, true);
                } else if (root.type == IllegalMapScanner.RoomType.NORMAL && groupMaxSecrets > 0 && groupCheck != IllegalMapScanner.Checkmark.GREEN) {
                    String secStr = String.valueOf(groupMaxSecrets);
                    int tw = font.width(secStr);
                    g.text(font, secStr, midX - tw / 2, midY - 3, 0xFFE8F5EC, true);
                }
            }

            if (groupMimic) {
                g.text(font, "M", cx + cellSize / 2 - 6, cy - cellSize / 2 + 1, 0xFFFF2438, true);
            }
        }

        // 4. Real teammates only (zero fake blue NPC dots)
        if (showPlayers && IllegalMapScanner.isInDungeon()) {
            double mapMin = IllegalMapScanner.ORIGIN_X - IllegalMapScanner.ROOM_STRIDE / 2.0;
            double mapSpan = IllegalMapScanner.GRID_SIZE * IllegalMapScanner.ROOM_STRIDE;
            ClientPacketListener conn = client.getConnection();
            for (Player p : client.level.players()) {
                boolean isSelf = (p == client.player);
                if (!isSelf) {
                    if (p.getUUID().version() != 4) continue;
                    if (conn != null && conn.getPlayerInfo(p.getUUID()) == null) continue;
                    String pName = p.getName().getString();
                    if (pName.isEmpty() || pName.contains("[NPC]") || pName.startsWith("CIT-")) continue;
                }
                double nx = (p.getX() - mapMin) / mapSpan;
                double nz = (p.getZ() - mapMin) / mapSpan;
                if (nx < 0 || nx > 1 || nz < 0 || nz > 1) continue;
                int px = gx0 + (int) Math.round(nx * gridPx);
                int py = gy0 + (int) Math.round(nz * gridPx);
                int pCol = isSelf ? 0xFF00FF66 : 0xFF38E0FF;
                g.fill(px - 2, py - 2, px + 3, py + 3, 0xFF000000);
                g.fill(px - 1, py - 1, px + 2, py + 2, pCol);
            }
        }
    }

    private static List<int[]> collectRoomGroup(int sx, int sz, boolean[][] seen) {
        List<int[]> group = new ArrayList<>();
        Queue<int[]> q = new ArrayDeque<>();
        seen[sx][sz] = true;
        q.add(new int[]{sx, sz});

        while (!q.isEmpty()) {
            int[] cur = q.poll();
            int x = cur[0];
            int z = cur[1];
            group.add(cur);
            IllegalMapScanner.RoomCell c = IllegalMapScanner.getCell(x, z);

            if (c.mergeRight && x + 1 < IllegalMapScanner.GRID_SIZE && !seen[x + 1][z] && IllegalMapScanner.getCell(x + 1, z).exists) {
                seen[x + 1][z] = true;
                q.add(new int[]{x + 1, z});
            }
            if (x > 0 && !seen[x - 1][z] && IllegalMapScanner.getCell(x - 1, z).exists && IllegalMapScanner.getCell(x - 1, z).mergeRight) {
                seen[x - 1][z] = true;
                q.add(new int[]{x - 1, z});
            }
            if (c.mergeDown && z + 1 < IllegalMapScanner.GRID_SIZE && !seen[x][z + 1] && IllegalMapScanner.getCell(x, z + 1).exists) {
                seen[x][z + 1] = true;
                q.add(new int[]{x, z + 1});
            }
            if (z > 0 && !seen[x][z - 1] && IllegalMapScanner.getCell(x, z - 1).exists && IllegalMapScanner.getCell(x, z - 1).mergeDown) {
                seen[x][z - 1] = true;
                q.add(new int[]{x, z - 1});
            }
        }
        return group;
    }

    private static void drawCrispCheckmark(GuiGraphicsExtractor g, int cx, int cy, IllegalMapScanner.Checkmark cm) {
        if (cm == IllegalMapScanner.Checkmark.FAILED) {
            for (int i = -3; i <= 3; i++) {
                g.fill(cx + i, cy + i, cx + i + 2, cy + i + 2, 0xFFFF2438);
                g.fill(cx + i, cy - i, cx + i + 2, cy - i + 2, 0xFFFF2438);
            }
            return;
        }
        int col = (cm == IllegalMapScanner.Checkmark.GREEN) ? 0xFF008800 : 0xFFFFFFFF;
        g.fill(cx - 4, cy, cx - 2, cy + 2, col);
        g.fill(cx - 3, cy + 1, cx - 1, cy + 3, col);
        g.fill(cx - 2, cy + 2, cx, cy + 4, col);
        g.fill(cx - 1, cy + 1, cx + 1, cy + 3, col);
        g.fill(cx, cy, cx + 2, cy + 2, col);
        g.fill(cx + 1, cy - 1, cx + 3, cy + 1, col);
        g.fill(cx + 2, cy - 2, cx + 4, cy, col);
        g.fill(cx + 3, cy - 3, cx + 5, cy - 1, col);
    }

    private static int colorForRoom(IllegalMapScanner.RoomType type, boolean opened, IllegalMapScanner.Checkmark cm) {
        if (type == IllegalMapScanner.RoomType.NORMAL) {
            if (cm == IllegalMapScanner.Checkmark.GREEN) return 0xFF1EA83C;
            if (cm == IllegalMapScanner.Checkmark.WHITE) return 0xFF2D7A3E;
        }
        int rgb = switch (type) {
            case SPAWN -> 0x007C00;
            case BLOOD -> 0xFF0000;
            case FAIRY -> 0xF279A6;
            case TRAP -> 0xD97B29;
            case PUZZLE -> 0xB04CE6;
            case MINIBOSS -> 0xE6E63A;
            case NORMAL -> 0x6B3E16;
            case UNKNOWN -> 0x424242;
        };
        if (!opened && type != IllegalMapScanner.RoomType.UNKNOWN) {
            int r = ((rgb >> 16) & 0xFF) * 80 / 100;
            int gr = ((rgb >> 8) & 0xFF) * 80 / 100;
            int b = (rgb & 0xFF) * 80 / 100;
            return 0xFF000000 | (r << 16) | (gr << 8) | b;
        }
        return 0xFF000000 | rgb;
    }

    private static int colorForDoor(IllegalMapScanner.DoorType dt, IllegalMapScanner.RoomCell a, IllegalMapScanner.RoomCell b) {
        if (dt == IllegalMapScanner.DoorType.WITHER) return 0xFF141414;
        if (dt == IllegalMapScanner.DoorType.BLOOD) return 0xFFFF0000;
        if (a != null && a.type != IllegalMapScanner.RoomType.NORMAL && a.type != IllegalMapScanner.RoomType.UNKNOWN && a.type != IllegalMapScanner.RoomType.SPAWN) {
            return colorForRoom(a.type, a.visited || a.openedOnMap, a.checkmark);
        }
        if (b != null && b.type != IllegalMapScanner.RoomType.NORMAL && b.type != IllegalMapScanner.RoomType.UNKNOWN && b.type != IllegalMapScanner.RoomType.SPAWN) {
            return colorForRoom(b.type, b.visited || b.openedOnMap, b.checkmark);
        }
        return 0xFF6B3E16;
    }
}
