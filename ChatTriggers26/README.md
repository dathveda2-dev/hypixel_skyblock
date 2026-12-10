# ChatTriggers26

[![Minecraft](https://img.shields.io/badge/Minecraft-26.2-brightgreen.svg)](#)
[![Fabric](https://img.shields.io/badge/Loader-Fabric%200.19.3-blue.svg)](#)
[![Java](https://img.shields.io/badge/Java-25-orange.svg)](#)

A clean-room, **sandboxed JavaScript scripting runtime** for **Minecraft 26.2** (Java 25) providing a **ChatTriggers 2.x/3.x compatibility layer** with zero telemetry, strict anti-RAT sandboxing, and native **Vulkan + OpenGL** rendering support.

## Architecture & Modules

- **Sandboxed JS Runtime (`engine/CtRuntime.java`)**
  - Executes ChatTriggers modules in an isolated scripting context without unrestricted host filesystem, reflection, or arbitrary network access.
- **Trigger & Event Pipeline (`engine/CtTrigger.java`)**
  - Parses and dispatches ChatTriggers event triggers (chat criteria matching with token extraction, tick/render hooks, command registration).
- **Module Importer (`engine/CtModuleImporter.java`)**
  - Loads and resolves local ChatTriggers module directories and entrypoints cleanly on MC 26.2.
- **Compatibility API Bridge (`api/CtApiBridge.java`)**
  - Exposes familiar ChatTriggers APIs (`ChatLib`, `Renderer`, `Client`, `World`, `Player`, etc.) mapped onto Minecraft 26.2's `GuiGraphicsExtractor` and Blaze3D `Gizmos` pipelines for full Vulkan/OpenGL compatibility.
- **NecroClient Integration (`NecroCtAddon.java`)**
  - Hooks into NecroClient via the `necroclient-addon` entrypoint for unified module management while remaining 100% standalone.

## Requirements

- **Java 25** (GraalVM 25 or OpenJDK 25)
- **Minecraft 26.2** + **Fabric Loader >= 0.19.3** + **Fabric API**

## Building from Source

```bash
./gradlew build -x test
```

Output JAR: `build/libs/chattriggers26-1.0.0.jar`

## License

[MIT License](LICENSE)
