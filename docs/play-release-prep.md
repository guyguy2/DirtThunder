# Dirt Thunder - Google Play Release Prep

Local draft of store listing copy, Data Safety form answers, IARC content rating notes, and pre-ship checklist for **Dirt Thunder** (`com.happypuppy.dirtthunder`, `versionCode = 1`, `versionName = "1.0.0"`).

> **Note:** Per ticket `#362`, this file and `docs/privacy.html` are the only files created in this pass. Before running `play-store-sync.py validate dirtthunder`, promote the final copy into `docs/store-assets/store_listing.md`, `short_desc.txt`, `full_desc.txt`, and `release_notes.txt`, and resolve the `#364` and `#366` items below.

---

## 1. Play Store Listing Copy (`en-US`)

### App Title (12 / 30 characters)

```text
Dirt Thunder
```

*(Optional ASO subtitle variant - 29 / 30 characters: `Dirt Thunder: Off-Road Racing`)*

### Short Description (78 / 80 characters)

```text
Floodlit stadium dirt truck racing. Jump, drift & nitro. 100% offline, no ads.
```

### Full Description (2,121 / 4,000 characters)

```text
Drop into a floodlit night stadium and drift your 4x4 truck across packed red clay, deep mud bogs, water traps, washboard moguls, and big-air jump ramps. Dirt Thunder brings single-screen arcade off-road racing to Android with chunky retro style, crisp angled 3D stadium visuals, and instant pick-up-and-play heats.

Every circuit fits cleanly on one landscape screen so you can read every corner, ramp, mud pit, rival truck, and blinking track pickup at a glance.

CHAMPIONSHIP & QUICK RACE
- 16-Heat Championship: Race 8 original stadium circuits forward in Loop 1 and reversed in Loop 2 (4 laps per heat).
- 8 Original Arenas: Canyon Blaster, Mesa Switchback, Forked Gulch, Swamp Basin, Crossfire 8, Roller Ridge, Hairpin Pass, and Apex Dome.
- Quick Race: Jump straight into unlocked tracks to chase podium finishes and faster lap records.
- 3 Rival Archetypes: Battle Steel Ace, Cobalt Brawler, and Amber Drifter with progressive heat-by-heat tuning and fair pacing.

SPEED SHOP UPGRADES
- Grab mid-race gold cash bags and cyan nitro canisters right off the dirt while holding your racing line.
- Invest podium payouts and bonus pickups between heats into 5 upgrade stats: Top Speed, Accel, Tires, Shocks, and Nitro stock.
- Automatic local save keeps your season progress, upgrades, and best lap times ready whenever you return.

CONTROLS, AUDIO & ACCESSIBILITY
- Mobile-First Controls: Auto-accelerate with responsive Left/Right steering zones, dedicated Nitro burst, and Brake/Drift tap.
- Alternate Steering Option: Switch to Virtual Steering Wheel anytime in Settings.
- Arcade Audio & Feel: Original rock-inspired music loops, punchy synthesized engine and impact SFX, and optional haptic feedback.
- Play Comfortably: Independent Sound, Music, Haptics, and Reduced Motion toggles plus automatic pause when backgrounded.

100% OFFLINE & AD-FREE
Zero ads, zero accounts, zero tracking, zero in-app purchases, and zero internet permission required. Your Championship save, Speed Shop upgrades, best laps, and settings stay privately on your device.

Source code & feedback: https://github.com/guyguy2/DirtThunder
```

### Release Notes - `1.0.0` (1) (320 / 500 characters)

```text
Initial release of Dirt Thunder!
- 16-heat Championship across 8 original floodlit dirt stadium tracks (forward and reverse Loop 2) plus Quick Race.
- 5-stat Speed Shop upgrades with automatic local save and best lap tracking.
- Auto-accelerate with Left/Right or Virtual Wheel steering, Nitro, Brake/Drift, and haptics.
```

---

## 2. Listing Metadata & Category

| Field | Value |
|---|---|
| **App Name** | `Dirt Thunder` |
| **Package ID** | `com.happypuppy.dirtthunder` |
| **CI/CD Alias (`cicd/apps.json`)** | `dirtthunder` |
| **App / Game** | `Game` |
| **Primary Category** | `Racing` |
| **Suggested Play Tags** | `Racing`, `Off-road`, `Arcade`, `Single player`, `Offline` |
| **Orientation** | `sensorLandscape` |
| **Price / Monetization** | Free, no ads, no in-app purchases |
| **Contact Email** | `happypuppydev@gmail.com` |
| **Website / Source Repo** | `https://github.com/guyguy2/DirtThunder` *(pending GitHub repo creation in `#366`)* |
| **Privacy Policy URL (target)** | `https://guyguy2.github.io/DirtThunder/privacy.html` *(pending GitHub Pages publish in `#366`)* |

---

## 3. Google Play Data Safety Answers

Verified against `app/src/main/AndroidManifest.xml`, `app/build.gradle.kts`, and `app/src/main/java/com/happypuppy/dirtthunder/data/SaveRepository.kt`:

| Play Console Prompt | Answer | Basis in Codebase |
|---|---|---|
| Does your app collect or share any of the required user data types? | **No** | Per Play Data Safety policy, "collect" means transmitting data off-device. `AndroidManifest.xml` declares zero `INTERNET` and zero `ACCESS_NETWORK_STATE` permissions; `build.gradle.kts` bundles zero ad, analytics, telemetry, or crash SDKs (only `androidx.core:core-splashscreen:1.2.0` and `com.badlogicgames.gdx:gdx*:1.14.2`). |
| Is all user data encrypted in transit? | *(N/A - no data collected)* | No data leaves the device. |
| Can users request data deletion? | *(N/A - no account or server data)* | Users can reset all local progress in-game (`Settings -> Reset Save Data`), clear app storage, or uninstall. |
| Privacy policy URL | `https://guyguy2.github.io/DirtThunder/privacy.html` | Drafted in `docs/privacy.html`; must be live over HTTPS before Play submission (`#366`). |

### Declared Permissions & Features (`app/src/main/AndroidManifest.xml`)

| Declaration | Required | Purpose |
|---|---|---|
| `android.permission.VIBRATE` | Install | Optional haptic feedback during impacts, nitro bursts, and UI taps (toggleable in Settings). |
| `android:glEsVersion="0x00020000"` | Hardware feature | Local OpenGL ES 2.0 rendering for the 3D floodlit stadium scene. |

Explicitly **not** declared: `INTERNET`, `ACCESS_NETWORK_STATE`, `ACCESS_COARSE_LOCATION`, `ACCESS_FINE_LOCATION`, storage, camera, microphone, or contacts permissions.

---

## 4. Local Storage Audit (`SaveRepository.kt`)

All persisted data lives in private Android app preferences under `dirt_thunder_save_v1`:

- **Settings:** `sound_enabled`, `music_enabled`, `haptics_enabled`, `reduced_motion`, `steering_mode` (`BUTTONS` or `WHEEL`).
- **Progress:** `champ_active`, `champ_heat`, `champ_cash`, `champ_nitro`, `upg_speed`, `upg_accel`, `upg_tires`, `upg_shocks`, `highest_track_unlocked`, `champ_pts_0..3`, `championships_won`, `best_championship_points`, `best_lap_0..7`.

`AndroidManifest.xml` keeps `android:allowBackup="true"`, allowing standard Android OS device backup of those non-sensitive local preferences if enabled in the user's system settings. HappyPuppyApps never receives or accesses backups.

---

## 5. IARC Content Rating Notes

Expected result: **Everyone (E) / PEGI 3 / USK 0** (verify exact questionnaire output in Play Console).

- **Violence:** Mild, cartoonish/arcade truck-to-truck bumping and ramp jumps only. No crashes with injury, no weapons, no blood, no realistic destruction, and no human/character harm.
- **Fear / Horror:** None.
- **Sexuality / Nudity:** None.
- **Language / Profanity:** None.
- **Controlled Substances:** None.
- **Gambling / Simulated Gambling:** None (in-game cash pickups and prize payouts are purely earned by racing and spent on truck upgrades; zero wagering, loot boxes, or real-money value).
- **User-Generated Content / Social / Chat:** None (single-player offline against 3 AI rivals).
- **Location / Personal Info Sharing:** None.
- **Digital Purchases / Ads:** None.

---

## 6. About / Settings Privacy Policy Link Audit (No Code Edited in `#362`)

- **UI wiring:** Both the **Settings** screen (`settings_privacy` in `DirtThunderGdxGame.kt:797`) and the **About** screen (`about_privacy` in `DirtThunderGdxGame.kt:817`) ARE wired to call `bridge.onOpenPrivacyPolicy()`, which invokes `AndroidLauncher.openExternalUrl(getString(R.string.privacy_policy_url))` via `Intent.ACTION_VIEW`.
- **URL mismatch found:**
  - `app/src/main/res/values/strings.xml:5` currently sets `privacy_policy_url` to:
    `https://guyguy2.github.io/happypuppyapps/privacy-policy.html`
  - `app/src/main/java/com/happypuppy/dirtthunder/PlatformBridge.kt:16` has the same default fallback URL:
    `https://guyguy2.github.io/happypuppyapps/privacy-policy.html`
  - Sibling HappyPuppyApps games (`BastionSalvo`, `CraterCommand`, `MochiPaws`, `ParachuteRescue`, `PrismCascade`, `SizzleStack`) use the repo-specific URL pattern:
    `https://guyguy2.github.io/<Repo>/privacy.html`
- **Action needed in `#366`:** Once the GitHub repository and GitHub Pages site are created (no git remote is configured yet), update `strings.xml:5` and `PlatformBridge.kt:16` to match the live HTTPS URL (expected: `https://guyguy2.github.io/DirtThunder/privacy.html`), and update the GitHub links in `docs/privacy.html` if a different repo name is chosen.

### Doc Consistency Note (For Follow-Up)

`README.md` and `docs/GAME_BRIEF.md` still list earlier placeholder track names (*Clay Bowl*, *Switchback Pit*, *Split Gulch*, *Mud Basin*, *Double Cross*, *Mound Run*, *Canyon Bend*, *Thunder Dome*). The listing copy above uses the actual shipped track names from `sim/TrackCatalog.kt`: *Canyon Blaster*, *Mesa Switchback*, *Forked Gulch*, *Swamp Basin*, *Crossfire 8*, *Roller Ridge*, *Hairpin Pass*, and *Apex Dome*.

---

## 7. Pre-Ship Checklist

- [x] `docs/privacy.html` drafted (effective date `2026-12-30`, responsive light/dark, zero data collected/shared, `com.happypuppy.dirtthunder`, `happypuppydev@gmail.com`).
- [x] `docs/play-release-prep.md` drafted (title, short/full descriptions, `1.0.0` release notes, Data Safety, IARC, category/tags).
- [x] `docs/store-assets/icon_512.png` ready (`512x512`, 8-bit RGB PNG, opaque).
- [ ] **`#364` - Feature graphic:** Create `docs/store-assets/feature_graphic_1024x500.png` (`1024x500` opaque PNG with Happy Puppy mascot in 16:9 safe zone per `docs/happypuppy-play-store-standard.md`).
- [ ] **`#364` - Refresh screenshots:** Re-capture gameplay and UI screenshots into canonical `phone_01_*.png` .. `phone_08_*.png` naming. Existing captures in `docs/store-assets/` (`about.png`, `jump_nitro.png`, `paused_after_bg.png`, `quick_race.png`, `race_action.png`, `settings.png`, `title.png`) are from `2026-12-29 22:12`, before commit `a471149` (`2026-12-30 00:55`, 3D stadium rendering).
- [ ] **`#364` / prep - Canonical `docs/store-assets/` text files:** Write `store_listing.md`, `short_desc.txt`, `full_desc.txt`, and `release_notes.txt` and pass `python3 /Users/guy/dev/android/scripts/play-store-sync.py validate dirtthunder`.
- [ ] **`#366` - Upload keystore:** Generate `~/.config/android-cicd/keystores/key_dirtThunder.p12` (referenced by `cicd/apps.json`, not yet present on disk) and back it up securely.
- [ ] **`#366` - GitHub repo & GitHub Pages URL:** Add git remote, push repo, publish `docs/privacy.html` over live HTTPS (`https://guyguy2.github.io/DirtThunder/privacy.html`), and verify `HTTP 200`.
- [ ] **`#366` - Update in-game Privacy Policy URL:** Update `app/src/main/res/values/strings.xml` and `PlatformBridge.kt` from `happypuppyapps/privacy-policy.html` to the live repo-specific GitHub Pages URL.
- [ ] **Play Console onboarding:** Create app entry for `com.happypuppy.dirtthunder`, populate `play_app_id` in `cicd/apps.json`, complete Data Safety and IARC forms, and verify `targetSdk >= 36`, R8 stats, and 16 KB ELF alignment before upload.
