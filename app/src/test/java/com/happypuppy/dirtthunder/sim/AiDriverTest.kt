package com.happypuppy.dirtthunder.sim

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Full 16-heat headless AI soak test and difficulty curve verification:
 * Verifies all 4 trucks complete 4 laps cleanly on all 8 forward tracks and all 8 reversed tracks
 * with zero NaNs, zero out-of-bounds escapes, reasonable completion times, and a smooth
 * easier-to-harder progression across the championship.
 */
class AiDriverTest {

    @Test
    fun earlyHeatsAreSlowerAndProgressivelyRampUp() {
        val steelEarly = AiDriver.basePaceForHeat(TruckArchetype.STEEL_ACE, 0)
        val steelMid = AiDriver.basePaceForHeat(TruckArchetype.STEEL_ACE, 7)
        val steelLate = AiDriver.basePaceForHeat(TruckArchetype.STEEL_ACE, 15)

        assertEquals(Tuning.AI_EARLY_PACE_MULT, steelEarly, 0.001f)
        assertEquals(Tuning.AI_LATE_PACE_MULT, steelLate, 0.001f)
        assertTrue("Early AI must be significantly slower than late AI", steelEarly < steelMid && steelMid < steelLate)

        // Monotonic increase across all 16 heats for every rival archetype
        val rivals = listOf(
            TruckArchetype.STEEL_ACE,
            TruckArchetype.COBALT_BRAWLER,
            TruckArchetype.AMBER_DRIFTER,
        )
        for (archetype in rivals) {
            var prevPace = AiDriver.basePaceForHeat(archetype, 0)
            for (heat in 1 until Tuning.TOTAL_CHAMPIONSHIP_HEATS) {
                val pace = AiDriver.basePaceForHeat(archetype, heat)
                assertTrue("$archetype pace should increase on heat ${heat + 1}", pace > prevPace)
                prevPace = pace
            }
        }

        // Steel Ace remains fastest rival, Amber Drifter gentlest
        assertTrue(
            AiDriver.basePaceForHeat(TruckArchetype.STEEL_ACE, 0) >
                AiDriver.basePaceForHeat(TruckArchetype.COBALT_BRAWLER, 0),
        )
        assertTrue(
            AiDriver.basePaceForHeat(TruckArchetype.COBALT_BRAWLER, 0) >
                AiDriver.basePaceForHeat(TruckArchetype.AMBER_DRIFTER, 0),
        )
    }

    @Test
    fun rubberBandingRespectsEarlyHeatSlowPace() {
        val engine = RaceEngine()
        engine.startChampionshipHeat(0)
        val rival = engine.trucks[1] // Steel Ace
        rival.raceProgress = 0.0f

        val evenPace = AiDriver.updateAiControl(
            truck = rival,
            track = engine.track,
            playerProgress = 0.0f,
            attractMode = false,
            heatIndexZeroBased = 0,
        )
        assertEquals(Tuning.AI_EARLY_PACE_MULT, evenPace, 0.001f)

        // Even far behind on Heat 1, AI cannot jump past basePace + max boost
        val catchUpPace = AiDriver.updateAiControl(
            truck = rival,
            track = engine.track,
            playerProgress = 3.0f,
            attractMode = false,
            heatIndexZeroBased = 0,
        )
        assertEquals(Tuning.AI_EARLY_PACE_MULT + Tuning.AI_RUBBERBAND_MAX_BOOST, catchUpPace, 0.001f)
        assertTrue("Early heat catch-up must stay below 0.90f", catchUpPace < 0.90f)

        // Far ahead on Heat 1, AI slows down below the old 0.89f clamp floor
        val slowDownPace = AiDriver.updateAiControl(
            truck = rival,
            track = engine.track,
            playerProgress = -3.0f,
            attractMode = false,
            heatIndexZeroBased = 0,
        )
        assertEquals(Tuning.AI_EARLY_PACE_MULT - Tuning.AI_RUBBERBAND_MAX_SLOW, slowDownPace, 0.001f)
    }

    @Test
    fun upgradesAndNitroScaleGraduallyAcrossChampionship() {
        // Early heats start at zero upgrades and zero nitro
        for (heat in 0..1) {
            assertEquals(0, AiDriver.nitroStockForHeat(heat))
            for (rival in listOf(TruckArchetype.STEEL_ACE, TruckArchetype.COBALT_BRAWLER, TruckArchetype.AMBER_DRIFTER)) {
                val u = AiDriver.upgradesForHeat(rival, heat)
                assertEquals(0, u.topSpeed + u.accel + u.tires + u.shocks)
            }
        }

        // Mid-championship introduces moderate upgrades and 1-2 nitros
        val midNitro = AiDriver.nitroStockForHeat(7)
        val midSteel = AiDriver.upgradesForHeat(TruckArchetype.STEEL_ACE, 7)
        assertTrue("Mid heat nitro should be 1..2", midNitro in 1..2)
        assertTrue("Mid heat upgrades should be modest", midSteel.topSpeed + midSteel.accel + midSteel.tires + midSteel.shocks in 4..8)

        // Finale hits full nitro cap and high upgrades
        assertEquals(Tuning.AI_NITRO_STOCK_PER_HEAT, AiDriver.nitroStockForHeat(15))
        val lateSteel = AiDriver.upgradesForHeat(TruckArchetype.STEEL_ACE, 15)
        assertTrue("Late heat upgrades should be near max", lateSteel.topSpeed == 5 && lateSteel.accel == 5 && lateSteel.tires == 5)
    }

    @Test
    fun allFourTrucksCompleteAll16ChampionshipHeatsWithoutGettingStuck() {
        val maxStepsPerHeat = (Tuning.AI_MAX_HEAT_TIME_SOAK / Tuning.FIXED_DT).toInt()
        var heat1RivalAvgSec = 0f
        var heat9RivalAvgSec = 0f

        for (heat in 0 until Tuning.TOTAL_CHAMPIONSHIP_HEATS) {
            val engine = RaceEngine()
            engine.championship.resetNewChampionship()
            // Give player comparable upgrades as championship progresses
            val lvl = (heat / 4).coerceAtMost(4)
            engine.championship.upgrades.topSpeed = lvl
            engine.championship.upgrades.accel = lvl
            engine.championship.upgrades.tires = lvl
            engine.championship.upgrades.shocks = lvl
            engine.aiControlsPlayerForTest = true
            engine.startChampionshipHeat(heat)

            var steps = 0
            while (!engine.isHeatComplete && steps < maxStepsPerHeat) {
                engine.stepFixed(Tuning.FIXED_DT)
                if (steps % 15 == 0) {
                    for (t in engine.trucks) {
                        assertFalse(
                            "NaN state on heat ${heat + 1} (${engine.track.displayName}) for ${t.archetype}",
                            AiDriver.isNaNState(t),
                        )
                        assertTrue(
                            "Out-of-bounds X (${t.x}) on heat ${heat + 1} (${engine.track.displayName}) for ${t.archetype}",
                            t.x in (Tuning.ARENA_MIN_X - 24f)..(Tuning.ARENA_MAX_X + 24f),
                        )
                        assertTrue(
                            "Out-of-bounds Y (${t.y}) on heat ${heat + 1} (${engine.track.displayName}) for ${t.archetype}",
                            t.y in (Tuning.ARENA_MIN_Y - 24f)..(Tuning.ARENA_MAX_Y + 24f),
                        )
                    }
                }
                steps++
            }

            val summaryMsg = engine.trucks.joinToString {
                "${it.archetype}:lap=${it.lap},cp=${it.nextCheckpointIdx},fin=${it.finished},t=${"%.1f".format(it.finishTime)}"
            }
            assertTrue(
                "Heat ${heat + 1} (${engine.track.displayName}) did not finish all 4 trucks in ${Tuning.AI_MAX_HEAT_TIME_SOAK}s: $summaryMsg",
                engine.isHeatComplete && engine.trucks.all { it.finished },
            )

            val rivalAvg = (1..3).map { engine.trucks[it].finishTime }.average().toFloat()
            if (heat == 0) heat1RivalAvgSec = rivalAvg
            if (heat == 8) heat9RivalAvgSec = rivalAvg
        }

        // Same Track 1 (Canyon Blaster) on Heat 1 (early slow pace) vs Heat 9 (mid-late pace + upgrades)
        assertTrue(
            "Heat 1 rival average finish ($heat1RivalAvgSec s) must be measurably slower than Heat 9 ($heat9RivalAvgSec s) under real progressive AI pacing",
            heat1RivalAvgSec > heat9RivalAvgSec + 4.0f,
        )
    }

    @Test
    fun soakTestAppliesRealEarlyHeatSlowPaceToRivalsRatherThanFlatAttractPace() {
        val engine = RaceEngine()
        engine.championship.resetNewChampionship()
        engine.aiControlsPlayerForTest = true
        engine.startChampionshipHeat(0)

        val maxSteps = (Tuning.AI_MAX_HEAT_TIME_SOAK / Tuning.FIXED_DT).toInt()
        var steps = 0
        while (!engine.isHeatComplete && steps < maxSteps) {
            engine.stepFixed(Tuning.FIXED_DT)
            steps++
        }
        assertTrue("Heat 1 soak must finish", engine.isHeatComplete)

        // Player runs at neutral 1.0x pace with stock Lv0 upgrades while Heat 1 rivals run at 0.74..0.78x pace
        val playerTime = engine.playerTruck.finishTime
        val fastestRivalTime = (1..3).minOf { engine.trucks[it].finishTime }
        assertTrue(
            "Neutral 1.0x test player ($playerTime s) should finish well ahead of Heat 1 slow rivals ($fastestRivalTime s)",
            fastestRivalTime > playerTime + 3.0f,
        )
    }
}
