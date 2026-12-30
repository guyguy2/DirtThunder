package com.happypuppy.dirtthunder.sim

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TrackCatalogTest {

    @Test
    fun allEightTracksExistForwardAndReverseWithValidSafeBounds() {
        assertEquals(Tuning.TRACK_COUNT, TrackCatalog.definitions.size)

        for (trackIdx in 0 until Tuning.TRACK_COUNT) {
            for (rev in listOf(false, true)) {
                val track = TrackCatalog.getTrack(trackIdx, rev)
                assertTrue("Track ${track.displayName} needs >= 64 waypoints", track.waypoints.size >= 64)
                assertEquals(8, track.checkpoints.size)
                assertTrue("Track ${track.displayName} needs pickup anchors", track.pickupAnchors.size >= 3)

                // Every waypoint must stay inside the safe playable frame and be drivable
                for ((i, wp) in track.waypoints.withIndex()) {
                    assertTrue(
                        "${track.displayName} wp[$i] x=${wp.x} outside safe arena",
                        wp.x in Tuning.ARENA_MIN_X..Tuning.ARENA_MAX_X,
                    )
                    assertTrue(
                        "${track.displayName} wp[$i] y=${wp.y} outside safe arena",
                        wp.y in Tuning.ARENA_MIN_Y..Tuning.ARENA_MAX_Y,
                    )
                    val surf = track.sampleSurface(wp.x, wp.y)
                    assertTrue(
                        "${track.displayName} wp[$i] (${wp.x},${wp.y}) sampled non-drivable $surf",
                        surf.isDrivable,
                    )
                }

                // Every pickup anchor must be on a drivable surface
                for ((i, anchor) in track.pickupAnchors.withIndex()) {
                    val surf = track.sampleSurface(anchor.x, anchor.y)
                    assertTrue(
                        "${track.displayName} pickup[$i] (${anchor.x},${anchor.y}) on $surf",
                        surf.isDrivable,
                    )
                }
            }
        }
    }

    @Test
    fun reverseTrackFlipsWaypointsAndRampDirections() {
        val fwd = TrackCatalog.getTrack(0, reversed = false)
        val rev = TrackCatalog.getTrack(0, reversed = true)

        assertFalse(fwd.reversed)
        assertTrue(rev.reversed)
        assertEquals(fwd.waypoints[0], rev.waypoints[0])
        // Forward tangent and reverse tangent at start line should be roughly opposite (dot < -0.9)
        val dot = fwd.startLineTangent.x * rev.startLineTangent.x + fwd.startLineTangent.y * rev.startLineTangent.y
        assertTrue("Reverse start tangent should oppose forward tangent (dot=$dot)", dot < -0.9f)

        // Ramp launch directions must flip by ~PI
        val fwdRamp = fwd.ramps.first()
        val revRamp = rev.ramps.first()
        val rDot = kotlin.math.cos(fwdRamp.launchAngleRad.toDouble()) * kotlin.math.cos(revRamp.launchAngleRad.toDouble()) +
            kotlin.math.sin(fwdRamp.launchAngleRad.toDouble()) * kotlin.math.sin(revRamp.launchAngleRad.toDouble())
        assertTrue("Reverse ramp launch vector should oppose forward ramp (dot=$rDot)", rDot < -0.95)
    }

    @Test
    fun championshipHeatsMapToLoop1ForwardAndLoop2Reverse() {
        for (heat in 0 until Tuning.TOTAL_CHAMPIONSHIP_HEATS) {
            val track = TrackCatalog.trackForHeat(heat)
            assertEquals(heat % Tuning.TRACK_COUNT, track.definition.index)
            assertEquals(heat >= Tuning.TRACK_COUNT, track.reversed)
        }
    }

    @Test
    fun track3AndTrack8ShortcutsCompleteValidLapsForwardAndReverse() {
        val shortcutTracks = listOf(2, 7) // Track 3 (FORKED GULCH) and Track 8 (APEX DOME)
        for (trackIdx in shortcutTracks) {
            for (reversed in listOf(false, true)) {
                val engine = RaceEngine()
                engine.startQuickRace(trackIdx, reversed)
                while (engine.isCountdownActive) engine.stepFixed()

                val track = engine.track
                val sc = track.definition.shortcuts.first()
                val scPts = if (reversed) sc.points.reversed() else sc.points

                fun nearestWp(pt: Vec2f): Int {
                    var bestIdx = 0
                    var bestD2 = Float.MAX_VALUE
                    for (i in track.waypoints.indices) {
                        val wp = track.waypoints[i]
                        val dx = wp.x - pt.x
                        val dy = wp.y - pt.y
                        val d2 = dx * dx + dy * dy
                        if (d2 < bestD2) {
                            bestD2 = d2
                            bestIdx = i
                        }
                    }
                    return bestIdx
                }

                val entryWp = nearestWp(scPts.first())
                val exitWp = nearestWp(scPts.last())
                assertTrue("${track.displayName} shortcut entryWp=$entryWp should precede exitWp=$exitWp", entryWp < exitWp)

                val path = ArrayList<Vec2f>()
                for (i in 1..entryWp) path.add(track.waypoints[i])
                for (i in 0 until scPts.size - 1) {
                    val a = scPts[i]
                    val b = scPts[i + 1]
                    for (s in 0..4) {
                        val f = s / 4f
                        path.add(Vec2f(a.x + (b.x - a.x) * f, a.y + (b.y - a.y) * f))
                    }
                }
                for (i in exitWp until track.waypoints.size) path.add(track.waypoints[i])
                path.add(track.waypoints[0])

                val t = engine.playerTruck
                for (pt in path) {
                    t.x = pt.x
                    t.y = pt.y
                    t.vx = 0f
                    t.vy = 0f
                    engine.playerBrakeHeld = true
                    engine.stepFixed()
                }

                assertEquals(
                    "Driving ${track.displayName} shortcut must count a valid lap (nextCp=${t.nextCheckpointIdx}, passed=${t.checkpointsPassedInLap})",
                    2,
                    t.lap,
                )
            }
        }
    }
}
