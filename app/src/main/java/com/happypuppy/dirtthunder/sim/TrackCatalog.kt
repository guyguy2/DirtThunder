package com.happypuppy.dirtthunder.sim

import kotlin.math.PI

/**
 * All 8 original Dirt Thunder stadium circuits inspired by classic 1989/1991 arcade off-road
 * arenas: edge-to-edge folded lanes, red-and-white barrier walls, conical dirt mounds,
 * washboard log rollers, banked canyon chutes, and colorful pennant flag arches.
 *
 * Each track is drivable forward in Loop 1 and reversed in Loop 2 = 16 Championship heats.
 * All geometry stays inside the safe playable frame (x in [76..884], y in [68..468])
 * so the Option A HUD bar and corner touch controls never obscure racing lines.
 */
object TrackCatalog {

    val definitions: List<TrackDefinition> = listOf(
        // 1. Canyon Blaster - Directly inspired by the classic diagonal-chute canyon & twin mound bowls.
        //    Start/finish on left straight heading UP with starter booth, left dirt mound cluster,
        //    3 overhanging pennant arches spanning the diagonal canyon, right washboard rollers,
        //    and banked bottom-right jump ramp.
        TrackDefinition(
            index = 0,
            name = "CANYON BLASTER",
            subtitle = "Diagonal canyon chute, mound bowls & jump crossover",
            difficulty = "EASY",
            halfWidth = 42f,
            isFigure8 = true,
            controlPoints = listOf(
                Vec2f(138f, 265f), // Start/finish heading UP long left straight
                Vec2f(138f, 385f),
                Vec2f(192f, 428f), // Sweeping top-left bowl around mound cluster
                Vec2f(338f, 426f),
                Vec2f(426f, 358f),
                Vec2f(490f, 270f), // Central diagonal canyon crossover
                Vec2f(560f, 168f),
                Vec2f(668f, 118f), // Bottom-right banked jump straight
                Vec2f(808f, 132f),
                Vec2f(828f, 250f), // Far-right washboard roller lane
                Vec2f(812f, 386f), // Upper-right sweeping curve
                Vec2f(712f, 424f),
                Vec2f(592f, 412f), // Enters top mouth of diagonal canyon
                Vec2f(542f, 344f),
                Vec2f(490f, 270f), // Center canyon X-crossing
                Vec2f(428f, 174f),
                Vec2f(350f, 116f),
                Vec2f(198f, 116f),
                Vec2f(140f, 152f),
            ),
            mudPits = listOf(
                MudPitDef(x = 266f, y = 116f, rx = 34f, ry = 18f, angleRad = 0f),
                MudPitDef(x = 768f, y = 408f, rx = 28f, ry = 18f, angleRad = -0.35f),
            ),
            waterPools = listOf(
                WaterPoolDef(x = 262f, y = 427f, rx = 30f, ry = 18f, angleRad = 0f),
            ),
            moguls = listOf(
                MogulStripDef(x = 828f, y = 252f, halfLen = 46f, halfWidth = 24f, angleRad = (PI / 2.0).toFloat()),
                MogulStripDef(x = 658f, y = 422f, halfLen = 30f, halfWidth = 20f, angleRad = PI.toFloat()),
            ),
            ramps = listOf(
                JumpRampDef(x = 678f, y = 118f, halfLen = 22f, halfWidth = 28f, launchAngleRad = 0.06f, power = 1.05f),
                JumpRampDef(x = 428f, y = 352f, halfLen = 19f, halfWidth = 24f, launchAngleRad = -0.92f, power = 1.15f),
                JumpRampDef(x = 538f, y = 338f, halfLen = 19f, halfWidth = 24f, launchAngleRad = -2.22f, power = 1.15f),
            ),
            tireStacks = listOf(
                TireStackDef(266f, 212f, 12f),
                TireStackDef(702f, 342f, 12f),
                TireStackDef(490f, 404f, 12f),
            ),
            dirtMounds = listOf(
                // Iconic left bowl conical mound cluster
                DirtMoundDef(258f, 298f, 36f, 30f),
                DirtMoundDef(308f, 326f, 26f, 24f),
                DirtMoundDef(302f, 252f, 24f, 22f),
                DirtMoundDef(226f, 336f, 20f, 18f),
                // Right bowl inner mounds
                DirtMoundDef(688f, 282f, 32f, 28f),
                DirtMoundDef(728f, 212f, 26f, 22f),
                // Bottom center divider cone
                DirtMoundDef(492f, 134f, 20f, 18f),
            ),
            bannerArches = listOf(
                BannerArchDef(x = 532f, y = 356f, halfSpan = 42f, angleRad = 0f),
                BannerArchDef(x = 490f, y = 270f, halfSpan = 52f, angleRad = 0f),
                BannerArchDef(x = 448f, y = 180f, halfSpan = 42f, angleRad = 0f),
            ),
            guardrails = listOf(
                GuardrailDef(202f, 178f, 336f, 178f),
                GuardrailDef(202f, 372f, 326f, 372f),
                GuardrailDef(638f, 184f, 756f, 184f),
                GuardrailDef(642f, 362f, 742f, 362f),
            ),
            starterBooth = Vec2f(84f, 264f),
            pickupAnchors = listOf(
                Vec2f(490f, 270f),
                Vec2f(675f, 118f),
                Vec2f(828f, 252f),
                Vec2f(138f, 325f),
                Vec2f(264f, 426f),
            ),
        ),

        // 2. Mesa Switchback - Wide S-bend loop guarding a central mud basin & twin mounds
        TrackDefinition(
            index = 1,
            name = "MESA SWITCHBACK",
            subtitle = "Sweeping S-bends around a flooded central mud pit",
            difficulty = "EASY",
            halfWidth = 42f,
            controlPoints = listOf(
                Vec2f(480f, 118f),
                Vec2f(755f, 122f),
                Vec2f(830f, 215f),
                Vec2f(780f, 392f),
                Vec2f(635f, 420f),
                Vec2f(558f, 295f),
                Vec2f(478f, 265f),
                Vec2f(388f, 295f),
                Vec2f(328f, 420f),
                Vec2f(176f, 398f),
                Vec2f(134f, 240f),
                Vec2f(212f, 122f),
            ),
            mudPits = listOf(
                MudPitDef(x = 476f, y = 268f, rx = 44f, ry = 26f, angleRad = 0f),
                MudPitDef(x = 795f, y = 335f, rx = 26f, ry = 24f, angleRad = -0.35f),
            ),
            waterPools = listOf(
                WaterPoolDef(x = 166f, y = 345f, rx = 26f, ry = 30f, angleRad = 0.25f),
            ),
            moguls = listOf(
                MogulStripDef(x = 640f, y = 120f, halfLen = 44f, halfWidth = 24f, angleRad = 0f),
                MogulStripDef(x = 272f, y = 120f, halfLen = 30f, halfWidth = 22f, angleRad = 0f),
            ),
            ramps = listOf(
                JumpRampDef(x = 365f, y = 119f, halfLen = 22f, halfWidth = 28f, launchAngleRad = 0f, power = 1.0f),
                JumpRampDef(x = 708f, y = 408f, halfLen = 20f, halfWidth = 26f, launchAngleRad = 2.95f, power = 1.0f),
            ),
            tireStacks = listOf(
                TireStackDef(476f, 196f, 12f),
                TireStackDef(680f, 248f, 12f),
                TireStackDef(268f, 248f, 12f),
            ),
            dirtMounds = listOf(
                DirtMoundDef(262f, 304f, 34f, 28f),
                DirtMoundDef(694f, 304f, 34f, 28f),
                DirtMoundDef(476f, 392f, 32f, 28f),
                DirtMoundDef(426f, 382f, 22f, 20f),
                DirtMoundDef(526f, 382f, 22f, 20f),
            ),
            bannerArches = listOf(
                BannerArchDef(x = 476f, y = 268f, halfSpan = 46f, angleRad = (PI / 2.0).toFloat()),
                BannerArchDef(x = 640f, y = 120f, halfSpan = 46f, angleRad = (PI / 2.0).toFloat()),
            ),
            guardrails = listOf(
                GuardrailDef(220f, 174f, 395f, 174f),
                GuardrailDef(560f, 174f, 735f, 174f),
            ),
            starterBooth = Vec2f(480f, 68f),
            pickupAnchors = listOf(
                Vec2f(476f, 268f),
                Vec2f(822f, 225f),
                Vec2f(245f, 412f),
                Vec2f(665f, 414f),
                Vec2f(178f, 155f),
            ),
        ),

        // 3. Forked Gulch - Twin-lane center split with inner ramp-and-water shortcut
        TrackDefinition(
            index = 2,
            name = "FORKED GULCH",
            subtitle = "Inner ramp-and-water shortcut through central canyon",
            difficulty = "MEDIUM",
            halfWidth = 42f,
            controlPoints = listOf(
                Vec2f(480f, 118f),
                Vec2f(758f, 124f),
                Vec2f(832f, 232f),
                Vec2f(780f, 398f),
                Vec2f(610f, 424f),
                Vec2f(350f, 424f),
                Vec2f(180f, 398f),
                Vec2f(128f, 232f),
                Vec2f(202f, 124f),
            ),
            shortcuts = listOf(
                ShortcutDef(
                    points = listOf(
                        Vec2f(755f, 360f),
                        Vec2f(595f, 282f),
                        Vec2f(480f, 268f),
                        Vec2f(365f, 282f),
                        Vec2f(205f, 360f),
                    ),
                    halfWidth = 28f,
                ),
            ),
            mudPits = listOf(
                MudPitDef(x = 818f, y = 260f, rx = 24f, ry = 34f, angleRad = -0.1f),
                MudPitDef(x = 142f, y = 260f, rx = 24f, ry = 34f, angleRad = 0.1f),
            ),
            waterPools = listOf(
                WaterPoolDef(x = 480f, y = 268f, rx = 46f, ry = 22f, angleRad = 0f),
                WaterPoolDef(x = 480f, y = 424f, rx = 42f, ry = 20f, angleRad = 0f),
            ),
            moguls = listOf(
                MogulStripDef(x = 290f, y = 122f, halfLen = 40f, halfWidth = 24f, angleRad = 0f),
                MogulStripDef(x = 670f, y = 122f, halfLen = 40f, halfWidth = 24f, angleRad = 0f),
            ),
            ramps = listOf(
                JumpRampDef(x = 576f, y = 278f, halfLen = 20f, halfWidth = 22f, launchAngleRad = PI.toFloat(), power = 1.15f, flipWhenReversed = false),
                JumpRampDef(x = 384f, y = 278f, halfLen = 20f, halfWidth = 22f, launchAngleRad = 0f, power = 1.15f, flipWhenReversed = false),
                JumpRampDef(x = 548f, y = 120f, halfLen = 22f, halfWidth = 28f, launchAngleRad = 0f, power = 1.0f),
            ),
            tireStacks = listOf(
                TireStackDef(480f, 196f, 12f),
                TireStackDef(322f, 206f, 12f),
                TireStackDef(638f, 206f, 12f),
            ),
            dirtMounds = listOf(
                DirtMoundDef(480f, 348f, 32f, 28f),
                DirtMoundDef(356f, 354f, 24f, 22f),
                DirtMoundDef(604f, 354f, 24f, 22f),
                DirtMoundDef(252f, 214f, 28f, 24f),
                DirtMoundDef(708f, 214f, 28f, 24f),
            ),
            bannerArches = listOf(
                BannerArchDef(x = 480f, y = 268f, halfSpan = 34f, angleRad = (PI / 2.0).toFloat()),
                BannerArchDef(x = 480f, y = 424f, halfSpan = 46f, angleRad = (PI / 2.0).toFloat()),
            ),
            guardrails = listOf(
                GuardrailDef(380f, 174f, 580f, 174f),
                GuardrailDef(390f, 372f, 570f, 372f),
            ),
            starterBooth = Vec2f(480f, 68f),
            pickupAnchors = listOf(
                Vec2f(480f, 268f),
                Vec2f(480f, 424f),
                Vec2f(822f, 230f),
                Vec2f(138f, 235f),
                Vec2f(648f, 122f),
            ),
        ),

        // 4. Swamp Basin - Deep mud hairpins & flooded corner exits framed by tight striped walls
        TrackDefinition(
            index = 3,
            name = "SWAMP BASIN",
            subtitle = "Twin flooded mud hairpins test Tires and Accel",
            difficulty = "MEDIUM",
            halfWidth = 41f,
            controlPoints = listOf(
                Vec2f(460f, 118f),
                Vec2f(762f, 124f),
                Vec2f(830f, 210f),
                Vec2f(772f, 286f),
                Vec2f(585f, 272f),
                Vec2f(562f, 392f),
                Vec2f(430f, 424f),
                Vec2f(198f, 412f),
                Vec2f(134f, 315f),
                Vec2f(148f, 192f),
                Vec2f(245f, 122f),
            ),
            mudPits = listOf(
                MudPitDef(x = 778f, y = 248f, rx = 38f, ry = 32f, angleRad = 0.25f),
                MudPitDef(x = 496f, y = 408f, rx = 44f, ry = 26f, angleRad = -0.25f),
                MudPitDef(x = 148f, y = 270f, rx = 28f, ry = 36f, angleRad = 0.1f),
            ),
            waterPools = listOf(
                WaterPoolDef(x = 305f, y = 418f, rx = 40f, ry = 22f, angleRad = 0.05f),
                WaterPoolDef(x = 690f, y = 122f, rx = 32f, ry = 18f, angleRad = 0f),
            ),
            moguls = listOf(
                MogulStripDef(x = 656f, y = 276f, halfLen = 40f, halfWidth = 22f, angleRad = PI.toFloat()),
            ),
            ramps = listOf(
                JumpRampDef(x = 602f, y = 120f, halfLen = 22f, halfWidth = 28f, launchAngleRad = 0f, power = 1.05f),
                JumpRampDef(x = 236f, y = 414f, halfLen = 20f, halfWidth = 26f, launchAngleRad = PI.toFloat(), power = 1.0f),
            ),
            tireStacks = listOf(
                TireStackDef(668f, 198f, 12f),
                TireStackDef(465f, 315f, 12f),
                TireStackDef(295f, 248f, 12f),
            ),
            dirtMounds = listOf(
                DirtMoundDef(718f, 378f, 38f, 30f),
                DirtMoundDef(642f, 368f, 24f, 22f),
                DirtMoundDef(352f, 242f, 36f, 28f),
                DirtMoundDef(422f, 228f, 24f, 22f),
                DirtMoundDef(258f, 312f, 26f, 24f),
            ),
            bannerArches = listOf(
                BannerArchDef(x = 656f, y = 276f, halfSpan = 45f, angleRad = (PI / 2.0).toFloat()),
                BannerArchDef(x = 305f, y = 418f, halfSpan = 45f, angleRad = (PI / 2.0).toFloat()),
            ),
            guardrails = listOf(
                GuardrailDef(605f, 174f, 735f, 174f),
                GuardrailDef(245f, 174f, 445f, 174f),
            ),
            starterBooth = Vec2f(460f, 68f),
            pickupAnchors = listOf(
                Vec2f(822f, 210f),
                Vec2f(474f, 412f),
                Vec2f(282f, 418f),
                Vec2f(144f, 245f),
                Vec2f(636f, 122f),
            ),
        ),

        // 5. Crossfire 8 - Dedicated classic high-speed arcade Figure-8 arena (start line on clean bottom lobe!)
        TrackDefinition(
            index = 4,
            name = "CROSSFIRE 8",
            subtitle = "Pure Figure-8 crossover with traffic-vaulting ramps",
            difficulty = "MED-HARD",
            halfWidth = 42f,
            isFigure8 = true,
            controlPoints = listOf(
                Vec2f(260f, 126f), // Start/finish cleanly on bottom-left straightaway!
                Vec2f(355f, 134f),
                Vec2f(480f, 270f), // Center X-crossing
                Vec2f(615f, 404f),
                Vec2f(782f, 404f),
                Vec2f(832f, 270f),
                Vec2f(782f, 130f),
                Vec2f(615f, 128f),
                Vec2f(480f, 270f), // Center X-crossing
                Vec2f(345f, 404f),
                Vec2f(178f, 404f),
                Vec2f(128f, 270f),
                Vec2f(178f, 130f),
            ),
            mudPits = listOf(
                MudPitDef(x = 805f, y = 270f, rx = 24f, ry = 38f, angleRad = 0f),
                MudPitDef(x = 155f, y = 270f, rx = 24f, ry = 38f, angleRad = 0f),
            ),
            waterPools = listOf(
                WaterPoolDef(x = 700f, y = 129f, rx = 34f, ry = 20f, angleRad = 0f),
                WaterPoolDef(x = 260f, y = 404f, rx = 34f, ry = 20f, angleRad = 0f),
            ),
            moguls = listOf(
                MogulStripDef(x = 700f, y = 404f, halfLen = 40f, halfWidth = 22f, angleRad = 0f),
            ),
            ramps = listOf(
                JumpRampDef(x = 412f, y = 202f, halfLen = 20f, halfWidth = 26f, launchAngleRad = 0.78f, power = 1.22f),
                JumpRampDef(x = 548f, y = 202f, halfLen = 20f, halfWidth = 26f, launchAngleRad = 2.36f, power = 1.22f),
            ),
            tireStacks = listOf(
                TireStackDef(638f, 270f, 12f),
                TireStackDef(322f, 270f, 12f),
                TireStackDef(480f, 398f, 12f),
                TireStackDef(480f, 138f, 12f),
            ),
            dirtMounds = listOf(
                DirtMoundDef(262f, 270f, 38f, 30f),
                DirtMoundDef(216f, 316f, 22f, 20f),
                DirtMoundDef(698f, 270f, 38f, 30f),
                DirtMoundDef(744f, 224f, 22f, 20f),
                DirtMoundDef(480f, 434f, 22f, 18f),
            ),
            bannerArches = listOf(
                BannerArchDef(x = 480f, y = 270f, halfSpan = 54f, angleRad = 0f),
                BannerArchDef(x = 700f, y = 404f, halfSpan = 46f, angleRad = (PI / 2.0).toFloat()),
            ),
            guardrails = listOf(
                GuardrailDef(435f, 80f, 525f, 80f),
                GuardrailDef(435f, 456f, 525f, 456f),
            ),
            starterBooth = Vec2f(260f, 74f),
            pickupAnchors = listOf(
                Vec2f(480f, 270f),
                Vec2f(815f, 270f),
                Vec2f(145f, 270f),
                Vec2f(700f, 404f),
                Vec2f(260f, 126f),
            ),
        ),

        // 6. Roller Ridge - Diagonal stadium tabletop circuit packed with washboard log rollers & jumps
        //    (Distinct tilted diagonal-oval silhouette with bottom-right stepped chicane!)
        TrackDefinition(
            index = 5,
            name = "ROLLER RIDGE",
            subtitle = "Diagonal tabletop straight and 4 washboard roller fields",
            difficulty = "HARD",
            halfWidth = 42f,
            controlPoints = listOf(
                Vec2f(310f, 118f),
                Vec2f(530f, 118f),
                Vec2f(585f, 220f),
                Vec2f(765f, 165f),
                Vec2f(832f, 245f),
                Vec2f(812f, 385f),
                Vec2f(668f, 424f),
                Vec2f(480f, 422f),
                Vec2f(290f, 395f),
                Vec2f(212f, 310f),
                Vec2f(138f, 290f),
                Vec2f(134f, 165f),
            ),
            mudPits = listOf(
                MudPitDef(x = 582f, y = 218f, rx = 30f, ry = 20f, angleRad = -0.35f),
            ),
            waterPools = listOf(
                WaterPoolDef(x = 768f, y = 408f, rx = 32f, ry = 18f, angleRad = -0.35f),
            ),
            moguls = listOf(
                MogulStripDef(x = 420f, y = 118f, halfLen = 46f, halfWidth = 24f, angleRad = 0f),
                MogulStripDef(x = 824f, y = 315f, halfLen = 44f, halfWidth = 24f, angleRad = (PI / 2.0).toFloat()),
                MogulStripDef(x = 650f, y = 424f, halfLen = 46f, halfWidth = 24f, angleRad = PI.toFloat()),
                MogulStripDef(x = 136f, y = 225f, halfLen = 40f, halfWidth = 24f, angleRad = (-PI / 2.0).toFloat()),
            ),
            ramps = listOf(
                JumpRampDef(x = 540f, y = 422f, halfLen = 20f, halfWidth = 28f, launchAngleRad = PI.toFloat(), power = 1.15f),
                JumpRampDef(x = 395f, y = 414f, halfLen = 20f, halfWidth = 28f, launchAngleRad = 3.00f, power = 1.15f),
                JumpRampDef(x = 710f, y = 180f, halfLen = 20f, halfWidth = 26f, launchAngleRad = -0.25f, power = 1.05f),
            ),
            tireStacks = listOf(
                TireStackDef(465f, 255f, 12f),
                TireStackDef(335f, 255f, 12f),
                TireStackDef(685f, 290f, 12f),
            ),
            dirtMounds = listOf(
                DirtMoundDef(400f, 286f, 38f, 32f),
                DirtMoundDef(330f, 224f, 22f, 20f),
                DirtMoundDef(470f, 318f, 24f, 22f),
                DirtMoundDef(685f, 300f, 36f, 30f),
                DirtMoundDef(220f, 404f, 30f, 26f),
                DirtMoundDef(678f, 118f, 24f, 22f),
            ),
            bannerArches = listOf(
                BannerArchDef(x = 468f, y = 422f, halfSpan = 46f, angleRad = (PI / 2.0).toFloat()),
                BannerArchDef(x = 824f, y = 315f, halfSpan = 46f, angleRad = 0f),
            ),
            guardrails = listOf(
                GuardrailDef(280f, 174f, 480f, 174f),
                GuardrailDef(435f, 364f, 680f, 364f),
            ),
            starterBooth = Vec2f(310f, 68f),
            pickupAnchors = listOf(
                Vec2f(420f, 118f),
                Vec2f(824f, 315f),
                Vec2f(540f, 422f),
                Vec2f(290f, 395f),
                Vec2f(136f, 225f),
            ),
        ),

        // 7. Hairpin Pass - Tight 3-tier switchback labyrinth lined with red/white walls & guardrails
        TrackDefinition(
            index = 6,
            name = "HAIRPIN PASS",
            subtitle = "Switchback barrier labyrinth rewards Brake-Drift lines",
            difficulty = "HARD",
            halfWidth = 39f,
            controlPoints = listOf(
                Vec2f(468f, 116f),
                Vec2f(774f, 122f),
                Vec2f(832f, 195f),
                Vec2f(762f, 258f),
                Vec2f(602f, 244f),
                Vec2f(582f, 326f),
                Vec2f(774f, 358f),
                Vec2f(726f, 424f),
                Vec2f(478f, 418f),
                Vec2f(374f, 314f),
                Vec2f(262f, 414f),
                Vec2f(142f, 384f),
                Vec2f(138f, 222f),
                Vec2f(232f, 124f),
            ),
            mudPits = listOf(
                MudPitDef(x = 640f, y = 248f, rx = 34f, ry = 22f, angleRad = 0f),
                MudPitDef(x = 374f, y = 324f, rx = 30f, ry = 24f, angleRad = 0.3f),
            ),
            waterPools = listOf(
                WaterPoolDef(x = 744f, y = 394f, rx = 34f, ry = 22f, angleRad = -0.35f),
                WaterPoolDef(x = 152f, y = 304f, rx = 24f, ry = 36f, angleRad = 0f),
            ),
            moguls = listOf(
                MogulStripDef(x = 296f, y = 118f, halfLen = 38f, halfWidth = 22f, angleRad = 0f),
                MogulStripDef(x = 582f, y = 420f, halfLen = 38f, halfWidth = 22f, angleRad = PI.toFloat()),
            ),
            ramps = listOf(
                JumpRampDef(x = 626f, y = 120f, halfLen = 22f, halfWidth = 26f, launchAngleRad = 0f, power = 1.05f),
                JumpRampDef(x = 142f, y = 244f, halfLen = 20f, halfWidth = 24f, launchAngleRad = (-PI / 2.0).toFloat(), power = 1.0f),
            ),
            tireStacks = listOf(
                TireStackDef(706f, 188f, 12f),
                TireStackDef(498f, 260f, 12f),
                TireStackDef(262f, 255f, 12f),
            ),
            dirtMounds = listOf(
                DirtMoundDef(258f, 290f, 34f, 28f),
                DirtMoundDef(236f, 204f, 24f, 20f),
                DirtMoundDef(484f, 212f, 30f, 26f),
                DirtMoundDef(718f, 298f, 22f, 20f),
                DirtMoundDef(374f, 418f, 22f, 18f),
            ),
            bannerArches = listOf(
                BannerArchDef(x = 582f, y = 420f, halfSpan = 42f, angleRad = (PI / 2.0).toFloat()),
                BannerArchDef(x = 640f, y = 248f, halfSpan = 42f, angleRad = (PI / 2.0).toFloat()),
                BannerArchDef(x = 296f, y = 118f, halfSpan = 42f, angleRad = (PI / 2.0).toFloat()),
            ),
            guardrails = listOf(
                GuardrailDef(605f, 178f, 745f, 178f),
                GuardrailDef(625f, 296f, 765f, 296f),
                GuardrailDef(245f, 174f, 430f, 174f),
            ),
            starterBooth = Vec2f(468f, 68f),
            pickupAnchors = listOf(
                Vec2f(822f, 195f),
                Vec2f(640f, 248f),
                Vec2f(734f, 398f),
                Vec2f(232f, 408f),
                Vec2f(148f, 265f),
            ),
        ),

        // 8. Apex Dome - Grand finale twin-wing stadium circuit with central vertical jump chute!
        //    (Completely distinct from Track 1 & Track 5: huge outer sweep + dual center shortcut spine!)
        TrackDefinition(
            index = 7,
            name = "APEX DOME",
            subtitle = "Twin-wing finale with high-risk central jump spine",
            difficulty = "EXPERT",
            halfWidth = 40f,
            controlPoints = listOf(
                Vec2f(480f, 118f), // Start/finish on bottom straight heading RIGHT
                Vec2f(765f, 120f),
                Vec2f(832f, 198f),
                Vec2f(822f, 378f),
                Vec2f(715f, 424f),
                Vec2f(595f, 412f),
                Vec2f(565f, 275f), // Right canyon wall down toward bottom
                Vec2f(480f, 222f),
                Vec2f(395f, 275f), // Left canyon wall back up toward top
                Vec2f(365f, 412f),
                Vec2f(245f, 424f),
                Vec2f(138f, 378f),
                Vec2f(128f, 198f),
                Vec2f(195f, 120f),
            ),
            shortcuts = listOf(
                // Bold straight top bridge cutting across the central canyon gap!
                ShortcutDef(
                    points = listOf(
                        Vec2f(620f, 416f),
                        Vec2f(480f, 424f),
                        Vec2f(340f, 416f),
                    ),
                    halfWidth = 28f,
                ),
            ),
            mudPits = listOf(
                MudPitDef(x = 824f, y = 278f, rx = 24f, ry = 38f, angleRad = 0f),
                MudPitDef(x = 136f, y = 278f, rx = 24f, ry = 38f, angleRad = 0f),
                MudPitDef(x = 480f, y = 224f, rx = 34f, ry = 20f, angleRad = 0f),
            ),
            waterPools = listOf(
                WaterPoolDef(x = 710f, y = 422f, rx = 34f, ry = 20f, angleRad = 0f),
                WaterPoolDef(x = 250f, y = 422f, rx = 34f, ry = 20f, angleRad = 0f),
            ),
            moguls = listOf(
                MogulStripDef(x = 678f, y = 120f, halfLen = 40f, halfWidth = 22f, angleRad = 0f),
                MogulStripDef(x = 282f, y = 120f, halfLen = 40f, halfWidth = 22f, angleRad = 0f),
            ),
            ramps = listOf(
                JumpRampDef(x = 590f, y = 120f, halfLen = 22f, halfWidth = 26f, launchAngleRad = 0f, power = 1.15f),
                JumpRampDef(x = 564f, y = 340f, halfLen = 20f, halfWidth = 24f, launchAngleRad = (-PI / 2.0).toFloat(), power = 1.1f),
                JumpRampDef(x = 396f, y = 340f, halfLen = 20f, halfWidth = 24f, launchAngleRad = (PI / 2.0).toFloat(), power = 1.1f),
                JumpRampDef(x = 480f, y = 424f, halfLen = 20f, halfWidth = 24f, launchAngleRad = PI.toFloat(), power = 1.2f),
            ),
            tireStacks = listOf(
                TireStackDef(630f, 270f, 12f),
                TireStackDef(330f, 270f, 12f),
            ),
            dirtMounds = listOf(
                DirtMoundDef(258f, 290f, 36f, 30f),
                DirtMoundDef(228f, 224f, 24f, 20f),
                DirtMoundDef(702f, 290f, 36f, 30f),
                DirtMoundDef(732f, 224f, 24f, 20f),
                DirtMoundDef(480f, 336f, 30f, 28f),
            ),
            bannerArches = listOf(
                BannerArchDef(x = 565f, y = 278f, halfSpan = 42f, angleRad = 0f),
                BannerArchDef(x = 395f, y = 278f, halfSpan = 42f, angleRad = 0f),
                BannerArchDef(x = 480f, y = 424f, halfSpan = 34f, angleRad = (PI / 2.0).toFloat()),
            ),
            guardrails = listOf(
                GuardrailDef(215f, 174f, 395f, 174f),
                GuardrailDef(565f, 174f, 745f, 174f),
            ),
            starterBooth = Vec2f(480f, 68f),
            pickupAnchors = listOf(
                Vec2f(480f, 224f),
                Vec2f(480f, 424f),
                Vec2f(824f, 278f),
                Vec2f(136f, 278f),
                Vec2f(678f, 120f),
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
