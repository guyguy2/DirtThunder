# Dirt Thunder

A 16-bit floodlit night-stadium off-road arcade racing game for Android built with **libGDX 1.14.2 (Kotlin)**.

Drift a chunky 4x4 stadium truck across single-screen floodlit dirt arenas, grab mid-race cash and nitro canisters over mud bogs and big-air jumps, and invest podium winnings into 5-stat Speed Shop upgrades across a 16-heat championship (8 original tracks forward + 8 tracks reversed) or Quick Race.

## Features
- **Single-Screen Floodlit Stadium Racing:** 8 original circuits (*Clay Bowl*, *Switchback Pit*, *Split Gulch*, *Mud Basin*, *Double Cross*, *Mound Run*, *Canyon Bend*, *Thunder Dome*) plus Reverse Loop 2 (16 heats total).
- **60 Hz Arcade Dirt Physics:** Lateral drift, parabolic ramp jumps, shock-damped landings, washboard moguls, mud bogs, water traps, glancing wall & bumper collisions, and explosive Nitro bursts.
- **3 AI Rival Archetypes:** Steel Ace, Cobalt Brawler, and Amber Drifter with distinct lines and fair bounded pacing.
- **5-Stat Speed Shop:** Upgrade `Top Speed`, `Accel`, `Tires`, `Shocks`, and stock `Nitro` between heats with automatic championship save.
- **Mobile-First Controls:** Auto-accelerate + Left/Right relative steering + Nitro & Brake/Drift buttons, with an in-game Settings toggle for Virtual Steering Wheel.
- **100% Offline & Ad-Free:** Zero network permissions, zero ads, zero tracking.

## Build & Test

```bash
JAVA_HOME="/Applications/Android Studio.app/Contents/jbr/Contents/Home" \
  ./gradlew :app:testDebugUnitTest :app:assembleDebug
```

Release bundle & APK (unsigned unless keystore env/properties are configured):

```bash
JAVA_HOME="/Applications/Android Studio.app/Contents/jbr/Contents/Home" \
  ./gradlew :app:bundleRelease :app:assembleRelease
```

## License

Licensed under the [MIT](LICENSE) License.
