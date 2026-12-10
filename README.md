# Hypixel SkyBlock Modding Suite — Minecraft 26.2

[![Minecraft](https://img.shields.io/badge/Minecraft-26.2-10b981?style=for-the-badge)](https://fabricmc.net/)
[![Fabric Loader](https://img.shields.io/badge/Fabric-0.19.3-3b82f6?style=for-the-badge)](https://fabricmc.net/)
[![Java](https://img.shields.io/badge/Java-25%20(GraalVM)-f97316?style=for-the-badge)](#building-from-source)
[![Kotlin](https://img.shields.io/badge/Kotlin-2.4.21-8b5cf6?style=for-the-badge)](#building-from-source)
[![Rust](https://img.shields.io/badge/Rust-2021%20TUI-dea584?style=for-the-badge)](#necronetmonitor)
[![Renderer](https://img.shields.io/badge/Renderer-Vulkan%20%2B%20OpenGL-06b6d4?style=for-the-badge)](#architecture-highlights)

A full-stack **Minecraft 26.2 (Fabric)** client engineering suite built for **Hypixel SkyBlock** on **Java 25**, **Kotlin 2.4**, and **Rust**. Every rendering module targets Minecraft 26.2's native Blaze3D `Gizmos` and `GuiGraphicsExtractor` pipelines with **zero raw `org.lwjgl.opengl` calls**, ensuring seamless **Vulkan and OpenGL** compatibility alongside a modular `necroclient-addon` Service Provider Interface (SPI).

---

## System Architecture

```mermaid
flowchart TB
    subgraph Core["NecroClient Core (v1.1.0)"]
        SPI["necroclient-addon SPI\n(NecroAddonRegistry)"]
        GUI["NecroClickGuiScreen & HudEditScreen"]
        RENDER["Blaze3D Gizmos & GuiGraphicsExtractor\n(Vulkan + OpenGL Native)"]
    end

    subgraph Addons["Standalone & Coupled Fabric Mods"]
        IM["IllegalMap (v1.0.0)\nCore-Hash Room Scanner"]
        AE["AutoUtils (v1.1.0)\nJava + Kotlin Fishing & Solvers"]
        CT["ChatTriggers26 (v1.0.0)\nSandboxed JS Runtime"]
        NT["NecroTurbo (v1.0.0)\nMixin Render Culling"]
        NM["NecroNetMonitor (v1.0.0)\nNetty Packet Telemetry"]
    end

    subgraph Automation["Scriptworks Engine (v2.0.0)"]
        LUA["Lua 5.2 Coroutine Runtime"]
        CAM["HumanCamera & KeyController\n(Zero-Packet Input)"]
        ASTAR["3D Voxel A* Pathfinder"]
    end

    subgraph External["Out-of-Process Tooling"]
        RUST["necronet-tui (Rust)\nUDP/TCP Telemetry Dashboard"]
    end

    IM & AE & CT & NT & NM -->|"necroclient-addon"| SPI
    SPI --> GUI
    GUI --> RENDER
    NM -->|"Localhost UDP/TCP"| RUST
    LUA --> CAM
    LUA --> ASTAR
```

---

## Modules

| Mod | Version | Stack | Core Responsibility | Docs |
| :--- | :--- | :--- | :--- | :--- |
| **NecroClient** | `1.1.0` | Java 25, Mixins, OBJ Meshes | Hacker-style UI overhaul, ESP, Shortbow trajectory fan, HUD editor & `NecroAddon` SPI | [NecroClient/README.md](NecroClient/README.md) |
| **Scriptworks** | `2.0.0` | Java 25, Lua 5.2, Catppuccin UI | In-game `.sw` script executor, biomechanical camera physics, 3D A* pathfinding & SkyBlock helpers | [Scriptworks/README.md](Scriptworks/README.md) |
| **IllegalMap** | `1.0.0` | Java 25, Chunk Grid Scanner | Standalone Dungeons minimap with exact vertical column core-hash room matching | [IllegalMap/README.md](IllegalMap/README.md) |
| **ChatTriggers26** | `1.0.0` | Java 25, Sandboxed JS | Clean-room, anti-RAT sandboxed ChatTriggers 2.x/3.x compatibility layer for MC 26.2 | [ChatTriggers26/README.md](ChatTriggers26/README.md) |
| **NecroNetMonitor** | `1.0.0` | Kotlin 2.4, Mixins, **Rust** | Read-only Netty S2C/C2S packet telemetry, TPS/MSPT jitter, sparklines & Rust TUI viewer | [NecroNetMonitor/README.md](NecroNetMonitor/README.md) |
| **AutoUtils** | `1.1.0` | Java 25 + Kotlin 2.4 | Chronomatron, Ultrasequencer & Harp (`AutoMelody`) solvers + Kotlin AutoFishing state machine (Slug mode, Sea Creature alerts) | [AutoUtils/README.md](AutoUtils/README.md) |
| **NecroTurbo** | `1.0.0` | Java 25, 8 Render Mixins | Entity/BlockEntity/Particle/Cloud/Weather culling and frame-pacing optimizations | [NecroTurbo/README.md](NecroTurbo/README.md) |

---

## Architecture Highlights

### 1. Native Vulkan + OpenGL Rendering (`NecroClient` & Addons)
- Built strictly against Minecraft 26.2's `Gizmos` and `GuiGraphicsExtractor` APIs rather than legacy `GL11`/`BufferBuilder` calls.
- Supports **3D OBJ mesh loading** (`ObjMeshLoader.java` for wings, grasping sky hands, and crystal gems), **Shortbow multi-line trajectory fans** (3-line Terminator/Runaan's, 5-line Hurricane, Juju AoE rings), **interpolated hitboxes**, and **molten slash trails** (`HotCut`, `EmeraldCut`, `VoidCut`).

### 2. Extensible `NecroAddon` SPI (`necroclient-addon`)
- `NecroClient` exposes `NecroAddon` and `NecroAddonRegistry` via Fabric's custom entrypoint mechanism.
- Sibling mods (`IllegalMap`, `AutoUtils`, `ChatTriggers26`, `NecroNetMonitor`, `NecroTurbo`) run **100% standalone** when installed solo, and automatically register their settings, toggles, and draggable HUD panels into `NecroClickGuiScreen` and `HudEditScreen` when `NecroClient` is present.

### 3. Biomechanical Camera Physics & 3D Voxel Pathfinding (`Scriptworks`)
- **Zero-Packet Input Emulation (`KeyController.java`)**: Drives native Minecraft `KeyMapping` states rather than fabricating movement packets.
- **Biomechanical Aiming (`HumanCamera.java`)**: Implements quintic S-curve easing, velocity-scaled flick overshoot (`2–4%` correction), micro-tremor jitter, and Gaussian angular variance.
- **3D Voxel A\* (`AStarPathfinder.java`)**: Navigates complex SkyBlock terrain with jump/fall cost heuristics, feeding directly into `DwarvenHelper` and `PestHelper`.

### 4. Exact Core-Hash Dungeon Scanning (`IllegalMap`)
- Computes vertical column core hashes across loaded 6×6 dungeon room grids and matches them deterministically against `rooms.json` (`1x1`, `1x2`, `1x3`, `1x4`, `2x2`, `L-shape`), resolving Normal, Wither, and Blood doors before rooms are entered.

### 5. Out-of-Process Netty Telemetry in Rust (`NecroNetMonitor`)
- Passively hooks `Connection`, `PacketDecoder`, and `PacketEncoder` via Mixins to measure real-time S2C/C2S throughput, payload sizes, and MSPT/TPS jitter without modifying packet flow.
- Streams telemetry frames over localhost UDP/TCP to `necronet-tui`, a compiled **Rust (`opt-level = 3`, LTO)** terminal dashboard.

### 6. Sandboxed JS Runtime (`ChatTriggers26`)
- Re-implements ChatTriggers' trigger/criteria/API surface (`ChatLib`, `Renderer`, `CtTrigger`, `CtModuleImporter`) inside a strict anti-RAT sandbox with zero telemetry and full MC 26.2 rendering compatibility.

---

## Prebuilt Releases & Assets

Ready-to-drop Fabric 26.2 JARs and assets are included in this repository:

- **`releases/`**
  - `necroclient-1.1.0.jar`
  - `scriptworks-2.0.0.jar`
  - `illegalmap-1.0.0.jar`
  - `chattriggers26-1.0.0.jar`
  - `necronetmonitor-1.0.0.jar`
  - `autoutils-1.1.0.jar`
  - `necroturbo-1.0.0.jar`
- **`resourcepacks/`**
  - `NecroEmerald_Pack.zip` — Custom dark-obsidian & neon-emerald HUD/crosshair resource pack.
- **`shaderpacks/`**
  - `NecroEmerald/` (`NecroEmerald_Shader.zip`) — Custom Iris/Vulkan-compatible emerald atmosphere shader pack.

---

## Building from Source

### Prerequisites
- **Java 25** (Oracle GraalVM 25 or OpenJDK 25)
- **Fabric Loader >= 0.19.3** & **Fabric API `0.161.0+26.2`**
- **Rust / Cargo** (optional, for `NecroNetMonitor/rust-viewer`)

### Build Any Mod
```bash
cd NecroClient   # or any mod directory
./gradlew build -x test
```
Compiled artifacts are written to `<Mod>/build/libs/`.

### Build the Rust Telemetry TUI (`necronet-tui`)
```bash
cd NecroNetMonitor/rust-viewer
cargo build --release
./target/release/necronet-tui
```

---

## Disclaimer & License

> Some modules (ESP, dungeon mappers, solvers, and automation helpers) are intended for educational, architectural, and single-player/private-server experimentation and may violate third-party multiplayer server rules. Use responsibly.

All original code in this suite is licensed under the **MIT License** (see individual module `LICENSE` and `THIRD_PARTY_LICENSES.md` files).
