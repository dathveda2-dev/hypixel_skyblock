package com.necroclient.ct26.engine;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.necroclient.ct26.api.CtApiBridge;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import org.mozilla.javascript.ClassShutter;
import org.mozilla.javascript.Context;
import org.mozilla.javascript.Function;
import org.mozilla.javascript.Scriptable;
import org.mozilla.javascript.ScriptableObject;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.stream.Stream;

/**
 * Sandboxed Mozilla Rhino JavaScript engine for ChatTriggers 26.2.
 * - Anti-RAT ClassShutter blocks arbitrary Java.type() reflection, file I/O, and network access.
 * - Transpiles common ES6 import/export syntax so both legacy 2.x/3.x and modern CT26 modules run cleanly.
 * - Supports live /ct load hot-reloading without restarting Minecraft.
 */
public final class CtRuntime {
    private static final CtRuntime INSTANCE = new CtRuntime();

    private final List<CtTrigger> triggers = new CopyOnWriteArrayList<>();
    private final List<String> loadedModules = new ArrayList<>();
    private final List<ScheduledTask> scheduledTasks = new CopyOnWriteArrayList<>();

    private ScriptableObject globalScope;
    private Path rootDir;
    private Path modulesDir;
    private boolean sandboxEnabled = true;

    private record ScheduledTask(Function fn, long fireAtMs, long repeatMs) {}

    private CtRuntime() {}

    public static CtRuntime getInstance() {
        return INSTANCE;
    }

    public void setSandboxEnabled(boolean enabled) {
        this.sandboxEnabled = enabled;
    }

    public boolean isSandboxEnabled() {
        return sandboxEnabled;
    }

    public List<String> getLoadedModules() {
        return Collections.unmodifiableList(loadedModules);
    }

    public List<CtTrigger> getTriggers() {
        return triggers;
    }

    public Path getModulesDir() {
        ensureDirs();
        return modulesDir;
    }

    private void ensureDirs() {
        if (rootDir == null) {
            rootDir = FabricLoader.getInstance().getConfigDir().resolve("ChatTriggers").toAbsolutePath().normalize();
            modulesDir = rootDir.resolve("modules");
            CtApiBridge.setRootDir(rootDir);
        }
        try {
            Files.createDirectories(modulesDir);
            createStarterModuleIfEmpty();
        } catch (IOException ignored) {
        }
    }

    private void createStarterModuleIfEmpty() throws IOException {
        try (Stream<Path> s = Files.list(modulesDir)) {
            if (s.findAny().isPresent()) return;
        }
        Path exDir = modulesDir.resolve("ExampleCT26");
        Files.createDirectories(exDir);
        Files.writeString(exDir.resolve("metadata.json"), """
            {
              "name": "ExampleCT26",
              "creator": "NecroClient",
              "version": "1.0.0",
              "entry": "index.js"
            }
            """, StandardCharsets.UTF_8);
        Files.writeString(exDir.resolve("index.js"), """
            // Example ChatTriggers 26.2 module (Vulkan + OpenGL native, Anti-RAT sandboxed!)
            // Edit this file and run /ct load in-game to hot-reload without restarting Minecraft.

            register("command", () => {
                ChatLib.chat("&8[&aCT26&8] &fHello from &aExampleCT26&f! FPS: &e" + Client.getFPS());
            }).setName("cthello");

            register("chat", (msg) => {
                // Example chat trigger (uncomment to test)
                // ChatLib.actionBar("&aChat trigger fired!");
            }).setCriteria("Example trigger text");
            """, StandardCharsets.UTF_8);
    }

    public synchronized int reloadAll() {
        ensureDirs();
        triggers.clear();
        loadedModules.clear();
        scheduledTasks.clear();

        Context cx = enterSandboxedContext();
        try {
            globalScope = cx.initSafeStandardObjects();
            installGlobals(cx, globalScope);

            try (Stream<Path> dirs = Files.list(modulesDir)) {
                List<Path> modDirs = dirs.filter(Files::isDirectory).sorted().toList();
                for (Path modDir : modDirs) {
                    loadModuleDir(cx, modDir);
                }
            } catch (IOException e) {
                logError("Failed listing modules: " + e.getMessage());
            }
        } finally {
            Context.exit();
        }
        return loadedModules.size();
    }

    private void loadModuleDir(Context cx, Path modDir) {
        String modName = modDir.getFileName().toString();
        String entryFile = "index.js";

        Path metaPath = modDir.resolve("metadata.json");
        if (Files.exists(metaPath)) {
            try {
                JsonObject meta = JsonParser.parseString(Files.readString(metaPath, StandardCharsets.UTF_8)).getAsJsonObject();
                if (meta.has("entry")) {
                    entryFile = meta.get("entry").getAsString();
                }
            } catch (Exception e) {
                logError("[" + modName + "] Invalid metadata.json: " + e.getMessage());
            }
        }

        Path entryPath = modDir.resolve(entryFile).normalize();
        if (!entryPath.startsWith(modDir) || !Files.exists(entryPath)) {
            return;
        }

        try {
            String raw = Files.readString(entryPath, StandardCharsets.UTF_8);
            String js = transpileModuleSyntax(raw);
            Scriptable modScope = cx.newObject(globalScope);
            modScope.setPrototype(globalScope);
            modScope.setParentScope(null);

            // Inject module-local require() + exports + module
            Scriptable exportsObj = cx.newObject(modScope);
            Scriptable moduleObj = cx.newObject(modScope);
            ScriptableObject.putProperty(moduleObj, "exports", exportsObj);
            ScriptableObject.putProperty(modScope, "exports", exportsObj);
            ScriptableObject.putProperty(modScope, "module", moduleObj);
            ScriptableObject.putProperty(modScope, "__moduleName", modName);
            ScriptableObject.putProperty(modScope, "__moduleDir", modDir.toString());

            cx.evaluateString(modScope, js, modName + "/" + entryFile, 1, null);
            loadedModules.add(modName);
        } catch (Exception e) {
            logError("[" + modName + "] Load error: " + e.getMessage());
        }
    }

    private void installGlobals(Context cx, ScriptableObject scope) {
        ScriptableObject.putProperty(scope, "ChatLib", Context.javaToJS(new CtApiBridge.ChatLibApi(), scope));
        ScriptableObject.putProperty(scope, "Player", Context.javaToJS(new CtApiBridge.PlayerApi(), scope));
        ScriptableObject.putProperty(scope, "World", Context.javaToJS(new CtApiBridge.WorldApi(), scope));
        ScriptableObject.putProperty(scope, "Client", Context.javaToJS(new CtApiBridge.ClientApi(), scope));
        ScriptableObject.putProperty(scope, "Scoreboard", Context.javaToJS(new CtApiBridge.ScoreboardApi(), scope));
        ScriptableObject.putProperty(scope, "TabList", Context.javaToJS(new CtApiBridge.TabListApi(), scope));
        ScriptableObject.putProperty(scope, "Renderer", Context.javaToJS(new CtApiBridge.RendererApi(), scope));
        ScriptableObject.putProperty(scope, "RenderLib", Context.javaToJS(new CtApiBridge.RenderLibApi(), scope));
        ScriptableObject.putProperty(scope, "FileLib", Context.javaToJS(new CtApiBridge.FileLibApi(), scope));
        ScriptableObject.putProperty(scope, "__ctHost", Context.javaToJS(this, scope));

        // Bootstrap JS compatibility layer: register(), cancel(), require(), PogObject, Tessellator, console, setTimeout
        String compatJs = """
            function register(type, cb) {
                return __ctHost.createTrigger(String(type), cb);
            }
            function cancel(event) {
                if (event && typeof event.cancel === "function") event.cancel();
            }
            function print(msg) { ChatLib.chat(String(msg)); }
            var console = {
                log: function() { ChatLib.chat(Array.prototype.slice.call(arguments).join(" ")); },
                warn: function() { ChatLib.chat("&e[CT26 WARN] " + Array.prototype.slice.call(arguments).join(" ")); },
                error: function() { ChatLib.chat("&c[CT26 ERR] " + Array.prototype.slice.call(arguments).join(" ")); }
            };
            function setTimeout(fn, ms) { __ctHost.schedule(fn, Number(ms) || 0, 0); }
            function setInterval(fn, ms) { __ctHost.schedule(fn, Number(ms) || 50, Math.max(50, Number(ms) || 50)); }

            // Built-in PogObject (sandboxes JSON inside config/ChatTriggers/modules/<mod>/)
            function PogObject(moduleName, defaultObj, fileName) {
                var fname = fileName || ".data.json";
                var data = Object.assign({}, defaultObj || {});
                try {
                    var raw = FileLib.read(moduleName, fname);
                    if (raw) Object.assign(data, JSON.parse(raw));
                } catch (e) {}
                data.save = function() {
                    var copy = Object.assign({}, data);
                    delete copy.save;
                    FileLib.write(moduleName, fname, JSON.stringify(copy, null, 2));
                };
                return data;
            }

            // Compatibility require() supporting RenderLib, PogData, Vigilance, and local relative files
            function require(id) {
                var name = String(id);
                if (name === "RenderLib" || name === "RenderLibV2" || name === "RenderLib/index.js") return RenderLib;
                if (name === "PogData" || name === "PogData/index.js") return PogObject;
                if (name === "Vigilance" || name === "Amaterasu") {
                    return {
                        Vigilant: function() { return function(cls) { return cls; }; },
                        SwitchProperty: function() { return function() {}; },
                        SliderProperty: function() { return function() {}; },
                        TextProperty: function() { return function() {}; },
                        SelectorProperty: function() { return function() {}; },
                        ColorProperty: function() { return function() {}; }
                    };
                }
                return __ctHost.requireRelative(typeof __moduleName !== "undefined" ? __moduleName : "", name);
            }
            """;
        cx.evaluateString(scope, compatJs, "ct26-compat-bootstrap.js", 1, null);
    }

    public CtTrigger createTrigger(String type, Function cb) {
        CtTrigger t = new CtTrigger(type, cb);
        triggers.add(t);
        return t;
    }

    public void schedule(Function fn, long delayMs, long repeatMs) {
        scheduledTasks.add(new ScheduledTask(fn, System.currentTimeMillis() + Math.max(0L, delayMs), repeatMs));
    }

    public Object requireRelative(String moduleName, String relPath) {
        if (moduleName == null || moduleName.isEmpty() || relPath == null) return null;
        String clean = relPath.endsWith(".js") ? relPath : relPath + ".js";
        Path modDir = modulesDir.resolve(moduleName).normalize();
        Path target = modDir.resolve(clean).normalize();
        if (!target.startsWith(modDir) || !Files.exists(target)) {
            return null;
        }
        Context cx = Context.getCurrentContext();
        if (cx == null) return null;
        try {
            String js = transpileModuleSyntax(Files.readString(target, StandardCharsets.UTF_8));
            Scriptable subScope = cx.newObject(globalScope);
            subScope.setPrototype(globalScope);
            subScope.setParentScope(null);
            Scriptable exportsObj = cx.newObject(subScope);
            Scriptable moduleObj = cx.newObject(subScope);
            ScriptableObject.putProperty(moduleObj, "exports", exportsObj);
            ScriptableObject.putProperty(subScope, "exports", exportsObj);
            ScriptableObject.putProperty(subScope, "module", moduleObj);
            ScriptableObject.putProperty(subScope, "__moduleName", moduleName);
            cx.evaluateString(subScope, js, moduleName + "/" + clean, 1, null);
            return ScriptableObject.getProperty(moduleObj, "exports");
        } catch (Exception e) {
            logError("require(" + relPath + ") failed: " + e.getMessage());
            return null;
        }
    }

    /**
     * Lightweight ES6 import/export transpiler so modern CTJS modules run directly in Rhino.
     */
    private static String transpileModuleSyntax(String src) {
        String out = src;
        // import Foo from "Bar" -> var Foo = require("Bar");
        out = out.replaceAll("(?m)^\\s*import\\s+([A-Za-z_$][\\w$]*)\\s+from\\s+[\"']([^\"']+)[\"']\\s*;?", "var $1 = require(\"$2\");");
        // import { a, b } from "Bar" -> var { a, b } = require("Bar");
        out = out.replaceAll("(?m)^\\s*import\\s+(\\{[^}]+\\})\\s+from\\s+[\"']([^\"']+)[\"']\\s*;?", "var $1 = require(\"$2\");");
        // import "Bar" -> require("Bar");
        out = out.replaceAll("(?m)^\\s*import\\s+[\"']([^\"']+)[\"']\\s*;?", "require(\"$1\");");
        // export default X -> module.exports = X
        out = out.replaceAll("(?m)^\\s*export\\s+default\\s+", "module.exports = ");
        // export function/const/let/var foo -> exports.foo = ...
        out = out.replaceAll("(?m)^\\s*export\\s+(const|let|var)\\s+([A-Za-z_$][\\w$]*)\\s*=", "var $2 = exports.$2 =");
        out = out.replaceAll("(?m)^\\s*export\\s+function\\s+([A-Za-z_$][\\w$]*)", "exports.$1 = function $1");
        return out;
    }

    // =========================================================================
    // Event Dispatchers (called from Fabric hooks)
    // =========================================================================
    public void onTick() {
        if (globalScope == null) return;
        long now = System.currentTimeMillis();

        // Run scheduled timers
        for (ScheduledTask task : scheduledTasks) {
            if (now >= task.fireAtMs()) {
                scheduledTasks.remove(task);
                invoke(task.fn());
                if (task.repeatMs() > 0L) {
                    scheduledTasks.add(new ScheduledTask(task.fn(), now + task.repeatMs(), task.repeatMs()));
                }
            }
        }

        for (CtTrigger t : triggers) {
            if (!t.isRegistered()) continue;
            if ("tick".equals(t.type)) {
                invoke(t.callback);
            } else if ("step".equals(t.type) && t.shouldStepFire(now)) {
                invoke(t.callback);
            }
        }
    }

    public boolean onChat(Component message, boolean actionBar) {
        if (globalScope == null || message == null) return false;
        String formatted = message.getString();
        String clean = formatted.replaceAll("§.", "");
        String targetType = actionBar ? "actionbar" : "chat";
        CtTrigger.CtEvent ev = new CtTrigger.CtEvent(formatted);

        for (CtTrigger t : triggers) {
            if (!t.isRegistered() || !targetType.equals(t.type)) continue;
            Object[] args = t.matchChat(clean, formatted, ev);
            if (args != null) {
                invoke(t.callback, args);
            }
        }
        return ev.cancelled;
    }

    public void onRenderOverlay(GuiGraphicsExtractor g) {
        if (globalScope == null) return;
        CtApiBridge.setCurrentGui(g);
        try {
            for (CtTrigger t : triggers) {
                if (t.isRegistered() && "renderoverlay".equals(t.type)) {
                    invoke(t.callback);
                }
            }
        } finally {
            CtApiBridge.setCurrentGui(null);
        }
    }

    public void onRenderWorld(float partialTicks) {
        if (globalScope == null) return;
        for (CtTrigger t : triggers) {
            if (t.isRegistered() && "renderworld".equals(t.type)) {
                invoke(t.callback, partialTicks);
            }
        }
    }

    public boolean dispatchCommand(String name, String[] args) {
        if (globalScope == null || name == null) return false;
        String lower = name.toLowerCase(Locale.ROOT);
        boolean handled = false;
        for (CtTrigger t : triggers) {
            if (!t.isRegistered() || !"command".equals(t.type)) continue;
            if (lower.equals(t.getCommandName()) || t.getAliases().contains(lower)) {
                invoke(t.callback, (Object[]) args);
                handled = true;
            }
        }
        return handled;
    }

    public void dispatchSimple(String type) {
        if (globalScope == null) return;
        String lower = type.toLowerCase(Locale.ROOT);
        for (CtTrigger t : triggers) {
            if (t.isRegistered() && lower.equals(t.type)) {
                invoke(t.callback);
            }
        }
    }

    private void invoke(Function fn, Object... args) {
        Context cx = enterSandboxedContext();
        try {
            fn.call(cx, globalScope, globalScope, args == null ? new Object[0] : args);
        } catch (Exception e) {
            logError("Runtime error: " + e.getMessage());
        } finally {
            Context.exit();
        }
    }

    private Context enterSandboxedContext() {
        Context cx = Context.enter();
        cx.setLanguageVersion(Context.VERSION_ES6);
        cx.setInterpretedMode(true);
        if (sandboxEnabled) {
            cx.setClassShutter(SANDBOX_SHUTTER);
        }
        return cx;
    }

    private static final ClassShutter SANDBOX_SHUTTER = className ->
        className.startsWith("com.necroclient.ct26.api.")
            || className.startsWith("com.necroclient.ct26.engine.CtTrigger")
            || className.equals("com.necroclient.ct26.engine.CtRuntime")
            || className.equals("java.lang.String")
            || className.equals("java.lang.Number")
            || className.equals("java.lang.Boolean")
            || className.equals("java.lang.Math");

    private static void logError(String msg) {
        Minecraft mc = Minecraft.getInstance();
        if (mc != null && mc.player != null) {
            mc.execute(() -> {
                if (mc.player != null) {
                    mc.player.sendSystemMessage(Component.literal("§8[§cCT26§8] §c" + msg));
                }
            });
        }
    }
}
