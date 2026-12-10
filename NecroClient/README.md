# NecroClient

A deep-black & neon-green client-side Fabric mod for **Minecraft 26.2** (Java 25), built natively on Minecraft 26.2's Blaze3D `Gizmos` and `GuiGraphicsExtractor` APIs for **100% Native Vulkan and OpenGL compatibility** (zero raw `org.lwjgl.opengl` calls).

> **Disclaimer:** Some optional modules (such as ESP, dungeon solvers, and automation helpers) may violate third-party server rules (including Hypixel). Use at your own risk on multiplayer servers.

## Features

### World & ESP
- **EntityESP**: Smoothly interpolated Player & SkyBlock ESP with native through-wall glow outlines, Hypixel NPC filtering (`IgnoreNPCs`), 3D distance labels, and granular toggles for Players, Invisibles, Dungeon Bats, Starred Mobs, Slayer Bosses, and SkyBlock Specials (Golden Goblins, Pests, Powder Ghasts, Wither/Blood Keys).
- **BlockESP**: Customizable Block ESP with SkyBlock presets (`Titanium`, `Mithril`, `Gemstones`, `SecretChests`, `SecretSkulls`, `SecretLevers`, `GlowingShrooms`) plus a persisted custom block list.
- **ShortbowPath**: Instant max-charge shortbow trajectory preview with automatic **3-line fan** for Terminator/Runaan's (and 5-line for Hurricane), Salvation beam preview, Juju/Terminator AoE splash rings, live arrow flight trails, and direct entity hit highlighting.
- **EntityHitboxes**: Smoothly interpolated hitboxes that turn red only when aimed at within melee reach or crossed by a shortbow trajectory line.
- **Waypoints**: Custom 3D neon beacon pillars with pulsing ground rings and floating distance tags.
- **HoloSkyArms, DropBeams, MobHealthBars, TargetOutline, Fullbright, ClearSight**.

### Visuals & Sounds
- **HotCutTrails**: Multi-layered molten sword/ability slashes that change angle on every swing and subtly vary in size (`HotCut`, `EmeraldCut`, `VoidCut`), automatically disabled while holding a bow.
- **CustomExplosions & ExplosionAudio (`SOUNDS` tab)**: 3D plasma nova / necro pulse / void implosion animations replacing vanilla explosion smoke, paired with synthesized **crystal klimpering** explosion sounds, adjustable loudness, pitch, and independent visual/audio distance controls.
- **HitSparks, HitSounds, SoundMixer** (live Master Volume + SkyBlock Enderman/Wither/Portal/Thunder mutes), **SkeletonWings, ClientCosmetics, CleanCamera, Viewmodel, CustomCrosshair**.

### HUD, UI & Extensible Addon API
- **MajorEnemyHUD**: Top-center boss/major-enemy tracker locked onto the biggest Slayer, Dungeon/Crimson Boss, Miniboss, or combat target you're fighting, with real SkyBlock HP parsing (`k` / `M` / `B`).
- **TargetHUD**: Combat target card with animated HP bar, distance, and real SkyBlock HP formatting.
- **HudEditScreen**: Interactive drag-and-drop HUD layout editor supporting both built-in HUD elements and external addon panels.
- **NecroClickGuiScreen**: Draggable 6-tab ClickGUI (`WORLD`, `VISUALS`, `SOUNDS`, `HUD`, `THEME`, `CLIENT`) replacing the ESC menu (also accessible via `Right Shift` or `/necro`).
- **NecroAddon SPI (`api/NecroAddon.java`, `api/NecroAddonRegistry.java`)**: Extensible `necroclient-addon` Fabric entrypoint allowing sibling mods (`IllegalMap`, `AutoExperiments`, `ChatTriggers26`, `NecroNetMonitor`, `NecroTurbo`) to register modules, settings, and HUD panels directly into NecroClient.
- **NecroHotbar, NecroBossBar, Tooltips, Keystrokes, ModuleList, EffectDistance**.

## Commands

| Command | Description |
| --- | --- |
| `/necro` | Open the ClickGUI |
| `/necro esp addtarget` | Add the block you are looking at to Custom BlockESP |
| `/necro esp removetarget` | Remove the block you are looking at from Custom BlockESP |
| `/necro esp add <block_id>` | Add a block ID (e.g. `minecraft:polished_diorite`) to BlockESP |
| `/necro esp remove <block_id>` | Remove a block ID from BlockESP |
| `/necro esp list` / `clear` | List or clear your custom BlockESP list |
| `/necro esp only <preset>` | Isolate a single target (`titanium`, `mithril`, `gemstones`, `bats`, `players`, `chests`, `skulls`, `slayers`, `starred`, `specials`) |
| `/necro wp add <name>` | Add a 3D waypoint at your current position |
| `/necro wp remove <name>` | Remove a waypoint |
| `/necro wp list` / `clear` | List or clear all waypoints |

## Building from Source

### Requirements
- **Java 25** (Oracle GraalVM 25 or OpenJDK 25)
- **Minecraft 26.2** + **Fabric Loader >= 0.19.3** + **Fabric API**

### Compile
```bash
./gradlew build -x test
```
Or with a specific JDK 25 installation:
```bash
JAVA_HOME=/path/to/graalvm-25 ./gradlew build -x test
```
The compiled mod JAR will be output to `build/libs/necroclient-1.1.0.jar`.

## License
Licensed under the [MIT License](LICENSE).
