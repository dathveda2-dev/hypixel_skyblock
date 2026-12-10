# AGENTS.md - Antigravity Guidelines for Scriptworks

See `AGY_INFO.md` for full compressed architectural specification.

## Core Rules for any AI Agent working on this repository:
1. **NO NETWORK PACKETS**: Never generate, send, intercept, or modify network packets (C2S/S2C). Automation strictly operates via client inputs (`KeyMapping.setDown(boolean)` in `KeyController`) and player camera angles (`client.player.setYRot`, `client.player.setXRot`).
2. **HUMAN REALISM**: No instantaneous or robotic crosshair snapping. Always glide with Quintic S-curve easing, hand tremors, and active mining micro-drift (`HumanCamera`). Aiming priority is angular mouse stroke distance, NOT 3D Euclidean distance.
3. **UI THEME**: Pitch black (`#000000`) is prohibited for the script editor canvas. The script block must remain luminous Baby Blue (`#90D0F6`) with `#0B1728` midnight navy text and `.setShowBackground(false)` on `MultiLineEditBox`.
4. **BUILDING**: Build with `./gradlew clean build`. Artifact is located at `build/libs/scriptworks-2.0.0.jar`.
