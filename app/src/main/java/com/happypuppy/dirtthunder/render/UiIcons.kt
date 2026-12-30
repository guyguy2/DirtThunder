package com.happypuppy.dirtthunder.render

import com.badlogic.gdx.graphics.Color
import com.badlogic.gdx.graphics.glutils.ShapeRenderer
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Zero-allocation Tier 1 vector icon glyphs drawn via ShapeRenderer (Filled mode).
 * Precomputes trig tables at init so render() performs zero heap allocations.
 */
object UiIcons {
    private const val GEAR_TEETH = 8
    private val gearCos = FloatArray(GEAR_TEETH) { i -> cos(i * 2.0 * PI / GEAR_TEETH).toFloat() }
    private val gearSin = FloatArray(GEAR_TEETH) { i -> sin(i * 2.0 * PI / GEAR_TEETH).toFloat() }
    private val WHEEL_SPOKE_ANGLES = floatArrayOf(0f, PI.toFloat(), -PI.toFloat() * 0.5f)

    fun drawPause(shapes: ShapeRenderer, cx: Float, cy: Float, size: Float, color: Color) {
        shapes.color = color
        val barW = size * 0.24f
        val barH = size * 0.68f
        val gap = size * 0.14f
        shapes.rect(cx - gap - barW, cy - barH * 0.5f, barW, barH)
        shapes.rect(cx + gap, cy - barH * 0.5f, barW, barH)
    }

    fun drawCloseX(shapes: ShapeRenderer, cx: Float, cy: Float, size: Float, color: Color) {
        shapes.color = color
        val r = size * 0.34f
        val thick = size * 0.13f
        shapes.rectLine(cx - r, cy - r, cx + r, cy + r, thick)
        shapes.rectLine(cx - r, cy + r, cx + r, cy - r, thick)
    }

    fun drawSound(shapes: ShapeRenderer, cx: Float, cy: Float, size: Float, muted: Boolean, color: Color) {
        shapes.color = color
        val s = size * 0.5f
        // Speaker body + cone
        shapes.rect(cx - s * 0.65f, cy - s * 0.26f, s * 0.34f, s * 0.52f)
        shapes.triangle(
            cx - s * 0.36f, cy - s * 0.26f,
            cx - s * 0.36f, cy + s * 0.26f,
            cx + s * 0.14f, cy + s * 0.62f,
        )
        shapes.triangle(
            cx - s * 0.36f, cy - s * 0.26f,
            cx + s * 0.14f, cy + s * 0.62f,
            cx + s * 0.14f, cy - s * 0.62f,
        )
        if (muted) {
            shapes.color = GameUiPalette.ACCENT_DANGER
            shapes.rectLine(cx + s * 0.22f, cy - s * 0.35f, cx + s * 0.72f, cy + s * 0.35f, size * 0.10f)
            shapes.rectLine(cx + s * 0.22f, cy + s * 0.35f, cx + s * 0.72f, cy - s * 0.35f, size * 0.10f)
        } else {
            shapes.rectLine(cx + s * 0.32f, cy - s * 0.24f, cx + s * 0.44f, cy, size * 0.08f)
            shapes.rectLine(cx + s * 0.44f, cy, cx + s * 0.32f, cy + s * 0.24f, size * 0.08f)
            shapes.rectLine(cx + s * 0.54f, cy - s * 0.42f, cx + s * 0.72f, cy, size * 0.08f)
            shapes.rectLine(cx + s * 0.72f, cy, cx + s * 0.54f, cy + s * 0.42f, size * 0.08f)
        }
    }

    fun drawGear(shapes: ShapeRenderer, cx: Float, cy: Float, size: Float, color: Color, holeColor: Color) {
        val outerR = size * 0.42f
        val bodyR = size * 0.31f
        val holeR = size * 0.14f
        shapes.color = color
        for (i in 0 until GEAR_TEETH) {
            val tx = cx + gearCos[i] * outerR
            val ty = cy + gearSin[i] * outerR
            shapes.rectLine(cx, cy, tx, ty, size * 0.14f)
        }
        shapes.circle(cx, cy, bodyR, 16)
        shapes.color = holeColor
        shapes.circle(cx, cy, holeR, 14)
    }

    fun drawTrophy(shapes: ShapeRenderer, cx: Float, cy: Float, size: Float, color: Color) {
        shapes.color = color
        val s = size * 0.5f
        // Cup bowl
        shapes.rect(cx - s * 0.48f, cy + s * 0.05f, s * 0.96f, s * 0.56f)
        shapes.circle(cx, cy + s * 0.06f, s * 0.44f, 16)
        // Side handles
        shapes.rectLine(cx - s * 0.48f, cy + s * 0.48f, cx - s * 0.72f, cy + s * 0.22f, size * 0.08f)
        shapes.rectLine(cx - s * 0.72f, cy + s * 0.22f, cx - s * 0.42f, cy + s * 0.06f, size * 0.08f)
        shapes.rectLine(cx + s * 0.48f, cy + s * 0.48f, cx + s * 0.72f, cy + s * 0.22f, size * 0.08f)
        shapes.rectLine(cx + s * 0.72f, cy + s * 0.22f, cx + s * 0.42f, cy + s * 0.06f, size * 0.08f)
        // Stem & pedestal
        shapes.rect(cx - s * 0.13f, cy - s * 0.48f, s * 0.26f, s * 0.44f)
        shapes.rect(cx - s * 0.48f, cy - s * 0.64f, s * 0.96f, s * 0.20f)
    }

    fun drawInfo(shapes: ShapeRenderer, cx: Float, cy: Float, size: Float, color: Color, innerColor: Color) {
        val r = size * 0.42f
        shapes.color = color
        shapes.circle(cx, cy, r, 20)
        shapes.color = innerColor
        shapes.circle(cx, cy, r * 0.78f, 18)
        shapes.color = color
        // Dot + stem of "i"
        shapes.circle(cx, cy + r * 0.34f, r * 0.14f, 12)
        shapes.rect(cx - r * 0.12f, cy - r * 0.44f, r * 0.24f, r * 0.56f)
    }

    fun drawHome(shapes: ShapeRenderer, cx: Float, cy: Float, size: Float, color: Color, doorColor: Color) {
        val s = size * 0.5f
        shapes.color = color
        // Roof triangle
        shapes.triangle(
            cx - s * 0.76f, cy + s * 0.05f,
            cx + s * 0.76f, cy + s * 0.05f,
            cx, cy + s * 0.72f,
        )
        // House walls
        shapes.rect(cx - s * 0.52f, cy - s * 0.64f, s * 1.04f, s * 0.72f)
        // Door cutout
        shapes.color = doorColor
        shapes.rect(cx - s * 0.18f, cy - s * 0.64f, s * 0.36f, s * 0.44f)
    }

    fun drawArrow(shapes: ShapeRenderer, cx: Float, cy: Float, size: Float, pointingRight: Boolean, color: Color) {
        shapes.color = color
        val s = size * 0.42f
        if (pointingRight) {
            shapes.triangle(
                cx - s * 0.65f, cy - s * 0.75f,
                cx - s * 0.65f, cy + s * 0.75f,
                cx + s * 0.80f, cy,
            )
        } else {
            shapes.triangle(
                cx + s * 0.65f, cy - s * 0.75f,
                cx + s * 0.65f, cy + s * 0.75f,
                cx - s * 0.80f, cy,
            )
        }
    }

    fun drawSteeringWheel(shapes: ShapeRenderer, cx: Float, cy: Float, radius: Float, angleDeg: Float, color: Color, fillColor: Color) {
        shapes.color = color
        shapes.circle(cx, cy, radius, 28)
        shapes.color = fillColor
        shapes.circle(cx, cy, radius * 0.74f, 24)

        val rad = (-angleDeg * PI / 180.0).toFloat()
        shapes.color = color
        for (i in WHEEL_SPOKE_ANGLES.indices) {
            val th = rad + WHEEL_SPOKE_ANGLES[i]
            val ex = cx + cos(th.toDouble()).toFloat() * radius * 0.78f
            val ey = cy + sin(th.toDouble()).toFloat() * radius * 0.78f
            shapes.rectLine(cx, cy, ex, ey, radius * 0.18f)
        }
        // Top center marker dot on rim
        val topTh = rad + (PI * 0.5).toFloat()
        shapes.color = GameUiPalette.ACCENT_CLAY
        shapes.circle(
            cx + cos(topTh.toDouble()).toFloat() * radius * 0.87f,
            cy + sin(topTh.toDouble()).toFloat() * radius * 0.87f,
            radius * 0.12f,
            12,
        )
        shapes.color = GameUiPalette.SURFACE_ELEVATED
        shapes.circle(cx, cy, radius * 0.24f, 16)
    }

    fun drawBrakeIcon(shapes: ShapeRenderer, cx: Float, cy: Float, size: Float, color: Color) {
        // Stylized tire-brake caliper + octagon stop bar
        val s = size * 0.42f
        shapes.color = color
        shapes.circle(cx, cy, s * 0.78f, 16)
        shapes.color = GameUiPalette.SURFACE_HUD
        shapes.circle(cx, cy, s * 0.52f, 14)
        shapes.color = color
        shapes.rect(cx - s * 0.32f, cy - s * 0.32f, s * 0.64f, s * 0.64f)
    }
}
