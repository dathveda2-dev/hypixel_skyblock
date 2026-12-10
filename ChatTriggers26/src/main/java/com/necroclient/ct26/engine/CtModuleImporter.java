package com.necroclient.ct26.engine;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Comparator;
import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/**
 * Safe, asynchronous /ct import & /ct delete manager for ChatTriggers 26.2.
 * Downloads official modules from chattriggers.com (trying modVersion=3.0.0 first,
 * falling back to 2.2.1), enforces strict ZIP-slip protection inside config/ChatTriggers/modules/,
 * resolves "requires" dependencies, and hot-reloads the runtime.
 */
public final class CtModuleImporter {
    private static final HttpClient HTTP = HttpClient.newBuilder()
        .followRedirects(HttpClient.Redirect.NORMAL)
        .connectTimeout(Duration.ofSeconds(10))
        .build();

    private CtModuleImporter() {}

    public static void importModuleAsync(String moduleName) {
        if (moduleName == null || moduleName.isBlank()) return;
        String clean = moduleName.trim();
        sendChat("Downloading module §e" + clean + "§f from chattriggers.com...");

        CompletableFuture.runAsync(() -> {
            Set<String> visited = new HashSet<>();
            boolean ok = downloadRecursive(clean, visited);
            Minecraft mc = Minecraft.getInstance();
            if (mc != null) {
                mc.execute(() -> {
                    if (ok) {
                        int total = CtRuntime.getInstance().reloadAll();
                        sendChat("§aSuccessfully imported §f" + clean + " §7(reloaded " + total + " modules).");
                    } else {
                        sendChat("§cCould not import §f" + clean + " §7(module not found or network error).");
                    }
                });
            }
        });
    }

    private static boolean downloadRecursive(String moduleName, Set<String> visited) {
        String key = moduleName.toLowerCase();
        if (!visited.add(key)) return true;

        Path modulesDir = CtRuntime.getInstance().getModulesDir();
        String encoded = URLEncoder.encode(moduleName, StandardCharsets.UTF_8);

        // Try CT 3.0.0 release first, then fall back to 2.2.1 legacy release
        byte[] zipBytes = fetchZip("https://chattriggers.com/api/modules/" + encoded + "/scripts?modVersion=3.0.0");
        if (zipBytes == null) {
            zipBytes = fetchZip("https://chattriggers.com/api/modules/" + encoded + "/scripts?modVersion=2.2.1");
        }
        if (zipBytes == null) {
            return false;
        }

        try {
            Path extractedRoot = extractZipSafely(zipBytes, modulesDir, moduleName);
            // Resolve any declared dependencies in metadata.json ("requires": [...])
            Path metaPath = extractedRoot.resolve("metadata.json");
            if (Files.exists(metaPath)) {
                JsonObject meta = JsonParser.parseString(Files.readString(metaPath, StandardCharsets.UTF_8)).getAsJsonObject();
                if (meta.has("requires") && meta.get("requires").isJsonArray()) {
                    for (JsonElement depEl : meta.getAsJsonArray("requires")) {
                        String dep = depEl.getAsString().trim();
                        if (dep.isEmpty()) continue;
                        if (!Files.exists(modulesDir.resolve(dep))) {
                            sendChat("§7Installing dependency: §e" + dep);
                            downloadRecursive(dep, visited);
                        }
                    }
                }
            }
            return true;
        } catch (Exception e) {
            sendChat("§cFailed extracting " + moduleName + ": " + e.getMessage());
            return false;
        }
    }

    private static byte[] fetchZip(String url) {
        try {
            HttpRequest req = HttpRequest.newBuilder(URI.create(url))
                .timeout(Duration.ofSeconds(15))
                .header("User-Agent", "ChatTriggers26/1.0.0")
                .GET()
                .build();
            HttpResponse<byte[]> resp = HTTP.send(req, HttpResponse.BodyHandlers.ofByteArray());
            if (resp.statusCode() == 200 && resp.body() != null && resp.body().length > 4) {
                // Verify ZIP magic header ('P','K')
                byte[] b = resp.body();
                if (b[0] == 0x50 && b[1] == 0x4B) {
                    return b;
                }
            }
        } catch (Exception ignored) {
        }
        return null;
    }

    private static Path extractZipSafely(byte[] zipBytes, Path modulesDir, String fallbackName) throws IOException {
        Path normalizedBase = modulesDir.toAbsolutePath().normalize();
        Path detectedRoot = normalizedBase.resolve(fallbackName);

        try (ZipInputStream zis = new ZipInputStream(new ByteArrayInputStream(zipBytes))) {
            ZipEntry entry;
            boolean first = true;
            while ((entry = zis.getNextEntry()) != null) {
                String entryName = entry.getName().replace('\\', '/');
                if (entryName.isEmpty() || entryName.startsWith("/") || entryName.contains("..")) {
                    continue;
                }
                Path dest = normalizedBase.resolve(entryName).normalize();
                if (!dest.startsWith(normalizedBase)) {
                    throw new SecurityException("Blocked ZIP-slip entry: " + entryName);
                }

                if (first) {
                    first = false;
                    int slash = entryName.indexOf('/');
                    if (slash > 0) {
                        detectedRoot = normalizedBase.resolve(entryName.substring(0, slash)).normalize();
                    }
                }

                if (entry.isDirectory()) {
                    Files.createDirectories(dest);
                } else {
                    Files.createDirectories(dest.getParent());
                    Files.write(dest, zis.readAllBytes());
                }
                zis.closeEntry();
            }
        }
        return detectedRoot;
    }

    public static boolean deleteModule(String moduleName) {
        if (moduleName == null || moduleName.isBlank()) return false;
        Path modulesDir = CtRuntime.getInstance().getModulesDir().toAbsolutePath().normalize();
        Path target = modulesDir.resolve(moduleName.trim()).normalize();
        if (!target.startsWith(modulesDir) || target.equals(modulesDir) || !Files.exists(target)) {
            return false;
        }
        try (Stream<Path> walk = Files.walk(target)) {
            walk.sorted(Comparator.reverseOrder()).forEach(p -> {
                try {
                    Files.deleteIfExists(p);
                } catch (IOException ignored) {
                }
            });
            CtRuntime.getInstance().reloadAll();
            return true;
        } catch (IOException e) {
            return false;
        }
    }

    private static void sendChat(String msg) {
        Minecraft mc = Minecraft.getInstance();
        if (mc != null && mc.player != null) {
            mc.execute(() -> {
                if (mc.player != null) {
                    mc.player.sendSystemMessage(Component.literal("§8[§aCT26§8] §f" + msg));
                }
            });
        }
    }
}
