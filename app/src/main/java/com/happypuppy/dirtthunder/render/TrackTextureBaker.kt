package com.happypuppy.dirtthunder.render

import com.badlogic.gdx.graphics.Color
import com.badlogic.gdx.graphics.Pixmap
import com.badlogic.gdx.graphics.Texture
import com.happypuppy.dirtthunder.sim.BakedTrack
import com.happypuppy.dirtthunder.sim.SurfaceType
import com.happypuppy.dirtthunder.sim.Tuning
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin

/**
 * Bakes a 16-bit floodlit red-clay dirt stadium track Pixmap -> Texture (960x540) once per heat,
 * matching the pure-Kotlin 240x135 surface & signed-distance grid pixel-for-pixel.
 */
object TrackTextureBaker {

    // 4x4 Bayer ordered dither matrix for crisp 16-bit SNES clay/mud shading
    private val bayer4 = intArrayOf(
        0, 8, 2, 10,
        12, 4, 14, 6,
        3, 11, 1, 9,
        15, 7, 13, 5,
    )

    fun bakeTrackTexture(track: BakedTrack): Texture {
        val w = Tuning.WORLD_W.toInt()
        val h = Tuning.WORLD_H.toInt()
        val pixmap = Pixmap(w, h, Pixmap.Format.RGBA8888)
        pixmap.setColor(0f, 0f, 0f, 0f)
        pixmap.fill()

        val cBermOuter = rgba(36, 22, 18, 255)
        val cBermRim = rgba(186, 114, 64, 255)
        val cBermDark = rgba(68, 36, 24, 255)

        val cClayLight = rgba(196, 108, 60, 255)
        val cClayMid = rgba(168, 82, 44, 255)
        val cClayDark = rgba(145, 67, 36, 255)

        val cLooseLight = rgba(138, 64, 34, 255)
        val cLooseDark = rgba(114, 51, 27, 255)

        val cMudDeep = rgba(64, 36, 22, 255)
        val cMudShine = rgba(96, 58, 38, 255)

        val cWaterDeep = rgba(22, 82, 108, 255)
        val cWaterMid = rgba(30, 112, 142, 255)
        val cWaterFoam = rgba(125, 211, 252, 255)

        val cMogulTop = rgba(214, 136, 78, 255)
        val cMogulTrough = rgba(98, 45, 24, 255)

        val cRampBase = rgba(176, 98, 52, 255)
        val cRampHigh = rgba(228, 154, 84, 255)
        val cRampChevron = rgba(250, 204, 21, 255)
        val cRampLip = rgba(248, 250, 252, 255)

        // Render in 2x2 texel blocks (480x270 effective 16-bit pixel density!) for authentic 16-bit look + fast bake (<40ms)
        val step = 2
        val gridW = Tuning.GRID_W
        val gridH = Tuning.GRID_H

        for (wy in 0 until h step step) {
            val pyTopDown = h - 1 - wy
            val gy = (wy / Tuning.GRID_CELL).toInt().coerceIn(0, gridH - 1)
            val rowOff = gy * gridW

            for (wx in 0 until w step step) {
                val gx = (wx / Tuning.GRID_CELL).toInt().coerceIn(0, gridW - 1)
                val idx = rowOff + gx
                val dist = track.distToWallGrid[idx]

                if (dist <= -12f) continue

                val bx = (wx / step) and 3
                val by = (wy / step) and 3
                val dither = bayer4[by * 4 + bx]
                val hash = ((wx * 73856093) xor (wy * 19349663)) and 31

                val pixelColor: Int
                if (dist <= 0f) {
                    // Raised floodlit dirt stadium berm border around track edges
                    val rim = dist > -4.5f
                    val innerShadow = dist < -8.5f
                    pixelColor = when {
                        rim -> if (dither < 10) cBermRim else cBermDark
                        innerShadow -> cBermOuter
                        else -> if (dither < 7) cBermDark else cBermOuter
                    }
                } else {
                    val surf = SurfaceType.fromId(track.surfaceGrid[idx])
                    pixelColor = when (surf) {
                        SurfaceType.PACKED_CLAY -> {
                            // Brighter worn racing groove near track center
                            val centerGlow = dist > track.definition.halfWidth * 0.42f
                            when {
                                centerGlow && dither < 9 -> cClayLight
                                hash < 4 -> cClayDark
                                dither < 11 -> cClayMid
                                else -> cClayDark
                            }
                        }
                        SurfaceType.LOOSE_DIRT -> {
                            if (dither < 8 || hash < 5) cLooseDark else cLooseLight
                        }
                        SurfaceType.MUD_BOG -> {
                            if ((wx + wy * 2) % 16 < 3 && dither < 10) cMudShine else cMudDeep
                        }
                        SurfaceType.WATER_TRAP -> {
                            val ripple = ((wx / 4 + wy / 3) % 7 == 0)
                            when {
                                ripple && dither < 6 -> cWaterFoam
                                dither < 9 -> cWaterMid
                                else -> cWaterDeep
                            }
                        }
                        SurfaceType.MOGUL_BUMPS -> {
                            // Corrugated alternating dirt ridges
                            val stripe = ((wx + wy) / 6) % 2 == 0
                            if (stripe) cMogulTop else cMogulTrough
                        }
                        SurfaceType.JUMP_RAMP -> {
                            val rampIdx = track.rampIndexGrid[idx].toInt()
                            if (rampIdx in track.ramps.indices) {
                                val r = track.ramps[rampIdx]
                                val c = cos(-r.launchAngleRad.toDouble()).toFloat()
                                val s = sin(-r.launchAngleRad.toDouble()).toFloat()
                                val dx = wx - r.x
                                val dy = wy - r.y
                                val lx = dx * c - dy * s
                                val ly = dx * s + dy * c
                                val u = (lx + r.halfLen) / (2f * r.halfLen) // 0=entry, 1=launch lip
                                val v = abs(ly) / maxOf(1f, r.halfWidth)
                                // Bold 16-bit launch chevron pointing toward u=1
                                val chev = abs(((u * 2.2f + v * 0.7f) % 1f) - 0.5f)
                                when {
                                    u > 0.88f -> cRampLip
                                    chev < 0.14f && v < 0.82f -> cRampChevron
                                    u > 0.45f -> cRampHigh
                                    else -> cRampBase
                                }
                            } else {
                                cRampHigh
                            }
                        }
                        SurfaceType.TIRE_BARRIER -> cLooseDark
                        SurfaceType.WALL -> cBermOuter
                    }
                }

                // Draw 2x2 pixel block (Pixmap Y is top-down!)
                pixmap.drawPixel(wx, pyTopDown, pixelColor)
                if (wx + 1 < w) pixmap.drawPixel(wx + 1, pyTopDown, pixelColor)
                if (pyTopDown - 1 >= 0) {
                    pixmap.drawPixel(wx, pyTopDown - 1, pixelColor)
                    if (wx + 1 < w) pixmap.drawPixel(wx + 1, pyTopDown - 1, pixelColor)
                }
            }
        }

        // Paint crisp Checkered Start/Finish line across track width at startLineCenter
        val sc = track.startLineCenter
        val st = track.startLineTangent
        val sn = track.startLineNormal
        val halfW = track.definition.halfWidth * 0.94f
        val lineHalfThick = 7f
        val checkSize = 7f
        var u = -lineHalfThick
        while (u <= lineHalfThick) {
            var v = -halfW
            while (v <= halfW) {
                val wx = (sc.x + st.x * u + sn.x * v).toInt()
                val wy = (sc.y + st.y * u + sn.y * v).toInt()
                if (wx in 0 until w && wy in 0 until h) {
                    val cellU = floor(((u + lineHalfThick) / checkSize).toDouble()).toInt()
                    val cellV = floor(((v + halfW) / checkSize).toDouble()).toInt()
                    val isWhite = (cellU + cellV) % 2 == 0
                    val col = if (isWhite) rgba(248, 250, 252, 240) else rgba(15, 23, 42, 240)
                    pixmap.drawPixel(wx, h - 1 - wy, col)
                }
                v += 1f
            }
            u += 1f
        }

        val tex = Texture(pixmap)
        tex.setFilter(Texture.TextureFilter.Nearest, Texture.TextureFilter.Nearest)
        pixmap.dispose()
        return tex
    }

    private fun rgba(r: Int, g: Int, b: Int, a: Int): Int =
        Color.rgba8888(r / 255f, g / 255f, b / 255f, a / 255f)
}
