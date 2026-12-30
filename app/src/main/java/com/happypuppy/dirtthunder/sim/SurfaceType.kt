package com.happypuppy.dirtthunder.sim

enum class SurfaceType(
    val id: Byte,
    val speedMult: Float,
    val gripMult: Float,
    val isDrivable: Boolean,
) {
    WALL(0, 0f, 0f, false),
    PACKED_CLAY(1, 1.00f, 1.00f, true),
    LOOSE_DIRT(2, 0.86f, 0.78f, true),
    MUD_BOG(3, 0.48f, 0.55f, true),
    WATER_TRAP(4, 0.60f, 0.65f, true),
    MOGUL_BUMPS(5, 0.82f, 0.80f, true),
    JUMP_RAMP(6, 1.00f, 0.95f, true),
    TIRE_BARRIER(7, 0f, 0f, false);

    companion object {
        private val BY_ID = entries.toTypedArray()
        fun fromId(id: Byte): SurfaceType {
            val idx = id.toInt()
            return if (idx in BY_ID.indices) BY_ID[idx] else WALL
        }
    }
}
