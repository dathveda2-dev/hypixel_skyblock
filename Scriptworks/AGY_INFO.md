# AGY_INFO / SCRIPTWORKS ARCHITECTURE CONTEXT
TYPE: SYSTEM_STATE_SUMMARY
TARGET_CONSUMER: AGENT_PAIR_PROGRAMMER
FORMAT: COMPACT_SEMANTIC_DENSE

[WORKSPACE_META]
RepoRoot: /home/weird/AI_directory/Scriptworks
Logo: Scriptworks.jpg (source) -> src/main/resources/assets/scriptworks/icon.png
Env: Linux, Fabric 26.2, Fabric Loader 0.18.4, Loom 1.19.4, GraalVM 25.4.4
BuildCmd: ./gradlew clean build -> build/libs/scriptworks-2.0.0.jar
ModId: scriptworks (formerly autogarden rebranded to Scriptworks 2.0.0)

[HARD_CONSTRAINTS]
1. ZERO_PACKET_POLICY: No network packets (C2S/S2C). Automation strictly operates via client inputs (`KeyMapping.setDown(boolean)`, `player.setYRot()`, `player.setXRot()`).
2. HUMAN_INPUT_PHYSICS: Snapping or instant angular teleports are forbidden outside debug. Movements require Quintic S-curve easing ($6t^5 - 15t^4 + 10t^3$), Fitts duration scaling ($t \ge 420\text{ms} + \sqrt{\theta} \times 45\text{ms}$), hand tremors, and continuous active mining sinusoidal/Gaussian surface drift while `keyAttack` is held.
3. THEME_NO_BLACK: Pitch-black (`#000000`) is prohibited in editor canvas. Script block must render as luminous Baby Blue (`0xFF90D0F6`) with `#0B1728` midnight navy ink text and `#4285C4` border.

[CORE_COMPONENTS]
com.scriptworks.ScriptworksClient:
  Role: ModInitializer client entrypoint.
  Hooks: ClientTickEvents.END_CLIENT_TICK -> ScriptEngine.tick(), ClientPlayConnectionEvents.DISCONNECT -> reset.
  State: active (boolean), activeScriptName (String). Keybind: Key R -> toggle executor GUI.

com.scriptworks.ScriptEngine:
  Role: Lua 5.2 execution engine (powered by LuaJ) with native coroutines and `bot` API.
  Coroutines & Async Execution:
    - Main script chunk is executed as a Lua coroutine (`LuaThread`).
    - `wait(ms)` / `sleep(ms)` yields the coroutine with a millisecond delay without blocking the Minecraft client thread.
    - `tick()` checks `now >= resumeTime`, resumes the Lua coroutine.
    - Yields during camera glide (`bot.lookAt(target, { wait = true })`) until `HumanCamera` finishes gliding.
  The `bot` API:
    - Inputs: `bot.hold(key)`, `bot.release(key)`, `bot.click(key, [ms])`, `bot.jump()`, `bot.selectSlot(slot)`, `bot.isRunning()`, `bot.stop(reason)`.
    - Perception: `bot.findNearestOre({ types = {...}, range = ... })` returns rich `Ore` table with `:isBroken()`, `:isTitaniumSpawn()`, `:isStuck()`, `:getBreakStage()`.
    - Human Aiming: `bot.lookAt(target, { glide = ms, inaccuracy = deg, wait = bool })`, `bot.lookAngles(yaw, pitch)`.
    - Anti-Stuck: `bot.resetBreak()` releases attack for 120ms to reset Hypixel desync, then auto-reengages.
    - Entities: `bot.findNearestEntity({ type = "hostile", range = ... })`.
    - Events: `bot.on("standing_on" | "looking_at" | "stuck" | "falling" | "stop", callback)`.
    - Utilities: `print(...)`, `log(...)`, `chat(...)`, `bot.getStandingOn()`, `bot.isLookingAt(...)`, `bot.getPosition()`, `bot.getYaw()`, `bot.getPitch()`, `bot.getHealth()`, `bot.pathfindTo(x, y, z)`.
  Aiming Subsystem (searchNearestBlock):
    - Target candidate scoring: Base score = `angularStroke = hypot(deltaYaw, deltaPitch * 1.15)`.
    - Vicinity Titanium Rule: Diorite/Polished Diorite within $\le 35^\circ$ stroke receives `-35.0` score bonus; $> 35^\circ$ stroke receives `+55.0` penalty (avoids across-screen whips).
    - Pure Mithril (Prismarine Bricks) $\le 35^\circ$ receives `-10.0` score bonus.
    - Fresh Titanium Spawn Exclusion: When Mithril breaks and spawns Titanium, that position (`lastTitaniumSpawnPos`) is excluded for 4.5s so the engine never gets stuck on the newly transformed block; it prioritizes other nearby Titanium or another Mithril block.
    - Raycasting: `ClipContext(eyePos, center, COLLIDER, NONE, player)` ensures line of sight (occluded ores / bedrock skipped).
    - Visible Face Center: Targets geometric dead center of exposed face (`blockCenter.add(face.getStepX() * 0.49, ...)`), strictly eliminating edge jitter.
    - Gliding & Inaccuracy: Direct confident Quintic S-curve; inaccuracy bounded ($\le 0.12^\circ$) to stay firmly on block center.
  Block Destruction & Anti-Stuck Watchdog:
    - Reads client break progress from `ClientLevel.destructionProgress()` (populated by Hypixel's block destruction packets) or `gameMode.getDestroyStage()`.
    - Detects stalled progress: if break stage freezes $> 1200\text{ms}$ or no crack appears $> 1400\text{ms}$, flags `isMiningStuck = true`.
    - Method `resetBreak()`: releases attack for $120\text{ms}$ to clear Hypixel desync, then automatically re-engages attack.

com.scriptworks.HumanCamera:
  Role: Mouse look smoothing engine.
  Math: Shortest yaw wrap via `Mth.wrapDegrees`, Quintic ease S-curve ($6t^5 - 15t^4 + 10t^3$), subtle overshoot wave on turns $> 20^\circ$.
  Continuous Drift: Anchored firmly to target angles (`anchorYaw`, `anchorPitch`). Oscillates with bounded physiological hand tremors ($\pm 0.015^\circ$ max) so crosshairs never wander off block face.

com.scriptworks.ScriptManager:
  Role: File persistence & default template management.
  Dir: `<configDir>/scriptworks/scripts/*.sw`
  Defaults: `Mithril_Miner`, `Garden_Farming`, `Auto_Miner`, `Mob_Slayer`, `Cane_Runner`, `Chat_Warp`.
  Sorting: `getScriptNames()` guarantees `Mithril_Miner` is at index 0.

com.scriptworks.ScriptworksExecutorScreen:
  Role: In-game executor UI.
  Editor: `MultiLineEditBox` with `.setShowBackground(false)` to eliminate vanilla black box; background rendered as `CatppuccinTheme.BABY_BLUE_BG` (`0xFF90D0F6`) with `EDITOR_TEXT` (`0xFF0B1728`).
  Sidebar: 142px wide, pagination (`◀` / `▶`), bright slate unselected cards (`0xFF4A5174`), glowing sakura selected cards (`0xFF8A4676`).
  Toolbar: `Run`, `Stop`, `Paste`, `Save`, `Copy`, `Clear`.

[DSL_GRAMMAR_QUICKREF]
- function <name>() { ... }
- on_start { ... }, on_stop { ... }
- when standing_on "<id>" { ... }, when looking_at "<id>" { ... }, when stuck { ... }, when falling { ... }
- loop { ... }, repeat <n> { ... }
- if (<cond>) { ... } else { ... }
- hold <key>, release <key>, release all, click <key>, slot <n>
- delay <ms> [| gaussian <std>]
- aim_block "<id1,id2,...>" [range] [| glide <ms>] [| inaccuracy <deg>] [| attack]
- aim_entity "<type>" [range] [| glide <ms>] [| inaccuracy <deg>] [| attack]
- chat "<msg>"

[HYPIXEL_MITHRIL_FLOW]
1. `aim_block` finds closest angular ore -> camera glides with human curve.
2. `if (looking_at ...)` -> `hold attack` + micro-drift on block face.
3. Block breaks -> turns to `minecraft:bedrock` -> `looking_at` returns false.
4. `else` branch executes -> `release attack` immediately -> calls `aim_block` for next candidate.
5. If all nearby ores are bedrock -> `found_ore == 0` -> delay 800ms -> retry until regenerated.
