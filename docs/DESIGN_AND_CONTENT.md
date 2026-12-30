# Dirt Thunder - Gameplay Systems, Physics, Economy & Content Design

This specification translates the design brief into concrete pure-Kotlin simulation contracts (`sim/Tuning.kt`, `sim/RaceEngine.kt`, `sim/TrackCatalog.kt`, `sim/SpeedShop.kt`, `sim/AiDriver.kt`) with zero `android.*` or `com.badlogic.gdx.*` dependencies.

---

## 1. Coordinate System & Fixed-Timestep Simulation

- **Virtual World:** `960 x 540` landscape virtual units (`FitViewport` or `ExtendViewport` with cover-scaled night-stadium backdrop so ultra-wide phones have zero pillarboxes).
- **Playable Arena Safe Frame:** Track geometry fits inside `x in [76, 884]`, `y in [68, 468]` so the top HUD bar (`y in [484, 540]`) and bottom touch control zones (`y in [0, 96]` left/right corners, semi-transparent over the outer grandstand apron) never obscure racing lines or apexes.
- **Timestep:** Fixed `STEP = 1f / 60f` accumulator (`maxSubsteps = 4`, clamped `rawDt <= 0.05f`). All speeds in `worldUnits / second`, angular velocities in `radians / second`, exponential damping via `pow(dragPerSec, dt)`.

---

## 2. Truck Physics & Handling Model (`sim/TruckPhysics.kt`)

Each truck maintains:
- Position `(x, y)` in world units, altitude `z >= 0f`, vertical velocity `vz`
- Heading angle `headingRad`, velocity vector `(vx, vy)` (decoupled from heading so trucks genuinely slide/drift!)
- `steeringInput` in `[-1f, 1f]`, `brakeHeld: Boolean`, `nitroRemainingTime: Float`
- `airborne: Boolean` (`z > 0.5f`), `landingStunTimer: Float` (brief wobble/speed drag after rough landing)
- `currentSurface: SurfaceType`, `lap: Int`, `nextCheckpointIdx: Int`, `raceProgress: Float`

### 2.1 Forward Thrust & Lateral Drift Decomposition
At every fixed step (`dt = 1/60s`):
1. Decompose `(vx, vy)` into **forward speed** (`vFwd = dot(v, forward)`) and **lateral slip** (`vLat = dot(v, right)`).
2. **Steering:**
   - While grounded (`!airborne`), rotate `headingRad += steeringInput * turnRate * speedTurnFactor * dt`.
   - `speedTurnFactor` stays responsive even at low speeds (`0.65f` floor) so trucks never feel stuck against walls, and tightens smoothly with speed.
   - While airborne, steering authority drops to `15%` (slight mid-air nose correction only).
3. **Acceleration & Auto-Throttle:**
   - Auto-accelerate applies `1.0f` throttle unless `brakeHeld` is active (which applies `0.25f` throttle + extra lateral grip kick for tight hairpin drift entries).
   - Effective `maxSpeed` = `baseTopSpeed * surfaceSpeedMult * nitroSpeedMult`.
   - Accelerate `vFwd` toward `maxSpeed` using `effectiveAccel * dt` (with strong low-end torque so trucks feel snappy off corners).
4. **Lateral Drift / `Tires` Stat:**
   - Lateral slip decays exponentially: `vLat *= pow(lateralGripDecay, dt)`.
   - Lower `Tires` level = looser tail-out clay drift (`lateralGripDecay ~ 0.14f/s` retention); higher `Tires` level = crisp carving grip (`~ 0.015f/s` retention) while keeping a fun controllable slide on hairpins.
5. **Nitro Burst:**
   - Consumes `1` nitro canister, sets `nitroRemainingTime = Tuning.NITRO_DURATION` (`1.35f` s).
   - Grants `+48%` top speed cap and `2.4x` acceleration, cuts mud/water drag penalty by `50%`, emits continuous flame/spark particles, and cannot stack (pressing while active extends/ignores cleanly with cooldown guard of `0.25f` s).
6. **Jumps, Gravity & `Shocks` Stat:**
   - Entering a `RAMP` zone along its launch direction with `vFwd >= Tuning.RAMP_MIN_SPEED` imparts vertical impulse `vz = clamp(vFwd * rampSlope, minVz, maxVz)`.
   - Gravity pulls `vz -= Tuning.GRAVITY * dt` (`GRAVITY = 420f`), updating `z += vz * dt`.
   - On landing (`z <= 0f`):
     - Impact severity = `abs(vz) * (1f - shocksMitigation)`.
     - High impact causes a brief `landingBounce` (small secondary hop) and a `10-25%` forward speed penalty; higher `Shocks` upgrades slash this penalty down to `< 3%` and eliminate wobble!
7. **Moguls / Washboard Bumps:**
   - Driving across `MOGUL` tiles triggers periodic micro-hops and heading jitter scaled by `(1f - shocksMitigation)`. Upgrading `Shocks` turns washboards from speed-killers into smooth high-speed passages.

### 2.2 Forgiving Collisions (No Glue Walls)
- **Track Outer & Inner Barriers:** Represent each track via a closed centerline spline with per-segment half-widths (plus optional split-lane polygons) or a `240x135` high-precision signed-distance / surface lookup grid baked deterministically in pure Kotlin from vector track definitions!
  - **Why a baked pure-Kotlin `240x135` surface + normal field (4 virtual px per cell)?**
    - Instant `O(1)` lookup per truck with zero allocations.
    - Supports arbitrary curves, hairpins, figure-8 bridges/overpasses (via track layer/height tag!), mud polygons, water ovals, directional ramps, and smooth wall normals for glancing bounces.
    - Deterministic across JVM tests and Android runtime.
- **Wall Glancing Bounce:** When hitting a barrier, reflect only the inward normal velocity component with restitution `0.38f`, retain `>= 72%` of tangential speed along the wall, and gently nudge heading away from the barrier (`~8-12 deg`) so trucks scrape sparks and keep moving instead of dead-stopping.
- **Truck-to-Truck Collisions:** Circle-circle (or 2-circle capsule aligned to heading, radius `14f`) impulse resolution. Airborne trucks (`z > 18f`) **jump cleanly over grounded trucks**! Grounded bumps transfer momentum, kick sparks, trigger a `40 ms` audio cooldown clank, and award light haptic feedback.
- **Anti-Stuck Auto-Nudge:** If a truck's speed stays `< 15f` for `> 1.5s` while not braking, auto-align it gently toward the next checkpoint normal.

---

## 3. Terrain & Hazard Matrix (`sim/SurfaceType.kt`)

| Surface | Visual Cue (16-Bit) | Speed Mult | Grip Mult | Special Effect | `Shocks` / `Tires` Mitigation |
|---|---|---|---|---|---|
| `PACKED_CLAY` | Warm floodlit red-clay track with faint swept racing groove | `1.00x` | `1.00x` | Base drift surface; leaves dark skid trails on high slip | `Tires` sharpens apex turn-in |
| `LOOSE_DIRT` | Darker churned outer apron clay | `0.86x` | `0.78x` | Heavy dust plume; outer-corner drift zone | `Tires` reduces drift wash-out |
| `MUD_BOG` | Glossy dark brown rutted mud pit with specular highlights | `0.48x` | `0.55x` | Mud droplets spray; kills speed fast unless boosted with Nitro | `Accel` recovers faster; `Tires` adds +15% mud traction |
| `WATER_TRAP` | Deep teal floodlit puddle with ripple rings | `0.60x` | `0.65x` | Bright cyan water spray arc; brief lateral hydroplane | `Tires` stabilizes exit line |
| `MOGUL_BUMPS` | Striped corrugated dirt ridges | `0.82x` | `0.80x` | Micro-hops & heading rattle | `Shocks` cuts penalty from 18% down to 2% |
| `JUMP_RAMP` | Shaded clay wedge with crisp yellow-white launch chevron stripes | `1.00x` | `0.95x` | Launches truck airborne (`vz > 0`); lets player clear mud/water/rivals | `Shocks` absorbs landing impact cleanly |
| `TIRE_BARRIER` | Red/white stacked tire walls at apexes & outer bends | Bounce | - | Soft bouncy deflection (`0.55f` restitution), visual tire jiggle | Protects from hard wall scrapes |

---

## 4. Initial `sim/Tuning.kt` Blueprint

All numeric constants live in pure Kotlin `sim/Tuning.kt` (ready for `Keep` pins and `/android-game-polish balance` audits):

```kotlin
object Tuning {
    // Fixed timestep & world
    const val FIXED_DT = 1f / 60f
    const val MAX_DT = 0.05f
    const val WORLD_W = 960f
    const val WORLD_H = 540f

    // Base truck physics (Upgrade Level 0 -> Level 5)
    val TOP_SPEED_BY_LEVEL = floatArrayOf(185f, 202f, 219f, 236f, 252f, 268f)
    val ACCEL_BY_LEVEL = floatArrayOf(160f, 190f, 222f, 255f, 290f, 325f)
    val LATERAL_GRIP_RETENTION = floatArrayOf(0.16f, 0.11f, 0.075f, 0.048f, 0.028f, 0.015f)
    val TURN_RATE_BY_LEVEL = floatArrayOf(2.85f, 3.00f, 3.15f, 3.30f, 3.45f, 3.60f)
    val SHOCKS_MITIGATION = floatArrayOf(0.00f, 0.22f, 0.44f, 0.64f, 0.80f, 0.92f)

    // Nitro & Jumps
    const val NITRO_DURATION = 1.35f
    const val NITRO_SPEED_MULT = 1.48f
    const val NITRO_ACCEL_MULT = 2.40f
    const val NITRO_START_STOCK = 3
    const val NITRO_MAX_STOCK = 15
    const val GRAVITY = 420f
    const val RAMP_MIN_SPEED = 95f

    // Race rules
    const val LAPS_PER_HEAT = 4
    const val TRUCK_RADIUS = 14f

    // Economy (Cash & Speed Shop)
    const val STARTING_CASH = 20_000
    val PODIUM_PAYOUTS = intArrayOf(60_000, 35_000, 20_000, 10_000) // 1st..4th (never 0)
    val CHAMPIONSHIP_POINTS = intArrayOf(10, 6, 4, 2)
    const val PICKUP_CASH_VALUE = 15_000
    const val NITRO_SHOP_COST = 8_000
    val UPGRADE_COSTS = intArrayOf(15_000, 30_000, 50_000, 75_000, 110_000) // Lvl 0->1 .. 4->5
}
```

### Economy Pacing Check
- Maxing one stat from Lv 0 to Lv 5 costs `$280,000`. Maxing all 4 hardware stats costs `$1,120,000`.
- Across a 16-heat Championship:
  - A strong player averaging 1st-2nd place + ~2 cash bags per race earns `~$75,000-$90,000` per heat (`~$1.2M-$1.4M` total), allowing full upgrades + plenty of tactical Nitro by Heats 12-15.
  - A struggling player finishing 3rd-4th + 1 cash bag still earns `~$25,000-$35,000` per heat, affording a meaningful upgrade almost every single race (never stuck or soft-locked).

---

## 5. On-Track Pickups & Between-Race Speed Shop

### 5.1 Mid-Race Pickups
- Up to **2 active pickups** on track at once (1 **Gold Cash Bag** `+$15,000` and 1 **Cyan Nitro Canister** `+1 Nitro`).
- Spawn on curated track spawn anchors (slight risk/reward offsets near outer lines, jump landings, or split shortcuts) starting at `t = 4.0s` into the heat, respawning `7.0s` after collection or timeout (`12.0s` blink-out warning during final `2.5s`).
- Any truck (player or AI, though AI only grabs pickups directly on its line, never camping) can collect them; player grabs trigger crisp chime/power-up SFX and a floating `+$15K` or `+NITRO` popup.

### 5.2 Speed Shop UI (Between Championship Heats)
- Clean Option A dark-stadium card layout showing current **Cash**, **Championship Rank / Points**, **Next Track Minimap Preview** (with Forward / Reverse badge), and 5 tactile upgrade tiles (Tier 2: crisp 16-bit icon + stat bar `0/5` + cost pill):
  1. **TOP SPEED** (Engine block icon)
  2. **ACCEL** (Turbo piston / tachometer icon)
  3. **TIRES** (Knobby mud-tire icon)
  4. **SHOCKS** (Coilover spring icon)
  5. **NITRO** (Cyan canister icon + current stock `x3/15` + `$8K` buy button)
- Primary Tier 3 CTA: `NEXT RACE` (right-aligned, bright accent) so players can buy 1-2 parts and roll into the next heat in under 5 seconds.

---

## 6. All 8 Original Stadium Tracks (16 Heats with Loop 2 Reverse)

Each track has distinct geometry, signature hazard placement, and a clear 1-line tactical identity:

| # | Track Name | Layout Archetype | Signature Hazards & Tactical Hook | Difficulty |
|---|---|---|---|---|
| 1 | **Clay Bowl** | Classic kidney oval with 1 gentle chicane | Two small mogul strips, 1 big front-straight jump, 1 outer puddle. Pure drift onboarding. | Easy |
| 2 | **Switchback Pit** | Rounded S-bend loop with wide bottom hairpin | Central mud bog guarding the tight inside apex; outer clay is faster unless you burn Nitro through mud. | Easy |
| 3 | **Split Gulch** | Oval with a mid-track twin-lane fork | Narrow inner shortcut over a ramp + water trap (spawns Cash/Nitro) vs. wide safe outer sweep. | Medium |
| 4 | **Mud Basin** | Technical figure-L with twin flooded hairpins | Deep mud pits before exits; rewards `Tires` + `Accel` upgrades and clean Brake/Drift entries. | Medium |
| 5 | **Double Cross** | Classic arcade figure-8 arena | Central dirt crossover intersection with collision drama + jump ramps flanking both approaches; airborne trucks can vault traffic! | Medium-Hard |
| 6 | **Mound Run** | Fast sweeping circuit packed with moguls & triple jumps | Back-to-back washboard fields and triple stadium tabletop jumps; `Shocks` upgrade shines brightly here. | Hard |
| 7 | **Canyon Bend** | Tight switchback maze with banked wall corners | High-speed straights into sudden tire-barrier hairpins + water traps at corner exits; rewards Brake/Drift mastery. | Hard |
| 8 | **Thunder Dome** | Grand finale dual-split figure-8 + mud/ramp gauntlet | Combines crossover intersection, split mud/jump shortcut, washboard straight, and sweeping final bowl turn. | Expert |

- **Loop 2 (Heats 9-16):** Same 8 tracks run in **Reverse** direction (flipped ramp launch arrows, reversed checkpoint sequence, upgraded AI rivals, and a `"REVERSE"` badge on the pre-race banner).
- **Quick Race Mode:** Pick any unlocked track (Tracks 1-4 unlocked immediately; Tracks 5-8 unlock as reached in Championship or via a clean progression unlock; alternatively all 8 playable in Quick Race with preset balanced truck stats - let's unlock Tracks 1-4 at start and unlock 5-8 on Championship reach, with clear lock badge showing which heat unlocks them). *(provisional)*

---

## 7. AI Rival Archetypes (`sim/AiDriver.kt`)

Four trucks race every heat:
- **Player - Crimson Red (`#EF4444`):** White racing stripes, roof number `01`.
- **Rival 1 - Steel Ace (`#CBD5E1`):** Metallic silver/charcoal flagship rival (nod to the legendary #1 stadium rival without copying any real person). High apex accuracy, saves Nitro for final straightaways, strongest overall upgrades across the circuit.
- **Rival 2 - Cobalt Brawler (`#3B82F6`):** Aggressive inner-line racer, takes mud shortcuts fearlessly, bumps for inside position.
- **Rival 3 - Amber Drifter (`#F59E0B`):** Wide sweeping lines, high jump speed, uses Nitro early to build a gap.

### Fair Bounded Rubber-Banding
- Each rival follows a track's ordered racing-line waypoints with subtle lateral lane offsets (`-14..+14` units) so the pack looks organic rather than single-file.
- **Bounded pacing:** AI base upgrade level scales smoothly with Heat `1..16` (starting slightly below player Lv 0 on Heat 1, reaching Lv 4.5 by Heat 16). Mild catch-up (`+/- 7%` max speed band when > half a lap behind or ahead) keeps heats tight without blatant teleporting or unfair final-corner cheating.

---

## 8. Touch Controls, HUD & Option A UI Contract

### 8.1 Controls Layout (Landscape `960x540`, Safe-Area Inset)
- **Default Mode (Split Left/Right + Auto-Accelerate):**
  - **Bottom-Left Zone:** Two generous `>= 88 x 88` virtual-unit tactile buttons (`LEFT` arrow, `RIGHT` arrow) with a `12`-unit gap, semi-transparent stadium glass framing, and multi-touch pointer ID isolation. Holding both left+right cleanly resolves to the most recently pressed finger (smooth thumb-roll steering!).
  - **Bottom-Right Zone:**
    - Primary **NITRO** circular button (`88 x 88`, cyan glow ring + remaining canister count badge, pulses when stock > 0).
    - Secondary **BRAKE / DRIFT** pill/circle (`64 x 64`, placed cleanly inward-left of Nitro with `12`-unit gap) for sharp hairpin tuck-ins.
- **Settings Toggle (`Steering Mode: Buttons | Wheel`):**
  - **Virtual Wheel Mode:** Replaces the Left/Right buttons in the bottom-left with a classic draggable 16-bit steering wheel widget (`112 x 112` touch zone) that maps thumb angle / horizontal drag smoothly to `steeringInput in [-1f, 1f]`.

### 8.2 Top HUD Bar & 3-Tier Icon Button Compliance (`common_ui/STANDARDS.md` Section 2.4)
- **Top HUD Strip** (inset from display cutouts, tabular monospace digits):
  - Top-Left: Position badge (`1ST` / `2ND` / `3RD` / `4TH`), Lap counter (`LAP 2/4`), Cash readout (`$45K`).
  - Top-Center: Track name pill (fades slightly after 3s so arena stays uncluttered) + Nitro stock icons.
  - Top-Right: **Tier 1 icon-only** Mute toggle (`48x48`) and Pause button (`48x48`, drawn vector `||` bars, never raw `"II"`).
- **3-Tier Control Registry (`ui/DirtUiControls.kt`):**
  - **Tier 1 (Icon-only):** Pause (`||`), Audio Mute, Settings (gear), Trophy / Records, About (`i`), Back (`<-`), Modal Close (`X`), Left/Right steering arrows.
  - **Tier 2 (Icon + short label/cost):** Speed Shop upgrade tiles (`SPEED $15K`, `ACCEL $15K`, `TIRES $15K`, `SHOCKS $15K`, `NITRO $8K`), Nitro HUD button (`icon + x3`), Brake/Drift button.
  - **Tier 3 (Text CTA / toggles):** `PLAY`, `CHAMPIONSHIP`, `QUICK RACE`, `NEXT RACE`, `RESUME`, `RETRY`, `MAIN MENU`, Settings toggles (`SOUND`, `MUSIC`, `HAPTICS`, `REDUCED MOTION`, `STEERING: BUTTONS/WHEEL`), `PRIVACY POLICY`, `RESET SAVE` (with safe-first `CANCEL` confirmation).
