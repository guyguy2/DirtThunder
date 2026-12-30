package com.happypuppy.dirtthunder.sim

data class TruckUpgrades(
    var topSpeed: Int = 0,
    var accel: Int = 0,
    var tires: Int = 0,
    var shocks: Int = 0,
) {
    fun levelOf(stat: UpgradeStat): Int = when (stat) {
        UpgradeStat.TOP_SPEED -> topSpeed
        UpgradeStat.ACCEL -> accel
        UpgradeStat.TIRES -> tires
        UpgradeStat.SHOCKS -> shocks
        UpgradeStat.NITRO -> 0
    }

    fun copyOf(): TruckUpgrades = TruckUpgrades(topSpeed, accel, tires, shocks)

    fun reset() {
        topSpeed = 0
        accel = 0
        tires = 0
        shocks = 0
    }
}

class TruckState(
    val id: Int,
    val archetype: TruckArchetype,
    val isPlayer: Boolean,
) {
    var x: Float = 0f
    var y: Float = 0f
    var z: Float = 0f
    var vx: Float = 0f
    var vy: Float = 0f
    var vz: Float = 0f
    var headingRad: Float = 0f

    var steeringInput: Float = 0f
    var brakeHeld: Boolean = false
    var nitroRequested: Boolean = false

    var nitroStock: Int = Tuning.NITRO_START_STOCK
    var nitroTimer: Float = 0f
    var nitroCooldown: Float = 0f

    var landingStunTimer: Float = 0f
    var rampCooldown: Float = 0f
    var mogulPhase: Float = 0f
    var mogulRattle: Float = 0f
    var bumpCooldown: Float = 0f
    var splashCooldown: Float = 0f

    var currentSurface: SurfaceType = SurfaceType.PACKED_CLAY
    var skidIntensity: Float = 0f
    var wasAirborne: Boolean = false

    // Sequential lap & checkpoint tracking (immune to figure-8 crossings)
    var lap: Int = 1
    var nextCheckpointIdx: Int = 1
    var checkpointsPassedInLap: Int = 0
    var aiWaypointIdx: Int = 0
    var raceProgress: Float = 0f
    var currentLapTime: Float = 0f
    var bestLapTime: Float = Float.MAX_VALUE
    var finished: Boolean = false
    var finishTime: Float = 0f
    var finishPosition: Int = 0 // 1..4 once finished, or live rank 1..4

    var stuckTimer: Float = 0f
    var cashCollectedThisHeat: Int = 0

    val upgrades: TruckUpgrades = TruckUpgrades()

    val isAirborne: Boolean
        get() = z > Tuning.AIRBORNE_Z_THRESHOLD

    val isNitroActive: Boolean
        get() = nitroTimer > 0f

    fun speed(): Float = kotlin.math.sqrt(vx * vx + vy * vy)

    fun resetForHeat(
        startX: Float,
        startY: Float,
        startHeading: Float,
        initialNitro: Int,
        initialUpgrades: TruckUpgrades,
        startWaypointIdx: Int,
    ) {
        x = startX
        y = startY
        z = 0f
        vx = 0f
        vy = 0f
        vz = 0f
        headingRad = startHeading
        steeringInput = 0f
        brakeHeld = false
        nitroRequested = false
        nitroStock = initialNitro.coerceIn(0, Tuning.NITRO_MAX_STOCK)
        nitroTimer = 0f
        nitroCooldown = 0f
        landingStunTimer = 0f
        rampCooldown = 0f
        mogulPhase = 0f
        mogulRattle = 0f
        bumpCooldown = 0f
        splashCooldown = 0f
        currentSurface = SurfaceType.PACKED_CLAY
        skidIntensity = 0f
        wasAirborne = false
        lap = 1
        nextCheckpointIdx = 1
        checkpointsPassedInLap = 0
        aiWaypointIdx = startWaypointIdx
        raceProgress = 0f
        currentLapTime = 0f
        bestLapTime = Float.MAX_VALUE
        finished = false
        finishTime = 0f
        finishPosition = id + 1
        stuckTimer = 0f
        cashCollectedThisHeat = 0
        upgrades.topSpeed = initialUpgrades.topSpeed.coerceIn(0, Tuning.MAX_UPGRADE_LEVEL)
        upgrades.accel = initialUpgrades.accel.coerceIn(0, Tuning.MAX_UPGRADE_LEVEL)
        upgrades.tires = initialUpgrades.tires.coerceIn(0, Tuning.MAX_UPGRADE_LEVEL)
        upgrades.shocks = initialUpgrades.shocks.coerceIn(0, Tuning.MAX_UPGRADE_LEVEL)
    }
}
