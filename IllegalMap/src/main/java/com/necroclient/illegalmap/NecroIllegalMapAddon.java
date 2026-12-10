package com.necroclient.illegalmap;

import com.necroclient.api.NecroAddon;
import com.necroclient.api.NecroAddonRegistry;
import com.necroclient.module.Module;
import com.necroclient.module.ModuleCategory;
import com.necroclient.module.ModuleManager;
import com.necroclient.module.setting.BoolSetting;
import com.necroclient.module.setting.SliderSetting;

/**
 * NecroClient addon hook for standalone IllegalMap.
 * Automatically discovered by NecroClient via the "necroclient-addon" Fabric entrypoint,
 * integrating IllegalMap into NecroClient's ESC ClickGUI, config.json, and HUD Layout Editor.
 */
public final class NecroIllegalMapAddon implements NecroAddon {
    private Module illegalMap;
    private SliderSetting scale;
    private BoolSetting labels;
    private BoolSetting players;
    private BoolSetting alwaysShow;

    @Override
    public String getAddonId() {
        return "illegalmap";
    }

    @Override
    public void onRegister(NecroAddonRegistry registry) {
        IllegalMapMod.markHookedByNecroClient();

        illegalMap = registry.registerModule(new Module(
            "IllegalMap",
            "Standalone core-hashing SkyBlock dungeon map (hooked addon)",
            ModuleCategory.HUD,
            true
        ));
        scale = illegalMap.addSetting(new SliderSetting("Scale", "Map HUD scale", 1.0, 0.7, 1.8, 0.1));
        labels = illegalMap.addSetting(new BoolSetting("Labels", "Show puzzle names, secrets & mimic tag", true));
        players = illegalMap.addSetting(new BoolSetting("Players", "Show live teammate markers", true));
        alwaysShow = illegalMap.addSetting(new BoolSetting("AlwaysShow", "Preview map frame outside Dungeons", false));

        registry.registerHudBox(
            "illegalmap",
            "DUNGEON MAP",
            8,
            94,
            () -> IllegalMapRenderer.computeBoxSize(scale.getValue()),
            () -> IllegalMapRenderer.computeBoxSize(scale.getValue())
        );

        registry.registerTickListener(mc -> {
            if (illegalMap.isEnabled()) {
                IllegalMapScanner.tick(mc);
            }
        });

        registry.registerHudRenderer((g, mc) -> {
            if (!illegalMap.isEnabled()) return;
            ModuleManager mm = ModuleManager.getInstance();
            int[] pos = mm.getHudPos("illegalmap", 8, mm.keystrokesHud.isEnabled() ? 94 : 10);
            IllegalMapRenderer.render(
                g, mc, pos[0], pos[1],
                scale.getValue(),
                labels.getValue(),
                players.getValue(),
                alwaysShow.getValue()
            );
        });
    }
}
