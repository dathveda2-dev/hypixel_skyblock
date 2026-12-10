# AutoExperiments

[![Minecraft](https://img.shields.io/badge/Minecraft-26.2-brightgreen.svg)](#)
[![Fabric](https://img.shields.io/badge/Loader-Fabric%200.19.3-blue.svg)](#)
[![Java](https://img.shields.io/badge/Java-25-orange.svg)](#)
[![Kotlin](https://img.shields.io/badge/Kotlin-2.4.21-purple.svg)](#)

A hybrid **Java + Kotlin** Fabric client mod for **Minecraft 26.2** providing automated Hypixel SkyBlock Enchanting Table Experimentation solvers and a full-featured AutoFishing engine, with automatic registration into `NecroClient` via the `necroclient-addon` SPI.

## Architecture & Modules

- **Experimentation Solver (`ExperimentSolver.java`)**
  - Solves **Chronomatron** and **Ultrasequencer** container GUIs by tracking slot state transitions and sequence indices.
  - Supports standalone mode as well as live toggle/status integration inside NecroClient's ClickGUI.
- **Kotlin AutoFishing Suite (`fishing/`)**
  - `AutoFishingEngine.kt` — State-machine fishing loop with Hypixel bobber/bite detection, **Slug mode** delay handling, anti-AFK micro-movements, and Sea Creature alert hooks.
  - `AutoFishingConfig.kt` — Persisted configuration for timings, detection thresholds, and alert behavior.
  - `AutoFishingHud.kt` — Live on-screen HUD overlay displaying current fishing state, catch/timer metrics, and active mode.
  - `NecroAutoFishingFeature.kt` — Exposes AutoFishing controls directly inside NecroClient when installed alongside it.
- **NecroClient Integration (`NecroAutoExperimentsAddon.java`)**
  - Implements `NecroAddon` via Fabric's `necroclient-addon` entrypoint; runs cleanly standalone if NecroClient is absent.

## Requirements

- **Java 25** (GraalVM 25 or OpenJDK 25)
- **Minecraft 26.2** + **Fabric Loader >= 0.19.3** + **Fabric API** + **Fabric Language Kotlin >= 1.14.2**

## Building from Source

```bash
./gradlew build -x test
```

Output JAR: `build/libs/autoexperiments-1.1.0.jar`

## License

[MIT License](../NecroClient/LICENSE)
