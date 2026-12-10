package com.scriptworks.skyblock;

import com.mojang.authlib.properties.Property;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ambient.Bat;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.monster.Silverfish;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ResolvableProfile;
import net.minecraft.world.phys.Vec3;

import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class PestHelper {
    public static final List<String> PEST_NAMES = List.of(
        "beetle", "cricket", "fly", "locust", "mite",
        "mosquito", "moth", "rat", "slug", "earthworm"
    );

    // Known Mojang texture hash fragments for Hypixel Garden Pests
    public static final List<String> PEST_TEXTURE_FRAGMENTS = List.of(
        "70a1e836bf1968b2eaa4837227a19204f17295d870ee9e754bd6b6d60ddbed3c", // Beetle
        "a24c69f96ce5562221e195c8ef2bfad71ebf7f95f5ae914a484a8d0ec21672674", // Cricket
        "6403ba4027a333d8d2fd32ab59d1cfdbaa7d908d80d2381db2a69cbe65450ad8", // Fly
        "9d90e777826a52461368e26d1b2e19bfa1ba582d60248e545f4124d0f731842", // Locust
        "4b24a482a32db1ea78fb98060b0c2fa4a373cbd18a68edddeb7419455a59cda9", // Mite
        "be6baf6431a9daa2ca604d5a3c26e9a761d5952f0817174a4fe0b764616e21ff", // Mosquito
        "52a9fe05bc663efcd12e56a3ccc5ec035bf577b78708548b6f4ffcf1d30eccfe", // Moth
        "6545c4b34e5b5470be94de100e61f7816f81bc5a11dfdf0eccf890172da5d0a", // Rat
        "a8abb471db0ab78703011997dc8b40798a941f3a4dec3ec61cbeec2af8cffe8", // Slug
        "7a79d0fd677b54530961117ef84adc206e2cc5045c1344d61d776bf8ac2fe1ba", // Earthworm
        "1e04bb6367caa4e88f5fd0ee80f0745d137a604223dbbc42a16471fdf64bb83",
        "4ce69e90adf34718f313ec24d6c6135b69b3788c61849844666ccc83ca640c0b16",
        "254aff4c0b2dce3a672349cc0e99e6f3a9deebe4b3556e84611eca250a7821bf"
    );

    // Blacklist to avoid locking indefinitely onto unreachable or stubborn entities
    private static final Map<Integer, Long> PEST_BLACKLIST = new ConcurrentHashMap<>();

    public static void blacklistPest(int entityId, long ms) {
        PEST_BLACKLIST.put(entityId, System.currentTimeMillis() + ms);
    }

    public static boolean isBlacklisted(int entityId) {
        Long expiry = PEST_BLACKLIST.get(entityId);
        if (expiry == null) return false;
        if (System.currentTimeMillis() > expiry) {
            PEST_BLACKLIST.remove(entityId);
            return false;
        }
        return true;
    }

    public static void clearBlacklist() {
        PEST_BLACKLIST.clear();
    }

    // Garden Plot Center Coordinates (Plots 1 to 24 in 5x5 Grid around Barn)
    public static final Map<Integer, BlockPos> PLOT_CENTERS = new HashMap<>();

    static {
        // Garden 5x5 grid: X and Z span from -192 to +192 with 96-block steps
        // Barn occupies center (Plot 0)
        int plotId = 1;
        for (int pz = -2; pz <= 2; pz++) {
            for (int px = -2; px <= 2; px++) {
                if (px == 0 && pz == 0) continue; // Barn center
                PLOT_CENTERS.put(plotId++, new BlockPos(px * 96, 71, pz * 96));
            }
        }
    }

    public static class PestTarget {
        public final Entity entity;
        public final String name;
        public final Vec3 pos;
        public final double distanceSq;

        public PestTarget(Entity entity, String name, Vec3 pos, double distanceSq) {
            this.entity = entity;
            this.name = name;
            this.pos = pos;
            this.distanceSq = distanceSq;
        }
    }

    private static final Pattern PEST_SCOREBOARD_PATTERN = Pattern.compile("(?i)pests?:\\s*(\\d+)");
    private static final Pattern PLOTS_SCOREBOARD_PATTERN = Pattern.compile("(?i)plots?:\\s*([\\d,\\s]+)");

    /**
     * Scans currently rendered entities in the Garden to identify live pests.
     */
    public static List<PestTarget> findPests(Minecraft client) {
        List<PestTarget> list = new ArrayList<>();
        if (client == null || client.player == null || client.level == null) return list;

        Vec3 pPos = client.player.position();

        for (Entity e : client.level.entitiesForRendering()) {
            if (e == client.player || e.isRemoved() || isBlacklisted(e.getId())) continue;

            String pestType = identifyPest(e);
            if (pestType != null) {
                double distSq = e.distanceToSqr(client.player);
                list.add(new PestTarget(e, pestType, e.position(), distSq));
            }
        }

        list.sort(Comparator.comparingDouble(a -> a.distanceSq));
        return list;
    }

    public static PestTarget findNearestPest(Minecraft client) {
        List<PestTarget> pests = findPests(client);
        return pests.isEmpty() ? null : pests.get(0);
    }

    /**
     * Determines whether an entity represents a Hypixel Garden Pest.
     * Strictly verifies pest skin hashes and mob types so Greenhouse crop stands
     * and decorative ArmorStands are NEVER mistaken for pests.
     */
    public static String identifyPest(Entity entity) {
        if (entity == null) return null;

        // 1. Direct nameplate match on entity or passengers
        Component customName = entity.getCustomName();
        if (customName != null) {
            String clean = DwarvenHelper.cleanFormatting(customName.getString()).toLowerCase(Locale.ROOT);
            for (String p : PEST_NAMES) {
                if (clean.contains(p)) {
                    return capitalize(p);
                }
            }
        }
        for (Entity passenger : entity.getPassengers()) {
            Component pName = passenger.getCustomName();
            if (pName != null) {
                String clean = DwarvenHelper.cleanFormatting(pName.getString()).toLowerCase(Locale.ROOT);
                for (String p : PEST_NAMES) {
                    if (clean.contains(p)) return capitalize(p);
                }
            }
        }

        // 2. Mob type match (Garden uses Silverfish and Bats for specific pests)
        if (entity instanceof Silverfish) {
            return "Rat";
        }
        if (entity instanceof Bat) {
            return "Mosquito";
        }

        // 3. ArmorStand with custom Player Head matching verified pest skull textures
        if (entity instanceof ArmorStand stand) {
            ItemStack head = stand.getItemBySlot(EquipmentSlot.HEAD);
            if (!head.isEmpty() && head.is(Items.PLAYER_HEAD)) {
                // Check if head has a custom item name
                Component headName = head.get(DataComponents.CUSTOM_NAME);
                if (headName != null) {
                    String clean = DwarvenHelper.cleanFormatting(headName.getString()).toLowerCase(Locale.ROOT);
                    for (String p : PEST_NAMES) {
                        if (clean.contains(p)) return capitalize(p);
                    }
                }

                // Check skin profile texture hash against known pest skull textures
                ResolvableProfile profile = head.get(DataComponents.PROFILE);
                if (profile != null && profile.partialProfile() != null && profile.partialProfile().properties() != null) {
                    var textures = profile.partialProfile().properties().get("textures");
                    if (textures != null && !textures.isEmpty()) {
                        for (Property prop : textures) {
                            try {
                                String decoded = new String(Base64.getDecoder().decode(prop.value()), StandardCharsets.UTF_8);
                                for (String frag : PEST_TEXTURE_FRAGMENTS) {
                                    if (decoded.contains(frag)) {
                                        return "Pest";
                                    }
                                }
                            } catch (Exception ignored) {}
                        }
                    }
                }

                // Check if riding or very close to an actual pest mob (Bat / Silverfish)
                if (stand.level() instanceof ClientLevel cl) {
                    for (Entity other : cl.entitiesForRendering()) {
                        if ((other instanceof Bat || other instanceof Silverfish) && !other.isRemoved()) {
                            if (other.distanceToSqr(stand) <= 4.0) {
                                return other instanceof Bat ? "Mosquito" : "Rat";
                            }
                        }
                    }
                }
            }
            // Stand did NOT match pest textures, names, or real pest mobs.
            // Returning null ensures Greenhouse crop stands & Barn NPCs are completely ignored!
            return null;
        }

        return null;
    }

    /**
     * Reads active Garden pest count from the scoreboard.
     */
    public static int getPestCount(Minecraft client) {
        List<String> sb = DwarvenHelper.getScoreboardLines(client);
        for (String line : sb) {
            Matcher m = PEST_SCOREBOARD_PATTERN.matcher(line);
            if (m.find()) {
                try {
                    return Integer.parseInt(m.group(1));
                } catch (NumberFormatException ignored) {}
            }
        }
        return 0;
    }

    /**
     * Reads plot numbers with active pest infestations from the scoreboard.
     */
    public static List<Integer> getInfestedPlots(Minecraft client) {
        List<Integer> plots = new ArrayList<>();
        List<String> sb = DwarvenHelper.getScoreboardLines(client);
        for (String line : sb) {
            Matcher m = PLOTS_SCOREBOARD_PATTERN.matcher(line);
            if (m.find()) {
                String rawPlots = m.group(1);
                for (String part : rawPlots.split(",")) {
                    try {
                        plots.add(Integer.parseInt(part.trim()));
                    } catch (NumberFormatException ignored) {}
                }
            }
        }
        return plots;
    }

    private static String capitalize(String str) {
        if (str == null || str.isEmpty()) return "";
        return Character.toUpperCase(str.charAt(0)) + str.substring(1);
    }
}
