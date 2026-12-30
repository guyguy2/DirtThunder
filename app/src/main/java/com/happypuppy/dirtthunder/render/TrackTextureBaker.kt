package com.happypuppy.dirtthunder.render

import com.badlogic.gdx.graphics.Color
import com.badlogic.gdx.graphics.Pixmap
import com.badlogic.gdx.graphics.Texture
import com.badlogic.gdx.graphics.TextureData
import com.badlogic.gdx.utils.GdxRuntimeException
import com.happypuppy.dirtthunder.sim.BakedTrack
import com.happypuppy.dirtthunder.sim.SurfaceType
import com.happypuppy.dirtthunder.sim.Tuning
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.sin

/**
 * Bakes a 16-bit floodlit red-clay dirt stadium track Pixmap -> Texture (960x540) once per heat,
 * matching the pure-Kotlin 240x135 surface & signed-distance grid pixel-for-pixel,
 * plus procedural berm AO shadows and deterministic 16-bit infield dressing.
 */
object TrackTextureBaker {

    // 4x4 Bayer ordered dither matrix for crisp 16-bit SNES clay/mud shading
    private val bayer4 = intArrayOf(
        0, 8, 2, 10,
        12, 4, 14, 6,
        3, 11, 1, 9,
        15, 7, 13, 5,
    )

    /**
     * Managed [TextureData] that re-bakes the 960x540 track Pixmap automatically
     * whenever libGDX reloads managed textures after an Android EGL context loss.
     */
    class BakedTrackTextureData(
        private val track: BakedTrack,
        private val dressing: StadiumDressing? = null,
    ) : TextureData {
        private var preparedPixmap: Pixmap? = null

        override fun getType(): TextureData.TextureDataType = TextureData.TextureDataType.Pixmap

        override fun isPrepared(): Boolean = preparedPixmap != null

        override fun prepare() {
            if (preparedPixmap == null) {
                preparedPixmap = bakeTrackPixmap(track, dressing)
            }
        }

        override fun consumePixmap(): Pixmap {
            val pixmap = preparedPixmap ?: bakeTrackPixmap(track, dressing)
            preparedPixmap = null
            return pixmap
        }

        override fun disposePixmap(): Boolean = true

        override fun consumeCustomData(target: Int) {
            throw GdxRuntimeException("BakedTrackTextureData uses Pixmap data, not custom GL upload")
        }

        override fun getWidth(): Int = Tuning.WORLD_W.toInt()

        override fun getHeight(): Int = Tuning.WORLD_H.toInt()

        override fun getFormat(): Pixmap.Format = Pixmap.Format.RGBA8888

        override fun useMipMaps(): Boolean = false

        override fun isManaged(): Boolean = true
    }

    fun bakeTrackTexture(track: BakedTrack, dressing: StadiumDressing? = null): Texture {
        val tex = Texture(BakedTrackTextureData(track, dressing))
        tex.setFilter(Texture.TextureFilter.Nearest, Texture.TextureFilter.Nearest)
        return tex
    }

    fun bakeTrackPixmap(track: BakedTrack, dressing: StadiumDressing? = null): Pixmap {
        val w = Tuning.WORLD_W.toInt()
        val h = Tuning.WORLD_H.toInt()
        val pixmap = Pixmap(w, h, Pixmap.Format.RGBA8888)
        try {
            pixmap.setColor(0f, 0f, 0f, 0f)
            pixmap.fill()

        val cBermCrest = rgba(198, 122, 68, 255)
        val cBermInner = rgba(154, 78, 42, 255)
        val cBermOuter = rgba(116, 56, 30, 255)
        val cBermBase = rgba(78, 42, 26, 255)
        val cBermFade = rgba(64, 35, 22, 175)
        val cBermFadeSoft = rgba(60, 34, 22, 95)

        // Iconic red-and-white striped racing barrier colors
        val cWallRedTop = rgba(232, 46, 46, 255)
        val cWallRedSide = rgba(182, 28, 28, 255)
        val cWallWhiteTop = rgba(248, 250, 252, 255)
        val cWallWhiteSide = rgba(198, 208, 222, 255)
        val cWallOutline = rgba(42, 22, 16, 255)

        val cClayLight = rgba(208, 124, 62, 255)
        val cClayMid = rgba(176, 92, 44, 255)
        val cClayDark = rgba(148, 72, 34, 255)
        val cClayPebble = rgba(122, 56, 28, 255)

        val cLooseLight = rgba(144, 72, 34, 255)
        val cLooseDark = rgba(118, 56, 26, 255)

        val cMudDeep = rgba(58, 32, 19, 255)
        val cMudShine = rgba(102, 64, 42, 255)

        val cWaterDeep = rgba(18, 76, 104, 255)
        val cWaterMid = rgba(28, 114, 148, 255)
        val cWaterFoam = rgba(146, 224, 255, 255)

        // Rounded washboard / log-roller ridges
        val cRollerLit = rgba(212, 134, 72, 255)
        val cRollerMid = rgba(154, 84, 38, 255)
        val cRollerDark = rgba(82, 38, 18, 255)
        val cRollerEdge = rgba(54, 28, 16, 255)

        val cRampBase = rgba(178, 100, 52, 255)
        val cRampHigh = rgba(232, 158, 88, 255)
        val cRampChevron = rgba(254, 215, 36, 255)
        val cRampLip = rgba(248, 250, 252, 255)

        val cInfieldPatchDark = rgba(52, 28, 18, 92)
        val cInfieldPatchLight = rgba(108, 60, 36, 68)
        val cInfieldRut = rgba(36, 20, 14, 108)

        // Precompute cumulative waypoint arc-length so red/white barrier stripes wrap smoothly around curves
        val wpCount = track.waypoints.size
        val wpArcLen = FloatArray(wpCount)
        for (i in 1 until wpCount) {
            val a = track.waypoints[i - 1]
            val b = track.waypoints[i]
            wpArcLen[i] = wpArcLen[i - 1] + hypot((b.x - a.x).toDouble(), (b.y - a.y).toDouble()).toFloat()
        }
        val moguls = track.definition.moguls

        // Render in 2x2 texel blocks (480x270 effective 16-bit pixel density) for crisp 16-bit look + fast bake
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

                val bx = (wx / step) and 3
                val by = (wy / step) and 3
                val dither = bayer4[by * 4 + bx]
                val hash = ((wx * 73856093) xor (wy * 19349663)) and 31

                if (dist <= -14f) {
                    // Smooth clay-to-infield-earth transition at the outer foot of the 3D sculpted berm
                    if (dist > -21f) {
                        val fadeColor = when {
                            dist > -17f -> if (dither < 11) cBermBase else cBermFade
                            dither < 9 -> cBermFade
                            dither < 14 -> cBermFadeSoft
                            else -> 0
                        }
                        if (fadeColor != 0) drawBlock2x2(pixmap, wx, pyTopDown, w, fadeColor)
                    } else if (ProceduralStadiumDressing.isInsideArenaFloor(wx.toFloat(), wy.toFloat())) {
                        // Subtle deterministic infield earth texture, wheel maintenance ruts, and dirt clumps
                        val patchWave = sin(wx * 0.045 + wy * 0.03) * cos(wx * 0.025 - wy * 0.05)
                        val rutWave = abs(((wx + wy * 2) % 44) - 22)
                        val infieldColor = when {
                            patchWave > 0.36 && dither < 7 -> cInfieldPatchLight
                            patchWave < -0.34 && dither < 9 -> cInfieldPatchDark
                            rutWave < 2 && patchWave > -0.15 && dither < 8 -> cInfieldRut
                            hash == 0 -> cInfieldPatchDark
                            else -> 0
                        }
                        if (infieldColor != 0) drawBlock2x2(pixmap, wx, pyTopDown, w, infieldColor)
                    }
                    continue
                }

                val pixelColor: Int
                if (dist <= 0f) {
                    // Classic red-and-white striped racing barrier wall wrapping around the track border
                    if (dist > -9.2f) {
                        if (dist > -1.6f || dist <= -8.0f) {
                            pixelColor = cWallOutline
                        } else {
                            // Find nearest waypoint arc-length for smooth stripes along curves & straightaways
                            var bestWp = 0
                            var bestD2 = Float.MAX_VALUE
                            val fx = wx.toFloat()
                            val fy = wy.toFloat()
                            for (i in 0 until wpCount) {
                                val wp = track.waypoints[i]
                                val dx = fx - wp.x
                                val dy = fy - wp.y
                                val d2 = dx * dx + dy * dy
                                if (d2 < bestD2) {
                                    bestD2 = d2
                                    bestWp = i
                                }
                            }
                            val stripePhase = if (bestD2 <= (track.definition.halfWidth + 24f) * (track.definition.halfWidth + 24f)) {
                                val wp = track.waypoints[bestWp]
                                val tan = track.waypointTangents[bestWp]
                                wpArcLen[bestWp] + (fx - wp.x) * tan.x + (fy - wp.y) * tan.y
                            } else {
                                val nx = abs(track.wallNormalX[idx])
                                val ny = abs(track.wallNormalY[idx])
                                wx * ny + wy * nx
                            }
                            val isRed = (floor((stripePhase / 16f).toDouble()).toInt() and 1) == 0
                            val isTopFace = dist > -5.0f
                            pixelColor = when {
                                isRed && isTopFace -> cWallRedTop
                                isRed -> cWallRedSide
                                isTopFace -> cWallWhiteTop
                                else -> cWallWhiteSide
                            }
                        }
                    } else {
                        // Sculpted dirt bank skirt behind the barrier
                        pixelColor = when {
                            dist > -11.5f -> if (dither < 9) cBermInner else cBermOuter
                            else -> if (dither < 8) cBermOuter else cBermBase
                        }
                    }
                } else {
                    val surf = SurfaceType.fromId(track.surfaceGrid[idx])
                    pixelColor = when (surf) {
                        SurfaceType.PACKED_CLAY -> {
                            // Brighter worn racing groove near track center + fine clay pebble flecks
                            val centerGlow = dist > track.definition.halfWidth * 0.42f
                            when {
                                hash == 1 -> cClayPebble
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
                            // Oriented rounded washboard / log-roller ridges perpendicular to travel
                            var rollerCol = cRollerMid
                            for (m in moguls) {
                                val c = cos(-m.angleRad.toDouble()).toFloat()
                                val s = sin(-m.angleRad.toDouble()).toFloat()
                                val dx = wx - m.x
                                val dy = wy - m.y
                                val lx = dx * c - dy * s
                                val ly = dx * s + dy * c
                                if (abs(lx) <= m.halfLen + 2f && abs(ly) <= m.halfWidth + 2f) {
                                    if (abs(ly) > m.halfWidth - 3f) {
                                        rollerCol = cRollerEdge
                                    } else {
                                        val phase = ((lx + m.halfLen) / 10f) % 1f
                                        val p = if (phase < 0f) phase + 1f else phase
                                        rollerCol = when {
                                            p < 0.22f || p > 0.84f -> cRollerDark
                                            p in 0.34f..0.60f -> cRollerLit
                                            else -> if (dither < 8) cRollerMid else cRollerLit
                                        }
                                    }
                                    break
                                }
                            }
                            rollerCol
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
                                // Bold 16-bit launch chevron pointing toward u=1 + edge rail borders
                                val chev = abs(((u * 2.2f + v * 0.7f) % 1f) - 0.5f)
                                when {
                                    u > 0.88f -> cRampLip
                                    v > 0.88f -> cBermOuter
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

                drawBlock2x2(pixmap, wx, pyTopDown, w, pixelColor)
            }
        }

        // Bake sculpted conical dirt mounds inside bends & infield islands (directional NW lit / SE shadowed)
        bakeDirtMounds(pixmap, track, w, h)

        // Bake deterministic 16-bit infield dressing props (grass tufts, drainage grates, chalk marks, pebbles)
        val activeDressing = dressing ?: ProceduralStadiumDressing.generate(track)
        bakeInfieldProps(pixmap, activeDressing, w, h)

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
                    val col = if (isWhite) rgba(248, 250, 252, 244) else rgba(15, 23, 42, 244)
                    pixmap.drawPixel(wx, h - 1 - wy, col)
                }
                v += 1f
            }
            u += 1f
        }

        return pixmap
        } catch (t: Throwable) {
            pixmap.dispose()
            throw t
        }
    }

    private fun bakeDirtMounds(pixmap: Pixmap, track: BakedTrack, w: Int, h: Int) {
        if (track.definition.dirtMounds.isEmpty()) return
        val cCrest = rgba(212, 138, 82, 255)
        val cLit = rgba(176, 102, 52, 255)
        val cMid = rgba(132, 68, 34, 255)
        val cShade = rgba(76, 38, 20, 255)
        val cShadowBase = rgba(42, 22, 14, 210)
        val step = 2

        for (m in track.definition.dirtMounds) {
            val r = m.radius
            val minX = ((m.x - r).toInt() / step) * step
            val maxX = ((m.x + r).toInt() / step) * step
            val minY = ((m.y - r).toInt() / step) * step
            val maxY = ((m.y + r).toInt() / step) * step

            for (wy in minY..maxY step step) {
                if (wy < 0 || wy >= h) continue
                val pyTopDown = h - 1 - wy
                val dy = wy - m.y
                for (wx in minX..maxX step step) {
                    if (wx < 0 || wx >= w) continue
                    // Never paint mound texture over drivable clay surface
                    if (track.sampleWallDist(wx.toFloat(), wy.toFloat()) > -2f) continue
                    val dx = wx - m.x
                    val d = hypot(dx.toDouble(), dy.toDouble()).toFloat()
                    if (d > r) continue
                    val u = d / maxOf(1f, r)
                    val bx = (wx / step) and 3
                    val by = (wy / step) and 3
                    val dither = bayer4[by * 4 + bx]
                    // Light coming from top-left (-X, +Y in Y-up world coordinates)
                    val litDir = ((-dx * 0.68f + dy * 0.73f) / maxOf(1f, d))
                    val col = when {
                        u < 0.22f -> if (dither < 10) cCrest else cLit
                        u > 0.88f -> if (litDir < -0.15f) cShadowBase else if (dither < 9) cShade else cShadowBase
                        litDir > 0.35f -> if (u < 0.62f || dither < 9) cLit else cMid
                        litDir > -0.15f -> if (dither < 9) cMid else cShade
                        else -> if (u > 0.55f || dither < 7) cShade else cShadowBase
                    }
                    drawBlock2x2(pixmap, wx, pyTopDown, w, col)
                }
            }
        }
    }

    private fun bakeInfieldProps(pixmap: Pixmap, dressing: StadiumDressing, w: Int, h: Int) {
        val cGrassDark = rgba(36, 72, 34, 235)
        val cGrassMid = rgba(58, 108, 46, 235)
        val cGrassTip = rgba(96, 146, 62, 230)
        val cGrateRim = rgba(64, 74, 88, 235)
        val cGrateSlit = rgba(16, 20, 28, 240)
        val cChalk = rgba(226, 214, 192, 118)
        val cPebbleDark = rgba(44, 24, 16, 215)
        val cPebbleLight = rgba(132, 78, 48, 210)

        for (prop in dressing.infieldProps) {
            val cx = (prop.x.toInt() / 2) * 2
            val cy = (prop.y.toInt() / 2) * 2
            when (prop.kind) {
                InfieldPropKind.GRASS_TUFT -> {
                    // 16-bit 2x2-pixel grass tuft cluster
                    drawBlockSafe(pixmap, cx - 4, h - 1 - cy, w, h, cGrassDark)
                    drawBlockSafe(pixmap, cx, h - 1 - cy, w, h, cGrassDark)
                    drawBlockSafe(pixmap, cx + 4, h - 1 - cy, w, h, cGrassDark)
                    drawBlockSafe(pixmap, cx - 2, h - 1 - (cy + 2), w, h, cGrassMid)
                    drawBlockSafe(pixmap, cx + 2, h - 1 - (cy + 2), w, h, cGrassMid)
                    drawBlockSafe(pixmap, cx - 4, h - 1 - (cy + 4), w, h, cGrassTip)
                    drawBlockSafe(pixmap, cx + 2, h - 1 - (cy + 4), w, h, cGrassTip)
                }
                InfieldPropKind.DRAIN_GRATE -> {
                    for (dy in -6..6 step 2) {
                        for (dx in -6..6 step 2) {
                            val isEdge = abs(dx) == 6 || abs(dy) == 6
                            val isBar = dx == 0 || dy == -2 || dy == 2
                            val col = if (isEdge || isBar) cGrateRim else cGrateSlit
                            drawBlockSafe(pixmap, cx + dx, h - 1 - (cy + dy), w, h, col)
                        }
                    }
                }
                InfieldPropKind.CHALK_CROSS -> {
                    // Faint painted stadium infield yardage / crew mark
                    for (d in -8..8 step 2) {
                        drawBlockSafe(pixmap, cx + d, h - 1 - cy, w, h, cChalk)
                        drawBlockSafe(pixmap, cx, h - 1 - (cy + d), w, h, cChalk)
                    }
                    // Subtle outer chalk ring ticks
                    for (a in 0 until 8) {
                        val rad = a * Math.PI * 0.25
                        val rx = cx + ((cos(rad) * 12.0).toInt() / 2) * 2
                        val ry = cy + ((sin(rad) * 12.0).toInt() / 2) * 2
                        drawBlockSafe(pixmap, rx, h - 1 - ry, w, h, cChalk)
                    }
                }
                InfieldPropKind.PEBBLE_CLUSTER -> {
                    drawBlockSafe(pixmap, cx - 4, h - 1 - (cy - 2), w, h, cPebbleDark)
                    drawBlockSafe(pixmap, cx - 4, h - 1 - cy, w, h, cPebbleLight)
                    drawBlockSafe(pixmap, cx + 2, h - 1 - (cy + 2), w, h, cPebbleDark)
                    drawBlockSafe(pixmap, cx + 4, h - 1 - (cy - 2), w, h, cPebbleLight)
                    drawBlockSafe(pixmap, cx, h - 1 - (cy - 4), w, h, cPebbleDark)
                }
                InfieldPropKind.SPARE_TIRE -> {
                    // Ground shadow + dark tire ring baked cleanly (sprite drawn on top in RaceRenderer)
                    for (dy in -10..10 step 2) {
                        for (dx in -10..10 step 2) {
                            if (hypot(dx.toDouble(), dy.toDouble()) <= 9.5) {
                                drawBlockSafe(pixmap, cx + dx + 2, h - 1 - (cy + dy - 2), w, h, rgba(12, 8, 12, 115))
                            }
                        }
                    }
                }
            }
        }
    }

    private fun drawBlock2x2(pixmap: Pixmap, wx: Int, pyTopDown: Int, w: Int, color: Int) {
        pixmap.drawPixel(wx, pyTopDown, color)
        if (wx + 1 < w) pixmap.drawPixel(wx + 1, pyTopDown, color)
        if (pyTopDown - 1 >= 0) {
            pixmap.drawPixel(wx, pyTopDown - 1, color)
            if (wx + 1 < w) pixmap.drawPixel(wx + 1, pyTopDown - 1, color)
        }
    }

    private fun drawBlockSafe(pixmap: Pixmap, wx: Int, pyTopDown: Int, w: Int, h: Int, color: Int) {
        if (wx < 0 || wx >= w || pyTopDown < 0 || pyTopDown >= h) return
        drawBlock2x2(pixmap, wx, pyTopDown, w, color)
    }

    private fun rgba(r: Int, g: Int, b: Int, a: Int): Int =
        Color.rgba8888(r / 255f, g / 255f, b / 255f, a / 255f)
}
