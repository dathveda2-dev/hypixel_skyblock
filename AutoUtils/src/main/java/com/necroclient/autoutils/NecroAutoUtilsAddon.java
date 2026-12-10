package com.necroclient.autoutils;

import com.necroclient.api.NecroAddon;
import com.necroclient.api.NecroAddonRegistry;
import com.necroclient.autoutils.fishing.NecroAutoFishingFeature;
import com.necroclient.module.Module;
import com.necroclient.module.ModuleCategory;
import com.necroclient.module.setting.BoolSetting;
import com.necroclient.module.setting.SliderSetting;

/**
 * NecroClient addon hook for AutoUtils.
 * Automatically discovered via "necroclient-addon" entrypoint and registered in NecroClient's ClickGUI.
 */
public final class NecroAutoUtilsAddon implements NecroAddon {
    private Module autoExp;
    private BoolSetting chronomatron;
    private BoolSetting ultrasequencer;
    private SliderSetting clickDelay;
    private SliderSetting delayJitter;
    private SliderSetting chronoMax;
    private SliderSetting ultraMax;
    private SliderSetting serumCount;
    private BoolSetting closeOnMax;
    private BoolSetting autoMelody;

    @Override
    public String getAddonId() {
        return "autoutils";
    }

    @Override
    public void onRegister(NecroAddonRegistry registry) {
        AutoUtilsMod.markHookedByNecroClient();

        autoExp = registry.registerModule(new Module(
            "AutoUtils",
            "Auto-solves Chronomatron, Ultrasequencer, and Harp (AutoMelody)",
            ModuleCategory.CLIENT,
            true
        ));
        chronomatron = autoExp.addSetting(new BoolSetting("Chronomatron", "Auto-solve Chronomatron", true));
        ultrasequencer = autoExp.addSetting(new BoolSetting("Ultrasequencer", "Auto-solve Ultrasequencer", true));
        clickDelay = autoExp.addSetting(new SliderSetting("ClickDelay", "Base delay between clicks (ms)", 340.0, 120.0, 700.0, 10.0));
        delayJitter = autoExp.addSetting(new SliderSetting("DelayJitter", "Random +/- variance per click (ms)", 90.0, 0.0, 200.0, 10.0));
        chronoMax = autoExp.addSetting(new SliderSetting("ChronoMax", "Fail/stop after this Chronomatron round (+3 clicks at 9)", 9.0, 2.0, 15.0, 1.0));
        ultraMax = autoExp.addSetting(new SliderSetting("UltraMax", "Fail/stop after this Ultrasequencer round (+3 clicks at 9)", 9.0, 5.0, 20.0, 1.0));
        serumCount = autoExp.addSetting(new SliderSetting("Serums", "Metaphysical Serums consumed (lowers max round by 0-3)", 0.0, 0.0, 3.0, 1.0));
        closeOnMax = autoExp.addSetting(new BoolSetting("CloseOnMax", "Close GUI on max round (OFF = click wrong slot to fail)", false));
        autoMelody = autoExp.addSetting(new BoolSetting("AutoMelody", "Auto-click Harp notes", false));

        registry.registerTickListener(mc -> {
            HarpSolver.setEnabled(autoExp.isEnabled() && autoMelody.getValue());
            HarpSolver.tick(mc);
            if (!autoExp.isEnabled()) {
                ExperimentSolver.reset();
                return;
            }
            ExperimentSolver.tick(mc, new ExperimentSolver.Config(
                chronomatron.getValue(),
                ultrasequencer.getValue(),
                clickDelay.getValue().intValue(),
                delayJitter.getValue().intValue(),
                chronoMax.getValue().intValue(),
                ultraMax.getValue().intValue(),
                serumCount.getValue().intValue(),
                closeOnMax.getValue()
            ));
        });

        // Register Kotlin AutoFishing module, settings, tick listener, and HUD box
        NecroAutoFishingFeature.registerWithNecroClient(registry);
    }
}
