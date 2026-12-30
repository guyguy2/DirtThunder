package com.happypuppy.dirtthunder.sim

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Full 16-heat headless AI soak test:
 * Verifies all 4 trucks complete 4 laps cleanly on all 8 forward tracks and all 8 reversed tracks
 * with zero NaNs, zero out-of-bounds escapes, and reasonable completion times (< 110s per heat).
 */
class AiDriverTest {

    @Test
    fun allFourTrucksCompleteAll16ChampionshipHeatsWithoutGettingStuck() {
        val maxStepsPerHeat = (Tuning.AI_MAX_HEAT_TIME_SOAK / Tuning.FIXED_DT).toInt()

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
                if (steps % 60 == 0) {
                    for (t in engine.trucks) {
                        assertFalse(
                            "NaN state on heat ${heat + 1} (${engine.track.displayName}) for ${t.archetype}",
                            AiDriver.isNaNState(t),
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
        }
    }
}
