package com.happypuppy.dirtthunder.sim

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Pure-Kotlin AI driver with 3 distinct rival archetypes, sequential waypoint tracking
 * (immune to figure-8 intersections), wall-avoidance blending, and fair bounded pacing.
 */
object AiDriver {

    private fun heatProgress(heatIndexZeroBased: Int): Float {
        return heatIndexZeroBased.coerceIn(0, Tuning.TOTAL_CHAMPIONSHIP_HEATS - 1).toFloat() /
            (Tuning.TOTAL_CHAMPIONSHIP_HEATS - 1).toFloat()
    }

    fun basePaceForHeat(archetype: TruckArchetype, heatIndexZeroBased: Int): Float {
        val progress = heatProgress(heatIndexZeroBased)
        val heatPace = Tuning.AI_EARLY_PACE_MULT +
            (Tuning.AI_LATE_PACE_MULT - Tuning.AI_EARLY_PACE_MULT) * progress
        val archetypeOffset = when (archetype) {
            TruckArchetype.STEEL_ACE -> 0f
            TruckArchetype.COBALT_BRAWLER -> Tuning.AI_COBALT_PACE_OFFSET
            TruckArchetype.AMBER_DRIFTER -> Tuning.AI_AMBER_PACE_OFFSET
            TruckArchetype.PLAYER_RED -> Tuning.AI_PLAYER_AUTO_PACE_OFFSET
        }
        return (heatPace + archetypeOffset).coerceIn(Tuning.AI_MIN_PACE_MULT, Tuning.AI_MAX_PACE_MULT)
    }

    fun nitroStockForHeat(heatIndexZeroBased: Int): Int {
        val heat = heatIndexZeroBased.coerceIn(0, Tuning.TOTAL_CHAMPIONSHIP_HEATS - 1)
        val raw = when {
            heat <= 1 -> 0
            heat <= 5 -> 1
            heat <= 10 -> 2
            else -> 3
        }
        return raw.coerceAtMost(Tuning.AI_NITRO_STOCK_PER_HEAT)
    }

    fun upgradesForHeat(archetype: TruckArchetype, heatIndexZeroBased: Int): TruckUpgrades {
        val heat = heatIndexZeroBased.coerceIn(0, Tuning.TOTAL_CHAMPIONSHIP_HEATS - 1)
        val progress = heatProgress(heat)
        val baseLvl = (progress.toDouble().pow(Tuning.AI_UPGRADE_CURVE_EXP.toDouble()).toFloat() *
            Tuning.AI_UPGRADE_MAX_BASE).toInt().coerceIn(0, 4)
        return when (archetype) {
            TruckArchetype.STEEL_ACE -> TruckUpgrades(
                topSpeed = (baseLvl + if (heat >= 4) 1 else 0).coerceAtMost(5),
                accel = (baseLvl + if (heat >= 8) 1 else 0).coerceAtMost(5),
                tires = (baseLvl + if (heat >= 6) 1 else 0).coerceAtMost(5),
                shocks = baseLvl.coerceAtMost(5),
            )
            TruckArchetype.COBALT_BRAWLER -> TruckUpgrades(
                topSpeed = baseLvl.coerceAtMost(5),
                accel = (baseLvl + if (heat >= 3) 1 else 0).coerceAtMost(5),
                tires = baseLvl.coerceAtMost(5),
                shocks = (baseLvl + if (heat >= 7) 1 else 0).coerceAtMost(5),
            )
            TruckArchetype.AMBER_DRIFTER -> TruckUpgrades(
                topSpeed = (baseLvl + if (heat >= 7) 1 else 0).coerceAtMost(5),
                accel = baseLvl.coerceAtMost(5),
                tires = (baseLvl + if (heat >= 4) 1 else 0).coerceAtMost(5),
                shocks = (baseLvl + if (heat >= 9) 1 else 0).coerceAtMost(5),
            )
            TruckArchetype.PLAYER_RED -> TruckUpgrades(baseLvl, baseLvl, baseLvl, baseLvl)
        }
    }

    /**
     * Computes steering, brake, nitro request, and bounded pace multiplier for an AI truck.
     * Returns bounded pace multiplier around the heat's base pace.
     */
    fun updateAiControl(
        truck: TruckState,
        track: BakedTrack,
        playerProgress: Float,
        attractMode: Boolean,
        heatIndexZeroBased: Int = Tuning.TOTAL_CHAMPIONSHIP_HEATS - 1,
    ): Float {
        val waypoints = track.waypoints
        val tangents = track.waypointTangents
        val n = waypoints.size

        // Advance sequential waypoint index cleanly (check next 1..6 indices ahead)
        var bestIdx = truck.aiWaypointIdx
        var bestDistSq = Float.MAX_VALUE
        for (offset in 0..6) {
            val idx = (truck.aiWaypointIdx + offset) % n
            val wp = waypoints[idx]
            val dx = wp.x - truck.x
            val dy = wp.y - truck.y
            val dSq = dx * dx + dy * dy
            if (dSq < bestDistSq) {
                bestDistSq = dSq
                bestIdx = idx
            }
        }
        truck.aiWaypointIdx = bestIdx

        // Lookahead distance & lane offset tuned per archetype
        val lookahead = when (truck.archetype) {
            TruckArchetype.STEEL_ACE -> 4
            TruckArchetype.COBALT_BRAWLER -> 3
            TruckArchetype.AMBER_DRIFTER -> 5
            TruckArchetype.PLAYER_RED -> 4
        }
        val laneOffset = when (truck.archetype) {
            TruckArchetype.STEEL_ACE -> 0f
            TruckArchetype.COBALT_BRAWLER -> -9f
            TruckArchetype.AMBER_DRIFTER -> 9f
            TruckArchetype.PLAYER_RED -> -3f
        }

        val targetIdx = (bestIdx + lookahead) % n
        val targetWp = waypoints[targetIdx]
        val targetTan = tangents[targetIdx]
        val normX = -targetTan.y
        val normY = targetTan.x

        var aimX = targetWp.x + normX * laneOffset
        var aimY = targetWp.y + normY * laneOffset

        // If drifting close to wall, steer target back toward centerline
        val wallDist = track.sampleWallDist(truck.x, truck.y)
        if (wallDist < 24f) {
            val wnx = track.sampleWallNormalX(truck.x, truck.y)
            val wny = track.sampleWallNormalY(truck.x, truck.y)
            val urgency = ((24f - wallDist) / 24f).coerceIn(0f, 1f)
            aimX += wnx * 26f * urgency
            aimY += wny * 26f * urgency
        }

        val dx = aimX - truck.x
        val dy = aimY - truck.y
        val desiredAngle = atan2(dy.toDouble(), dx.toDouble()).toFloat()

        // Account for velocity heading slightly so AI counter-steers dirt drifts smoothly
        val speed = truck.speed()
        val velHeading = if (speed > 25f) atan2(truck.vy.toDouble(), truck.vx.toDouble()).toFloat() else truck.headingRad
        val driftAngle = BakedTrack.normalizeAngle(velHeading - truck.headingRad)
        val effectiveHeading = truck.headingRad + driftAngle * 0.25f

        val angleErr = BakedTrack.normalizeAngle(desiredAngle - effectiveHeading)
        truck.steeringInput = (angleErr * 2.35f).coerceIn(-1f, 1f)

        // Check upcoming corner sharpness for smart brake-tucking
        val farTan = tangents[(bestIdx + 7) % n]
        val curTan = tangents[bestIdx]
        val dot = (curTan.x * farTan.x + curTan.y * farTan.y).coerceIn(-1f, 1f)
        val sharpTurn = dot < 0.35f
        truck.brakeHeld = (abs(angleErr) > 1.05f && speed > 125f) || (sharpTurn && speed > 215f && abs(angleErr) > 0.55f)

        // Tactical Nitro decision per archetype
        val straightAhead = dot > 0.85f && abs(angleErr) < 0.30f
        truck.nitroRequested = false
        if (truck.nitroStock > 0 && !truck.isNitroActive && truck.nitroCooldown <= 0f && !truck.isAirborne) {
            when (truck.archetype) {
                TruckArchetype.STEEL_ACE -> {
                    // Saves nitro for straightaways on Laps 2-4
                    if (straightAhead && truck.lap >= 2 && speed > 110f) {
                        truck.nitroRequested = true
                    }
                }
                TruckArchetype.COBALT_BRAWLER -> {
                    // Powers out of mud/water traps or blasts straights
                    val stuckInHazard = truck.currentSurface == SurfaceType.MUD_BOG ||
                        truck.currentSurface == SurfaceType.WATER_TRAP
                    if ((stuckInHazard && abs(angleErr) < 0.55f) || (straightAhead && truck.lap >= 3)) {
                        truck.nitroRequested = true
                    }
                }
                TruckArchetype.AMBER_DRIFTER -> {
                    // Fires nitro early on straightaways and jump approaches
                    if (straightAhead && speed > 100f) {
                        truck.nitroRequested = true
                    }
                }
                TruckArchetype.PLAYER_RED -> {
                    if (straightAhead && truck.lap >= 2) {
                        truck.nitroRequested = true
                    }
                }
            }
        }

        // Bounded rubber-banding (+/- 7%) around the current heat's base pace
        if (attractMode) return 1.0f
        val gap = playerProgress - truck.raceProgress // > 0 means AI is behind player
        val basePace = basePaceForHeat(truck.archetype, heatIndexZeroBased)
        val rubberDelta = when {
            gap > 0.35f -> ((gap - 0.35f) * 0.14f).coerceIn(0f, Tuning.AI_RUBBERBAND_MAX_BOOST)
            gap < -0.35f -> ((gap + 0.35f) * 0.14f).coerceIn(-Tuning.AI_RUBBERBAND_MAX_SLOW, 0f)
            else -> 0f
        }
        val minPace = (basePace - Tuning.AI_RUBBERBAND_MAX_SLOW).coerceAtLeast(Tuning.AI_MIN_PACE_MULT)
        val maxPace = (basePace + Tuning.AI_RUBBERBAND_MAX_BOOST).coerceAtMost(Tuning.AI_MAX_PACE_MULT)
        return (basePace + rubberDelta).coerceIn(minPace, maxPace)
    }

    fun isNaNState(truck: TruckState): Boolean {
        return truck.x.isNaN() || truck.y.isNaN() || truck.z.isNaN() ||
            truck.vx.isNaN() || truck.vy.isNaN() || truck.vz.isNaN() ||
            truck.headingRad.isNaN()
    }

    @Suppress("unused")
    private fun vecLen(x: Float, y: Float): Float = sqrt(x * x + y * y)
}
