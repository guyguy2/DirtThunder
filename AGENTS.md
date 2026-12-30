# Dirt Thunder - AGENTS.md

Repo-specific contract for **Dirt Thunder** (`com.happypuppy.dirtthunder`). Workspace rules in [../AGENTS.md](../AGENTS.md) and [../../AGENTS.md](../../AGENTS.md) also apply.

## Project
- **Package ID:** `com.happypuppy.dirtthunder` (intended `cicd/apps.json` alias: `dirtthunder`)
- **Stack:** libGDX `1.14.2` (Kotlin), Android-first `:app` module (JVM 17, `minSdk = 26`, `compileSdk = 36`, `targetSdk = 36`)
- **Viewport & Orientation:** `sensorLandscape`, `ExtendViewport(960f, 540f)` Y-up, zero `INTERNET` or ad permissions
- **Art Direction:** 16-bit Stadium Arcade alternating bright sunlit daytime heats (no truck headlights or floodlight glare) and floodlit night-stadium heats (`#0B1020` dark surround, warm floodlit red-clay dirt tracks, crisp SNES/Neo-Geo sprites, high-contrast trucks)
- **Design Contract:** Read [docs/GAME_BRIEF.md](docs/GAME_BRIEF.md) before modifying gameplay, balance, art, or UI; respect `Keep` pins (tied to `sim/Tuning.kt`) and `Avoid` guardrails.

## Commands
Run Gradle with Android Studio's bundled JBR:
```bash
JAVA_HOME="/Applications/Android Studio.app/Contents/jbr/Contents/Home" \
  ./gradlew :app:testDebugUnitTest :app:assembleRelease :app:bundleRelease
```
- Lint check: `./gradlew :app:lintDebug`
- Emulator verification: target `Pixel_10` explicitly with `-s emulator-5564` (or auto-picked free even port via `/Users/guy/dev/android/cicd/scripts/local-emulator-test.sh`). Never run bare `adb` or install test builds on physical phones.

## Architecture & Standards
- `app/src/main/java/com/happypuppy/dirtthunder/sim/` MUST have zero `com.badlogic.gdx.*` or `android.*` imports so `./gradlew :app:testDebugUnitTest` runs deterministically on the JVM in under 1 second.
- Centralize all gameplay tuning constants in `sim/Tuning.kt`.
- Keep `render()` allocation-free, re-enable `GL_BLEND` after `SpriteBatch.end()` before blended `ShapeRenderer` draws, and dispose all GPU/audio assets in `dispose()`.
- Follow [../common_ui/STANDARDS.md](../common_ui/STANDARDS.md) for 3-tier icon-first buttons (`>= 48` touch targets, `>= 8` gap), tabular HUD figures, reduced motion, auto-pause on background, and overlay input isolation.
- Keep minimal JNI-only `app/proguard-rules.pro` and API 35+ edge-to-edge theming in `app/src/main/res/values-v35/styles.xml`.

## Testing & Verification
- `./gradlew :app:testDebugUnitTest` runs `sim/` physics, track, Speed Shop, 16-heat AI completion soak, `UiIconControlsTest`, and `R8AndEdgeToEdgeGuardTest`.
- Release builds stay unsigned when no keystore is configured (never fall back to debug signing).
- Confirm `BUNDLE-METADATA/com.android.tools/r8.json` reports `noOptimizationPercentage < 15%` and `noShrinkingPercentage < 15%`, and verify 16 KB ELF alignment (`align 2**14` or `2**16`) on all `lib/arm64-v8a/*.so`.
