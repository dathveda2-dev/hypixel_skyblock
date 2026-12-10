package com.necroclient.api;

import com.necroclient.module.Module;
import com.necroclient.module.ModuleManager;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.IntSupplier;

/**
 * Central extension registry allowing standalone Fabric mods to hook seamlessly into
 * NecroClient's ClickGUI, config persistence, HUD Layout Editor, tick loop, and Vulkan/OpenGL renderers.
 */
public final class NecroAddonRegistry {
    public record HudBoxSpec(String key, String label, int defX, int defY, IntSupplier width, IntSupplier height) {}

    private static final NecroAddonRegistry INSTANCE = new NecroAddonRegistry();

    private final List<String> loadedAddons = new ArrayList<>();
    private final List<HudBoxSpec> hudBoxes = new ArrayList<>();
    private final List<Consumer<Minecraft>> tickListeners = new ArrayList<>();
    private final List<BiConsumer<GuiGraphicsExtractor, Minecraft>> hudRenderers = new ArrayList<>();
    private final List<Consumer<Minecraft>> worldRenderers = new ArrayList<>();

    private NecroAddonRegistry() {}

    public static NecroAddonRegistry getInstance() {
        return INSTANCE;
    }

    public void markAddonLoaded(String id) {
        if (id != null && !id.isEmpty() && !loadedAddons.contains(id)) {
            loadedAddons.add(id);
        }
    }

    public List<String> getLoadedAddons() {
        return Collections.unmodifiableList(loadedAddons);
    }

    public Module registerModule(Module module) {
        return ModuleManager.getInstance().registerExternal(module);
    }

    public void registerHudBox(String key, String label, int defX, int defY, int width, int height) {
        hudBoxes.add(new HudBoxSpec(key, label, defX, defY, () -> width, () -> height));
    }

    public void registerHudBox(String key, String label, int defX, int defY, IntSupplier width, IntSupplier height) {
        hudBoxes.add(new HudBoxSpec(key, label, defX, defY, width, height));
    }

    public void registerTickListener(Consumer<Minecraft> listener) {
        tickListeners.add(listener);
    }

    public void registerHudRenderer(BiConsumer<GuiGraphicsExtractor, Minecraft> renderer) {
        hudRenderers.add(renderer);
    }

    public void registerWorldRenderer(Consumer<Minecraft> renderer) {
        worldRenderers.add(renderer);
    }

    public List<HudBoxSpec> getHudBoxes() {
        return Collections.unmodifiableList(hudBoxes);
    }

    public void dispatchTick(Minecraft mc) {
        for (Consumer<Minecraft> l : tickListeners) {
            l.accept(mc);
        }
    }

    public void dispatchHud(GuiGraphicsExtractor g, Minecraft mc) {
        for (BiConsumer<GuiGraphicsExtractor, Minecraft> r : hudRenderers) {
            r.accept(g, mc);
        }
    }

    public void dispatchWorld(Minecraft mc) {
        for (Consumer<Minecraft> r : worldRenderers) {
            r.accept(mc);
        }
    }
}
