package com.happypuppy.dirtthunder.sim

import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

data class Vec2f(val x: Float, val y: Float)

data class MudPitDef(
    val x: Float,
    val y: Float,
    val rx: Float,
    val ry: Float,
    val angleRad: Float = 0f,
)

data class WaterPoolDef(
    val x: Float,
    val y: Float,
    val rx: Float,
    val ry: Float,
    val angleRad: Float = 0f,
)

data class MogulStripDef(
    val x: Float,
    val y: Float,
    val halfLen: Float,
    val halfWidth: Float,
    val angleRad: Float,
)

data class JumpRampDef(
    val x: Float,
    val y: Float,
    val halfLen: Float,
    val halfWidth: Float,
    val launchAngleRad: Float,
    val power: Float = 1.0f,
    val flipWhenReversed: Boolean = true,
)

data class TireStackDef(
    val x: Float,
    val y: Float,
    val radius: Float = 13f,
)

data class ShortcutDef(
    val points: List<Vec2f>,
    val halfWidth: Float,
)

/**
 * Baked checkpoint bridge for a legal track shortcut branch so taking the shortcut
 * advances skipped main-loop checkpoints cleanly without permitting start/finish skips.
 */
data class ShortcutCheckpointBridge(
    val triggerX: Float,
    val triggerY: Float,
    val triggerRadius: Float,
    val firstBypassCp: Int,
    val lastBypassCp: Int,
    val exitCp: Int,
)

data class DirtMoundDef(
    val x: Float,
    val y: Float,
    val radius: Float,
    val height: Float = 26f,
)

data class BannerArchDef(
    val x: Float,
    val y: Float,
    val halfSpan: Float,
    val angleRad: Float,
)

data class GuardrailDef(
    val x1: Float,
    val y1: Float,
    val x2: Float,
    val y2: Float,
)

data class TrackDefinition(
    val index: Int,
    val name: String,
    val subtitle: String,
    val difficulty: String,
    val controlPoints: List<Vec2f>,
    val halfWidth: Float,
    val shortcuts: List<ShortcutDef> = emptyList(),
    val mudPits: List<MudPitDef> = emptyList(),
    val waterPools: List<WaterPoolDef> = emptyList(),
    val moguls: List<MogulStripDef> = emptyList(),
    val ramps: List<JumpRampDef> = emptyList(),
    val tireStacks: List<TireStackDef> = emptyList(),
    val pickupAnchors: List<Vec2f> = emptyList(),
    val dirtMounds: List<DirtMoundDef> = emptyList(),
    val bannerArches: List<BannerArchDef> = emptyList(),
    val guardrails: List<GuardrailDef> = emptyList(),
    val starterBooth: Vec2f? = null,
    val isFigure8: Boolean = false,
)

/**
 * Pure-Kotlin baked track representation with O(1) surface, wall distance, wall normal,
 * and ramp lookup on a 240x135 grid (4 virtual units per cell).
 */
class BakedTrack(
    val definition: TrackDefinition,
    val reversed: Boolean,
    val waypoints: Array<Vec2f>,
    val waypointTangents: Array<Vec2f>,
    val checkpoints: IntArray,
    val shortcutBridges: Array<ShortcutCheckpointBridge>,
    val ramps: Array<JumpRampDef>,
    val tireStacks: Array<TireStackDef>,
    val pickupAnchors: Array<Vec2f>,
    val surfaceGrid: ByteArray,
    val distToWallGrid: FloatArray,
    val wallNormalX: FloatArray,
    val wallNormalY: FloatArray,
    val rampIndexGrid: ByteArray,
    val startLineCenter: Vec2f,
    val startLineTangent: Vec2f,
    val startLineNormal: Vec2f,
) {
    val displayName: String
        get() = if (reversed) "${definition.name} (REV)" else definition.name

    fun sampleSurface(x: Float, y: Float): SurfaceType {
        val idx = cellIndex(x, y)
        return SurfaceType.fromId(surfaceGrid[idx])
    }

    fun sampleWallDist(x: Float, y: Float): Float = distToWallGrid[cellIndex(x, y)]

    fun sampleWallNormalX(x: Float, y: Float): Float = wallNormalX[cellIndex(x, y)]

    fun sampleWallNormalY(x: Float, y: Float): Float = wallNormalY[cellIndex(x, y)]

    fun sampleRampIndex(x: Float, y: Float): Int = rampIndexGrid[cellIndex(x, y)].toInt()

    fun cellIndex(x: Float, y: Float): Int {
        val gx = (x / Tuning.GRID_CELL).toInt().coerceIn(0, Tuning.GRID_W - 1)
        val gy = (y / Tuning.GRID_CELL).toInt().coerceIn(0, Tuning.GRID_H - 1)
        return gy * Tuning.GRID_W + gx
    }

    companion object {
        private const val WAYPOINT_SAMPLES = 96
        private const val CHECKPOINT_COUNT = 8

        fun bake(def: TrackDefinition, reversed: Boolean): BakedTrack {
            val rawLoop = sampleCatmullRomClosed(def.controlPoints, WAYPOINT_SAMPLES)
            val orderedLoop = if (reversed) {
                val out = ArrayList<Vec2f>(rawLoop.size)
                out.add(rawLoop[0])
                for (i in rawLoop.size - 1 downTo 1) {
                    out.add(rawLoop[i])
                }
                out
            } else {
                rawLoop
            }

            val waypoints = orderedLoop.toTypedArray()
            val n = waypoints.size
            val tangents = Array(n) { i ->
                val prev = waypoints[(i - 1 + n) % n]
                val next = waypoints[(i + 1) % n]
                val dx = next.x - prev.x
                val dy = next.y - prev.y
                val len = max(0.001f, hypot(dx.toDouble(), dy.toDouble()).toFloat())
                Vec2f(dx / len, dy / len)
            }

            val checkpoints = IntArray(CHECKPOINT_COUNT) { idx ->
                (idx * n) / CHECKPOINT_COUNT
            }

            val bakedRamps = def.ramps.map { r ->
                if (reversed && r.flipWhenReversed) {
                    r.copy(launchAngleRad = normalizeAngle(r.launchAngleRad + PI.toFloat()))
                } else {
                    r
                }
            }.toTypedArray()

            // Bake legal shortcut checkpoint bridges (never bypassing start/finish CP 0)
            val shortcutBridges = ArrayList<ShortcutCheckpointBridge>(def.shortcuts.size)
            for (sc in def.shortcuts) {
                if (sc.points.size < 2) continue
                val wpA = nearestWaypointIndex(waypoints, sc.points.first())
                val wpB = nearestWaypointIndex(waypoints, sc.points.last())
                val entryWp = min(wpA, wpB)
                val exitWp = max(wpA, wpB)
                var firstCp = Int.MAX_VALUE
                var lastCp = -1
                for (c in 1 until CHECKPOINT_COUNT - 1) {
                    val cpWp = checkpoints[c]
                    if (cpWp in entryWp..exitWp) {
                        if (c < firstCp) firstCp = c
                        if (c > lastCp) lastCp = c
                    }
                }
                if (lastCp >= firstCp && lastCp + 1 < CHECKPOINT_COUNT) {
                    val mid = sc.points[sc.points.size / 2]
                    shortcutBridges.add(
                        ShortcutCheckpointBridge(
                            triggerX = mid.x,
                            triggerY = mid.y,
                            triggerRadius = sc.halfWidth + 24f,
                            firstBypassCp = firstCp,
                            lastBypassCp = lastCp,
                            exitCp = lastCp + 1,
                        ),
                    )
                }
            }

            // Pre-sample shortcut polylines into segments for distance checks
            val shortcutPolylines = def.shortcuts.map { sc ->
                sampleCatmullRomOpen(sc.points, 20) to sc.halfWidth
            }

            val gridCount = Tuning.GRID_W * Tuning.GRID_H
            val surfaceGrid = ByteArray(gridCount)
            val distToWallGrid = FloatArray(gridCount)
            val wallNormalX = FloatArray(gridCount)
            val wallNormalY = FloatArray(gridCount)
            val rampIndexGrid = ByteArray(gridCount) { -1 }

            val hw = def.halfWidth
            val packedBand = hw * 0.78f

            for (gy in 0 until Tuning.GRID_H) {
                val wy = (gy + 0.5f) * Tuning.GRID_CELL
                for (gx in 0 until Tuning.GRID_W) {
                    val wx = (gx + 0.5f) * Tuning.GRID_CELL
                    val idx = gy * Tuning.GRID_W + gx

                    // Minimum signed distance from road boundary: > 0 means inside road
                    var bestClearance = -9999f
                    var bestCenterX = waypoints[0].x
                    var bestCenterY = waypoints[0].y
                    var bestNormRatio = 2f

                    // Main loop segments
                    for (i in 0 until n) {
                        val a = waypoints[i]
                        val b = waypoints[(i + 1) % n]
                        val proj = closestPointOnSegment(wx, wy, a.x, a.y, b.x, b.y)
                        val dx = wx - proj.x
                        val dy = wy - proj.y
                        val d = sqrt(dx * dx + dy * dy)
                        val clearance = hw - d
                        if (clearance > bestClearance) {
                            bestClearance = clearance
                            bestCenterX = proj.x
                            bestCenterY = proj.y
                            bestNormRatio = d / hw
                        }
                    }

                    // Optional shortcut lanes
                    for ((pts, scHw) in shortcutPolylines) {
                        for (i in 0 until pts.size - 1) {
                            val a = pts[i]
                            val b = pts[i + 1]
                            val proj = closestPointOnSegment(wx, wy, a.x, a.y, b.x, b.y)
                            val dx = wx - proj.x
                            val dy = wy - proj.y
                            val d = sqrt(dx * dx + dy * dy)
                            val clearance = scHw - d
                            if (clearance > bestClearance) {
                                bestClearance = clearance
                                bestCenterX = proj.x
                                bestCenterY = proj.y
                                bestNormRatio = d / scHw
                            }
                        }
                    }

                    // Clamp inside stadium perimeter safe frame
                    val marginX = min(wx - (Tuning.ARENA_MIN_X - 18f), (Tuning.ARENA_MAX_X + 18f) - wx)
                    val marginY = min(wy - (Tuning.ARENA_MIN_Y - 12f), (Tuning.ARENA_MAX_Y + 12f) - wy)
                    val arenaClearance = min(marginX, marginY)
                    if (arenaClearance < bestClearance) {
                        bestClearance = arenaClearance
                    }

                    distToWallGrid[idx] = bestClearance

                    // Normal points from cell toward nearest road centerline
                    val toCx = bestCenterX - wx
                    val toCy = bestCenterY - wy
                    val toLen = sqrt(toCx * toCx + toCy * toCy)
                    if (toLen > 0.001f) {
                        wallNormalX[idx] = toCx / toLen
                        wallNormalY[idx] = toCy / toLen
                    } else {
                        wallNormalX[idx] = 0f
                        wallNormalY[idx] = 1f
                    }

                    if (bestClearance <= 0f) {
                        surfaceGrid[idx] = SurfaceType.WALL.id
                        continue
                    }

                    // Base drivable surface: packed clay in center, loose dirt on outer apron
                    var surf = if (bestNormRatio <= packedBand / hw) {
                        SurfaceType.PACKED_CLAY
                    } else {
                        SurfaceType.LOOSE_DIRT
                    }

                    // Apply hazards in priority order: Mud -> Water -> Moguls -> Ramps
                    for (mud in def.mudPits) {
                        if (pointInEllipse(wx, wy, mud.x, mud.y, mud.rx, mud.ry, mud.angleRad)) {
                            surf = SurfaceType.MUD_BOG
                            break
                        }
                    }
                    for (water in def.waterPools) {
                        if (pointInEllipse(wx, wy, water.x, water.y, water.rx, water.ry, water.angleRad)) {
                            surf = SurfaceType.WATER_TRAP
                            break
                        }
                    }
                    for (mogul in def.moguls) {
                        if (pointInOrientedBox(wx, wy, mogul.x, mogul.y, mogul.halfLen, mogul.halfWidth, mogul.angleRad)) {
                            surf = SurfaceType.MOGUL_BUMPS
                            break
                        }
                    }
                    for (ri in bakedRamps.indices) {
                        val ramp = bakedRamps[ri]
                        if (pointInOrientedBox(wx, wy, ramp.x, ramp.y, ramp.halfLen, ramp.halfWidth, ramp.launchAngleRad)) {
                            surf = SurfaceType.JUMP_RAMP
                            rampIndexGrid[idx] = ri.toByte()
                            break
                        }
                    }

                    surfaceGrid[idx] = surf.id
                }
            }

            // Stamp tire stacks as physical circular barriers (with outward normals)
            for (tire in def.tireStacks) {
                val minGx = ((tire.x - tire.radius - 4f) / Tuning.GRID_CELL).toInt().coerceIn(0, Tuning.GRID_W - 1)
                val maxGx = ((tire.x + tire.radius + 4f) / Tuning.GRID_CELL).toInt().coerceIn(0, Tuning.GRID_W - 1)
                val minGy = ((tire.y - tire.radius - 4f) / Tuning.GRID_CELL).toInt().coerceIn(0, Tuning.GRID_H - 1)
                val maxGy = ((tire.y + tire.radius + 4f) / Tuning.GRID_CELL).toInt().coerceIn(0, Tuning.GRID_H - 1)
                for (gy in minGy..maxGy) {
                    val wy = (gy + 0.5f) * Tuning.GRID_CELL
                    for (gx in minGx..maxGx) {
                        val wx = (gx + 0.5f) * Tuning.GRID_CELL
                        val dx = wx - tire.x
                        val dy = wy - tire.y
                        val d = sqrt(dx * dx + dy * dy)
                        if (d <= tire.radius) {
                            val idx = gy * Tuning.GRID_W + gx
                            surfaceGrid[idx] = SurfaceType.TIRE_BARRIER.id
                            distToWallGrid[idx] = -(tire.radius - d)
                            if (d > 0.001f) {
                                wallNormalX[idx] = dx / d
                                wallNormalY[idx] = dy / d
                            }
                        }
                    }
                }
            }

            val startCenter = waypoints[0]
            val startTan = tangents[0]
            val startNorm = Vec2f(-startTan.y, startTan.x)

            val anchors = if (def.pickupAnchors.isNotEmpty()) {
                def.pickupAnchors.toTypedArray()
            } else {
                arrayOf(
                    waypoints[n / 4],
                    waypoints[n / 2],
                    waypoints[(3 * n) / 4],
                )
            }

            return BakedTrack(
                definition = def,
                reversed = reversed,
                waypoints = waypoints,
                waypointTangents = tangents,
                checkpoints = checkpoints,
                shortcutBridges = shortcutBridges.toTypedArray(),
                ramps = bakedRamps,
                tireStacks = def.tireStacks.toTypedArray(),
                pickupAnchors = anchors,
                surfaceGrid = surfaceGrid,
                distToWallGrid = distToWallGrid,
                wallNormalX = wallNormalX,
                wallNormalY = wallNormalY,
                rampIndexGrid = rampIndexGrid,
                startLineCenter = startCenter,
                startLineTangent = startTan,
                startLineNormal = startNorm,
            )
        }

        private fun sampleCatmullRomClosed(pts: List<Vec2f>, totalSamples: Int): List<Vec2f> {
            val m = pts.size
            // First oversample, then resample by arc length for uniform spacing
            val dense = ArrayList<Vec2f>(m * 16)
            for (i in 0 until m) {
                val p0 = pts[(i - 1 + m) % m]
                val p1 = pts[i]
                val p2 = pts[(i + 1) % m]
                val p3 = pts[(i + 2) % m]
                val sub = 16
                for (s in 0 until sub) {
                    val t = s.toFloat() / sub.toFloat()
                    dense.add(catmullRom(p0, p1, p2, p3, t))
                }
            }
            val cumLen = FloatArray(dense.size + 1)
            for (i in dense.indices) {
                val a = dense[i]
                val b = dense[(i + 1) % dense.size]
                cumLen[i + 1] = cumLen[i] + hypot((b.x - a.x).toDouble(), (b.y - a.y).toDouble()).toFloat()
            }
            val totalLen = cumLen[dense.size]
            val result = ArrayList<Vec2f>(totalSamples)
            var seg = 0
            for (k in 0 until totalSamples) {
                val target = (k.toFloat() / totalSamples.toFloat()) * totalLen
                while (seg < dense.size - 1 && cumLen[seg + 1] < target) {
                    seg++
                }
                val segLen = max(0.0001f, cumLen[seg + 1] - cumLen[seg])
                val frac = ((target - cumLen[seg]) / segLen).coerceIn(0f, 1f)
                val a = dense[seg]
                val b = dense[(seg + 1) % dense.size]
                result.add(Vec2f(a.x + (b.x - a.x) * frac, a.y + (b.y - a.y) * frac))
            }
            return result
        }

        private fun sampleCatmullRomOpen(pts: List<Vec2f>, totalSamples: Int): List<Vec2f> {
            if (pts.size < 2) return pts
            val dense = ArrayList<Vec2f>(pts.size * 8)
            for (i in 0 until pts.size - 1) {
                val p0 = pts[max(0, i - 1)]
                val p1 = pts[i]
                val p2 = pts[i + 1]
                val p3 = pts[min(pts.size - 1, i + 2)]
                val sub = 8
                for (s in 0 until sub) {
                    dense.add(catmullRom(p0, p1, p2, p3, s.toFloat() / sub.toFloat()))
                }
            }
            dense.add(pts.last())
            if (dense.size <= totalSamples) return dense
            val result = ArrayList<Vec2f>(totalSamples)
            for (k in 0 until totalSamples) {
                val idx = ((k.toFloat() / (totalSamples - 1).toFloat()) * (dense.size - 1)).toInt()
                result.add(dense[idx])
            }
            return result
        }

        private fun catmullRom(p0: Vec2f, p1: Vec2f, p2: Vec2f, p3: Vec2f, t: Float): Vec2f {
            val t2 = t * t
            val t3 = t2 * t
            val x = 0.5f * (
                (2f * p1.x) +
                    (-p0.x + p2.x) * t +
                    (2f * p0.x - 5f * p1.x + 4f * p2.x - p3.x) * t2 +
                    (-p0.x + 3f * p1.x - 3f * p2.x + p3.x) * t3
                )
            val y = 0.5f * (
                (2f * p1.y) +
                    (-p0.y + p2.y) * t +
                    (2f * p0.y - 5f * p1.y + 4f * p2.y - p3.y) * t2 +
                    (-p0.y + 3f * p1.y - 3f * p2.y + p3.y) * t3
                )
            return Vec2f(x, y)
        }

        private fun closestPointOnSegment(px: Float, py: Float, ax: Float, ay: Float, bx: Float, by: Float): Vec2f {
            val abx = bx - ax
            val aby = by - ay
            val abLenSq = abx * abx + aby * aby
            if (abLenSq <= 0.0001f) return Vec2f(ax, ay)
            val t = (((px - ax) * abx + (py - ay) * aby) / abLenSq).coerceIn(0f, 1f)
            return Vec2f(ax + abx * t, ay + aby * t)
        }

        private fun pointInEllipse(px: Float, py: Float, cx: Float, cy: Float, rx: Float, ry: Float, angleRad: Float): Boolean {
            val dx = px - cx
            val dy = py - cy
            val c = cos(-angleRad.toDouble()).toFloat()
            val s = sin(-angleRad.toDouble()).toFloat()
            val lx = dx * c - dy * s
            val ly = dx * s + dy * c
            val nx = lx / max(1f, rx)
            val ny = ly / max(1f, ry)
            return nx * nx + ny * ny <= 1f
        }

        private fun pointInOrientedBox(
            px: Float,
            py: Float,
            cx: Float,
            cy: Float,
            halfLen: Float,
            halfWidth: Float,
            angleRad: Float,
        ): Boolean {
            val dx = px - cx
            val dy = py - cy
            val c = cos(-angleRad.toDouble()).toFloat()
            val s = sin(-angleRad.toDouble()).toFloat()
            val lx = dx * c - dy * s
            val ly = dx * s + dy * c
            return lx >= -halfLen && lx <= halfLen && ly >= -halfWidth && ly <= halfWidth
        }

        fun normalizeAngle(angle: Float): Float {
            var a = angle
            val twoPi = (2.0 * PI).toFloat()
            val pi = PI.toFloat()
            while (a > pi) a -= twoPi
            while (a < -pi) a += twoPi
            return a
        }

        fun headingFromVector(dx: Float, dy: Float): Float = atan2(dy.toDouble(), dx.toDouble()).toFloat()

        private fun nearestWaypointIndex(waypoints: Array<Vec2f>, pt: Vec2f): Int {
            var bestIdx = 0
            var bestD2 = Float.MAX_VALUE
            for (i in waypoints.indices) {
                val wp = waypoints[i]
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
    }
}
