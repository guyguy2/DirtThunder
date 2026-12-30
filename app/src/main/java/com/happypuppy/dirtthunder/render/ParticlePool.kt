package com.happypuppy.dirtthunder.render

import com.badlogic.gdx.graphics.Color
import com.badlogic.gdx.graphics.g2d.BitmapFont
import com.badlogic.gdx.graphics.g2d.GlyphLayout
import com.badlogic.gdx.graphics.g2d.SpriteBatch
import com.badlogic.gdx.graphics.glutils.ShapeRenderer
import kotlin.math.cos
import kotlin.math.sin

enum class ParticleKind {
    DUST,
    MUD,
    WATER,
    NITRO_FLAME,
    SPARK,
}

/**
 * Zero-allocation pools for tire skid ruts (256 ring buffer), terrain/nitro/spark particles (220),
 * and floating score/event popups (16).
 */
class ParticlePool {
    private class SkidMark {
        var active = false
        var x = 0f
        var y = 0f
        var angleRad = 0f
        var alpha = 0f
    }

    private class Particle {
        var active = false
        var kind = ParticleKind.DUST
        var x = 0f
        var y = 0f
        var z = 2f
        var vx = 0f
        var vy = 0f
        var vz = 0f
        var life = 0f
        var maxLife = 0.4f
        var size = 4f
    }

    private class FloatingPopup {
        var active = false
        var text = ""
        var x = 0f
        var y = 0f
        var life = 0f
        var maxLife = 1.1f
        val color = Color(Color.WHITE)
    }

    private val skids = Array(MAX_SKIDS) { SkidMark() }
    private var skidHead = 0

    private val particles = Array(MAX_PARTICLES) { Particle() }
    private var particleCursor = 0

    private val popups = Array(MAX_POPUPS) { FloatingPopup() }
    private var rng = 1234567

    private val scratchColor = Color()
    private val scratchLayout = GlyphLayout()

    fun clear() {
        for (s in skids) s.active = false
        skidHead = 0
        for (p in particles) p.active = false
        for (pop in popups) pop.active = false
    }

    fun addSkidPair(x: Float, y: Float, headingRad: Float, intensity: Float) {
        val fx = cos(headingRad.toDouble()).toFloat()
        val fy = sin(headingRad.toDouble()).toFloat()
        val rx = -fy
        val ry = fx
        val backX = x - fx * 11f
        val backY = y - fy * 11f
        val alpha = (0.20f + intensity * 0.28f).coerceIn(0.15f, 0.48f)
        stampSkid(backX - rx * 7f, backY - ry * 7f, headingRad, alpha)
        stampSkid(backX + rx * 7f, backY + ry * 7f, headingRad, alpha)
    }

    private fun stampSkid(x: Float, y: Float, angleRad: Float, alpha: Float) {
        val s = skids[skidHead]
        s.active = true
        s.x = x
        s.y = y
        s.angleRad = angleRad
        s.alpha = alpha
        skidHead = (skidHead + 1) % MAX_SKIDS
    }

    fun spawnBurst(
        kind: ParticleKind,
        x: Float,
        y: Float,
        baseVx: Float,
        baseVy: Float,
        count: Int,
        startZ: Float = 2f,
    ) {
        for (i in 0 until count) {
            val p = allocParticle()
            p.active = true
            p.kind = kind
            p.x = x + nextSigned() * 6f
            p.y = y + nextSigned() * 6f
            p.z = startZ
            val spread = when (kind) {
                ParticleKind.DUST -> 34f
                ParticleKind.MUD -> 58f
                ParticleKind.WATER -> 72f
                ParticleKind.NITRO_FLAME -> 28f
                ParticleKind.SPARK -> 110f
            }
            p.vx = baseVx + nextSigned() * spread
            p.vy = baseVy + nextSigned() * spread
            p.vz = when (kind) {
                ParticleKind.DUST -> 22f + nextUnit() * 24f
                ParticleKind.MUD -> 46f + nextUnit() * 44f
                ParticleKind.WATER -> 52f + nextUnit() * 52f
                ParticleKind.NITRO_FLAME -> 6f + nextUnit() * 14f
                ParticleKind.SPARK -> 55f + nextUnit() * 65f
            }
            p.maxLife = when (kind) {
                ParticleKind.DUST -> 0.42f + nextUnit() * 0.22f
                ParticleKind.MUD -> 0.36f + nextUnit() * 0.18f
                ParticleKind.WATER -> 0.34f + nextUnit() * 0.18f
                ParticleKind.NITRO_FLAME -> 0.18f + nextUnit() * 0.12f
                ParticleKind.SPARK -> 0.22f + nextUnit() * 0.14f
            }
            p.life = p.maxLife
            p.size = when (kind) {
                ParticleKind.DUST -> 4.2f + nextUnit() * 3.5f
                ParticleKind.MUD -> 3.0f + nextUnit() * 2.5f
                ParticleKind.WATER -> 2.8f + nextUnit() * 2.6f
                ParticleKind.NITRO_FLAME -> 4.5f + nextUnit() * 3.5f
                ParticleKind.SPARK -> 2.2f + nextUnit() * 1.8f
            }
        }
    }

    fun spawnPopup(text: String, x: Float, y: Float, color: Color) {
        var slot: FloatingPopup? = null
        for (p in popups) {
            if (!p.active) {
                slot = p
                break
            }
        }
        val target = slot ?: popups[0]
        target.active = true
        target.text = text
        target.x = x
        target.y = y
        target.maxLife = 1.15f
        target.life = target.maxLife
        target.color.set(color)
    }

    fun update(dt: Float) {
        for (p in particles) {
            if (!p.active) continue
            p.life -= dt
            if (p.life <= 0f) {
                p.active = false
                continue
            }
            p.x += p.vx * dt
            p.y += p.vy * dt
            p.z = (p.z + p.vz * dt).coerceAtLeast(0.5f)
            if (p.kind == ParticleKind.MUD || p.kind == ParticleKind.WATER || p.kind == ParticleKind.SPARK) {
                p.vz -= 160f * dt
            }
            val drag = if (p.kind == ParticleKind.SPARK) 0.90f else 0.94f
            p.vx *= drag
            p.vy *= drag
        }
        for (pop in popups) {
            if (!pop.active) continue
            pop.life -= dt
            if (pop.life <= 0f) {
                pop.active = false
            } else {
                pop.y += 28f * dt
            }
        }
    }

    fun drawSkids(shapes: ShapeRenderer) {
        for (s in skids) {
            if (!s.active) continue
            scratchColor.set(0.24f, 0.11f, 0.06f, s.alpha)
            shapes.color = scratchColor
            val dx = cos(s.angleRad.toDouble()).toFloat() * 3.5f
            val dy = sin(s.angleRad.toDouble()).toFloat() * 3.5f
            shapes.rectLine(s.x - dx, s.y - dy, s.x + dx, s.y + dy, 3.2f)
        }
    }

    fun drawParticles(shapes: ShapeRenderer) {
        for (p in particles) {
            if (!p.active) continue
            val t = (p.life / p.maxLife).coerceIn(0f, 1f)
            when (p.kind) {
                ParticleKind.DUST -> {
                    scratchColor.set(0.84f, 0.58f, 0.36f, t * 0.52f)
                    shapes.color = scratchColor
                    shapes.circle(p.x, p.y, p.size * (1.35f - t * 0.45f), 8)
                }
                ParticleKind.MUD -> {
                    scratchColor.set(0.28f, 0.15f, 0.08f, t * 0.85f)
                    shapes.color = scratchColor
                    shapes.circle(p.x, p.y, p.size * (0.6f + t * 0.5f), 7)
                }
                ParticleKind.WATER -> {
                    scratchColor.set(0.45f, 0.88f, 0.99f, t * 0.85f)
                    shapes.color = scratchColor
                    shapes.circle(p.x, p.y, p.size * (0.6f + t * 0.5f), 7)
                }
                ParticleKind.NITRO_FLAME -> {
                    if (t > 0.45f) {
                        scratchColor.set(0.13f, 0.83f, 0.93f, t * 0.95f)
                    } else {
                        scratchColor.set(0.98f, 0.52f, 0.12f, t * 0.90f)
                    }
                    shapes.color = scratchColor
                    shapes.circle(p.x, p.y, p.size * (0.5f + t * 0.8f), 8)
                }
                ParticleKind.SPARK -> {
                    scratchColor.set(1.0f, 0.92f, 0.42f, t)
                    shapes.color = scratchColor
                    shapes.rect(p.x - p.size * 0.5f, p.y - p.size * 0.5f, p.size, p.size)
                }
            }
        }
    }

    /**
     * Draws only hot self-lit particles (nitro flames & impact sparks) into the selective bloom FBO
     * so dirt dust, mud chunks, and water splashes stay matte and crisp.
     */
    fun drawEmissiveParticles(shapes: ShapeRenderer) {
        for (p in particles) {
            if (!p.active) continue
            val t = (p.life / p.maxLife).coerceIn(0f, 1f)
            when (p.kind) {
                ParticleKind.NITRO_FLAME -> {
                    if (t > 0.42f) {
                        scratchColor.set(0.18f, 0.92f, 1.0f, t)
                    } else {
                        scratchColor.set(1.0f, 0.58f, 0.14f, t * 0.95f)
                    }
                    shapes.color = scratchColor
                    shapes.circle(p.x, p.y, p.size * (0.9f + t * 0.95f), 8)
                }
                ParticleKind.SPARK -> {
                    scratchColor.set(1.0f, 0.95f, 0.55f, t)
                    shapes.color = scratchColor
                    shapes.circle(p.x, p.y, p.size * 1.15f, 6)
                }
                else -> Unit
            }
        }
    }

    fun skidCount(): Int = MAX_SKIDS
    fun skidActive(i: Int): Boolean = skids[i].active
    fun skidX(i: Int): Float = skids[i].x
    fun skidY(i: Int): Float = skids[i].y
    fun skidAngle(i: Int): Float = skids[i].angleRad
    fun skidAlpha(i: Int): Float = skids[i].alpha

    fun particleCount(): Int = MAX_PARTICLES
    fun particleActive(i: Int): Boolean = particles[i].active
    fun particleKind(i: Int): ParticleKind = particles[i].kind
    fun particleX(i: Int): Float = particles[i].x
    fun particleY(i: Int): Float = particles[i].y
    fun particleZ(i: Int): Float = particles[i].z
    fun particleLifeRatio(i: Int): Float = (particles[i].life / particles[i].maxLife).coerceIn(0f, 1f)
    fun particleSize(i: Int): Float = particles[i].size

    fun popupCount(): Int = MAX_POPUPS
    fun popupActive(i: Int): Boolean = popups[i].active
    fun popupText(i: Int): String = popups[i].text
    fun popupX(i: Int): Float = popups[i].x
    fun popupY(i: Int): Float = popups[i].y
    fun popupLifeRatio(i: Int): Float = (popups[i].life / popups[i].maxLife).coerceIn(0f, 1f)
    fun popupColor(i: Int): Color = popups[i].color

    fun drawPopups(batch: SpriteBatch, font: BitmapFont) {
        for (pop in popups) {
            if (!pop.active) continue
            val alpha = (pop.life / pop.maxLife).coerceIn(0f, 1f)
            // Drop shadow for legibility over floodlit clay
            scratchColor.set(0.04f, 0.06f, 0.12f, alpha * 0.9f)
            GameUiPrimitives.drawCenteredText(batch, font, scratchLayout, pop.text, pop.x + 1.5f, pop.y - 1.5f, 1.05f, scratchColor)
            scratchColor.set(pop.color.r, pop.color.g, pop.color.b, alpha)
            GameUiPrimitives.drawCenteredText(batch, font, scratchLayout, pop.text, pop.x, pop.y, 1.05f, scratchColor)
        }
    }

    private fun allocParticle(): Particle {
        val p = particles[particleCursor]
        particleCursor = (particleCursor + 1) % MAX_PARTICLES
        return p
    }

    private fun nextUnit(): Float {
        rng = rng * 1664525 + 1013904223
        return ((rng ushr 8) and 0xFFFF) / 65535f
    }

    private fun nextSigned(): Float = nextUnit() * 2f - 1f

    companion object {
        private const val MAX_SKIDS = 256
        private const val MAX_PARTICLES = 220
        private const val MAX_POPUPS = 16
    }
}
