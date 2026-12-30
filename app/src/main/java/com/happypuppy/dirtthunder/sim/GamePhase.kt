package com.happypuppy.dirtthunder.sim

enum class GamePhase {
    INTRO,
    TITLE,
    QUICK_RACE_SELECT,
    COUNTDOWN,
    RACING,
    PAUSED,
    HEAT_RESULT,
    SPEED_SHOP,
    CHAMPIONSHIP_WIN,
    SETTINGS,
    ABOUT,
}

enum class GameMode {
    CHAMPIONSHIP,
    QUICK_RACE,
    ATTRACT,
}

enum class SteeringMode {
    BUTTONS,
    WHEEL,
}

enum class TruckArchetype(val displayName: String) {
    PLAYER_RED("RED RUNNER"),
    STEEL_ACE("STEEL ACE"),
    COBALT_BRAWLER("COBALT BRAWLER"),
    AMBER_DRIFTER("AMBER DRIFTER"),
}

enum class UpgradeStat(val displayName: String, val shortLabel: String) {
    TOP_SPEED("TOP SPEED", "SPEED"),
    ACCEL("ACCEL", "ACCEL"),
    TIRES("TIRES", "TIRES"),
    SHOCKS("SHOCKS", "SHOCKS"),
    NITRO("NITRO", "NITRO"),
}
