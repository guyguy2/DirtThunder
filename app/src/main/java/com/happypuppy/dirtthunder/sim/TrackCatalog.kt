package com.happypuppy.dirtthunder.sim

import kotlin.math.PI

/**
 * All 8 original Dirt Thunder stadium circuits (each drivable forward in Loop 1
 * and reversed in Loop 2 = 16 Championship heats).
 *
 * All geometry sits cleanly inside the playable safe arena (x in [115..845], y in [105..428])
 * so the top Option A HUD bar and bottom corner touch controls never obscure racing lines.
 */
object TrackCatalog {

    val definitions: List<TrackDefinition> = listOf(
        // 1. Clay Bowl - Classic kidney oval with gentle top chicane, 1 front jump, 2 moguls, 1 puddle
        TrackDefinition(
            index = 0,
            name = "CLAY BOWL",
            subtitle = "Wide floodlit oval with front-straight jump",
            difficulty = "EASY",
            halfWidth = 46f,
            controlPoints = listOf(
                Vec2f(480f, 128f),
                Vec2f(715f, 134f),
                Vec2f(815f, 225f),
                Vec2f(790f, 355f),
                Vec2f(640f, 408f),
                Vec2f(480f, 368f),
                Vec2f(315f, 408f),
                Vec2f(165f, 350f),
                Vec2f(145f, 225f),
                Vec2f(245f, 134f),
            ),
            mudPits = listOf(
                MudPitDef(x = 480f, y = 398f, rx = 38f, ry = 18f, angleRad = 0f),
            ),
            waterPools = listOf(
                WaterPoolDef(x = 815f, y = 278f, rx = 24f, ry = 36f, angleRad = -0.15f),
            ),
            moguls = listOf(
                MogulStripDef(x = 290f, y = 402f, halfLen = 36f, halfWidth = 22f, angleRad = 0.08f),
                MogulStripDef(x = 670f, y = 400f, halfLen = 36f, halfWidth = 22f, angleRad = -0.12f),
            ),
            ramps = listOf(
                JumpRampDef(x = 620f, y = 132f, halfLen = 22f, halfWidth = 30f, launchAngleRad = 0f, power = 1.0f),
            ),
            tireStacks = listOf(
                TireStackDef(480f, 315f, 13f),
                TireStackDef(260f, 250f, 13f),
                TireStackDef(700f, 250f, 13f),
            ),
            pickupAnchors = listOf(
                Vec2f(640f, 404f),
                Vec2f(310f, 404f),
                Vec2f(795f, 250f),
                Vec2f(160f, 250f),
                Vec2f(695f, 134f),
            ),
        ),

        // 2. Switchback Pit - Rounded S-bend loop with wide bottom hairpin and central mud bog
        TrackDefinition(
            index = 1,
            name = "SWITCHBACK PIT",
            subtitle = "Sweeping S-bends guarding a central mud pit",
            difficulty = "EASY",
            halfWidth = 44f,
            controlPoints = listOf(
                Vec2f(480f, 126f),
                Vec2f(740f, 136f),
                Vec2f(815f, 240f),
                Vec2f(735f, 388f),
                Vec2f(595f, 395f),
                Vec2f(510f, 275f),
                Vec2f(385f, 265f),
                Vec2f(320f, 398f),
                Vec2f(175f, 378f),
                Vec2f(148f, 232f),
                Vec2f(240f, 134f),
            ),
            mudPits = listOf(
                MudPitDef(x = 455f, y = 272f, rx = 44f, ry = 26f, angleRad = 0.08f),
                MudPitDef(x = 760f, y = 345f, rx = 28f, ry = 22f, angleRad = -0.4f),
            ),
            waterPools = listOf(
                WaterPoolDef(x = 175f, y = 335f, rx = 24f, ry = 30f, angleRad = 0.25f),
            ),
            moguls = listOf(
                MogulStripDef(x = 640f, y = 132f, halfLen = 40f, halfWidth = 24f, angleRad = 0.04f),
            ),
            ramps = listOf(
                JumpRampDef(x = 340f, y = 130f, halfLen = 22f, halfWidth = 28f, launchAngleRad = 0f, power = 1.0f),
                JumpRampDef(x = 665f, y = 396f, halfLen = 20f, halfWidth = 26f, launchAngleRad = PI.toFloat(), power = 0.95f),
            ),
            tireStacks = listOf(
                TireStackDef(450f, 200f, 13f),
                TireStackDef(635f, 250f, 13f),
                TireStackDef(260f, 255f, 13f),
            ),
            pickupAnchors = listOf(
                Vec2f(455f, 272f),
                Vec2f(805f, 240f),
                Vec2f(250f, 390f),
                Vec2f(640f, 396f),
                Vec2f(210f, 165f),
            ),
        ),

        // 3. Split Gulch - Oval with twin-lane mid-track inner shortcut over ramp + water trap
        TrackDefinition(
            index = 2,
            name = "SPLIT GULCH",
            subtitle = "Risky inner ramp-and-water shortcut for big cash",
            difficulty = "MEDIUM",
            halfWidth = 44f,
            controlPoints = listOf(
                Vec2f(480f, 126f),
                Vec2f(735f, 134f),
                Vec2f(820f, 240f),
                Vec2f(755f, 388f),
                Vec2f(595f, 412f),
                Vec2f(365f, 412f),
                Vec2f(200f, 388f),
                Vec2f(142f, 240f),
                Vec2f(225f, 134f),
            ),
            shortcuts = listOf(
                // Inner risky cut connecting top-right bend straight through center to top-left
                ShortcutDef(
                    points = listOf(
                        Vec2f(740f, 350f),
                        Vec2f(585f, 290f),
                        Vec2f(480f, 278f),
                        Vec2f(375f, 290f),
                        Vec2f(220f, 350f),
                    ),
                    halfWidth = 28f,
                ),
            ),
            mudPits = listOf(
                MudPitDef(x = 805f, y = 265f, rx = 24f, ry = 32f, angleRad = -0.15f),
            ),
            waterPools = listOf(
                WaterPoolDef(x = 480f, y = 278f, rx = 44f, ry = 22f, angleRad = 0f),
                WaterPoolDef(x = 480f, y = 412f, rx = 42f, ry = 20f, angleRad = 0f),
            ),
            moguls = listOf(
                MogulStripDef(x = 290f, y = 132f, halfLen = 38f, halfWidth = 24f, angleRad = 0f),
                MogulStripDef(x = 670f, y = 132f, halfLen = 38f, halfWidth = 24f, angleRad = 0f),
            ),
            ramps = listOf(
                JumpRampDef(x = 570f, y = 288f, halfLen = 20f, halfWidth = 22f, launchAngleRad = PI.toFloat(), power = 1.15f),
                JumpRampDef(x = 390f, y = 288f, halfLen = 20f, halfWidth = 22f, launchAngleRad = 0f, power = 1.15f),
                JumpRampDef(x = 545f, y = 128f, halfLen = 22f, halfWidth = 28f, launchAngleRad = 0f, power = 1.0f),
            ),
            tireStacks = listOf(
                TireStackDef(480f, 205f, 13f),
                TireStackDef(335f, 215f, 13f),
                TireStackDef(625f, 215f, 13f),
            ),
            pickupAnchors = listOf(
                Vec2f(480f, 278f), // High-reward shortcut center!
                Vec2f(480f, 412f),
                Vec2f(805f, 235f),
                Vec2f(155f, 240f),
                Vec2f(645f, 132f),
            ),
        ),

        // 4. Mud Basin - Technical L-loop with twin flooded mud hairpins
        TrackDefinition(
            index = 3,
            name = "MUD BASIN",
            subtitle = "Twin flooded hairpins test Tires and Accel",
            difficulty = "MEDIUM",
            halfWidth = 43f,
            controlPoints = listOf(
                Vec2f(460f, 126f),
                Vec2f(755f, 132f),
                Vec2f(822f, 215f),
                Vec2f(760f, 286f),
                Vec2f(575f, 275f),
                Vec2f(555f, 385f),
                Vec2f(430f, 415f),
                Vec2f(210f, 405f),
                Vec2f(144f, 315f),
                Vec2f(158f, 195f),
                Vec2f(255f, 130f),
            ),
            mudPits = listOf(
                MudPitDef(x = 768f, y = 248f, rx = 38f, ry = 32f, angleRad = 0.25f),
                MudPitDef(x = 495f, y = 400f, rx = 44f, ry = 26f, angleRad = -0.25f),
                MudPitDef(x = 160f, y = 270f, rx = 28f, ry = 36f, angleRad = 0.1f),
            ),
            waterPools = listOf(
                WaterPoolDef(x = 305f, y = 408f, rx = 38f, ry = 22f, angleRad = 0.05f),
            ),
            moguls = listOf(
                MogulStripDef(x = 640f, y = 278f, halfLen = 36f, halfWidth = 22f, angleRad = PI.toFloat()),
            ),
            ramps = listOf(
                JumpRampDef(x = 610f, y = 130f, halfLen = 22f, halfWidth = 28f, launchAngleRad = 0f, power = 1.05f),
                JumpRampDef(x = 245f, y = 406f, halfLen = 20f, halfWidth = 26f, launchAngleRad = PI.toFloat(), power = 1.0f),
            ),
            tireStacks = listOf(
                TireStackDef(655f, 206f, 13f),
                TireStackDef(460f, 318f, 13f),
                TireStackDef(305f, 250f, 13f),
            ),
            pickupAnchors = listOf(
                Vec2f(780f, 220f),
                Vec2f(470f, 404f),
                Vec2f(280f, 408f),
                Vec2f(155f, 245f),
                Vec2f(640f, 132f),
            ),
        ),

        // 5. Double Cross - Classic arcade Figure-8 arena with central crossover & flanking jumps!
        TrackDefinition(
            index = 4,
            name = "DOUBLE CROSS",
            subtitle = "Figure-8 dirt crossover with traffic-vaulting ramps",
            difficulty = "MED-HARD",
            halfWidth = 42f,
            isFigure8 = true,
            controlPoints = listOf(
                Vec2f(480f, 268f), // Center crossing NE-bound
                Vec2f(620f, 392f),
                Vec2f(775f, 390f),
                Vec2f(822f, 270f),
                Vec2f(775f, 142f),
                Vec2f(620f, 140f),
                Vec2f(480f, 268f), // Center crossing NW-bound
                Vec2f(340f, 392f),
                Vec2f(185f, 390f),
                Vec2f(138f, 270f),
                Vec2f(185f, 142f),
                Vec2f(340f, 140f),
            ),
            mudPits = listOf(
                MudPitDef(x = 790f, y = 270f, rx = 24f, ry = 36f, angleRad = 0f),
                MudPitDef(x = 170f, y = 270f, rx = 24f, ry = 36f, angleRad = 0f),
            ),
            waterPools = listOf(
                WaterPoolDef(x = 695f, y = 140f, rx = 34f, ry = 20f, angleRad = 0f),
                WaterPoolDef(x = 265f, y = 392f, rx = 34f, ry = 20f, angleRad = 0f),
            ),
            moguls = listOf(
                MogulStripDef(x = 700f, y = 392f, halfLen = 36f, halfWidth = 22f, angleRad = 0f),
                MogulStripDef(x = 260f, y = 140f, halfLen = 36f, halfWidth = 22f, angleRad = 0f),
            ),
            ramps = listOf(
                // Launch ramps right before the figure-8 crossing so trucks can vault over rivals!
                JumpRampDef(x = 415f, y = 206f, halfLen = 20f, halfWidth = 26f, launchAngleRad = 0.72f, power = 1.2f),
                JumpRampDef(x = 545f, y = 206f, halfLen = 20f, halfWidth = 26f, launchAngleRad = 2.42f, power = 1.2f),
            ),
            tireStacks = listOf(
                TireStackDef(685f, 268f, 13f),
                TireStackDef(275f, 268f, 13f),
                TireStackDef(480f, 385f, 13f),
                TireStackDef(480f, 150f, 13f),
            ),
            pickupAnchors = listOf(
                Vec2f(480f, 268f), // Center crossing drama!
                Vec2f(805f, 270f),
                Vec2f(155f, 270f),
                Vec2f(695f, 392f),
                Vec2f(265f, 140f),
            ),
        ),

        // 6. Mound Run - Fast sweeping circuit packed with moguls & triple tabletop jumps
        TrackDefinition(
            index = 5,
            name = "MOUND RUN",
            subtitle = "Washboard mogul fields and triple stadium tabletops",
            difficulty = "HARD",
            halfWidth = 43f,
            controlPoints = listOf(
                Vec2f(480f, 124f),
                Vec2f(750f, 128f),
                Vec2f(826f, 210f),
                Vec2f(820f, 340f),
                Vec2f(735f, 412f),
                Vec2f(555f, 404f),
                Vec2f(480f, 340f),
                Vec2f(405f, 404f),
                Vec2f(225f, 412f),
                Vec2f(140f, 340f),
                Vec2f(138f, 210f),
                Vec2f(215f, 128f),
            ),
            mudPits = listOf(
                MudPitDef(x = 480f, y = 348f, rx = 38f, ry = 22f, angleRad = 0f),
            ),
            waterPools = listOf(
                WaterPoolDef(x = 148f, y = 275f, rx = 22f, ry = 38f, angleRad = 0f),
            ),
            moguls = listOf(
                MogulStripDef(x = 320f, y = 126f, halfLen = 44f, halfWidth = 24f, angleRad = 0f),
                MogulStripDef(x = 640f, y = 126f, halfLen = 44f, halfWidth = 24f, angleRad = 0f),
                MogulStripDef(x = 816f, y = 275f, halfLen = 42f, halfWidth = 24f, angleRad = (PI / 2.0).toFloat()),
                MogulStripDef(x = 290f, y = 410f, halfLen = 44f, halfWidth = 24f, angleRad = PI.toFloat()),
            ),
            ramps = listOf(
                // Triple stadium jumps!
                JumpRampDef(x = 540f, y = 126f, halfLen = 20f, halfWidth = 28f, launchAngleRad = 0f, power = 1.1f),
                JumpRampDef(x = 710f, y = 128f, halfLen = 20f, halfWidth = 28f, launchAngleRad = 0f, power = 1.15f),
                JumpRampDef(x = 650f, y = 410f, halfLen = 20f, halfWidth = 28f, launchAngleRad = PI.toFloat(), power = 1.15f),
                JumpRampDef(x = 215f, y = 128f, halfLen = 20f, halfWidth = 26f, launchAngleRad = 0f, power = 1.05f),
            ),
            tireStacks = listOf(
                TireStackDef(480f, 255f, 13f),
                TireStackDef(290f, 255f, 13f),
                TireStackDef(670f, 255f, 13f),
            ),
            pickupAnchors = listOf(
                Vec2f(625f, 126f),
                Vec2f(816f, 275f),
                Vec2f(480f, 345f),
                Vec2f(290f, 410f),
                Vec2f(148f, 275f),
            ),
        ),

        // 7. Canyon Bend - Tight switchback maze with banked hairpins & exit water traps
        TrackDefinition(
            index = 6,
            name = "CANYON BEND",
            subtitle = "Tight switchback hairpins reward Brake-Drift control",
            difficulty = "HARD",
            halfWidth = 41f,
            controlPoints = listOf(
                Vec2f(470f, 124f),
                Vec2f(770f, 128f),
                Vec2f(825f, 200f),
                Vec2f(755f, 260f),
                Vec2f(605f, 245f),
                Vec2f(585f, 320f),
                Vec2f(765f, 355f),
                Vec2f(720f, 418f),
                Vec2f(480f, 414f),
                Vec2f(375f, 315f),
                Vec2f(265f, 408f),
                Vec2f(152f, 380f),
                Vec2f(148f, 225f),
                Vec2f(240f, 130f),
            ),
            mudPits = listOf(
                MudPitDef(x = 640f, y = 250f, rx = 34f, ry = 22f, angleRad = 0f),
                MudPitDef(x = 375f, y = 325f, rx = 30f, ry = 24f, angleRad = 0.3f),
            ),
            waterPools = listOf(
                WaterPoolDef(x = 740f, y = 390f, rx = 34f, ry = 22f, angleRad = -0.35f),
                WaterPoolDef(x = 162f, y = 305f, rx = 24f, ry = 36f, angleRad = 0f),
            ),
            moguls = listOf(
                MogulStripDef(x = 355f, y = 126f, halfLen = 40f, halfWidth = 22f, angleRad = 0f),
                MogulStripDef(x = 580f, y = 416f, halfLen = 36f, halfWidth = 22f, angleRad = PI.toFloat()),
            ),
            ramps = listOf(
                JumpRampDef(x = 625f, y = 126f, halfLen = 22f, halfWidth = 26f, launchAngleRad = 0f, power = 1.05f),
                JumpRampDef(x = 152f, y = 245f, halfLen = 20f, halfWidth = 24f, launchAngleRad = (-PI / 2.0).toFloat(), power = 1.0f),
            ),
            tireStacks = listOf(
                TireStackDef(705f, 195f, 12f),
                TireStackDef(500f, 260f, 12f),
                TireStackDef(260f, 255f, 12f),
            ),
            pickupAnchors = listOf(
                Vec2f(815f, 200f),
                Vec2f(640f, 252f),
                Vec2f(730f, 396f),
                Vec2f(235f, 402f),
                Vec2f(158f, 265f),
            ),
        ),

        // 8. Thunder Dome - Grand finale dual-split figure-8 + mud/mogul/ramp gauntlet
        TrackDefinition(
            index = 7,
            name = "THUNDER DOME",
            subtitle = "Grand finale figure-8 gauntlet with inner Nitro lane",
            difficulty = "EXPERT",
            halfWidth = 42f,
            isFigure8 = true,
            controlPoints = listOf(
                Vec2f(480f, 270f),
                Vec2f(615f, 398f),
                Vec2f(780f, 400f),
                Vec2f(828f, 272f),
                Vec2f(775f, 134f),
                Vec2f(615f, 132f),
                Vec2f(480f, 270f),
                Vec2f(345f, 398f),
                Vec2f(180f, 400f),
                Vec2f(132f, 272f),
                Vec2f(185f, 134f),
                Vec2f(345f, 132f),
            ),
            shortcuts = listOf(
                // High-speed bottom connector shortcut across the dome
                ShortcutDef(
                    points = listOf(
                        Vec2f(620f, 134f),
                        Vec2f(480f, 126f),
                        Vec2f(340f, 134f),
                    ),
                    halfWidth = 26f,
                ),
            ),
            mudPits = listOf(
                MudPitDef(x = 808f, y = 272f, rx = 26f, ry = 40f, angleRad = 0f),
                MudPitDef(x = 152f, y = 272f, rx = 26f, ry = 40f, angleRad = 0f),
                MudPitDef(x = 480f, y = 128f, rx = 38f, ry = 20f, angleRad = 0f),
            ),
            waterPools = listOf(
                WaterPoolDef(x = 700f, y = 398f, rx = 36f, ry = 22f, angleRad = 0f),
                WaterPoolDef(x = 260f, y = 134f, rx = 36f, ry = 22f, angleRad = 0f),
            ),
            moguls = listOf(
                MogulStripDef(x = 700f, y = 134f, halfLen = 38f, halfWidth = 22f, angleRad = 0f),
                MogulStripDef(x = 260f, y = 398f, halfLen = 38f, halfWidth = 22f, angleRad = 0f),
            ),
            ramps = listOf(
                JumpRampDef(x = 415f, y = 205f, halfLen = 20f, halfWidth = 26f, launchAngleRad = 0.75f, power = 1.25f),
                JumpRampDef(x = 545f, y = 205f, halfLen = 20f, halfWidth = 26f, launchAngleRad = 2.39f, power = 1.25f),
                JumpRampDef(x = 790f, y = 190f, halfLen = 18f, halfWidth = 24f, launchAngleRad = (-PI / 2.0).toFloat(), power = 1.05f),
                JumpRampDef(x = 170f, y = 350f, halfLen = 18f, halfWidth = 24f, launchAngleRad = (PI / 2.0).toFloat(), power = 1.05f),
            ),
            tireStacks = listOf(
                TireStackDef(688f, 272f, 13f),
                TireStackDef(272f, 272f, 13f),
                TireStackDef(480f, 392f, 13f),
            ),
            pickupAnchors = listOf(
                Vec2f(480f, 270f),
                Vec2f(480f, 128f),
                Vec2f(814f, 272f),
                Vec2f(146f, 272f),
                Vec2f(700f, 398f),
            ),
        ),
    )

    private val cache = HashMap<Int, BakedTrack>()

    fun getTrack(trackIndex: Int, reversed: Boolean): BakedTrack {
        val safeIdx = trackIndex.coerceIn(0, definitions.lastIndex)
        val key = safeIdx * 2 + if (reversed) 1 else 0
        return cache.getOrPut(key) {
            BakedTrack.bake(definitions[safeIdx], reversed)
        }
    }

    fun trackForHeat(heatIndexZeroBased: Int): BakedTrack {
        val safeHeat = heatIndexZeroBased.coerceIn(0, Tuning.TOTAL_CHAMPIONSHIP_HEATS - 1)
        val trackIdx = safeHeat % Tuning.TRACK_COUNT
        val reversed = safeHeat >= Tuning.TRACK_COUNT
        return getTrack(trackIdx, reversed)
    }
}
