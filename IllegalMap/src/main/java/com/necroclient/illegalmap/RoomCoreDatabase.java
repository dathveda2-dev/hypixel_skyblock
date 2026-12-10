package com.necroclient.illegalmap;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Exact Hypixel SkyBlock dungeon room core-hash identifier.
 * Hashes the vertical block column at each room center (y=140..12) using Block.toString()
 * and resolves exact room name, type, and maxSecrets from assets/illegalmap/rooms.json.
 */
public final class RoomCoreDatabase {
    public record RoomInfo(String name, String shortLabel, IllegalMapScanner.RoomType type, int maxSecrets) {}

    private static final Map<Integer, RoomInfo> CORE_MAP = new HashMap<>();
    private static boolean initialized = false;

    private RoomCoreDatabase() {}

    public static void ensureLoaded() {
        if (initialized) return;
        initialized = true;
        loadRoomsJson();
    }

    public static RoomInfo identify(ClientLevel level, int cx, int cz) {
        ensureLoaded();
        if (CORE_MAP.isEmpty()) return null;
        int hash = computeColumnHash(level, cx, cz);
        return CORE_MAP.get(hash);
    }

    private static int computeColumnHash(ClientLevel level, int cx, int cz) {
        StringBuilder sb = new StringBuilder(512);
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        boolean foundRoof = false;
        int bedrockCount = 0;

        for (int y = 140; y > 11; y--) {
            pos.set(cx, y, cz);
            BlockState state = level.getBlockState(pos);
            Block block = state.getBlock();

            if (!foundRoof) {
                if (state.isAir() || block == Blocks.GOLD_BLOCK) {
                    sb.append('0');
                    continue;
                }
                foundRoof = true;
            }

            if (state.isAir() && bedrockCount >= 2 && y < 69) {
                for (int pad = y - 11; pad > 0; pad--) {
                    sb.append('0');
                }
                break;
            }

            if (block == Blocks.BEDROCK) {
                bedrockCount++;
                sb.append(block);
            } else {
                bedrockCount = 0;
                if (block != Blocks.OAK_PLANKS && block != Blocks.TRAPPED_CHEST && block != Blocks.CHEST) {
                    sb.append(block);
                }
            }
        }
        return sb.toString().hashCode();
    }

    private static void loadRoomsJson() {
        try (InputStream is = RoomCoreDatabase.class.getResourceAsStream("/assets/illegalmap/rooms.json")) {
            if (is == null) return;
            JsonArray arr = JsonParser.parseReader(new InputStreamReader(is, StandardCharsets.UTF_8)).getAsJsonArray();
            for (JsonElement el : arr) {
                if (!el.isJsonObject()) continue;
                JsonObject obj = el.getAsJsonObject();
                String name = obj.has("name") ? obj.get("name").getAsString() : "";
                String typeStr = obj.has("type") ? obj.get("type").getAsString().toUpperCase(Locale.ROOT) : "NORMAL";
                int secrets = obj.has("maxSecrets") ? obj.get("maxSecrets").getAsInt() : 0;

                IllegalMapScanner.RoomType type = switch (typeStr) {
                    case "ENTRANCE" -> IllegalMapScanner.RoomType.SPAWN;
                    case "BLOOD" -> IllegalMapScanner.RoomType.BLOOD;
                    case "FAIRY" -> IllegalMapScanner.RoomType.FAIRY;
                    case "TRAP" -> IllegalMapScanner.RoomType.TRAP;
                    case "PUZZLE" -> IllegalMapScanner.RoomType.PUZZLE;
                    case "CHAMPION", "RARE", "MINIBOSS" -> IllegalMapScanner.RoomType.MINIBOSS;
                    default -> IllegalMapScanner.RoomType.NORMAL;
                };

                String shortLabel = abbreviate(name, type);
                RoomInfo info = new RoomInfo(name, shortLabel, type, secrets);

                if (obj.has("cores") && obj.get("cores").isJsonArray()) {
                    for (JsonElement coreEl : obj.getAsJsonArray("cores")) {
                        CORE_MAP.put(coreEl.getAsInt(), info);
                    }
                }
            }
        } catch (Exception ignored) {
        }
    }

    private static String abbreviate(String name, IllegalMapScanner.RoomType type) {
        if (type != IllegalMapScanner.RoomType.PUZZLE) return "";
        String lower = name.toLowerCase(Locale.ROOT);
        if (lower.contains("blaze") || lower.contains("higher")) return "Blaze";
        if (lower.contains("ice fill")) return "IceF";
        if (lower.contains("ice path") || lower.contains("silverfish")) return "IceP";
        if (lower.contains("water")) return "Water";
        if (lower.contains("quiz")) return "Quiz";
        if (lower.contains("tic tac")) return "TTT";
        if (lower.contains("creeper")) return "Crpr";
        if (lower.contains("boulder")) return "Bldr";
        if (lower.contains("teleport")) return "TP";
        if (lower.contains("weirdos")) return "3Wrd";
        if (lower.contains("bomb")) return "Bomb";
        return name.length() > 5 ? name.substring(0, 5) : name;
    }
}
