package com.happypuppy.dirtthunder.sim

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.cos
import kotlin.math.sin

class TruckPhysicsTest {

    @Test
    fun upgradesIncreaseTopSpeedAndAccel() {
        val engineSlow = RaceEngine()
        engineSlow.championship.upgrades.reset()
        engineSlow.startChampionshipHeat(0)
        while (engineSlow.isCountdownActive) engineSlow.stepFixed()
        var slowMax = 0f
        repeat(75) {
            engineSlow.stepFixed()
            if (engineSlow.playerTruck.speed() > slowMax) slowMax = engineSlow.playerTruck.speed()
        }

        val engineFast = RaceEngine()
        engineFast.championship.upgrades.topSpeed = 5
        engineFast.championship.upgrades.accel = 5
        engineFast.startChampionshipHeat(0)
        while (engineFast.isCountdownActive) engineFast.stepFixed()
        var fastMax = 0f
        repeat(75) {
            engineFast.stepFixed()
            if (engineFast.playerTruck.speed() > fastMax) fastMax = engineFast.playerTruck.speed()
        }

        assertTrue("Upgraded truck ($fastMax) should beat stock ($slowMax) by >= 45 u/s", fastMax > slowMax + 45f)
    }

    @Test
    fun nitroBoostConsumesStockAndAcceleratesTruck() {
        val engine = RaceEngine()
        engine.startQuickRace(0)
        // Clear countdown
        while (engine.isCountdownActive) engine.stepFixed()
        repeat(30) { engine.stepFixed() }

        val stockBefore = engine.playerTruck.nitroStock
        val speedBefore = engine.playerTruck.speed()
        engine.playerNitroTrigger = true
        repeat(45) { engine.stepFixed() }

        assertEquals(stockBefore - 1, engine.playerTruck.nitroStock)
        assertTrue("Nitro should still be active after 0.75s", engine.playerTruck.isNitroActive)
        assertTrue("Nitro should boost speed (before=$speedBefore, after=${engine.playerTruck.speed()})", engine.playerTruck.speed() > speedBefore + 30f)
    }

    @Test
    fun rampLaunchesTruckAirborneAndShocksReduceLandingPenalty() {
        fun runJumpWithShocks(shocksLevel: Int): Pair<Float, Float> {
            val engine = RaceEngine()
            engine.championship.upgrades.shocks = shocksLevel
            engine.championship.upgrades.topSpeed = 4
            engine.championship.upgrades.accel = 4
            engine.startChampionshipHeat(0)
            while (engine.isCountdownActive) engine.stepFixed()

            val track = engine.track
            val ramp = track.ramps.first()
            val t = engine.playerTruck
            // Place truck directly behind ramp aligned with launch direction at high speed
            val dx = cos(ramp.launchAngleRad.toDouble()).toFloat()
            val dy = sin(ramp.launchAngleRad.toDouble()).toFloat()
            t.x = ramp.x - dx * 28f
            t.y = ramp.y - dy * 28f
            t.headingRad = ramp.launchAngleRad
            t.vx = dx * 210f
            t.vy = dy * 210f
            t.z = 0f
            t.vz = 0f

            var maxZ = 0f
            var landedSpeed = 0f
            var sawAirborne = false
            for (step in 0 until 120) {
                engine.playerSteerInput = 0f
                engine.stepFixed()
                if (t.z > maxZ) maxZ = t.z
                if (t.isAirborne) sawAirborne = true
                if (sawAirborne && !t.isAirborne) {
                    landedSpeed = t.speed()
                    break
                }
            }
            return maxZ to landedSpeed
        }

        val (maxZ0, landSpeed0) = runJumpWithShocks(0)
        val (maxZ5, landSpeed5) = runJumpWithShocks(5)

        assertTrue("Truck must launch airborne off ramp (maxZ=$maxZ0)", maxZ0 > 18f)
        assertTrue(
            "Lv 5 Shocks landing speed ($landSpeed5) should beat Lv 0 Shocks ($landSpeed0)",
            landSpeed5 > landSpeed0 + 10f,
        )
    }

    @Test
    fun mudBogSlowsTruckMoreThanPackedClay() {
        val track = TrackCatalog.getTrack(1, reversed = false) // Switchback Pit has large central mud bog
        val mud = track.definition.mudPits.first()
        assertEquals(SurfaceType.MUD_BOG, track.sampleSurface(mud.x, mud.y))
        assertTrue(SurfaceType.MUD_BOG.speedMult < SurfaceType.PACKED_CLAY.speedMult)
        assertTrue(SurfaceType.WATER_TRAP.speedMult < SurfaceType.PACKED_CLAY.speedMult)
    }

    @Test
    fun higherTiresLevelReducesLateralDriftRetention() {
        for (i in 0 until Tuning.MAX_UPGRADE_LEVEL) {
            assertTrue(
                "Tires level ${i + 1} should grip tighter than level $i",
                Tuning.LATERAL_GRIP_RETENTION[i + 1] < Tuning.LATERAL_GRIP_RETENTION[i],
            )
            assertTrue(
                "Turn rate level ${i + 1} should exceed level $i",
                Tuning.TURN_RATE_BY_LEVEL[i + 1] > Tuning.TURN_RATE_BY_LEVEL[i],
            )
        }
    }

    @Test
    fun wallCollisionDoesNotDeadStopOrProduceNaN() {
        val engine = RaceEngine()
        engine.startQuickRace(0)
        while (engine.isCountdownActive) engine.stepFixed()

        // Drive hard left toward inner/outer berm for 2 seconds
        engine.playerSteerInput = 1f
        repeat(120) { engine.stepFixed() }
        val t = engine.playerTruck
        assertFalse("Truck state must never be NaN", AiDriver.isNaNState(t))
        assertTrue("Glancing wall collision should retain speed (${t.speed()})", t.speed() > 40f)
    }

    @Test
    fun humanPlayerAntiStuckAimsAlongLocalTrackNotStartLine() {
        val engine = RaceEngine()
        engine.startChampionshipHeat(0)
        while (engine.isCountdownActive) engine.stepFixed()

        val wp45 = engine.track.waypoints[45]
        val wp47 = engine.track.waypoints[47]
        val t = engine.playerTruck
        t.x = wp45.x
        t.y = wp45.y
        t.headingRad = 0f

        // Simulate truck pinned stationary near waypoints[45] until anti-stuck triggers (~1.35s)
        var recovered = false
        for (step in 0 until 100) {
            t.x = wp45.x
            t.y = wp45.y
            t.vx = 0f
            t.vy = 0f
            engine.playerBrakeHeld = false
            engine.stepFixed()
            if (t.speed() >= 60f) {
                recovered = true
                break
            }
        }

        assertTrue("Anti-stuck recovery should trigger when pinned stationary", recovered)
        val expectedAngle = kotlin.math.atan2((wp47.y - wp45.y).toDouble(), (wp47.x - wp45.x).toDouble()).toFloat()
        val angleDiff = kotlin.math.abs(BakedTrack.normalizeAngle(t.headingRad - expectedAngle))
        assertTrue(
            "Anti-stuck should aim at local waypoints[47] (expected=$expectedAngle, actual=${t.headingRad}, aiWp=${t.aiWaypointIdx})",
            angleDiff < 0.25f,
        )
    }
}
