package com.happypuppy.dirtthunder.render

import com.happypuppy.dirtthunder.sim.BakedTrack
import com.happypuppy.dirtthunder.sim.Tuning
import kotlin.math.abs
import kotlin.math.hypot

/**
 * Pure-Kotlin per-track Super-16 daytime and floodlit night-stadium lighting, bloom, and
 * color-grading profile. Keeps all visual tuning deterministic and JVM-testable without
 * libGDX or Android dependencies.
 */
data class StadiumMood(
    val id: String,
    val isDaytime: Boolean,
    val floodlightR: Float,
    val floodlightG: Float,
    val floodlightB: Float,
    val ambientR: Float,
    val ambientG: Float,
    val ambientB: Float,
    val skyClearR: Float,
    val skyClearG: Float,
    val skyClearB: Float,
    val shadowTintR: Float,
    val shadowTintG: Float,
    val shadowTintB: Float,
    val highlightTintR: Float,
    val highlightTintG: Float,
    val highlightTintB: Float,
    val saturation: Float,
    val contrast: Float,
    val bloomStrength: Float,
    val volumetricStrength: Float,
    val vignetteStrength: Float,
) {
    /** Truck headlights (terrain cones, 2D beam quads, and headlamp bulb glows) only render at night. */
    val headlightsEnabled: Boolean
        get() = !isDaytime

    /** Stadium tower floodlight glare/cones are active at night and disabled in daytime arenas. */
    val floodlightGlareEnabled: Boolean
        get() = !isDaytime

    companion object {
        val SUNLIT_CLAY_DAY = StadiumMood(
            id = "SUNLIT_CLAY_DAY",
            isDaytime = true,
            floodlightR = 1.04f,
            floodlightG = 1.00f,
            floodlightB = 0.90f,
            ambientR = 0.64f,
            ambientG = 0.70f,
            ambientB = 0.78f,
            skyClearR = 0.290f,
            skyClearG = 0.612f,
            skyClearB = 0.902f,
            shadowTintR = 0.94f,
            shadowTintG = 0.97f,
            shadowTintB = 1.04f,
            highlightTintR = 1.04f,
            highlightTintG = 1.02f,
            highlightTintB = 0.97f,
            saturation = 1.12f,
            contrast = 1.05f,
            bloomStrength = 0.22f,
            volumetricStrength = 0.0f,
            vignetteStrength = 0.10f,
        )

        val GOLDEN_AFTERNOON_DAY = StadiumMood(
            id = "GOLDEN_AFTERNOON_DAY",
            isDaytime = true,
            floodlightR = 1.06f,
            floodlightG = 0.95f,
            floodlightB = 0.78f,
            ambientR = 0.62f,
            ambientG = 0.61f,
            ambientB = 0.64f,
            skyClearR = 0.361f,
            skyClearG = 0.620f,
            skyClearB = 0.839f,
            shadowTintR = 0.95f,
            shadowTintG = 0.95f,
            shadowTintB = 1.02f,
            highlightTintR = 1.06f,
            highlightTintG = 1.01f,
            highlightTintB = 0.92f,
            saturation = 1.14f,
            contrast = 1.06f,
            bloomStrength = 0.26f,
            volumetricStrength = 0.0f,
            vignetteStrength = 0.12f,
        )

        val CLASSIC_CLAY_NIGHT = StadiumMood(
            id = "CLASSIC_CLAY_NIGHT",
            isDaytime = false,
            floodlightR = 1.00f,
            floodlightG = 0.89f,
            floodlightB = 0.68f,
            ambientR = 0.26f,
            ambientG = 0.30f,
            ambientB = 0.42f,
            skyClearR = 0.043f,
            skyClearG = 0.063f,
            skyClearB = 0.125f,
            shadowTintR = 0.88f,
            shadowTintG = 0.92f,
            shadowTintB = 1.07f,
            highlightTintR = 1.06f,
            highlightTintG = 1.01f,
            highlightTintB = 0.93f,
            saturation = 1.12f,
            contrast = 1.06f,
            bloomStrength = 0.62f,
            volumetricStrength = 0.24f,
            vignetteStrength = 0.32f,
        )

        val COOL_MUD_STORM = StadiumMood(
            id = "COOL_MUD_STORM",
            isDaytime = false,
            floodlightR = 0.84f,
            floodlightG = 0.93f,
            floodlightB = 1.00f,
            ambientR = 0.26f,
            ambientG = 0.30f,
            ambientB = 0.42f,
            skyClearR = 0.043f,
            skyClearG = 0.063f,
            skyClearB = 0.125f,
            shadowTintR = 0.84f,
            shadowTintG = 0.93f,
            shadowTintB = 1.10f,
            highlightTintR = 0.97f,
            highlightTintG = 1.02f,
            highlightTintB = 1.06f,
            saturation = 1.10f,
            contrast = 1.08f,
            bloomStrength = 0.68f,
            volumetricStrength = 0.28f,
            vignetteStrength = 0.36f,
        )

        val AMBER_DUSK_ARENA = StadiumMood(
            id = "AMBER_DUSK_ARENA",
            isDaytime = false,
            floodlightR = 1.00f,
            floodlightG = 0.82f,
            floodlightB = 0.56f,
            ambientR = 0.26f,
            ambientG = 0.30f,
            ambientB = 0.42f,
            skyClearR = 0.043f,
            skyClearG = 0.063f,
            skyClearB = 0.125f,
            shadowTintR = 0.91f,
            shadowTintG = 0.90f,
            shadowTintB = 1.04f,
            highlightTintR = 1.08f,
            highlightTintG = 0.99f,
            highlightTintB = 0.89f,
            saturation = 1.15f,
            contrast = 1.07f,
            bloomStrength = 0.64f,
            volumetricStrength = 0.26f,
            vignetteStrength = 0.34f,
        )

        val THUNDER_FINALS = StadiumMood(
            id = "THUNDER_FINALS",
            isDaytime = false,
            floodlightR = 0.96f,
            floodlightG = 0.94f,
            floodlightB = 1.00f,
            ambientR = 0.26f,
            ambientG = 0.30f,
            ambientB = 0.42f,
            skyClearR = 0.043f,
            skyClearG = 0.063f,
            skyClearB = 0.125f,
            shadowTintR = 0.86f,
            shadowTintG = 0.91f,
            shadowTintB = 1.09f,
            highlightTintR = 1.05f,
            highlightTintG = 1.02f,
            highlightTintB = 1.00f,
            saturation = 1.18f,
            contrast = 1.10f,
            bloomStrength = 0.74f,
            volumetricStrength = 0.30f,
            vignetteStrength = 0.38f,
        )

        fun forTrack(trackIndex: Int, reversed: Boolean): StadiumMood {
            val base = when (Math.floorMod(trackIndex, Tuning.TRACK_COUNT)) {
                0, 4 -> SUNLIT_CLAY_DAY
                1 -> CLASSIC_CLAY_NIGHT
                2, 6 -> GOLDEN_AFTERNOON_DAY
                3 -> COOL_MUD_STORM
                5 -> AMBER_DUSK_ARENA
                else -> THUNDER_FINALS
            }
            if (!reversed) return base
            if (base.isDaytime) {
                // Loop 2 (Reverse Championship) keeps crisp daylight with subtle contrast/vignette boost
                return base.copy(
                    id = "${base.id}_REV",
                    contrast = (base.contrast + 0.02f).coerceAtMost(1.14f),
                    bloomStrength = (base.bloomStrength + 0.03f).coerceAtMost(0.35f),
                    volumetricStrength = 0.0f,
                    vignetteStrength = (base.vignetteStrength + 0.02f).coerceAtMost(0.18f),
                )
            }
            // Loop 2 (Reverse Championship Finals) deepens the night-stadium intensity slightly
            return base.copy(
                id = "${base.id}_REV",
                bloomStrength = (base.bloomStrength + 0.06f).coerceAtMost(0.88f),
                volumetricStrength = (base.volumetricStrength + 0.03f).coerceAtMost(0.36f),
                vignetteStrength = (base.vignetteStrength + 0.03f).coerceAtMost(0.45f),
            )
        }
    }
}

enum class InfieldPropKind {
    SPARE_TIRE,
    DRAIN_GRATE,
    CHALK_CROSS,
    GRASS_TUFT,
    PEBBLE_CLUSTER,
}

data class InfieldProp(
    val x: Float,
    val y: Float,
    val kind: InfieldPropKind,
    val scale: Float,
)

data class CrowdFlash(
    val x: Float,
    val y: Float,
    val phaseOffset: Float,
    val periodSec: Float,
    val warmTint: Boolean,
)

data class StadiumDressing(
    val infieldProps: List<InfieldProp>,
    val crowdFlashes: List<CrowdFlash>,
)

/**
 * Deterministic 2D procedural stadium dressing generator.
 * Scatters cosmetic infield props strictly inside safe off-track pockets (never overlapping
 * drivable clay, berms, or gameplay tire barriers) plus animated grandstand camera flashes.
 */
object ProceduralStadiumDressing {

    const val MIN_OFFTRACK_DIST = -24f
    const val MIN_TIRE_STACK_CLEARANCE = 28f
    const val MIN_PROP_SPACING = 36f

    fun isInsideArenaFloor(x: Float, y: Float): Boolean {
        val nx = (x - Tuning.WORLD_W * 0.5f) / 365f
        val ny = (y - (Tuning.WORLD_H * 0.5f - 4f)) / 172f
        return nx * nx + ny * ny <= 1.0f
    }

    fun generate(track: BakedTrack): StadiumDressing {
        var seed = (track.definition.index + 1) * 7919 + if (track.reversed) 3571 else 1013
        fun nextFloat(): Float {
            seed = seed * 1664525 + 1013904223
            return ((seed ushr 8) and 0xFFFF) / 65535f
        }

        val props = mutableListOf<InfieldProp>()

        // Try deterministic candidate scatter inside the stadium bowl interior
        val attempts = 160
        for (i in 0 until attempts) {
            if (props.size >= 26) break
            val cx = 140f + nextFloat() * 680f
            val cy = 115f + nextFloat() * 305f
            if (!isInsideArenaFloor(cx, cy)) continue

            // Must be safely off-track beyond the raised berm & drop shadow
            val dist = track.sampleWallDist(cx, cy)
            if (dist > MIN_OFFTRACK_DIST) continue

            // Keep clear of gameplay tire stacks and sculpted dirt mounds
            var blocked = false
            for (tire in track.tireStacks) {
                if (hypot(cx - tire.x, cy - tire.y) < tire.radius + MIN_TIRE_STACK_CLEARANCE) {
                    blocked = true
                    break
                }
            }
            if (blocked) continue
            for (mound in track.definition.dirtMounds) {
                if (hypot(cx - mound.x, cy - mound.y) < mound.radius + 14f) {
                    blocked = true
                    break
                }
            }
            if (blocked) continue

            // Keep crisp spacing from other infield props
            for (other in props) {
                if (hypot(cx - other.x, cy - other.y) < MIN_PROP_SPACING) {
                    blocked = true
                    break
                }
            }
            if (blocked) continue

            val roll = nextFloat()
            val kind = when {
                dist < -38f && roll < 0.14f -> InfieldPropKind.SPARE_TIRE
                dist < -34f && roll < 0.28f -> InfieldPropKind.DRAIN_GRATE
                dist < -34f && roll < 0.42f -> InfieldPropKind.CHALK_CROSS
                roll < 0.72f -> InfieldPropKind.GRASS_TUFT
                else -> InfieldPropKind.PEBBLE_CLUSTER
            }
            val scale = 0.85f + nextFloat() * 0.35f
            props.add(InfieldProp(cx, cy, kind, scale))
        }

        // Deterministic grandstand camera flashes seated along the stadium stands border
        val flashes = mutableListOf<CrowdFlash>()
        for (i in 0 until 22) {
            val edge = i % 4
            val t = nextFloat()
            val (fx, fy) = when (edge) {
                // Upper grandstands (left & right wings)
                0 -> (48f + t * 864f) to (468f + nextFloat() * 54f)
                // Left bleachers
                1 -> (14f + nextFloat() * 68f) to (115f + t * 320f)
                // Right bleachers
                2 -> (878f + nextFloat() * 68f) to (115f + t * 320f)
                // Lower stands corners
                else -> (if (t < 0.5f) 40f + t * 320f else 760f + (t - 0.5f) * 320f) to (22f + nextFloat() * 44f)
            }
            // Keep clear of top center HUD pill & bottom touch zones
            if (fy > 480f && abs(fx - 480f) < 130f) continue
            val period = 2.6f + nextFloat() * 3.8f
            val phase = nextFloat() * period
            flashes.add(CrowdFlash(fx, fy, phase, period, warmTint = nextFloat() < 0.45f))
        }

        return StadiumDressing(infieldProps = props, crowdFlashes = flashes)
    }
}
