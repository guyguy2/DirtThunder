# Dirt Thunder - 16-Bit Art & Audio Production Plan

Follows `/Users/guy/dev/android/games/common_ui/ASSET_PIPELINE.md` strictly: cohesive local asset generation, zero external licensing risk, `#FF00FF` BFS alpha-cut + contact-sheet QA for sprites, and peak-normalized 16-bit mono PCM `.wav` (`22050 Hz`) for music and SFX.

---

## 1. Visual Direction: 16-Bit Floodlit Night Stadium Arcade

- **Era Reference:** Mid-1990s 16-bit SNES / Neo-Geo arcade pixel art (crisp 1-2 px dark outlines, bold high-contrast shading, warm amber/white stadium floodlights cutting across a `#0B1020` night sky and dark bleachers).
- **Uniform Texel Density:** Render arena tracks and sprites at clean 16-bit pixel proportions inside the `960x540` virtual canvas. Use `TextureFilter.Nearest` for crisp pixel-art sprites or `TextureFilter.Linear` only on downscaled painterly 16-bit sprites (`ASSET_PIPELINE.md` Section 4.3 - pick one consistently across all gameplay entities; **recommended: crisp pixel-art integer-feeling `16-bit` sprites scaled cleanly**).

### 1.1 Shared `image-generator` Style Prefix
Every sprite and backdrop subagent call in the next session MUST share this exact prefix so the entire game looks drawn by one artist:

> `1990s 16-bit SNES/Neo-Geo arcade pixel art, crisp dark outlines, bold saturated colors, high-angle top-down 3/4 view, floodlit night dirt-stadium lighting, strictly NO text, NO letters, NO numbers, NO watermarks, NO UI chrome.`

---

## 2. Sprite & Backdrop Asset Manifest

Generate via parallel `invoke_subagent(TypeName="image-generator", ...)` calls, then process with a single `uv run --no-project --with pillow --with numpy python3 scripts/process_sprites.py` script using the `ASSET_PIPELINE.md` BFS flood-fill + interior cutout + 2 px edge-despill template.

### 2.1 Widescreen Backdrop (16:9, `1024x576` output)
| Asset | Prompt Focus | Post-Processing |
|---|---|---|
| `bg_night_stadium.png` | 16:9 top-down floodlit night off-road stadium bowl; deep `#0B1020` outer bleachers, glowing white-amber corner floodlight towers, distant crowd silhouettes along the top and outer perimeter ONLY, spacious unobstructed dark earth center for gameplay track | Resize `1024x576`, brightness `0.72x` + soft radial edge vignette so the rendered dirt track and trucks pop at `>= 4.5:1` contrast |

### 2.2 Isolated Sprites (1:1 on `#FF00FF` Pure Magenta, Strictly NO Pink/Magenta on Subject)
| Asset | Target Size | Prompt & Purpose |
|---|---|---|
| `truck_red.png` | `64x64` | Player crimson-red 4x4 stadium off-road pickup truck, white twin roof stripes, chunky knobby black tires, silver roll cage, facing UP (north) for clean 360-degree `SpriteBatch` rotation |
| `truck_steel.png` | `64x64` | Steel-silver/charcoal rival off-road pickup truck with dark racing stripes, heavy bumper, knobby tires, facing UP |
| `truck_blue.png` | `64x64` | Cobalt-blue rival off-road pickup truck with yellow roll bar, knobby tires, facing UP |
| `truck_amber.png` | `64x64` | Golden-amber rival off-road pickup truck with black roof scoop, knobby tires, facing UP |
| `pickup_cash.png` | `40x40` | Bulging golden-tan canvas cash sack tied with rope and bright yellow highlight shine (no `$` letters if crisp pixel art blurs, or bold iconic gold coin stack + sack silhouette) |
| `pickup_nitro.png` | `40x40` | Bright cyan pressurized racing nitro canister with silver valve and electric-blue glow outline |
| `prop_tire_stack.png` | `36x36` | Top-down red-and-white painted racing tire barrier stack |
| `prop_flag_arch.png` | `96x48` | Overhead checkered start/finish gantry arch with mini amber start lights |
| `icon_shop_speed.png` | `48x48` | Chrome V8 racing engine block icon for Speed Shop |
| `icon_shop_accel.png` | `48x48` | Racing turbocharger / twin-piston icon for Speed Shop |
| `icon_shop_tires.png` | `48x48` | Chunky off-road knobby mud tire icon for Speed Shop |
| `icon_shop_shocks.png` | `48x48` | Yellow-and-steel coilover racing shock absorber icon for Speed Shop |
| `icon_shop_nitro.png` | `48x48` | Cyan nitro boost canister icon for Speed Shop |
| `happy_puppy_logo.png` | Copied | Copied directly from `/Users/guy/dev/android/android-hub/common/puppy_logo_no_words.png` for the 1.1 s tap-to-skip studio intro and About modal |

### 2.3 Mandatory Contact-Sheet QA
Before wiring sprites into libGDX:
1. Composite all alpha-cut PNGs onto a dark checkerboard (`#1C1412` / `#2C201C`) in `scratch/sprite_contact_sheet.png` alongside the backdrop thumbnail.
2. Visually inspect with `read_file` for any pink fringe halos, uncut magenta inside roll-bar/wheel gaps, clipped tires, or mismatched facing angles. Regenerate any flawed sprite immediately.

---

## 3. Procedural 16-Bit Track Rendering & Juice (`render/`)

Because all 8 tracks must have exact pixel-accurate correspondence with the pure-Kotlin collision/surface grid (`240x135`), bake each track's dirt surface into a crisp **`960x540` offscreen `Pixmap` -> `Texture` once on heat load** (zero per-frame track geometry overhead!):

1. **Baked Per-Heat Track Texture (`TrackTextureBaker.kt`):**
   - Renders floodlit packed red-clay dirt with subtle 16-bit Bayer-dithered noise grain and brighter worn racing groove along the centerline.
   - Renders recessed dark glossy **Mud Bogs** with rim highlights, rippling **Water Traps** with pale foam edges, striped corrugated **Washboard Moguls**, elevated **Jump Ramps** with directional chevron arrows and cast drop shadows, and outer stadium berm walls.
   - Paints the crisp **Checkered Start/Finish Line** across the grid.
2. **Dynamic Skid-Mark Layer (Ring Buffer, Zero Alloc):**
   - Pre-allocated pool of `256` dark clay rut/skid stamps dropped behind rear tires whenever `abs(vLat) > Tuning.SKID_THRESHOLD` and grounded, giving the stadium track an authentic chewed-up dirt look by Lap 4!
3. **Strict Painter's Order (Per Frame, Zero Heap Allocations):**
   - **Pass 1 (`SpriteBatch`):** Cover-scaled `bg_night_stadium.png` + baked `960x540` track texture + tire barrier props.
   - **Pass 2 (`ShapeRenderer`, `GL_BLEND` re-enabled):** Skid mark pool + animated water shimmer rings + ground pickup pulsing halo rings.
   - **Pass 3 (`SpriteBatch`):** Active Cash/Nitro pickups (gentle sine bob) + Truck ground shadows (offset down-right and scaled down as altitude `z` increases!).
   - **Pass 4 (`SpriteBatch`):** 4 Truck sprites sorted by altitude `z` (so airborne trucks always draw cleanly above grounded trucks!), scaled `1.0f + z * 0.008f` when jumping + micro suspension rattle over moguls.
   - **Pass 5 (`ShapeRenderer`):** Pooled particles (warm ochre dust puffs, dark mud blobs, cyan water droplets, orange-cyan nitro exhaust cones, metallic collision sparks) + subtle overhead floodlight beam cones (respecting `reduced_motion`).
   - **Pass 6 (`SpriteBatch` + `ShapeRenderer`):** Floating score/pickup popups (`+$15K`, `+NITRO`, `FINAL LAP!`), Option A HUD bar, virtual touch controls, and active modal overlays.

---

## 4. 16-Bit SNES/Genesis Hybrid Audio Pipeline (`audio/`)

Generate all audio locally via a deterministic Python synthesizer script (`scripts/generate_audio.py`, run with `uv run --no-project --with numpy python3 scripts/generate_audio.py`) outputting **16-bit mono PCM `.wav` at `22050 Hz`**:

- **Music Loops (`app/src/main/assets/music/`, peak-normalized to `-6.0 dB` / `~0.50` FS):**
  1. `theme_title.wav` (~16 s seamless loop): Energetic 16-bit FM slap-bass + distorted power-chord synth stabs + punchy snare/kick stadium rock groove.
  2. `theme_race_a.wav` (~24 s seamless loop): High-tempo (`148 BPM`) driving off-road rock anthem (SNES overdrive guitar lead + Genesis metallic FM bass + tight 16-bit drums) for Heats 1-4 & 9-12.
  3. `theme_race_b.wav` (~24 s seamless loop): Grittier, faster (`158 BPM`) late-circuit stadium rock riff with syncopated tom fills for Heats 5-8 & 13-16.
  4. `theme_shop.wav` (~16 s seamless loop): Funky mid-tempo (`116 BPM`) garage bassline & electric-piano chord bounce for Speed Shop & Podium screens.

- **Sound Effects (`app/src/main/assets/sfx/`, peak-normalized to `-0.7 dB` / `~0.92` FS):**
  1. `engine_loop.wav` (seamless ~0.8 s throaty V8 off-road rumble, looped via libGDX `Sound.loop()` with dynamic `setPitch(id, 0.72f + speedRatio * 0.85f)` and paused cleanly on `PAUSED`/`onPause`).
  2. `nitro_boost.wav` (punchy pressurized hiss + rising jet-turbo roar).
  3. `jump_launch.wav` (short upward spring/whoosh sweep).
  4. `land_soft.wav` (tight damped suspension thump - upgraded shocks).
  5. `land_hard.wav` (heavy chassis thud + metallic rattle - un-upgraded shocks).
  6. `mud_splat.wav` (filtered noise low-pass squelch).
  7. `water_splash.wav` (band-passed crisp splash burst).
  8. `truck_bump.wav` (crunchy 16-bit metallic fender clank).
  9. `tire_bounce.wav` (rubbery low-mid thump).
  10. `pickup_cash.wav` (bright dual-tone 16-bit coin/register chime).
  11. `pickup_nitro.wav` (rising arpeggiated FM power-up synth sting).
  12. `countdown_beep.wav` (crisp arcade start-light tone).
  13. `race_go_horn.wav` (punchy stadium airhorn / chord blast on GO).
  14. `lap_fanfare.wav` & `finish_victory.wav` & `shop_wrench.wav` (lap ding, checkered-flag brass/crowd cheer burst, pneumatic impact-wrench purchase sound).

### 4.1 Audio QA & Runtime Budget Rules
- Verify every `.wav` loudness with `ffmpeg -i <file> -af volumedetect -f null -`:
  - SFX max volume near `-0.7 dB` (`-1.5 dB` to `-0.3 dB`).
  - Music max volume near `-6.0 dB` (`-7.0 dB` to `-5.0 dB`).
- Cap overlapping rapid SFX with per-effect `45-60 ms` cooldowns (`truck_bump`, `mud_splat`, `tire_bounce`) so multi-truck pileups never clip.
- Track active `engineLoopId` and `currentMusic` in `DirtAudioController.kt`; stop engine loop and pause music immediately on `PAUSED`, `RACE_COMPLETE`, `SHOP`, and Android `onPause()`.
