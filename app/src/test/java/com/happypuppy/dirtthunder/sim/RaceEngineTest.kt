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
        assertEquals(Tuning.PICKUP_CASH_VALUE, engine.playerTruck.cashCollectedThisHeat)
        assertEquals(cashBefore + Tuning.PICKUP_CASH_VALUE, engine.displayChampionshipCash)
        assertEquals("Uncommitted pickup cash must not mutate persisted championship cash", cashBefore, engine.championship.cash)
        assertFalse("Collected cash pickup should deactivate", cashPickup.active)

        // Move player over nitro pickup
        engine.playerTruck.x = nitroPickup.x
        engine.playerTruck.y = nitroPickup.y
        engine.playerTruck.z = 0f
        engine.stepFixed()
        assertEquals(nitroBefore + 1, engine.playerTruck.nitroStock)
        assertFalse("Collected nitro pickup should deactivate", nitroPickup.active)

        // Restarting mid-heat must discard uncommitted pickup cash and restore pre-heat nitro
        engine.startChampionshipHeat(0)
        assertEquals(cashBefore, engine.championship.cash)
        assertEquals(0, engine.playerTruck.cashCollectedThisHeat)
        assertEquals(nitroBefore, engine.playerTruck.nitroStock)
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
        assertEquals("Championship cash waits for commit", cashBefore, engine.championship.cash)
        assertEquals("Points wait for commit", 0, engine.championship.totalPoints[0])

        assertTrue(engine.advanceChampionshipHeat())
        assertEquals(cashBefore + summary.podiumPayout + summary.pickupCashBonus, engine.championship.cash)
        assertEquals(summary.pointsEarned, engine.championship.totalPoints[0])
        assertFalse("Commit must be idempotent (no double-award)", engine.commitChampionshipHeatResult())
    }

    @Test
    fun retryAfterChampionshipHeatDoesNotDoubleAwardCashOrPoints() {
        val engine = RaceEngine()
        engine.championship.resetNewChampionship()
        engine.aiControlsPlayerForTest = true
        engine.startChampionshipHeat(0)

        val cashBefore = engine.championship.cash
        val nitroBefore = engine.championship.nitroStock
        var steps = 0
        while (!engine.isHeatComplete && steps < 60 * 120) {
            engine.stepFixed()
            steps++
        }
        assertTrue("Heat should finish within 120s", engine.isHeatComplete)
        val firstSummary = engine.lastSummary!!

        // Before committing via advanceChampionshipHeat(), persisted championship state must remain untouched
        assertEquals("Cash must not commit before player advances past HEAT_RESULT", cashBefore, engine.championship.cash)
        assertEquals("Points must not commit before player advances past HEAT_RESULT", 0, engine.championship.totalPoints[0])

        // Simulate RETRY from HEAT_RESULT
        engine.startChampionshipHeat(0)
        assertEquals("RETRY must preserve pre-heat cash", cashBefore, engine.championship.cash)
        assertEquals("RETRY must preserve pre-heat nitro stock", nitroBefore, engine.playerTruck.nitroStock)
        assertEquals("RETRY must keep points at 0", 0, engine.championship.totalPoints[0])

        steps = 0
        while (!engine.isHeatComplete && steps < 60 * 120) {
            engine.stepFixed()
            steps++
        }
        val secondSummary = engine.lastSummary!!
        assertTrue("Championship should advance to heat 2", engine.advanceChampionshipHeat())
        assertEquals(1, engine.championship.currentHeatIndex)
        assertEquals(
            cashBefore + secondSummary.podiumPayout + secondSummary.pickupCashBonus,
            engine.championship.cash,
        )
        assertEquals(secondSummary.pointsEarned, engine.championship.totalPoints[0])
        assertTrue(firstSummary.podiumPayout >= Tuning.PODIUM_PAYOUTS[3])
    }

    @Test
    fun attractModeEventGateSuppressesAllAudioHapticPopupCallbacks() {
        var feedbackCalls = 0
        var ambientCalls = 0
        val engine = RaceEngine()
        engine.eventListener = RaceEventGate(
            isAttractMode = { engine.mode == GameMode.ATTRACT },
            activeFeedback = object : RaceEventListener {
                override fun onCountdownTick(number: Int) { feedbackCalls++ }
                override fun onRaceGo() { feedbackCalls++ }
                override fun onNitroBoost(truck: TruckState) { feedbackCalls++ }
                override fun onJumpLaunch(truck: TruckState) { feedbackCalls++ }
                override fun onLand(truck: TruckState, hardLanding: Boolean) { feedbackCalls++ }
                override fun onMudSplash(truck: TruckState) { feedbackCalls++ }
                override fun onWaterSplash(truck: TruckState) { feedbackCalls++ }
                override fun onTruckBump(x: Float, y: Float, intensity: Float, involvesPlayer: Boolean) { feedbackCalls++ }
                override fun onTireBounce(x: Float, y: Float, involvesPlayer: Boolean) { feedbackCalls++ }
                override fun onPickupCollected(truck: TruckState, type: PickupType, x: Float, y: Float) { feedbackCalls++ }
                override fun onLapComplete(truck: TruckState, newLap: Int, isFinalLap: Boolean) { feedbackCalls++ }
                override fun onHeatFinished(playerPosition: Int, payout: Int, points: Int) { feedbackCalls++ }
            },
            ambientParticles = object : RaceEventListener {
                override fun onLand(truck: TruckState, hardLanding: Boolean) { ambientCalls++ }
                override fun onMudSplash(truck: TruckState) { ambientCalls++ }
                override fun onWaterSplash(truck: TruckState) { ambientCalls++ }
                override fun onTruckBump(x: Float, y: Float, intensity: Float, involvesPlayer: Boolean) { ambientCalls++ }
                override fun onTireBounce(x: Float, y: Float, involvesPlayer: Boolean) { ambientCalls++ }
            },
        )

        engine.startAttractRace(0)
        repeat(60 * 20) { engine.stepFixed() }
        assertEquals("Attract mode must fire zero player-facing audio/haptic/popup events", 0, feedbackCalls)
        assertTrue("Attract mode should still allow ambient dust/splash/spark particles", ambientCalls > 0)

        // Switching to real Championship mode must restore full feedback callbacks
        engine.startChampionshipHeat(0)
        repeat(180) { engine.stepFixed() }
        assertTrue("Championship countdown/GO must deliver active feedback events", feedbackCalls >= 4)
    }

    @Test
    fun track3ShortcutAntiCheatRejectsSkippingEarlyCheckpoints() {
        val engine = RaceEngine()
        engine.startQuickRace(2, reversed = false)
        while (engine.isCountdownActive) engine.stepFixed()

        val t = engine.playerTruck
        // Jump straight from start line to Track 3 shortcut midpoint without hitting CP 1..2
        val scMid = engine.track.definition.shortcuts.first().points[2]
        t.x = scMid.x
        t.y = scMid.y
        t.vx = 0f
        t.vy = 0f
        engine.playerBrakeHeld = true
        engine.stepFixed()

        assertEquals("Shortcut bridge must not advance past CP 1..2 if skipped", 1, t.nextCheckpointIdx)
        assertEquals(0, t.checkpointsPassedInLap)
    }
}
