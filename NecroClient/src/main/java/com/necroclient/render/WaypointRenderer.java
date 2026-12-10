package com.necroclient.render;

import com.necroclient.module.ModuleManager;
import com.necroclient.theme.NecroTheme;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.gizmos.GizmoStyle;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Custom 3D Waypoints with neon beacon pillars, pulsing rings, and floating distance tags.
 * 100% Blaze3D Gizmos (Native Vulkan + OpenGL compatible).
 */
public final class WaypointRenderer {
    public record Waypoint(String name, BlockPos pos, int color) {}

    private static final Map<String, Waypoint> WAYPOINTS = new LinkedHashMap<>();
    private static final int[] PALETTE = {
        0xFF00FF88, 0xFF00E5FF, 0xFFFFC82E, 0xFFFF4CD8, 0xFFFF5533, 0xFFA84CFF
    };

    private WaypointRenderer() {}

    public static void add(String name, BlockPos pos) {
        String key = name.trim().toLowerCase(Locale.ROOT);
        int col = PALETTE[Math.abs(key.hashCode()) % PALETTE.length];
        WAYPOINTS.put(key, new Waypoint(name.trim(), pos.immutable(), col));
    }

    public static boolean remove(String name) {
        return WAYPOINTS.remove(name.trim().toLowerCase(Locale.ROOT)) != null;
    }

    public static void clear() {
        WAYPOINTS.clear();
    }

    public static Map<String, Waypoint> getAll() {
        return Collections.unmodifiableMap(WAYPOINTS);
    }

    public static void render(Minecraft client) {
        ModuleManager mm = ModuleManager.getInstance();
        if (!mm.waypoints.isEnabled() || client.player == null || client.level == null || WAYPOINTS.isEmpty()) {
            return;
        }

        boolean beams = mm.waypointBeams.getValue();
        boolean labels = mm.waypointLabels.getValue();
        Vec3 playerPos = client.player.position();
        float pulse = 0.55f + 0.35f * NecroTheme.pulse(3.0);

        for (Waypoint wp : WAYPOINTS.values()) {
            BlockPos pos = wp.pos();
            Vec3 center = new Vec3(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5);
            double dist = playerPos.distanceTo(center);
            int col = wp.color();

            Gizmos.cuboid(new AABB(pos).deflate(0.03), GizmoStyle.strokeAndFill(col, 2.2f, (col & 0x00FFFFFF) | 0x26000000)).setAlwaysOnTop();
            Gizmos.circle(new Vec3(center.x, pos.getY() + 0.08, center.z), 0.75f + 0.25f * pulse, GizmoStyle.stroke(col, 2.0f)).setAlwaysOnTop();

            if (beams) {
                Vec3 top = new Vec3(center.x, pos.getY() + 48.0, center.z);
                Gizmos.line(center, top, NecroTheme.withAlpha(col, 0.72f), 2.4f).setAlwaysOnTop();
            }
            if (labels) {
                String tag = wp.name() + " (" + (int) Math.round(dist) + "m)";
                Gizmos.billboardTextOverBlock(tag, pos.above(2), 0, col, 0.85f).setAlwaysOnTop();
            }
        }
    }
}
