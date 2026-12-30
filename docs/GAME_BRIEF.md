# Game Brief: Dirt Thunder

<!--
ONE-PAGE GAME BRIEF for HappyPuppyApps Android/iOS 2D games.
Keep everything below "In your words" tight enough to read in one glance.
Mark provenance: user choices = unmarked | skipped/"you pick" = *(provisional)* | inferred = *(guessed)*.
-->

## In your words
> Research the 1989 game Super Off Road; Create a spiritual successor with libgdx 16 bit graphics and sound. Prompt me for questions. Sorry, don't create it. Just create a plan for it to be implemented in a on the next session. Write the plan in one or more .md files in a new directory,
>
> Locked choices:
> - Title & directory: Dirt Thunder (`games/dirt-thunder/`)
> - Touch controls: Auto-Accelerate + Left/Right Steering + Nitro Button (with Settings toggle for Virtual Wheel)
> - Visual style: 16-Bit Floodlit Night Stadium Arcade (`#0B1020` surround with floodlit red-clay dirt, crisp SNES/Neo-Geo sprites, high-contrast trucks)
> - v1 scope: 8-Track Championship (16 heats with reverse Loop 2) + Quick Race
> - Audio: 16-Bit SNES/Genesis Hybrid Rock + Synth SFX
> - Module layout: Android-First (`:app` libGDX 1.14.2 Kotlin)

---

**Pitch:** Drift a chunky 4x4 stadium truck across single-screen floodlit dirt arenas, grab mid-race cash and nitro canisters over mud bogs and big-air jumps, and invest podium winnings into Speed Shop upgrades across a 16-heat championship.

**Genre:** Racing (single-screen overhead arcade dirt circuit)

**Stack & Orientation:** libGDX 1.14.2 Kotlin (`:app`, Android-first) | Landscape `960x540` virtual viewport (`sensorLandscape`)

**Controls:** Auto-accelerate ON by default; split bottom-left Left and bottom-right Right steering buttons (optional Virtual Steering Wheel toggle in Settings); bottom-right primary Nitro burst button plus secondary Brake/Drift tap positioned beside the Right button.

**Hooks:**
1. Entire mud-and-ramp stadium fits on one fixed overhead screen so you read every rival, mud bog, ramp, and spawning pickup at a glance.
2. Risk-reward mid-race cash/nitro grabs feed a classic 5-stat Speed Shop (`Top Speed`, `Accel`, `Tires`, `Shocks`, `Nitro`) between heats.

## Look and references
- **Palette & mood:** Alternating bright sunlit daytime stadium heats (crisp daylight sky, high-contrast clay, headlights and floodlight glare off) and HappyPuppyApps Option A `#0B1020` dark night-stadium heats framing warm floodlit red-clay and ochre dirt tracks (`#9E4B28` / `#C46D3B` packed lane, `#4A2B1D` mud bogs, `#1E5C7A` water pools). Color roles: Player truck bright Crimson Red (`#EF4444`) with crisp white roof stripe (highest contrast); Rivals in Steel Silver, Cobalt Blue, and Golden Amber; Hazards in deep wet mud/dark water/red-white chevron barriers; Pickups in bright Gold Cash Bags (`#FACC15`) and Cyan Nitro Tanks (`#22D3EE`).
- **Camera & shapes:** Fixed single-screen high-angle 3/4 overhead stadium view (`960x540` virtual coordinates, cover-scaled night grandstand backdrop on ultra-wide phones). Chunky, readable 16-bit pickup trucks with oversized knobby tires, roll bars, distinct roof markings, and dynamic offset cast shadows when airborne. Zero emoji art or raw untextured primitives.
- **Signature detail:** Persistent dark tire rut/skid trails carved into the clay during each heat, paired with airborne height-scaled truck shadows, mud splash arcs, and cyan-orange nitro exhaust plumes beneath sweeping stadium floodlight cones.
- **References:** 1989 *Super Off Road* (single-screen arena sightline, loose drift physics, jump bounce, 5-stat Speed Shop loop) and 16-bit SNES/Genesis stadium racers (punchy rock/FM soundtrack and bold sprite silhouettes) - strictly original art, track layouts, names, and audio.

## First minute
0-10s: Tap-to-skip Happy Puppy intro into the floodlit Title Screen with live attract-mode trucks drifting on track; tap `PLAY` -> `CHAMPIONSHIP`.
10-15s: Track 1 (*Clay Bowl*) loads on a single clear screen with 4 trucks lined up on the starting grid; brief 3-2-1-GO lights and stadium horn teach Left/Right steering arrows via subtle pulsing edge icons (no text tutorial wall).
15-45s: Auto-throttle launches the pack into the first wide sweeper; drifting kicks up clay dust while a bright Gold Cash Bag and Cyan Nitro Tank blink onto the track ahead.
45-60s: Player hits their first ramp for big air, fires `NITRO` on the final straight to slingshot past the Steel-Gray Ace rival at the line, and lands directly in the Speed Shop with earned prize money ready to upgrade.

## Challenge
- Track 1-2 introduce wide sweeping turns, gentle bumps, and small puddles so steering clicks immediately.
- Real pressure arrives at **Track 3 (*Split Gulch*)** and intensifies through **Track 8 (*Thunder Dome*)** and **Loop 2 (Reverse)**: double mogul fields demand `Shocks` upgrades, deep mud hairpins punish un-upgraded `Tires` and `Accel`, split shortcuts hide high-value cash/nitro behind risky water traps, and AI rivals upgrade across the circuit.
- **Loss cost:** Finishing 4th earns a small consolation purse (never zero, avoiding soft-locks) and costs championship points, pushing the player to spend smarter in the Speed Shop or retry the heat. *(provisional)*

## Core loop
- Race 4-lap heat on a single-screen dirt track -> drift corners, launch jumps, snag cash & nitro pickups, time nitro bursts -> finish 1st-4th for points & cash -> spend cash in the 5-stat Speed Shop -> advance to next track (or reverse Loop 2) -> repeat to Championship Trophy or instant Quick Race retry.

## Goal & fail state
- **Goal:** Win the 16-heat Championship (8 tracks forward + 8 tracks reverse) with the highest point total, and chase best lap / podium sweeps in Quick Race.
- **Fail state:** Championship completes after Heat 16 (or players can retry any single heat immediately via `RETRY` on the post-race card in <1 second). Finishing off the podium yields reduced prize money rather than a dead-end game over. *(provisional)*

## Features (v1 Slice)
- [ ] Pure-Kotlin 60 Hz arcade dirt physics (`sim/Tuning.kt`): drift/grip model, parabolic ramp jumps with landing shock bounce, mud/water/mogul terrain modifiers, glancing wall & truck collisions, and nitro impulse.
- [ ] 8 distinct original stadium tracks (each drivable clockwise in Loop 1 and counter-clockwise in Loop 2 = 16 championship heats) with anti-cheat checkpoint validation and spline AI racing lines.
- [ ] 3 distinct AI rival trucks (Steel-Gray Ace, Cobalt Brawler, Amber Drifter) with fair bounded rubber-banding, hazard avoidance, and tactical nitro usage.
- [ ] Dynamic mid-race Cash Bag and Nitro Canister track pickups plus between-race 5-stat Speed Shop (`Top Speed`, `Accel`, `Tires`, `Shocks`, `Nitro`) with persistent Championship save.
- [ ] Landscape touch controls: auto-accelerate + Left/Right relative steering + Nitro + Brake/Drift tap, plus a wired Virtual Steering Wheel toggle in Settings.
- [ ] 16-bit SNES/Neo-Geo sprite & floodlit stadium art pipeline (`#FF00FF` BFS alpha-cut + contact-sheet QA) with airborne shadows, tire skid trails, dust/mud particles, and nitro flames.
- [ ] 16-bit SNES/Genesis hybrid rock music loops (4 tracks) and synthesized PCM `.wav` SFX (14 clips, pitch-swept engine loop, proper `onPause` silencing), plus Option A HUD/Pause/Settings/About/Splash screens.

## Keep
<!-- Populated after first playable build and playtests. Format: `- <what feels great> (you said) | pins: Tuning.KEY=value` -->
- (Pending first playable build)

## Avoid
- Offline-only, zero ads, zero tracking, zero `INTERNET` permission (HappyPuppyApps baseline).
- Strictly NO *Super Off Road*, *Ivan "Ironman" Stewart*, *Leland*, *Tradewest*, or *Toyota* names, likenesses, logos, track names, audio samples, or copied art/UI.
- No scrolling camera that hides rivals or upcoming corners during standard heats (single-screen stadium readability is sacred).
- No dead-stop sticky wall collisions or unrecoverable off-track traps.
- No emoji art, no em dashes (`U+2014`), no unwired Settings toggles, and no blanket `com.badlogic.gdx.**` R8 `-keep` rules.

## Out of scope
- Online multiplayer, leaderboards, or split-screen multi-touch on one phone.
- Realistic suspension telemetry, tire wear/fuel sim, or manual gearbox shifting.
- Track editor / custom user tracks.
- iOS `:core` + `:ios` MobiVM build (deferred to post-v1; keep `sim/` pure Kotlin so extraction is effortless).
- Digitized voice announcer clips (deferred unless requested in post-v1 polish).

## Build order
1. Pure-Kotlin `sim/` engine (`Tuning.kt`, truck drift/jump/terrain/collision physics, 1 playable track, checkpoint lap counter, unit tests).
2. Touch controls + playable single-screen testbed on `Pixel_10` (prove drift feel, jump bounce, and nitro surge feel great first).
3. AI rivals (3 archetypes) + on-track Cash/Nitro pickups + 5-stat Speed Shop + remaining 7 tracks & reverse Loop 2.
4. 16-bit pixel art sprites/backdrops (`image-generator` + `#FF00FF` alpha-cut + contact-sheet QA) + tire skids/dust/mud/nitro particles.
5. 16-bit hybrid rock `.wav` music & SFX synthesis + pitch-swept engine audio.
6. Option A HUD, 3-tier icon buttons, Title/Quick Race/Settings/About/Splash, persistence, R8/16 KB/Pixel_10 verification.

---

**Kill condition:** If after 2 tuning passes on Track 1 the relative Left/Right touch steering feels fighting-against-the-player rather than joyfully drifty on a 6-inch phone screen, pivot the default steering to Directional Joystick (keeping relative Left/Right as the Settings toggle) before building Tracks 2-8.

**Target player & session:** Fans of 1980s-90s arcade racers and quick mobile action; 60-90 second heats strung into 5-15 minute championship runs.
