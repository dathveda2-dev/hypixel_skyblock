# NecroNetMonitor

[![Minecraft](https://img.shields.io/badge/Minecraft-26.2-brightgreen.svg)](#)
[![Fabric](https://img.shields.io/badge/Loader-Fabric%200.19.3-blue.svg)](#)
[![Kotlin](https://img.shields.io/badge/Kotlin-2.4.21-purple.svg)](#)
[![Rust](https://img.shields.io/badge/Rust-2021%20TUI-dea584.svg)](#)

A **read-only client/server network telemetry & protocol inspector** for **Minecraft 26.2** (Kotlin + Mixins) paired with a zero-dependency **Rust CLI/TUI viewer (`necronet-tui`)** over localhost UDP/TCP.

## Architecture & Modules

### Fabric Mod (`src/main/`)
- **Packet Pipeline Mixins (`mixin/`)**
  - `ConnectionMixin.java`, `PacketDecoderMixin.java`, `PacketEncoderMixin.java` — Passively instruments inbound (`S2C`) and outbound (`C2S`) packet counts, byte payload sizes, and codec timings without mutating or injecting packets.
- **Telemetry Collector (`NetTelemetryCollector.kt`)**
  - Aggregates rolling per-second S2C/C2S packet rates, bandwidth throughput, server TPS/MSPT jitter estimates, and RTT ping samples.
- **In-Game HUD (`NetMonitorHud.kt`)**
  - Renders live bandwidth sparklines, packet/sec counters, and jitter metrics cleanly on screen, with `NecroNetMonitorAddon.kt` integrating into NecroClient's ClickGUI and HUD editor.
- **Localhost Streamer (`TelemetryStreamer.kt`)**
  - Streams structured telemetry frames over localhost UDP/TCP to external tooling.

### Rust Terminal Viewer (`rust-viewer/`)
- **`necronet-tui` (`rust-viewer/src/main.rs`)**
  - High-performance Rust (`edition = 2021`, `opt-level = 3`, `lto = true`) localhost UDP/TCP telemetry listener and terminal dashboard for out-of-process packet and latency inspection.

## Building from Source

### Fabric Mod
```bash
./gradlew build -x test
```
Output JAR: `build/libs/necronetmonitor-1.0.0.jar`

### Rust TUI Viewer
```bash
cd rust-viewer
cargo build --release
./target/release/necronet-tui
```

## License

[MIT License](../NecroClient/LICENSE)
