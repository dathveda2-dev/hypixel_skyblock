<p align="center">
  <img src="Scriptworks.jpg" alt="Scriptworks" width="480" style="border-radius: 12px;"/>
</p>

# 🌸 Scriptworks Documentation & Scripting Guide 🌿
### *Roblox-Style In-Game Script Executor & Automation Engine for Minecraft 26.2*

**Scriptworks** transforms Minecraft into an open, script-first automation environment. Inspired by popular script executors, Scriptworks allows you to write, paste, save, load, and execute custom `.sw` automation scripts in an anime-inspired pastel Catppuccin GUI (`#1E1E2E` Mocha, Sakura pink, Mint leaf, Lavender, Peach, and Sky accents).

All farming routines, automining, mob killing / slayer routines, obstacle recoveries, and chat macros are fully defined as scripts—no hardcoded menus needed!

---

## Table of Contents
1. [Core Features & Architecture](#1-core-features--architecture)
2. [Controls & Commands](#2-controls--commands)
3. [The Scriptworks Executor GUI](#3-the-scriptworks-executor-gui)
4. [Language & Syntax Reference](#4-language--syntax-reference)
   - [Automining & Block Targeting](#automining--block-targeting)
   - [Auto Killing & Mob Targeting](#auto-killing--mob-targeting)
   - [Chat & Command Macros](#chat--command-macros)
   - [Event Hooks & Block Triggers](#event-hooks--block-triggers)
   - [Movement & Key Simulation](#movement--key-simulation)
   - [Hotbar & Camera Controls](#hotbar--camera-controls)
   - [Timing & Gaussian Delays](#timing--gaussian-delays)
   - [Conditionals (`if { } else { }`)](#conditionals-if---else---)
   - [Loops & Flow Control](#loops--flow-control)
5. [Built-in Scripts](#5-built-in-scripts)
   - [AutoGarden Farming (`Garden_Farming.sw`)](#autogarden-farming-garden_farmingsw)
   - [Auto Miner (`Auto_Miner.sw`)](#auto-miner-auto_minersw)
   - [Auto Mob Slayer (`Mob_Slayer.sw`)](#auto-mob-slayer-mob_slayersw)
   - [Cane & Nether Wart Runner (`Cane_Runner.sw`)](#cane--nether-wart-runner-cane_runnersw)
   - [Chat & Fast Warp (`Chat_Warp.sw`)](#chat--fast-warp-chat_warpsw)
6. [On-Screen HUD & World ESP (Gizmos)](#6-on-screen-hud--world-esp-gizmos)
7. [Compilation & Installation](#7-compilation--installation)

---

## 1. Core Features & Architecture

* **Paste-and-Run Executor**: Just like Roblox script executors, you can paste scripts straight from your clipboard and hit **▶ Run** to execute them immediately.
* **Native Keyboard Simulation**: All actions simulate native Minecraft `KeyMapping` states (`keyUp`, `keyDown`, `keyLeft`, `keyRight`, `keyAttack`, `keyUse`, etc.). No artificial network packets are sent to the server.
* **Automining & Entity Aiming**: Native crosshair locking to nearest target blocks or mobs with realistic yaw/pitch rotation.
* **Scripted Navigation**: Use `when standing_on "<block_id>" { ... }` blocks to define exactly how your player steers when walking over specific blocks (e.g., Sandstone, Red Sandstone, Emerald Blocks).
* **Automatic World ESP (OpenGL Gizmos)**: Every block referenced in a `when standing_on` rule is automatically highlighted in the 3D world with pastel mint outlines and sakura billboard name tags!
* **Safety & Stuck Handling**: Script your own `when stuck { ... }` and `when falling { ... }` safety behaviors, or let Scriptworks auto-disengage when an obstacle or void is detected.
* **Luminous Anime / Pastel Floral Aesthetic**: Soft bright card panels, glowing pastel borders, clean button layouts without text clipping or overlaps.

---

## 2. Controls & Commands

| Command / Hotkey | Description |
| :--- | :--- |
| **`H`** (Default Hotkey) | Toggles active script execution **ON** or **OFF** (rebindable in Controls -> Key Binds). |
| `/scriptworks` or `/sw` | Opens the Scriptworks Executor GUI. |
| `/togglefarm` | Toggles the active script (maintains backward compatibility with farm setups). |

---

## 3. The Scriptworks Executor GUI

Opening `/sw` or `/scriptworks` presents the full executor interface:

* **Saved Scripts Sidebar**:
  * Displays all `.sw` script files stored in `.minecraft/config/scriptworks/scripts/`.
  * **`+ New`**: Creates a fresh script template.
  * **`🗑 Del`**: Deletes the selected script.
  * **`⚙ Opts`**: Opens the Settings panel (speed, HUD repositioning, toggles).
  * **`? Docs`**: Opens the interactive 5-page in-game documentation.
* **Code Editor**:
  * Multi-line syntax buffer with clean pastel styling and line/char counters.
  * Quick-insert suggestion pills (`aim_block`, `aim_entity`, `attack_nearest`, `when standing_on`, etc.).
* **Status & Action Bar**:
  * Dedicated status bar showing active script status and line/char counts.
  * Adaptive action buttons:
    * **`▶ Run`**: Compiles and engages the script immediately.
    * **`⏹ Stop`**: Stops execution and releases all held keys.
    * **`📋 Paste`**: Pastes raw script text directly from your system clipboard into the editor.
    * **`💾 Save`**: Saves the current editor buffer to disk.
    * **`📋 Copy`**: Copies the entire editor buffer into your system clipboard.
    * **`🗑 Clear`**: Clears the editor.

---

## 4. Language & Syntax Reference

### Human Camera Gliding & Piping Pipeline (`|`)

Instead of snapping your crosshairs instantly, Scriptworks features a humanized camera interpolation engine with:
* **Quintic S-Curve Easing**: Natural muscle acceleration and deceleration.
* **Flick Overshoot**: Simulates a human briefly overshooting by $2\sim 4\%$ on fast rotations, then gently correcting.
* **Micro-Jitter & Tremor**: Dynamic Gaussian tremor that settles as the crosshair locks in.
* **Gaussian Inaccuracy**: Offsets the final aim with realistic human variance.

You can pipe human gliding and inaccuracy into any aiming command:

```text
# Smoothly glide over 350ms with 1.2 degrees of natural human inconsistency:
aim_block "minecraft:diamond_ore" 4.5 | glide 350 | inaccuracy 1.2

# Lock onto nearest monster, apply human noise, and attack click:
aim_entity "hostile" 4.5 | glide 220 | inaccuracy 1.0 | attack

# Pipe randomized delays:
delay 600 | gaussian 80
```

| Pipe Modifier | Description | Example |
| :--- | :--- | :--- |
| `\| glide <ms>` | Glides crosshair over `<ms>` milliseconds using human easing. | `\| glide 300` |
| `\| inaccuracy <deg>` | Introduces natural human angle variance (in degrees). | `\| inaccuracy 1.5` |
| `\| attack` | Automatically swings / clicks attack upon aiming. | `\| attack` |
| `\| gaussian <std>` | Adds Gaussian variance to delays. | `delay 500 \| gaussian 100` |
| `\| for <ms>` | Holds a key for the specified duration. | `hold attack \| for 800` |

---

### Functions & Variables (Lua / Java-like Syntax)

Scriptworks supports real subroutines and variable expressions:

```text
var ores_mined = 0

function mine_target() {
    aim_block "minecraft:diamond_ore" 4.5 | glide 350 | inaccuracy 1.2
    delay 80
    hold attack for 750
    ores_mined = ores_mined + 1
    log "Total ores mined: " + ores_mined
}

loop {
    mine_target()
}
```

* **Function Definitions**: `function <name>() { ... }` or `fn <name>() { ... }`.
* **Variables**: `var <name> = <value>` or `let <name> = <value>` (supports `+`, `-`, `*` arithmetic and string concatenation).

---

### Chat & Command Macros

| Instruction | Description | Example |
| :--- | :--- | :--- |
| `chat "<message>"` / `say "<message>"` | Sends a chat message or server command (auto-detects `/` commands). | `chat "/warp garden"` |
| `drop` | Drops currently held item. | `drop` |
| `jump` | Presses the jump key (120ms release). | `jump` |
| `sneak` / `unsneak` | Engages / releases sneaking. | `sneak` |
| `sprint` / `unsprint` | Engages / releases sprinting. | `sprint` |

---

### Event Hooks & Block Triggers

#### 1. Block Navigation Trigger
Executes whenever the player steps on top of the given block:
```text
when standing_on "minecraft:sandstone" {
    hold forward
    hold attack
}
```

#### 2. Lifecycle Hooks
```text
on_start {
    log "Starting routine!"
    hold attack
}

on_stop {
    release all
    log "Automation halted."
}
```

#### 3. Safety Hooks
```text
when stuck {
    release all
    log "Stuck detected against obstacle!"
    stop
}

when falling {
    release all
    log "Emergency Stop: Air/Void detected under feet!"
    stop
}
```

---

### Movement & Key Simulation

| Instruction | Description | Example |
| :--- | :--- | :--- |
| `hold <key>` | Simulates pressing and holding a key. | `hold forward`, `hold attack` |
| `release <key>` | Releases a specific simulated key. | `release left`, `release attack` |
| `release all` | Instantly releases all held movement and action keys. | `release all` |
| `click <key>` | Simulates a single key click (auto-released after 100ms). | `click attack`, `click use` |
| `hold <key> for <ms>` | Holds a key for the specified duration in milliseconds. | `hold jump for 300` |

**Supported Keys**: `forward` (`w`), `back` (`s`), `left` (`a`), `right` (`d`), `attack` (`click`), `use` (`rightclick`), `jump` (`space`), `sneak` (`shift`), `sprint` (`ctrl`).

---

### Hotbar & Camera Controls

| Instruction | Description | Example |
| :--- | :--- | :--- |
| `slot <1-9>` | Selects hotbar slot 1 through 9. | `slot 1` |
| `look <yaw> <pitch>` | Sets both horizontal and vertical look angles. | `look 90.0 0.0` |
| `yaw <angle>` | Sets player yaw (rotation around Y-axis). | `yaw -90.0` |
| `pitch <angle>` | Sets player pitch (vertical look angle). | `pitch 25.0` |

---

### Timing & Gaussian Delays

| Instruction | Description |
| :--- | :--- |
| `delay <ms>` | Pauses script execution for the specified milliseconds. |
| `delay gaussian <mean> <std>` | Pauses for a realistic, human-like duration sampled from a normal distribution ($mean \pm std$). Ideal for lane-end turns! |

---

### Conditionals (`if { } else { }`)

```text
if <variable> <operator> <value> {
    # executed if condition is true
} else {
    # executed if condition is false
}
```

**Supported Variables**:
* `health`: Player's current health value.
* `looking_at`: Checks if player crosshair points at `"<block_id>"`.
* `speed`: Current configured farm speed.
* `random`: Uniform random number between `0.0` and `1.0`.
* `yaw` / `pitch`: Player look angles.
* `moving`: Boolean (`true` / `false`) indicating if movement keys are active.

---

### Loops & Flow Control

```text
loop [count] {
    # instructions inside loop
}
```
* If `[count]` is omitted, loops continuously until `stop` or user halts.

---

## 5. Built-in Scripts

### Mithril & Titanium Miner (`Mithril_Miner.sw`)
Optimized for the Dwarven Mines vein structure:
* Automatically prioritizes **Titanium** (`polished_diorite`, `diorite`) > **Pure Mithril** (`prismarine_bricks`) > **Mithril** (`prismarine`, `dark_prismarine`) > **Base** (`cyan_terracotta`, `gray_wool`).
* Smoothly glides crosshair across blocks with natural human inconsistency.
* Automatically holds attack while locked onto any vein block, and re-locks to the next block as soon as each one breaks!

```text
# 🌸 Scriptworks - Hypixel Dwarven Mines Mithril Autominer 🌿
# Mines Prismarine, Dark Prismarine, Terracotta, Wool & Titanium (Diorite)

var mithril_mined = 0

function lock_next_ore() {
    # Prioritizes Titanium -> Pure Mithril -> Mithril -> Base with human camera gliding
    aim_block "polished_diorite,diorite,prismarine_bricks,prismarine,dark_prismarine,cyan_terracotta,gray_wool" 5.0 | glide 220 | inaccuracy 1.0
    delay 40
}

on_start {
    log "Mithril Vein Miner started! ⛏"
    slot 1
}

loop {
    if (looking_at "polished_diorite,diorite,prismarine_bricks,prismarine,dark_prismarine,cyan_terracotta,gray_wool") {
        hold attack
        delay 100 | gaussian 20
    } else {
        release attack
        mithril_mined = mithril_mined + 1
        lock_next_ore()
        delay 60
    }
}

on_stop {
    release all
    log "Mithril Miner stopped. ✿"
}
```

### Auto Miner (`Auto_Miner.sw`)
```text
# 🌸 Scriptworks - Auto Miner 🌿
on_start {
    log "Auto Miner active! ⛏"
}

loop {
    aim_block "minecraft:diamond_ore" 4.5
    hold attack
    delay 800
    release attack
}
```

### Auto Mob Slayer (`Mob_Slayer.sw`)
```text
# 🌸 Scriptworks - Auto Mob Slayer 🌿
on_start {
    log "Mob Slayer active! ⚔"
}

loop {
    attack_nearest "hostile" 4.5
    delay 625
}
```

### AutoGarden Farming (`Garden_Farming.sw`)
```text
# 🌸 Scriptworks - Hypixel Skyblock AutoGarden Script 🌿
on_start {
    log "Garden Farming active! 🌾"
    hold attack
}

when standing_on "minecraft:sandstone" {
    hold forward
    hold attack
}

when standing_on "minecraft:red_sandstone" {
    hold left
    hold attack
}

when standing_on "minecraft:chiseled_sandstone" {
    hold right
    hold attack
}

when standing_on "minecraft:smooth_sandstone" {
    hold back
    hold attack
}

when standing_on "minecraft:emerald_block" {
    release all
    delay gaussian 650 200
    resume
}

when falling {
    release all
    stop
}

when stuck {
    release all
    stop
}

on_stop {
    release all
    log "Garden Farming stopped. ✿"
}
```

---

## 6. On-Screen HUD & World ESP (Gizmos)

### Movable HUD Overlay
* Shows current script name, status (`● RUNNING 🍃` / `○ IDLE ✿`), farm speed, and live uptime clock.
* Fully movable: In `/sw` -> `⚙ Opts` -> Click **`✥ Reposition HUD On-Screen`** and click anywhere on the screen to place it.

### Automatic World Block Markers
* Any block with a registered `when standing_on` block rule is automatically outlined in mint green (`#A6F3A6`) using vanilla 26.2 Gizmo rendering.
* Displays a billboard label over the block: `🌸 <block_name> 🌿`.

---

## 7. Compilation & Installation

```bash
# Compile using Java 25 / GraalVM
./gradlew clean build
```

The compiled mod JAR is placed in:
```
build/libs/scriptworks-2.0.0.jar
```
Drop this JAR into your `.minecraft/mods` folder along with Fabric Loader 0.19.3+ and Fabric API for Minecraft 26.2.
