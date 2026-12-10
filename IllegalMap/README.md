# IllegalMap

[![Minecraft](https://img.shields.io/badge/Minecraft-26.2-brightgreen.svg)](#)
[![Fabric](https://img.shields.io/badge/Loader-Fabric%200.19.3-blue.svg)](#)
[![Java](https://img.shields.io/badge/Java-25-orange.svg)](#)

A standalone **Hypixel SkyBlock Dungeons map** for **Minecraft 26.2** (Java 25) powered by **exact room core-hash pre-scanning**, with automatic `NecroClient` HUD/addon integration when installed together.

## Architecture & Modules

- **Core-Hash Room Database (`RoomCoreDatabase.java` + `assets/illegalmap/rooms.json`)**
  - Loads precomputed SkyBlock dungeon room core hashes and metadata (room name, type, secrets, doors, puzzle/trap classification) for deterministic room identification.
- **Chunk & Grid Scanner (`IllegalMapScanner.java`)**
  - Scans loaded dungeon chunks across the 6×6 room grid, computes vertical column core hashes, and resolves room shapes (`1x1`, `1x2`, `1x3`, `1x4`, `2x2`, `L-shape`), doors (Normal, Wither, Blood), and undiscovered rooms.
- **Native Vulkan/OpenGL Renderer (`IllegalMapRenderer.java`)**
  - Renders the dungeon minimap, room colors, door markers, player/teammate indicators, and room labels using MC 26.2's `GuiGraphicsExtractor` API.
- **NecroClient Addon Bridge (`NecroIllegalMapAddon.java`)**
  - Registers into NecroClient's `HudEditScreen` and `NecroClickGuiScreen` via the `necroclient-addon` entrypoint, or runs independently via `IllegalMapMod`.

## Requirements

- **Java 25** (GraalVM 25 or OpenJDK 25)
- **Minecraft 26.2** + **Fabric Loader >= 0.19.3** + **Fabric API**

## Building from Source

```bash
./gradlew build -x test
```

Output JAR: `build/libs/illegalmap-1.0.0.jar`

## License

[MIT License](LICENSE) — see [THIRD_PARTY_LICENSES.md](THIRD_PARTY_LICENSES.md) for room data attributions.
