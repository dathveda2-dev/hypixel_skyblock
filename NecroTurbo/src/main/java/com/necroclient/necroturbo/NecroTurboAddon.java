package com.necroclient.necroturbo;

import com.necroclient.api.NecroAddon;
import com.necroclient.api.NecroAddonRegistry;
import com.necroclient.module.Module;
import com.necroclient.module.ModuleCategory;
import com.necroclient.module.setting.BoolSetting;
import com.necroclient.module.setting.SliderSetting;

/**
 * NecroClient addon hook for NecroTurbo.
 * Registers 3 dedicated ClickGUI modules (TurboFrame, TurboCulling, TurboParticles)
 * so every single FPS optimization has its own toggle/slider.
 */
public final class NecroTurboAddon implements NecroAddon {
    @Override
    public String getAddonId() {
        return "necroturbo";
    }

    @Override
    public void onRegister(NecroAddonRegistry registry) {
        NecroTurboMod.markHookedByNecroClient();

        // 1. TurboFrame: Frame-cutting, interleaving, motion detail drop, weather/clouds, unfocused cap
        Module turboFrame = registry.registerModule(new Module(
            "TurboFrame",
            "Frame-cutting, half-rate passes, fast-turn VRS detail drop & latency pacing",
            ModuleCategory.CLIENT,
            true
        ));
        BoolSetting halfFrameEntityCut = turboFrame.addSetting(new BoolSetting("HalfFrameEnts", "Drop distant entities on odd frames (crazy FPS, slight flicker)", false));
        BoolSetting halfFrameBlockCut = turboFrame.addSetting(new BoolSetting("HalfFrameBlocks", "Drop distant block-entities on odd frames", false));
        BoolSetting halfRatePartTick = turboFrame.addSetting(new BoolSetting("HalfRatePartTick", "Tick particles at 10Hz instead of 20Hz (zero flicker)", true));
        BoolSetting motionDrop = turboFrame.addSetting(new BoolSetting("MotionDetailDrop", "DIY VRS: drop distant detail during fast camera turns", true));
        SliderSetting motionThresh = turboFrame.addSetting(new SliderSetting("MotionSpeed", "Turn speed threshold for Motion Detail Drop", 10.0, 4.0, 30.0, 1.0));
        SliderSetting unfocusedFps = turboFrame.addSetting(new SliderSetting("UnfocusedFPS", "FPS cap when tabbed out (0 = off)", 15.0, 0.0, 60.0, 5.0));
        BoolSetting noWeather = turboFrame.addSetting(new BoolSetting("NoWeather", "Skip rain & snow rendering", true));
        BoolSetting noClouds = turboFrame.addSetting(new BoolSetting("NoClouds", "Skip cloud geometry rendering", true));

        // 2. TurboCulling: SkyBlock & Entity / BlockEntity Culling
        Module turboCulling = registry.registerModule(new Module(
            "TurboCulling",
            "SkyBlock ArmorStand, Skull, Nametag, Shadow & Behind-Back culling",
            ModuleCategory.CLIENT,
            true
        ));
        BoolSetting hideArmorStands = turboCulling.addSetting(new BoolSetting("CullArmorStands", "Cull distant SkyBlock hologram ArmorStands", true));
        SliderSetting armorStandDist = turboCulling.addSetting(new SliderSetting("ArmorStandDist", "Max ArmorStand render distance (blocks)", 16.0, 4.0, 48.0, 2.0));
        SliderSetting entityMaxDist = turboCulling.addSetting(new SliderSetting("EntityMaxDist", "Max non-player mob render distance (blocks)", 48.0, 16.0, 128.0, 4.0));
        BoolSetting hideDead = turboCulling.addSetting(new BoolSetting("HideDeadMobs", "Skip rendering dying/dead mobs immediately", true));
        BoolSetting hideXp = turboCulling.addSetting(new BoolSetting("HideXpOrbs", "Skip rendering XP orbs", true));
        BoolSetting hideItems = turboCulling.addSetting(new BoolSetting("HideItemDrops", "Hide all dropped item entities", false));
        SliderSetting itemDist = turboCulling.addSetting(new SliderSetting("ItemDropDist", "Max dropped item render distance (blocks)", 24.0, 6.0, 64.0, 2.0));
        BoolSetting noShadows = turboCulling.addSetting(new BoolSetting("NoShadows", "Disable entity ground shadows", true));
        SliderSetting nametagDist = turboCulling.addSetting(new SliderSetting("NametagDist", "Max floating nametag render distance (blocks)", 20.0, 4.0, 64.0, 2.0));
        SliderSetting skullDist = turboCulling.addSetting(new SliderSetting("SkullDist", "Max player-head/minion skull render distance", 24.0, 8.0, 64.0, 2.0));
        SliderSetting blockEntDist = turboCulling.addSetting(new SliderSetting("BlockEntDist", "Max chest/sign/banner/beacon render distance", 40.0, 12.0, 96.0, 4.0));
        BoolSetting behindBack = turboCulling.addSetting(new BoolSetting("BehindBackCull", "Skip entities & block-entities behind camera cone", true));

        // 3. TurboParticles: Particle Budget & Spam Killer
        Module turboParticles = registry.registerModule(new Module(
            "TurboParticles",
            "Hard particle cap, distance culling & SkyBlock ability spam blocker",
            ModuleCategory.CLIENT,
            true
        ));
        SliderSetting partCap = turboParticles.addSetting(new SliderSetting("ParticlesPerTick", "Max new particles spawned per tick (0 = none)", 120.0, 0.0, 1000.0, 20.0));
        SliderSetting partDist = turboParticles.addSetting(new SliderSetting("ParticleDist", "Max particle spawn distance (blocks)", 24.0, 6.0, 64.0, 2.0));
        BoolSetting blockExplosions = turboParticles.addSetting(new BoolSetting("BlockExplosions", "Block explosion/smoke/poof spam (Hype/Term)", true));
        BoolSetting blockSpells = turboParticles.addSetting(new BoolSetting("BlockSpellSpam", "Block enchant/witch/portal/flame/dripping spam", true));
        BoolSetting blockBreak = turboParticles.addSetting(new BoolSetting("BlockBreakDebris", "Block block-breaking debris (powder mining)", false));

        // Sync settings cleanly every tick (zero allocation)
        registry.registerTickListener(mc -> {
            TurboConfig.frameEnabled = turboFrame.isEnabled();
            TurboConfig.halfFrameEntityCut = halfFrameEntityCut.getValue();
            TurboConfig.halfFrameBlockEntCut = halfFrameBlockCut.getValue();
            TurboConfig.halfRateParticleTick = halfRatePartTick.getValue();
            TurboConfig.motionDetailDrop = motionDrop.getValue();
            TurboConfig.motionThreshold = motionThresh.getValue();
            TurboConfig.unfocusedFps = unfocusedFps.getValue().intValue();
            TurboConfig.noWeather = noWeather.getValue();
            TurboConfig.noClouds = noClouds.getValue();

            TurboConfig.cullingEnabled = turboCulling.isEnabled();
            TurboConfig.hideArmorStands = hideArmorStands.getValue();
            TurboConfig.armorStandDist = armorStandDist.getValue();
            TurboConfig.entityMaxDist = entityMaxDist.getValue();
            TurboConfig.hideDeadEntities = hideDead.getValue();
            TurboConfig.hideXpOrbs = hideXp.getValue();
            TurboConfig.hideItemDrops = hideItems.getValue();
            TurboConfig.itemDropDist = itemDist.getValue();
            TurboConfig.noEntityShadows = noShadows.getValue();
            TurboConfig.nametagMaxDist = nametagDist.getValue();
            TurboConfig.skullMaxDist = skullDist.getValue();
            TurboConfig.blockEntityDist = blockEntDist.getValue();
            TurboConfig.behindBackCull = behindBack.getValue();

            TurboConfig.particlesEnabled = turboParticles.isEnabled();
            TurboConfig.particleCapPerTick = partCap.getValue().intValue();
            TurboConfig.particleMaxDist = partDist.getValue();
            TurboConfig.blockExplosions = blockExplosions.getValue();
            TurboConfig.blockSpellSpam = blockSpells.getValue();
            TurboConfig.blockBlockBreak = blockBreak.getValue();

            TurboConfig.onClientTick(mc);
        });
    }
}
