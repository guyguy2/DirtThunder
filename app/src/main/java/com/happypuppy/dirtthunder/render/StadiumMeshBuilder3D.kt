package com.happypuppy.dirtthunder.render

import com.badlogic.gdx.graphics.Color
import com.badlogic.gdx.graphics.Mesh
import com.badlogic.gdx.graphics.VertexAttribute
import com.badlogic.gdx.graphics.VertexAttributes
import com.happypuppy.dirtthunder.sim.BakedTrack
import com.happypuppy.dirtthunder.sim.TruckArchetype
import com.happypuppy.dirtthunder.sim.Tuning
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Procedural OpenGL ES 3D mesh generator for Dirt Thunder's ~45-degree angled stadium view:
 * - Sculpted 3D dirt track terrain mesh (berms, ski-jump ramps, moguls, recessed mud/water)
 * - 3D stadium bowl retaining walls, stepped grandstands with colorful 16-bit crowd rows, and 4 floodlight towers
 * - Chunky 3D arcade 4x4 trophy trucks (per team livery) + steerable spinning knobby wheels
 * - 3D stacked red/white tire barriers, overhead checkered start/finish gantry arch, Cash & Nitro 3D pickups
 * - Soft ground shadow disc and unit cube for 3D rising particles/skids
 *
 * All meshes use 16-bit indices and compact vertex buffers for 60 fps mobile OpenGL ES performance.
 */
object StadiumMeshBuilder3D {

    private const val TERRAIN_COLS = 96
    private const val TERRAIN_ROWS = 58

    private val terrainAttributes = VertexAttributes(
        VertexAttribute(VertexAttributes.Usage.Position, 3, "a_position"),
        VertexAttribute(VertexAttributes.Usage.Normal, 3, "a_normal"),
        VertexAttribute(VertexAttributes.Usage.TextureCoordinates, 2, "a_texCoord0"),
        VertexAttribute(VertexAttributes.Usage.ColorPacked, 4, "a_color"),
    )

    private val texturedWallAttributes = VertexAttributes(
        VertexAttribute(VertexAttributes.Usage.Position, 3, "a_position"),
        VertexAttribute(VertexAttributes.Usage.Normal, 3, "a_normal"),
        VertexAttribute(VertexAttributes.Usage.TextureCoordinates, 2, "a_texCoord0"),
    )

    private val solidAttributes = VertexAttributes(
        VertexAttribute(VertexAttributes.Usage.Position, 3, "a_position"),
        VertexAttribute(VertexAttributes.Usage.Normal, 3, "a_normal"),
        VertexAttribute(VertexAttributes.Usage.ColorPacked, 4, "a_color"),
    )

    /**
     * Builds the sculpted 3D dirt terrain mesh for a BakedTrack (136x80 grid = 11,097 vertices).
     * Encodes wetness in vertex color R, inside-texture mask in G, and soft AO in B.
     */
    fun buildTerrainMesh(track: BakedTrack): Mesh {
        val vertsX = TERRAIN_COLS + 1
        val vertsZ = TERRAIN_ROWS + 1
        val vertCount = vertsX * vertsZ
        val floatsPerVert = 9 // 3 pos + 3 norm + 2 uv + 1 packed color
        val vertices = FloatArray(vertCount * floatsPerVert)
        val indices = ShortArray(TERRAIN_COLS * TERRAIN_ROWS * 6)

        val simMinX = -90f
        val simMaxX = Tuning.WORLD_W + 90f
        val simMinY = -75f
        val simMaxY = Tuning.WORLD_H + 75f

        val normal = FloatArray(3)
        val tmpColor = Color()
        var vIdx = 0

        for (rz in 0 until vertsZ) {
            val tz = rz.toFloat() / TERRAIN_ROWS.toFloat()
            val simY = simMinY + (simMaxY - simMinY) * tz
            val worldZ = TerrainHeightfield.toWorldZ(simY)
            val v = 1f - (simY / Tuning.WORLD_H)

            for (cx in 0 until vertsX) {
                val tx = cx.toFloat() / TERRAIN_COLS.toFloat()
                val simX = simMinX + (simMaxX - simMinX) * tx
                val worldX = TerrainHeightfield.toWorldX(simX)
                val u = simX / Tuning.WORLD_W

                val inTex = simX in 0f..Tuning.WORLD_W && simY in 0f..Tuning.WORLD_H
                val h = if (inTex) {
                    TerrainHeightfield.sampleHeight(track, simX, simY)
                } else {
                    TerrainHeightfield.INFIELD_FLOOR_Y
                }
                if (inTex) {
                    TerrainHeightfield.sampleNormal(track, simX, simY, normal)
                } else {
                    normal[0] = 0f
                    normal[1] = 1f
                    normal[2] = 0f
                }

                val wetness = if (inTex) TerrainHeightfield.sampleWetness(track, simX, simY) else 0.04f
                val dist = if (inTex) TerrainHeightfield.sampleSmoothWallDist(track, simX, simY) else -60f
                // Subtle crevice AO at berm base and mud pits
                val ao = when {
                    dist in -20f..-12f -> 0.78f
                    h < -2.2f -> 0.84f
                    else -> 1.0f
                }
                tmpColor.set(wetness, if (inTex) 1f else 0f, ao, 1f)

                vertices[vIdx++] = worldX
                vertices[vIdx++] = h
                vertices[vIdx++] = worldZ
                vertices[vIdx++] = normal[0]
                vertices[vIdx++] = normal[1]
                vertices[vIdx++] = normal[2]
                vertices[vIdx++] = u.coerceIn(0f, 1f)
                vertices[vIdx++] = v.coerceIn(0f, 1f)
                vertices[vIdx++] = tmpColor.toFloatBits()
            }
        }

        var iIdx = 0
        for (rz in 0 until TERRAIN_ROWS) {
            for (cx in 0 until TERRAIN_COLS) {
                val i00 = (rz * vertsX + cx).toShort()
                val i10 = (rz * vertsX + cx + 1).toShort()
                val i01 = ((rz + 1) * vertsX + cx).toShort()
                val i11 = ((rz + 1) * vertsX + cx + 1).toShort()
                // Counter-clockwise when viewed from +Y above (since +rz moves toward -Z north!)
                indices[iIdx++] = i00
                indices[iIdx++] = i10
                indices[iIdx++] = i11
                indices[iIdx++] = i00
                indices[iIdx++] = i11
                indices[iIdx++] = i01
            }
        }

        return Mesh(true, vertCount, indices.size, terrainAttributes).apply {
            setVertices(vertices)
            setIndices(indices)
        }
    }

    /**
     * Builds the structural 3D stadium surround: dark concrete retaining wall coping,
     * stadium upper roof fascia, and 4 steel-truss corner floodlight towers positioned
     * so their glowing lamp banks frame the upper 45-degree arena view.
     * Crowd slopes and sponsor wall panels are rendered with dedicated 16-bit textured meshes!
     */
    fun buildStadiumBowlMesh(): Mesh {
        val b = SolidBuilder(3200)

        val cConcreteDark = Color.valueOf("131A2C")
        val cConcreteMid = Color.valueOf("1E293B")
        val cWallTop = Color.valueOf("334155")
        val cTowerSteel = Color.valueOf("475569")
        val cTowerDark = Color.valueOf("1E293B")
        val cLampHousing = Color.valueOf("94A3B8")
        val cLampGlow = Color.valueOf("FEF08A")

        // 1. Concrete retaining wall structural backing & top coping rail (North, West, East)
        b.addBox(0f, 11f, -260f, 1136f, 26f, 12f, cConcreteDark)
        b.addBox(0f, 25f, -257f, 1140f, 3.5f, 18f, cWallTop)

        b.addBox(-556f, 11f, 10f, 12f, 26f, 556f, cConcreteDark)
        b.addBox(-553f, 25f, 10f, 18f, 3.5f, 558f, cWallTop)

        b.addBox(556f, 11f, 10f, 12f, 26f, 556f, cConcreteDark)
        b.addBox(553f, 25f, 10f, 18f, 3.5f, 558f, cWallTop)

        // Upper dark stadium fascia & guardrail behind the sloped crowd stands
        b.addBox(0f, 124f, -412f, 1340f, 12f, 24f, cConcreteDark)
        b.addBox(-686f, 94f, -20f, 16f, 12f, 660f, cConcreteDark)
        b.addBox(686f, 94f, -20f, 16f, 12f, 660f, cConcreteDark)
        // Subtle metal handrail bar along top of retaining wall
        b.addBox(0f, 30f, -254f, 1120f, 1.4f, 1.6f, cConcreteMid)
        b.addBox(-549f, 30f, 10f, 1.6f, 1.4f, 540f, cConcreteMid)
        b.addBox(549f, 30f, 10f, 1.6f, 1.4f, 540f, cConcreteMid)

        // 2. Four Steel-Truss Floodlight Towers positioned cleanly inside the 45-degree stadium frame
        val northTowers = arrayOf(
            floatArrayOf(-440f, -274f),
            floatArrayOf(440f, -274f),
        )
        for (pos in northTowers) {
            val tx = pos[0]
            val tz = pos[1]
            b.addBox(tx, 12f, tz, 20f, 24f, 20f, cConcreteDark)
            b.addCylinderY(tx - 6f, 64f, tz, 3.2f, 104f, 8, cTowerSteel)
            b.addCylinderY(tx + 6f, 64f, tz, 3.2f, 104f, 8, cTowerSteel)
            b.addBox(tx, 46f, tz, 15f, 3f, 5f, cTowerDark)
            b.addBox(tx, 76f, tz, 15f, 3f, 5f, cTowerDark)
            // Angled floodlight bank head at Y = 114 (clearly visible at upper-left & upper-right!)
            b.addBox(tx, 114f, tz + 4f, 52f, 16f, 12f, cTowerDark)
            b.addBox(tx, 114f, tz + 10.5f, 48f, 13f, 2.5f, cLampHousing)
            for (l in -2..2) {
                b.addBox(tx + l * 9.0f, 114f, tz + 12.2f, 6.8f, 9.5f, 1.8f, cLampGlow)
            }
        }

        // Two flanking mid-wing light stanchions
        for (side in intArrayOf(-1, 1)) {
            val tx = side * 562f
            val tz = 95f
            b.addBox(tx, 10f, tz, 18f, 20f, 18f, cConcreteDark)
            b.addCylinderY(tx, 60f, tz, 4.2f, 100f, 8, cTowerSteel)
            b.addBox(tx, 108f, tz, 12f, 16f, 40f, cTowerDark)
            b.addBox(tx - side * 7f, 108f, tz, 2.5f, 12f, 34f, cLampGlow)
        }

        return b.build()
    }

    /**
     * UV-mapped 3D sloped grandstand bleachers wrapping North, West, and East
     * for crisp 16-bit crowd pixel art (`stadium_crowd_tier.png`).
     */
    fun buildTexturedCrowdMesh(): Mesh {
        val tb = TexturedBuilder(48)
        // North grandstands sloping up from (Y=26, Z=-262) to (Y=120, Z=-402)
        val nNy = 0.83f
        val nNz = 0.56f
        tb.addQuad(
            -562f, 26f, -262f, 0f, 1f,
            562f, 26f, -262f, 4.0f, 1f,
            682f, 120f, -402f, 4.0f, 0f,
            -682f, 120f, -402f, 0f, 0f,
            0f, nNy, nNz,
        )
        // West wing grandstands sloping up from (X=-560, Y=26) to (X=-680, Y=94)
        tb.addQuad(
            -560f, 26f, 286f, 0f, 1f,
            -560f, 26f, -262f, 2.0f, 1f,
            -680f, 94f, -402f, 2.0f, 0f,
            -680f, 94f, 310f, 0f, 0f,
            0.52f, 0.85f, 0f,
        )
        // East wing grandstands sloping up from (X=+560, Y=26) to (X=+680, Y=94)
        tb.addQuad(
            560f, 26f, -262f, 0f, 1f,
            560f, 26f, 286f, 2.0f, 1f,
            680f, 94f, 310f, 2.0f, 0f,
            680f, 94f, -402f, 0f, 0f,
            -0.52f, 0.85f, 0f,
        )
        return tb.build()
    }

    /**
     * UV-mapped 3D concrete retaining wall sponsor banners wrapping North, West, and East
     * (`stadium_wall_banners.png`).
     */
    fun buildTexturedSponsorWallMesh(): Mesh {
        val tb = TexturedBuilder(48)
        // North inner retaining wall face (facing +Z south toward camera)
        tb.addQuad(
            -548f, -2f, -252.5f, 0f, 1f,
            548f, -2f, -252.5f, 10.0f, 1f,
            548f, 24f, -252.5f, 10.0f, 0f,
            -548f, 24f, -252.5f, 0f, 0f,
            0f, 0f, 1f,
        )
        // West inner retaining wall face (facing +X east)
        tb.addQuad(
            -548.5f, -2f, 286f, 0f, 1f,
            -548.5f, -2f, -252.5f, 5.0f, 1f,
            -548.5f, 24f, -252.5f, 5.0f, 0f,
            -548.5f, 24f, 286f, 0f, 0f,
            1f, 0f, 0f,
        )
        // East inner retaining wall face (facing -X west)
        tb.addQuad(
            548.5f, -2f, -252.5f, 0f, 1f,
            548.5f, -2f, 286f, 5.0f, 1f,
            548.5f, 24f, 286f, 5.0f, 0f,
            548.5f, 24f, -252.5f, 0f, 0f,
            -1f, 0f, 0f,
        )
        return tb.build()
    }

    /**
     * Builds a chunky 3D retro-arcade trophy truck chassis (nose pointing +X, up +Y, width Z).
     * Wheels are rendered separately so they visibly spin and steer!
     */
    fun buildTruckChassisMesh(archetype: TruckArchetype): Mesh {
        val b = SolidBuilder(1200)

        val bodyColor = when (archetype) {
            TruckArchetype.PLAYER_RED -> Color.valueOf("EF4444")
            TruckArchetype.STEEL_ACE -> Color.valueOf("CBD5E1")
            TruckArchetype.COBALT_BRAWLER -> Color.valueOf("3B82F6")
            TruckArchetype.AMBER_DRIFTER -> Color.valueOf("F59E0B")
        }
        val bodyDark = Color(bodyColor.r * 0.72f, bodyColor.g * 0.72f, bodyColor.b * 0.72f, 1f)
        val stripeColor = when (archetype) {
            TruckArchetype.PLAYER_RED -> Color.valueOf("F8FAFC")
            TruckArchetype.STEEL_ACE -> Color.valueOf("1E293B")
            TruckArchetype.COBALT_BRAWLER -> Color.valueOf("F8FAFC")
            TruckArchetype.AMBER_DRIFTER -> Color.valueOf("0F172A")
        }
        val rollBarColor = when (archetype) {
            TruckArchetype.STEEL_ACE -> Color.valueOf("F59E0B")
            else -> Color.valueOf("E2E8F0")
        }

        val cChassis = Color.valueOf("1E293B")
        val cWindow = Color.valueOf("0F172A")
        val cWindowHighlight = Color.valueOf("38BDF8")
        val cBedDark = Color.valueOf("111827")
        val cChrome = Color.valueOf("CBD5E1")
        val cHeadlight = Color.valueOf("FEF9C3")
        val cTailLight = Color.valueOf("FB7185")
        val cRoofLamp = Color.valueOf("FACC15")

        // Dark raised steel chassis frame & front/rear axles
        b.addBox(0f, 5.2f, 0f, 30f, 3.2f, 12f, cChassis)
        b.addBox(10.5f, 5.2f, 0f, 3.2f, 2.6f, 20f, cChassis)
        b.addBox(-10.5f, 5.2f, 0f, 3.2f, 2.6f, 20f, cChassis)

        // Main lower pickup body (hood + side panels + bed sides)
        b.addBox(0.5f, 9.2f, 0f, 34.5f, 5.2f, 17.5f, bodyColor)
        // Flared rugged wheel-arch fenders
        b.addBox(10.5f, 10.6f, 8.8f, 10.5f, 2.6f, 3.4f, bodyDark)
        b.addBox(10.5f, 10.6f, -8.8f, 10.5f, 2.6f, 3.4f, bodyDark)
        b.addBox(-10.5f, 10.6f, 8.8f, 10.5f, 2.6f, 3.4f, bodyDark)
        b.addBox(-10.5f, 10.6f, -8.8f, 10.5f, 2.6f, 3.4f, bodyDark)

        // Hood center bulge + crisp twin racing stripe on hood
        b.addBox(10.5f, 12.1f, 0f, 13.5f, 1.4f, 13.5f, bodyColor)
        b.addBox(10.5f, 12.9f, -2.1f, 13.0f, 0.5f, 2.0f, stripeColor)
        b.addBox(10.5f, 12.9f, 2.1f, 13.0f, 0.5f, 2.0f, stripeColor)

        // Cab (windshield + roof + side glass + racing stripes on roof)
        b.addBox(-1.0f, 14.8f, 0f, 12.5f, 6.2f, 14.5f, bodyColor)
        b.addBox(-1.0f, 18.1f, -2.1f, 11.8f, 0.5f, 2.0f, stripeColor)
        b.addBox(-1.0f, 18.1f, 2.1f, 11.8f, 0.5f, 2.0f, stripeColor)
        // Dark windshield + bright cyan arcade glass sheen + side windows
        b.addBox(5.1f, 14.8f, 0f, 1.2f, 4.4f, 12.6f, cWindow)
        b.addBox(5.5f, 15.6f, -2.5f, 0.8f, 1.4f, 4.8f, cWindowHighlight)
        b.addBox(-1.0f, 15.0f, 7.35f, 9.2f, 3.8f, 0.6f, cWindow)
        b.addBox(-1.0f, 15.0f, -7.35f, 9.2f, 3.8f, 0.6f, cWindow)
        b.addBox(-7.2f, 15.0f, 0f, 0.8f, 3.6f, 11.5f, cWindow)

        // Recessed dark pickup bed + tucked spare tire
        b.addBox(-12.2f, 11.6f, 0f, 9.6f, 1.2f, 13.0f, cBedDark)
        b.addCylinderY(-12.2f, 12.9f, 0f, 4.3f, 2.4f, 10, cChassis)
        b.addCylinderY(-12.2f, 13.1f, 0f, 2.0f, 2.6f, 8, cChrome)

        // Tubular off-road roll cage behind cab + diagonal braces into bed
        b.addBox(-7.8f, 16.0f, -6.2f, 1.5f, 8.2f, 1.5f, rollBarColor)
        b.addBox(-7.8f, 16.0f, 6.2f, 1.5f, 8.2f, 1.5f, rollBarColor)
        b.addBox(-7.8f, 19.6f, 0f, 1.5f, 1.5f, 13.8f, rollBarColor)
        b.addBox(-11.5f, 15.2f, -5.8f, 6.8f, 1.3f, 1.3f, rollBarColor)
        b.addBox(-11.5f, 15.2f, 5.8f, 6.8f, 1.3f, 1.3f, rollBarColor)

        // 4 glowing rally lamps mounted across the roof lightbar
        for (i in -1..2) {
            val lz = (i - 0.5f) * 3.1f
            b.addBox(-7.0f, 20.6f, lz, 1.9f, 1.8f, 1.9f, cRoofLamp)
        }

        // Front steel bull-bar + bright headlight pods
        b.addBox(18.0f, 8.2f, 0f, 2.2f, 3.4f, 16.0f, cChrome)
        b.addBox(17.9f, 10.2f, -5.6f, 1.4f, 2.1f, 3.4f, cHeadlight)
        b.addBox(17.9f, 10.2f, 5.6f, 1.4f, 2.1f, 3.4f, cHeadlight)

        // Rear steel bumper + twin red brake light bars
        b.addBox(-17.4f, 7.6f, 0f, 1.8f, 2.6f, 16.8f, cChrome)
        b.addBox(-17.1f, 10.0f, -5.8f, 1.2f, 2.0f, 3.4f, cTailLight)
        b.addBox(-17.1f, 10.0f, 5.8f, 1.2f, 2.0f, 3.4f, cTailLight)

        return b.build()
    }

    /**
     * Chunky oversized knobby off-road 3D wheel (rotates around local Z axle, steers around local Y).
     */
    fun buildWheelMesh(): Mesh {
        val b = SolidBuilder(260)
        val cRubber = Color.valueOf("151922")
        val cTread = Color.valueOf("262E3D")
        val cRim = Color.valueOf("CBD5E1")
        val cHub = Color.valueOf("475569")

        // Main chunky rubber tire cylinder along Z axis
        b.addCylinderZ(0f, 0f, 0f, 6.5f, 5.5f, 12, cRubber)
        // Alloy rim & hubcap
        b.addCylinderZ(0f, 0f, 0f, 3.4f, 5.85f, 10, cRim)
        b.addCylinderZ(0f, 0f, 0f, 1.5f, 6.1f, 8, cHub)

        // 6 bold knobby tread lugs around circumference so wheel spin is clearly visible!
        for (i in 0 until 6) {
            val a = i * (PI.toFloat() * 2f / 6f)
            val lx = cos(a.toDouble()).toFloat() * 6.3f
            val ly = sin(a.toDouble()).toFloat() * 6.3f
            b.addBox(lx, ly, 0f, 2.2f, 2.2f, 5.2f, cTread)
        }
        return b.build()
    }

    /**
     * Stacked 3-tire red-and-white striped racing tire barrier.
     */
    fun buildTireBarrierMesh(): Mesh {
        val b = SolidBuilder(360)
        val cRed = Color.valueOf("DC2626")
        val cWhite = Color.valueOf("F8FAFC")
        val cInner = Color.valueOf("0F172A")

        b.addCylinderY(0f, 3.2f, 0f, 13.0f, 6.2f, 12, cRed)
        b.addCylinderY(0f, 9.4f, 0f, 12.6f, 6.2f, 12, cWhite)
        b.addCylinderY(0f, 15.6f, 0f, 12.2f, 6.2f, 12, cRed)
        b.addCylinderY(0f, 18.8f, 0f, 6.2f, 1.4f, 10, cInner)
        return b.build()
    }

    /**
     * Overhead 3D checkered Start/Finish gantry arch (span centered along local Z of width 1.0, scaled by road width).
     */
    fun buildGantryArchMesh(): Mesh {
        val b = SolidBuilder(520)
        val cSteel = Color.valueOf("334155")
        val cSteelLight = Color.valueOf("64748B")
        val cWhite = Color.valueOf("F8FAFC")
        val cBlack = Color.valueOf("0F172A")
        val cAmber = Color.valueOf("FACC15")

        // Left & right steel truss legs at z = -0.52 and z = +0.52 (scaled in Z by track span)
        // Note: build at canonical span = 112f so columns keep crisp square cross-sections without Z-stretching!
        val halfSpan = 58f
        b.addBox(0f, 24f, -halfSpan, 8f, 52f, 8f, cSteel)
        b.addBox(0f, 24f, halfSpan, 8f, 52f, 8f, cSteel)
        b.addBox(0f, 4f, -halfSpan, 13f, 8f, 13f, cSteelLight)
        b.addBox(0f, 4f, halfSpan, 13f, 8f, 13f, cSteelLight)

        // Overhead steel bridge beam spanning across the track at Y = 46..58 (wider for 45-deg readability)
        b.addBox(0f, 52f, 0f, 15f, 13f, halfSpan * 2f + 12f, cSteel)

        // Crisp checkered banner tiles on both sides & top trim of the overhead gantry
        val tiles = 12
        val tileW = (halfSpan * 2f - 8f) / tiles
        for (i in 0 until tiles) {
            val tz = -(halfSpan - 4f) + (i + 0.5f) * tileW
            val topCol = if ((i and 1) == 0) cWhite else cBlack
            val botCol = if ((i and 1) == 0) cBlack else cWhite
            b.addBox(7.8f, 54.8f, tz, 1.0f, 5.2f, tileW * 0.96f, topCol)
            b.addBox(7.8f, 49.4f, tz, 1.0f, 5.2f, tileW * 0.96f, botCol)
            b.addBox(-7.8f, 54.8f, tz, 1.0f, 5.2f, tileW * 0.96f, topCol)
            b.addBox(-7.8f, 49.4f, tz, 1.0f, 5.2f, tileW * 0.96f, botCol)
            b.addBox(0f, 58.8f, tz, 14.2f, 0.8f, tileW * 0.96f, topCol)
        }

        // 3 amber stadium signal beacons atop the gantry
        for (i in -1..1) {
            b.addBox(0f, 61.5f, i * 24f, 7f, 5.5f, 8.5f, cAmber)
        }
        return b.build()
    }

    /**
     * Colorful overhead pennant flag arch inspired by classic arcade off-road canyon gates.
     * Built at canonical half-span = 48f along local Z; scaled in Z per BannerArchDef.halfSpan.
     */
    fun buildBannerArchMesh(): Mesh {
        val b = SolidBuilder(360)
        val cWhite = Color.valueOf("F8FAFC")
        val cPoleShade = Color.valueOf("CBD5E1")
        val cBlueFlag = Color.valueOf("2563EB")
        val cFlagRed = Color.valueOf("EF4444")
        val cFlagYellow = Color.valueOf("FACC15")
        val cFlagBlue = Color.valueOf("3B82F6")
        val flagColors = arrayOf(cFlagRed, cFlagYellow, cFlagBlue, cWhite)

        val halfSpan = 48f
        val poleH = 44f
        // Left & right white poles with concrete footings
        b.addBox(0f, 3f, -halfSpan, 6.5f, 6f, 6.5f, cPoleShade)
        b.addBox(0f, 3f, halfSpan, 6.5f, 6f, 6.5f, cPoleShade)
        b.addBox(0f, poleH * 0.5f, -halfSpan, 2.8f, poleH, 2.8f, cWhite)
        b.addBox(0f, poleH * 0.5f, halfSpan, 2.8f, poleH, 2.8f, cWhite)
        // Small vertical blue accent pennants at the pole tips
        b.addBox(0f, poleH + 3.5f, -halfSpan - 3.0f, 1.4f, 6.5f, 5.5f, cBlueFlag)
        b.addBox(0f, poleH + 3.5f, halfSpan + 3.0f, 1.4f, 6.5f, 5.5f, cBlueFlag)

        // Overhead taut white banner wire
        b.addBox(0f, poleH - 3.5f, 0f, 2.0f, 2.0f, halfSpan * 2f + 2f, cWhite)

        // 7 alternating colorful triangular/stepped pennant flags hanging below the wire
        val count = 7
        val usable = halfSpan * 2f - 14f
        for (i in 0 until count) {
            val fz = -usable * 0.5f + (i.toFloat() / (count - 1)) * usable
            val col = flagColors[i % flagColors.size]
            b.addBox(0f, poleH - 7.0f, fz, 1.5f, 5.0f, 6.8f, col)
            b.addBox(0f, poleH - 11.0f, fz, 1.5f, 3.2f, 3.8f, col)
        }
        return b.build()
    }

    /**
     * Iconic elevated white-and-blue starter booth with ladder rungs and green-jacket flag official.
     */
    fun buildStarterBoothMesh(): Mesh {
        val b = SolidBuilder(260)
        val cWhite = Color.valueOf("F8FAFC")
        val cBlue = Color.valueOf("2563EB")
        val cSlate = Color.valueOf("1E293B")
        val cGreen = Color.valueOf("22C55E")
        val cSkin = Color.valueOf("FDBA74")
        val cDark = Color.valueOf("0F172A")

        // Base legs
        b.addBox(-7f, 11f, -7f, 2.6f, 22f, 2.6f, cWhite)
        b.addBox(7f, 11f, -7f, 2.6f, 22f, 2.6f, cWhite)
        b.addBox(-7f, 11f, 7f, 2.6f, 22f, 2.6f, cWhite)
        b.addBox(7f, 11f, 7f, 2.6f, 22f, 2.6f, cWhite)

        // Platform + dark-blue lower trim + crisp white safety wall box
        b.addBox(0f, 21f, 0f, 19f, 2.5f, 19f, cBlue)
        b.addBox(0f, 27.5f, 0f, 18.5f, 11f, 18.5f, cWhite)
        b.addBox(0f, 33.4f, 0f, 19.2f, 1.8f, 19.2f, cBlue)
        // Recessed open top
        b.addBox(0f, 28.5f, 0f, 14f, 10f, 14f, cSlate)

        // Front ladder rails & rungs on +Z face
        b.addBox(-3.6f, 11f, 9.6f, 1.1f, 22f, 1.1f, cDark)
        b.addBox(3.6f, 11f, 9.6f, 1.1f, 22f, 1.1f, cDark)
        for (r in 0 until 5) {
            b.addBox(0f, 4f + r * 4.2f, 9.6f, 7.6f, 1.0f, 1.0f, cWhite)
        }

        // Starter official wearing bright green jacket holding checkered starter flag
        b.addBox(0f, 36.5f, 0f, 6.2f, 7.5f, 4.6f, cGreen)
        b.addBox(0f, 42.2f, 0f, 4.6f, 4.6f, 4.6f, cSkin)
        b.addBox(0f, 44.6f, 0f, 5.2f, 1.4f, 5.2f, cDark)
        // Raised arm + small white/black starter flag
        b.addBox(5.2f, 39.5f, 0f, 4.5f, 1.8f, 1.8f, cGreen)
        b.addBox(8.2f, 43.2f, 0f, 1.0f, 8.2f, 1.0f, cDark)
        b.addBox(11.4f, 45.2f, 0f, 5.6f, 4.0f, 0.8f, cWhite)
        b.addBox(10.0f, 46.2f, 0f, 2.8f, 2.0f, 1.0f, cDark)
        b.addBox(12.8f, 44.2f, 0f, 2.8f, 2.0f, 1.0f, cDark)

        return b.build()
    }

    /**
     * Builds all dark timber/iron inner guardrails for a track in one single static draw call.
     */
    fun buildGuardrailsMesh(track: BakedTrack): Mesh? {
        val rails = track.definition.guardrails
        if (rails.isEmpty()) return null
        val b = SolidBuilder(rails.size * 180)
        val cRail = Color.valueOf("3B2314")
        val cRailTop = Color.valueOf("6B4226")
        val cPost = Color.valueOf("1F140E")

        for (g in rails) {
            val dx = g.x2 - g.x1
            val dy = g.y2 - g.y1
            val len = sqrt(dx * dx + dy * dy).coerceAtLeast(1f)
            val ux = dx / len
            val uy = dy / len
            val postCount = ((len / 22f).toInt()).coerceAtLeast(2)

            // Fence posts along segment
            for (i in 0..postCount) {
                val frac = i.toFloat() / postCount
                val sx = g.x1 + dx * frac
                val sy = g.y1 + dy * frac
                val wx = TerrainHeightfield.toWorldX(sx)
                val wz = TerrainHeightfield.toWorldZ(sy)
                val wy = TerrainHeightfield.sampleHeight(track, sx, sy)
                b.addBox(wx, wy + 7f, wz, 2.4f, 15f, 2.4f, cPost)
            }

            // Two horizontal rails connecting consecutive posts
            val steps = ((len / 22f).toInt()).coerceAtLeast(1)
            for (i in 0 until steps) {
                val f0 = i.toFloat() / steps
                val f1 = (i + 1).toFloat() / steps
                val mx = g.x1 + dx * ((f0 + f1) * 0.5f)
                val my = g.y1 + dy * ((f0 + f1) * 0.5f)
                val segLen = len / steps
                val wx = TerrainHeightfield.toWorldX(mx)
                val wz = TerrainHeightfield.toWorldZ(my)
                val wy = TerrainHeightfield.sampleHeight(track, mx, my)
                if (kotlin.math.abs(ux) >= kotlin.math.abs(uy)) {
                    b.addBox(wx, wy + 12.2f, wz, segLen + 1f, 2.0f, 1.8f, cRailTop)
                    b.addBox(wx, wy + 7.2f, wz, segLen + 1f, 1.8f, 1.6f, cRail)
                } else {
                    b.addBox(wx, wy + 12.2f, wz, 1.8f, 2.0f, segLen + 1f, cRailTop)
                    b.addBox(wx, wy + 7.2f, wz, 1.6f, 1.8f, segLen + 1f, cRail)
                }
            }
        }
        return b.build()
    }

    /** Chunky spinning 3D Gold Cash Bag / Bullion pickup. */
    fun buildCashPickupMesh(): Mesh {
        val b = SolidBuilder(220)
        val cGold = Color.valueOf("FACC15")
        val cGoldDeep = Color.valueOf("CA8A04")
        val cBand = Color.valueOf("15803D")

        b.addBox(0f, 4f, 0f, 14f, 8f, 11f, cGold)
        b.addBox(0f, 9.5f, 0f, 11f, 5f, 8.5f, cGold)
        b.addBox(0f, 13.5f, 0f, 6f, 3.5f, 6f, cGoldDeep)
        b.addBox(0f, 4.2f, 0f, 4.2f, 8.4f, 11.4f, cBand)
        return b.build()
    }

    /** Chunky spinning 3D Cyan Nitro Canister pickup. */
    fun buildNitroPickupMesh(): Mesh {
        val b = SolidBuilder(260)
        val cCyan = Color.valueOf("22D3EE")
        val cCyanDeep = Color.valueOf("0891B2")
        val cChrome = Color.valueOf("F8FAFC")
        val cValve = Color.valueOf("EF4444")

        b.addCylinderY(0f, 7.5f, 0f, 5.8f, 13f, 10, cCyan)
        b.addCylinderY(0f, 1.4f, 0f, 6.1f, 2.2f, 10, cCyanDeep)
        b.addCylinderY(0f, 15.2f, 0f, 3.2f, 2.8f, 8, cChrome)
        b.addBox(0f, 17.5f, 0f, 5.4f, 1.8f, 2.2f, cValve)
        return b.build()
    }

    /** Soft circular shadow disc in XZ plane (unit radius 1.0) for ground-projected shadows. */
    fun buildShadowDiscMesh(): Mesh {
        val b = SolidBuilder(64)
        val cBlack = Color(0f, 0f, 0f, 1f)
        val segs = 14
        val center = b.addVertex(0f, 0f, 0f, 0f, 1f, 0f, cBlack)
        val ringStart = b.vertexCount
        for (i in 0 until segs) {
            val a = i * (PI.toFloat() * 2f / segs)
            b.addVertex(cos(a.toDouble()).toFloat(), 0f, sin(a.toDouble()).toFloat(), 0f, 1f, 0f, cBlack)
        }
        for (i in 0 until segs) {
            val next = (i + 1) % segs
            b.addTri(center, ringStart + next, ringStart + i)
        }
        return b.build()
    }

    /** Translucent animated 3D water surface ellipse for water traps. */
    fun buildWaterSurfaceMesh(track: BakedTrack): Mesh? {
        if (track.definition.waterPools.isEmpty()) return null
        val b = SolidBuilder(track.definition.waterPools.size * 40)
        val cCenter = Color.valueOf("38BDF8")
        val cEdge = Color.valueOf("0369A1")
        val segs = 16
        val y = TerrainHeightfield.WATER_SURFACE_Y

        for (pool in track.definition.waterPools) {
            val cx = TerrainHeightfield.toWorldX(pool.x)
            val cz = TerrainHeightfield.toWorldZ(pool.y)
            val cosA = cos(pool.angleRad.toDouble()).toFloat()
            val sinA = sin(pool.angleRad.toDouble()).toFloat()
            val centerIdx = b.addVertex(cx, y, cz, 0f, 1f, 0f, cCenter)
            val ringStart = b.vertexCount
            for (i in 0 until segs) {
                val a = i * (PI.toFloat() * 2f / segs)
                val lx = cos(a.toDouble()).toFloat() * pool.rx * 0.96f
                val ly = sin(a.toDouble()).toFloat() * pool.ry * 0.96f
                val sx = pool.x + lx * cosA - ly * sinA
                val sy = pool.y + lx * sinA + ly * cosA
                b.addVertex(TerrainHeightfield.toWorldX(sx), y, TerrainHeightfield.toWorldZ(sy), 0f, 1f, 0f, cEdge)
            }
            for (i in 0 until segs) {
                val next = (i + 1) % segs
                b.addTri(centerIdx, ringStart + next, ringStart + i)
            }
        }
        return b.build()
    }

    /** Lightweight dynamic vertex/index builder for flat/lit colored 3D arcade geometry. */
    private class SolidBuilder(initialVerts: Int) {
        private var verts = FloatArray(initialVerts * 7)
        private var indices = ShortArray(initialVerts * 3)
        var vertexCount = 0
            private set
        private var indexCount = 0

        fun addVertex(x: Float, y: Float, z: Float, nx: Float, ny: Float, nz: Float, color: Color): Int {
            val base = vertexCount * 7
            if (base + 7 > verts.size) {
                verts = verts.copyOf(verts.size * 2)
            }
            verts[base] = x
            verts[base + 1] = y
            verts[base + 2] = z
            verts[base + 3] = nx
            verts[base + 4] = ny
            verts[base + 5] = nz
            verts[base + 6] = color.toFloatBits()
            return vertexCount++
        }

        fun addTri(i0: Int, i1: Int, i2: Int) {
            if (indexCount + 3 > indices.size) {
                indices = indices.copyOf(indices.size * 2)
            }
            indices[indexCount++] = i0.toShort()
            indices[indexCount++] = i1.toShort()
            indices[indexCount++] = i2.toShort()
        }

        fun addQuad(
            x0: Float, y0: Float, z0: Float,
            x1: Float, y1: Float, z1: Float,
            x2: Float, y2: Float, z2: Float,
            x3: Float, y3: Float, z3: Float,
            nx: Float, ny: Float, nz: Float,
            color: Color,
        ) {
            val i0 = addVertex(x0, y0, z0, nx, ny, nz, color)
            val i1 = addVertex(x1, y1, z1, nx, ny, nz, color)
            val i2 = addVertex(x2, y2, z2, nx, ny, nz, color)
            val i3 = addVertex(x3, y3, z3, nx, ny, nz, color)
            addTri(i0, i1, i2)
            addTri(i0, i2, i3)
        }

        fun addBox(cx: Float, cy: Float, cz: Float, sx: Float, sy: Float, sz: Float, color: Color) {
            val hx = sx * 0.5f
            val hy = sy * 0.5f
            val hz = sz * 0.5f
            val x0 = cx - hx
            val x1 = cx + hx
            val y0 = cy - hy
            val y1 = cy + hy
            val z0 = cz - hz
            val z1 = cz + hz

            // +Y Top
            addQuad(x0, y1, z1, x1, y1, z1, x1, y1, z0, x0, y1, z0, 0f, 1f, 0f, color)
            // -Y Bottom
            addQuad(x0, y0, z0, x1, y0, z0, x1, y0, z1, x0, y0, z1, 0f, -1f, 0f, color)
            // +Z Front (south)
            addQuad(x0, y0, z1, x1, y0, z1, x1, y1, z1, x0, y1, z1, 0f, 0f, 1f, color)
            // -Z Back (north)
            addQuad(x1, y0, z0, x0, y0, z0, x0, y1, z0, x1, y1, z0, 0f, 0f, -1f, color)
            // +X Right
            addQuad(x1, y0, z1, x1, y0, z0, x1, y1, z0, x1, y1, z1, 1f, 0f, 0f, color)
            // -X Left
            addQuad(x0, y0, z0, x0, y0, z1, x0, y1, z1, x0, y1, z0, -1f, 0f, 0f, color)
        }

        fun addCylinderY(cx: Float, cy: Float, cz: Float, radius: Float, height: Float, segs: Int, color: Color) {
            val y0 = cy - height * 0.5f
            val y1 = cy + height * 0.5f
            val topCenter = addVertex(cx, y1, cz, 0f, 1f, 0f, color)
            val botCenter = addVertex(cx, y0, cz, 0f, -1f, 0f, color)

            for (i in 0 until segs) {
                val a0 = i * (PI.toFloat() * 2f / segs)
                val a1 = (i + 1) * (PI.toFloat() * 2f / segs)
                val c0 = cos(a0.toDouble()).toFloat()
                val s0 = sin(a0.toDouble()).toFloat()
                val c1 = cos(a1.toDouble()).toFloat()
                val s1 = sin(a1.toDouble()).toFloat()
                val nx = (c0 + c1) * 0.5f
                val nz = (s0 + s1) * 0.5f
                val nLen = sqrt(nx * nx + nz * nz).coerceAtLeast(1e-4f)

                // Side quad
                addQuad(
                    cx + c0 * radius, y0, cz + s0 * radius,
                    cx + c1 * radius, y0, cz + s1 * radius,
                    cx + c1 * radius, y1, cz + s1 * radius,
                    cx + c0 * radius, y1, cz + s0 * radius,
                    nx / nLen, 0f, nz / nLen,
                    color,
                )
                // Top cap
                val t0 = addVertex(cx + c0 * radius, y1, cz + s0 * radius, 0f, 1f, 0f, color)
                val t1 = addVertex(cx + c1 * radius, y1, cz + s1 * radius, 0f, 1f, 0f, color)
                addTri(topCenter, t1, t0)
                // Bottom cap
                val b0 = addVertex(cx + c0 * radius, y0, cz + s0 * radius, 0f, -1f, 0f, color)
                val b1 = addVertex(cx + c1 * radius, y0, cz + s1 * radius, 0f, -1f, 0f, color)
                addTri(botCenter, b0, b1)
            }
        }

        fun addCylinderZ(cx: Float, cy: Float, cz: Float, radius: Float, depth: Float, segs: Int, color: Color) {
            val z0 = cz - depth * 0.5f
            val z1 = cz + depth * 0.5f
            val frontCenter = addVertex(cx, cy, z1, 0f, 0f, 1f, color)
            val backCenter = addVertex(cx, cy, z0, 0f, 0f, -1f, color)

            for (i in 0 until segs) {
                val a0 = i * (PI.toFloat() * 2f / segs)
                val a1 = (i + 1) * (PI.toFloat() * 2f / segs)
                val c0 = cos(a0.toDouble()).toFloat()
                val s0 = sin(a0.toDouble()).toFloat()
                val c1 = cos(a1.toDouble()).toFloat()
                val s1 = sin(a1.toDouble()).toFloat()
                val nx = (c0 + c1) * 0.5f
                val ny = (s0 + s1) * 0.5f
                val nLen = sqrt(nx * nx + ny * ny).coerceAtLeast(1e-4f)

                addQuad(
                    cx + c0 * radius, cy + s0 * radius, z0,
                    cx + c1 * radius, cy + s1 * radius, z0,
                    cx + c1 * radius, cy + s1 * radius, z1,
                    cx + c0 * radius, cy + s0 * radius, z1,
                    nx / nLen, ny / nLen, 0f,
                    color,
                )
                val f0 = addVertex(cx + c0 * radius, cy + s0 * radius, z1, 0f, 0f, 1f, color)
                val f1 = addVertex(cx + c1 * radius, cy + s1 * radius, z1, 0f, 0f, 1f, color)
                addTri(frontCenter, f0, f1)
                val bk0 = addVertex(cx + c0 * radius, cy + s0 * radius, z0, 0f, 0f, -1f, color)
                val bk1 = addVertex(cx + c1 * radius, cy + s1 * radius, z0, 0f, 0f, -1f, color)
                addTri(backCenter, bk1, bk0)
            }
        }

        fun build(): Mesh {
            val outV = verts.copyOf(vertexCount * 7)
            val outI = indices.copyOf(indexCount)
            return Mesh(true, vertexCount, indexCount, solidAttributes).apply {
                setVertices(outV)
                setIndices(outI)
            }
        }
    }

    /** Lightweight builder for UV-mapped textured 3D stadium walls and crowd slopes. */
    private class TexturedBuilder(initialVerts: Int) {
        private var verts = FloatArray(initialVerts * 8)
        private var indices = ShortArray(initialVerts * 3)
        private var vertexCount = 0
        private var indexCount = 0

        fun addVertex(x: Float, y: Float, z: Float, nx: Float, ny: Float, nz: Float, u: Float, v: Float): Int {
            val base = vertexCount * 8
            if (base + 8 > verts.size) verts = verts.copyOf(verts.size * 2)
            verts[base] = x
            verts[base + 1] = y
            verts[base + 2] = z
            verts[base + 3] = nx
            verts[base + 4] = ny
            verts[base + 5] = nz
            verts[base + 6] = u
            verts[base + 7] = v
            return vertexCount++
        }

        fun addQuad(
            x0: Float, y0: Float, z0: Float, u0: Float, v0: Float,
            x1: Float, y1: Float, z1: Float, u1: Float, v1: Float,
            x2: Float, y2: Float, z2: Float, u2: Float, v2: Float,
            x3: Float, y3: Float, z3: Float, u3: Float, v3: Float,
            nx: Float, ny: Float, nz: Float,
        ) {
            val i0 = addVertex(x0, y0, z0, nx, ny, nz, u0, v0)
            val i1 = addVertex(x1, y1, z1, nx, ny, nz, u1, v1)
            val i2 = addVertex(x2, y2, z2, nx, ny, nz, u2, v2)
            val i3 = addVertex(x3, y3, z3, nx, ny, nz, u3, v3)
            if (indexCount + 6 > indices.size) indices = indices.copyOf(indices.size * 2)
            indices[indexCount++] = i0.toShort()
            indices[indexCount++] = i1.toShort()
            indices[indexCount++] = i2.toShort()
            indices[indexCount++] = i0.toShort()
            indices[indexCount++] = i2.toShort()
            indices[indexCount++] = i3.toShort()
        }

        fun build(): Mesh {
            val outV = verts.copyOf(vertexCount * 8)
            val outI = indices.copyOf(indexCount)
            return Mesh(true, vertexCount, indexCount, texturedWallAttributes).apply {
                setVertices(outV)
                setIndices(outI)
            }
        }
    }
}
