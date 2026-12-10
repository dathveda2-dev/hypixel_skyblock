package com.scriptworks.skyblock;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.scores.DisplaySlot;
import net.minecraft.world.scores.Objective;
import net.minecraft.world.scores.PlayerScoreEntry;
import net.minecraft.world.scores.PlayerTeam;
import net.minecraft.world.scores.Scoreboard;

import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class DwarvenHelper {
    public static final Map<String, BlockPos> ZONE_WAYPOINTS = new LinkedHashMap<>();
    public static final Map<String, BlockPos> EMISSARY_COORDS = new LinkedHashMap<>();

    static {
        // Mining Vein Waypoints
        ZONE_WAYPOINTS.put("cliffside", new BlockPos(38, 131, 35));
        ZONE_WAYPOINTS.put("ramparts", new BlockPos(-65, 150, -15));
        ZONE_WAYPOINTS.put("upper_mines", new BlockPos(-125, 168, -60));
        ZONE_WAYPOINTS.put("royal_mines", new BlockPos(170, 150, 140));
        ZONE_WAYPOINTS.put("lava_springs", new BlockPos(75, 196, -80));
        ZONE_WAYPOINTS.put("goblin_burrows", new BlockPos(-135, 140, 140));
        ZONE_WAYPOINTS.put("ice_wall", new BlockPos(0, 128, 160));
        ZONE_WAYPOINTS.put("king", new BlockPos(0, 128, 150));
        ZONE_WAYPOINTS.put("village", new BlockPos(-9, 128, 195));

        // Exact Emissary coordinates in Dwarven Mines
        EMISSARY_COORDS.put("ceanna", new BlockPos(42, 134, 22));     // Cliffside Veins
        EMISSARY_COORDS.put("carlton", new BlockPos(-72, 154, -10));  // Rampart's Quarry
        EMISSARY_COORDS.put("fraiser", new BlockPos(-132, 174, -50)); // Upper Mines
        EMISSARY_COORDS.put("wilson", new BlockPos(171, 150, 31));    // Royal Mines
        EMISSARY_COORDS.put("braum", new BlockPos(89, 198, -92));     // Lava Springs
        EMISSARY_COORDS.put("lilith", new BlockPos(58, 198, -8));     // The Forge Basin
        EMISSARY_COORDS.put("eliza", new BlockPos(-37, 200, -131));   // Far Reserve
        EMISSARY_COORDS.put("king", new BlockPos(0, 128, 150));       // Royal Palace King
    }

    public static class Commission {
        public String name = "";
        public int progress = 0;
        public int max = 100;
        public double percent = 0.0;
        public boolean completed = false;
        public String zone = "any";
        public boolean isEventGated = false;
        public boolean isEventActive = false;
        public boolean canCompleteNow = true;
        public int priority = 0;

        @Override
        public String toString() {
            return String.format(Locale.ROOT, "%s [%d/%d (%.1f%%) %s, zone=%s, eventGated=%b, active=%b, prio=%d]",
                name, progress, max, percent, completed ? "DONE" : "IN_PROGRESS", zone, isEventGated, canCompleteNow, priority);
        }
    }

    private static final Pattern COMM_PROGRESS_PATTERN = Pattern.compile("(?i)(.*?):?\\s*(\\d+)[/%](\\d+)?(?:%)?");
    private static final Pattern PERCENT_PATTERN = Pattern.compile("(?i)(.*?):?\\s*(\\d+)%");

    public static List<String> getScoreboardLines(Minecraft client) {
        List<String> lines = new ArrayList<>();
        if (client == null || client.level == null) return lines;
        Scoreboard sb = client.level.getScoreboard();
        if (sb == null) return lines;
        Objective sidebar = sb.getDisplayObjective(DisplaySlot.SIDEBAR);
        if (sidebar == null) return lines;

        Collection<PlayerScoreEntry> scores = sb.listPlayerScores(sidebar);
        List<PlayerScoreEntry> sorted = new ArrayList<>(scores);
        sorted.sort(Comparator.comparingInt(PlayerScoreEntry::value).reversed());

        for (PlayerScoreEntry entry : sorted) {
            if (entry.isHidden()) continue;
            PlayerTeam team = sb.getPlayersTeam(entry.owner());
            String text;
            if (team != null) {
                Component prefix = team.getPlayerPrefix();
                Component suffix = team.getPlayerSuffix();
                text = (prefix != null ? prefix.getString() : "") + entry.owner() + (suffix != null ? suffix.getString() : "");
            } else {
                text = entry.owner();
            }
            if (text != null && !text.trim().isEmpty()) {
                lines.add(cleanFormatting(text.trim()));
            }
        }
        return lines;
    }

    public static List<String> getTabListLines(Minecraft client) {
        List<String> lines = new ArrayList<>();
        if (client == null || client.player == null || client.player.connection == null) return lines;

        for (PlayerInfo info : client.player.connection.getListedOnlinePlayers()) {
            Component disp = info.getTabListDisplayName();
            if (disp != null) {
                String clean = cleanFormatting(disp.getString()).trim();
                if (!clean.isEmpty()) {
                    lines.add(clean);
                }
            }
        }
        return lines;
    }

    public static String cleanFormatting(String input) {
        if (input == null) return "";
        return input.replaceAll("§[0-9a-fk-orA-FK-OR]", "").trim();
    }

    public static boolean isEventActive(Minecraft client, String eventName) {
        List<String> sbLines = getScoreboardLines(client);
        String target = eventName.toLowerCase(Locale.ROOT);
        for (String line : sbLines) {
            String lower = line.toLowerCase(Locale.ROOT);
            if (lower.contains("event:") || lower.contains("events:") || lower.contains("event")) {
                if (lower.contains(target)) {
                    return true;
                }
            }
        }
        return false;
    }

    public static String getCurrentZone(Minecraft client) {
        List<String> sbLines = getScoreboardLines(client);
        for (String line : sbLines) {
            String lower = line.toLowerCase(Locale.ROOT);
            if (lower.contains("cliffside")) return "cliffside";
            if (lower.contains("rampart")) return "ramparts";
            if (lower.contains("upper")) return "upper_mines";
            if (lower.contains("royal")) return "royal_mines";
            if (lower.contains("lava spring")) return "lava_springs";
            if (lower.contains("goblin")) return "goblin_burrows";
            if (lower.contains("ice wall") || lower.contains("great ice")) return "ice_wall";
            if (lower.contains("village") || lower.contains("dwarven village")) return "village";
            if (lower.contains("palace") || lower.contains("royal palace")) return "king";
            if (lower.contains("the mist")) return "the_mist";
        }

        // Coordinate-based fallback
        if (client != null && client.player != null) {
            Vec3 pos = client.player.position();
            double closestDistSq = Double.MAX_VALUE;
            String closestZone = "unknown";
            for (Map.Entry<String, BlockPos> entry : ZONE_WAYPOINTS.entrySet()) {
                BlockPos bp = entry.getValue();
                double dx = pos.x - bp.getX();
                double dz = pos.z - bp.getZ();
                double distSq = dx * dx + dz * dz;
                if (distSq < closestDistSq && distSq <= 80 * 80) {
                    closestDistSq = distSq;
                    closestZone = entry.getKey();
                }
            }
            if (!closestZone.equals("unknown")) {
                return closestZone;
            }
        }

        return "dwarven_mines";
    }

    public static List<Commission> parseCommissions(Minecraft client) {
        List<Commission> list = new ArrayList<>();
        List<String> allLines = new ArrayList<>();
        allLines.addAll(getTabListLines(client));
        allLines.addAll(getScoreboardLines(client));

        boolean inCommissionsSection = false;

        for (String line : allLines) {
            String lower = line.toLowerCase(Locale.ROOT);

            if (lower.contains("commission") || lower.contains("commissions:")) {
                inCommissionsSection = true;
                continue;
            }

            if (inCommissionsSection && (lower.contains("powder:") || lower.contains("mithril powder:") || lower.contains("skills:"))) {
                inCommissionsSection = false;
            }

            if (inCommissionsSection || lower.contains("miner:") || lower.contains("slayer:") || lower.contains("mithril:") || lower.contains("titanium:")) {
                Commission comm = parseCommissionLine(client, line);
                if (comm != null) {
                    boolean exists = false;
                    for (Commission existing : list) {
                        if (existing.name.equalsIgnoreCase(comm.name)) {
                            exists = true;
                            break;
                        }
                    }
                    if (!exists) {
                        list.add(comm);
                    }
                }
            }
        }

        // Sort by priority descending
        list.sort((a, b) -> Integer.compare(b.priority, a.priority));
        return list;
    }

    public static Commission getOptimalCommission(Minecraft client) {
        List<Commission> comms = parseCommissions(client);
        for (Commission c : comms) {
            if (c.completed) {
                return c; // Claim completed first!
            }
        }
        for (Commission c : comms) {
            if (c.canCompleteNow && c.priority > 0) {
                return c;
            }
        }
        // Fallback: Return first uncompleted commission if none matched
        for (Commission c : comms) {
            if (!c.isEventGated) {
                return c;
            }
        }
        return !comms.isEmpty() ? comms.get(0) : null;
    }

    private static Commission parseCommissionLine(Minecraft client, String line) {
        String clean = cleanFormatting(line).replace("-", "").trim();
        if (clean.length() < 3) return null;
        String lower = clean.toLowerCase(Locale.ROOT);

        if (!lower.contains("mithril") && !lower.contains("titanium") && !lower.contains("slayer")
            && !lower.contains("miner") && !lower.contains("collector") && !lower.contains("gourmet")
            && !lower.contains("raffle") && !lower.contains("sentry") && !lower.contains("raid")) {
            return null;
        }

        Commission comm = new Commission();
        comm.completed = lower.contains("done") || lower.contains("completed") || lower.contains("100%");

        // Event-gating detection
        if (lower.contains("goblin raid") || lower.contains("raid slayer")) {
            comm.isEventGated = true;
            comm.isEventActive = isEventActive(client, "goblin raid");
            comm.canCompleteNow = comm.isEventActive;
            comm.zone = "goblin_burrows";
        } else if (lower.contains("raffle")) {
            comm.isEventGated = true;
            comm.isEventActive = isEventActive(client, "raffle");
            comm.canCompleteNow = comm.isEventActive;
            comm.zone = "village";
        } else if (lower.contains("star sentry") || lower.contains("fallen star")) {
            comm.isEventGated = true;
            comm.isEventActive = isEventActive(client, "star") || isEventActive(client, "sentry");
            comm.canCompleteNow = comm.isEventActive;
            comm.zone = "any";
        } else {
            comm.isEventGated = false;
            comm.isEventActive = true;
            comm.canCompleteNow = true;

            // Assign Zone
            if (lower.contains("cliffside")) {
                comm.zone = "cliffside";
            } else if (lower.contains("rampart")) {
                comm.zone = "ramparts";
            } else if (lower.contains("upper")) {
                comm.zone = "upper_mines";
            } else if (lower.contains("royal")) {
                comm.zone = "royal_mines";
            } else if (lower.contains("lava")) {
                comm.zone = "lava_springs";
            } else if (lower.contains("goblin")) {
                comm.zone = "goblin_burrows";
            } else if (lower.contains("ice")) {
                comm.zone = "ice_wall";
            } else {
                comm.zone = "any";
            }
        }

        // Progress parsing: e.g. "Cliffside Veins Mithril: 150/250" or "Titanium Miner: 80%"
        Matcher m1 = COMM_PROGRESS_PATTERN.matcher(clean);
        if (m1.find()) {
            comm.name = m1.group(1).trim();
            try {
                comm.progress = Integer.parseInt(m1.group(2));
                if (m1.group(3) != null) {
                    comm.max = Integer.parseInt(m1.group(3));
                    comm.percent = comm.max > 0 ? (comm.progress * 100.0 / comm.max) : 0.0;
                } else {
                    comm.max = 100;
                    comm.percent = comm.progress;
                }
            } catch (Exception ignored) {}
        } else {
            Matcher m2 = PERCENT_PATTERN.matcher(clean);
            if (m2.find()) {
                comm.name = m2.group(1).trim();
                try {
                    comm.progress = Integer.parseInt(m2.group(2));
                    comm.max = 100;
                    comm.percent = comm.progress;
                } catch (Exception ignored) {}
            } else {
                comm.name = clean;
            }
        }

        if (comm.percent >= 100.0) {
            comm.completed = true;
        }

        // Priority calculation
        if (comm.completed) {
            comm.priority = 1000;
        } else if (comm.isEventGated && !comm.isEventActive) {
            comm.priority = -100; // NEVER target inactive event commissions!
        } else if (comm.isEventGated && comm.isEventActive) {
            comm.priority = 120;  // High priority during live events!
        } else if (comm.zone != null && !comm.zone.equals("any")) {
            if (lower.contains("mithril")) {
                comm.priority = 100; // Area-specific Mithril is king of HotM speed!
            } else if (lower.contains("titanium")) {
                comm.priority = 90;
            } else if (lower.contains("ice walker")) {
                comm.priority = 50;
            } else if (lower.contains("goblin")) {
                comm.priority = 40;
            } else {
                comm.priority = 60;
            }
        } else {
            if (lower.contains("titanium")) {
                comm.priority = 75;
            } else {
                comm.priority = 65;
            }
        }

        return comm;
    }
}
