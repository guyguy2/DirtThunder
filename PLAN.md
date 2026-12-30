# Dirt Thunder - Implementation Plan Index

**Dirt Thunder** is a 16-bit floodlit stadium off-road arcade racing game for Android built with **libGDX 1.14.2 (Kotlin)** - a 100% original spiritual successor to the 1989 arcade classic *Super Off Road*.

This directory currently holds **planning documents only**. Implementation is scheduled for the next session.

## Planning Documents

| File | Purpose |
|---|---|
| [docs/GAME_BRIEF.md](docs/GAME_BRIEF.md) | One-page game design brief, locked design choices, `Keep` / `Avoid` guardrails, and build order |
| [docs/RESEARCH.md](docs/RESEARCH.md) | 1989 *Super Off Road* research (arcade + NES/SNES/Genesis ports) and original-IP mapping |
| [docs/DESIGN_AND_CONTENT.md](docs/DESIGN_AND_CONTENT.md) | Physics model, `Tuning.kt` blueprint, hazards, 5-stat Speed Shop economy, all 8 stadium tracks, AI rivals, controls, and UI/HUD spec |
| [docs/ART_AND_AUDIO_PLAN.md](docs/ART_AND_AUDIO_PLAN.md) | 16-bit SNES/Neo-Geo sprite & backdrop pipeline (`#FF00FF` alpha-cut + QA) and 16-bit hybrid rock/FM PCM `.wav` audio synthesis plan |
| [docs/IMPLEMENTATION_PLAN.md](docs/IMPLEMENTATION_PLAN.md) | Step-by-step build phases, package architecture, deterministic JVM test plan, R8/16 KB/Pixel_10 verification gates, and next-session starter prompt |

## Locked Design Summary

- **Title & Package:** `Dirt Thunder` (`com.happypuppy.dirtthunder`) in `games/dirt-thunder/`
- **Stack & Orientation:** Android-first `:app` module, libGDX 1.14.2 (Kotlin), `minSdk = 26`, `compileSdk = 36`, `targetSdk = 36`, landscape `960x540` virtual viewport
- **Visual Style:** 16-bit Floodlit Night Stadium Arcade (`#0B1020` dark stadium surround + warm floodlit red-clay dirt tracks, bright high-contrast trucks, tire dust/mud/nitro FX)
- **Controls:** Auto-accelerate + Left/Right relative steering + right-thumb Nitro and Brake/Drift tap (with in-game Settings toggle for Virtual Steering Wheel)
- **v1 Scope:** 8 original stadium tracks (reversed in Loop 2 for 16 heats), 4 trucks, 4 laps per heat, 5-stat Speed Shop (`Top Speed`, `Accel`, `Tires`, `Shocks`, `Nitro`), plus Quick Race
- **Audio:** 16-bit SNES/Genesis hybrid rock music loops + synthesized 16-bit SFX (all local peak-normalized 16-bit mono PCM `.wav`, zero licensing risk)
