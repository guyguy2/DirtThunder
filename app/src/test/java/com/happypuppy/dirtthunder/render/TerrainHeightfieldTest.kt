package com.happypuppy.dirtthunder.render

import com.happypuppy.dirtthunder.sim.TrackCatalog
import com.happypuppy.dirtthunder.sim.Tuning
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

class TerrainHeightfieldTest {

    @Test
    fun rampsRiseSmoothlyTowardLaunchLipAndProduceUpwardPitch() {
        val track = TrackCatalog.getTrack(0, reversed = false)
        assertTrue("Clay Bowl should have at least one jump ramp", track.ramps.isNotEmpty())
        val ramp = track.ramps[0]
        val fx = cos(ramp.launchAngleRad.toDouble()).toFloat()
        val fy = sin(ramp.launchAngleRad.toDouble()).toFloat()

        val hEntry = TerrainHeightfield.sampleHeight(track, ramp.x - fx * ramp.halfLen * 0.75f, ramp.y - fy * ramp.halfLen * 0.75f)
        val hMid = TerrainHeightfield.sampleHeight(track, ramp.x, ramp.y)
        val hLip = TerrainHeightfield.sampleHeight(track, ramp.x + fx * ramp.halfLen * 0.80f, ramp.y + fy * ramp.halfLen * 0.80f)

        assertTrue("Ramp mid ($hMid) should be higher than entry ($hEntry)", hMid > hEntry + 4f)
        assertTrue("Ramp lip ($hLip) should be higher than mid ($hMid)", hLip > hMid + 6f)

        val pitchDeg = TerrainHeightfield.sampleGroundPitchDeg(track, ramp.x, ramp.y, ramp.launchAngleRad)
        assertTrue("Climbing ramp should produce positive nose-up pitch (got $pitchDeg)", pitchDeg > 10f)
    }

    @Test
    fun bermsRiseAboveRoadAndWaterBasinsRecessBelowSurface() {
        val track = TrackCatalog.getTrack(0, reversed = false)
        val wp = track.waypoints[0]
        val hRoad = TerrainHeightfield.sampleHeight(track, wp.x, wp.y)
        assertTrue("Packed clay road should be near zero camber (got $hRoad)", hRoad in -1f..6f)

        // Find a berm point outside wall (-8 <= dist <= -4)
        var maxBermH = -999f
        for (y in 80..460 step 8) {
            for (x in 80..880 step 8) {
                val d = TerrainHeightfield.sampleSmoothWallDist(track, x.toFloat(), y.toFloat())
                if (d in -10f..-4f) {
                    val h = TerrainHeightfield.sampleHeight(track, x.toFloat(), y.toFloat())
                    if (h > maxBermH) maxBermH = h
                }
            }
        }
        assertTrue("Raised dirt berm should peak above 12 units (got $maxBermH)", maxBermH > 12f)

        // Water pools should dip below water surface plane
        val pool = track.definition.waterPools.first()
        val hPool = TerrainHeightfield.sampleHeight(track, pool.x, pool.y)
        assertTrue(
            "Water pool basin ($hPool) should recess below water plane (${TerrainHeightfield.WATER_SURFACE_Y})",
            hPool < TerrainHeightfield.WATER_SURFACE_Y,
        )
    }

    @Test
    fun surfaceNormalsAreUnitLengthAndPointUpwardAcrossAllTracks() {
        val normal = FloatArray(3)
        for (i in 0 until Tuning.TRACK_COUNT) {
            val track = TrackCatalog.getTrack(i, reversed = false)
            for (wp in track.waypoints) {
                TerrainHeightfield.sampleNormal(track, wp.x, wp.y, normal)
                val len = sqrt(normal[0] * normal[0] + normal[1] * normal[1] + normal[2] * normal[2])
                assertTrue("Normal must be unit length (got $len)", len in 0.99f..1.01f)
                assertTrue("Normal must point upward (ny=${normal[1]})", normal[1] > 0.10f)
            }
        }
    }

    @Test
    fun bakedHeightGridMatchesExactHeightfieldAcrossWaypoints() {
        val track = TrackCatalog.getTrack(0, reversed = false)
        val grid = TerrainHeightfield.bakeHeightGrid(track)
        for (wp in track.waypoints) {
            val exact = TerrainHeightfield.sampleHeight(track, wp.x, wp.y)
            val baked = TerrainHeightfield.sampleBakedHeight(grid, wp.x, wp.y)
            assertTrue("Baked height ($baked) drifted from exact ($exact)", kotlin.math.abs(exact - baked) < 4.5f)
        }
    }

    @Test
    fun modelShaderClampsPowBaseToAvoidMobileGpuNaN() {
        val cwd = java.io.File(System.getProperty("user.dir") ?: ".")
        val direct = java.io.File(cwd, "src/main/java/com/happypuppy/dirtthunder/render/RaceRenderer3D.kt")
        val underApp = java.io.File(cwd, "app/src/main/java/com/happypuppy/dirtthunder/render/RaceRenderer3D.kt")
        val file = if (direct.exists()) direct else underApp
        assertTrue("Missing RaceRenderer3D.kt", file.exists())
        val text = file.readText()
        org.junit.Assert.assertFalse(
            "MODEL_VERT must not use unclamped pow(1.0 - max(dot(...))) which can yield NaN on mobile GPUs",
            text.contains("pow(1.0 - max(dot("),
        )
        assertTrue(
            "MODEL_VERT must clamp rim pow base to [0.0, 1.0]",
            text.contains("pow(clamp(1.0 - dot(N, V), 0.0, 1.0), 2.5)"),
        )
    }

    @Test
    fun bakedGroundPitchAndRollMatchAnalyticalSampler() {
        val track = TrackCatalog.getTrack(0, reversed = false)
        val grid = TerrainHeightfield.bakeHeightGrid(track)

        for (i in track.waypoints.indices step 3) {
            val wp = track.waypoints[i]
            val tan = track.waypointTangents[i]
            val heading = kotlin.math.atan2(tan.y.toDouble(), tan.x.toDouble()).toFloat()
            val exactPitch = TerrainHeightfield.sampleGroundPitchDeg(track, wp.x, wp.y, heading)
            val bakedPitch = TerrainHeightfield.sampleBakedGroundPitchDeg(grid, wp.x, wp.y, heading)
            val exactRoll = TerrainHeightfield.sampleGroundRollDeg(track, wp.x, wp.y, heading)
            val bakedRoll = TerrainHeightfield.sampleBakedGroundRollDeg(grid, wp.x, wp.y, heading)

            assertTrue(
                "Baked pitch ($bakedPitch) drifted from analytical ($exactPitch) at wp[$i]",
                kotlin.math.abs(exactPitch - bakedPitch) < 6.0f,
            )
            assertTrue(
                "Baked roll ($bakedRoll) drifted from analytical ($exactRoll) at wp[$i]",
                kotlin.math.abs(exactRoll - bakedRoll) < 6.0f,
            )
        }

        val ramp = track.ramps[0]
        val bakedRampPitch = TerrainHeightfield.sampleBakedGroundPitchDeg(grid, ramp.x, ramp.y, ramp.launchAngleRad)
        assertTrue("Baked ramp pitch ($bakedRampPitch) should be strongly nose-up", bakedRampPitch > 10f)
    }

    @Test
    fun postFxResizeCatchesIllegalStateExceptionFromFboBuild() {
        var attempts = 0
        val postFx = StadiumPostFx(
            fboFactory = { _, _, _, _ ->
                attempts++
                throw IllegalStateException("Frame buffer couldn't be constructed: incomplete attachment")
            },
        )
        postFx.markShadersReadyForTest()
        postFx.resize(960, 540)

        assertTrue("FBO factory should have been invoked", attempts == 1)
        org.junit.Assert.assertFalse("Failed FBO build must fall back to direct rendering (isReady=false)", postFx.isReady)

        // Subsequent ensureFbos / releaseFbos must remain safe after initFailed
        postFx.ensureFbos(960, 540)
        assertTrue("Failed postFx must not retry FBO allocation", attempts == 1)
        postFx.releaseFbos()
        org.junit.Assert.assertFalse(postFx.isReady)
    }

    @Test
    fun bakedTrackTextureDataIsManagedForEglContextLossRecovery() {
        val track = TrackCatalog.getTrack(0, reversed = false)
        val data = TrackTextureBaker.BakedTrackTextureData(track)
        assertTrue("Baked track TextureData must be managed so EGL context loss reloads it", data.isManaged)
        assertTrue("Baked track TextureData must dispose temporary Pixmap after GL upload", data.disposePixmap())
        org.junit.Assert.assertEquals(Tuning.WORLD_W.toInt(), data.width)
        org.junit.Assert.assertEquals(Tuning.WORLD_H.toInt(), data.height)
        org.junit.Assert.assertEquals(com.badlogic.gdx.graphics.Pixmap.Format.RGBA8888, data.format)
        org.junit.Assert.assertEquals(com.badlogic.gdx.graphics.TextureData.TextureDataType.Pixmap, data.type)
        org.junit.Assert.assertFalse(data.useMipMaps())
    }
}
