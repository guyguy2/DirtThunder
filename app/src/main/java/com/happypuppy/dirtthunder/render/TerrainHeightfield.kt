package com.happypuppy.dirtthunder.render

import com.happypuppy.dirtthunder.sim.BakedTrack
import com.happypuppy.dirtthunder.sim.SurfaceType
import com.happypuppy.dirtthunder.sim.Tuning
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Pure-Kotlin 3D sculpted terrain elevation and surface-normal sampler for Dirt Thunder's
 * ~45-degree angled OpenGL ES 3D stadium view.
 *
 * Maps 2D simulation coordinates (x in [0..960], y in [0..540]) to sculpted 3D height Y_up:
 * - Raised banked dirt berms framing every track wall
 * - Curved rising 3D ski-jump ramps with crisp launch lips
 * - Rhythmic 3D washboard mogul hills
 * - Gently recessed mud bogs and water basins
 * - Subtle road crown camber so clay lanes catch directional stadium floodlights
 */
object TerrainHeightfield {

    const val BERM_PEAK_HEIGHT = 19.5f
    const val RAMP_PEAK_HEIGHT = 31.0f
    const val MOGUL_PEAK_HEIGHT = 7.5f
    const val MUD_DEPTH = -3.2f
    const val WATER_BASIN_DEPTH = -4.5f
    const val WATER_SURFACE_Y = -1.2f
    const val INFIELD_FLOOR_Y = -1.8f

    /** Convert sim 2D X [0..960] -> OpenGL 3D world X [-480..+480]. */
    fun toWorldX(simX: Float): Float = simX - Tuning.WORLD_W * 0.5f

    /** Convert sim 2D Y [0..540] -> OpenGL 3D world Z [+270..-270] (north/top is -Z). */
    fun toWorldZ(simY: Float): Float = -(simY - Tuning.WORLD_H * 0.5f)

    /** Sample smooth bilinear wall distance from the 240x135 baked track grid. */
    fun sampleSmoothWallDist(track: BakedTrack, simX: Float, simY: Float): Float {
        val fx = (simX / Tuning.GRID_CELL - 0.5f).coerceIn(0f, (Tuning.GRID_W - 1.001f))
        val fy = (simY / Tuning.GRID_CELL - 0.5f).coerceIn(0f, (Tuning.GRID_H - 1.001f))
        val x0 = fx.toInt()
        val y0 = fy.toInt()
        val x1 = (x0 + 1).coerceAtMost(Tuning.GRID_W - 1)
        val y1 = (y0 + 1).coerceAtMost(Tuning.GRID_H - 1)
        val tx = fx - x0
        val ty = fy - y0

        val g = track.distToWallGrid
        val w = Tuning.GRID_W
        val d00 = g[y0 * w + x0]
        val d10 = g[y0 * w + x1]
        val d01 = g[y1 * w + x0]
        val d11 = g[y1 * w + x1]

        val top = d00 + (d10 - d00) * tx
        val bot = d01 + (d11 - d01) * tx
        return top + (bot - top) * ty
    }

    /**
     * Exact sculpted 3D terrain elevation (world Y_up) at simulation coordinates (simX, simY).
     */
    fun sampleHeight(track: BakedTrack, simX: Float, simY: Float): Float {
        val dist = sampleSmoothWallDist(track, simX, simY)

        // 1. Base track camber + raised sculpted dirt berms along track borders
        var h: Float = when {
            dist >= 0f -> {
                // Subtle rounded clay crown (+2.2 near track center, dipping gently to 0 at wall edge)
                val edgeT = (dist / max(1f, track.definition.halfWidth)).coerceIn(0f, 1f)
                val camber = sin(edgeT * PI * 0.5).toFloat() * 2.2f
                // Slight inner banking lip right next to berm wall
                val lip = (1f - (dist / 6.5f).coerceIn(0f, 1f))
                camber + lip * lip * 4.5f
            }
            dist >= -18f -> {
                // Sculpted parabolic raised dirt berm peaking at dist = -6.5
                val u = ((dist + 18f) / 18f).coerceIn(0f, 1f) // 0 at outer base (-18), 1 at inner lip (0)
                val arch = sin(u * PI).toFloat()
                val ridge = arch.pow(0.85f)
                INFIELD_FLOOR_Y * (1f - u) + ridge * BERM_PEAK_HEIGHT
            }
            else -> {
                // Gently undulating stadium dirt floor outside the berms
                val ripple = (sin(simX * 0.032) * cos(simY * 0.036)).toFloat() * 0.9f
                INFIELD_FLOOR_Y + ripple
            }
        }

        // 2. Sculpted 3D jump ramps (curved rising ski-jump with crisp launch lip)
        for (r in track.ramps) {
            val c = cos(-r.launchAngleRad.toDouble()).toFloat()
            val s = sin(-r.launchAngleRad.toDouble()).toFloat()
            val dx = simX - r.x
            val dy = simY - r.y
            val lx = dx * c - dy * s
            val ly = dx * s + dy * c
            if (abs(lx) <= r.halfLen + 4f && abs(ly) <= r.halfWidth + 4f) {
                val u = (lx + r.halfLen) / (2f * r.halfLen) // 0 = entry, 1 = launch lip
                val v = abs(ly) / max(1f, r.halfWidth)
                if (u in -0.05f..1.08f && v <= 1.15f) {
                    val widthProfile = smoothstep(1.15f, 0.84f, v)
                    val rampH = when {
                        u <= 0f -> 0f
                        u <= 0.95f -> (u / 0.95f).pow(1.3f) * RAMP_PEAK_HEIGHT * r.power
                        else -> {
                            // Crisp steep drop-off right behind the launch lip
                            val dropT = ((1.08f - u) / 0.13f).coerceIn(0f, 1f)
                            dropT * RAMP_PEAK_HEIGHT * r.power
                        }
                    }
                    h = max(h, h * 0.25f + rampH * widthProfile)
                }
            }
        }

        // 3. Sculpted 3D washboard mogul hills
        for (m in track.definition.moguls) {
            val c = cos(-m.angleRad.toDouble()).toFloat()
            val s = sin(-m.angleRad.toDouble()).toFloat()
            val dx = simX - m.x
            val dy = simY - m.y
            val lx = dx * c - dy * s
            val ly = dx * s + dy * c
            val u = abs(lx) / max(1f, m.halfLen)
            val v = abs(ly) / max(1f, m.halfWidth)
            if (u <= 1.05f && v <= 1.05f) {
                val mask = smoothstep(1.05f, 0.78f, u) * smoothstep(1.05f, 0.78f, v)
                val wave = 0.5f + 0.5f * sin((lx * 0.42f).toDouble()).toFloat()
                h += mask * wave * MOGUL_PEAK_HEIGHT
            }
        }

        // 4. Gently recessed mud bogs
        for (mud in track.definition.mudPits) {
            val c = cos(-mud.angleRad.toDouble()).toFloat()
            val s = sin(-mud.angleRad.toDouble()).toFloat()
            val dx = simX - mud.x
            val dy = simY - mud.y
            val lx = (dx * c - dy * s) / max(1f, mud.rx)
            val ly = (dx * s + dy * c) / max(1f, mud.ry)
            val r2 = lx * lx + ly * ly
            if (r2 < 1.15f) {
                val bowl = smoothstep(1.15f, 0.15f, r2)
                h += bowl * MUD_DEPTH
            }
        }

        // 5. Gently recessed water basins
        for (pool in track.definition.waterPools) {
            val c = cos(-pool.angleRad.toDouble()).toFloat()
            val s = sin(-pool.angleRad.toDouble()).toFloat()
            val dx = simX - pool.x
            val dy = simY - pool.y
            val lx = (dx * c - dy * s) / max(1f, pool.rx)
            val ly = (dx * s + dy * c) / max(1f, pool.ry)
            val r2 = lx * lx + ly * ly
            if (r2 < 1.15f) {
                val bowl = smoothstep(1.15f, 0.15f, r2)
                h += bowl * WATER_BASIN_DEPTH
            }
        }

        // 6. Sculpted conical dirt mounds tucked inside bends and infield islands
        if (dist < 0f && track.definition.dirtMounds.isNotEmpty()) {
            for (mound in track.definition.dirtMounds) {
                val dx = simX - mound.x
                val dy = simY - mound.y
                val d = sqrt(dx * dx + dy * dy)
                if (d < mound.radius) {
                    val t = (1f - d / max(1f, mound.radius)).coerceIn(0f, 1f)
                    val coneH = INFIELD_FLOOR_Y + t.pow(1.18f) * mound.height
                    // Keep mound lip blended cleanly near track edges
                    val wallFade = smoothstep(0f, -6f, dist)
                    h = max(h, h + (coneH - h) * wallFade)
                }
            }
        }

        return h
    }

    /**
     * Computes unit 3D terrain normal (nx, ny, nz) in OpenGL world coordinates via central differences.
     */
    fun sampleNormal(track: BakedTrack, simX: Float, simY: Float, out: FloatArray) {
        val eps = 4.0f
        val hL = sampleHeight(track, simX - eps, simY)
        val hR = sampleHeight(track, simX + eps, simY)
        val hS = sampleHeight(track, simX, simY - eps) // south = +Z
        val hN = sampleHeight(track, simX, simY + eps) // north = -Z

        // dH/dX = (hR - hL) / (2*eps)
        // dH/dZ = (hS - hN) / (2*eps)  (since worldZ = -(simY - 270))
        val dhdx = (hR - hL) / (2f * eps)
        val dhdz = (hS - hN) / (2f * eps)

        var nx = -dhdx
        var ny = 1f
        var nz = -dhdz
        val len = sqrt(nx * nx + ny * ny + nz * nz).coerceAtLeast(1e-5f)
        nx /= len
        ny /= len
        nz /= len
        out[0] = nx
        out[1] = ny
        out[2] = nz
    }

    /**
     * Computes grounded truck pitch angle (degrees, positive = nose up) from terrain slope along heading.
     */
    fun sampleGroundPitchDeg(track: BakedTrack, simX: Float, simY: Float, headingRad: Float): Float {
        val fx = cos(headingRad.toDouble()).toFloat() * 10f
        val fy = sin(headingRad.toDouble()).toFloat() * 10f
        val hFront = sampleHeight(track, simX + fx, simY + fy)
        val hBack = sampleHeight(track, simX - fx, simY - fy)
        val slopeRad = atan2((hFront - hBack).toDouble(), 20.0)
        return (slopeRad * 180.0 / PI).toFloat().coerceIn(-34f, 42f)
    }

    /**
     * Computes grounded truck roll angle (degrees) from lateral terrain slope across the axle.
     */
    fun sampleGroundRollDeg(track: BakedTrack, simX: Float, simY: Float, headingRad: Float): Float {
        val rx = sin(headingRad.toDouble()).toFloat() * 8f
        val ry = -cos(headingRad.toDouble()).toFloat() * 8f
        val hRight = sampleHeight(track, simX + rx, simY + ry)
        val hLeft = sampleHeight(track, simX - rx, simY - ry)
        val slopeRad = atan2((hLeft - hRight).toDouble(), 16.0)
        return (slopeRad * 180.0 / PI).toFloat().coerceIn(-22f, 22f)
    }

    /** Returns a 0..1 wetness mask for subtle specular floodlight sheen on water & mud surfaces. */
    fun sampleWetness(track: BakedTrack, simX: Float, simY: Float): Float {
        return when (track.sampleSurface(simX, simY)) {
            SurfaceType.WATER_TRAP -> 1.0f
            SurfaceType.MUD_BOG -> 0.72f
            else -> 0.05f
        }
    }

    /**
     * Bakes the 3D terrain heightfield onto a 240x135 grid once per track (~3 ms)
     * so per-frame height lookups for trucks, shadows, skids, and particles are O(1) array reads.
     */
    fun bakeHeightGrid(track: BakedTrack): FloatArray {
        val w = Tuning.GRID_W
        val h = Tuning.GRID_H
        val out = FloatArray(w * h)
        for (gy in 0 until h) {
            val simY = (gy + 0.5f) * Tuning.GRID_CELL
            val row = gy * w
            for (gx in 0 until w) {
                val simX = (gx + 0.5f) * Tuning.GRID_CELL
                out[row + gx] = sampleHeight(track, simX, simY)
            }
        }
        return out
    }

    /** O(1) zero-alloc height lookup from a pre-baked 240x135 height grid. */
    fun sampleBakedHeight(heightGrid: FloatArray, simX: Float, simY: Float): Float {
        val gx = (simX / Tuning.GRID_CELL).toInt().coerceIn(0, Tuning.GRID_W - 1)
        val gy = (simY / Tuning.GRID_CELL).toInt().coerceIn(0, Tuning.GRID_H - 1)
        return heightGrid[gy * Tuning.GRID_W + gx]
    }

    /** O(1) zero-alloc bilinear height lookup from a pre-baked 240x135 height grid for smooth slopes. */
    fun sampleBakedHeightBilinear(heightGrid: FloatArray, simX: Float, simY: Float): Float {
        val fx = (simX / Tuning.GRID_CELL - 0.5f).coerceIn(0f, Tuning.GRID_W - 1.001f)
        val fy = (simY / Tuning.GRID_CELL - 0.5f).coerceIn(0f, Tuning.GRID_H - 1.001f)
        val x0 = fx.toInt()
        val y0 = fy.toInt()
        val x1 = (x0 + 1).coerceAtMost(Tuning.GRID_W - 1)
        val y1 = (y0 + 1).coerceAtMost(Tuning.GRID_H - 1)
        val tx = fx - x0
        val ty = fy - y0
        val w = Tuning.GRID_W
        val h00 = heightGrid[y0 * w + x0]
        val h10 = heightGrid[y0 * w + x1]
        val h01 = heightGrid[y1 * w + x0]
        val h11 = heightGrid[y1 * w + x1]
        val top = h00 + (h10 - h00) * tx
        val bot = h01 + (h11 - h01) * tx
        return top + (bot - top) * ty
    }

    /** O(1) zero-alloc grounded truck pitch angle (degrees) using the pre-baked height grid. */
    fun sampleBakedGroundPitchDeg(heightGrid: FloatArray, simX: Float, simY: Float, headingRad: Float): Float {
        val fx = cos(headingRad.toDouble()).toFloat() * 10f
        val fy = sin(headingRad.toDouble()).toFloat() * 10f
        val hFront = sampleBakedHeightBilinear(heightGrid, simX + fx, simY + fy)
        val hBack = sampleBakedHeightBilinear(heightGrid, simX - fx, simY - fy)
        val slopeRad = atan2((hFront - hBack).toDouble(), 20.0)
        return (slopeRad * 180.0 / PI).toFloat().coerceIn(-34f, 42f)
    }

    /** O(1) zero-alloc grounded truck roll angle (degrees) using the pre-baked height grid. */
    fun sampleBakedGroundRollDeg(heightGrid: FloatArray, simX: Float, simY: Float, headingRad: Float): Float {
        val rx = sin(headingRad.toDouble()).toFloat() * 8f
        val ry = -cos(headingRad.toDouble()).toFloat() * 8f
        val hRight = sampleBakedHeightBilinear(heightGrid, simX + rx, simY + ry)
        val hLeft = sampleBakedHeightBilinear(heightGrid, simX - rx, simY - ry)
        val slopeRad = atan2((hLeft - hRight).toDouble(), 16.0)
        return (slopeRad * 180.0 / PI).toFloat().coerceIn(-22f, 22f)
    }

    private fun smoothstep(edge0: Float, edge1: Float, x: Float): Float {
        val t = ((x - edge0) / (edge1 - edge0)).coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }
}
