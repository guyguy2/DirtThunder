package com.happypuppy.dirtthunder.sim

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RaceEngineTest {

    @Test
    fun countdownFires321GoAndBlocksEarlyMovement() {
        val ticks = mutableListOf<Int>()
        var went = false
        val engine = RaceEngine(
            eventListener = object : RaceEventListener {
                override fun onCountdownTick(number: Int) { ticks.add(number) }
                override fun onRaceGo() { went = true }
            },
        )
        engine.startChampionshipHeat(0)
        val startX = engine.playerTruck.x
        val startY = engine.playerTruck.y

        // Step 1 second into countdown: truck must stay parked on grid
        repeat(60) { engine.stepFixed() }
        assertEquals(startX, engine.playerTruck.x, 0.001f)
        assertEquals(startY, engine.playerTruck.y, 0.001f)

        // Finish countdown
        repeat(150) { engine.stepFixed() }
        assertEquals(listOf(3, 2, 1), ticks)
        assertTrue("Race GO should have fired", went)
        assertFalse(engine.isCountdownActive)
    }

    @Test
    fun antiCheatBlocksLapIncrementWithoutOrderedCheckpoints() {
        val engine = RaceEngine()
        engine.startChampionshipHeat(0)
        while (engine.isCountdownActive) engine.stepFixed()

        // Park player right on start/finish checkpoint 0 without passing intermediate checkpoints
        val cp0 = engine.track.waypoints[engine.track.checkpoints[0]]
        engine.playerTruck.x = cp0.x
        engine.playerTruck.y = cp0.y
        engine.playerTruck.nextCheckpointIdx = 0
        engine.playerTruck.checkpointsPassedInLap = 1 // insufficient
        engine.stepFixed()

        assertEquals("Lap must not increment without >= 75% checkpoints", 1, engine.playerTruck.lap)
    }

    @Test
    fun pickupsSpawnAndAwardCashAndNitroToPlayer() {
        val engine = RaceEngine()
        engine.championship.resetNewChampionship()
        engine.startChampionshipHeat(0)
        while (engine.isCountdownActive) engine.stepFixed()

        // Step until both cash and nitro pickups are active simultaneously (keeping AI away from pickup anchors)
        var steps = 0
        while ((!engine.pickups[0].active || !engine.pickups[1].active) && steps < 600) {
            for (i in 1 until engine.trucks.size) {
                engine.trucks[i].x = 480f
                engine.trucks[i].y = 128f
            }
            engine.stepFixed()
            steps++
        }
        val cashPickup = engine.pickups[0]
        val nitroPickup = engine.pickups[1]
        assertTrue("Cash pickup should spawn", cashPickup.active)
        assertTrue("Nitro pickup should spawn", nitroPickup.active)

        val cashBefore = engine.championship.cash
        val nitroBefore = engine.playerTruck.nitroStock

        // Move player over cash pickup
        engine.playerTruck.x = cashPickup.x
        engine.playerTruck.y = cashPickup.y
        engine.playerTruck.z = 0f
        engine.stepFixed()
        assertEquals(cashBefore + Tuning.PICKUP_CASH_VALUE, engine.championship.cash)
        assertFalse("Collected cash pickup should deactivate", cashPickup.active)

        // Move player over nitro pickup
        engine.playerTruck.x = nitroPickup.x
        engine.playerTruck.y = nitroPickup.y
        engine.playerTruck.z = 0f
        engine.stepFixed()
        assertEquals(nitroBefore + 1, engine.playerTruck.nitroStock)
        assertFalse("Collected nitro pickup should deactivate", nitroPickup.active)
    }

    @Test
    fun heatCompletionAwardsPodiumCashAndPoints() {
        val engine = RaceEngine()
        engine.championship.resetNewChampionship()
        engine.aiControlsPlayerForTest = true
        engine.startChampionshipHeat(0)

        val cashBefore = engine.championship.cash
        var steps = 0
        while (!engine.isHeatComplete && steps < 60 * 120) {
            engine.stepFixed()
            steps++
        }

        assertTrue("Heat should finish within 120s", engine.isHeatComplete)
        val summary = engine.lastSummary
        assertNotNull(summary)
        assertEquals(4, summary!!.standings.size)
        assertTrue("Payout must be >= 4th place consolation", summary.podiumPayout >= Tuning.PODIUM_PAYOUTS[3])
        assertTrue("Championship cash should increase", engine.championship.cash >= cashBefore + Tuning.PODIUM_PAYOUTS[3])
        assertTrue("Player points must increase", engine.championship.totalPoints[0] >= Tuning.CHAMPIONSHIP_POINTS[3])
    }
}
