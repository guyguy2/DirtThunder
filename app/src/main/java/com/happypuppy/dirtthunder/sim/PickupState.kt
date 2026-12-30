package com.happypuppy.dirtthunder.sim

enum class PickupType {
    CASH,
    NITRO,
}

class PickupState(
    val type: PickupType,
) {
    var x: Float = 0f
    var y: Float = 0f
    var active: Boolean = false
    var lifetimeRemaining: Float = 0f
    var respawnTimer: Float = Tuning.PICKUP_FIRST_SPAWN_SEC
    var lastAnchorIdx: Int = -1

    val isBlinkingWarning: Boolean
        get() = active && lifetimeRemaining <= Tuning.PICKUP_BLINK_WARNING_SEC

    fun reset(initialDelay: Float) {
        active = false
        lifetimeRemaining = 0f
        respawnTimer = initialDelay
        lastAnchorIdx = -1
    }
}
