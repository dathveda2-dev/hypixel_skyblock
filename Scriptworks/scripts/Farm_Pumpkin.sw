-- 🌸 Scriptworks - Hypixel Garden Farm: Pumpkin 🎃
-- Farm Style: 4-5 Row Horizontal/Vertical Slice Megafarm
-- Tool: Pumpkin Dicer 3.0
-- Recommended Speed: 260-280 speed
-- Target Angles: Yaw Offset = 90.0 (facing crop row face), Pitch = 28.0 (cuts pumpkins without hitting stems)

local HOE_SLOT = 1             -- Slot for Pumpkin Dicer 3.0
local VACUUM_SLOT = 2          -- Slot for Vacuum / Pest Weapon
local AUTO_PEST_CLEAR = true   -- Automatically hunt pests when count reaches threshold
local PEST_THRESHOLD = 5       -- Exterminate pests when count >= 5
local YAW_OFFSET = 90.0        -- Snapped perpendicular to farming lane
local TARGET_PITCH = 28.0      -- 28 degrees down targets pumpkin blocks, leaves stems intact
local FORWARD_STRAFE = false   -- Pure strafing (A/D)
local LANE_SWITCH_MS = 240     -- Step forward duration into adjacent lane
local STALL_TICKS = 4          -- Ticks stalled against wall before triggering switch

print("🎃 Pumpkin Farm Engine starting...")
bot.snapToCardinal(YAW_OFFSET, TARGET_PITCH, 300)
bot.selectSlot(HOE_SLOT)
wait(350)

local currentStrafe = "left"
bot.hold(currentStrafe)
bot.hold("attack")

local pestCheckTimer = 0

while bot.isRunning() do
    -- 1. Periodic Garden Pest Check (~every 2 seconds)
    pestCheckTimer = pestCheckTimer + 1
    if AUTO_PEST_CLEAR and pestCheckTimer >= 40 then
        pestCheckTimer = 0
        local pestCount = bot.getPestCount()
        if pestCount >= PEST_THRESHOLD then
            print("🚨 Pests detected: " .. pestCount .. "! Pausing to exterminate... ⚔")
            bot.release("all")
            local returnPos = bot.getPosition()
            bot.selectSlot(VACUUM_SLOT)
            wait(250)

            local huntAttempts = 0
            while bot.isRunning() and huntAttempts < 15 do
                local target = bot.findNearestPest()
                if target then
                    print("Hunting " .. target.name .. " (" .. string.format("%.1f", target.distance) .. "m away)... ⚔")
                    bot.huntPest(target)
                    wait(400)
                    huntAttempts = huntAttempts + 1
                else
                    local infested = bot.getInfestedPlots()
                    if #infested > 0 and bot.getPestCount() > 0 then
                        print("Traveling to infested Plot " .. infested[1] .. "... 🍃")
                        bot.goToPlot(infested[1])
                        wait(800)
                        huntAttempts = huntAttempts + 1
                    else
                        break
                    end
                end
            end

            print("Extermination complete! Returning to pumpkin lane... 🎃")
            if returnPos and returnPos.x then
                bot.pathfindTo(returnPos.x, returnPos.y, returnPos.z)
                wait(300)
            end

            bot.snapToCardinal(YAW_OFFSET, TARGET_PITCH, 300)
            bot.selectSlot(HOE_SLOT)
            wait(300)
            bot.resetStall()
            bot.hold(currentStrafe)
            bot.hold("attack")
        end
    end

    -- 2. Wall / Lane Boundary Detection
    if bot.isStalled(STALL_TICKS) then
        print("Row boundary reached! Switching lanes... 🔄")
        bot.release(currentStrafe)

        -- Step forward into adjacent row
        bot.hold("forward")
        wait(LANE_SWITCH_MS)
        bot.release("forward")

        -- Toggle strafe direction
        if currentStrafe == "left" then
            currentStrafe = "right"
        else
            currentStrafe = "left"
        end

        bot.resetStall()
        bot.hold(currentStrafe)
    end

    wait(50)
end

bot.release("all")
print("🎃 Pumpkin Farm stopped. ✿")
