package com.scriptworks;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;

import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;

public class HudConfig {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Path CONFIG_DIR = FabricLoader.getInstance().getConfigDir().resolve("scriptworks");
    private static final Path CONFIG_PATH = CONFIG_DIR.resolve("config.json");
    private static final HudConfig INSTANCE = new HudConfig();

    private boolean hudEnabled = true;
    private boolean markersEnabled = true;
    private boolean stuckDetection = true;
    private int hudX = 10;
    private int hudY = 10;
    private double farmSpeed = 100.0;
    private String activeScript = "Garden_Farming";

    private HudConfig() {
        load();
    }

    public static HudConfig getInstance() {
        return INSTANCE;
    }

    public boolean isHudEnabled() {
        return hudEnabled;
    }

    public void setHudEnabled(boolean hudEnabled) {
        this.hudEnabled = hudEnabled;
        save();
    }

    public boolean isMarkersEnabled() {
        return markersEnabled;
    }

    public void setMarkersEnabled(boolean markersEnabled) {
        this.markersEnabled = markersEnabled;
        save();
    }

    public boolean isStuckDetection() {
        return stuckDetection;
    }

    public void setStuckDetection(boolean stuckDetection) {
        this.stuckDetection = stuckDetection;
        save();
    }

    public int getHudX() {
        return hudX;
    }

    public void setHudX(int hudX) {
        this.hudX = hudX;
        save();
    }

    public int getHudY() {
        return hudY;
    }

    public void setHudY(int hudY) {
        this.hudY = hudY;
        save();
    }

    public void setHudPosition(int x, int y) {
        this.hudX = x;
        this.hudY = y;
        save();
    }

    public double getFarmSpeed() {
        return farmSpeed;
    }

    public void setFarmSpeed(double farmSpeed) {
        this.farmSpeed = farmSpeed;
        save();
    }

    public String getActiveScript() {
        return activeScript;
    }

    public void setActiveScript(String activeScript) {
        this.activeScript = activeScript;
        save();
    }

    public synchronized void load() {
        if (!Files.exists(CONFIG_PATH)) {
            save();
            return;
        }

        try (Reader reader = Files.newBufferedReader(CONFIG_PATH)) {
            HudConfig loaded = GSON.fromJson(reader, HudConfig.class);
            if (loaded != null) {
                this.hudEnabled = loaded.hudEnabled;
                this.markersEnabled = loaded.markersEnabled;
                this.stuckDetection = loaded.stuckDetection;
                this.hudX = loaded.hudX;
                this.hudY = loaded.hudY;
                if (loaded.farmSpeed > 0) {
                    this.farmSpeed = loaded.farmSpeed;
                }
                if (loaded.activeScript != null && !loaded.activeScript.isEmpty()) {
                    this.activeScript = loaded.activeScript;
                }
            }
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    public synchronized void save() {
        try {
            if (!Files.exists(CONFIG_DIR)) {
                Files.createDirectories(CONFIG_DIR);
            }
            try (Writer writer = Files.newBufferedWriter(CONFIG_PATH)) {
                GSON.toJson(this, writer);
            }
        } catch (Exception e) {
            e.printStackTrace();
        }
    }
}
