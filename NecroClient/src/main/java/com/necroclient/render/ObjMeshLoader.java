package com.necroclient.render;

import com.necroclient.theme.NecroTheme;
import net.minecraft.gizmos.GizmoStyle;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.world.phys.Vec3;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.*;

/**
 * Loads lightweight Blender-exported .obj meshes from mod resources and renders them via Gizmos.
 */
public final class ObjMeshLoader {
    public record MeshData(List<Vec3> vertices, List<int[]> faces, List<int[]> uniqueEdges) {
        public void render(Vec3 origin, double yaw, double scale, int fillCol, int edgeCol, float edgeWidth) {
            renderTransformed(origin, yaw, scale, scale, scale, fillCol, edgeCol, edgeWidth);
        }

        public void renderTransformed(Vec3 origin, double yaw, double sxScale, double syScale, double szScale, int fillCol, int edgeCol, float edgeWidth) {
            double cos = Math.cos(yaw);
            double sin = Math.sin(yaw);
            Vec3[] worldVerts = new Vec3[vertices.size()];
            for (int i = 0; i < vertices.size(); i++) {
                Vec3 v = vertices.get(i);
                double sx = v.x * sxScale;
                double sy = v.y * syScale;
                double sz = v.z * szScale;
                worldVerts[i] = new Vec3(
                    origin.x + sx * cos - sz * sin,
                    origin.y + sy,
                    origin.z + sx * sin + sz * cos
                );
            }

            if ((fillCol >>> 24) > 0) {
                GizmoStyle fillStyle = GizmoStyle.fill(fillCol);
                for (int[] f : faces) {
                    if (f.length == 4) {
                        Gizmos.rect(worldVerts[f[0]], worldVerts[f[1]], worldVerts[f[2]], worldVerts[f[3]], fillStyle);
                    } else if (f.length == 3) {
                        Gizmos.rect(worldVerts[f[0]], worldVerts[f[1]], worldVerts[f[2]], worldVerts[f[0]], fillStyle);
                    }
                }
            }

            for (int[] e : uniqueEdges) {
                Gizmos.line(worldVerts[e[0]], worldVerts[e[1]], edgeCol, edgeWidth);
            }
        }
    }

    private static final Map<String, MeshData> CACHE = new HashMap<>();

    public static MeshData load(String resourcePath) {
        return CACHE.computeIfAbsent(resourcePath, ObjMeshLoader::readObj);
    }

    private static MeshData readObj(String resourcePath) {
        List<Vec3> verts = new ArrayList<>();
        List<int[]> faces = new ArrayList<>();
        Set<Long> edgeKeys = new HashSet<>();
        List<int[]> edges = new ArrayList<>();

        try (InputStream is = ObjMeshLoader.class.getResourceAsStream(resourcePath)) {
            if (is == null) {
                return new MeshData(verts, faces, edges);
            }
            BufferedReader br = new BufferedReader(new InputStreamReader(is, StandardCharsets.UTF_8));
            String line;
            while ((line = br.readLine()) != null) {
                line = line.trim();
                if (line.startsWith("v ")) {
                    String[] p = line.split("\\s+");
                    verts.add(new Vec3(Double.parseDouble(p[1]), Double.parseDouble(p[2]), Double.parseDouble(p[3])));
                } else if (line.startsWith("f ")) {
                    String[] p = line.split("\\s+");
                    int n = p.length - 1;
                    int[] idx = new int[n];
                    for (int i = 0; i < n; i++) {
                        String token = p[i + 1].split("/")[0];
                        idx[i] = Integer.parseInt(token) - 1;
                    }
                    faces.add(idx);
                    for (int i = 0; i < n; i++) {
                        int a = idx[i];
                        int b = idx[(i + 1) % n];
                        int lo = Math.min(a, b);
                        int hi = Math.max(a, b);
                        long key = ((long) lo << 32) | (hi & 0xFFFFFFFFL);
                        if (edgeKeys.add(key)) {
                            edges.add(new int[]{lo, hi});
                        }
                    }
                }
            }
        } catch (Exception ignored) {
        }
        return new MeshData(verts, faces, edges);
    }
}
