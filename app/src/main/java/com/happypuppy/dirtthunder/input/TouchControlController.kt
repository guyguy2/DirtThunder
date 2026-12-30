package com.happypuppy.dirtthunder.input

import com.badlogic.gdx.Gdx
import com.badlogic.gdx.Input
import com.happypuppy.dirtthunder.sim.SteeringMode
import com.happypuppy.dirtthunder.ui.HitRect
import kotlin.math.abs

/**
 * Multi-touch pointerId-isolated touch control manager in virtual world coordinates (960x540).
 *
 * Supports:
 * - Default mode: Auto-accelerate + split bottom-left Left and bottom-right Right steering buttons
 *   with compact symmetric stacks (BRAKE/DRIFT above Left, NITRO above Right)
 * - Settings toggle mode: Virtual Steering Wheel with 12% deadzone and smooth [-1, 1] clamping
 * - Optional keyboard mirror for desktop/emulator quick testing
 */
class TouchControlController {
    var leftButtonRect: HitRect = HitRect(SIDE_MARGIN, BOTTOM_MARGIN, STEER_SIZE, STEER_SIZE)
    var rightButtonRect: HitRect = HitRect(960f - SIDE_MARGIN - STEER_SIZE, BOTTOM_MARGIN, STEER_SIZE, STEER_SIZE)
    var wheelRect: HitRect = HitRect(SIDE_MARGIN + 4f, BOTTOM_MARGIN - 2f, WHEEL_SIZE, WHEEL_SIZE)
    var brakeButtonRect: HitRect = HitRect(SIDE_MARGIN + (STEER_SIZE - BRAKE_SIZE) * 0.5f, BOTTOM_MARGIN + STEER_SIZE + CONTROL_GAP, BRAKE_SIZE, BRAKE_SIZE)
    var nitroButtonRect: HitRect = HitRect(960f - SIDE_MARGIN - STEER_SIZE + (STEER_SIZE - NITRO_STACK_SIZE) * 0.5f, BOTTOM_MARGIN + STEER_SIZE + CONTROL_GAP, NITRO_STACK_SIZE, NITRO_STACK_SIZE)

    // Multi-touch pointer tracking (max 8 pointers, zero alloc)
    private var leftPointerId: Int = -1
    private var rightPointerId: Int = -1
    private var lastSteerWasRight: Boolean = false
    private var wheelPointerId: Int = -1
    private var wheelAnchorX: Float = 0f
    private var brakePointerId: Int = -1
    private var nitroPointerId: Int = -1

    var steeringOutput: Float = 0f
        private set
    var brakeHeld: Boolean = false
        private set
    var nitroPressedThisFrame: Boolean = false
        private set
    var isLeftPressed: Boolean = false
        private set
    var isRightPressed: Boolean = false
        private set
    var isNitroHeld: Boolean = false
        private set
    var wheelAngleDeg: Float = 0f
        private set

    fun updateLayout(
        leftInset: Float,
        rightInset: Float,
        bottomInset: Float,
        worldLeft: Float,
        worldRight: Float,
        worldBottom: Float,
        mode: SteeringMode = SteeringMode.BUTTONS,
    ) {
        val safeLeft = worldLeft + leftInset + SIDE_MARGIN
        val safeRight = worldRight - rightInset - SIDE_MARGIN
        val safeBottom = worldBottom + bottomInset + BOTTOM_MARGIN

        leftButtonRect = HitRect(safeLeft, safeBottom, STEER_SIZE, STEER_SIZE)
        rightButtonRect = HitRect(safeRight - STEER_SIZE, safeBottom, STEER_SIZE, STEER_SIZE)
        wheelRect = HitRect(safeLeft + 4f, safeBottom - 2f, WHEEL_SIZE, WHEEL_SIZE)

        if (mode == SteeringMode.WHEEL) {
            val nitroX = safeRight - NITRO_SIZE
            nitroButtonRect = HitRect(nitroX, safeBottom, NITRO_SIZE, NITRO_SIZE)
            brakeButtonRect = HitRect(nitroX - CONTROL_GAP - BRAKE_SIZE, safeBottom + 8f, BRAKE_SIZE, BRAKE_SIZE)
        } else {
            // Compact symmetric vertical stack: Drift/Brake above Left, Nitro above Right
            val stackY = safeBottom + STEER_SIZE + CONTROL_GAP
            brakeButtonRect = HitRect(leftButtonRect.centerX - BRAKE_SIZE * 0.5f, stackY, BRAKE_SIZE, BRAKE_SIZE)
            nitroButtonRect = HitRect(rightButtonRect.centerX - NITRO_STACK_SIZE * 0.5f, stackY, NITRO_STACK_SIZE, NITRO_STACK_SIZE)
        }
    }

    fun reset() {
        leftPointerId = -1
        rightPointerId = -1
        wheelPointerId = -1
        brakePointerId = -1
        nitroPointerId = -1
        steeringOutput = 0f
        brakeHeld = false
        nitroPressedThisFrame = false
        isLeftPressed = false
        isRightPressed = false
        isNitroHeld = false
        wheelAngleDeg = 0f
    }

    fun consumeNitroTrigger(): Boolean {
        val triggered = nitroPressedThisFrame
        nitroPressedThisFrame = false
        return triggered
    }

    fun onTouchDown(wx: Float, wy: Float, pointer: Int, mode: SteeringMode): Boolean {
        // Right-side Nitro & Brake (isolated by pointerId)
        if (nitroButtonRect.contains(wx, wy)) {
            nitroPointerId = pointer
            isNitroHeld = true
            nitroPressedThisFrame = true
            return true
        }
        if (brakeButtonRect.contains(wx, wy)) {
            brakePointerId = pointer
            brakeHeld = true
            return true
        }

        if (mode == SteeringMode.WHEEL) {
            if (wheelRect.contains(wx, wy)) {
                wheelPointerId = pointer
                wheelAnchorX = wheelRect.x + wheelRect.w * 0.5f
                updateWheelFromX(wx)
                return true
            }
        } else {
            if (leftButtonRect.contains(wx, wy)) {
                leftPointerId = pointer
                lastSteerWasRight = false
                recomputeButtonSteering()
                return true
            }
            if (rightButtonRect.contains(wx, wy)) {
                rightPointerId = pointer
                lastSteerWasRight = true
                recomputeButtonSteering()
                return true
            }
        }
        return false
    }

    fun onTouchDragged(wx: Float, wy: Float, pointer: Int, mode: SteeringMode) {
        if (mode == SteeringMode.WHEEL) {
            if (pointer == wheelPointerId) {
                updateWheelFromX(wx)
            }
        }
        // In BUTTONS mode, Left and Right live on opposite screen edges, so keep each pressed
        // button strictly latched to its pointerId until touchUp instead of cross-pad sliding
        // or misfiring adjacent Brake/Nitro buttons.
    }

    fun onTouchUp(pointer: Int, mode: SteeringMode) {
        if (pointer == nitroPointerId) {
            nitroPointerId = -1
            isNitroHeld = false
        }
        if (pointer == brakePointerId) {
            brakePointerId = -1
            brakeHeld = false
        }
        if (pointer == wheelPointerId) {
            wheelPointerId = -1
            steeringOutput = 0f
            wheelAngleDeg = 0f
        }
        if (pointer == leftPointerId) {
            leftPointerId = -1
            recomputeButtonSteering()
        }
        if (pointer == rightPointerId) {
            rightPointerId = -1
            recomputeButtonSteering()
        }
    }

    fun pollKeyboard(mode: SteeringMode) {
        val keyLeft = Gdx.input.isKeyPressed(Input.Keys.LEFT) || Gdx.input.isKeyPressed(Input.Keys.A)
        val keyRight = Gdx.input.isKeyPressed(Input.Keys.RIGHT) || Gdx.input.isKeyPressed(Input.Keys.D)
        val keyBrake = Gdx.input.isKeyPressed(Input.Keys.DOWN) || Gdx.input.isKeyPressed(Input.Keys.S) || Gdx.input.isKeyPressed(Input.Keys.SHIFT_LEFT)
        val keyNitroJust = Gdx.input.isKeyJustPressed(Input.Keys.SPACE) || Gdx.input.isKeyJustPressed(Input.Keys.UP) || Gdx.input.isKeyJustPressed(Input.Keys.W)

        if (keyNitroJust) nitroPressedThisFrame = true
        if (brakePointerId == -1) brakeHeld = keyBrake

        if (leftPointerId == -1 && rightPointerId == -1 && wheelPointerId == -1) {
            val kSteer = (if (keyLeft) 1f else 0f) + (if (keyRight) -1f else 0f)
            steeringOutput = kSteer
            isLeftPressed = keyLeft
            isRightPressed = keyRight
            if (mode == SteeringMode.WHEEL) {
                wheelAngleDeg = -kSteer * 70f
            }
        }
    }

    private fun recomputeButtonSteering() {
        isLeftPressed = leftPointerId != -1
        isRightPressed = rightPointerId != -1
        // In Y-up world coords, positive heading rotation is counter-clockwise (LEFT turn)
        steeringOutput = when {
            isLeftPressed && isRightPressed -> if (lastSteerWasRight) -1f else 1f
            isLeftPressed -> 1f
            isRightPressed -> -1f
            else -> 0f
        }
    }

    private fun updateWheelFromX(wx: Float) {
        val maxRadius = wheelRect.w * 0.48f
        val norm = ((wx - wheelAnchorX) / maxRadius).coerceIn(-1f, 1f)
        val deadzone = 0.12f
        val adjusted = if (abs(norm) < deadzone) {
            0f
        } else {
            val sign = if (norm >= 0f) 1f else -1f
            sign * ((abs(norm) - deadzone) / (1f - deadzone))
        }
        // Dragging left (negative X) turns counter-clockwise (+1f steeringOutput)
        steeringOutput = (-adjusted).coerceIn(-1f, 1f)
        wheelAngleDeg = adjusted * 85f
    }

    companion object {
        const val SIDE_MARGIN = 18f
        const val BOTTOM_MARGIN = 14f
        const val CONTROL_GAP = 12f
        const val STEER_SIZE = 88f
        const val NITRO_SIZE = 88f
        const val NITRO_STACK_SIZE = 72f
        const val BRAKE_SIZE = 72f
        const val WHEEL_SIZE = 124f
    }
}
