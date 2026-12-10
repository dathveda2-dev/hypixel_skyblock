package com.scriptworks;

import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;

public class ScriptManager {
    private static final Path SCRIPTS_DIR = FabricLoader.getInstance().getConfigDir().resolve("scriptworks").resolve("scripts");
    private static final ScriptManager INSTANCE = new ScriptManager();

    private final Map<String, String> scripts = new LinkedHashMap<>();

    private ScriptManager() {
        init();
    }

    public static ScriptManager getInstance() {
        return INSTANCE;
    }

    public synchronized void reload() {
        init();
    }

    public synchronized void init() {
        try {
            if (!Files.exists(SCRIPTS_DIR)) {
                Files.createDirectories(SCRIPTS_DIR);
            }
        } catch (IOException e) {
            e.printStackTrace();
        }
        loadAll();
        createDefaults();
        loadAll();
    }

    private void createDefaults() {
        String gardenFarming =
            "-- 🌸 Scriptworks - Universal Hypixel Garden Farm Engine 🌾\n" +
            "-- Supports: Wheat, Carrot, Potato, Nether Wart, Melon, Pumpkin, Cocoa\n" +
            "print(\"Universal Garden Farm Engine engaged! 🌾\")\n" +
            "bot.snapToCardinal(0, 0, 300)\n" +
            "bot.selectSlot(1)\n" +
            "wait(300)\n\n" +
            "local currentDirection = \"left\"\n" +
            "bot.hold(currentDirection)\n" +
            "bot.hold(\"attack\")\n\n" +
            "while bot.isRunning() do\n" +
            "    -- Check if movement stalled against row end wall\n" +
            "    if bot.isStalled(4) then\n" +
            "        print(\"Row boundary reached! Switching lanes... 🔄\")\n" +
            "        bot.release(currentDirection)\n\n" +
            "        -- Step forward into adjacent row\n" +
            "        bot.hold(\"forward\")\n" +
            "        wait(220)\n" +
            "        bot.release(\"forward\")\n\n" +
            "        -- Toggle strafe direction\n" +
            "        if currentDirection == \"left\" then\n" +
            "            currentDirection = \"right\"\n" +
            "        else\n" +
            "            currentDirection = \"left\"\n" +
            "        end\n\n" +
            "        bot.resetStall()\n" +
            "        bot.hold(currentDirection)\n" +
            "    end\n" +
            "    wait(50)\n" +
            "end\n\n" +
            "bot.release(\"all\")\n" +
            "print(\"Garden Farming stopped. ✿\")\n";

        String autoMiner =
            "-- 🌸 Scriptworks - Humanized Diamond Miner 🌿\n" +
            "local oresMined = 0\n" +
            "print(\"Smart Diamond Miner engaged! ⛏\")\n\n" +
            "while bot.isRunning() do\n" +
            "    local ore = bot.findNearestOre({\n" +
            "        types = { \"diamond_ore\", \"deepslate_diamond_ore\" },\n" +
            "        range = 4.5\n" +
            "    })\n" +
            "    if ore then\n" +
            "        bot.lookAt(ore, { glide = 350, inaccuracy = 0.2 })\n" +
            "        bot.hold(\"attack\")\n" +
            "        while not ore:isBroken() do\n" +
            "            wait(50)\n" +
            "        end\n" +
            "        bot.release(\"attack\")\n" +
            "        oresMined = oresMined + 1\n" +
            "        print(\"Mined diamonds: \" .. oresMined)\n" +
            "    else\n" +
            "        wait(500)\n" +
            "    end\n" +
            "end\n";

        String mobSlayer =
            "-- 🌸 Scriptworks - Humanized Mob Slayer 🌿\n" +
            "print(\"Humanized Mob Slayer active! ⚔\")\n\n" +
            "while bot.isRunning() do\n" +
            "    local mob = bot.findNearestEntity({ type = \"hostile\", range = 4.5 })\n" +
            "    if mob then\n" +
            "        bot.lookAt(mob, { glide = 220, inaccuracy = 0.4 })\n" +
            "        bot.click(\"attack\")\n" +
            "        wait(600)\n" +
            "    else\n" +
            "        wait(200)\n" +
            "    end\n" +
            "end\n";

        String caneRunner =
            "-- 🌸 Scriptworks - Fast Sugar Cane Runner 🌿\n" +
            "print(\"Sugar Cane Runner started! 🎋\")\n" +
            "bot.snapToCardinal(45, 0, 300)\n" +
            "bot.selectSlot(1)\n" +
            "wait(300)\n\n" +
            "local currentStrafe = \"left\"\n" +
            "bot.hold(currentStrafe)\n" +
            "bot.hold(\"forward\")\n" +
            "bot.hold(\"attack\")\n\n" +
            "while bot.isRunning() do\n" +
            "    if bot.isStalled(4) then\n" +
            "        print(\"End of cane trench! Switching to opposite lane... 🎋\")\n" +
            "        bot.release(currentStrafe)\n" +
            "        bot.release(\"forward\")\n\n" +
            "        bot.hold(\"forward\")\n" +
            "        wait(220)\n" +
            "        bot.release(\"forward\")\n\n" +
            "        if currentStrafe == \"left\" then\n" +
            "            currentStrafe = \"right\"\n" +
            "        else\n" +
            "            currentStrafe = \"left\"\n" +
            "        end\n\n" +
            "        bot.resetStall()\n" +
            "        bot.hold(currentStrafe)\n" +
            "        bot.hold(\"forward\")\n" +
            "    end\n" +
            "    wait(50)\n" +
            "end\n\n" +
            "bot.release(\"all\")\n" +
            "print(\"Cane Runner stopped. ✿\")\n";

        String chatWarp =
            "-- 🌸 Scriptworks - Fast Warp Routine 🌿\n" +
            "bot.chat(\"/warp garden\")\n" +
            "wait(2500)\n" +
            "bot.selectSlot(1)\n" +
            "print(\"Ready to farm! ✿\")\n";

        String mithrilMiner =
            "-- 🌸 Scriptworks - Hypixel Dwarven Mines Mithril Autominer 🌿\n" +
            "-- Priority: Titanium (Diorite) > Pure Mithril (Prismarine Bricks) > Mithril > Base (Terracotta/Wool)\n\n" +
            "local mithrilMined = 0\n" +
            "local titaniumSpawned = 0\n\n" +
            "local ORE_TYPES = {\n" +
            "    \"polished_diorite\", \"diorite\", \"prismarine_bricks\",\n" +
            "    \"prismarine\", \"dark_prismarine\", \"cyan_terracotta\",\n" +
            "    \"light_blue_terracotta\", \"gray_wool\", \"light_blue_wool\"\n" +
            "}\n\n" +
            "print(\"Mithril Vein Miner started! ⛏\")\n" +
            "bot.selectSlot(1)\n\n" +
            "while bot.isRunning() do\n" +
            "    local ore = bot.findNearestOre({\n" +
            "        types = ORE_TYPES,\n" +
            "        range = 4.8\n" +
            "    })\n\n" +
            "    if ore then\n" +
            "        bot.lookAt(ore, { glide = 380, inaccuracy = 0.2 })\n" +
            "        bot.hold(\"attack\")\n\n" +
            "        while not ore:isBroken() do\n" +
            "            if ore:isStuck() then\n" +
            "                bot.resetBreak()\n" +
            "                wait(140)\n" +
            "            end\n" +
            "            wait(50)\n" +
            "        end\n\n" +
            "        bot.release(\"attack\")\n\n" +
            "        if ore:isTitaniumSpawn() then\n" +
            "            titaniumSpawned = titaniumSpawned + 1\n" +
            "            print(\"Titanium spawned! (#\" .. titaniumSpawned .. \") - Finding next ore... ✨\")\n" +
            "        else\n" +
            "            mithrilMined = mithrilMined + 1\n" +
            "            print(\"Mined ores: \" .. mithrilMined)\n" +
            "        end\n" +
            "    else\n" +
            "        wait(500)\n" +
            "    end\n" +
            "end\n\n" +
            "bot.release(\"all\")\n" +
            "print(\"Mithril Miner stopped. ✿\")\n";

        String dwarvenCommissions =
            "-- 🌸 Scriptworks - Full Autonomous Dwarven Commissions Solver ⛏\n" +
            "print(\"Dwarven Commissions Solver engaged! 🌸\")\n" +
            "bot.selectSlot(1)\n\n" +
            "local ORE_TYPES = {\n" +
            "    \"polished_diorite\", \"diorite\", \"prismarine_bricks\",\n" +
            "    \"prismarine\", \"dark_prismarine\", \"cyan_terracotta\",\n" +
            "    \"light_blue_terracotta\", \"gray_wool\", \"light_blue_wool\"\n" +
            "}\n\n" +
            "while bot.isRunning() do\n" +
            "    -- 1. Auto Pickaxe Ability\n" +
            "    if bot.isAbilityReady() then\n" +
            "        bot.useAbility()\n" +
            "        print(\"Activated Mining Speed Boost! ⚡\")\n" +
            "    end\n\n" +
            "    -- 2. Check for completed commissions to claim first!\n" +
            "    local commissions = bot.getCommissions()\n" +
            "    local hasClaimable = false\n" +
            "    for i = 1, #commissions do\n" +
            "        if commissions[i].completed then\n" +
            "            hasClaimable = true\n" +
            "            break\n" +
            "        end\n" +
            "    end\n\n" +
            "    if hasClaimable then\n" +
            "        print(\"Commission complete! Dispatching claim... 🎁\")\n" +
            "        bot.claimCommissions()\n" +
            "        wait(1200)\n" +
            "    end\n\n" +
            "    -- 3. Select optimal achievable commission (ignores inactive events like Goblin Raid!)\n" +
            "    local target = bot.getOptimalCommission()\n\n" +
            "    -- 4. Follow SkyHanni navigation line if active, or navigate to target zone\n" +
            "    if bot.hasSkyHanniPath() then\n" +
            "        print(\"Following SkyHanni navigation line... ✨\")\n" +
            "        bot.followSkyHanniPath()\n" +
            "        wait(500)\n" +
            "    elseif target and target.zone and target.zone ~= \"any\" and target.canCompleteNow then\n" +
            "        local curZone = bot.getZone()\n" +
            "        if curZone ~= target.zone then\n" +
            "            print(\"Target: \" .. target.name .. \" (\" .. target.percent .. \"%) -> Traveling to \" .. target.zone .. \" 🍃\")\n" +
            "            bot.goToZone(target.zone)\n" +
            "            wait(600)\n" +
            "        end\n" +
            "    end\n\n" +
            "    -- 5. Mine target ore in current zone\n" +
            "    local ore = bot.findNearestOre({\n" +
            "        types = ORE_TYPES,\n" +
            "        range = 4.8\n" +
            "    })\n\n" +
            "    if ore then\n" +
            "        bot.lookAt(ore, { glide = 360, inaccuracy = 0.2 })\n" +
            "        bot.hold(\"attack\")\n\n" +
            "        while not ore:isBroken() do\n" +
            "            if ore:isStuck() then\n" +
            "                bot.resetBreak()\n" +
            "                wait(140)\n" +
            "            end\n" +
            "            wait(50)\n" +
            "        end\n\n" +
            "        bot.release(\"attack\")\n" +
            "    else\n" +
            "        wait(400)\n" +
            "    end\n" +
            "end\n\n" +
            "bot.release(\"all\")\n" +
            "print(\"Commission solver stopped. ✿\")\n";

        String pestHunter =
            "-- 🌸 Scriptworks - Full Autonomous Garden Pest Hunter 🐝\n" +
            "print(\"Garden Pest Hunter engaged! ⚔\")\n" +
            "bot.selectSlot(1)\n\n" +
            "while bot.isRunning() do\n" +
            "    local pestCount = bot.getPestCount()\n" +
            "    local nearestPest = bot.findNearestPest()\n\n" +
            "    if nearestPest then\n" +
            "        print(\"Found active pest: \" .. nearestPest.name .. \" (\" .. string.format(\"%.1f\", nearestPest.distance) .. \"m away)! Engaging...\")\n" +
            "        bot.huntPest(nearestPest)\n" +
            "        wait(500)\n" +
            "    elseif pestCount > 0 then\n" +
            "        local infested = bot.getInfestedPlots()\n" +
            "        if #infested > 0 then\n" +
            "            print(\"Pests detected in Plot \" .. infested[1] .. \"! Traveling to plot... 🍃\")\n" +
            "            bot.goToPlot(infested[1])\n" +
            "            wait(1000)\n" +
            "        else\n" +
            "            print(\"Searching garden for active pests... ⏳\")\n" +
            "            wait(1200)\n" +
            "        end\n" +
            "    else\n" +
            "        wait(2000)\n" +
            "    end\n" +
            "end\n\n" +
            "bot.release(\"all\")\n" +
            "print(\"Pest Hunter stopped. ✿\")\n";

        String gardenExterminator =
            "-- 🌸 Scriptworks - Garden Farm & Auto Pest Exterminator 🌾🐝\n" +
            "-- Automatically pauses farming to hunt pests when count reaches threshold!\n\n" +
            "local FARM_SLOT = 1         -- Slot for Hoe / Farming tool\n" +
            "local VACUUM_SLOT = 2       -- Slot for Vacuum / Weapon\n" +
            "local PEST_THRESHOLD = 5    -- Exterminate when pests >= 5\n" +
            "local CROP_YAW_OFFSET = 0   -- 0 for standard crops, 45 for Cane\n" +
            "local CROP_PITCH = 0.0\n\n" +
            "print(\"Garden Farm + Pest Exterminator started! 🌾\")\n" +
            "bot.snapToCardinal(CROP_YAW_OFFSET, CROP_PITCH, 300)\n" +
            "bot.selectSlot(FARM_SLOT)\n" +
            "wait(400)\n\n" +
            "local currentDirection = \"left\"\n" +
            "bot.hold(currentDirection)\n" +
            "bot.hold(\"attack\")\n\n" +
            "local checkCounter = 0\n\n" +
            "while bot.isRunning() do\n" +
            "    checkCounter = checkCounter + 1\n" +
            "    -- Check pest scoreboard every ~2 seconds (40 ticks * 50ms)\n" +
            "    if checkCounter >= 40 then\n" +
            "        checkCounter = 0\n" +
            "        local pestCount = bot.getPestCount()\n\n" +
            "        if pestCount >= PEST_THRESHOLD then\n" +
            "            print(\"🚨 Pests detected: \" .. pestCount .. \" (>= \" .. PEST_THRESHOLD .. \")! Pausing farm to exterminate... ⚔\")\n" +
            "            bot.release(\"all\")\n" +
            "            local returnPos = bot.getPosition()\n" +
            "            bot.selectSlot(VACUUM_SLOT)\n" +
            "            wait(300)\n\n" +
            "            -- Hunt pests until plot is cleared or limit reached\n" +
            "            local huntAttempts = 0\n" +
            "            while bot.isRunning() and huntAttempts < 15 do\n" +
            "                local target = bot.findNearestPest()\n" +
            "                if target then\n" +
            "                    print(\"Hunting \" .. target.name .. \" (\" .. string.format(\"%.1f\", target.distance) .. \"m away)... ⚔\")\n" +
            "                    bot.huntPest(target)\n" +
            "                    wait(400)\n" +
            "                    huntAttempts = huntAttempts + 1\n" +
            "                else\n" +
            "                    local infested = bot.getInfestedPlots()\n" +
            "                    if #infested > 0 and bot.getPestCount() > 0 then\n" +
            "                        print(\"Traveling to infested Plot \" .. infested[1] .. \"... 🍃\")\n" +
            "                        bot.goToPlot(infested[1])\n" +
            "                        wait(800)\n" +
            "                        huntAttempts = huntAttempts + 1\n" +
            "                    else\n" +
            "                        break\n" +
            "                    end\n" +
            "                end\n" +
            "            end\n\n" +
            "            print(\"Extermination finished! Returning to farm... 🌾\")\n" +
            "            if returnPos and returnPos.x then\n" +
            "                bot.pathfindTo(returnPos.x, returnPos.y, returnPos.z)\n" +
            "                wait(300)\n" +
            "            end\n\n" +
            "            bot.snapToCardinal(CROP_YAW_OFFSET, CROP_PITCH, 300)\n" +
            "            bot.selectSlot(FARM_SLOT)\n" +
            "            wait(300)\n" +
            "            bot.resetStall()\n" +
            "            bot.hold(currentDirection)\n" +
            "            bot.hold(\"attack\")\n" +
            "        end\n" +
            "    end\n\n" +
            "    -- Lane switching upon reaching boundary wall\n" +
            "    if bot.isStalled(4) then\n" +
            "        print(\"Row boundary reached! Switching lanes... 🔄\")\n" +
            "        bot.release(currentDirection)\n\n" +
            "        bot.hold(\"forward\")\n" +
            "        wait(220)\n" +
            "        bot.release(\"forward\")\n\n" +
            "        if currentDirection == \"left\" then\n" +
            "            currentDirection = \"right\"\n" +
            "        else\n" +
            "            currentDirection = \"left\"\n" +
            "        end\n\n" +
            "        bot.resetStall()\n" +
            "        bot.hold(currentDirection)\n" +
            "    end\n\n" +
            "    wait(50)\n" +
            "end\n\n" +
            "bot.release(\"all\")\n" +
            "print(\"Garden Farm + Pest Exterminator stopped. ✿\")\n";

        // Always ensure updated Lua templates
        if (!scripts.containsKey("Garden_Auto_Exterminator") || !scripts.get("Garden_Auto_Exterminator").contains("PEST_THRESHOLD")) {
            saveScript("Garden_Auto_Exterminator", gardenExterminator);
        }
        if (!scripts.containsKey("Pest_Hunter") || !scripts.get("Pest_Hunter").contains("bot.huntPest")) {
            saveScript("Pest_Hunter", pestHunter);
        }
        if (!scripts.containsKey("Dwarven_Commissions") || !scripts.get("Dwarven_Commissions").contains("bot.getCommissions")) {
            saveScript("Dwarven_Commissions", dwarvenCommissions);
        }
        if (!scripts.containsKey("Mithril_Miner") || !scripts.get("Mithril_Miner").contains("bot.findNearestOre")) {
            saveScript("Mithril_Miner", mithrilMiner);
        }
        if (!scripts.containsKey("Garden_Farming") || !scripts.get("Garden_Farming").contains("bot.isStalled")) {
            saveScript("Garden_Farming", gardenFarming);
        }
        if (!scripts.containsKey("Auto_Miner") || !scripts.get("Auto_Miner").contains("bot.findNearestOre")) {
            saveScript("Auto_Miner", autoMiner);
        }
        if (!scripts.containsKey("Mob_Slayer") || !scripts.get("Mob_Slayer").contains("bot.findNearestEntity")) {
            saveScript("Mob_Slayer", mobSlayer);
        }
        if (!scripts.containsKey("Cane_Runner") || !scripts.get("Cane_Runner").contains("bot.isStalled")) {
            saveScript("Cane_Runner", caneRunner);
        }
        if (!scripts.containsKey("Chat_Warp") || !scripts.get("Chat_Warp").contains("bot.chat")) {
            saveScript("Chat_Warp", chatWarp);
        }

        // Register All Hypixel SkyBlock Garden Crop Farms
        saveCropIfMissing("Farm_Wheat", generateCropScript("Wheat", "Euclid's Wheat Hoe", "🌾", 0.0f, 0.0f, false, 220, "Standard Flat Plot / Lane Megafarm"));
        saveCropIfMissing("Farm_Carrot", generateCropScript("Carrot", "Gauss Carrot Hoe", "🥕", 0.0f, 0.0f, false, 220, "Standard Flat Plot / Lane Megafarm"));
        saveCropIfMissing("Farm_Potato", generateCropScript("Potato", "Pythagoras Potato Hoe", "🥔", 0.0f, 0.0f, false, 220, "Standard Flat Plot / Lane Megafarm"));
        saveCropIfMissing("Farm_Nether_Wart", generateCropScript("Nether Wart", "Newton Nether Wart Hoe", "🍄‍🟫", 0.0f, 0.0f, false, 220, "Soul Sand Flat Plot / Lane Megafarm"));
        saveCropIfMissing("Farm_Sugar_Cane", generateCaneStyleCropScript("Sugar Cane", "Turing Sugar Cane Hoe", "🎋", 45.0f, 0.0f, 1000, "A -> W(1s) -> S -> D(1s) Cane Trench Megafarm"));
        saveCropIfMissing("Farm_Sunflower", generateCaneStyleCropScript("Sunflower", "Sunflower Hoe / Axe", "🌻", 45.0f, 0.0f, 1000, "A -> W(1s) -> S -> D(1s) Cane-Style Trench Megafarm"));
        saveCropIfMissing("Farm_Rose", generateCaneStyleCropScript("Rose", "Rose Hoe / Axe", "🌹", 45.0f, 0.0f, 1000, "A -> W(1s) -> S -> D(1s) Cane-Style Trench Megafarm"));
        saveCropIfMissing("Farm_Melon", generateCropScript("Melon", "Melon Dicer 3.0", "🍉", 90.0f, 28.0f, false, 240, "4-5 Row Slice Megafarm"));
        saveCropIfMissing("Farm_Pumpkin", generateCropScript("Pumpkin", "Pumpkin Dicer 3.0", "🎃", 90.0f, 28.0f, false, 240, "4-5 Row Slice Megafarm"));
        saveCropIfMissing("Farm_Mushroom", generateCropScript("Mushroom", "Fungi Cutter", "🍄", 0.0f, 52.0f, false, 220, "Podzol/Mycelium Darkroom Floor Megafarm"));
        saveCropIfMissing("Farm_Cactus", generateCropScript("Cactus", "Cactus Knife", "🌵", 0.0f, 0.0f, false, 240, "Sand & Fence Grid Megafarm"));
        saveCropIfMissing("Farm_Cocoa", generateCropScript("Cocoa Beans", "Coco Chopper", "🍫", 90.0f, -48.0f, false, 240, "Vertical Jungle Log Wall Megafarm"));
    }

    private void saveCropIfMissing(String name, String content) {
        if (!scripts.containsKey(name) || !scripts.get(name).contains("AUTO_PEST_CLEAR") || (name.contains("Cane") && !scripts.get(name).contains("TRANSITION_MS"))) {
            saveScript(name, content);
        }
    }

    private String generateCaneStyleCropScript(String cropName, String toolName, String icon, float yawOffset, float targetPitch, int transitionMs, String layoutDesc) {
        return
            "-- 🌸 Scriptworks - Hypixel Garden Farm: " + cropName + " " + icon + "\n" +
            "-- Farm Style: " + layoutDesc + "\n" +
            "-- Tool: " + toolName + "\n" +
            "-- Target Angles: Yaw Offset = " + yawOffset + " (optimal reach angle), Pitch = " + targetPitch + "\n\n" +
            "local HOE_SLOT = 1             -- Slot for " + toolName + "\n" +
            "local VACUUM_SLOT = 2          -- Slot for Vacuum / Pest Weapon\n" +
            "local AUTO_PEST_CLEAR = true   -- Automatically hunt pests when count reaches threshold\n" +
            "local PEST_THRESHOLD = 5       -- Exterminate pests when count >= 5\n" +
            "local YAW_OFFSET = " + yawOffset + "        -- 45-degree angle cutting crop rows\n" +
            "local TARGET_PITCH = " + targetPitch + "       -- Level with crop stalks\n" +
            "local TRANSITION_MS = " + transitionMs + "     -- 1 second step into adjacent lane (W or D)\n" +
            "local STALL_TICKS = 4          -- Ticks stalled against wall before triggering lane switch\n\n" +
            "print(\"" + icon + " " + cropName + " Farm Engine starting (A -> W(1s) -> S -> D(1s) Loop)...\")\n" +
            "bot.snapToCardinal(YAW_OFFSET, TARGET_PITCH, 300)\n" +
            "bot.selectSlot(HOE_SLOT)\n" +
            "wait(350)\n\n" +
            "-- Phase state: \"A\" = moving left, \"S\" = moving back\n" +
            "local currentPhase = \"A\"\n\n" +
            "bot.hold(\"attack\")\n" +
            "bot.hold(\"a\")\n\n" +
            "local pestCheckTimer = 0\n\n" +
            "while bot.isRunning() do\n" +
            "    -- 1. Periodic Garden Pest Check (~every 2 seconds)\n" +
            "    pestCheckTimer = pestCheckTimer + 1\n" +
            "    if AUTO_PEST_CLEAR and pestCheckTimer >= 40 then\n" +
            "        pestCheckTimer = 0\n" +
            "        local pestCount = bot.getPestCount()\n" +
            "        if pestCount >= PEST_THRESHOLD then\n" +
            "            print(\"🚨 Pests detected: \" .. pestCount .. \"! Pausing to exterminate... ⚔\")\n" +
            "            bot.release(\"all\")\n" +
            "            local returnPos = bot.getPosition()\n" +
            "            bot.selectSlot(VACUUM_SLOT)\n" +
            "            wait(250)\n\n" +
            "            local huntAttempts = 0\n" +
            "            while bot.isRunning() and huntAttempts < 15 do\n" +
            "                local target = bot.findNearestPest()\n" +
            "                if target then\n" +
            "                    print(\"Hunting \" .. target.name .. \" (\" .. string.format(\"%.1f\", target.distance) .. \"m away)... ⚔\")\n" +
            "                    bot.huntPest(target)\n" +
            "                    wait(400)\n" +
            "                    huntAttempts = huntAttempts + 1\n" +
            "                else\n" +
            "                    local infested = bot.getInfestedPlots()\n" +
            "                    if #infested > 0 and bot.getPestCount() > 0 then\n" +
            "                        print(\"Traveling to infested Plot \" .. infested[1] .. \"... 🍃\")\n" +
            "                        bot.goToPlot(infested[1])\n" +
            "                        wait(800)\n" +
            "                        huntAttempts = huntAttempts + 1\n" +
            "                    else\n" +
            "                        break\n" +
            "                    end\n" +
            "                end\n" +
            "            end\n\n" +
            "            print(\"Extermination complete! Returning to farm... " + icon + "\")\n" +
            "            if returnPos and returnPos.x then\n" +
            "                bot.pathfindTo(returnPos.x, returnPos.y, returnPos.z)\n" +
            "                wait(300)\n" +
            "            end\n\n" +
            "            bot.snapToCardinal(YAW_OFFSET, TARGET_PITCH, 300)\n" +
            "            bot.selectSlot(HOE_SLOT)\n" +
            "            wait(300)\n" +
            "            bot.resetStall()\n" +
            "            bot.hold(\"attack\")\n" +
            "            if currentPhase == \"A\" then\n" +
            "                bot.hold(\"a\")\n" +
            "            else\n" +
            "                bot.hold(\"s\")\n" +
            "            end\n" +
            "        end\n" +
            "    end\n\n" +
            "    -- 2. Wall / Lane Boundary Detection\n" +
            "    if bot.isStalled(STALL_TICKS) then\n" +
            "        if currentPhase == \"A\" then\n" +
            "            print(\"End of 'A' lane reached! Stepping W for 1 second... 🔄\")\n" +
            "            bot.release(\"a\")\n" +
            "            bot.hold(\"w\")\n" +
            "            wait(TRANSITION_MS)\n" +
            "            bot.release(\"w\")\n\n" +
            "            bot.resetStall()\n" +
            "            currentPhase = \"S\"\n" +
            "            bot.hold(\"s\")\n" +
            "            bot.hold(\"attack\")\n" +
            "        else\n" +
            "            print(\"End of 'S' lane reached! Stepping D for 1 second... 🔄\")\n" +
            "            bot.release(\"s\")\n" +
            "            bot.hold(\"d\")\n" +
            "            wait(TRANSITION_MS)\n" +
            "            bot.release(\"d\")\n\n" +
            "            bot.resetStall()\n" +
            "            currentPhase = \"A\"\n" +
            "            bot.hold(\"a\")\n" +
            "            bot.hold(\"attack\")\n" +
            "        end\n" +
            "    end\n\n" +
            "    wait(50)\n" +
            "end\n\n" +
            "bot.release(\"all\")\n" +
            "print(\"" + icon + " " + cropName + " Farm stopped. ✿\")\n";
    }

    private String generateCropScript(String cropName, String toolName, String icon, float yawOffset, float targetPitch, boolean forwardStrafe, int laneSwitchMs, String layoutDesc) {
        return
            "-- 🌸 Scriptworks - Hypixel Garden Farm: " + cropName + " " + icon + "\n" +
            "-- Farm Style: " + layoutDesc + "\n" +
            "-- Tool: " + toolName + "\n" +
            "-- Target Angles: Yaw Offset = " + yawOffset + ", Pitch = " + targetPitch + "\n\n" +
            "local HOE_SLOT = 1             -- Slot for " + toolName + "\n" +
            "local VACUUM_SLOT = 2          -- Slot for Vacuum / Pest Weapon\n" +
            "local AUTO_PEST_CLEAR = true   -- Automatically hunt pests when count reaches threshold\n" +
            "local PEST_THRESHOLD = 5       -- Exterminate pests when count >= 5\n" +
            "local YAW_OFFSET = " + yawOffset + "        -- Snapped angle relative to lane\n" +
            "local TARGET_PITCH = " + targetPitch + "      -- Pitch angle\n" +
            "local FORWARD_STRAFE = " + forwardStrafe + "   -- Dual forward + strafe movement\n" +
            "local LANE_SWITCH_MS = " + laneSwitchMs + "     -- Duration to step forward into next lane\n" +
            "local STALL_TICKS = 4          -- Ticks stalled against wall before triggering switch\n\n" +
            "print(\"" + icon + " " + cropName + " Farm Engine starting...\")\n" +
            "bot.snapToCardinal(YAW_OFFSET, TARGET_PITCH, 300)\n" +
            "bot.selectSlot(HOE_SLOT)\n" +
            "wait(350)\n\n" +
            "local currentStrafe = \"left\"\n" +
            "bot.hold(currentStrafe)\n" +
            (forwardStrafe ? "bot.hold(\"forward\")\n" : "") +
            "bot.hold(\"attack\")\n\n" +
            "local pestCheckTimer = 0\n\n" +
            "while bot.isRunning() do\n" +
            "    -- 1. Periodic Garden Pest Check (~every 2 seconds)\n" +
            "    pestCheckTimer = pestCheckTimer + 1\n" +
            "    if AUTO_PEST_CLEAR and pestCheckTimer >= 40 then\n" +
            "        pestCheckTimer = 0\n" +
            "        local pestCount = bot.getPestCount()\n" +
            "        if pestCount >= PEST_THRESHOLD then\n" +
            "            print(\"🚨 Pests detected: \" .. pestCount .. \"! Pausing to exterminate... ⚔\")\n" +
            "            bot.release(\"all\")\n" +
            "            local returnPos = bot.getPosition()\n" +
            "            bot.selectSlot(VACUUM_SLOT)\n" +
            "            wait(250)\n\n" +
            "            local huntAttempts = 0\n" +
            "            while bot.isRunning() and huntAttempts < 15 do\n" +
            "                local target = bot.findNearestPest()\n" +
            "                if target then\n" +
            "                    print(\"Hunting \" .. target.name .. \" (\" .. string.format(\"%.1f\", target.distance) .. \"m away)... ⚔\")\n" +
            "                    bot.huntPest(target)\n" +
            "                    wait(400)\n" +
            "                    huntAttempts = huntAttempts + 1\n" +
            "                else\n" +
            "                    local infested = bot.getInfestedPlots()\n" +
            "                    if #infested > 0 and bot.getPestCount() > 0 then\n" +
            "                        print(\"Traveling to infested Plot \" .. infested[1] .. \"... 🍃\")\n" +
            "                        bot.goToPlot(infested[1])\n" +
            "                        wait(800)\n" +
            "                        huntAttempts = huntAttempts + 1\n" +
            "                    else\n" +
            "                        break\n" +
            "                    end\n" +
            "                end\n" +
            "            end\n\n" +
            "            print(\"Extermination complete! Returning to farm... " + icon + "\")\n" +
            "            if returnPos and returnPos.x then\n" +
            "                bot.pathfindTo(returnPos.x, returnPos.y, returnPos.z)\n" +
            "                wait(300)\n" +
            "            end\n\n" +
            "            bot.snapToCardinal(YAW_OFFSET, TARGET_PITCH, 300)\n" +
            "            bot.selectSlot(HOE_SLOT)\n" +
            "            wait(300)\n" +
            "            bot.resetStall()\n" +
            "            bot.hold(currentStrafe)\n" +
            (forwardStrafe ? "            bot.hold(\"forward\")\n" : "") +
            "            bot.hold(\"attack\")\n" +
            "        end\n" +
            "    end\n\n" +
            "    -- 2. Wall / Lane Boundary Detection\n" +
            "    if bot.isStalled(STALL_TICKS) then\n" +
            "        print(\"Row boundary reached! Switching lanes... 🔄\")\n" +
            "        bot.release(currentStrafe)\n" +
            (forwardStrafe ? "        bot.release(\"forward\")\n\n" : "\n") +
            "        -- Step forward into adjacent row\n" +
            "        bot.hold(\"forward\")\n" +
            "        wait(LANE_SWITCH_MS)\n" +
            "        bot.release(\"forward\")\n\n" +
            "        -- Toggle strafe direction\n" +
            "        if currentStrafe == \"left\" then\n" +
            "            currentStrafe = \"right\"\n" +
            "        else\n" +
            "            currentStrafe = \"left\"\n" +
            "        end\n\n" +
            "        bot.resetStall()\n" +
            "        bot.hold(currentStrafe)\n" +
            (forwardStrafe ? "        bot.hold(\"forward\")\n" : "") +
            "    end\n\n" +
            "    wait(50)\n" +
            "end\n\n" +
            "bot.release(\"all\")\n" +
            "print(\"" + icon + " " + cropName + " Farm stopped. ✿\")\n";
    }

    public synchronized void loadAll() {
        scripts.clear();
        if (!Files.exists(SCRIPTS_DIR)) {
            return;
        }

        try (DirectoryStream<Path> stream = Files.newDirectoryStream(SCRIPTS_DIR)) {
            for (Path entry : stream) {
                String filename = entry.getFileName().toString();
                if (filename.endsWith(".sw") || filename.endsWith(".lua")) {
                    int dot = filename.lastIndexOf('.');
                    String name = filename.substring(0, dot);
                    try {
                        String content = Files.readString(entry);
                        scripts.put(name, content);
                    } catch (IOException e) {
                        e.printStackTrace();
                    }
                }
            }
        } catch (IOException e) {
            e.printStackTrace();
        }
    }

    public synchronized void saveScript(String name, String content) {
        String cleanName = sanitizeName(name);
        scripts.put(cleanName, content);
        Path luaFile = SCRIPTS_DIR.resolve(cleanName + ".lua");
        Path swFile = SCRIPTS_DIR.resolve(cleanName + ".sw");
        try {
            if (Files.exists(luaFile)) {
                Files.writeString(luaFile, content);
            } else {
                Files.writeString(swFile, content);
            }
        } catch (IOException e) {
            e.printStackTrace();
        }
    }

    public synchronized void deleteScript(String name) {
        String cleanName = sanitizeName(name);
        scripts.remove(cleanName);
        try {
            Files.deleteIfExists(SCRIPTS_DIR.resolve(cleanName + ".lua"));
            Files.deleteIfExists(SCRIPTS_DIR.resolve(cleanName + ".sw"));
        } catch (IOException e) {
            e.printStackTrace();
        }
    }

    public synchronized String getScript(String name) {
        if (name == null) return null;
        return scripts.get(sanitizeName(name));
    }

    public synchronized List<String> getScriptNames() {
        List<String> list = new ArrayList<>(scripts.keySet());
        // Prioritize primary automation and crop farm scripts at the top of the list
        String[] topPrio = {
            "Garden_Auto_Exterminator", "Pest_Hunter", "Garden_Farming",
            "Farm_Wheat", "Farm_Carrot", "Farm_Potato", "Farm_Nether_Wart",
            "Farm_Sugar_Cane", "Farm_Sunflower", "Farm_Rose", "Farm_Melon",
            "Farm_Pumpkin", "Farm_Mushroom", "Farm_Cactus", "Farm_Cocoa",
            "Mithril_Miner", "Dwarven_Commissions"
        };
        for (int i = topPrio.length - 1; i >= 0; i--) {
            String p = topPrio[i];
            if (list.contains(p)) {
                list.remove(p);
                list.add(0, p);
            }
        }
        return list;
    }

    public static String sanitizeName(String name) {
        return name.trim().replaceAll("[^a-zA-Z0-9_\\-]", "_");
    }
}
