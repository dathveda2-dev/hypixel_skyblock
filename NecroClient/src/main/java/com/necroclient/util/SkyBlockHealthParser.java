package com.necroclient.util;

import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.phys.AABB;

import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Parses Hypixel SkyBlock's real mob health (thousands / millions / billions)
 * from either the entity's custom name or its floating nametag ArmorStand.
 * Falls back cleanly to vanilla HP for non-SkyBlock entities.
 */
public final class SkyBlockHealthParser {
    // Matches SkyBlock HP formats like: 12,500/20,000❤, 450k/500k❤, 15.2M/20M❤, 1.5B/2B
    private static final Pattern HP_PATTERN = Pattern.compile(
        "([0-9][0-9,.]*[kKmMbB]?)\\s*/\\s*([0-9][0-9,.]*[kKmMbB]?)\\s*❤?"
    );

    public record HealthInfo(String cleanName, double current, double max, boolean isSkyblock) {
        public float ratio() {
            if (max <= 0.0) return 0.0f;
            return (float) Math.max(0.0, Math.min(1.0, current / max));
        }

        public String formatted() {
            return formatCompact(current) + " / " + formatCompact(max);
        }
    }

    private SkyBlockHealthParser() {}

    public static HealthInfo resolve(Minecraft client, LivingEntity entity) {
        // 1. Check the entity's own display/custom name first
        String selfRaw = stripFormatting(entity.getDisplayName().getString());
        HealthInfo parsed = tryParse(selfRaw);
        if (parsed != null) {
            return parsed;
        }

        // 2. Check Hypixel's floating nametag ArmorStand directly above the mob
        if (client != null && client.level != null) {
            AABB searchBox = entity.getBoundingBox().inflate(0.85, 1.6, 0.85).move(0, 0.9, 0);
            List<ArmorStand> stands = client.level.getEntitiesOfClass(ArmorStand.class, searchBox,
                as -> as.hasCustomName() && as.getCustomName() != null);

            ArmorStand best = null;
            double bestDistSq = Double.MAX_VALUE;
            for (ArmorStand as : stands) {
                String tag = stripFormatting(as.getCustomName().getString());
                if (HP_PATTERN.matcher(tag).find()) {
                    double dSq = as.distanceToSqr(entity);
                    if (dSq < bestDistSq) {
                        bestDistSq = dSq;
                        best = as;
                    }
                }
            }
            if (best != null && best.getCustomName() != null) {
                HealthInfo standInfo = tryParse(stripFormatting(best.getCustomName().getString()));
                if (standInfo != null) {
                    String name = standInfo.cleanName().isEmpty() ? selfRaw : standInfo.cleanName();
                    return new HealthInfo(name, standInfo.current(), standInfo.max(), true);
                }
            }
        }

        // 3. Fallback to vanilla entity health
        double cur = Math.max(0.0, entity.getHealth());
        double max = Math.max(1.0, entity.getMaxHealth());
        return new HealthInfo(selfRaw, cur, max, false);
    }

    private static HealthInfo tryParse(String raw) {
        if (raw == null || raw.isEmpty()) return null;
        Matcher m = HP_PATTERN.matcher(raw);
        // Use the last match in the string (SkyBlock puts HP at the end of the nametag)
        int lastStart = -1;
        String curStr = null;
        String maxStr = null;
        while (m.find()) {
            lastStart = m.start();
            curStr = m.group(1);
            maxStr = m.group(2);
        }
        if (curStr == null || maxStr == null) return null;

        double cur = parseNumber(curStr);
        double max = parseNumber(maxStr);
        if (max <= 0.0) return null;

        String name = raw.substring(0, lastStart).trim();
        // Strip leading SkyBlock level tag like "[Lv100]" only if name is still descriptive
        if (name.endsWith("-")) {
            name = name.substring(0, name.length() - 1).trim();
        }
        return new HealthInfo(name, Math.max(0.0, cur), max, true);
    }

    private static double parseNumber(String s) {
        if (s == null || s.isEmpty()) return 0.0;
        String clean = s.replace(",", "").trim().toLowerCase(Locale.ROOT);
        double mult = 1.0;
        if (clean.endsWith("b")) {
            mult = 1_000_000_000.0;
            clean = clean.substring(0, clean.length() - 1);
        } else if (clean.endsWith("m")) {
            mult = 1_000_000.0;
            clean = clean.substring(0, clean.length() - 1);
        } else if (clean.endsWith("k")) {
            mult = 1_000.0;
            clean = clean.substring(0, clean.length() - 1);
        }
        try {
            return Double.parseDouble(clean) * mult;
        } catch (NumberFormatException e) {
            return 0.0;
        }
    }

    public static String formatCompact(double value) {
        if (value >= 1_000_000_000.0) {
            return String.format(Locale.ROOT, "%.2fB", value / 1_000_000_000.0);
        }
        if (value >= 1_000_000.0) {
            double m = value / 1_000_000.0;
            return m >= 100.0
                ? String.format(Locale.ROOT, "%.0fM", m)
                : String.format(Locale.ROOT, "%.1fM", m);
        }
        if (value >= 10_000.0) {
            double k = value / 1_000.0;
            return k >= 100.0
                ? String.format(Locale.ROOT, "%.0fk", k)
                : String.format(Locale.ROOT, "%.1fk", k);
        }
        if (value >= 1_000.0) {
            return String.format(Locale.ROOT, "%,.0f", value);
        }
        return String.format(Locale.ROOT, "%.0f", value);
    }

    private static String stripFormatting(String s) {
        return s == null ? "" : s.replaceAll("§.", "").trim();
    }
}
