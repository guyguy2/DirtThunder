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

    // Shared pickup truck geometry constants consumed by RaceRenderer3D for wheels, lights & shadows
    const val TRUCK_FRONT_AXLE_X = 12.2f
    const val TRUCK_REAR_AXLE_X = -12.0f
    const val TRUCK_WHEEL_Y = 6.5f
    const val TRUCK_WHEEL_HALF_TRACK = 10.2f
    const val TRUCK_HEADLIGHT_X = 20.35f
    const val TRUCK_HEADLIGHT_Y = 10.8f
    const val TRUCK_HEADLIGHT_Z = 6.4f
    const val TRUCK_TAILLIGHT_X = -20.25f
    const val TRUCK_TAILLIGHT_Y = 10.9f
    const val TRUCK_TAILLIGHT_Z = 7.2f
    const val TRUCK_SHADOW_HALF_LEN = 22.0f
    const val TRUCK_SHADOW_HALF_WIDTH = 13.5f
    const val TRUCK_NITRO_OFFSET_1 = 26.5f
    const val TRUCK_NITRO_OFFSET_2 = 35.5f

    /**
     * Builds a classic lifted 3D stadium off-road pickup truck chassis (nose +X, up +Y, width Z):
     * longer sloped hood with slatted grille and bull-bar, raked single cab greenhouse with distinct
     * roof separation, deeply recessed open corrugated cargo bed with low tucked spare tire,
     * tubular roll bar with true diagonal rear braces and 4 round rally lamps, and flared fender arches.
     * Wheels are rendered separately so they visibly spin and steer.
     */
    fun buildTruckChassisMesh(archetype: TruckArchetype): Mesh {
        val b = SolidBuilder(2200)

        val bodyColor = when (archetype) {
            TruckArchetype.PLAYER_RED -> Color.valueOf("EF4444")
            TruckArchetype.STEEL_ACE -> Color.valueOf("CBD5E1")
            TruckArchetype.COBALT_BRAWLER -> Color.valueOf("3B82F6")
            TruckArchetype.AMBER_DRIFTER -> Color.valueOf("F59E0B")
        }
        val bodyDark = Color(bodyColor.r * 0.70f, bodyColor.g * 0.70f, bodyColor.b * 0.70f, 1f)
        val stripeColor = when (archetype) {
            TruckArchetype.PLAYER_RED -> Color.valueOf("F8FAFC")
            TruckArchetype.STEEL_ACE -> Color.valueOf("1E293B")
            TruckArchetype.COBALT_BRAWLER -> Color.valueOf("F8FAFC")
            TruckArchetype.AMBER_DRIFTER -> Color.valueOf("0F172A")
        }
        val rollBarColor = when (archetype) {
            TruckArchetype.PLAYER_RED -> Color.valueOf("E2E8F0")
            TruckArchetype.STEEL_ACE -> Color.valueOf("F59E0B")
            TruckArchetype.COBALT_BRAWLER -> Color.valueOf("FACC15")
            TruckArchetype.AMBER_DRIFTER -> Color.valueOf("1E293B")
        }
        val hasDarkScoop = archetype == TruckArchetype.AMBER_DRIFTER

        val cChassis = Color.valueOf("182030")
        val cMetalDark = Color.valueOf("1E293B")
        val cFenderFlare = Color.valueOf("232D3F")
        val cWindow = Color.valueOf("0B1220")
        val cWindowHighlight = Color.valueOf("38BDF8")
        val cWindowSpec = Color.valueOf("BAE6FD")
        val cBedDark = Color.valueOf("0D131F")
        val cBedRib = Color.valueOf("1E293B")
        val cBedHump = Color.valueOf("253041")
        val cTireDark = Color.valueOf("151922")
        val cChrome = Color.valueOf("CBD5E1")
        val cHeadlight = Color.valueOf("FEF9C3")
        val cAmberMarker = Color.valueOf("F59E0B")
        val cTailLight = Color.valueOf("FB7185")
        val cRoofLamp = Color.valueOf("FACC15")
        val cLampCore = Color.valueOf("FEF9C3")

        // 1. Lifted 4x4 ladder frame, axles, differential housings, coil shocks & side nerf bars
        b.addBox(0f, 6.5f, -4.8f, 35.0f, 2.2f, 1.8f, cChassis)
        b.addBox(0f, 6.5f, 4.8f, 35.0f, 2.2f, 1.8f, cChassis)
        b.addBox(14.0f, 6.4f, 0f, 2.4f, 1.8f, 10.6f, cChassis)
        b.addBox(0f, 6.4f, 0f, 2.4f, 1.8f, 10.6f, cChassis)
        b.addBox(-14.0f, 6.4f, 0f, 2.4f, 1.8f, 10.6f, cChassis)

        // Front & rear solid axles + differential pumpkins
        b.addBox(TRUCK_FRONT_AXLE_X, TRUCK_WHEEL_Y, 0f, 2.5f, 2.2f, 20.0f, cChassis)
        b.addBox(TRUCK_FRONT_AXLE_X, TRUCK_WHEEL_Y, 0f, 4.0f, 3.6f, 4.0f, cChassis)
        b.addBox(TRUCK_REAR_AXLE_X, TRUCK_WHEEL_Y, 0f, 2.5f, 2.2f, 20.0f, cChassis)
        b.addBox(TRUCK_REAR_AXLE_X, TRUCK_WHEEL_Y, 0f, 4.0f, 3.6f, 4.0f, cChassis)

        // Visible coil-over shock struts tucked inside lifted wheel wells
        for (ax in floatArrayOf(TRUCK_FRONT_AXLE_X, TRUCK_REAR_AXLE_X)) {
            for (side in floatArrayOf(-1f, 1f)) {
                b.addBox(ax, 8.6f, side * 7.8f, 1.3f, 3.8f, 1.3f, cChrome)
            }
        }
        // Side nerf-bar step rails between front & rear fenders
        b.addBox(0.2f, 7.5f, -9.3f, 11.8f, 1.1f, 1.5f, cMetalDark)
        b.addBox(0.2f, 7.5f, 9.3f, 11.8f, 1.1f, 1.5f, cMetalDark)
        // Angled front steel skid plate tucked beneath bumper
        b.addOrientedBox(19.0f, 6.7f, 0f, 5.2f, 1.0f, 11.2f, 0.56f, cChrome)

        // 2. Distinct longer hood (x = 5.6..19.4) with gentle downward nose slope
        b.addBox(12.5f, 10.6f, 0f, 13.8f, 4.6f, 17.6f, bodyColor)
        b.addSidePrismZ(
            floatArrayOf(5.6f, 19.4f, 19.4f, 5.6f),
            floatArrayOf(12.7f, 12.2f, 12.8f, 13.55f),
            0f,
            16.8f,
            bodyColor,
        )
        // Center raised hood bulge / power scoop
        val hoodSlopeRad = -0.054f
        if (hasDarkScoop) {
            b.addOrientedBox(11.6f, 13.75f, 0f, 8.8f, 1.15f, 7.2f, hoodSlopeRad, stripeColor)
            b.addOrientedBox(15.6f, 13.45f, 0f, 1.1f, 0.55f, 5.4f, hoodSlopeRad, cMetalDark)
        } else {
            b.addOrientedBox(11.8f, 13.55f, 0f, 10.8f, 0.72f, 9.0f, hoodSlopeRad, bodyColor)
            b.addOrientedBox(12.3f, 13.98f, -1.95f, 11.8f, 0.34f, 1.9f, hoodSlopeRad, stripeColor)
            b.addOrientedBox(12.3f, 13.98f, 1.95f, 11.8f, 0.34f, 1.9f, hoodSlopeRad, stripeColor)
        }
        // Dark cowl vent seam cleanly separating hood from windshield base
        b.addBox(5.55f, 13.58f, 0f, 1.1f, 0.42f, 13.2f, cBedDark)

        // Front slatted grille, rectangular headlights, amber corner markers & bull-bar
        b.addBox(19.45f, 10.6f, 0f, 0.9f, 3.3f, 9.8f, cWindow)
        b.addBox(19.72f, 11.2f, 0f, 0.55f, 0.42f, 9.2f, cChrome)
        b.addBox(19.72f, 10.0f, 0f, 0.55f, 0.42f, 9.2f, cChrome)
        b.addBox(19.72f, 10.6f, 0f, 0.55f, 3.1f, 0.65f, cChrome)
        // Headlight bezels + glowing pods + amber corner markers
        for (side in floatArrayOf(-1f, 1f)) {
            b.addBox(19.42f, TRUCK_HEADLIGHT_Y, side * TRUCK_HEADLIGHT_Z, 0.8f, 2.5f, 3.9f, cMetalDark)
            b.addBox(19.68f, TRUCK_HEADLIGHT_Y, side * TRUCK_HEADLIGHT_Z, 0.55f, 1.95f, 3.25f, cHeadlight)
            b.addBox(19.45f, 9.4f, side * 8.35f, 0.75f, 1.15f, 1.25f, cAmberMarker)
        }
        // Front chrome bumper + dark end caps + angled A-frame tubular bull-bar
        b.addBox(20.4f, 8.4f, 0f, 1.85f, 2.0f, 18.2f, cChrome)
        b.addBox(20.0f, 8.4f, -8.95f, 2.1f, 2.2f, 1.35f, cMetalDark)
        b.addBox(20.0f, 8.4f, 8.95f, 2.1f, 2.2f, 1.35f, cMetalDark)
        b.addOrientedBox(20.9f, 10.6f, -3.7f, 1.05f, 4.4f, 1.05f, 0.14f, cChrome)
        b.addOrientedBox(20.9f, 10.6f, 3.7f, 1.05f, 4.4f, 1.05f, 0.14f, cChrome)
        b.addBox(20.6f, 12.6f, 0f, 1.05f, 1.05f, 8.6f, cChrome)

        // 3. Lower cab doors (x = -4.2..5.6) with rocker shadow trim & door handles
        b.addBox(0.7f, 10.8f, 0f, 9.8f, 5.1f, 17.6f, bodyColor)
        for (side in floatArrayOf(-1f, 1f)) {
            b.addBox(0.7f, 8.85f, side * 8.88f, 10.0f, 1.1f, 0.25f, bodyDark)
            b.addBox(-1.7f, 12.2f, side * 8.90f, 1.8f, 0.65f, 0.30f, cMetalDark)
        }

        // 4. Defined single cab greenhouse with raked windshield & tumblehome
        // Recessed dark glass prism core
        b.addSidePrismZ(
            floatArrayOf(-4.0f, 5.65f, 1.45f, -3.8f),
            floatArrayOf(13.3f, 13.3f, 19.7f, 19.7f),
            0f,
            13.6f,
            cWindow,
        )
        // Lower solid rear cab bulkhead panel
        b.addBox(-3.65f, 14.3f, 0f, 1.3f, 2.2f, 14.2f, bodyColor)
        // Crisp body-colored cab roof cap + distinct overhead racing stripes / scoop
        b.addBox(-1.1f, 19.95f, 0f, 6.2f, 1.3f, 14.4f, bodyColor)
        if (hasDarkScoop) {
            b.addBox(-0.8f, 20.72f, 0f, 4.6f, 0.45f, 4.8f, stripeColor)
            b.addBox(-1.1f, 20.66f, -4.6f, 5.4f, 0.28f, 1.2f, stripeColor)
            b.addBox(-1.1f, 20.66f, 4.6f, 5.4f, 0.28f, 1.2f, stripeColor)
        } else {
            b.addBox(-1.1f, 20.72f, -1.95f, 5.8f, 0.34f, 1.9f, stripeColor)
            b.addBox(-1.1f, 20.72f, 1.95f, 5.8f, 0.34f, 1.9f, stripeColor)
        }
        // Raked A-pillars & wide rear B-pillars framing the side windows
        val windshieldAngle = -0.575f // matches (5.65,13.3) -> (1.45,19.7)
        for (side in floatArrayOf(-1f, 1f)) {
            b.addOrientedBox(3.58f, 16.55f, side * 6.95f, 1.35f, 7.6f, 1.25f, -windshieldAngle, bodyColor)
            b.addBox(-3.4f, 16.65f, side * 6.95f, 1.9f, 6.8f, 1.35f, bodyColor)
            // Side window specular highlight strip
            b.addBox(0.35f, 16.6f, side * 6.88f, 4.2f, 1.15f, 0.28f, cWindowHighlight)
            // Classic wing mirrors on dark stalks
            b.addBox(3.3f, 14.3f, side * 8.4f, 0.7f, 0.65f, 1.6f, cMetalDark)
            b.addBox(3.2f, 14.8f, side * 9.35f, 1.3f, 1.55f, 1.2f, bodyColor)
        }
        // Glossy cyan diagonal reflections across the raked front windshield (high overhead readability!)
        b.addOrientedBox(3.65f, 16.45f, -2.5f, 0.32f, 4.6f, 3.6f, -windshieldAngle, cWindowHighlight)
        b.addOrientedBox(3.65f, 16.45f, 2.2f, 0.32f, 2.6f, 2.2f, -windshieldAngle, cWindowHighlight)
        b.addOrientedBox(3.85f, 17.35f, -2.9f, 0.22f, 2.1f, 1.1f, -windshieldAngle, cWindowSpec)
        // Subtle sheen on rear cab window looking into the open cargo bed
        b.addBox(-4.02f, 17.35f, 0f, 0.28f, 1.8f, 7.8f, cWindowHighlight)

        // 5. Deep, clearly recessed open rear cargo bed (x = -19.5..-4.2, 4.2 units deep!)
        b.addBox(-11.85f, 8.65f, 0f, 15.3f, 0.9f, 17.6f, bodyDark) // solid underbody plate
        b.addBox(-11.85f, 9.20f, 0f, 13.8f, 0.36f, 13.8f, cBedDark) // deep dark bedliner floor
        // 5 corrugated ribs along the recessed floor so overhead floodlights pick up the bed cavity
        for (i in -2..2) {
            b.addBox(-11.5f, 9.48f, i * 2.1f, 13.2f, 0.26f, 0.72f, cBedRib)
        }
        // Inner rear wheel-well humps left & right
        b.addBox(TRUCK_REAR_AXLE_X, 10.45f, -5.85f, 7.2f, 2.2f, 2.1f, cBedHump)
        b.addBox(TRUCK_REAR_AXLE_X, 10.45f, 5.85f, 7.2f, 2.2f, 2.1f, cBedHump)
        // Bed side walls, front bulkhead & rear tailgate
        b.addBox(-11.85f, 11.3f, -7.85f, 15.3f, 4.2f, 1.9f, bodyColor)
        b.addBox(-11.85f, 11.3f, 7.85f, 15.3f, 4.2f, 1.9f, bodyColor)
        b.addBox(-4.65f, 11.3f, 0f, 1.0f, 4.2f, 13.8f, bodyDark)
        b.addBox(-18.85f, 11.3f, 0f, 1.3f, 4.2f, 17.6f, bodyColor)
        // High-contrast slim dark U-shaped bed-rail caps framing the open pickup bed perimeter
        b.addBox(-11.85f, 13.52f, -7.85f, 15.3f, 0.36f, 1.32f, cMetalDark)
        b.addBox(-11.85f, 13.52f, 7.85f, 15.3f, 0.36f, 1.32f, cMetalDark)
        b.addBox(-18.85f, 13.52f, 0f, 1.15f, 0.36f, 17.2f, cMetalDark)
        // Compact spare tire tucked LOW inside rear bed floor so cavity reads unmistakably open
        b.addCylinderY(-15.1f, 10.05f, 0f, 3.05f, 1.55f, 10, cTireDark)
        b.addCylinderY(-15.1f, 10.18f, 0f, 1.35f, 1.72f, 8, cChrome)

        // Tailgate handle, lower trim, chrome step rear bumper & twin taillight bars
        b.addBox(-19.58f, 12.2f, 0f, 0.35f, 0.85f, 2.8f, cWindow)
        b.addBox(-19.55f, 9.2f, 0f, 0.30f, 0.75f, 11.8f, cMetalDark)
        b.addBox(-20.5f, 7.8f, 0f, 2.0f, 2.0f, 18.4f, cChrome)
        b.addBox(-20.7f, 8.5f, 0f, 1.6f, 0.65f, 6.4f, cMetalDark)
        for (side in floatArrayOf(-1f, 1f)) {
            b.addBox(-19.45f, TRUCK_TAILLIGHT_Y, side * TRUCK_TAILLIGHT_Z, 0.75f, 3.0f, 2.65f, cTailLight)
            b.addBox(-19.52f, 9.75f, side * TRUCK_TAILLIGHT_Z, 0.72f, 0.78f, 2.55f, cAmberMarker)
        }

        // 6. Flared dark gunmetal fender arches (3-segment open wheel-arch brows on all 4 corners)
        for (ax in floatArrayOf(TRUCK_FRONT_AXLE_X, TRUCK_REAR_AXLE_X)) {
            for (side in floatArrayOf(-1f, 1f)) {
                val fz = side * 9.40f
                b.addBox(ax, 12.85f, fz, 8.2f, 1.15f, 1.55f, cFenderFlare)
                b.addOrientedBox(ax + 5.35f, 11.2f, fz, 4.1f, 1.15f, 1.55f, -0.82f, cFenderFlare)
                b.addOrientedBox(ax - 5.35f, 11.2f, fz, 4.1f, 1.15f, 1.55f, 0.82f, cFenderFlare)
            }
        }

        // 7. Crisp tubular roll bar behind cab + TRUE diagonal rear braces + 4-lamp rally lightbar
        for (side in floatArrayOf(-1f, 1f)) {
            b.addBox(-5.2f, 15.6f, side * 6.05f, 1.5f, 12.4f, 1.5f, rollBarColor)
            // Angled rear brace from (-5.2, 21.5) down to (-14.0, 13.3)
            b.addOrientedBox(-9.6f, 17.4f, side * 6.05f, 12.05f, 1.25f, 1.25f, 0.750f, rollBarColor)
        }
        b.addBox(-5.2f, 21.8f, 0f, 1.5f, 1.5f, 13.6f, rollBarColor)
        b.addBox(-5.2f, 14.3f, 0f, 1.2f, 1.2f, 12.4f, rollBarColor)

        // Roof rally lightbar bracket + 4 round lamp pods with dark bezels, chrome rims & glowing lenses
        b.addBox(-4.6f, 22.75f, 0f, 1.6f, 0.65f, 12.4f, cMetalDark)
        for (i in 0 until 4) {
            val lz = (i - 1.5f) * 3.0f
            b.addCylinderX(-4.65f, 23.85f, lz, 1.38f, 1.65f, 10, cChrome)
            b.addCylinderX(-4.35f, 23.85f, lz, 1.48f, 1.15f, 10, cMetalDark)
            b.addCylinderX(-3.65f, 23.85f, lz, 1.15f, 0.35f, 10, cRoofLamp)
            b.addCylinderX(-3.45f, 23.85f, lz, 0.62f, 0.25f, 8, cLampCore)
        }

        return b.build()
    }

    /**
     * Chunky oversized knobby off-road 3D wheel (rotates around local Z axle, steers around local Y).
     */
    fun buildWheelMesh(): Mesh {
        val b = SolidBuilder(560)
        val cRubber = Color.valueOf("141821")
        val cSidewall = Color.valueOf("1E2533")
        val cTread = Color.valueOf("2A3344")
        val cRim = Color.valueOf("CBD5E1")
        val cRimDark = Color.valueOf("334155")
        val cHub = Color.valueOf("64748B")

        // Main chunky rubber tire carcass + slight sidewall bead shoulder
        b.addCylinderZ(0f, 0f, 0f, 6.5f, 5.8f, 14, cRubber)
        b.addCylinderZ(0f, 0f, 0f, 5.45f, 6.08f, 14, cSidewall)
        // Deep-dish machined alloy rim, dark recessed barrel, 5 spokes & center hubcap
        b.addCylinderZ(0f, 0f, 0f, 3.55f, 6.22f, 10, cRim)
        b.addCylinderZ(0f, 0f, 0f, 2.60f, 6.32f, 10, cRimDark)
        for (i in 0 until 5) {
            val a = i * (PI.toFloat() * 2f / 5f)
            val sx = cos(a.toDouble()).toFloat() * 1.65f
            val sy = sin(a.toDouble()).toFloat() * 1.65f
            b.addOrientedBox(sx, sy, 0f, 2.5f, 0.85f, 6.42f, a, cRim)
        }
        b.addCylinderZ(0f, 0f, 0f, 1.25f, 6.56f, 8, cHub)

        // 8 radially oriented knobby tread lugs so wheel spin reads sharply from overhead
        for (i in 0 until 8) {
            val a = i * (PI.toFloat() * 2f / 8f)
            val lx = cos(a.toDouble()).toFloat() * 6.55f
            val ly = sin(a.toDouble()).toFloat() * 6.55f
            b.addOrientedBox(lx, ly, 0f, 1.75f, 2.35f, 5.45f, a, cTread)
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

        /** Adds a box rotated by [rotZRad] around the Z axis centered at ([cx], [cy], [cz]). */
        fun addOrientedBox(
            cx: Float, cy: Float, cz: Float,
            sx: Float, sy: Float, sz: Float,
            rotZRad: Float,
            color: Color,
        ) {
            val hx = sx * 0.5f
            val hy = sy * 0.5f
            val hz = sz * 0.5f
            val c = cos(rotZRad.toDouble()).toFloat()
            val s = sin(rotZRad.toDouble()).toFloat()
            val z0 = cz - hz
            val z1 = cz + hz

            // Local corners in XY rotated into world XY: (-hx,-hy), (+hx,-hy), (+hx,+hy), (-hx,+hy)
            val x00 = cx - hx * c + hy * s
            val y00 = cy - hx * s - hy * c
            val x10 = cx + hx * c + hy * s
            val y10 = cy + hx * s - hy * c
            val x11 = cx + hx * c - hy * s
            val y11 = cy + hx * s + hy * c
            val x01 = cx - hx * c - hy * s
            val y01 = cy - hx * s + hy * c

            // +Y Top
            addQuad(x01, y01, z1, x11, y11, z1, x11, y11, z0, x01, y01, z0, -s, c, 0f, color)
            // -Y Bottom
            addQuad(x00, y00, z0, x10, y10, z0, x10, y10, z1, x00, y00, z1, s, -c, 0f, color)
            // +Z Front
            addQuad(x00, y00, z1, x10, y10, z1, x11, y11, z1, x01, y01, z1, 0f, 0f, 1f, color)
            // -Z Back
            addQuad(x10, y10, z0, x00, y00, z0, x01, y01, z0, x11, y11, z0, 0f, 0f, -1f, color)
            // +X Right
            addQuad(x10, y10, z1, x10, y10, z0, x11, y11, z0, x11, y11, z1, c, s, 0f, color)
            // -X Left
            addQuad(x00, y00, z0, x00, y00, z1, x01, y01, z1, x01, y01, z0, -c, -s, 0f, color)
        }

        /** Extrudes a convex CCW 2D polygon in the XY plane along Z centered at [cz] with total [depth]. */
        fun addSidePrismZ(ptsX: FloatArray, ptsY: FloatArray, cz: Float, depth: Float, color: Color) {
            val n = ptsX.size
            val z0 = cz - depth * 0.5f
            val z1 = cz + depth * 0.5f

            // +Z cap
            val fBase = vertexCount
            for (i in 0 until n) addVertex(ptsX[i], ptsY[i], z1, 0f, 0f, 1f, color)
            for (i in 1 until n - 1) addTri(fBase, fBase + i, fBase + i + 1)

            // -Z cap
            val bBase = vertexCount
            for (i in 0 until n) addVertex(ptsX[i], ptsY[i], z0, 0f, 0f, -1f, color)
            for (i in 1 until n - 1) addTri(bBase, bBase + i + 1, bBase + i)

            // Side faces with exact outward edge normals
            for (i in 0 until n) {
                val j = (i + 1) % n
                val dx = ptsX[j] - ptsX[i]
                val dy = ptsY[j] - ptsY[i]
                val len = sqrt(dx * dx + dy * dy).coerceAtLeast(1e-4f)
                addQuad(
                    ptsX[j], ptsY[j], z1,
                    ptsX[i], ptsY[i], z1,
                    ptsX[i], ptsY[i], z0,
                    ptsX[j], ptsY[j], z0,
                    dy / len, -dx / len, 0f,
                    color,
                )
            }
        }

        fun addCylinderX(cx: Float, cy: Float, cz: Float, radius: Float, length: Float, segs: Int, color: Color) {
            val x0 = cx - length * 0.5f
            val x1 = cx + length * 0.5f
            val frontCenter = addVertex(x1, cy, cz, 1f, 0f, 0f, color)
            val backCenter = addVertex(x0, cy, cz, -1f, 0f, 0f, color)

            for (i in 0 until segs) {
                val a0 = i * (PI.toFloat() * 2f / segs)
                val a1 = (i + 1) * (PI.toFloat() * 2f / segs)
                val c0 = cos(a0.toDouble()).toFloat()
                val s0 = sin(a0.toDouble()).toFloat()
                val c1 = cos(a1.toDouble()).toFloat()
                val s1 = sin(a1.toDouble()).toFloat()
                val ny = (c0 + c1) * 0.5f
                val nz = (s0 + s1) * 0.5f
                val nLen = sqrt(ny * ny + nz * nz).coerceAtLeast(1e-4f)

                addQuad(
                    x0, cy + c1 * radius, cz + s1 * radius,
                    x1, cy + c1 * radius, cz + s1 * radius,
                    x1, cy + c0 * radius, cz + s0 * radius,
                    x0, cy + c0 * radius, cz + s0 * radius,
                    0f, ny / nLen, nz / nLen,
                    color,
                )
                val f0 = addVertex(x1, cy + c0 * radius, cz + s0 * radius, 1f, 0f, 0f, color)
                val f1 = addVertex(x1, cy + c1 * radius, cz + s1 * radius, 1f, 0f, 0f, color)
                addTri(frontCenter, f0, f1)
                val bk0 = addVertex(x0, cy + c0 * radius, cz + s0 * radius, -1f, 0f, 0f, color)
                val bk1 = addVertex(x0, cy + c1 * radius, cz + s1 * radius, -1f, 0f, 0f, color)
                addTri(backCenter, bk1, bk0)
            }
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
            check(vertexCount <= Short.MAX_VALUE) { "SolidBuilder vertex overflow: $vertexCount > ${Short.MAX_VALUE}" }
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
