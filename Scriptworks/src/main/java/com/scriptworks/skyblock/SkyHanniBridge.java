package com.scriptworks.skyblock;

import net.minecraft.client.Minecraft;
import net.minecraft.world.phys.Vec3;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public class SkyHanniBridge {
    private static Boolean skyHanniPresent = null;
    private static Class<?> islandGraphsClass = null;
    private static Field pathRendererField = null;
    private static Field pathListField = null;
    private static Method getPositionMethod = null;
    private static Method toVec3Method = null;

    public static boolean isAvailable() {
        if (skyHanniPresent != null) return skyHanniPresent;
        try {
            islandGraphsClass = Class.forName("at.hannibal2.skyhanni.data.IslandGraphs");
            pathRendererField = islandGraphsClass.getDeclaredField("pathRenderer");
            pathRendererField.setAccessible(true);
            skyHanniPresent = true;
        } catch (Throwable t) {
            skyHanniPresent = false;
        }
        return skyHanniPresent;
    }

    public static boolean hasActivePath() {
        if (!isAvailable()) return false;
        try {
            Object renderer = pathRendererField.get(null);
            return renderer != null;
        } catch (Throwable t) {
            return false;
        }
    }

    @SuppressWarnings("unchecked")
    public static List<Vec3> getActivePath() {
        if (!isAvailable()) return Collections.emptyList();
        try {
            Object renderer = pathRendererField.get(null);
            if (renderer == null) return Collections.emptyList();

            if (pathListField == null) {
                pathListField = renderer.getClass().getDeclaredField("path");
                pathListField.setAccessible(true);
            }

            List<?> rawNodes = (List<?>) pathListField.get(renderer);
            if (rawNodes == null || rawNodes.isEmpty()) return Collections.emptyList();

            List<Vec3> waypoints = new ArrayList<>(rawNodes.size());
            for (Object node : rawNodes) {
                if (node == null) continue;
                if (getPositionMethod == null) {
                    getPositionMethod = node.getClass().getMethod("getPosition");
                }
                Object lorenzVec = getPositionMethod.invoke(node);
                if (lorenzVec == null) continue;

                if (toVec3Method == null) {
                    toVec3Method = lorenzVec.getClass().getMethod("toVec3");
                }
                Vec3 vec = (Vec3) toVec3Method.invoke(lorenzVec);
                if (vec != null) {
                    waypoints.add(vec);
                }
            }
            return waypoints;
        } catch (Throwable t) {
            return Collections.emptyList();
        }
    }

    public static boolean startNavigation(Minecraft client, String destination) {
        if (client == null || client.player == null || client.player.connection == null) return false;
        try {
            // Trigger SkyHanni navigation command (/shnavigate)
            client.player.connection.sendCommand("shnavigate " + destination);
            return true;
        } catch (Throwable t) {
            return false;
        }
    }
}
