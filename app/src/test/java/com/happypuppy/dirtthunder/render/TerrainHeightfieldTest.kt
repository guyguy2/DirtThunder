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
}
