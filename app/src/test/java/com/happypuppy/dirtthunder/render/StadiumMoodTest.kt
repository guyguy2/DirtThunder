package com.happypuppy.dirtthunder.render

import com.happypuppy.dirtthunder.sim.TrackCatalog
import com.happypuppy.dirtthunder.sim.Tuning
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.hypot

class StadiumMoodTest {

    @Test
    fun allSixteenHeatsHaveSafeBoundedMoodsAndLoop2Intensification() {
        for (i in 0 until Tuning.TRACK_COUNT) {
            val fwd = StadiumMood.forTrack(i, reversed = false)
            val rev = StadiumMood.forTrack(i, reversed = true)

            for (m in listOf(fwd, rev)) {
                assertTrue("saturation out of range for ${m.id}", m.saturation in 1.0f..1.35f)
                assertTrue("contrast out of range for ${m.id}", m.contrast in 1.0f..1.25f)
                assertTrue("bloom out of range for ${m.id}", m.bloomStrength in 0.2f..0.9f)
                assertTrue("volumetric out of range for ${m.id}", m.volumetricStrength in 0.1f..0.4f)
                assertTrue("vignette out of range for ${m.id}", m.vignetteStrength in 0.15f..0.5f)
                assertTrue("floodlight R invalid", m.floodlightR in 0.5f..1.1f)
                assertTrue("floodlight G invalid", m.floodlightG in 0.5f..1.1f)
                assertTrue("floodlight B invalid", m.floodlightB in 0.4f..1.1f)
            }

            assertTrue("Loop 2 reverse should slightly intensify bloom", rev.bloomStrength >= fwd.bloomStrength)
            assertTrue("Loop 2 reverse should slightly intensify vignette", rev.vignetteStrength >= fwd.vignetteStrength)
        }
    }

    @Test
    fun proceduralDressingIsDeterministicAndNeverOverlapsRoadOrBarriers() {
        for (trackIdx in 0 until Tuning.TRACK_COUNT) {
            for (reversed in listOf(false, true)) {
                val track = TrackCatalog.getTrack(trackIdx, reversed)
                val def = track.definition
                val first = ProceduralStadiumDressing.generate(track)
                val second = ProceduralStadiumDressing.generate(track)

                assertEquals("Dressing must be deterministic for ${def.name} rev=$reversed", first, second)
                assertTrue("Should generate crowd flashes for ${def.name}", first.crowdFlashes.size >= 12)

                for (prop in first.infieldProps) {
                    assertTrue(
                        "Prop (${prop.x},${prop.y}) outside arena floor on ${def.name}",
                        ProceduralStadiumDressing.isInsideArenaFloor(prop.x, prop.y),
                    )
                    val dist = track.sampleWallDist(prop.x, prop.y)
                    assertTrue(
                        "Prop (${prop.x},${prop.y}) too close to track (dist=$dist) on ${def.name}",
                        dist <= ProceduralStadiumDressing.MIN_OFFTRACK_DIST,
                    )
                    for (tire in track.tireStacks) {
                        val dTire = hypot(prop.x - tire.x, prop.y - tire.y)
                        assertTrue(
                            "Prop too close to tire stack (d=$dTire) on ${def.name}",
                            dTire >= tire.radius + ProceduralStadiumDressing.MIN_TIRE_STACK_CLEARANCE - 0.1f,
                        )
                    }
                }

                for (flash in first.crowdFlashes) {
                    assertTrue("Flash period must be positive", flash.periodSec > 1.0f)
                    if (flash.y > 480f) {
                        assertTrue(
                            "Top crowd flash should not overlap top-center HUD pill",
                            abs(flash.x - 480f) >= 130f,
                        )
                    }
                }
            }
        }
    }
}
