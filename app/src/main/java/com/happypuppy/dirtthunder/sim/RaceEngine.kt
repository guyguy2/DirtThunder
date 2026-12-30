package com.happypuppy.dirtthunder.sim

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

interface RaceEventListener {
    fun onCountdownTick(number: Int) {}
    fun onRaceGo() {}
    fun onNitroBoost(truck: TruckState) {}
    fun onJumpLaunch(truck: TruckState) {}
    fun onLand(truck: TruckState, hardLanding: Boolean) {}
    fun onMudSplash(truck: TruckState) {}
    fun onWaterSplash(truck: TruckState) {}
    fun onTruckBump(x: Float, y: Float, intensity: Float, involvesPlayer: Boolean) {}
    fun onTireBounce(x: Float, y: Float, involvesPlayer: Boolean) {}
    fun onPickupCollected(truck: TruckState, type: PickupType, x: Float, y: Float) {}
    fun onLapComplete(truck: TruckState, newLap: Int, isFinalLap: Boolean) {}
    fun onHeatFinished(playerPosition: Int, payout: Int, points: Int) {}
}

data class HeatSummary(
    val heatIndex: Int, // 0..15
    val trackName: String,
    val reversed: Boolean,
    val standings: List<TruckStanding>,
    val playerPosition: Int,
    val podiumPayout: Int,
    val pickupCashBonus: Int,
    val pointsEarned: Int,
    val playerBestLapSec: Float,
    val isNewBestLap: Boolean,
)

data class TruckStanding(
    val archetype: TruckArchetype,
    val isPlayer: Boolean,
    val position: Int,
    val finishTime: Float,
    val pointsAwarded: Int,
)

class ChampionshipState {
    var currentHeatIndex: Int = 0 // 0..15
    var cash: Int = Tuning.STARTING_CASH
    var nitroStock: Int = Tuning.NITRO_START_STOCK
    val upgrades: TruckUpgrades = TruckUpgrades()
    val totalPoints: IntArray = IntArray(4) // indexed by TruckArchetype.ordinal
    var highestTrackUnlocked: Int = Tuning.QUICK_RACE_INITIAL_UNLOCKED - 1 // 0-based index (3 = Tracks 1-4)
    var active: Boolean = false

    fun resetNewChampionship() {
        currentHeatIndex = 0
        cash = Tuning.STARTING_CASH
        nitroStock = Tuning.NITRO_START_STOCK
        upgrades.reset()
        for (i in totalPoints.indices) totalPoints[i] = 0
        active = true
    }

    fun playerChampionshipRank(): Int {
        val playerPts = totalPoints[0]
        var rank = 1
        for (i in 1 until totalPoints.size) {
            if (totalPoints[i] > playerPts) rank++
        }
        return rank
    }
}

/**
 * Pure-Kotlin 60 Hz arcade dirt-racing simulation engine.
 * Zero libGDX or Android imports.
 */
class RaceEngine(
    var eventListener: RaceEventListener? = null,
) {
    val championship: ChampionshipState = ChampionshipState()
    val trucks: Array<TruckState> = arrayOf(
        TruckState(0, TruckArchetype.PLAYER_RED, isPlayer = true),
        TruckState(1, TruckArchetype.STEEL_ACE, isPlayer = false),
        TruckState(2, TruckArchetype.COBALT_BRAWLER, isPlayer = false),
        TruckState(3, TruckArchetype.AMBER_DRIFTER, isPlayer = false),
    )
    val pickups: Array<PickupState> = arrayOf(
        PickupState(PickupType.CASH),
        PickupState(PickupType.NITRO),
    )

    var track: BakedTrack = TrackCatalog.getTrack(0, reversed = false)
        private set

    var mode: GameMode = GameMode.ATTRACT
        private set
    var heatIndex: Int = 0
        private set
    var countdownTimer: Float = 0f
        private set
    var lastCountdownNumber: Int = 4
        private set
    var raceElapsedSec: Float = 0f
        private set
    var isCountdownActive: Boolean = false
        private set
    var isHeatComplete: Boolean = false
        private set
    var lastSummary: HeatSummary? = null
        private set

    // Deterministic LCG seed for pickup anchor rotation
    private var rngState: Int = 0x5EED1234
    private var finishCounter: Int = 0
    private var accumulator: Float = 0f
    private var aiHeatLevel: Int = 0

    // Deferred championship rewards (committed atomically when player advances past HEAT_RESULT)
    private var pendingHeatPoints: IntArray? = null
    private var pendingPayout: Int = 0
    private var pendingPickupCash: Int = 0
    private var pendingNitroStock: Int = 0
    private var championshipResultCommitted: Boolean = false

    // Player live controls (written by input layer)
    var playerSteerInput: Float = 0f
    var playerBrakeHeld: Boolean = false
    var playerNitroTrigger: Boolean = false
    var aiControlsPlayerForTest: Boolean = false

    val playerTruck: TruckState
        get() = trucks[0]

    /**
     * Live cash readout for HUD and HEAT_RESULT without mutating persisted [championship]
     * before the player commits the heat result (preventing RETRY / RESTART farming).
     */
    val displayChampionshipCash: Int
        get() = if (mode == GameMode.CHAMPIONSHIP && !championshipResultCommitted) {
            championship.cash + playerTruck.cashCollectedThisHeat + (lastSummary?.podiumPayout ?: 0)
        } else {
            championship.cash
        }

    fun startAttractRace(trackIdx: Int = 0) {
        mode = GameMode.ATTRACT
        heatIndex = trackIdx % Tuning.TRACK_COUNT
        track = TrackCatalog.getTrack(heatIndex, reversed = false)
        setupGrid(
            playerUpgrades = TruckUpgrades(1, 1, 1, 1),
            playerNitro = 3,
            aiHeatLevel = 3,
            skipCountdown = true,
        )
    }

    fun startChampionshipHeat(heatIdx: Int = championship.currentHeatIndex) {
        mode = GameMode.CHAMPIONSHIP
        heatIndex = heatIdx.coerceIn(0, Tuning.TOTAL_CHAMPIONSHIP_HEATS - 1)
        championship.currentHeatIndex = heatIndex
        championship.active = true
        val trackIdx = heatIndex % Tuning.TRACK_COUNT
        if (trackIdx > championship.highestTrackUnlocked) {
            championship.highestTrackUnlocked = trackIdx
        }
        track = TrackCatalog.trackForHeat(heatIndex)
        setupGrid(
            playerUpgrades = championship.upgrades,
            playerNitro = championship.nitroStock,
            aiHeatLevel = heatIndex,
            skipCountdown = false,
        )
    }

    fun startQuickRace(trackIdx: Int, reversed: Boolean = false) {
        mode = GameMode.QUICK_RACE
        heatIndex = trackIdx.coerceIn(0, Tuning.TRACK_COUNT - 1) + if (reversed) Tuning.TRACK_COUNT else 0
        track = TrackCatalog.getTrack(trackIdx, reversed)
        // Quick Race gives balanced Lv 2 truck stats so all 8 tracks feel punchy right away
        val quickUpgrades = TruckUpgrades(topSpeed = 2, accel = 2, tires = 2, shocks = 2)
        setupGrid(
            playerUpgrades = quickUpgrades,
            playerNitro = 4,
            aiHeatLevel = (trackIdx + if (reversed) 6 else 2).coerceIn(0, Tuning.TOTAL_CHAMPIONSHIP_HEATS - 1),
            skipCountdown = false,
        )
    }

    private fun setupGrid(
        playerUpgrades: TruckUpgrades,
        playerNitro: Int,
        aiHeatLevel: Int,
        skipCountdown: Boolean,
    ) {
        val waypoints = track.waypoints
        val n = waypoints.size
        // Place 2x2 staggered grid just behind start/finish line (waypoint n - 3 and n - 5)
        val row1Wp = waypoints[(n - 3) % n]
        val row2Wp = waypoints[(n - 6) % n]
        val tan1 = track.waypointTangents[(n - 3) % n]
        val tan2 = track.waypointTangents[(n - 6) % n]
        val norm1 = Vec2f(-tan1.y, tan1.x)
        val norm2 = Vec2f(-tan2.y, tan2.x)
        val heading1 = BakedTrack.headingFromVector(tan1.x, tan1.y)
        val heading2 = BakedTrack.headingFromVector(tan2.x, tan2.y)

        val latSpacing = 17f
        val startPositions = arrayOf(
            Triple(row2Wp.x + norm2.x * latSpacing, row2Wp.y + norm2.y * latSpacing, heading2), // Player starts P4/back-right for exciting overtakes
            Triple(row1Wp.x - norm1.x * latSpacing, row1Wp.y - norm1.y * latSpacing, heading1), // Steel Ace P1
            Triple(row1Wp.x + norm1.x * latSpacing, row1Wp.y + norm1.y * latSpacing, heading1), // Cobalt P2
            Triple(row2Wp.x - norm2.x * latSpacing, row2Wp.y - norm2.y * latSpacing, heading2), // Amber P3
        )
        val startWpIndices = intArrayOf((n - 6) % n, (n - 3) % n, (n - 3) % n, (n - 6) % n)

        this.aiHeatLevel = aiHeatLevel.coerceIn(0, Tuning.TOTAL_CHAMPIONSHIP_HEATS - 1)
        for (i in trucks.indices) {
            val t = trucks[i]
            val (sx, sy, sh) = startPositions[i]
            val upg = if (t.isPlayer) playerUpgrades else AiDriver.upgradesForHeat(t.archetype, this.aiHeatLevel)
            val nitro = if (t.isPlayer) playerNitro else AiDriver.nitroStockForHeat(this.aiHeatLevel)
            t.resetForHeat(sx, sy, sh, nitro, upg, startWpIndices[i])
        }

        pickups[0].reset(Tuning.PICKUP_FIRST_SPAWN_SEC)
        pickups[1].reset(Tuning.PICKUP_FIRST_SPAWN_SEC + 2.5f)

        raceElapsedSec = 0f
        finishCounter = 0
        accumulator = 0f
        isHeatComplete = false
        lastSummary = null
        pendingHeatPoints = null
        pendingPayout = 0
        pendingPickupCash = 0
        pendingNitroStock = 0
        championshipResultCommitted = false
        playerSteerInput = 0f
        playerBrakeHeld = false
        playerNitroTrigger = false
        rngState = 0x5EED1234 xor (heatIndex * 7919 + 101)

        if (skipCountdown) {
            countdownTimer = 0f
            isCountdownActive = false
            lastCountdownNumber = 0
        } else {
            countdownTimer = Tuning.COUNTDOWN_TOTAL_SEC
            isCountdownActive = true
            lastCountdownNumber = 4
        }
    }

    /**
     * Frame update using fixed-timestep accumulator (clamped dt <= 0.05s, max 4 substeps).
     */
    fun update(rawDt: Float) {
        val clamped = rawDt.coerceIn(0f, Tuning.MAX_DT)
        accumulator += clamped
        var steps = 0
        while (accumulator >= Tuning.FIXED_DT && steps < Tuning.MAX_SUBSTEPS) {
            stepFixed(Tuning.FIXED_DT)
            accumulator -= Tuning.FIXED_DT
            steps++
        }
    }

    /**
     * Single deterministic 1/60s simulation step (callable directly by JVM tests).
     */
    fun stepFixed(dt: Float = Tuning.FIXED_DT) {
        if (isHeatComplete) return

        if (isCountdownActive) {
            countdownTimer -= dt
            val num = when {
                countdownTimer > 1.8f -> 3
                countdownTimer > 0.9f -> 2
                countdownTimer > 0f -> 1
                else -> 0
            }
            if (num != lastCountdownNumber) {
                lastCountdownNumber = num
                if (num > 0) {
                    eventListener?.onCountdownTick(num)
                } else {
                    isCountdownActive = false
                    eventListener?.onRaceGo()
                }
            }
            return
        }

        raceElapsedSec += dt

        val playerProg = playerTruck.raceProgress
        val isAttract = (mode == GameMode.ATTRACT)
        val playerIsAiDriven = isAttract || aiControlsPlayerForTest

        // 1. Gather controls & step each truck's physics
        for (i in trucks.indices) {
            val t = trucks[i]
            val paceMult = if (t.isPlayer && !playerIsAiDriven) {
                if (t.finished) {
                    // After player finishes, AI cruises cleanly
                    AiDriver.updateAiControl(t, track, playerProg, attractMode = true, heatIndexZeroBased = aiHeatLevel)
                } else {
                    t.steeringInput = playerSteerInput.coerceIn(-1f, 1f)
                    t.brakeHeld = playerBrakeHeld
                    t.nitroRequested = playerNitroTrigger
                    playerNitroTrigger = false
                    1.0f
                }
            } else {
                // Keep rivals on real progressive difficulty + rubber-banding during aiControlsPlayerForTest
                // while the test-driven player truck holds neutral 1.0x pace.
                val useFlatAttractPace = isAttract || (t.isPlayer && aiControlsPlayerForTest)
                AiDriver.updateAiControl(t, track, playerProg, attractMode = useFlatAttractPace, heatIndexZeroBased = aiHeatLevel)
            }
            stepTruckPhysics(t, dt, paceMult)
        }

        // 2. Resolve truck-to-truck collisions (airborne trucks vault grounded ones!)
        resolveTruckCollisions()

        // 3. Update checkpoints, laps, live positions, and pickups
        for (i in trucks.indices) {
            updateCheckpointsAndLap(trucks[i], dt)
        }
        updateLivePositions()
        updatePickups(dt)

        // 4. Check heat completion
        if (mode == GameMode.ATTRACT) {
            if (playerTruck.finished) {
                startAttractRace((heatIndex + 1) % Tuning.TRACK_COUNT)
            }
        } else if (aiControlsPlayerForTest) {
            // Soak test waits until all 4 trucks finish
            if (trucks.all { it.finished }) {
                finalizeHeat()
            }
        } else if (playerTruck.finished) {
            finalizeHeat()
        }
    }

    private fun stepTruckPhysics(t: TruckState, dt: Float, paceMult: Float) {
        if (t.nitroCooldown > 0f) t.nitroCooldown = max(0f, t.nitroCooldown - dt)
        if (t.landingStunTimer > 0f) t.landingStunTimer = max(0f, t.landingStunTimer - dt)
        if (t.rampCooldown > 0f) t.rampCooldown = max(0f, t.rampCooldown - dt)
        if (t.bumpCooldown > 0f) t.bumpCooldown = max(0f, t.bumpCooldown - dt)
        if (t.splashCooldown > 0f) t.splashCooldown = max(0f, t.splashCooldown - dt)

        // Handle Nitro trigger
        if (t.nitroRequested) {
            t.nitroRequested = false
            if (t.nitroStock > 0 && !t.isNitroActive && t.nitroCooldown <= 0f) {
                t.nitroStock--
                t.nitroTimer = Tuning.NITRO_DURATION
                t.nitroCooldown = Tuning.NITRO_COOLDOWN
                eventListener?.onNitroBoost(t)
            }
        }
        if (t.nitroTimer > 0f) {
            t.nitroTimer = max(0f, t.nitroTimer - dt)
        }

        // Sample underlying surface
        val surface = track.sampleSurface(t.x, t.y)
        val prevSurface = t.currentSurface
        t.currentSurface = surface

        // Trigger mud / water splash SFX & particles when entering or driving briskly through hazards
        val speedNow = t.speed()
        if (!t.isAirborne && speedNow > 45f && t.splashCooldown <= 0f) {
            if (surface == SurfaceType.MUD_BOG && (prevSurface != SurfaceType.MUD_BOG || speedNow > 70f)) {
                t.splashCooldown = 0.28f
                eventListener?.onMudSplash(t)
            } else if (surface == SurfaceType.WATER_TRAP && (prevSurface != SurfaceType.WATER_TRAP || speedNow > 70f)) {
                t.splashCooldown = 0.26f
                eventListener?.onWaterSplash(t)
            }
        }

        // Forward & right unit vectors from heading
        val fx = cos(t.headingRad.toDouble()).toFloat()
        val fy = sin(t.headingRad.toDouble()).toFloat()
        val rx = -fy
        val ry = fx

        var vFwd = t.vx * fx + t.vy * fy
        var vLat = t.vx * rx + t.vy * ry

        val shocksMit = Tuning.SHOCKS_MITIGATION[t.upgrades.shocks]
        val baseTopSpeed = Tuning.TOP_SPEED_BY_LEVEL[t.upgrades.topSpeed] * paceMult
        val baseAccel = Tuning.ACCEL_BY_LEVEL[t.upgrades.accel] * paceMult
        val baseTurnRate = Tuning.TURN_RATE_BY_LEVEL[t.upgrades.tires]
        val baseLatRetention = Tuning.LATERAL_GRIP_RETENTION[t.upgrades.tires]

        // Effective terrain modifiers
        var surfaceSpeedMult = if (surface.isDrivable) surface.speedMult else 0.70f
        val surfaceGripMult = if (surface.isDrivable) surface.gripMult else 0.75f

        // Tires add +15% mud traction recovery scaled by Tires level
        if (surface == SurfaceType.MUD_BOG) {
            surfaceSpeedMult += 0.14f * (t.upgrades.tires / Tuning.MAX_UPGRADE_LEVEL.toFloat())
        }
        // Shocks mitigate mogul speed penalty cleanly
        if (surface == SurfaceType.MOGUL_BUMPS) {
            val penalty = Tuning.MOGUL_MAX_SPEED_PENALTY * (1f - shocksMit)
            surfaceSpeedMult = 1f - penalty
        }
        // Nitro cuts mud/water drag penalty by 50%
        if (t.isNitroActive && (surface == SurfaceType.MUD_BOG || surface == SurfaceType.WATER_TRAP)) {
            surfaceSpeedMult = surfaceSpeedMult + (1f - surfaceSpeedMult) * Tuning.NITRO_MUD_RELIEF
        }

        // 1. Steering rotation
        val speedRatio = (abs(vFwd) / max(1f, baseTopSpeed)).coerceIn(0f, 1.2f)
        val speedTurnFactor = Tuning.MIN_SPEED_TURN_FACTOR + (1f - Tuning.MIN_SPEED_TURN_FACTOR) * min(1f, speedRatio * 1.4f)
        var steerMult = if (t.isAirborne) Tuning.AIRBORNE_STEER_MULT else 1.0f
        if (t.brakeHeld && !t.isAirborne) steerMult *= Tuning.BRAKE_TURN_BONUS
        t.headingRad = BakedTrack.normalizeAngle(t.headingRad + t.steeringInput * baseTurnRate * speedTurnFactor * steerMult * dt)

        // Washboard mogul rattle
        if (!t.isAirborne && surface == SurfaceType.MOGUL_BUMPS && speedNow > 40f) {
            t.mogulPhase += dt * (18f + speedRatio * 14f)
            val rattleAmt = (1f - shocksMit)
            t.mogulRattle = sin(t.mogulPhase.toDouble()).toFloat() * rattleAmt
            t.headingRad = BakedTrack.normalizeAngle(
                t.headingRad + t.mogulRattle * Tuning.MOGUL_MAX_JITTER_RAD * dt,
            )
        } else {
            t.mogulRattle *= 0.8f
        }

        // Recompute forward/right basis after steering update
        val nfx = cos(t.headingRad.toDouble()).toFloat()
        val nfy = sin(t.headingRad.toDouble()).toFloat()
        val nrx = -nfy
        val nry = nfx

        // 2. Forward acceleration & auto-throttle (grounded only; airborne carries momentum)
        if (!t.isAirborne) {
            val nitroSpeedMult = if (t.isNitroActive) Tuning.NITRO_SPEED_MULT else 1.0f
            val nitroAccelMult = if (t.isNitroActive) Tuning.NITRO_ACCEL_MULT else 1.0f
            val stunMult = if (t.landingStunTimer > 0f) 0.84f else 1.0f

            val targetMaxSpeed = baseTopSpeed * surfaceSpeedMult * nitroSpeedMult * stunMult
            val effectiveAccel = baseAccel * nitroAccelMult

            if (t.brakeHeld && !t.isNitroActive) {
                val brakeTarget = targetMaxSpeed * Tuning.BRAKE_THROTTLE_MULT
                if (vFwd > brakeTarget) {
                    vFwd = max(brakeTarget, vFwd - Tuning.BRAKE_DECEL * dt)
                } else {
                    vFwd = min(brakeTarget, vFwd + effectiveAccel * 0.55f * dt)
                }
            } else {
                // Auto-accelerate toward targetMaxSpeed
                if (vFwd < targetMaxSpeed) {
                    // Extra low-end torque off corners & out of mud
                    val lowEndBoost = if (vFwd < targetMaxSpeed * 0.45f) 1.30f else 1.0f
                    vFwd = min(targetMaxSpeed, vFwd + effectiveAccel * lowEndBoost * dt)
                } else {
                    // Smoothly bleed down excess speed (e.g., entering mud or after Nitro ends)
                    val dragRate = if (surface == SurfaceType.MUD_BOG || surface == SurfaceType.WATER_TRAP) 0.14f else Tuning.FORWARD_COAST_DRAG
                    val bleed = dragRate.toDouble().pow(dt.toDouble()).toFloat()
                    vFwd = targetMaxSpeed + (vFwd - targetMaxSpeed) * bleed
                }
            }

            // 3. Lateral drift decay (Tires stat + terrain grip)
            val gripAdjustedRetention = (baseLatRetention / max(0.45f, surfaceGripMult)).coerceIn(0.01f, 0.55f)
            val latDecay = gripAdjustedRetention.toDouble().pow(dt.toDouble()).toFloat()
            vLat *= latDecay

            // Track skid mark intensity for renderer
            val absLat = abs(vLat)
            t.skidIntensity = if (absLat > Tuning.SKID_LATERAL_THRESHOLD && surface != SurfaceType.WATER_TRAP) {
                ((absLat - Tuning.SKID_LATERAL_THRESHOLD) / 85f).coerceIn(0f, 1f)
            } else {
                0f
            }
        } else {
            t.skidIntensity = 0f
        }

        // Reconstruct world velocity
        t.vx = nfx * vFwd + nrx * vLat
        t.vy = nfy * vFwd + nry * vLat

        // 4. Jump ramps & vertical altitude physics
        if (!t.isAirborne && surface == SurfaceType.JUMP_RAMP && t.rampCooldown <= 0f) {
            val rampIdx = track.sampleRampIndex(t.x, t.y)
            if (rampIdx in track.ramps.indices) {
                val ramp = track.ramps[rampIdx]
                val rdx = cos(ramp.launchAngleRad.toDouble()).toFloat()
                val rdy = sin(ramp.launchAngleRad.toDouble()).toFloat()
                val alignSpeed = t.vx * rdx + t.vy * rdy
                if (alignSpeed >= Tuning.RAMP_MIN_SPEED) {
                    val launchVz = (alignSpeed * Tuning.RAMP_SLOPE * ramp.power)
                        .coerceIn(Tuning.RAMP_MIN_VZ, Tuning.RAMP_MAX_VZ)
                    t.vz = launchVz
                    t.z = 1.2f
                    t.wasAirborne = true
                    t.rampCooldown = 0.45f
                    eventListener?.onJumpLaunch(t)
                }
            }
        }

        if (t.z > 0f || t.vz > 0f) {
            t.vz -= Tuning.GRAVITY * dt
            t.z += t.vz * dt
            if (t.z <= 0f) {
                val impactVz = abs(t.vz)
                t.z = 0f
                val effectiveImpact = impactVz * (1f - shocksMit)
                val hardLanding = effectiveImpact >= Tuning.LANDING_HARD_VZ * 0.65f
                if (t.wasAirborne) {
                    // Speed loss & secondary bounce scaled by Shocks stat
                    val lossFrac = (
                        Tuning.LANDING_MIN_SPEED_LOSS +
                            (Tuning.LANDING_MAX_SPEED_LOSS - Tuning.LANDING_MIN_SPEED_LOSS) * (1f - shocksMit)
                        ).coerceIn(Tuning.LANDING_MIN_SPEED_LOSS, Tuning.LANDING_MAX_SPEED_LOSS)
                    t.vx *= (1f - lossFrac)
                    t.vy *= (1f - lossFrac)

                    if (hardLanding) {
                        t.vz = impactVz * Tuning.LANDING_BOUNCE_RATIO * (1f - shocksMit)
                        t.landingStunTimer = 0.22f * (1f - shocksMit)
                    } else {
                        t.vz = 0f
                    }
                    t.wasAirborne = false
                    eventListener?.onLand(t, hardLanding)
                } else {
                    t.vz = 0f
                }
            }
        }

        // 5. Integrate position
        t.x += t.vx * dt
        t.y += t.vy * dt

        // 6. Wall & Tire Stack glancing collisions (never glue-trap)
        resolveWallAndTireCollision(t)

        // 7. Anti-stuck recovery nudge (refresh nearest local waypoint so human players aim forward along track)
        if (t.speed() < Tuning.STUCK_SPEED_THRESHOLD && !t.brakeHeld) {
            t.stuckTimer += dt
            if (t.stuckTimer >= Tuning.STUCK_DURATION_SEC) {
                val n = track.waypoints.size
                var nearestIdx = t.aiWaypointIdx.coerceIn(0, n - 1)
                var bestDistSq = Float.MAX_VALUE
                for (i in 0 until n) {
                    val wpi = track.waypoints[i]
                    val dx = wpi.x - t.x
                    val dy = wpi.y - t.y
                    val dSq = dx * dx + dy * dy
                    if (dSq < bestDistSq) {
                        bestDistSq = dSq
                        nearestIdx = i
                    }
                }
                t.aiWaypointIdx = nearestIdx
                val wp = track.waypoints[(nearestIdx + 2) % n]
                val toAngle = atan2((wp.y - t.y).toDouble(), (wp.x - t.x).toDouble()).toFloat()
                t.headingRad = toAngle
                t.vx = cos(toAngle.toDouble()).toFloat() * 75f
                t.vy = sin(toAngle.toDouble()).toFloat() * 75f
                t.stuckTimer = 0f
            }
        } else {
            t.stuckTimer = 0f
        }
    }

    private fun resolveWallAndTireCollision(t: TruckState) {
        // Explicit tire stacks first (crisp bouncy circular deflection)
        for (tire in track.tireStacks) {
            val dx = t.x - tire.x
            val dy = t.y - tire.y
            val minDist = Tuning.TRUCK_RADIUS + tire.radius
            val distSq = dx * dx + dy * dy
            if (distSq < minDist * minDist && distSq > 0.0001f) {
                val dist = sqrt(distSq)
                val nx = dx / dist
                val ny = dy / dist
                val pen = minDist - dist
                t.x += nx * (pen + 0.5f)
                t.y += ny * (pen + 0.5f)
                val vn = t.vx * nx + t.vy * ny
                if (vn < 0f) {
                    t.vx -= (1f + Tuning.TIRE_RESTITUTION) * vn * nx
                    t.vy -= (1f + Tuning.TIRE_RESTITUTION) * vn * ny
                    if (t.bumpCooldown <= 0f) {
                        t.bumpCooldown = 0.08f
                        eventListener?.onTireBounce(t.x, t.y, t.isPlayer)
                    }
                }
            }
        }

        // Track outer/inner berm boundary via signed distance field
        val wallDist = track.sampleWallDist(t.x, t.y)
        val requiredClearance = Tuning.TRUCK_RADIUS * 0.72f
        if (wallDist < requiredClearance) {
            val nx = track.sampleWallNormalX(t.x, t.y)
            val ny = track.sampleWallNormalY(t.x, t.y)
            val push = (requiredClearance - wallDist) + 0.5f
            t.x = (t.x + nx * push).coerceIn(Tuning.ARENA_MIN_X, Tuning.ARENA_MAX_X)
            t.y = (t.y + ny * push).coerceIn(Tuning.ARENA_MIN_Y, Tuning.ARENA_MAX_Y)

            val vn = t.vx * nx + t.vy * ny
            if (vn < 0f) {
                // Separate normal & tangent velocity: keep >= 78% tangential speed!
                val tx = -ny
                val ty = nx
                val vt = (t.vx * tx + t.vy * ty) * Tuning.WALL_TANGENT_RETENTION
                val newVn = -vn * Tuning.WALL_RESTITUTION
                t.vx = tx * vt + nx * newVn
                t.vy = ty * vt + ny * newVn

                // Gently nudge heading away from the wall so trucks glide instead of sticking
                val fx = cos(t.headingRad.toDouble()).toFloat()
                val fy = sin(t.headingRad.toDouble()).toFloat()
                val cross = fx * ny - fy * nx // sign determines which way to steer inward
                val nudge = if (cross >= 0f) Tuning.WALL_HEADING_NUDGE_RAD else -Tuning.WALL_HEADING_NUDGE_RAD
                t.headingRad = BakedTrack.normalizeAngle(t.headingRad + nudge)

                if (t.bumpCooldown <= 0f && abs(vn) > 35f) {
                    t.bumpCooldown = 0.10f
                    eventListener?.onTireBounce(t.x, t.y, t.isPlayer)
                }
            }
        }
    }

    private fun resolveTruckCollisions() {
        val minDist = Tuning.TRUCK_RADIUS * 2f
        val minDistSq = minDist * minDist
        for (i in 0 until trucks.size) {
            val a = trucks[i]
            for (j in i + 1 until trucks.size) {
                val b = trucks[j]
                // Airborne trucks vault cleanly over grounded trucks!
                if (abs(a.z - b.z) >= Tuning.AIRBORNE_VAULT_Z) continue

                val dx = b.x - a.x
                val dy = b.y - a.y
                val distSq = dx * dx + dy * dy
                if (distSq < minDistSq && distSq > 0.0001f) {
                    val dist = sqrt(distSq)
                    val nx = dx / dist
                    val ny = dy / dist
                    val overlap = (minDist - dist) * 0.52f
                    a.x -= nx * overlap
                    a.y -= ny * overlap
                    b.x += nx * overlap
                    b.y += ny * overlap

                    val rvx = b.vx - a.vx
                    val rvy = b.vy - a.vy
                    val relNormal = rvx * nx + rvy * ny
                    if (relNormal < 0f) {
                        val impulse = -(1f + Tuning.TRUCK_BUMP_RESTITUTION) * relNormal * 0.5f
                        a.vx -= impulse * nx
                        a.vy -= impulse * ny
                        b.vx += impulse * nx
                        b.vy += impulse * ny

                        val intensity = (abs(relNormal) / 140f).coerceIn(0.2f, 1f)
                        if (a.bumpCooldown <= 0f || b.bumpCooldown <= 0f) {
                            a.bumpCooldown = 0.08f
                            b.bumpCooldown = 0.08f
                            eventListener?.onTruckBump(
                                (a.x + b.x) * 0.5f,
                                (a.y + b.y) * 0.5f,
                                intensity,
                                a.isPlayer || b.isPlayer,
                            )
                        }
                    }
                }
            }
        }
    }

    private fun updateCheckpointsAndLap(t: TruckState, dt: Float) {
        if (t.finished) return
        t.currentLapTime += dt

        val checkpoints = track.checkpoints
        val cpCount = checkpoints.size
        val waypoints = track.waypoints
        val captureRadius = track.definition.halfWidth + 28f
        val captureSq = captureRadius * captureRadius

        // Check legal shortcut checkpoint bridges before normal sequential checkpoint capture
        val bridges = track.shortcutBridges
        for (bIdx in bridges.indices) {
            val bridge = bridges[bIdx]
            val curTarget = t.nextCheckpointIdx
            if (curTarget in bridge.firstBypassCp..bridge.lastBypassCp) {
                val sdx = t.x - bridge.triggerX
                val sdy = t.y - bridge.triggerY
                if (sdx * sdx + sdy * sdy <= bridge.triggerRadius * bridge.triggerRadius) {
                    val advance = bridge.exitCp - curTarget
                    if (advance > 0) {
                        t.checkpointsPassedInLap += advance
                        t.nextCheckpointIdx = bridge.exitCp
                    }
                    break
                }
            }
        }

        // Check current target checkpoint (and allow +1 lookahead only if shortcut/jump skimmed past)
        val targetCp = t.nextCheckpointIdx
        val targetWp = waypoints[checkpoints[targetCp]]
        val dx = t.x - targetWp.x
        val dy = t.y - targetWp.y

        var crossedTarget = (dx * dx + dy * dy) <= captureSq
        var skippedOne = false

        if (!crossedTarget && targetCp != 0) {
            val nextCp = (targetCp + 1) % cpCount
            if (nextCp != 0) {
                val nextWp = waypoints[checkpoints[nextCp]]
                val ndx = t.x - nextWp.x
                val ndy = t.y - nextWp.y
                if (ndx * ndx + ndy * ndy <= captureSq) {
                    crossedTarget = true
                    skippedOne = true
                }
            }
        }

        if (crossedTarget) {
            if (targetCp == 0) {
                // Only count a valid lap if at least 75% of checkpoints were hit in order
                if (t.checkpointsPassedInLap >= (cpCount * 3) / 4) {
                    if (t.currentLapTime < t.bestLapTime && t.currentLapTime > 3f) {
                        t.bestLapTime = t.currentLapTime
                    }
                    t.currentLapTime = 0f
                    t.checkpointsPassedInLap = 0
                    if (t.lap >= Tuning.LAPS_PER_HEAT) {
                        t.finished = true
                        t.finishTime = raceElapsedSec
                        finishCounter++
                        t.finishPosition = finishCounter
                    } else {
                        t.lap++
                        t.nextCheckpointIdx = 1
                        eventListener?.onLapComplete(t, t.lap, t.lap == Tuning.LAPS_PER_HEAT)
                    }
                }
            } else {
                val step = if (skippedOne) 2 else 1
                t.checkpointsPassedInLap += step
                t.nextCheckpointIdx = (targetCp + step) % cpCount
            }
        }

        // Smooth raceProgress for live 1st-4th rankings & bounded AI pacing
        val nextWp = waypoints[checkpoints[t.nextCheckpointIdx]]
        val prevCp = (t.nextCheckpointIdx - 1 + cpCount) % cpCount
        val prevWp = waypoints[checkpoints[prevCp]]
        val segLen = max(1f, sqrt((nextWp.x - prevWp.x) * (nextWp.x - prevWp.x) + (nextWp.y - prevWp.y) * (nextWp.y - prevWp.y)))
        val distToNext = sqrt((nextWp.x - t.x) * (nextWp.x - t.x) + (nextWp.y - t.y) * (nextWp.y - t.y))
        val localFrac = (1f - distToNext / segLen).coerceIn(0f, 0.99f)
        val completedCpCount = if (t.nextCheckpointIdx == 0) cpCount - 1 else (t.nextCheckpointIdx - 1)
        t.raceProgress = if (t.finished) {
            Tuning.LAPS_PER_HEAT.toFloat() + (5f - t.finishPosition)
        } else {
            (t.lap - 1).toFloat() + (completedCpCount + localFrac) / cpCount.toFloat()
        }
    }

    private fun updateLivePositions() {
        // Rank unfinished trucks by raceProgress descending, finished trucks keep finishPosition
        for (i in trucks.indices) {
            val a = trucks[i]
            if (a.finished) continue
            var rank = 1
            for (j in trucks.indices) {
                if (i == j) continue
                val b = trucks[j]
                if (b.finished || b.raceProgress > a.raceProgress) {
                    rank++
                }
            }
            a.finishPosition = rank
        }
    }

    private fun updatePickups(dt: Float) {
        val anchors = track.pickupAnchors
        if (anchors.isEmpty()) return
        val collectSq = Tuning.PICKUP_COLLECT_RADIUS * Tuning.PICKUP_COLLECT_RADIUS

        for (p in pickups) {
            if (p.active) {
                p.lifetimeRemaining -= dt
                if (p.lifetimeRemaining <= 0f) {
                    p.active = false
                    p.respawnTimer = Tuning.PICKUP_RESPAWN_DELAY_SEC
                    continue
                }
                // Check truck collection (grounded or low jump z < 16)
                for (t in trucks) {
                    if (t.z > 16f) continue
                    val dx = t.x - p.x
                    val dy = t.y - p.y
                    if (dx * dx + dy * dy <= collectSq) {
                        when (p.type) {
                            PickupType.CASH -> {
                                t.cashCollectedThisHeat += Tuning.PICKUP_CASH_VALUE
                            }
                            PickupType.NITRO -> {
                                t.nitroStock = (t.nitroStock + 1).coerceAtMost(Tuning.NITRO_MAX_STOCK)
                            }
                        }
                        eventListener?.onPickupCollected(t, p.type, p.x, p.y)
                        p.active = false
                        p.respawnTimer = Tuning.PICKUP_RESPAWN_DELAY_SEC
                        break
                    }
                }
            } else {
                p.respawnTimer -= dt
                if (p.respawnTimer <= 0f) {
                    // Pick an anchor not occupied by the other active pickup
                    val other = if (p === pickups[0]) pickups[1] else pickups[0]
                    var chosenIdx = nextRngInt(anchors.size)
                    for (attempt in 0 until anchors.size) {
                        val idx = (chosenIdx + attempt) % anchors.size
                        val candidate = anchors[idx]
                        val tooCloseToOther = other.active &&
                            abs(other.x - candidate.x) < 12f && abs(other.y - candidate.y) < 12f
                        if (!tooCloseToOther && idx != p.lastAnchorIdx) {
                            chosenIdx = idx
                            break
                        }
                    }
                    val pos = anchors[chosenIdx]
                    p.x = pos.x
                    p.y = pos.y
                    p.lastAnchorIdx = chosenIdx
                    p.active = true
                    p.lifetimeRemaining = Tuning.PICKUP_LIFETIME_SEC
                }
            }
        }
    }

    private fun finalizeHeat() {
        isHeatComplete = true
        updateLivePositions()

        // Sort standings 1..4 cleanly
        val sorted = trucks.sortedWith(
            compareBy<TruckState> { if (it.finished) 0 else 1 }
                .thenBy { if (it.finished) it.finishPosition else 99 }
                .thenByDescending { it.raceProgress },
        )

        val standings = ArrayList<TruckStanding>(4)
        var playerPos = 4
        var payout = Tuning.PODIUM_PAYOUTS[3]
        var playerPts = Tuning.CHAMPIONSHIP_POINTS[3]
        val heatPtsByArchetype = if (mode == GameMode.CHAMPIONSHIP) IntArray(4) else null

        for (rankIdx in sorted.indices) {
            val t = sorted[rankIdx]
            val pos = rankIdx + 1
            t.finishPosition = pos
            val pts = Tuning.CHAMPIONSHIP_POINTS[rankIdx]
            if (heatPtsByArchetype != null) {
                heatPtsByArchetype[t.archetype.ordinal] = pts
            }
            if (t.isPlayer) {
                playerPos = pos
                payout = Tuning.PODIUM_PAYOUTS[rankIdx]
                playerPts = pts
            }
            standings.add(
                TruckStanding(
                    archetype = t.archetype,
                    isPlayer = t.isPlayer,
                    position = pos,
                    finishTime = if (t.finished) t.finishTime else raceElapsedSec + (4f - t.raceProgress) * 4f,
                    pointsAwarded = pts,
                ),
            )
        }

        if (mode == GameMode.CHAMPIONSHIP) {
            pendingHeatPoints = heatPtsByArchetype
            pendingPayout = payout
            pendingPickupCash = playerTruck.cashCollectedThisHeat
            pendingNitroStock = playerTruck.nitroStock.coerceIn(0, Tuning.NITRO_MAX_STOCK)
            championshipResultCommitted = false
        }

        val bestLap = if (playerTruck.bestLapTime < Float.MAX_VALUE * 0.5f) playerTruck.bestLapTime else 0f
        lastSummary = HeatSummary(
            heatIndex = heatIndex,
            trackName = track.definition.name,
            reversed = track.reversed,
            standings = standings,
            playerPosition = playerPos,
            podiumPayout = payout,
            pickupCashBonus = playerTruck.cashCollectedThisHeat,
            pointsEarned = playerPts,
            playerBestLapSec = bestLap,
            isNewBestLap = false,
        )
        eventListener?.onHeatFinished(playerPos, payout, playerPts)
    }

    /**
     * Commits pending podium cash, pickup cash, nitro stock, and championship points exactly once.
     */
    fun commitChampionshipHeatResult(): Boolean {
        if (mode != GameMode.CHAMPIONSHIP || !isHeatComplete || championshipResultCommitted) return false
        val pts = pendingHeatPoints ?: return false
        for (i in championship.totalPoints.indices) {
            championship.totalPoints[i] += pts[i]
        }
        championship.cash += pendingPayout + pendingPickupCash
        championship.nitroStock = pendingNitroStock.coerceIn(0, Tuning.NITRO_MAX_STOCK)
        championshipResultCommitted = true
        return true
    }

    fun advanceChampionshipHeat(): Boolean {
        commitChampionshipHeatResult()
        if (championship.currentHeatIndex + 1 >= Tuning.TOTAL_CHAMPIONSHIP_HEATS) {
            championship.active = false
            return false // Championship complete!
        }
        championship.currentHeatIndex++
        val nextTrackIdx = championship.currentHeatIndex % Tuning.TRACK_COUNT
        if (nextTrackIdx > championship.highestTrackUnlocked) {
            championship.highestTrackUnlocked = nextTrackIdx
        }
        return true
    }

    fun buyShopItem(stat: UpgradeStat): Boolean {
        val result = SpeedShop.purchase(
            stat = stat,
            cash = championship.cash,
            upgrades = championship.upgrades,
            nitroStock = championship.nitroStock,
        )
        if (!result.purchased) return false
        championship.cash = result.newCash
        championship.nitroStock = result.newNitroStock
        return true
    }

    private fun nextRngInt(bound: Int): Int {
        rngState = rngState * 1664525 + 1013904223
        val unsigned = rngState ushr 1
        return unsigned % max(1, bound)
    }
}
