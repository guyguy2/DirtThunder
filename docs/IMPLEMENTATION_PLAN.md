# Dirt Thunder - Phased Implementation Plan (Next Session)

Actionable execution plan to build, test, and verify **Dirt Thunder** (`com.happypuppy.dirtthunder`) in `/Users/guy/dev/android/games/dirt-thunder/` during the next session.

---

## 1. Repository & Package Layout

Follow `games/AGENTS.md` and `android-repo-setup` conventions (`:app` single-module Android-first libGDX 1.14.2 Kotlin):

```text
games/dirt-thunder/
├── AGENTS.md                         # Repo contract (references workspace + games/AGENTS.md)
├── CLAUDE.md -> AGENTS.md            # Symlink
├── LICENSE                           # MIT License (Copyright (c) 2026 guyguy2)
├── README.md                         # Game overview, build/test cmds, [MIT](LICENSE)
├── .gitignore                        # Secret-safe (keystore.properties, *.jks, build/)
├── build.gradle.kts                  # AGP 9.5.2, GPP 4.1.2
├── settings.gradle.kts               # rootProject.name = "dirt-thunder", include(":app")
├── gradle.properties
├── docs/
│   ├── GAME_BRIEF.md                 # Already created
│   ├── RESEARCH.md                   # Already created
│   ├── DESIGN_AND_CONTENT.md         # Already created
│   ├── ART_AND_AUDIO_PLAN.md         # Already created
│   ├── IMPLEMENTATION_PLAN.md        # Already created
│   └── store-assets/                 # Screenshots & Play graphics (Phase 7)
├── scripts/
│   ├── process_sprites.py            # #FF00FF BFS alpha-cut + despill + contact sheet
│   └── generate_audio.py             # 16-bit PCM .wav rock music + SFX synthesizer
└── app/
    ├── build.gradle.kts              # libGDX 1.14.2, minSdk 26, compile/targetSdk 36, 16KB jniLibs, R8
    ├── proguard-rules.pro            # Minimal JNI-only rules per common_ui/STANDARDS.md 6.1
    └── src/
        ├── main/
        │   ├── AndroidManifest.xml   # sensorLandscape, ZERO INTERNET/ad permissions
        │   ├── assets/
        │   │   ├── sprites/          # Alpha-cut 16-bit PNGs + bg_night_stadium.png + happy_puppy_logo.png
        │   │   ├── music/            # 4 peak-normalized -6 dB 16-bit PCM .wav loops
        │   │   └── sfx/              # 16 peak-normalized -0.7 dB 16-bit PCM .wav clips
        │   ├── res/
        │   │   ├── values/           # strings.xml, colors.xml, styles.xml
        │   │   ├── values-v28/       # shortEdges cutout mode
        │   │   ├── values-v31/       # Android 12+ splash (#0B1020 + happy_puppy branding)
        │   │   ├── values-v35/       # API 35+ edge-to-edge without deprecated bar attrs
        │   │   └── drawable-xxxhdpi/ # splash_branding_happy_puppy.png + adaptive icon
        │   └── java/com/happypuppy/dirtthunder/
        │       ├── AndroidLauncher.kt          # Safe-area insets, lifecycle auto-pause, haptic bridge
        │       ├── DirtThunderGdxGame.kt       # Screen/state coordinator, viewport, disposal
        │       ├── sim/                        # PURE KOTLIN (ZERO libGDX/Android imports!)
        │       │   ├── Tuning.kt               # Centralized physics, economy, AI constants
        │       │   ├── SurfaceType.kt          # Clay, dirt, mud, water, mogul, ramp, tire, wall
        │       │   ├── TrackModel.kt           # Vector track def + baked 240x135 surface/normal grid
        │       │   ├── TrackCatalog.kt         # All 8 original stadium tracks + Reverse transform
        │       │   ├── TruckState.kt           # Per-truck physics, upgrades, lap/checkpoint state
        │       │   ├── PickupState.kt          # Cash bag & Nitro canister spawns
        │       │   ├── SpeedShop.kt            # 5-stat upgrade purchase math & validation
        │       │   ├── AiDriver.kt             # 3 rival archetypes, waypoint steer, bounded pacing
        │       │   ├── RaceEngine.kt           # Fixed-60Hz simulation, events, podium & championship
        │       │   └── GamePhase.kt            # INTRO, TITLE, QUICK_RACE_SELECT, COUNTDOWN, RACING, PAUSED, HEAT_RESULT, SPEED_SHOP, CHAMPIONSHIP_WIN, SETTINGS, ABOUT
        │       ├── input/
        │       │   └── TouchControlController.kt # Multi-touch pointerId tracking, Left/Right + Virtual Wheel + Nitro/Brake
        │       ├── render/
        │       │   ├── DirtSprites.kt          # Texture loader & dispose()
        │       │   ├── TrackTextureBaker.kt    # Bakes 960x540 16-bit floodlit dirt Pixmap per track
        │       │   ├── ParticlePool.kt         # Zero-alloc dust, mud, water, nitro flame, spark & skid pools
        │       │   ├── RaceRenderer.kt         # Strict 6-pass painter's order (GL_BLEND discipline)
        │       │   └── UiIcons.kt              # Zero-alloc ShapeRenderer Tier 1 vector glyphs
        │       ├── ui/
        │       │   ├── DirtUiControls.kt       # Pure-Kotlin 3-tier control registry (unit tested!)
        │       │   ├── HudRenderer.kt          # Tabular top HUD, touch controls, floating popups
        │       │   └── OverlayRenderer.kt      # Intro, Title, Pause, Speed Shop, Results, Settings, About
        │       ├── audio/
        │       │   └── DirtAudioController.kt  # Music crossfade, pitch-swept engine loop, SFX cooldown caps
        │       └── data/
        │           └── SaveRepository.kt       # Safe atomic Preferences persistence (championship, best laps, settings)
        └── test/java/com/happypuppy/dirtthunder/
            ├── sim/
            │   ├── TruckPhysicsTest.kt         # Drift, ramp jump/landing, shocks, tires, nitro, mud/water
            │   ├── TrackCatalogTest.kt         # All 8 tracks + reverse: closed loops, valid spawns, zero trapped cells
            │   ├── RaceEngineTest.kt           # Anti-cheat checkpoints, 4-lap finish, pickups, podium payouts
            │   ├── SpeedShopTest.kt            # Upgrade caps, insufficient cash guard, nitro stock limit, anti-softlock
            │   └── AiDriverTest.kt             # All 3 AI rivals complete 4 laps on all 8 tracks without getting stuck
            ├── ui/
            │   └── UiIconControlsTest.kt       # >= 48 touch targets, >= 8 gaps, unique IDs, no overlaps
            └── R8AndEdgeToEdgeGuardTest.kt     # Verifies minimal proguard-rules.pro + values-v35 edge-to-edge
```

---

## 2. Phased Build Schedule

Execute in strict order so the core driving feel is proven before investing in polish:

### Phase 0 - Repo Scaffold & Build Baseline
1. Initialize git repo in `/Users/guy/dev/android/games/dirt-thunder/` (keep existing `PLAN.md` and `docs/` intact).
2. Add MIT `LICENSE`, `.gitignore`, `AGENTS.md` + `CLAUDE.md -> AGENTS.md`, `README.md`, Gradle wrapper (copied from a current sibling game like `sky-talon-1945` or `root-beer-rush`), `build.gradle.kts`, and `app/build.gradle.kts` (`libGDX 1.14.2`, `minSdk 26`, `compileSdk 36`, `targetSdk 36`, 16 KB `jniLibs` extraction task for `arm64-v8a` + `x86_64`, unsigned release default, `targetSdk >= 36` Variant API check).
3. Add minimal JNI-only `app/proguard-rules.pro` and `res/values`, `values-v28`, `values-v31` (Android 12+ `#0B1020` splash + Happy Puppy branding), `values-v35` edge-to-edge styles.
4. Run `bash /Users/guy/dev/android/android-hub/scripts/sync-skills.sh --repo /Users/guy/dev/android/games/dirt-thunder`.
5. Gate: `JAVA_HOME="/Applications/Android Studio.app/Contents/jbr/Contents/Home" ./gradlew :app:testDebugUnitTest :app:assembleDebug` passes green.

### Phase 1 - Pure-Kotlin `sim/` Engine & Deterministic Unit Tests (Test-First)
1. Implement `Tuning.kt`, `SurfaceType.kt`, `TrackModel.kt` (vector spline + hazard zones -> baked `240x135` grid with surface type + wall normal + distance field), and Track 1 (*Clay Bowl*).
2. Implement `TruckState.kt`, `RaceEngine.kt` (60 Hz drift physics, jump altitude & landing shock bounce, glancing wall & truck collisions, ordered anti-cheat checkpoints, 4-lap race finish, Cash/Nitro pickups).
3. Implement `SpeedShop.kt` (5 stats, exact costs/caps) and `AiDriver.kt` (3 archetypes + bounded pacing).
4. Write `TruckPhysicsTest.kt`, `RaceEngineTest.kt`, and `SpeedShopTest.kt`; assert every rule deterministically on the JVM in `< 1s`.

### Phase 2 - All 8 Original Tracks + Reverse Loop 2 & AI Soak Tests
1. Author all 8 tracks in `TrackCatalog.kt` (*Clay Bowl*, *Switchback Pit*, *Split Gulch*, *Mud Basin*, *Double Cross*, *Mound Run*, *Canyon Bend*, *Thunder Dome*) plus deterministic Reverse transform (reverses waypoints, checkpoints, start grid, and ramp launch directions).
2. Add `TrackCatalogTest.kt` and `AiDriverTest.kt`: run a headless 4-lap headless simulation of all 4 AI-driven trucks on **every single track (all 8 forward + all 8 reverse = 16 heats)** and assert every truck completes all 4 laps within reasonable time (`< 110s`) with zero NaNs and zero stuck traps!

### Phase 3 - Playable Driving Testbed & Touch Controls
1. Implement `TouchControlController.kt` (multi-touch `pointerId` isolation, auto-accelerate default, Left/Right relative steering with smooth thumb-roll handling, Virtual Wheel Settings alternative, Nitro + Brake/Drift buttons).
2. Wire `AndroidLauncher.kt` (safe-area insets, haptic feedback bridge, `onPause` auto-pause) and `DirtThunderGdxGame.kt` + `TrackTextureBaker.kt` + `RaceRenderer.kt`.
3. Boot on `Pixel_10` (`-s emulator-5564` or `local-emulator-test.sh` free even port) and verify steering responsiveness, jump arc readability, and frame pacing before generating full art/audio.

### Phase 4 - 16-Bit Art Pipeline & Particles
1. Launch parallel `image-generator` subagents using the shared 16-bit floodlit stadium style prefix from `docs/ART_AND_AUDIO_PLAN.md` for `bg_night_stadium` + 4 trucks + pickups + tire stack + start arch + 5 Speed Shop icons.
2. Copy `happy_puppy_logo.png` from `/Users/guy/dev/android/android-hub/common/puppy_logo_no_words.png`.
3. Run `scripts/process_sprites.py` (`#FF00FF` BFS flood-fill + interior cutout + 2 px edge despill + checkerboard contact sheet) and inspect `scratch/sprite_contact_sheet.png` via `read_file`. Fix/regenerate any defects.
4. Implement `DirtSprites.kt` and `ParticlePool.kt` (zero-alloc tire skid ring buffer, clay dust, mud blobs, water spray, nitro exhaust flames, collision sparks, height-scaled airborne shadows).

### Phase 5 - 16-Bit Hybrid Rock Music & Synth SFX Pipeline
1. Write and run `scripts/generate_audio.py` to generate all 4 music loops (`-6.0 dB` peak) and 16 SFX clips (`-0.7 dB` peak) as 16-bit mono PCM `.wav` (`22050 Hz`).
2. Audit loudness with `ffmpeg -af volumedetect`.
3. Implement `DirtAudioController.kt` (engine loop pitch scaling with truck velocity, SFX cooldown throttling, music switching between Title/Race A/Race B/Shop, strict mute & `onPause()` silencing).

### Phase 6 - Option A UI, Speed Shop, Persistence & Guard Tests
1. Implement `DirtUiControls.kt` (pure-Kotlin 3-tier control registry), `UiIcons.kt` (vector glyphs), `HudRenderer.kt` (tabular HUD, position/lap/cash/nitro, safe-area inset), and `OverlayRenderer.kt`:
   - 1.1 s tap-to-skip Happy Puppy Studio Intro
   - Title Screen (live attract-mode race behind clean card: `CHAMPIONSHIP`, `QUICK RACE`, Settings/Records/About icons)
   - Quick Race track picker (8 tracks with minimap preview)
   - Pause modal (auto-triggered on Back / backgrounding, blocks touch passthrough)
   - Post-Heat Podium & Payout card (`NEXT: SPEED SHOP` / `RETRY`)
   - 5-stat **Speed Shop** modal (icons, 0-5 level bars, cost pills, Nitro stock, Next Track preview, `NEXT RACE`)
   - Championship Victory trophy screen
   - Settings modal (Sound, Music, Haptics, Reduced Motion, Steering Mode: Buttons / Wheel, Reset Save with safe-first `CANCEL`)
   - Dedicated About modal (`v1.0.0 (1)`, `"Offline - Ad-free - No data collected"`, Privacy Policy & Rate links, `"Happy Puppy Apps"` colophon)
2. Implement `SaveRepository.kt` (atomic Preferences save for Championship heat/cash/points/upgrades, Quick Race best laps, and Settings, with corrupt-read fallbacks).
3. Add `UiIconControlsTest.kt` and `R8AndEdgeToEdgeGuardTest.kt`.

### Phase 7 - Release Verification, Emulator Smoke & Hub Registration
1. Run full JVM test suite: `./gradlew :app:testDebugUnitTest`.
2. Build release AAB & APK (`./gradlew :app:bundleRelease :app:assembleRelease`) and verify:
   - `BUNDLE-METADATA/com.android.tools/r8.json`: `noOptimizationPercentage < 15%` and `noShrinkingPercentage < 15%`.
   - 16 KB ELF alignment (`align 2**14` or `2**16`) on all `lib/arm64-v8a/*.so` inside the AAB/APK.
   - Zero `INTERNET` or ad permissions in merged `AndroidManifest.xml`.
3. Install and smoke-test the minified `app-release.apk` (or debug + release) on `Pixel_10` via `cicd/scripts/local-emulator-test.sh` (explicit `-s emulator-NNNN`):
   - Cold start, `logcat` crash/ANR check, 60 FPS check, `HOME` background auto-pause & resume check.
   - Capture gameplay screenshots (`title`, `race_action`, `jump_nitro`, `speed_shop`) into `docs/store-assets/` and visually inspect them with `read_file`.
4. Register `dirtthunder` in `/Users/guy/dev/android/cicd/apps.json` (if requested by owner) and regenerate `games/README.md` via `python3 /Users/guy/dev/android/games/scripts/sync_games_index.py`, plus verify hygiene with `check_game_drift.py --summary`.

---

## 3. Ready-to-Use Next-Session Starter Prompt

Copy or reference this in the next session to begin implementation immediately:

> Implement **Dirt Thunder** in `/Users/guy/dev/android/games/dirt-thunder/` following the planning documents in `PLAN.md`, `docs/GAME_BRIEF.md`, `docs/DESIGN_AND_CONTENT.md`, `docs/ART_AND_AUDIO_PLAN.md`, and `docs/IMPLEMENTATION_PLAN.md`. Follow `/Users/guy/dev/android/games/AGENTS.md` and `common_ui/STANDARDS.md` (pure-Kotlin `sim/` tests first, 16-bit sprite `#FF00FF` alpha-cut + contact-sheet QA, peak-normalized 16-bit PCM `.wav` audio, minimal R8 rules, 16 KB alignment, and `Pixel_10` verification with screenshots). Use parallel subagents where helpful for art/audio generation and tests.
