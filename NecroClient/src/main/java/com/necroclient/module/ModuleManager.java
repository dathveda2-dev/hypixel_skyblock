package com.necroclient.module;

import com.google.gson.*;
import com.necroclient.module.setting.BoolSetting;
import com.necroclient.module.setting.ModeSetting;
import com.necroclient.module.setting.Setting;
import com.necroclient.module.setting.SliderSetting;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;

public final class ModuleManager {
    private static final ModuleManager INSTANCE = new ModuleManager();
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    private final List<Module> modules = new ArrayList<>();
    private final Map<String, Module> byName = new LinkedHashMap<>();

    // Custom user-chosen Block ESP registry IDs (e.g. "minecraft:polished_diorite")
    private final Set<String> customEspBlocks = new LinkedHashSet<>();

    // Draggable HUD element positions (elementKey -> {x, y})
    private final Map<String, int[]> hudPositions = new LinkedHashMap<>();

    // World modules
    public final Module holoSkyHands;
    public final SliderSetting handsDensity;
    public final SliderSetting handsScale;
    public final SliderSetting handsSkyHeight;
    public final SliderSetting handsReachLength;
    public final SliderSetting handsSwaySpeed;
    public final SliderSetting handsGlowPulse;
    public final BoolSetting handsCoreFill;

    public final Module entityHitboxes;
    public final SliderSetting hitboxReach;
    public final SliderSetting hitboxMaxRange;
    public final SliderSetting hitboxLineWidth;
    public final BoolSetting hitboxPlayers;
    public final BoolSetting hitboxMobs;

    public final Module skyAtmosphere;
    public final SliderSetting skyGridRadius;
    public final SliderSetting skyAuroraAlpha;

    public final Module targetOutline;
    public final SliderSetting targetLineWidth;
    public final BoolSetting targetPulse;

    public final Module dropBeams;
    public final SliderSetting dropBeamHeight;
    public final BoolSetting dropBeamRings;

    public final Module mobHealthBars;
    public final SliderSetting hpBarRange;
    public final SliderSetting hpBarWidth;

    public final Module entityEsp;
    public final SliderSetting espRange;
    public final BoolSetting espPlayers;
    public final BoolSetting espIgnoreNpcs;
    public final BoolSetting espInvis;
    public final BoolSetting espBats;
    public final BoolSetting espStarred;
    public final BoolSetting espSlayers;
    public final BoolSetting espSkyblockSpecials;
    public final BoolSetting espGlow;
    public final BoolSetting espLabels;
    public final BoolSetting espTracers;

    public final Module blockEsp;
    public final SliderSetting blockEspRange;
    public final BoolSetting blockEspTitanium;
    public final BoolSetting blockEspMithril;
    public final BoolSetting blockEspGemstones;
    public final BoolSetting blockEspChests;
    public final BoolSetting blockEspSkulls;
    public final BoolSetting blockEspLevers;
    public final BoolSetting blockEspShrooms;
    public final BoolSetting blockEspCustom;
    public final BoolSetting blockEspTracers;

    public final Module storageEsp;
    public final SliderSetting storageRange;
    public final BoolSetting storageChests;
    public final BoolSetting storageEnder;
    public final BoolSetting storageSkulls;
    public final BoolSetting storageTracers;

    public final Module waypoints;
    public final BoolSetting waypointBeams;
    public final BoolSetting waypointLabels;

    public final Module bowTrajectory;
    public final SliderSetting bowMaxTicks;
    public final SliderSetting bowTermSpread;
    public final SliderSetting bowLineWidth;
    public final BoolSetting bowImpactMarker;
    public final BoolSetting bowEntityCheck;
    public final BoolSetting bowArrowTrails;
    public final BoolSetting bowSalvationBeam;
    public final BoolSetting bowSplashRing;
    public final BoolSetting bowDistTag;

    public final Module fullbright;
    public final Module clearSight;

    public final Module shadyAddons;
    public final BoolSetting shadyGemstoneEsp;
    public final SliderSetting shadyGemstoneRange;
    public final BoolSetting shadyMobEsp;
    public final BoolSetting shadyShowHidden;
    public final BoolSetting shadyHideSummons;
    public final BoolSetting shadyGhostBlocks;
    public final BoolSetting shadyStonkless;
    public final BoolSetting shadyAutoCloseChest;
    public final BoolSetting shadyAutoMelody;
    public final BoolSetting shadyTerminalSolvers;
    public final BoolSetting shadyAutoTerminals;
    public final SliderSetting shadyTerminalDelay;
    public final BoolSetting shadyAutoGg;
    public final BoolSetting shadyNoRotate;

    // Visuals modules
    public final Module openGlGlow;
    public final SliderSetting edgeGlowIntensity;
    public final SliderSetting scanlineOpacity;
    public final BoolSetting lowHpPulse;

    public final Module trails;
    public final BoolSetting swingArc;
    public final ModeSetting slashStyle;
    public final SliderSetting slashScale;
    public final BoolSetting stepRings;

    public final Module hitSparks;
    public final SliderSetting sparkCount;
    public final SliderSetting sparkSpeed;
    public final BoolSetting hitShockwave;

    public final Module customExplosions;
    public final ModeSetting explosionStyle;
    public final SliderSetting explosionScale;
    public final SliderSetting explosionRenderDist;
    public final BoolSetting explosionHideVanilla;
    public final BoolSetting explosionSparks;

    // Sounds modules
    public final Module explosionAudio;
    public final BoolSetting explosionCrystalSound;
    public final SliderSetting explosionSoundVol;
    public final SliderSetting explosionSoundPitch;
    public final SliderSetting explosionHearDist;

    public final Module hitSounds;
    public final ModeSetting hitSoundStyle;
    public final SliderSetting hitSoundVol;
    public final SliderSetting hitSoundPitch;

    public final Module soundFilter;
    public final SliderSetting masterVolume;
    public final BoolSetting muteEnderman;
    public final BoolSetting muteWither;
    public final BoolSetting mutePortal;
    public final BoolSetting muteThunder;

    public final Module skeletonWings;
    public final SliderSetting wingsScale;
    public final SliderSetting wingsFlapSpeed;
    public final BoolSetting wingsFirstPerson;

    public final Module clientCosmetics;
    public final ModeSetting cosmeticsProvider;
    public final BoolSetting overrideVanillaCape;
    public final BoolSetting cosmeticsSelf;

    public final Module cleanCamera;
    public final BoolSetting noHurtCam;
    public final BoolSetting lowFire;

    public final Module viewmodel;
    public final SliderSetting vmScale;
    public final SliderSetting vmX;
    public final SliderSetting vmY;
    public final SliderSetting vmZ;

    public final Module chainOverlay;
    public final SliderSetting chainLinks;
    public final BoolSetting chainSwing;

    public final Module customCrosshair;
    public final ModeSetting crosshairStyle;
    public final BoolSetting crosshairDynamic;
    public final SliderSetting crosshairSize;

    // HUD modules
    public final Module targetHud;
    public final BoolSetting targetHudDistance;

    public final Module majorEnemyHud;
    public final SliderSetting majorEnemyRange;

    public final Module necroHotbar;
    public final BoolSetting hotbarChainCorners;
    public final BoolSetting hotbarXpBar;
    public final BoolSetting hotbarGlow;

    public final Module necroBossBar;
    public final BoolSetting bossBarChains;
    public final BoolSetting bossBarPulse;

    public final Module necroTooltips;
    public final BoolSetting tooltipBrackets;

    public final Module arrayListHud;
    public final BoolSetting arrayListSort;
    public final BoolSetting arrayListGlowBar;

    public final Module keystrokesHud;
    public final BoolSetting keystrokesMouse;

    // Theme modules
    public final Module colorScheme;
    public final ModeSetting paletteMode;
    public final SliderSetting bgOpacity;

    // Client modules
    public final Module escClickGui;
    public final BoolSetting menuHoloChains;
    public final BoolSetting menuGridBackdrop;
    public final BoolSetting menuPauseSp;
    public final Module menuOverhaul;
    public final Module effectRange;
    public final SliderSetting globalEffectDist;
    public final SliderSetting armsMaxDist;
    public final SliderSetting dropBeamDist;

    private ModuleManager() {
        // WORLD
        holoSkyHands = register(new Module("HoloSkyArms", "Colossal world-anchored skeleton arms fading from the sky", ModuleCategory.WORLD, true));
        handsDensity = holoSkyHands.addSetting(new SliderSetting("Density", "Arm rarity across the sky", 0.45, 0.15, 1.0, 0.05));
        handsScale = holoSkyHands.addSetting(new SliderSetting("Scale", "Arm & hand size multiplier", 3.6, 1.5, 6.5, 0.2));
        handsSkyHeight = holoSkyHands.addSetting(new SliderSetting("SkyY", "Unreachable sky fade-in altitude", 195, 110, 280, 5));
        handsReachLength = holoSkyHands.addSetting(new SliderSetting("ReachDown", "How low the arms reach down", 78, 25, 140, 5));
        handsSwaySpeed = holoSkyHands.addSetting(new SliderSetting("SwaySpeed", "Slow ethereal drift speed", 0.35, 0.1, 1.5, 0.05));
        handsGlowPulse = holoSkyHands.addSetting(new SliderSetting("GlowPulse", "Hologram neon intensity", 0.85, 0.2, 1.0, 0.05));
        handsCoreFill = holoSkyHands.addSetting(new BoolSetting("SolarClouds", "Render drifting green sun-spot clouds on faces", true));

        entityHitboxes = register(new Module("EntityHitboxes", "Entity bounding boxes that turn red in hit reach", ModuleCategory.WORLD, false));
        hitboxReach = entityHitboxes.addSetting(new SliderSetting("Reach", "Hit reach distance in blocks", 3.0, 2.5, 6.0, 0.1));
        hitboxMaxRange = entityHitboxes.addSetting(new SliderSetting("MaxRange", "Max render distance", 32, 12, 64, 4));
        hitboxLineWidth = entityHitboxes.addSetting(new SliderSetting("Width", "Hitbox line width", 2.0, 1.0, 4.0, 0.5));
        hitboxPlayers = entityHitboxes.addSetting(new BoolSetting("Players", "Show player hitboxes", true));
        hitboxMobs = entityHitboxes.addSetting(new BoolSetting("Mobs", "Show mob hitboxes", true));

        skyAtmosphere = register(new Module("SkyAtmosphere", "Subtle green sky rings (Vulkan & OpenGL)", ModuleCategory.WORLD, false));
        skyGridRadius = skyAtmosphere.addSetting(new SliderSetting("GridRadius", "Sky ring radius in blocks", 48, 24, 80, 4));
        skyAuroraAlpha = skyAtmosphere.addSetting(new SliderSetting("Aurora", "Sky ring brightness", 0.45, 0.1, 1.0, 0.05));

        targetOutline = register(new Module("TargetOutline", "Pulsing green block outline (Vulkan & OpenGL)", ModuleCategory.WORLD, true));
        targetLineWidth = targetOutline.addSetting(new SliderSetting("Width", "Outline stroke width", 2.5, 1.0, 5.0, 0.5));
        targetPulse = targetOutline.addSetting(new BoolSetting("Pulse", "Animate outline alpha", true));

        dropBeams = register(new Module("DropBeams", "3D rarity-colored neon beams on dropped items", ModuleCategory.WORLD, true));
        dropBeamHeight = dropBeams.addSetting(new SliderSetting("Height", "Vertical beam height", 3.5, 1.5, 8.0, 0.5));
        dropBeamRings = dropBeams.addSetting(new BoolSetting("BaseRings", "Draw ground ring around drops", true));

        mobHealthBars = register(new Module("MobHealthBars", "Floating 3D deep-black & emerald mob HP bars", ModuleCategory.WORLD, true));
        hpBarRange = mobHealthBars.addSetting(new SliderSetting("Range", "Max render distance", 24, 8, 48, 2));
        hpBarWidth = mobHealthBars.addSetting(new SliderSetting("Width", "Bar width in blocks", 1.1, 0.6, 1.8, 0.1));

        entityEsp = register(new Module("EntityESP", "Player & Hypixel SkyBlock ESP (Vulkan & OpenGL)", ModuleCategory.WORLD, true));
        espRange = entityEsp.addSetting(new SliderSetting("Range", "Max ESP distance", 96, 16, 160, 8));
        espPlayers = entityEsp.addSetting(new BoolSetting("Players", "Highlight real players through walls", true));
        espIgnoreNpcs = entityEsp.addSetting(new BoolSetting("IgnoreNPCs", "Skip fake Hypixel hub NPCs", true));
        espInvis = entityEsp.addSetting(new BoolSetting("Invisible", "Reveal invisible players & Shadow Assassins", true));
        espBats = entityEsp.addSetting(new BoolSetting("DungeonBats", "Highlight Dungeon secret bats", true));
        espStarred = entityEsp.addSetting(new BoolSetting("StarredMobs", "Highlight starred & dungeon miniboss mobs", true));
        espSlayers = entityEsp.addSetting(new BoolSetting("SlayerBosses", "Highlight Slayer bosses (Rev/Tara/Sven/Void/Blaze)", true));
        espSkyblockSpecials = entityEsp.addSetting(new BoolSetting("SBSpecials", "Golden Goblins, Pests, Pelts, Ghasts, Keys", true));
        espGlow = entityEsp.addSetting(new BoolSetting("GlowOutline", "Native glowing outline through walls", true));
        espLabels = entityEsp.addSetting(new BoolSetting("Labels", "3D floating name & distance labels", true));
        espTracers = entityEsp.addSetting(new BoolSetting("Tracers", "Draw tracer lines to targets", false));

        blockEsp = register(new Module("BlockESP", "Custom & SkyBlock Block ESP (/necro esp addtarget)", ModuleCategory.WORLD, false));
        blockEspRange = blockEsp.addSetting(new SliderSetting("Range", "Scan radius in blocks", 36, 12, 64, 4));
        blockEspTitanium = blockEsp.addSetting(new BoolSetting("Titanium", "Highlight Dwarven Mines Titanium (Polished Diorite)", true));
        blockEspMithril = blockEsp.addSetting(new BoolSetting("Mithril", "Highlight Mithril veins (Prismarine/Wool/Terracotta)", false));
        blockEspGemstones = blockEsp.addSetting(new BoolSetting("Gemstones", "Highlight Crystal Hollows Gemstones", false));
        blockEspChests = blockEsp.addSetting(new BoolSetting("SecretChests", "Highlight chests, trapped chests & barrels", false));
        blockEspSkulls = blockEsp.addSetting(new BoolSetting("SecretSkulls", "Highlight skulls, Essence & Fairy Souls", false));
        blockEspLevers = blockEsp.addSetting(new BoolSetting("SecretLevers", "Highlight dungeon levers & buttons", false));
        blockEspShrooms = blockEsp.addSetting(new BoolSetting("GlowingShrooms", "Highlight Glowing Mushrooms", false));
        blockEspCustom = blockEsp.addSetting(new BoolSetting("CustomBlocks", "Highlight your custom block list (/necro esp)", true));
        blockEspTracers = blockEsp.addSetting(new BoolSetting("Tracers", "Draw tracer lines to matched blocks", false));

        storageEsp = register(new Module("StorageESP", "Fast chunk-entity chest, enderchest & skull ESP", ModuleCategory.WORLD, false));
        storageRange = storageEsp.addSetting(new SliderSetting("Range", "Max scan distance", 48, 16, 96, 8));
        storageChests = storageEsp.addSetting(new BoolSetting("Chests", "Highlight chests & barrels", true));
        storageEnder = storageEsp.addSetting(new BoolSetting("EnderShulker", "Highlight enderchests & shulkers", true));
        storageSkulls = storageEsp.addSetting(new BoolSetting("SkullsSecrets", "Highlight skulls & secret heads", true));
        storageTracers = storageEsp.addSetting(new BoolSetting("Tracers", "Draw tracer lines to storage", false));

        waypoints = register(new Module("Waypoints", "3D neon beacon waypoints (/necro wp add <name>)", ModuleCategory.WORLD, true));
        waypointBeams = waypoints.addSetting(new BoolSetting("Beams", "Render vertical light pillars", true));
        waypointLabels = waypoints.addSetting(new BoolSetting("Labels", "Render floating distance tags", true));

        bowTrajectory = register(new Module("ShortbowPath", "Instant max-charge bow arc preview (3 lines on Terminator)", ModuleCategory.WORLD, true));
        bowMaxTicks = bowTrajectory.addSetting(new SliderSetting("MaxTicks", "Trajectory simulation distance", 75, 25, 120, 5));
        bowTermSpread = bowTrajectory.addSetting(new SliderSetting("TermSpread", "Terminator side-arrow spread (deg)", 5.0, 2.0, 10.0, 0.5));
        bowLineWidth = bowTrajectory.addSetting(new SliderSetting("Width", "Arrow arc line width", 2.2, 1.0, 4.0, 0.2));
        bowImpactMarker = bowTrajectory.addSetting(new BoolSetting("ImpactRing", "Show landing ring / hit marker", true));
        bowEntityCheck = bowTrajectory.addSetting(new BoolSetting("EntityHit", "Turn red & highlight entity on direct hit", true));
        bowArrowTrails = bowTrajectory.addSetting(new BoolSetting("ArrowTrails", "Glowing neon trails on in-flight arrows", true));
        bowSalvationBeam = bowTrajectory.addSetting(new BoolSetting("SalvationBeam", "Laser preview line when holding Terminator", true));
        bowSplashRing = bowTrajectory.addSetting(new BoolSetting("SplashRing", "Show AoE splash radius for Juju/Term/Explosive", true));
        bowDistTag = bowTrajectory.addSetting(new BoolSetting("DistTag", "Show distance / HIT tag at impact point", true));

        fullbright = register(new Module("Fullbright", "Max night-vision brightness everywhere client-side", ModuleCategory.WORLD, true));
        clearSight = register(new Module("ClearSight", "Disable client-side blindness, darkness & nausea", ModuleCategory.WORLD, true));

        shadyAddons = register(new Module("ShadyAddons", "Zero-telemetry ShadyAddons SkyBlock feature suite", ModuleCategory.WORLD, false));
        shadyGemstoneEsp = shadyAddons.addSetting(new BoolSetting("GemstoneESP", "Highlight Crystal Hollows gemstones", false));
        shadyGemstoneRange = shadyAddons.addSetting(new SliderSetting("GemstoneRange", "Gemstone scan radius", 24, 8, 44, 4));
        shadyMobEsp = shadyAddons.addSetting(new BoolSetting("MobESP", "Highlight Slayers, Ghosts & Minibosses", false));
        shadyShowHidden = shadyAddons.addSetting(new BoolSetting("ShowHidden", "Reveal invisible entities (Shadow Assassins)", true));
        shadyHideSummons = shadyAddons.addSetting(new BoolSetting("HideSummons", "Hide Necromancy summon clutter", false));
        shadyGhostBlocks = shadyAddons.addSetting(new BoolSetting("GhostBlocks", "Press G to ghost targeted block client-side", false));
        shadyStonkless = shadyAddons.addSetting(new BoolSetting("StonklessStonk", "Highlight secret chests/skulls while sneaking", false));
        shadyAutoCloseChest = shadyAddons.addSetting(new BoolSetting("AutoCloseChest", "Auto-close dungeon secret chests", false));
        shadyAutoMelody = shadyAddons.addSetting(new BoolSetting("AutoMelody", "Auto-click Harp notes", false));
        shadyTerminalSolvers = shadyAddons.addSetting(new BoolSetting("TerminalSolvers", "Highlight F7/M7 terminal solutions", true));
        shadyAutoTerminals = shadyAddons.addSetting(new BoolSetting("AutoTerminals", "Auto-click solved terminal slots", false));
        shadyTerminalDelay = shadyAddons.addSetting(new SliderSetting("TermDelayMs", "Auto-terminal click delay (ms)", 130, 60, 350, 10));
        shadyAutoGg = shadyAddons.addSetting(new BoolSetting("AutoGG", "Send gg on match/dungeon end", false));
        shadyNoRotate = shadyAddons.addSetting(new BoolSetting("NoRotate", "Prevent server teleport camera snap", false));

        // VISUALS
        openGlGlow = register(new Module("ScreenAura", "Subtle screen-space aura & low-HP pulse (no lines)", ModuleCategory.VISUALS, true));
        edgeGlowIntensity = openGlGlow.addSetting(new SliderSetting("EdgeGlow", "Soft border aura", 0.35, 0.0, 1.0, 0.05));
        scanlineOpacity = openGlGlow.addSetting(new SliderSetting("Scanlines", "Disabled by default (0 = clean)", 0.0, 0.0, 0.3, 0.02));
        lowHpPulse = openGlGlow.addSetting(new BoolSetting("LowHpPulse", "Pulse vignette when HP is low", true));

        trails = register(new Module("HotCutTrails", "Dynamic molten Hot-Cut slashes & footstep rings", ModuleCategory.VISUALS, true));
        swingArc = trails.addSetting(new BoolSetting("HotCut", "Molten angled slash on every swing", true));
        slashStyle = trails.addSetting(new ModeSetting("SlashStyle", "Hot-Cut plasma color palette", "HotCut", "HotCut", "EmeraldCut", "VoidCut"));
        slashScale = trails.addSetting(new SliderSetting("SlashScale", "Base slash size multiplier", 1.0, 0.6, 1.6, 0.05));
        stepRings = trails.addSetting(new BoolSetting("StepRings", "Fading ground rings when sprinting/landing", true));

        hitSparks = register(new Module("HitSparks", "3D spark bursts & plasma shockwave on entity hit", ModuleCategory.VISUALS, true));
        sparkCount = hitSparks.addSetting(new SliderSetting("Count", "Sparks per hit", 18, 6, 36, 2));
        sparkSpeed = hitSparks.addSetting(new SliderSetting("Speed", "Spark burst velocity", 4.8, 2.0, 9.0, 0.5));
        hitShockwave = hitSparks.addSetting(new BoolSetting("Shockwave", "Expanding impact shockwave ring", true));

        customExplosions = register(new Module("CustomExplosions", "3D plasma nova explosions replacing vanilla smoke", ModuleCategory.VISUALS, true));
        explosionStyle = customExplosions.addSetting(new ModeSetting("Style", "Explosion animation theme", "PlasmaNova", "PlasmaNova", "NecroPulse", "VoidImplosion"));
        explosionScale = customExplosions.addSetting(new SliderSetting("Scale", "Explosion blast size multiplier", 1.0, 0.5, 2.0, 0.1));
        explosionRenderDist = customExplosions.addSetting(new SliderSetting("RenderDist", "Max distance to render 3D explosions", 64, 8, 160, 4));
        explosionHideVanilla = customExplosions.addSetting(new BoolSetting("HideVanilla", "Hide vanilla gray explosion puffs", true));
        explosionSparks = customExplosions.addSetting(new BoolSetting("Shrapnel", "Radial plasma shrapnel streaks", true));

        // SOUNDS
        explosionAudio = register(new Module("ExplosionAudio", "Crystal klimpering explosion sound & distance", ModuleCategory.SOUNDS, true));
        explosionCrystalSound = explosionAudio.addSetting(new BoolSetting("CrystalSound", "Replace explosion boom with crystal klimpering", true));
        explosionSoundVol = explosionAudio.addSetting(new SliderSetting("Loudness", "Crystal explosion loudness", 0.85, 0.0, 1.5, 0.05));
        explosionSoundPitch = explosionAudio.addSetting(new SliderSetting("Pitch", "Crystal chime pitch", 1.0, 0.5, 1.8, 0.05));
        explosionHearDist = explosionAudio.addSetting(new SliderSetting("HearDist", "Max explosion render & sound distance", 48, 8, 128, 4));

        hitSounds = register(new Module("HitSounds", "Custom crystalline hit chime on entity attack", ModuleCategory.SOUNDS, false));
        hitSoundStyle = hitSounds.addSetting(new ModeSetting("Style", "Hit sound effect", "Amethyst", "Amethyst", "Crystal", "Bell", "XP"));
        hitSoundVol = hitSounds.addSetting(new SliderSetting("Loudness", "Hit sound loudness", 0.65, 0.0, 1.5, 0.05));
        hitSoundPitch = hitSounds.addSetting(new SliderSetting("Pitch", "Hit sound pitch", 1.25, 0.5, 2.0, 0.05));

        soundFilter = register(new Module("SoundMixer", "Master loudness & SkyBlock annoying-sound mutes", ModuleCategory.SOUNDS, true));
        masterVolume = soundFilter.addSetting(new SliderSetting("MasterVol", "Minecraft master volume (0.0 - 1.0)", 1.0, 0.0, 1.0, 0.05));
        muteEnderman = soundFilter.addSetting(new BoolSetting("MuteEnderman", "Silence Enderman scream & teleport spam", false));
        muteWither = soundFilter.addSetting(new BoolSetting("MuteWither", "Silence Wither & Hyperion roar spam", false));
        mutePortal = soundFilter.addSetting(new BoolSetting("MutePortal", "Silence Nether/Hub portal hum", true));
        muteThunder = soundFilter.addSetting(new BoolSetting("MuteThunder", "Silence lightning & thunder booms", false));

        skeletonWings = register(new Module("SkeletonWings", "3D holographic skeleton wings on your back", ModuleCategory.VISUALS, true));
        wingsScale = skeletonWings.addSetting(new SliderSetting("Scale", "Wing size", 1.0, 0.6, 1.8, 0.1));
        wingsFlapSpeed = skeletonWings.addSetting(new SliderSetting("FlapSpeed", "Wing flap speed", 1.0, 0.2, 2.5, 0.1));
        wingsFirstPerson = skeletonWings.addSetting(new BoolSetting("FirstPerson", "Show wings in first person", false));

        clientCosmetics = register(new Module("ClientCosmetics", "Show capes from OptiFine, LabyMod, MinecraftCapes, Cosmetica & Cloaks+", ModuleCategory.VISUALS, true));
        cosmeticsProvider = clientCosmetics.addSetting(new ModeSetting("Provider", "Cosmetic lookup source", "Auto", "Auto", "OptiFine", "LabyMod", "MinecraftCapes", "Cosmetica", "Cloaks+"));
        overrideVanillaCape = clientCosmetics.addSetting(new BoolSetting("OverrideVanilla", "Replace official Mojang capes with client capes", false));
        cosmeticsSelf = clientCosmetics.addSetting(new BoolSetting("ShowOnSelf", "Also apply client cosmetics to yourself", true));

        cleanCamera = register(new Module("CleanCamera", "Low fire overlay & reduced hurt camera shake", ModuleCategory.VISUALS, true));
        noHurtCam = cleanCamera.addSetting(new BoolSetting("NoHurtCam", "Disable damage camera tilt", true));
        lowFire = cleanCamera.addSetting(new BoolSetting("LowFire", "Lower burning screen fire overlay", true));

        viewmodel = register(new Module("Viewmodel", "Adjust first-person held item scale & position", ModuleCategory.VISUALS, false));
        vmScale = viewmodel.addSetting(new SliderSetting("Scale", "Item scale", 0.85, 0.4, 1.4, 0.05));
        vmX = viewmodel.addSetting(new SliderSetting("OffsetX", "Horizontal offset", 0.05, -0.5, 0.5, 0.02));
        vmY = viewmodel.addSetting(new SliderSetting("OffsetY", "Vertical offset", -0.05, -0.5, 0.5, 0.02));
        vmZ = viewmodel.addSetting(new SliderSetting("OffsetZ", "Depth offset", 0.0, -0.5, 0.5, 0.02));

        chainOverlay = register(new Module("ChainOverlay", "Hanging green & black chains in HUD corners", ModuleCategory.VISUALS, false));
        chainLinks = chainOverlay.addSetting(new SliderSetting("Links", "Chain link count", 7, 3, 12, 1));
        chainSwing = chainOverlay.addSetting(new BoolSetting("Swing", "Gentle pendulum sway", true));

        customCrosshair = register(new Module("CustomCrosshair", "Crisp green & black crosshair", ModuleCategory.VISUALS, true));
        crosshairStyle = customCrosshair.addSetting(new ModeSetting("Style", "Crosshair geometry", "Brackets", "Brackets", "Cross", "Diamond"));
        crosshairDynamic = customCrosshair.addSetting(new BoolSetting("Dynamic", "Expand on movement", true));
        crosshairSize = customCrosshair.addSetting(new SliderSetting("Size", "Crosshair arm length", 6, 3, 12, 1));

        // HUD
        targetHud = register(new Module("TargetHUD", "Combat target card with animated HP bar & distance", ModuleCategory.HUD, true));
        targetHudDistance = targetHud.addSetting(new BoolSetting("Distance", "Show target distance in meters", true));

        majorEnemyHud = register(new Module("MajorEnemyHUD", "Top-center HP bar tracking the biggest boss/enemy you're fighting", ModuleCategory.HUD, true));
        majorEnemyRange = majorEnemyHud.addSetting(new SliderSetting("Range", "Max boss/major enemy tracking range", 48, 16, 96, 4));

        necroHotbar = register(new Module("NecroHotbar", "Deep-black & green hotbar + XP bar overhaul", ModuleCategory.HUD, true));
        hotbarChainCorners = necroHotbar.addSetting(new BoolSetting("ChainAccents", "Chain-link corner brackets", true));
        hotbarXpBar = necroHotbar.addSetting(new BoolSetting("CustomXP", "Overhaul XP bar & level", true));
        hotbarGlow = necroHotbar.addSetting(new BoolSetting("ActiveGlow", "Glow active hotbar slot", true));

        necroBossBar = register(new Module("NecroBossBar", "Deep-black & green boss bar", ModuleCategory.HUD, true));
        bossBarChains = necroBossBar.addSetting(new BoolSetting("ChainCaps", "Stylized chain endcaps", true));
        bossBarPulse = necroBossBar.addSetting(new BoolSetting("GlowPulse", "Animated border glow", true));

        necroTooltips = register(new Module("Tooltips", "Deep-black & emerald item tooltip frames", ModuleCategory.HUD, true));
        tooltipBrackets = necroTooltips.addSetting(new BoolSetting("Brackets", "Corner bracket accents", true));

        arrayListHud = register(new Module("ModuleList", "Optional active module list on top-right", ModuleCategory.HUD, false));
        arrayListSort = arrayListHud.addSetting(new BoolSetting("SortWidth", "Sort modules by text width", true));
        arrayListGlowBar = arrayListHud.addSetting(new BoolSetting("GlowBar", "Right-edge accent bar", true));

        keystrokesHud = register(new Module("Keystrokes", "Compact WASD + LMB/RMB keystrokes", ModuleCategory.HUD, true));
        keystrokesMouse = keystrokesHud.addSetting(new BoolSetting("MouseKeys", "Show LMB/RMB/SPACE", true));

        // THEME
        colorScheme = register(new Module("ColorScheme", "Green & deep-black palette preset", ModuleCategory.THEME, true));
        paletteMode = colorScheme.addSetting(new ModeSetting("Palette", "Accent green shade", "Emerald", "Emerald", "Neon Green", "Mint", "Lime"));
        bgOpacity = colorScheme.addSetting(new SliderSetting("BgOpacity", "Panel black opacity", 0.90, 0.55, 0.98, 0.02));

        // CLIENT
        escClickGui = register(new Module("EscMenu", "Replace ESC menu with module screen", ModuleCategory.CLIENT, true));
        menuHoloChains = escClickGui.addSetting(new BoolSetting("MenuChains", "Hanging holo chains in ESC menu", true));
        menuGridBackdrop = escClickGui.addSetting(new BoolSetting("GridBackdrop", "Subtle black/green grid backdrop", false));
        menuPauseSp = escClickGui.addSetting(new BoolSetting("PauseSingleplayer", "Pause world in singleplayer", true));

        menuOverhaul = register(new Module("MenuButtons", "Deep-black & green theme on all MC menus & buttons", ModuleCategory.CLIENT, true));

        effectRange = register(new Module("EffectDistance", "Max distance where custom 3D effects load in", ModuleCategory.CLIENT, true));
        globalEffectDist = effectRange.addSetting(new SliderSetting("GlobalDist", "Max distance for sparks, trails & blasts", 96, 16, 256, 8));
        armsMaxDist = effectRange.addSetting(new SliderSetting("SkyArmsDist", "Max distance for HoloSkyArms", 280, 80, 400, 16));
        dropBeamDist = effectRange.addSetting(new SliderSetting("DropBeamDist", "Max distance for DropBeams", 48, 12, 128, 4));
    }

    public static ModuleManager getInstance() {
        return INSTANCE;
    }

    private Module register(Module module) {
        modules.add(module);
        byName.put(module.getName().toLowerCase(Locale.ROOT), module);
        return module;
    }

    public Module registerExternal(Module module) {
        if (module == null) return null;
        String key = module.getName().toLowerCase(Locale.ROOT);
        if (byName.containsKey(key)) {
            return byName.get(key);
        }
        return register(module);
    }

    public List<Module> getModules() {
        return Collections.unmodifiableList(modules);
    }

    public List<Module> getByCategory(ModuleCategory category) {
        List<Module> list = new ArrayList<>();
        for (Module m : modules) {
            if (m.getCategory() == category) {
                list.add(m);
            }
        }
        return list;
    }

    public Module get(String name) {
        return byName.get(name.toLowerCase(Locale.ROOT));
    }

    public Set<String> getCustomEspBlocks() {
        return Collections.unmodifiableSet(customEspBlocks);
    }

    public boolean addCustomEspBlock(String id) {
        String norm = normalizeBlockId(id);
        boolean added = customEspBlocks.add(norm);
        if (added) save();
        return added;
    }

    public boolean removeCustomEspBlock(String id) {
        String norm = normalizeBlockId(id);
        boolean removed = customEspBlocks.remove(norm);
        if (removed) save();
        return removed;
    }

    public void clearCustomEspBlocks() {
        customEspBlocks.clear();
        save();
    }

    public int[] getHudPos(String key, int defaultX, int defaultY) {
        return hudPositions.computeIfAbsent(key, k -> new int[]{defaultX, defaultY});
    }

    public void setHudPos(String key, int x, int y) {
        hudPositions.put(key, new int[]{x, y});
    }

    public void resetHudPositions() {
        hudPositions.clear();
        save();
    }

    private static String normalizeBlockId(String id) {
        String s = id.trim().toLowerCase(Locale.ROOT);
        return s.contains(":") ? s : "minecraft:" + s;
    }

    private Path getConfigPath() {
        return FabricLoader.getInstance().getConfigDir().resolve("necroclient").resolve("config.json");
    }

    public void load() {
        Path path = getConfigPath();
        if (!Files.exists(path)) {
            save();
            return;
        }
        try {
            String raw = Files.readString(path);
            JsonObject root = JsonParser.parseString(raw).getAsJsonObject();
            if (root.has("customEspBlocks") && root.get("customEspBlocks").isJsonArray()) {
                customEspBlocks.clear();
                for (JsonElement el : root.getAsJsonArray("customEspBlocks")) {
                    customEspBlocks.add(normalizeBlockId(el.getAsString()));
                }
            }
            if (root.has("hudPositions") && root.get("hudPositions").isJsonObject()) {
                hudPositions.clear();
                JsonObject hp = root.getAsJsonObject("hudPositions");
                for (var entry : hp.entrySet()) {
                    if (entry.getValue().isJsonArray()) {
                        JsonArray arr = entry.getValue().getAsJsonArray();
                        if (arr.size() >= 2) {
                            hudPositions.put(entry.getKey(), new int[]{arr.get(0).getAsInt(), arr.get(1).getAsInt()});
                        }
                    }
                }
            }
            JsonObject modsObj = root.has("modules") ? root.getAsJsonObject("modules") : null;
            if (modsObj == null) return;
            for (Module m : modules) {
                if (!modsObj.has(m.getName())) continue;
                JsonObject mObj = modsObj.getAsJsonObject(m.getName());
                if (mObj.has("enabled")) {
                    m.setEnabled(mObj.get("enabled").getAsBoolean());
                }
                if (mObj.has("settings")) {
                    JsonObject sObj = mObj.getAsJsonObject("settings");
                    for (Setting<?> s : m.getSettings()) {
                        if (!sObj.has(s.getName())) continue;
                        JsonElement el = sObj.get(s.getName());
                        if (s instanceof BoolSetting bs) {
                            bs.setValue(el.getAsBoolean());
                        } else if (s instanceof SliderSetting ss) {
                            ss.setValue(el.getAsDouble());
                        } else if (s instanceof ModeSetting ms) {
                            String mode = el.getAsString();
                            if (ms.getModes().contains(mode)) {
                                ms.setValue(mode);
                            }
                        }
                    }
                }
            }
        } catch (Exception ignored) {
        }
    }

    public void save() {
        Path path = getConfigPath();
        try {
            Files.createDirectories(path.getParent());
            JsonObject root = new JsonObject();
            JsonArray customArr = new JsonArray();
            for (String b : customEspBlocks) {
                customArr.add(b);
            }
            root.add("customEspBlocks", customArr);

            JsonObject hp = new JsonObject();
            for (var entry : hudPositions.entrySet()) {
                JsonArray arr = new JsonArray();
                arr.add(entry.getValue()[0]);
                arr.add(entry.getValue()[1]);
                hp.add(entry.getKey(), arr);
            }
            root.add("hudPositions", hp);

            JsonObject modsObj = new JsonObject();
            for (Module m : modules) {
                JsonObject mObj = new JsonObject();
                mObj.addProperty("enabled", m.isEnabled());
                JsonObject sObj = new JsonObject();
                for (Setting<?> s : m.getSettings()) {
                    if (s instanceof BoolSetting bs) {
                        sObj.addProperty(s.getName(), bs.getValue());
                    } else if (s instanceof SliderSetting ss) {
                        sObj.addProperty(s.getName(), ss.getValue());
                    } else if (s instanceof ModeSetting ms) {
                        sObj.addProperty(s.getName(), ms.getValue());
                    }
                }
                mObj.add("settings", sObj);
                modsObj.add(m.getName(), mObj);
            }
            root.add("modules", modsObj);
            Files.writeString(path, GSON.toJson(root));
        } catch (IOException ignored) {
        }
    }
}
