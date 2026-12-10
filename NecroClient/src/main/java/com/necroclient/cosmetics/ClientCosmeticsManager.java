package com.necroclient.cosmetics;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.core.ClientAsset;
import net.minecraft.resources.Identifier;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Base64;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Fetches and caches public third-party client capes/cosmetics
 * (OptiFine, LabyMod, MinecraftCapes, Cosmetica, Cloaks+, and capes.dev)
 * for all players in the world.
 */
public final class ClientCosmeticsManager {
    private static final ExecutorService EXECUTOR = Executors.newFixedThreadPool(2, r -> {
        Thread t = new Thread(r, "NecroClient-Cosmetics");
        t.setDaemon(true);
        return t;
    });

    private static final HttpClient HTTP = HttpClient.newBuilder()
        .connectTimeout(Duration.ofSeconds(4))
        .followRedirects(HttpClient.Redirect.NORMAL)
        .build();

    private static final Map<UUID, CosmeticProfile> CACHE = new ConcurrentHashMap<>();
    private static final Set<UUID> IN_FLIGHT = ConcurrentHashMap.newKeySet();

    private ClientCosmeticsManager() {}

    public static final class CosmeticProfile {
        public final ClientAsset.Texture capeTexture;
        public final String provider;
        public final String requestedMode;

        public CosmeticProfile(ClientAsset.Texture capeTexture, String provider, String requestedMode) {
            this.capeTexture = capeTexture;
            this.provider = provider;
            this.requestedMode = requestedMode;
        }
    }

    public static void clearCache() {
        CACHE.clear();
    }

    public static ClientAsset.Texture getCapeTexture(UUID uuid, String username, String providerMode) {
        if (uuid == null) return null;
        String mode = providerMode == null ? "Auto" : providerMode;
        CosmeticProfile cached = CACHE.get(uuid);
        if (cached != null && mode.equals(cached.requestedMode)) {
            return cached.capeTexture;
        }
        if (IN_FLIGHT.add(uuid)) {
            EXECUTOR.submit(() -> fetchAndRegister(uuid, username, mode));
        }
        return cached != null ? cached.capeTexture : null;
    }

    private static void fetchAndRegister(UUID uuid, String username, String providerMode) {
        try {
            String undashed = uuid.toString().replace("-", "");
            String dashed = uuid.toString();
            byte[] pngBytes = null;
            String foundProvider = null;

            String mode = providerMode == null ? "Auto" : providerMode;

            if ("Auto".equals(mode)) {
                // 1. Try capes.dev aggregator first (OptiFine, LabyMod, MinecraftCapes, Wynntils, Cloaks+)
                FetchResult res = fetchFromCapesDev(undashed);
                if (res != null) {
                    pngBytes = res.bytes;
                    foundProvider = res.provider;
                }
                // 2. Fallback direct checks if capes.dev returned nothing
                if (pngBytes == null && username != null && !username.isEmpty()) {
                    pngBytes = fetchBytes("http://s.optifine.net/capes/" + encode(username) + ".png");
                    if (pngBytes != null) foundProvider = "OptiFine";
                }
                if (pngBytes == null) {
                    pngBytes = fetchBytes("https://dl.labymod.net/capes/" + dashed);
                    if (pngBytes != null) foundProvider = "LabyMod";
                }
                if (pngBytes == null) {
                    pngBytes = fetchFromMinecraftCapes(undashed);
                    if (pngBytes != null) foundProvider = "MinecraftCapes";
                }
                if (pngBytes == null) {
                    pngBytes = fetchFromCosmetica(undashed);
                    if (pngBytes != null) foundProvider = "Cosmetica";
                }
                if (pngBytes == null && username != null && !username.isEmpty()) {
                    pngBytes = fetchBytes("https://server.cloaksplus.com/capes/" + encode(username) + ".png");
                    if (pngBytes != null) foundProvider = "Cloaks+";
                }
            } else if ("OptiFine".equals(mode) && username != null && !username.isEmpty()) {
                pngBytes = fetchBytes("http://s.optifine.net/capes/" + encode(username) + ".png");
                foundProvider = "OptiFine";
            } else if ("LabyMod".equals(mode)) {
                pngBytes = fetchBytes("https://dl.labymod.net/capes/" + dashed);
                foundProvider = "LabyMod";
            } else if ("MinecraftCapes".equals(mode)) {
                pngBytes = fetchFromMinecraftCapes(undashed);
                foundProvider = "MinecraftCapes";
            } else if ("Cosmetica".equals(mode)) {
                pngBytes = fetchFromCosmetica(undashed);
                foundProvider = "Cosmetica";
            } else if ("Cloaks+".equals(mode) && username != null && !username.isEmpty()) {
                pngBytes = fetchBytes("https://server.cloaksplus.com/capes/" + encode(username) + ".png");
                foundProvider = "Cloaks+";
            }

            if (pngBytes == null || pngBytes.length < 32) {
                CACHE.put(uuid, new CosmeticProfile(null, "none", mode));
                return;
            }

            NativeImage raw = NativeImage.read(pngBytes);
            NativeImage normalized = normalizeCapeImage(raw);
            if (normalized != raw) {
                raw.close();
            }

            Identifier texId = Identifier.fromNamespaceAndPath("necroclient", "client_cape/" + undashed);
            String finalProvider = foundProvider != null ? foundProvider : mode;
            Minecraft mc = Minecraft.getInstance();
            if (mc != null) {
                mc.execute(() -> {
                    try {
                        mc.getTextureManager().register(texId, new DynamicTexture(() -> texId.toString(), normalized));
                        CACHE.put(uuid, new CosmeticProfile(new ClientAsset.ResourceTexture(texId, texId), finalProvider, mode));
                    } catch (Throwable t) {
                        normalized.close();
                        CACHE.put(uuid, new CosmeticProfile(null, "error", mode));
                    }
                });
            } else {
                normalized.close();
                CACHE.put(uuid, new CosmeticProfile(null, "none", mode));
            }
        } catch (Throwable ignored) {
            CACHE.put(uuid, new CosmeticProfile(null, "none", providerMode == null ? "Auto" : providerMode));
        } finally {
            IN_FLIGHT.remove(uuid);
        }
    }

    private record FetchResult(byte[] bytes, String provider) {}

    private static FetchResult fetchFromCapesDev(String undashedUuid) {
        String body = fetchString("https://api.capes.dev/load/" + undashedUuid);
        if (body == null || body.isEmpty()) return null;
        try {
            JsonObject root = JsonParser.parseString(body).getAsJsonObject();
            String[] order = {"optifine", "labymod", "minecraftcapes", "cloaksplus", "wynntils"};
            for (String key : order) {
                if (!root.has(key) || !root.get(key).isJsonObject()) continue;
                JsonObject entry = root.getAsJsonObject(key);
                if (!entry.has("exists") || !entry.get("exists").getAsBoolean()) continue;

                String url = extractCapeUrl(entry);
                if (url != null) {
                    byte[] bytes = fetchBytes(url);
                    if (bytes != null) return new FetchResult(bytes, key);
                }
            }
        } catch (Throwable ignored) {}
        return null;
    }

    private static String extractCapeUrl(JsonObject entry) {
        if (entry.has("imageUrls") && entry.get("imageUrls").isJsonObject()) {
            JsonObject urls = entry.getAsJsonObject("imageUrls");
            if (urls.has("still") && urls.get("still").isJsonObject()) {
                JsonObject still = urls.getAsJsonObject("still");
                if (still.has("full") && still.get("full").isJsonPrimitive()) {
                    return still.get("full").getAsString();
                }
            }
        }
        if (entry.has("stillImageUrl") && entry.get("stillImageUrl").isJsonPrimitive()) {
            return entry.get("stillImageUrl").getAsString();
        }
        if (entry.has("imageUrl") && entry.get("imageUrl").isJsonPrimitive()) {
            return entry.get("imageUrl").getAsString();
        }
        return null;
    }

    private static byte[] fetchFromMinecraftCapes(String undashedUuid) {
        String body = fetchString("https://api.minecraftcapes.net/profile/" + undashedUuid);
        if (body == null || body.isEmpty()) return null;
        try {
            JsonObject root = JsonParser.parseString(body).getAsJsonObject();
            if (!root.has("textures") || !root.get("textures").isJsonObject()) return null;
            JsonObject textures = root.getAsJsonObject("textures");
            if (!textures.has("cape") || textures.get("cape").isJsonNull()) return null;
            JsonElement capeEl = textures.get("cape");
            if (!capeEl.isJsonPrimitive()) return null;
            String val = capeEl.getAsString();
            if (val.isEmpty()) return null;
            if (val.startsWith("http://") || val.startsWith("https://")) {
                return fetchBytes(val);
            }
            // Strip optional data URI prefix and decode base64
            int comma = val.indexOf(',');
            String b64 = comma >= 0 ? val.substring(comma + 1) : val;
            return Base64.getDecoder().decode(b64);
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static byte[] fetchFromCosmetica(String undashedUuid) {
        String body = fetchString("https://api.cosmetica.cc/v2/get/info?user=" + undashedUuid);
        if (body == null || body.isEmpty()) return null;
        try {
            JsonObject root = JsonParser.parseString(body).getAsJsonObject();
            if (!root.has("cape") || !root.get("cape").isJsonObject()) return null;
            JsonObject cape = root.getAsJsonObject("cape");
            String url = null;
            if (cape.has("image") && cape.get("image").isJsonPrimitive()) {
                url = cape.get("image").getAsString();
            } else if (cape.has("url") && cape.get("url").isJsonPrimitive()) {
                url = cape.get("url").getAsString();
            }
            if (url != null && (url.startsWith("http://") || url.startsWith("https://"))) {
                return fetchBytes(url);
            }
        } catch (Throwable ignored) {}
        return null;
    }

    /**
     * Normalizes OptiFine/third-party cape dimensions (e.g. 46x22, 92x44, or animated strips)
     * into a standard 2:1 power-of-two canvas (e.g. 64x32 or 128x64) so vanilla CapeLayer UVs align.
     */
    private static NativeImage normalizeCapeImage(NativeImage src) throws IOException {
        int srcW = src.getWidth();
        int srcH = src.getHeight();
        // If animated vertical strip (e.g. 64x320), use only the first frame height (srcW / 2)
        int frameH = (srcH > srcW) ? Math.max(1, srcW / 2) : srcH;

        int targetW = 64;
        int targetH = 32;
        while (targetW < srcW || targetH < frameH) {
            targetW *= 2;
            targetH *= 2;
        }
        if (srcW == targetW && srcH == targetH) {
            return src;
        }
        NativeImage out = new NativeImage(targetW, targetH, true);
        int copyW = Math.min(srcW, targetW);
        int copyH = Math.min(frameH, targetH);
        for (int y = 0; y < copyH; y++) {
            for (int x = 0; x < copyW; x++) {
                out.setPixel(x, y, src.getPixel(x, y));
            }
        }
        return out;
    }

    private static byte[] fetchBytes(String url) {
        try {
            HttpRequest req = HttpRequest.newBuilder(URI.create(url))
                .timeout(Duration.ofSeconds(4))
                .header("User-Agent", "NecroClient/1.0")
                .GET()
                .build();
            HttpResponse<byte[]> resp = HTTP.send(req, HttpResponse.BodyHandlers.ofByteArray());
            if (resp.statusCode() == 200 && resp.body() != null && resp.body().length > 0) {
                return resp.body();
            }
        } catch (Throwable ignored) {}
        return null;
    }

    private static String fetchString(String url) {
        byte[] bytes = fetchBytes(url);
        return bytes != null ? new String(bytes, StandardCharsets.UTF_8) : null;
    }

    private static String encode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }
}
