package com.happypuppy.dirtthunder.render

import com.happypuppy.dirtthunder.sim.TrackCatalog
import com.happypuppy.dirtthunder.sim.Tuning
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.math.abs
import kotlin.math.hypot

class StadiumMoodTest {

    @Test
    fun allSixteenHeatsAlternateDaytimeAndNighttimeWithCorrectHeadlightGating() {
        val heatMoods = (0 until Tuning.TOTAL_CHAMPIONSHIP_HEATS).map { heatIdx ->
            val track = TrackCatalog.trackForHeat(heatIdx)
            StadiumMood.forTrack(track.definition.index, track.reversed)
        }

        assertEquals(Tuning.TOTAL_CHAMPIONSHIP_HEATS, heatMoods.size)

        // Consecutive championship heats 0..15 must strictly alternate daytime and nighttime
        for (h in 0 until heatMoods.size - 1) {
            assertNotEquals(
                "Heats $h (${heatMoods[h].id}) and ${h + 1} (${heatMoods[h + 1].id}) must alternate day/night",
                heatMoods[h].isDaytime,
                heatMoods[h + 1].isDaytime,
            )
        }

        // Quick Race tracks must match their corresponding championship heat deterministically
        // and alternate cleanly in both forward and reverse directions
        for (reversed in listOf(false, true)) {
            for (i in 0 until Tuning.TRACK_COUNT) {
                val quickMood = StadiumMood.forTrack(i, reversed)
                val heatIdx = i + if (reversed) Tuning.TRACK_COUNT else 0
                assertEquals(
                    "Quick Race track=$i reversed=$reversed must match heat $heatIdx",
                    heatMoods[heatIdx],
                    quickMood,
                )
                if (i + 1 < Tuning.TRACK_COUNT) {
                    val nextQuick = StadiumMood.forTrack(i + 1, reversed)
                    assertNotEquals(
                        "Quick Race consecutive tracks $i and ${i + 1} (rev=$reversed) must alternate day/night",
                        quickMood.isDaytime,
                        nextQuick.isDaytime,
                    )
                }
            }
        }

        // Exactly half daytime and half nighttime across the 16-heat championship
        assertEquals(8, heatMoods.count { it.isDaytime })
        assertEquals(8, heatMoods.count { !it.isDaytime })

        // Daytime vs Nighttime invariants: headlights, floodlights, sky, ambient, post-FX
        for (m in heatMoods) {
            assertTrue("saturation out of range for ${m.id}", m.saturation in 1.0f..1.35f)
            assertTrue("contrast out of range for ${m.id}", m.contrast in 1.0f..1.25f)
            assertTrue("floodlight R invalid for ${m.id}", m.floodlightR in 0.5f..1.1f)
            assertTrue("floodlight G invalid for ${m.id}", m.floodlightG in 0.5f..1.1f)
            assertTrue("floodlight B invalid for ${m.id}", m.floodlightB in 0.4f..1.1f)

            if (m.isDaytime) {
                assertFalse("Daytime mood ${m.id} must disable truck headlights", m.headlightsEnabled)
                assertFalse("Daytime mood ${m.id} must disable floodlight glare", m.floodlightGlareEnabled)
                assertEquals("Daytime mood ${m.id} must disable volumetric floodlight shafts", 0.0f, m.volumetricStrength, 1e-5f)
                assertTrue("Daytime bloom too high for ${m.id}: ${m.bloomStrength}", m.bloomStrength in 0.10f..0.35f)
                assertTrue("Daytime vignette too heavy for ${m.id}: ${m.vignetteStrength}", m.vignetteStrength in 0.05f..0.18f)
                assertTrue("Daytime ambient must be brighter than night for ${m.id}", m.ambientR >= 0.48f && m.ambientG >= 0.48f)
                assertTrue("Daytime sky clear must be bright blue daylight for ${m.id}", m.skyClearB >= 0.70f)
            } else {
                assertTrue("Nighttime mood ${m.id} must enable truck headlights", m.headlightsEnabled)
                assertTrue("Nighttime mood ${m.id} must enable floodlight glare", m.floodlightGlareEnabled)
                assertTrue("Nighttime volumetric out of range for ${m.id}", m.volumetricStrength in 0.18f..0.40f)
                assertTrue("Nighttime bloom out of range for ${m.id}", m.bloomStrength in 0.55f..0.90f)
                assertTrue("Nighttime vignette out of range for ${m.id}", m.vignetteStrength in 0.28f..0.50f)
                assertTrue("Nighttime sky clear should remain dark stadium blue for ${m.id}", m.skyClearR <= 0.10f && m.skyClearB <= 0.20f)
            }
        }
    }

    @Test
    fun loop2ReversePreservesDayNightParityAndBounds() {
        for (i in 0 until Tuning.TRACK_COUNT) {
            val fwd = StadiumMood.forTrack(i, reversed = false)
            val rev = StadiumMood.forTrack(i, reversed = true)

            assertEquals("Reverse loop should preserve day/night polarity for track $i", fwd.isDaytime, rev.isDaytime)
            assertEquals("Reverse loop should preserve headlight gating for track $i", fwd.headlightsEnabled, rev.headlightsEnabled)
            assertTrue("Loop 2 reverse should not decrease bloom", rev.bloomStrength >= fwd.bloomStrength)
            assertTrue("Loop 2 reverse should not decrease vignette", rev.vignetteStrength >= fwd.vignetteStrength)
            if (fwd.isDaytime) {
                assertEquals("Loop 2 daytime reverse must keep volumetric shafts at 0", 0.0f, rev.volumetricStrength, 1e-5f)
            } else {
                assertTrue("Loop 2 nighttime reverse should intensify volumetric shafts", rev.volumetricStrength >= fwd.volumetricStrength)
            }
        }
    }

    @Test
    fun stadiumMoodStaysPureKotlinAndRenderersGateHeadlightsOnMood() {
        val moodFile = resolveMainFile("render/StadiumMood.kt")
        val moodSrc = moodFile.readText()
        assertFalse("StadiumMood must not import libGDX", moodSrc.contains("com.badlogic.gdx."))
        assertFalse("StadiumMood must not import Android framework", moodSrc.contains("import android."))

        val r3dSrc = resolveMainFile("render/RaceRenderer3D.kt").readText()
        assertTrue(
            "RaceRenderer3D must pass u_headlightStrength uniform to terrain shader",
            r3dSrc.contains("u_headlightStrength"),
        )
        assertTrue(
            "RaceRenderer3D must gate emissive headlamp bulbs on headlightsEnabled",
            r3dSrc.contains("fl.headlightsEnabled"),
        )

        val r2dSrc = resolveMainFile("render/RaceRenderer.kt").readText()
        assertTrue(
            "RaceRenderer must gate 2D headlight beams on headlightsEnabled",
            r2dSrc.contains("if (!currentMood.headlightsEnabled) return"),
        )
    }

    private fun resolveMainFile(relPath: String): File {
        val cwd = File(System.getProperty("user.dir") ?: ".")
        val direct = File(cwd, "src/main/java/com/happypuppy/dirtthunder/$relPath")
        val underApp = File(cwd, "app/src/main/java/com/happypuppy/dirtthunder/$relPath")
        val file = if (direct.exists()) direct else underApp
        assertTrue("Missing source file $relPath", file.exists())
        return file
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
