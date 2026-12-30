package com.happypuppy.dirtthunder.render

import com.badlogic.gdx.Gdx
import com.badlogic.gdx.graphics.Color
import com.badlogic.gdx.graphics.GL20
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
 * Super-16 Arcade Glow zero-allocation arena renderer for Dirt Thunder:
 * - Scene pass (into Scene FBO when Post-FX is active, or direct screen fallback):
 *   1. Cover-scaled night stadium backdrop + baked 960x540 track texture (with berm AO & procedural infield dressing)
 *   2. Tire skid trails + animated water shimmer + pickup halos + soft truck headlight cones
 *   3. Cosmetic infield spare tires + gameplay tire barriers + active pickups + height-offset truck shadows
 *   4. 4 Trucks sorted by altitude z (airborne vaulting) + rear brake lights + overhead checkered gantry arch
 *   5. Pooled dust/mud/water/nitro/spark particles + procedural grandstand camera flashes
 * - Selective Emissive pass (into quarter-res Emissive FBO for bloom):
 *   Floodlight tower lamp cores, truck headlamps/brake lights, nitro exhaust cores, pickup beacons,
 *   ramp launch lip glow, hot nitro/spark particles, and crowd camera flashes.
 * - Popups pass (rendered AFTER post-FX so floating text stays razor sharp).
 */
class RaceRenderer(
    private val sprites: DirtSprites,
    val particles: ParticlePool,
) {
    private var bakedTrackTex: Texture? = null
    private var bakedTrackKey: Int = -1
    private var currentDressing: StadiumDressing = StadiumDressing(emptyList(), emptyList())
    var currentMood: StadiumMood = StadiumMood.CLASSIC_CLAY_NIGHT
        private set

    private val sortedTrucks = Array<TruckState?>(4) { null }
    private val scratchColor = Color()
    private var animTime = 0f
    private var emitTimer = 0f
    var nitroVisualKick: Float = 0f
        private set

    val animationTime: Float
        get() = animTime

    fun ensureTrackTexture(track: BakedTrack) {
        invalidateTrackTextureIfLost()
        val key = track.definition.index * 2 + if (track.reversed) 1 else 0
        if (key == bakedTrackKey && bakedTrackTex != null) return
        bakedTrackTex?.dispose()
        currentMood = StadiumMood.forTrack(track.definition.index, track.reversed)
        currentDressing = ProceduralStadiumDressing.generate(track)
        bakedTrackTex = TrackTextureBaker.bakeTrackTexture(track, currentDressing)
        bakedTrackKey = key
        particles.clear()
    }

    fun invalidateTrackTextureIfLost() {
        val tex = bakedTrackTex ?: return
        val gl = Gdx.gl ?: return
        if (!gl.glIsTexture(tex.textureObjectHandle)) {
            tex.dispose()
            bakedTrackTex = null
            bakedTrackKey = -1
        }
    }

    fun updateVisuals(engine: RaceEngine, dt: Float, isRacing: Boolean) {
        animTime += dt
        particles.update(dt)

        val targetKick = if (isRacing && engine.playerTruck.isNitroActive) 1f else 0f
        val rate = if (targetKick > nitroVisualKick) 8f else 3.2f
        nitroVisualKick += (targetKick - nitroVisualKick) * (dt * rate).coerceIn(0f, 1f)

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

    fun renderArenaScene(
        batch: SpriteBatch,
        shapes: ShapeRenderer,
        engine: RaceEngine,
        leftX: Float,
        bottomY: Float,
        viewW: Float,
        viewH: Float,
        reducedMotion: Boolean,
        usingPostFx: Boolean,
    ) {
        val track = engine.track
        ensureTrackTexture(track)

        // PASS 1: Cover-scaled stadium backdrop + daytime sky/sun lift (if daytime) + baked 960x540 track surface
        val mood = currentMood
        batch.begin()
        if (mood.isDaytime) {
            batch.setColor(1.0f, 0.99f, 0.95f, 1f)
        } else {
            batch.setColor(0.92f, 0.92f, 0.96f, 1f)
        }
        val bg = sprites.bgNightStadium
        val scale = max(viewW / bg.width.toFloat(), viewH / bg.height.toFloat())
        val drawW = bg.width * scale
        val drawH = bg.height * scale
        batch.draw(bg, leftX + (viewW - drawW) * 0.5f, bottomY + (viewH - drawH) * 0.5f, drawW, drawH)

        if (mood.isDaytime) {
            batch.end()
            // Lift dark stadium surround into bright daylight before drawing crisp red-clay track
            GameUiPrimitives.enableAlphaBlend()
            shapes.begin(ShapeRenderer.ShapeType.Filled)
            scratchColor.set(mood.skyClearR, mood.skyClearG, mood.skyClearB, 0.28f)
            shapes.color = scratchColor
            shapes.rect(leftX, bottomY, viewW, viewH)
            scratchColor.set(mood.floodlightR, mood.floodlightG, mood.floodlightB, 0.12f)
            shapes.color = scratchColor
            shapes.rect(leftX, bottomY, viewW, viewH * 0.72f)
            shapes.end()
            batch.begin()
            batch.setColor(1.0f, 0.99f, 0.96f, 1f)
        } else {
            batch.setColor(1f, 1f, 1f, 1f)
        }
        bakedTrackTex?.let { tex ->
            batch.draw(tex, 0f, 0f, Tuning.WORLD_W, Tuning.WORLD_H)
        }
        batch.end()

        // PASS 2: Tire skid marks + animated water shimmers + ground pickup halos + soft truck headlights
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
        scratchColor.set(0.94f, 0.27f, 0.27f, 0.24f)
        shapes.color = scratchColor
        shapes.circle(pt.x, pt.y, 18f, 18)
        shapes.end()

        // Soft additive headlight beams projecting onto the floodlit clay ahead of each truck (nighttime only)
        if (mood.headlightsEnabled) {
            enableAdditiveBlend()
            shapes.begin(ShapeRenderer.ShapeType.Filled)
            drawTruckHeadlightBeams(shapes, engine, emissivePass = false)
            shapes.end()
            GameUiPrimitives.enableAlphaBlend()
        }

        // PASS 3: Cosmetic infield spare tires + gameplay Tire stacks + active Pickups + Truck ground shadows
        batch.begin()
        val tireTex = sprites.propTireStack
        val tireAspect = tireTex.width.toFloat() / max(1f, tireTex.height.toFloat())

        // Cosmetic off-track spare tire clusters (muted darker tint so they never read as racing obstacles)
        batch.setColor(0.68f, 0.68f, 0.74f, 0.88f)
        for (prop in currentDressing.infieldProps) {
            if (prop.kind != InfieldPropKind.SPARE_TIRE) continue
            val sz = 18f * prop.scale
            val tw = sz * tireAspect
            batch.draw(tireTex, prop.x - tw * 0.5f, prop.y - sz * 0.5f, tw, sz)
        }

        batch.setColor(1f, 1f, 1f, 1f)
        for (tire in track.tireStacks) {
            val sz = tire.radius * 2.15f
            val tw = sz * tireAspect
            batch.draw(tireTex, tire.x - tw * 0.5f, tire.y - sz * 0.5f, tw, sz)
        }

        // Active Cash & Nitro pickups
        for (p in engine.pickups) {
            if (!p.active) continue
            if (p.isBlinkingWarning && ((animTime * 10f).toInt() % 2 == 0)) continue
            val bob = if (reducedMotion) 0f else sin((animTime * 5f + p.x * 0.05f).toDouble()).toFloat() * 3.5f
            val tex = if (p.type == PickupType.CASH) sprites.pickupCash else sprites.pickupNitro
            val drawH = 26f
            val drawW = drawH * (tex.width.toFloat() / max(1f, tex.height.toFloat()))
            batch.setColor(0f, 0f, 0f, 0.42f)
            batch.draw(tex, p.x - drawW * 0.5f + 2f, p.y - drawH * 0.5f - 2f, drawW, drawH * 0.85f)
            batch.setColor(1f, 1f, 1f, 1f)
            batch.draw(tex, p.x - drawW * 0.5f, p.y - drawH * 0.5f + bob, drawW, drawH)
        }

        // Sort 4 trucks by altitude z ascending (insertion sort, zero alloc)
        sortTrucksByAltitude(engine)

        // Ground shadows for all 4 trucks (offset down-right and shrink slightly as altitude increases)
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

        // PASS 5: Pooled particles + procedural crowd camera flashes + fallback corner floodlight cones
        GameUiPrimitives.enableAlphaBlend()
        shapes.begin(ShapeRenderer.ShapeType.Filled)
        particles.drawParticles(shapes)

        // Subtle rear brake lights on trucks
        drawTruckTailLights(shapes, engine, emissivePass = false)

        // 2D fallback overhead pennant flag arches, guardrails & starter booth
        drawArcadeTrackLandmarks(shapes, track)

        if (!reducedMotion) {
            drawCrowdFlashes(shapes, emissivePass = false)
            if (!usingPostFx && mood.floodlightGlareEnabled) {
                // Direct-render fallback floodlight cones if Post-FX shader is unavailable (nighttime only)
                scratchColor.set(mood.floodlightR, mood.floodlightG, mood.floodlightB, 0.055f)
                shapes.color = scratchColor
                shapes.triangle(0f, Tuning.WORLD_H, 220f, 340f, 310f, 430f)
                shapes.triangle(Tuning.WORLD_W, Tuning.WORLD_H, 740f, 340f, 650f, 430f)
                shapes.triangle(0f, 0f, 210f, 185f, 290f, 110f)
                shapes.triangle(Tuning.WORLD_W, 0f, 750f, 185f, 670f, 110f)
            }
        }
        shapes.end()
    }

    /**
     * Renders ONLY bright self-lit emitters into the quarter-res Emissive FBO for selective bloom:
     * corner floodlight lamp cores, truck headlamps/brake lights, nitro plumes, pickups,
     * jump launch lips, hot particles, and crowd camera flashes.
     */
    fun renderEmissivePass(
        shapes: ShapeRenderer,
        engine: RaceEngine,
        leftX: Float,
        bottomY: Float,
        viewW: Float,
        viewH: Float,
        reducedMotion: Boolean,
    ) {
        val track = engine.track
        enableAdditiveBlend()
        shapes.begin(ShapeRenderer.ShapeType.Filled)

        // 1. Corner stadium floodlight tower lamp cores (nighttime only)
        val fl = currentMood
        if (fl.floodlightGlareEnabled) {
            scratchColor.set(fl.floodlightR, fl.floodlightG, fl.floodlightB, 0.48f)
            shapes.color = scratchColor
            val topY = bottomY + viewH
            val rightX = leftX + viewW
            shapes.circle(leftX + 18f, topY - 18f, 34f, 16)
            shapes.circle(rightX - 18f, topY - 18f, 34f, 16)
            shapes.circle(leftX + 18f, bottomY + 18f, 28f, 14)
            shapes.circle(rightX - 18f, bottomY + 18f, 28f, 14)
        }

        // 2. Subtle warm launch-lip glow strips on jump ramps
        val lipAlpha = if (fl.isDaytime) 0.18f else 0.34f
        for (r in track.ramps) {
            val fx = cos(r.launchAngleRad.toDouble()).toFloat()
            val fy = sin(r.launchAngleRad.toDouble()).toFloat()
            val rx = -fy
            val ry = fx
            val lipX = r.x + fx * (r.halfLen * 0.85f)
            val lipY = r.y + fy * (r.halfLen * 0.85f)
            val hw = r.halfWidth * 0.82f
            scratchColor.set(1.0f, 0.82f, 0.25f, lipAlpha)
            shapes.color = scratchColor
            shapes.rectLine(lipX - rx * hw, lipY - ry * hw, lipX + rx * hw, lipY + ry * hw, 5f)
        }

        // 3. Active Cash (warm gold) & Nitro (electric cyan) glowing pickup beacons
        val haloPulse = if (reducedMotion) 0.5f else 0.5f + 0.5f * sin((animTime * 6f).toDouble()).toFloat()
        for (p in engine.pickups) {
            if (!p.active) continue
            if (p.isBlinkingWarning && ((animTime * 10f).toInt() % 2 == 0)) continue
            if (p.type == PickupType.CASH) {
                scratchColor.set(1.0f, 0.84f, 0.16f, 0.58f + haloPulse * 0.28f)
            } else {
                scratchColor.set(0.14f, 0.90f, 1.0f, 0.64f + haloPulse * 0.28f)
            }
            shapes.color = scratchColor
            shapes.circle(p.x, p.y, 14f + haloPulse * 4f, 14)
        }

        // 4. Truck headlight cones & bright headlamp bulbs (nighttime only), brake tail lights, and nitro plumes
        if (fl.headlightsEnabled) {
            drawTruckHeadlightBeams(shapes, engine, emissivePass = true)
        }
        drawTruckTailLights(shapes, engine, emissivePass = true)

        for (t in engine.trucks) {
            if (!t.isNitroActive) continue
            val fx = cos(t.headingRad.toDouble()).toFloat()
            val fy = sin(t.headingRad.toDouble()).toFloat()
            val liftY = t.z * 0.55f
            val tailX = t.x - fx * 17f
            val tailY = t.y + liftY - fy * 17f
            val tipX = t.x - fx * 40f
            val tipY = t.y + liftY - fy * 40f
            val rx = -fy
            val ry = fx

            scratchColor.set(0.14f, 0.92f, 1.0f, 0.92f)
            shapes.color = scratchColor
            shapes.circle(tailX, tailY, 9.5f, 12)
            shapes.triangle(tailX - rx * 6.5f, tailY - ry * 6.5f, tailX + rx * 6.5f, tailY + ry * 6.5f, tipX, tipY)
            scratchColor.set(1.0f, 0.62f, 0.18f, 0.65f)
            shapes.color = scratchColor
            shapes.circle(tailX - fx * 8f, tailY - fy * 8f, 6.5f, 10)
        }

        // 5. Hot self-lit particles (nitro flames & metal bump sparks)
        particles.drawEmissiveParticles(shapes)

        // 6. Grandstand camera flashes
        if (!reducedMotion) {
            drawCrowdFlashes(shapes, emissivePass = true)
        }

        shapes.end()
        GameUiPrimitives.enableAlphaBlend()
    }

    fun renderPopups(batch: SpriteBatch, font: BitmapFont) {
        batch.begin()
        particles.drawPopups(batch, font)
        batch.end()
    }

    private fun drawTruckHeadlightBeams(shapes: ShapeRenderer, engine: RaceEngine, emissivePass: Boolean) {
        if (!currentMood.headlightsEnabled) return
        for (t in engine.trucks) {
            val fx = cos(t.headingRad.toDouble()).toFloat()
            val fy = sin(t.headingRad.toDouble()).toFloat()
            val rx = -fy
            val ry = fx
            val liftY = t.z * 0.55f
            val noseX = t.x + fx * 14f
            val noseY = t.y + liftY + fy * 14f

            val beamLen = if (emissivePass) 54f else 68f
            val spreadNear = 6.5f
            val spreadFar = if (emissivePass) 20f else 24f
            val farX = noseX + fx * beamLen
            val farY = noseY + fy * beamLen

            val baseAlpha = when {
                emissivePass -> if (t.isPlayer) 0.28f else 0.18f
                else -> if (t.isPlayer) 0.12f else 0.08f
            }
            val airFade = (1f - t.z * 0.008f).coerceIn(0.45f, 1f)
            scratchColor.set(1.0f, 0.94f, 0.78f, baseAlpha * airFade)
            shapes.color = scratchColor

            // Tapered headlight cone
            shapes.triangle(
                noseX - rx * spreadNear,
                noseY - ry * spreadNear,
                noseX + rx * spreadNear,
                noseY + ry * spreadNear,
                farX - rx * spreadFar,
                farY - ry * spreadFar,
            )
            shapes.triangle(
                noseX + rx * spreadNear,
                noseY + ry * spreadNear,
                farX + rx * spreadFar,
                farY + ry * spreadFar,
                farX - rx * spreadFar,
                farY - ry * spreadFar,
            )

            if (emissivePass) {
                // Crisp dual headlamp bulbs at front bumper
                scratchColor.set(1.0f, 0.97f, 0.86f, 0.78f)
                shapes.color = scratchColor
                shapes.circle(noseX - rx * 4.5f, noseY - ry * 4.5f, 3.0f, 8)
                shapes.circle(noseX + rx * 4.5f, noseY + ry * 4.5f, 3.0f, 8)
            }
        }
    }

    private fun drawArcadeTrackLandmarks(shapes: ShapeRenderer, track: BakedTrack) {
        // Dark timber/iron inner guardrails
        shapes.setColor(0.24f, 0.14f, 0.08f, 0.95f)
        for (g in track.definition.guardrails) {
            shapes.rectLine(g.x1, g.y1, g.x2, g.y2, 3.5f)
        }

        // Colorful overhead pennant flag arches spanning canyon chutes & straights
        for (arch in track.definition.bannerArches) {
            val dx = cos(arch.angleRad.toDouble()).toFloat() * arch.halfSpan
            val dy = sin(arch.angleRad.toDouble()).toFloat() * arch.halfSpan
            val x0 = arch.x - dx
            val y0 = arch.y - dy
            val x1 = arch.x + dx
            val y1 = arch.y + dy
            shapes.setColor(0.97f, 0.98f, 0.99f, 0.95f)
            shapes.rectLine(x0, y0, x1, y1, 2.2f)
            shapes.circle(x0, y0, 3.5f, 8)
            shapes.circle(x1, y1, 3.5f, 8)
            val flags = 7
            for (i in 0 until flags) {
                val t = (i + 0.5f) / flags
                val fx = x0 + (x1 - x0) * t
                val fy = y0 + (y1 - y0) * t
                when (i % 4) {
                    0 -> shapes.setColor(0.94f, 0.27f, 0.27f, 0.96f)
                    1 -> shapes.setColor(0.98f, 0.80f, 0.08f, 0.96f)
                    2 -> shapes.setColor(0.23f, 0.51f, 0.96f, 0.96f)
                    else -> shapes.setColor(0.97f, 0.98f, 0.99f, 0.96f)
                }
                shapes.triangle(fx - 3.5f, fy, fx + 3.5f, fy, fx, fy - 7f)
            }
        }

        // Iconic white-and-blue starter booth beside start/finish line
        track.definition.starterBooth?.let { b ->
            shapes.setColor(0.15f, 0.39f, 0.92f, 1f)
            shapes.rect(b.x - 10f, b.y - 10f, 20f, 20f)
            shapes.setColor(0.97f, 0.98f, 0.99f, 1f)
            shapes.rect(b.x - 8f, b.y - 8f, 16f, 16f)
            shapes.setColor(0.13f, 0.77f, 0.37f, 1f)
            shapes.circle(b.x, b.y + 1f, 4.5f, 10)
        }
    }

    private fun drawTruckTailLights(shapes: ShapeRenderer, engine: RaceEngine, emissivePass: Boolean) {
        for (t in engine.trucks) {
            val fx = cos(t.headingRad.toDouble()).toFloat()
            val fy = sin(t.headingRad.toDouble()).toFloat()
            val rx = -fy
            val ry = fx
            val liftY = t.z * 0.55f
            val tailX = t.x - fx * 14f
            val tailY = t.y + liftY - fy * 14f
            val braking = t.brakeHeld || t.skidIntensity > 0.35f
            val alpha = when {
                emissivePass && braking -> 0.85f
                emissivePass -> 0.35f
                braking -> 0.90f
                else -> 0.45f
            }
            val radius = if (emissivePass && braking) 4.0f else 2.2f
            scratchColor.set(1.0f, 0.18f, 0.18f, alpha)
            shapes.color = scratchColor
            shapes.circle(tailX - rx * 5.0f, tailY - ry * 5.0f, radius, 6)
            shapes.circle(tailX + rx * 5.0f, tailY + ry * 5.0f, radius, 6)
        }
    }

    private fun drawCrowdFlashes(shapes: ShapeRenderer, emissivePass: Boolean) {
        for (flash in currentDressing.crowdFlashes) {
            val cycle = (animTime + flash.phaseOffset) % flash.periodSec
            if (cycle > 0.12f) continue
            val env = 1f - (cycle / 0.12f)
            if (flash.warmTint) {
                scratchColor.set(1.0f, 0.92f, 0.70f, env * (if (emissivePass) 0.85f else 0.75f))
            } else {
                scratchColor.set(0.88f, 0.96f, 1.0f, env * (if (emissivePass) 0.90f else 0.80f))
            }
            shapes.color = scratchColor
            val r = if (emissivePass) 4.2f * env else 2.2f * env
            shapes.circle(flash.x, flash.y, r, 6)
        }
    }

    private fun sortTrucksByAltitude(engine: RaceEngine) {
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
    }

    private fun enableAdditiveBlend() {
        Gdx.gl.glEnable(GL20.GL_BLEND)
        Gdx.gl.glBlendFunc(GL20.GL_SRC_ALPHA, GL20.GL_ONE)
    }

    fun dispose() {
        bakedTrackTex?.dispose()
        bakedTrackTex = null
    }
}
