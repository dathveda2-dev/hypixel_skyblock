-- 🌸 Scriptworks - Hypixel Garden Farm: Sugar Cane 🎋
-- Exact Movement Cycle:
-- 1. Start: ONLY 'a' + 'attack' down the lane (keeps player angle)
-- 2. Wall End: Release all -> ONLY 'w' for 1 second -> Release all
-- 3. Next Lane: ONLY 's' + 'attack' down the lane
-- 4. Wall End: Release all -> ONLY 'd' for 1 second -> Release all
-- 5. Loop back to 1.
-- INVARIANT: NEVER 2 movement keys pressed at once!

local HOE_SLOT = 1             -- Slot for Sugar Cane Hoe
local TRANSITION_MS = 1000     -- 1 second step into adjacent lane (W or D)
local STALL_MIN_TICKS = 8      -- Number of stalled ticks against wall to trigger transition
local GRACE_TICKS = 30         -- Grace period (1.5s) after starting a lane before checking stall

print("🎋 Sugar Cane Farm starting: Pure 'A' -> 'W'(1s) -> 'S' -> 'D'(1s)...")

-- Clear any stuck keys from previous runs
bot.release("all")
bot.selectSlot(HOE_SLOT)
bot.resetStall()
wait(200)

local currentMoveKey = "a"
local laneTickCounter = 0

-- Start first lane: ONLY 'a' + 'attack'
bot.hold("attack")
bot.hold(currentMoveKey)

while bot.isRunning() do
    laneTickCounter = laneTickCounter + 1

    -- Only check for wall collision after grace period (gives player time to accelerate)
    if laneTickCounter > GRACE_TICKS and bot.isStalled(STALL_MIN_TICKS) then
        if currentMoveKey == "a" then
            print("Wall reached at end of A lane! Stepping W for 1s... 🔄")
            bot.release("all")
            wait(50)

            -- Step ONLY W for 1 second
            bot.hold("w")
            wait(TRANSITION_MS)
            bot.release("all")
            wait(50)

            -- Transition to S lane
            bot.resetStall()
            currentMoveKey = "s"
            laneTickCounter = 0

            bot.hold("attack")
            bot.hold(currentMoveKey)
        else
            print("Wall reached at end of S lane! Stepping D for 1s... 🔄")
            bot.release("all")
            wait(50)

            -- Step ONLY D for 1 second
            bot.hold("d")
            wait(TRANSITION_MS)
            bot.release("all")
            wait(50)

            -- Transition to A lane
            bot.resetStall()
            currentMoveKey = "a"
            laneTickCounter = 0

            bot.hold("attack")
            bot.hold(currentMoveKey)
        end
    end

    wait(50)
end

bot.release("all")
print("🎋 Sugar Cane Farm stopped. ✿")
