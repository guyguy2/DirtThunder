package com.happypuppy.dirtthunder.sim

/**
 * Centralized pure-Kotlin gameplay tuning constants for Dirt Thunder.
 * Zero Android or libGDX imports so JVM tests and balance audits run directly.
 */
object Tuning {
    // Fixed timestep & virtual landscape world
    const val FIXED_DT = 1f / 60f
    const val MAX_DT = 0.05f
    const val MAX_SUBSTEPS = 4
    const val WORLD_W = 960f
    const val WORLD_H = 540f

    // Baked surface/distance grid (4 virtual px per cell)
    const val GRID_W = 240
    const val GRID_H = 135
    const val GRID_CELL = 4f

    // Playable safe arena inside HUD & touch control margins
    const val ARENA_MIN_X = 76f
    const val ARENA_MAX_X = 884f
    const val ARENA_MIN_Y = 68f
    const val ARENA_MAX_Y = 468f

    // Upgrade levels (0..5)
    const val MAX_UPGRADE_LEVEL = 5
    val TOP_SPEED_BY_LEVEL = floatArrayOf(185f, 202f, 219f, 236f, 252f, 268f)
    val ACCEL_BY_LEVEL = floatArrayOf(160f, 190f, 222f, 255f, 290f, 325f)
    val LATERAL_GRIP_RETENTION = floatArrayOf(0.16f, 0.11f, 0.075f, 0.048f, 0.028f, 0.015f)
    val TURN_RATE_BY_LEVEL = floatArrayOf(2.85f, 3.00f, 3.15f, 3.30f, 3.45f, 3.60f)
    val SHOCKS_MITIGATION = floatArrayOf(0.00f, 0.22f, 0.44f, 0.64f, 0.80f, 0.92f)

    // Steering & brake-drift tuning
    const val MIN_SPEED_TURN_FACTOR = 0.68f
    const val BRAKE_THROTTLE_MULT = 0.28f
    const val BRAKE_DECEL = 180f
    const val BRAKE_TURN_BONUS = 1.24f
    const val AIRBORNE_STEER_MULT = 0.16f
    const val FORWARD_COAST_DRAG = 0.55f // velocity retention per second when off-throttle

    // Nitro boost
    const val NITRO_DURATION = 1.35f
    const val NITRO_SPEED_MULT = 1.48f
    const val NITRO_ACCEL_MULT = 2.40f
    const val NITRO_MUD_RELIEF = 0.50f
    const val NITRO_COOLDOWN = 0.25f
    const val NITRO_START_STOCK = 3
    const val NITRO_MAX_STOCK = 15

    // Jumps, gravity & shocks
    const val GRAVITY = 420f
    const val RAMP_MIN_SPEED = 95f
    const val RAMP_SLOPE = 0.78f
    const val RAMP_MIN_VZ = 110f
    const val RAMP_MAX_VZ = 215f
    const val AIRBORNE_Z_THRESHOLD = 0.5f
    const val AIRBORNE_VAULT_Z = 18f
    const val LANDING_HARD_VZ = 125f
    const val LANDING_MAX_SPEED_LOSS = 0.24f
    const val LANDING_MIN_SPEED_LOSS = 0.025f
    const val LANDING_BOUNCE_RATIO = 0.28f
    const val MOGUL_MAX_JITTER_RAD = 1.65f
    const val MOGUL_MAX_SPEED_PENALTY = 0.18f

    // Collisions & anti-stuck
    const val TRUCK_RADIUS = 13.5f
    const val WALL_RESTITUTION = 0.38f
    const val WALL_TANGENT_RETENTION = 0.78f
    const val WALL_HEADING_NUDGE_RAD = 0.16f
    const val TIRE_RESTITUTION = 0.55f
    const val TRUCK_BUMP_RESTITUTION = 0.45f
    const val SKID_LATERAL_THRESHOLD = 34f
    const val STUCK_SPEED_THRESHOLD = 16f
    const val STUCK_DURATION_SEC = 1.35f

    // Race rules & progression
    const val LAPS_PER_HEAT = 4
    const val TRACK_COUNT = 8
    const val TOTAL_CHAMPIONSHIP_HEATS = 16
    const val QUICK_RACE_INITIAL_UNLOCKED = 4
    const val COUNTDOWN_TOTAL_SEC = 2.7f

    // On-track pickups
    const val PICKUP_FIRST_SPAWN_SEC = 4.0f
    const val PICKUP_RESPAWN_DELAY_SEC = 7.0f
    const val PICKUP_LIFETIME_SEC = 12.0f
    const val PICKUP_BLINK_WARNING_SEC = 2.5f
    const val PICKUP_COLLECT_RADIUS = 22f

    // Economy (Cash & Speed Shop)
    const val STARTING_CASH = 20_000
    val PODIUM_PAYOUTS = intArrayOf(60_000, 35_000, 20_000, 10_000)
    val CHAMPIONSHIP_POINTS = intArrayOf(10, 6, 4, 2)
    const val PICKUP_CASH_VALUE = 15_000
    const val NITRO_SHOP_COST = 8_000
    val UPGRADE_COSTS = intArrayOf(15_000, 30_000, 50_000, 75_000, 110_000)

    // AI bounded pacing & progressive difficulty curve (Heats 1..16)
    const val AI_EARLY_PACE_MULT = 0.78f
    const val AI_LATE_PACE_MULT = 1.02f
    const val AI_MIN_PACE_MULT = 0.68f
    const val AI_MAX_PACE_MULT = 1.07f
    const val AI_COBALT_PACE_OFFSET = -0.025f
    const val AI_AMBER_PACE_OFFSET = -0.04f
    const val AI_PLAYER_AUTO_PACE_OFFSET = -0.02f
    const val AI_RUBBERBAND_MAX_BOOST = 0.07f
    const val AI_RUBBERBAND_MAX_SLOW = 0.07f
    const val AI_UPGRADE_CURVE_EXP = 1.25f
    const val AI_UPGRADE_MAX_BASE = 4.3f
    const val AI_NITRO_STOCK_PER_HEAT = 3
    const val AI_MAX_HEAT_TIME_SOAK = 110f
}
