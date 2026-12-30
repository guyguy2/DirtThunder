package com.happypuppy.dirtthunder.render

import com.badlogic.gdx.graphics.Color
import com.badlogic.gdx.graphics.Texture
import com.badlogic.gdx.graphics.g2d.BitmapFont
import com.badlogic.gdx.graphics.g2d.SpriteBatch
import com.badlogic.gdx.graphics.glutils.ShapeRenderer
import com.happypuppy.dirtthunder.sim.BakedTrack
import com.happypuppy.dirtthunder.sim.PickupType
import com.happypuppy.dirtthunder.sim.RaceEngine
import com.happypuppy.dirtthunder.sim.SurfaceType
import com.happypuppy.dirtthunder.sim.TruckState
import com.happypuppy.dirtthunder.sim.Tuning
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin

/**
 * Strict 6-pass zero-allocation renderer for Dirt Thunder:
 * 1. Cover-scaled night stadium backdrop + baked 960x540 track texture (SpriteBatch)
 * 2. Tire skid trails + animated water shimmer + pickup halo rings (ShapeRenderer + GL_BLEND)
 * 3. Tire barriers + active Cash/Nitro pickups + height-offset truck shadows (SpriteBatch)
 * 4. 4 Trucks sorted by altitude z (airborne vaulting!) + overhead checkered gantry arch (SpriteBatch)
 * 5. Pooled dust/mud/water/nitro/spark particles + subtle stadium floodlight cones (ShapeRenderer + GL_BLEND)
 * 6. Floating score/event popups (SpriteBatch)
 */
class RaceRenderer(
    private val sprites: DirtSprites,
    val particles: ParticlePool,
) {
    private var bakedTrackTex: Texture? = null
    private var bakedTrackKey: Int = -1

    private val sortedTrucks = Array<TruckState?>(4) { null }
    private val scratchColor = Color()
    private var animTime = 0f
    private var emitTimer = 0f

    fun ensureTrackTexture(track: BakedTrack) {
        val key = track.definition.index * 2 + if (track.reversed) 1 else 0
        if (key == bakedTrackKey && bakedTrackTex != null) return
        bakedTrackTex?.dispose()
        bakedTrackTex = TrackTextureBaker.bakeTrackTexture(track)
        bakedTrackKey = key
        particles.clear()
    }

    fun updateVisuals(engine: RaceEngine, dt: Float, isRacing: Boolean) {
        animTime += dt
        particles.update(dt)

        if (!isRacing) return
        emitTimer += dt
        if (emitTimer >= 0.042f) {
            emitTimer = 0f
            for (t in engine.trucks) {
                val spd = t.speed()
                val fx = cos(t.headingRad.toDouble()).toFloat()
                val fy = sin(t.headingRad.toDouble()).toFloat()
                val rearX = t.x - fx * 15f
                val rearY = t.y - fy * 15f

                if (!t.isAirborne && t.skidIntensity > 0.08f) {
                    particles.addSkidPair(t.x, t.y, t.headingRad, t.skidIntensity)
                }
                if (t.isNitroActive) {
                    particles.spawnBurst(ParticleKind.NITRO_FLAME, rearX, rearY, -fx * 95f, -fy * 95f, 2)
                } else if (!t.isAirborne && spd > 60f) {
                    when (t.currentSurface) {
                        SurfaceType.MUD_BOG -> particles.spawnBurst(ParticleKind.MUD, rearX, rearY, -fx * 35f, -fy * 35f, 2)
                        SurfaceType.WATER_TRAP -> particles.spawnBurst(ParticleKind.WATER, rearX, rearY, -fx * 42f, -fy * 42f, 2)
                        else -> if (t.skidIntensity > 0.12f || spd > 155f) {
                            particles.spawnBurst(ParticleKind.DUST, rearX, rearY, -fx * 28f, -fy * 28f, 1)
                        }
                    }
                }
            }
        }
    }

    fun renderArena(
        batch: SpriteBatch,
        shapes: ShapeRenderer,
        font: BitmapFont,
        engine: RaceEngine,
        leftX: Float,
        bottomY: Float,
        viewW: Float,
        viewH: Float,
        reducedMotion: Boolean,
    ) {
        val track = engine.track
        ensureTrackTexture(track)

        // PASS 1: Cover-scaled night stadium backdrop + baked 960x540 track surface
        batch.begin()
        batch.setColor(0.92f, 0.92f, 0.96f, 1f)
        val bg = sprites.bgNightStadium
        val scale = max(viewW / bg.width.toFloat(), viewH / bg.height.toFloat())
        val drawW = bg.width * scale
        val drawH = bg.height * scale
        batch.draw(bg, leftX + (viewW - drawW) * 0.5f, bottomY + (viewH - drawH) * 0.5f, drawW, drawH)

        batch.setColor(1f, 1f, 1f, 1f)
        bakedTrackTex?.let { tex ->
            batch.draw(tex, 0f, 0f, Tuning.WORLD_W, Tuning.WORLD_H)
        }
        batch.end()

        // PASS 2: Tire skid marks + animated water shimmers + ground pickup halos
        GameUiPrimitives.enableAlphaBlend()
        shapes.begin(ShapeRenderer.ShapeType.Filled)
        particles.drawSkids(shapes)

        // Subtle water surface shimmer highlights
        if (!reducedMotion) {
            val pulse = 0.5f + 0.5f * sin((animTime * 3.5f).toDouble()).toFloat()
            scratchColor.set(0.50f, 0.90f, 1.0f, 0.16f + pulse * 0.14f)
            shapes.color = scratchColor
            for (pool in track.definition.waterPools) {
                val r = (minOf(pool.rx, pool.ry) * (0.45f + pulse * 0.25f))
                shapes.circle(pool.x, pool.y, r, 16)
            }
        }

        // Pulsing ground rings beneath active pickups
        val haloPulse = 0.5f + 0.5f * sin((animTime * 6f).toDouble()).toFloat()
        for (p in engine.pickups) {
            if (!p.active) continue
            if (p.isBlinkingWarning && ((animTime * 10f).toInt() % 2 == 0)) continue
            if (p.type == PickupType.CASH) {
                scratchColor.set(0.98f, 0.80f, 0.08f, 0.24f + haloPulse * 0.22f)
            } else {
                scratchColor.set(0.13f, 0.83f, 0.93f, 0.26f + haloPulse * 0.24f)
            }
            shapes.color = scratchColor
            shapes.circle(p.x, p.y, 17f + haloPulse * 4f, 18)
        }

        // Subtle ring under player truck so your crimson truck is effortless to track in 4-way pileups
        val pt = engine.playerTruck
        scratchColor.set(0.94f, 0.27f, 0.27f, 0.26f)
        shapes.color = scratchColor
        shapes.circle(pt.x, pt.y, 18f, 18)
        shapes.end()

        // PASS 3: Tire stacks + active Pickups + Truck ground shadows
        batch.begin()
        batch.setColor(1f, 1f, 1f, 1f)
        val tireTex = sprites.propTireStack
        for (tire in track.tireStacks) {
            val sz = tire.radius * 2.15f
            val aspect = tireTex.width.toFloat() / max(1f, tireTex.height.toFloat())
            val tw = sz * aspect
            val th = sz
            batch.draw(tireTex, tire.x - tw * 0.5f, tire.y - th * 0.5f, tw, th)
        }

        // Active Cash & Nitro pickups
        for (p in engine.pickups) {
            if (!p.active) continue
            if (p.isBlinkingWarning && ((animTime * 10f).toInt() % 2 == 0)) continue
            val bob = if (reducedMotion) 0f else sin((animTime * 5f + p.x * 0.05f).toDouble()).toFloat() * 3.5f
            val tex = if (p.type == PickupType.CASH) sprites.pickupCash else sprites.pickupNitro
            val drawH = 26f
            val drawW = drawH * (tex.width.toFloat() / max(1f, tex.height.toFloat()))
            // Soft shadow
            batch.setColor(0f, 0f, 0f, 0.42f)
            batch.draw(tex, p.x - drawW * 0.5f + 2f, p.y - drawH * 0.5f - 2f, drawW, drawH * 0.85f)
            batch.setColor(1f, 1f, 1f, 1f)
            batch.draw(tex, p.x - drawW * 0.5f, p.y - drawH * 0.5f + bob, drawW, drawH)
        }

        // Sort 4 trucks by altitude z ascending (insertion sort, zero alloc)
        for (i in 0 until 4) sortedTrucks[i] = engine.trucks[i]
        for (i in 1 until 4) {
            val key = sortedTrucks[i]!!
            var j = i - 1
            while (j >= 0 && sortedTrucks[j]!!.z > key.z) {
                sortedTrucks[j + 1] = sortedTrucks[j]
                j--
            }
            sortedTrucks[j + 1] = key
        }

        // Ground shadows for all 4 trucks (offset down-right and shrink slightly as altitude increases!)
        for (i in 0 until 4) {
            val t = sortedTrucks[i]!!
            val tex = sprites.truckTexture(t.archetype)
            val baseH = 38f
            val baseW = baseH * (tex.width.toFloat() / max(1f, tex.height.toFloat()))
            val shadowScale = (1f - t.z * 0.0045f).coerceIn(0.62f, 1f)
            val shadowOffX = 4f + t.z * 0.34f
            val shadowOffY = -4f - t.z * 0.34f
            val rotDeg = (t.headingRad * 180f / PI.toFloat()) - 90f
            val alpha = (0.48f - t.z * 0.004f).coerceIn(0.20f, 0.48f)
            batch.setColor(0f, 0f, 0f, alpha)
            batch.draw(
                tex,
                t.x + shadowOffX - baseW * 0.5f,
                t.y + shadowOffY - baseH * 0.5f,
                baseW * 0.5f,
                baseH * 0.5f,
                baseW,
                baseH,
                shadowScale,
                shadowScale,
                rotDeg,
                0,
                0,
                tex.width,
                tex.height,
                false,
                false,
            )
        }

        // PASS 4: 4 Truck sprites sorted by z + overhead start/finish gantry arch
        batch.setColor(1f, 1f, 1f, 1f)
        for (i in 0 until 4) {
            val t = sortedTrucks[i]!!
            val tex = sprites.truckTexture(t.archetype)
            val baseH = 38f
            val baseW = baseH * (tex.width.toFloat() / max(1f, tex.height.toFloat()))
            val airScale = (1f + t.z * 0.009f).coerceIn(1f, 1.55f)
            val rattle = if (reducedMotion) 0f else t.mogulRattle * 1.6f
            val rotDeg = (t.headingRad * 180f / PI.toFloat()) - 90f
            // Subtle cyan highlight tint during Nitro burst
            if (t.isNitroActive) {
                batch.setColor(0.85f, 0.98f, 1.0f, 1f)
            } else {
                batch.setColor(1f, 1f, 1f, 1f)
            }
            batch.draw(
                tex,
                t.x - baseW * 0.5f,
                t.y + t.z * 0.55f + rattle - baseH * 0.5f,
                baseW * 0.5f,
                baseH * 0.5f,
                baseW,
                baseH,
                airScale,
                airScale,
                rotDeg,
                0,
                0,
                tex.width,
                tex.height,
                false,
                false,
            )
        }

        // Overhead checkered start/finish gantry arch spanning the start line
        batch.setColor(1f, 1f, 1f, 0.92f)
        val archTex = sprites.propFlagArch
        val archW = track.definition.halfWidth * 2.25f
        val archH = archW * (archTex.height.toFloat() / max(1f, archTex.width.toFloat()))
        val archRotDeg = (kotlin.math.atan2(track.startLineNormal.y.toDouble(), track.startLineNormal.x.toDouble()) * 180.0 / PI).toFloat()
        batch.draw(
            archTex,
            track.startLineCenter.x - archW * 0.5f,
            track.startLineCenter.y - archH * 0.5f,
            archW * 0.5f,
            archH * 0.5f,
            archW,
            archH,
            1f,
            1f,
            archRotDeg,
            0,
            0,
            archTex.width,
            archTex.height,
            false,
            false,
        )
        batch.setColor(1f, 1f, 1f, 1f)
        batch.end()

        // PASS 5: Pooled particles + subtle corner floodlight cones
        GameUiPrimitives.enableAlphaBlend()
        shapes.begin(ShapeRenderer.ShapeType.Filled)
        particles.drawParticles(shapes)

        if (!reducedMotion) {
            // Soft warm floodlight cones from the four stadium corners
            scratchColor.set(1.0f, 0.90f, 0.65f, 0.045f)
            shapes.color = scratchColor
            shapes.triangle(0f, Tuning.WORLD_H, 220f, 340f, 310f, 430f)
            shapes.triangle(Tuning.WORLD_W, Tuning.WORLD_H, 740f, 340f, 650f, 430f)
            shapes.triangle(0f, 0f, 210f, 185f, 290f, 110f)
            shapes.triangle(Tuning.WORLD_W, 0f, 750f, 185f, 670f, 110f)
        }
        shapes.end()

        // PASS 6: Floating score/event popups
        batch.begin()
        particles.drawPopups(batch, font)
        batch.end()
    }

    fun dispose() {
        bakedTrackTex?.dispose()
        bakedTrackTex = null
    }
}
