# NecroTurbo

[![Minecraft](https://img.shields.io/badge/Minecraft-26.2-brightgreen.svg)](#)
[![Fabric](https://img.shields.io/badge/Loader-Fabric%200.19.3-blue.svg)](#)
[![Java](https://img.shields.io/badge/Java-25-orange.svg)](#)

A lightweight, **client-side rendering and frame-pacing optimization mod** for **Minecraft 26.2** (Java 25), engineered for maximum FPS stability in dense Hypixel SkyBlock lobbies and dungeons—with full **Vulkan + OpenGL** compatibility and optional `NecroClient` ClickGUI integration.

## Architecture & Mixins

- **Render Dispatch & Culling (`mixin/`)**
  - `EntityRenderDispatcherMixin.java` & `EntityRendererMixin.java` — Fast-path entity render culling and distance/visibility short-circuiting.
  - `BlockEntityRenderDispatcherMixin.java` — Reduces overhead from dense block entities (chests, skulls, beacons, banners) in crowded hubs and islands.
  - `ParticleEngineMixin.java` — Throttles and caps excessive particle emission/ticking during ability spam.
  - `CloudRendererMixin.java` & `WeatherEffectRendererMixin.java` — Eliminates redundant sky/cloud and weather pass work.
- **Frame Pacing & Pipeline (`mixin/`)**
  - `GameRendererMixin.java` & `FramerateLimitTrackerMixin.java` — Streamlines per-frame render setup and frame-time tracking.
- **Configuration & Addon Bridge**
  - `TurboConfig.java` persists optimization toggles.
  - `NecroTurboAddon.java` exposes live toggles inside `NecroClient` when present, or runs standalone via `NecroTurboMod.java`.

## Requirements

- **Java 25** (GraalVM 25 or OpenJDK 25)
- **Minecraft 26.2** + **Fabric Loader >= 0.19.3** + **Fabric API**

## Building from Source

```bash
./gradlew build -x test
```

Output JAR: `build/libs/necroturbo-1.0.0.jar`

## License

[MIT License](../NecroClient/LICENSE)
