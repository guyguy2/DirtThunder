package com.happypuppy.dirtthunder.render

import com.badlogic.gdx.Gdx
import com.badlogic.gdx.graphics.Color
import com.badlogic.gdx.graphics.GL20
import com.badlogic.gdx.graphics.Mesh
import com.badlogic.gdx.graphics.PerspectiveCamera
import com.badlogic.gdx.graphics.Texture
import com.badlogic.gdx.graphics.VertexAttribute
import com.badlogic.gdx.graphics.VertexAttributes
import com.badlogic.gdx.graphics.g2d.BitmapFont
import com.badlogic.gdx.graphics.g2d.GlyphLayout
import com.badlogic.gdx.graphics.g2d.SpriteBatch
import com.badlogic.gdx.graphics.glutils.ShaderProgram
import com.badlogic.gdx.math.Matrix4
import com.badlogic.gdx.math.Vector3
import com.happypuppy.dirtthunder.sim.BakedTrack
import com.happypuppy.dirtthunder.sim.PickupType
import com.happypuppy.dirtthunder.sim.RaceEngine
import com.happypuppy.dirtthunder.sim.SurfaceType
import com.happypuppy.dirtthunder.sim.TruckArchetype
import com.happypuppy.dirtthunder.sim.Tuning
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

/**
 * High-performance OpenGL ES 3D ~45-degree angled Stadium Renderer for Dirt Thunder.
 *
 * Optimizations for locked 60 fps on mobile GPUs (and smooth play on emulators):
 * - Pre-baked O(1) 240x135 terrain height lookup table per track (zero per-frame trig sweeps)
 * - Single dynamic QuadBatch3D mesh drawing all 256 tire skids (1 draw call), all 220 3D particles
 *   (1 draw call), and the entire selective emissive bloom pass (1 draw call)
 * - Vertex-evaluated 4-truck dynamic headlight cones on the 96x58 sculpted terrain mesh
 * - Zero per-frame allocations inside renderScene3D / renderEmissive3D
 */
class RaceRenderer3D(
    private val sprites: DirtSprites,
    val particles: ParticlePool,
) {
    private val cam3d = PerspectiveCamera(34f, 16f, 9f).apply {
        near = 40f
        far = 2800f
    }

    private var terrainShader: ShaderProgram? = null
    private var modelShader: ShaderProgram? = null
    private var texturedWallShader: ShaderProgram? = null
    private var unlitShader: ShaderProgram? = null
    private var batchShader: ShaderProgram? = null
    private var shadersCompiled = false

    // Static shared 3D meshes
    private var stadiumBowlMesh: Mesh? = null
    private var stadiumCrowdMesh: Mesh? = null
    private var stadiumSponsorWallMesh: Mesh? = null
    private val truckChassisMeshes = Array<Mesh?>(4) { null }
    private var wheelMesh: Mesh? = null
    private var tireBarrierMesh: Mesh? = null
    private var gantryArchMesh: Mesh? = null
    private var bannerArchMesh: Mesh? = null
    private var starterBoothMesh: Mesh? = null
    private var cashPickupMesh: Mesh? = null
    private var nitroPickupMesh: Mesh? = null
    private var shadowDiscMesh: Mesh? = null

    // Reusable dynamic 3D quad batch (skids, 3D billboard particles, emissive beacons)
    private var quadBatchMesh: Mesh? = null
    private val quadVerts = FloatArray(MAX_BATCH_QUADS * 4 * 4) // 3 pos + 1 packed color
    private var quadCount = 0

    // Per-track dynamic 3D meshes, baked texture, and O(1) height lookup grid
    private var bakedTrackTex: Texture? = null
    private var terrainMesh: Mesh? = null
    private var waterMesh: Mesh? = null
    private var guardrailsMesh: Mesh? = null
    private var heightGrid: FloatArray = FloatArray(Tuning.GRID_W * Tuning.GRID_H)
    private var bakedTrackKey = -1

    private var currentDressing: StadiumDressing = StadiumDressing(emptyList(), emptyList())
    var currentMood: StadiumMood = StadiumMood.CLASSIC_CLAY_NIGHT
        private set

    // Zero-alloc animation & matrix scratch state
    private val modelMat = Matrix4()
    private val wheelMat = Matrix4()
    private val mvpMat = Matrix4()
    private val scratchProj = Vector3()
    private val camRight = Vector3()
    private val camUp = Vector3()
    private val scratchColor = Color()
    private val scratchLayout = GlyphLayout()

    private val lightPosArray = FloatArray(12) // 4 trucks x vec3
    private val lightDirArray = FloatArray(12) // 4 trucks x vec3

    private val wheelSpinDeg = FloatArray(4)
    private val smoothPitchDeg = FloatArray(4)
    private val smoothRollDeg = FloatArray(4)

    private var animTime = 0f
    private var emitTimer = 0f
    var nitroVisualKick: Float = 0f
        private set

    val animationTime: Float
        get() = animTime

    val isReady: Boolean
        get() = shadersCompiled && stadiumBowlMesh != null

    fun init() {
        if (shadersCompiled) return
        try {
            ShaderProgram.pedantic = false
            val tShader = ShaderProgram(TERRAIN_VERT, TERRAIN_FRAG)
            val mShader = ShaderProgram(MODEL_VERT, MODEL_FRAG)
            val twShader = ShaderProgram(TEX_WALL_VERT, TEX_WALL_FRAG)
            val uShader = ShaderProgram(UNLIT_VERT, UNLIT_FRAG)
            val bShader = ShaderProgram(BATCH_VERT, BATCH_FRAG)

            if (!tShader.isCompiled || !mShader.isCompiled || !twShader.isCompiled || !uShader.isCompiled || !bShader.isCompiled) {
                Gdx.app?.error(
                    "RaceRenderer3D",
                    "3D Shader compile failed. T=${tShader.log} | M=${mShader.log} | W=${twShader.log} | U=${uShader.log} | B=${bShader.log}",
                )
                tShader.dispose()
                mShader.dispose()
                twShader.dispose()
                uShader.dispose()
                bShader.dispose()
                return
            }
            terrainShader = tShader
            modelShader = mShader
            texturedWallShader = twShader
            unlitShader = uShader
            batchShader = bShader

            stadiumBowlMesh = StadiumMeshBuilder3D.buildStadiumBowlMesh()
            stadiumCrowdMesh = StadiumMeshBuilder3D.buildTexturedCrowdMesh()
            stadiumSponsorWallMesh = StadiumMeshBuilder3D.buildTexturedSponsorWallMesh()
            truckChassisMeshes[TruckArchetype.PLAYER_RED.ordinal] = StadiumMeshBuilder3D.buildTruckChassisMesh(TruckArchetype.PLAYER_RED)
            truckChassisMeshes[TruckArchetype.STEEL_ACE.ordinal] = StadiumMeshBuilder3D.buildTruckChassisMesh(TruckArchetype.STEEL_ACE)
            truckChassisMeshes[TruckArchetype.COBALT_BRAWLER.ordinal] = StadiumMeshBuilder3D.buildTruckChassisMesh(TruckArchetype.COBALT_BRAWLER)
            truckChassisMeshes[TruckArchetype.AMBER_DRIFTER.ordinal] = StadiumMeshBuilder3D.buildTruckChassisMesh(TruckArchetype.AMBER_DRIFTER)
            wheelMesh = StadiumMeshBuilder3D.buildWheelMesh()
            tireBarrierMesh = StadiumMeshBuilder3D.buildTireBarrierMesh()
            gantryArchMesh = StadiumMeshBuilder3D.buildGantryArchMesh()
            bannerArchMesh = StadiumMeshBuilder3D.buildBannerArchMesh()
            starterBoothMesh = StadiumMeshBuilder3D.buildStarterBoothMesh()
            cashPickupMesh = StadiumMeshBuilder3D.buildCashPickupMesh()
            nitroPickupMesh = StadiumMeshBuilder3D.buildNitroPickupMesh()
            shadowDiscMesh = StadiumMeshBuilder3D.buildShadowDiscMesh()

            val batchAttrs = VertexAttributes(
                VertexAttribute(VertexAttributes.Usage.Position, 3, "a_position"),
                VertexAttribute(VertexAttributes.Usage.ColorPacked, 4, "a_color"),
            )
            val batchIndices = ShortArray(MAX_BATCH_QUADS * 6)
            var ii = 0
            for (q in 0 until MAX_BATCH_QUADS) {
                val base = (q * 4).toShort()
                batchIndices[ii++] = base
                batchIndices[ii++] = (base + 1).toShort()
                batchIndices[ii++] = (base + 2).toShort()
                batchIndices[ii++] = base
                batchIndices[ii++] = (base + 2).toShort()
                batchIndices[ii++] = (base + 3).toShort()
            }
            quadBatchMesh = Mesh(false, MAX_BATCH_QUADS * 4, batchIndices.size, batchAttrs).apply {
                setIndices(batchIndices)
            }

            shadersCompiled = true
        } catch (t: Throwable) {
            Gdx.app?.error("RaceRenderer3D", "3D init failed, using 2D fallback", t)
            dispose()
        }
    }

    fun ensureTrackMesh(track: BakedTrack) {
        invalidateTrackTextureIfLost()
        val key = track.definition.index * 2 + if (track.reversed) 1 else 0
        if (key == bakedTrackKey && terrainMesh != null && bakedTrackTex != null) return

        bakedTrackTex?.dispose()
        terrainMesh?.dispose()
        waterMesh?.dispose()
        guardrailsMesh?.dispose()

        currentMood = StadiumMood.forTrack(track.definition.index, track.reversed)
        currentDressing = ProceduralStadiumDressing.generate(track)
        heightGrid = TerrainHeightfield.bakeHeightGrid(track)
        bakedTrackTex = TrackTextureBaker.bakeTrackTexture(track, currentDressing)
        terrainMesh = StadiumMeshBuilder3D.buildTerrainMesh(track)
        waterMesh = StadiumMeshBuilder3D.buildWaterSurfaceMesh(track)
        guardrailsMesh = StadiumMeshBuilder3D.buildGuardrailsMesh(track)
        bakedTrackKey = key
        particles.clear()
        for (i in 0 until 4) {
            smoothPitchDeg[i] = 0f
            smoothRollDeg[i] = 0f
        }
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

    private fun heightAt(simX: Float, simY: Float): Float =
        TerrainHeightfield.sampleBakedHeight(heightGrid, simX, simY)

    fun updateVisuals(engine: RaceEngine, dt: Float, isRacing: Boolean, reducedMotion: Boolean) {
        animTime += dt
        particles.update(dt)

        val targetKick = if (isRacing && engine.playerTruck.isNitroActive) 1f else 0f
        val rate = if (targetKick > nitroVisualKick) 8f else 3.2f
        nitroVisualKick += (targetKick - nitroVisualKick) * (dt * rate).coerceIn(0f, 1f)

        for (i in 0 until 4) {
            val t = engine.trucks[i]
            val spd = t.speed()
            wheelSpinDeg[i] = (wheelSpinDeg[i] - spd * dt * 7.5f) % 360f

            val targetPitch = if (t.isAirborne) {
                (t.vz * 0.24f).coerceIn(-24f, 36f)
            } else {
                TerrainHeightfield.sampleBakedGroundPitchDeg(heightGrid, t.x, t.y, t.headingRad)
            }
            val groundRoll = if (t.isAirborne) 0f else TerrainHeightfield.sampleBakedGroundRollDeg(heightGrid, t.x, t.y, t.headingRad)
            val driftRoll = -t.steeringInput * (5.5f + t.skidIntensity * 13f)
            val rattleRoll = if (reducedMotion) 0f else t.mogulRattle * 6.5f
            val targetRoll = (groundRoll + driftRoll + rattleRoll).coerceIn(-26f, 26f)

            val blend = (dt * 14f).coerceIn(0f, 1f)
            smoothPitchDeg[i] += (targetPitch - smoothPitchDeg[i]) * blend
            smoothRollDeg[i] += (targetRoll - smoothRollDeg[i]) * blend
        }

        if (!isRacing) return
        emitTimer += dt
        if (emitTimer >= 0.048f) {
            emitTimer = 0f
            for (t in engine.trucks) {
                val spd = t.speed()
                val fx = cos(t.headingRad.toDouble()).toFloat()
                val fy = sin(t.headingRad.toDouble()).toFloat()
                val rearX = t.x - fx * 18.5f
                val rearY = t.y - fy * 18.5f
                val startZ = 4f + t.z * 0.88f

                if (!t.isAirborne && t.skidIntensity > 0.08f) {
                    particles.addSkidPair(t.x, t.y, t.headingRad, t.skidIntensity)
                }
                if (t.isNitroActive) {
                    particles.spawnBurst(ParticleKind.NITRO_FLAME, rearX, rearY, -fx * 95f, -fy * 95f, 2, startZ)
                } else if (!t.isAirborne && spd > 60f) {
                    when (t.currentSurface) {
                        SurfaceType.MUD_BOG -> particles.spawnBurst(ParticleKind.MUD, rearX, rearY, -fx * 35f, -fy * 35f, 2, 3f)
                        SurfaceType.WATER_TRAP -> particles.spawnBurst(ParticleKind.WATER, rearX, rearY, -fx * 42f, -fy * 42f, 2, 3f)
                        else -> if (t.skidIntensity > 0.12f || spd > 155f) {
                            particles.spawnBurst(ParticleKind.DUST, rearX, rearY, -fx * 28f, -fy * 28f, 1, 2.5f)
                        }
                    }
                }
            }
        }
    }

    fun updateCamera(viewportW: Int, viewportH: Int, shakeX: Float, shakeY: Float) {
        val w = viewportW.coerceAtLeast(1).toFloat()
        val h = viewportH.coerceAtLeast(1).toFloat()
        val aspect = w / h
        cam3d.viewportWidth = w
        cam3d.viewportHeight = h
        cam3d.fieldOfView = 34f

        val distScale = (1.84f / aspect.coerceIn(1.33f, 2.15f)).coerceIn(0.92f, 1.24f)
        val lookX = shakeX * 1.4f
        val lookY = -12f
        val lookZ = 16f - shakeY * 1.4f

        cam3d.position.set(lookX, 640f * distScale, 665f * distScale + lookZ)
        cam3d.up.set(0f, 1f, 0f)
        cam3d.lookAt(lookX, lookY, lookZ)
        cam3d.update()

        // Cache camera basis vectors for ultra-fast batched 3D billboards
        camRight.set(cam3d.direction).crs(cam3d.up).nor()
        camUp.set(camRight).crs(cam3d.direction).nor()
    }

    /**
     * Renders the complete 3D ~45-degree stadium scene into the currently bound depth-enabled framebuffer.
     */
    fun renderScene3D(engine: RaceEngine, reducedMotion: Boolean) {
        if (!isReady) return
        val track = engine.track
        ensureTrackMesh(track)

        val mood = currentMood
        val dayFactor = if (mood.isDaytime) 1f else 0f
        val headlightStrength = if (mood.headlightsEnabled) 1f else 0f

        if (mood.headlightsEnabled) {
            for (i in 0 until 4) {
                val t = engine.trucks[i]
                val fx = cos(t.headingRad.toDouble()).toFloat()
                val fy = sin(t.headingRad.toDouble()).toFloat()
                val wx = TerrainHeightfield.toWorldX(t.x + fx * 15f)
                val wz = TerrainHeightfield.toWorldZ(t.y + fy * 15f)
                val wy = heightAt(t.x, t.y) + t.z * 0.88f + 10f
                lightPosArray[i * 3] = wx
                lightPosArray[i * 3 + 1] = wy
                lightPosArray[i * 3 + 2] = wz
                lightDirArray[i * 3] = fx
                lightDirArray[i * 3 + 1] = -0.22f
                lightDirArray[i * 3 + 2] = -fy
            }
        }

        Gdx.gl.glEnable(GL20.GL_DEPTH_TEST)
        Gdx.gl.glDepthFunc(GL20.GL_LEQUAL)
        Gdx.gl.glDepthMask(true)
        Gdx.gl.glDisable(GL20.GL_BLEND)

        // 1. Sculpted 3D Dirt Terrain Mesh (back-face culled, vertex-evaluated dynamic headlights at night)
        Gdx.gl.glEnable(GL20.GL_CULL_FACE)
        Gdx.gl.glCullFace(GL20.GL_BACK)
        val tShader = terrainShader!!
        tShader.bind()
        Gdx.gl.glActiveTexture(GL20.GL_TEXTURE0)
        bakedTrackTex!!.bind(0)
        tShader.setUniformi("u_texture", 0)
        tShader.setUniformMatrix("u_projView", cam3d.combined)
        tShader.setUniformf("u_camPos", cam3d.position)
        tShader.setUniformf("u_floodColor", mood.floodlightR, mood.floodlightG, mood.floodlightB)
        tShader.setUniformf("u_ambientColor", mood.ambientR, mood.ambientG, mood.ambientB)
        tShader.setUniformf("u_dayFactor", dayFactor)
        tShader.setUniformf("u_headlightStrength", headlightStrength)
        tShader.setUniform3fv("u_lightPos", lightPosArray, 0, 12)
        tShader.setUniform3fv("u_lightDir", lightDirArray, 0, 12)
        terrainMesh!!.render(tShader, GL20.GL_TRIANGLES)
        Gdx.gl.glDisable(GL20.GL_CULL_FACE)

        // 1b. Textured 16-bit Stadium Crowd Bleachers & Concrete Sponsor Retaining Walls (2 draw calls)
        val twShader = texturedWallShader!!
        twShader.bind()
        twShader.setUniformMatrix("u_projView", cam3d.combined)
        twShader.setUniformf("u_floodColor", mood.floodlightR, mood.floodlightG, mood.floodlightB)
        twShader.setUniformf("u_ambientColor", mood.ambientR, mood.ambientG, mood.ambientB)
        twShader.setUniformf("u_dayFactor", dayFactor)
        Gdx.gl.glActiveTexture(GL20.GL_TEXTURE0)

        sprites.stadiumCrowdTier.bind(0)
        twShader.setUniformi("u_texture", 0)
        twShader.setUniformf("u_brightness", if (mood.isDaytime) 1.32f else 0.92f)
        stadiumCrowdMesh!!.render(twShader, GL20.GL_TRIANGLES)

        sprites.stadiumWallBanners.bind(0)
        twShader.setUniformi("u_texture", 0)
        twShader.setUniformf("u_brightness", if (mood.isDaytime) 1.28f else 1.05f)
        stadiumSponsorWallMesh!!.render(twShader, GL20.GL_TRIANGLES)

        // 2. Opaque 3D Models (Stadium coping/towers, Tire Barriers, Gantry Arch, Pickups, 4 Trucks + 16 Wheels)
        val mShader = modelShader!!
        mShader.bind()
        mShader.setUniformf("u_camPos", cam3d.position)
        mShader.setUniformf("u_floodColor", mood.floodlightR, mood.floodlightG, mood.floodlightB)
        mShader.setUniformf("u_ambientColor", mood.ambientR, mood.ambientG, mood.ambientB)
        mShader.setUniformf("u_dayFactor", dayFactor)

        modelMat.idt()
        drawLitMesh(mShader, stadiumBowlMesh!!, modelMat, 1f, 1f, 1f, 0f)

        val tireMesh = tireBarrierMesh!!
        val infieldProps = currentDressing.infieldProps
        for (i in infieldProps.indices) {
            val prop = infieldProps[i]
            if (prop.kind != InfieldPropKind.SPARE_TIRE) continue
            val wx = TerrainHeightfield.toWorldX(prop.x)
            val wz = TerrainHeightfield.toWorldZ(prop.y)
            val wy = heightAt(prop.x, prop.y)
            modelMat.setToTranslation(wx, wy, wz).scale(0.68f * prop.scale, 0.55f * prop.scale, 0.68f * prop.scale)
            drawLitMesh(mShader, tireMesh, modelMat, 0.66f, 0.66f, 0.72f, 0f)
        }
        for (tire in track.tireStacks) {
            val wx = TerrainHeightfield.toWorldX(tire.x)
            val wz = TerrainHeightfield.toWorldZ(tire.y)
            val wy = heightAt(tire.x, tire.y)
            val s = tire.radius / 13f
            modelMat.setToTranslation(wx, wy, wz).scale(s, s, s)
            drawLitMesh(mShader, tireMesh, modelMat, 1f, 1f, 1f, 0.04f)
        }

        val startAngleDeg = (atan2(track.startLineTangent.y.toDouble(), track.startLineTangent.x.toDouble()) * 180.0 / PI).toFloat()
        val gx = TerrainHeightfield.toWorldX(track.startLineCenter.x)
        val gz = TerrainHeightfield.toWorldZ(track.startLineCenter.y)
        val gy = heightAt(track.startLineCenter.x, track.startLineCenter.y)
        val spanScale = (track.definition.halfWidth / 46f).coerceIn(0.85f, 1.20f)
        modelMat.setToTranslation(gx, gy, gz).rotate(Vector3.Y, startAngleDeg).scale(1f, 1f, spanScale)
        drawLitMesh(mShader, gantryArchMesh!!, modelMat, 1f, 1f, 1f, 0.06f)

        // Classic dark timber/iron inner guardrails on straight dividing walls
        guardrailsMesh?.let { gMesh ->
            modelMat.idt()
            drawLitMesh(mShader, gMesh, modelMat, 1f, 1f, 1f, 0f)
        }

        // Colorful overhead pennant flag arches spanning canyon chutes & straights
        bannerArchMesh?.let { bMesh ->
            val arches = track.definition.bannerArches
            for (i in arches.indices) {
                val arch = arches[i]
                val ax = TerrainHeightfield.toWorldX(arch.x)
                val az = TerrainHeightfield.toWorldZ(arch.y)
                val ay = heightAt(arch.x, arch.y).coerceAtLeast(0f)
                val archScale = (arch.halfSpan / 48f).coerceIn(0.65f, 1.35f)
                val rotDeg = (arch.angleRad * 180f / PI.toFloat()) + 90f
                modelMat.setToTranslation(ax, ay, az).rotate(Vector3.Y, rotDeg).scale(1f, 1f, archScale)
                drawLitMesh(mShader, bMesh, modelMat, 1f, 1f, 1f, 0.08f)
            }
        }

        // Elevated white-and-blue starter booth beside the checkered start/finish line
        val booth = track.definition.starterBooth
        val boothMesh = starterBoothMesh
        if (booth != null && boothMesh != null) {
            val bx = TerrainHeightfield.toWorldX(booth.x)
            val bz = TerrainHeightfield.toWorldZ(booth.y)
            val by = heightAt(booth.x, booth.y).coerceAtLeast(0f)
            modelMat.setToTranslation(bx, by, bz)
            drawLitMesh(mShader, boothMesh, modelMat, 1f, 1f, 1f, 0.05f)
        }

        for (p in engine.pickups) {
            if (!p.active) continue
            if (p.isBlinkingWarning && ((animTime * 10f).toInt() % 2 == 0)) continue
            val px = TerrainHeightfield.toWorldX(p.x)
            val pz = TerrainHeightfield.toWorldZ(p.y)
            val groundY = heightAt(p.x, p.y)
            val bob = if (reducedMotion) 4f else 4.5f + sin((animTime * 5.0 + p.x * 0.05)).toFloat() * 3.0f
            val spinDeg = if (reducedMotion) 25f else (animTime * 115f + p.x) % 360f
            modelMat.setToTranslation(px, groundY + bob, pz).rotate(Vector3.Y, spinDeg)
            if (p.type == PickupType.CASH) {
                drawLitMesh(mShader, cashPickupMesh!!, modelMat, 1f, 1f, 1f, 0.25f)
            } else {
                drawLitMesh(mShader, nitroPickupMesh!!, modelMat, 1f, 1f, 1f, 0.30f)
            }
        }

        val wMesh = wheelMesh!!
        for (i in 0 until 4) {
            val t = engine.trucks[i]
            val tx = TerrainHeightfield.toWorldX(t.x)
            val tz = TerrainHeightfield.toWorldZ(t.y)
            val groundY = heightAt(t.x, t.y)
            val truckY = groundY + t.z * 0.88f
            val headingDeg = t.headingRad * 180f / PI.toFloat()

            modelMat.setToTranslation(tx, truckY, tz)
                .rotate(Vector3.Y, headingDeg)
                .rotate(Vector3.Z, smoothPitchDeg[i])
                .rotate(Vector3.X, smoothRollDeg[i])

            val chassis = truckChassisMeshes[t.archetype.ordinal]!!
            if (t.isNitroActive) {
                drawLitMesh(mShader, chassis, modelMat, 0.88f, 0.99f, 1.05f, 0.20f)
            } else {
                drawLitMesh(mShader, chassis, modelMat, 1f, 1f, 1f, 0.06f)
            }

            val steerDeg = -t.steeringInput * 26f
            val spin = wheelSpinDeg[i]
            drawTruckWheel(
                mShader, wMesh, modelMat,
                StadiumMeshBuilder3D.TRUCK_FRONT_AXLE_X,
                StadiumMeshBuilder3D.TRUCK_WHEEL_Y,
                -StadiumMeshBuilder3D.TRUCK_WHEEL_HALF_TRACK,
                steerDeg, spin,
            )
            drawTruckWheel(
                mShader, wMesh, modelMat,
                StadiumMeshBuilder3D.TRUCK_FRONT_AXLE_X,
                StadiumMeshBuilder3D.TRUCK_WHEEL_Y,
                StadiumMeshBuilder3D.TRUCK_WHEEL_HALF_TRACK,
                steerDeg, spin,
            )
            drawTruckWheel(
                mShader, wMesh, modelMat,
                StadiumMeshBuilder3D.TRUCK_REAR_AXLE_X,
                StadiumMeshBuilder3D.TRUCK_WHEEL_Y,
                -StadiumMeshBuilder3D.TRUCK_WHEEL_HALF_TRACK,
                0f, spin,
            )
            drawTruckWheel(
                mShader, wMesh, modelMat,
                StadiumMeshBuilder3D.TRUCK_REAR_AXLE_X,
                StadiumMeshBuilder3D.TRUCK_WHEEL_Y,
                StadiumMeshBuilder3D.TRUCK_WHEEL_HALF_TRACK,
                0f, spin,
            )
        }

        // 3. Translucent Depth-Tested 3D Pass (Water, Ground Shadows, Batched Skids + Batched Particles)
        Gdx.gl.glEnable(GL20.GL_BLEND)
        Gdx.gl.glBlendFunc(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA)
        Gdx.gl.glDepthMask(false)

        val uShader = unlitShader!!
        uShader.bind()

        waterMesh?.let { wm ->
            val pulse = if (reducedMotion) 0.5f else 0.5f + 0.5f * sin((animTime * 3.5).toDouble()).toFloat()
            modelMat.idt()
            drawUnlitMesh(uShader, wm, modelMat, 0.24f + pulse * 0.14f, 0.72f + pulse * 0.14f, 0.96f, 0.62f)
        }

        val disc = shadowDiscMesh!!
        for (i in 0 until 4) {
            val t = engine.trucks[i]
            val groundY = heightAt(t.x, t.y)
            val shadowScale = (1f - t.z * 0.0042f).coerceIn(0.55f, 1f)
            val alpha = (0.56f - t.z * 0.0045f).coerceIn(0.18f, 0.56f)
            val headingDeg = t.headingRad * 180f / PI.toFloat()
            modelMat.setToTranslation(
                TerrainHeightfield.toWorldX(t.x) + t.z * 0.18f,
                groundY + 0.8f,
                TerrainHeightfield.toWorldZ(t.y) + t.z * 0.18f,
            ).rotate(Vector3.Y, headingDeg).scale(
                StadiumMeshBuilder3D.TRUCK_SHADOW_HALF_LEN * shadowScale,
                1f,
                StadiumMeshBuilder3D.TRUCK_SHADOW_HALF_WIDTH * shadowScale,
            )
            drawUnlitMesh(uShader, disc, modelMat, 0.03f, 0.02f, 0.04f, alpha)
        }

        val pt = engine.playerTruck
        val ptGround = heightAt(pt.x, pt.y)
        modelMat.setToTranslation(TerrainHeightfield.toWorldX(pt.x), ptGround + 0.65f, TerrainHeightfield.toWorldZ(pt.y))
            .scale(21f, 1f, 21f)
        drawUnlitMesh(uShader, disc, modelMat, 0.96f, 0.26f, 0.26f, 0.22f)

        val haloPulse = if (reducedMotion) 0.5f else 0.5f + 0.5f * sin((animTime * 6.0)).toFloat()
        for (p in engine.pickups) {
            if (!p.active) continue
            if (p.isBlinkingWarning && ((animTime * 10f).toInt() % 2 == 0)) continue
            val py = heightAt(p.x, p.y) + 0.8f
            val r = 14f + haloPulse * 3.5f
            modelMat.setToTranslation(TerrainHeightfield.toWorldX(p.x), py, TerrainHeightfield.toWorldZ(p.y))
                .scale(r, 1f, r)
            if (p.type == PickupType.CASH) {
                drawUnlitMesh(uShader, disc, modelMat, 0.98f, 0.82f, 0.12f, 0.30f + haloPulse * 0.20f)
            } else {
                drawUnlitMesh(uShader, disc, modelMat, 0.14f, 0.86f, 0.98f, 0.32f + haloPulse * 0.22f)
            }
        }

        // 3c & 3d. ALL 256 tire skids + ALL 220 3D particles batched into ONE single draw call!
        beginQuadBatch()
        appendSkidQuads()
        appendParticleQuads(emissiveOnly = false)
        flushQuadBatch()

        Gdx.gl.glDepthMask(true)
        Gdx.gl.glDisable(GL20.GL_DEPTH_TEST)
        GameUiPrimitives.enableAlphaBlend()
    }

    /**
     * Renders the ENTIRE selective emissive bloom pass in ONE single batched GL draw call!
     */
    fun renderEmissive3D(engine: RaceEngine, reducedMotion: Boolean) {
        if (!isReady) return
        val track = engine.track

        Gdx.gl.glDisable(GL20.GL_DEPTH_TEST)
        Gdx.gl.glDepthMask(false)
        Gdx.gl.glEnable(GL20.GL_BLEND)
        Gdx.gl.glBlendFunc(GL20.GL_SRC_ALPHA, GL20.GL_ONE)

        beginQuadBatch()

        // 1. 4 Elevated 3D Stadium Floodlight Tower Lamp Banks (nighttime only)
        val fl = currentMood
        if (fl.floodlightGlareEnabled) {
            val flCol = packColor(fl.floodlightR, fl.floodlightG, fl.floodlightB, 0.92f)
            pushBillboardQuad(-440f, 114f, -262f, 32f, 11f, flCol)
            pushBillboardQuad(440f, 114f, -262f, 32f, 11f, flCol)
            pushBillboardQuad(-555f, 108f, 95f, 24f, 10f, flCol)
            pushBillboardQuad(555f, 108f, 95f, 24f, 10f, flCol)
        }

        // 2. Glowing Ramp Launch Lips
        val lipCol = packColor(1.0f, 0.84f, 0.25f, if (fl.isDaytime) 0.22f else 0.42f)
        for (r in track.ramps) {
            val fx = cos(r.launchAngleRad.toDouble()).toFloat()
            val fy = sin(r.launchAngleRad.toDouble()).toFloat()
            val lipSimX = r.x + fx * (r.halfLen * 0.88f)
            val lipSimY = r.y + fy * (r.halfLen * 0.88f)
            val lipH = heightAt(lipSimX, lipSimY) + 1.8f
            pushGroundQuad(
                TerrainHeightfield.toWorldX(lipSimX),
                lipH,
                TerrainHeightfield.toWorldZ(lipSimY),
                r.launchAngleRad,
                3.5f,
                r.halfWidth * 0.85f,
                lipCol,
            )
        }

        // 3. Glowing 3D Pickup Beacons
        val haloPulse = if (reducedMotion) 0.5f else 0.5f + 0.5f * sin((animTime * 6.0)).toFloat()
        for (p in engine.pickups) {
            if (!p.active) continue
            if (p.isBlinkingWarning && ((animTime * 10f).toInt() % 2 == 0)) continue
            val py = heightAt(p.x, p.y) + 11f
            val s = 9.5f + haloPulse * 3f
            val col = if (p.type == PickupType.CASH) {
                packColor(1.0f, 0.84f, 0.16f, 0.65f + haloPulse * 0.24f)
            } else {
                packColor(0.14f, 0.90f, 1.0f, 0.70f + haloPulse * 0.24f)
            }
            pushBillboardQuad(TerrainHeightfield.toWorldX(p.x), py, TerrainHeightfield.toWorldZ(p.y), s, s, col)
        }

        // 4. Hot self-lit 3D particles (Nitro flames & collision sparks)
        appendParticleQuads(emissiveOnly = true)

        // 5. Grandstand Crowd Camera Flashes seated along the 3D north tiers
        if (!reducedMotion) {
            val flashes = currentDressing.crowdFlashes
            for (idx in flashes.indices) {
                val flash = flashes[idx]
                val cycle = (animTime + flash.phaseOffset) % flash.periodSec
                if (cycle > 0.14f) continue
                val env = 1f - (cycle / 0.14f)
                val tier = idx % 6
                val fx = ((flash.x / Tuning.WORLD_W) - 0.5f) * 1020f
                val fy = 34f + tier * 14f
                val fz = -276f - tier * 20f
                val s = 5.5f * env
                val col = if (flash.warmTint) {
                    packColor(1.0f, 0.92f, 0.68f, env * 0.95f)
                } else {
                    packColor(0.88f, 0.97f, 1.0f, env * 0.95f)
                }
                pushBillboardQuad(fx, fy, fz, s, s, col)
            }
        }

        flushQuadBatch()

        // 6. Depth-tested truck headlamps, brake/tail lights & nitro exhaust plumes
        //    (transformed with exact truck pitch/roll so lights never bleed through cabs or hide grilles!)
        Gdx.gl.glEnable(GL20.GL_DEPTH_TEST)
        Gdx.gl.glDepthFunc(GL20.GL_LEQUAL)
        Gdx.gl.glDepthMask(false)

        beginQuadBatch()
        val lampCol = packColor(1.0f, 0.96f, 0.78f, 0.42f)
        val nitroCyan = packColor(0.14f, 0.92f, 1.0f, 0.92f)
        val nitroOrange = packColor(1.0f, 0.62f, 0.16f, 0.68f)
        val camX = cam3d.position.x
        val camZ = cam3d.position.z
        for (i in 0 until 4) {
            val t = engine.trucks[i]
            val tx = TerrainHeightfield.toWorldX(t.x)
            val tz = TerrainHeightfield.toWorldZ(t.y)
            val truckY = heightAt(t.x, t.y) + t.z * 0.88f
            val headingDeg = t.headingRad * 180f / PI.toFloat()

            modelMat.setToTranslation(tx, truckY, tz)
                .rotate(Vector3.Y, headingDeg)
                .rotate(Vector3.Z, smoothPitchDeg[i])
                .rotate(Vector3.X, smoothRollDeg[i])

            val fx = cos(t.headingRad.toDouble()).toFloat()
            val fz = -sin(t.headingRad.toDouble()).toFloat()
            val frontFaceDot = (camX - tx) * fx + (camZ - tz) * fz

            // Twin headlamp bulbs (nighttime only, and only when nose faces toward camera)
            if (fl.headlightsEnabled && frontFaceDot > 0f) {
                for (sIdx in SIDE_SIGNS.indices) {
                    val side = SIDE_SIGNS[sIdx]
                    scratchProj.set(
                        StadiumMeshBuilder3D.TRUCK_HEADLIGHT_X,
                        StadiumMeshBuilder3D.TRUCK_HEADLIGHT_Y,
                        side * StadiumMeshBuilder3D.TRUCK_HEADLIGHT_Z,
                    ).mul(modelMat)
                    pushBillboardQuad(scratchProj.x, scratchProj.y, scratchProj.z, 1.9f, 1.3f, lampCol)
                }
            }

            // Red brake / tail lights (only when rear faces toward camera, so they never bleed onto grille)
            if (frontFaceDot < 0f) {
                val braking = t.brakeHeld || t.skidIntensity > 0.35f
                val tailCol = packColor(1.0f, 0.16f, 0.16f, if (braking) 0.64f else 0.28f)
                val tailW = if (braking) 2.4f else 1.7f
                val tailH = if (braking) 1.9f else 1.4f
                for (sIdx in SIDE_SIGNS.indices) {
                    val side = SIDE_SIGNS[sIdx]
                    scratchProj.set(
                        StadiumMeshBuilder3D.TRUCK_TAILLIGHT_X,
                        StadiumMeshBuilder3D.TRUCK_TAILLIGHT_Y,
                        side * StadiumMeshBuilder3D.TRUCK_TAILLIGHT_Z,
                    ).mul(modelMat)
                    pushBillboardQuad(scratchProj.x, scratchProj.y, scratchProj.z, tailW, tailH, tailCol)
                }
            }

            // Nitro exhaust plume behind rear step bumper
            if (t.isNitroActive) {
                scratchProj.set(-StadiumMeshBuilder3D.TRUCK_NITRO_OFFSET_1, 8.8f, 0f).mul(modelMat)
                pushBillboardQuad(scratchProj.x, scratchProj.y, scratchProj.z, 10.5f, 8.5f, nitroCyan)
                scratchProj.set(-StadiumMeshBuilder3D.TRUCK_NITRO_OFFSET_2, 9.1f, 0f).mul(modelMat)
                pushBillboardQuad(scratchProj.x, scratchProj.y, scratchProj.z, 7.5f, 6.5f, nitroOrange)
            }
        }
        flushQuadBatch()

        Gdx.gl.glDepthMask(true)
        Gdx.gl.glDisable(GL20.GL_DEPTH_TEST)
        GameUiPrimitives.enableAlphaBlend()
    }

    /**
     * Projects floating score/event popups from 3D world space into 2D UI viewport space
     * so text renders razor-sharp AFTER post-FX right above each truck!
     */
    fun renderProjectedPopups(
        batch: SpriteBatch,
        font: BitmapFont,
        track: BakedTrack,
        uiLeftX: Float,
        uiBottomY: Float,
        uiViewW: Float,
        uiViewH: Float,
        screenW: Int,
        screenH: Int,
    ) {
        val sw = screenW.coerceAtLeast(1).toFloat()
        val sh = screenH.coerceAtLeast(1).toFloat()

        batch.begin()
        for (i in 0 until particles.popupCount()) {
            if (!particles.popupActive(i)) continue
            val ratio = particles.popupLifeRatio(i)
            val px = particles.popupX(i)
            val py = particles.popupY(i)
            val wx = TerrainHeightfield.toWorldX(px)
            val wz = TerrainHeightfield.toWorldZ(py)
            val wy = heightAt(px, py) + 34f + (1f - ratio) * 32f

            scratchProj.set(wx, wy, wz)
            cam3d.project(scratchProj, 0f, 0f, sw, sh)
            val uiX = uiLeftX + (scratchProj.x / sw) * uiViewW
            val uiY = uiBottomY + (scratchProj.y / sh) * uiViewH

            val text = particles.popupText(i)
            val col = particles.popupColor(i)
            scratchColor.set(0.04f, 0.06f, 0.12f, ratio * 0.92f)
            GameUiPrimitives.drawCenteredText(batch, font, scratchLayout, text, uiX + 1.5f, uiY - 1.5f, 1.08f, scratchColor)
            scratchColor.set(col.r, col.g, col.b, ratio)
            GameUiPrimitives.drawCenteredText(batch, font, scratchLayout, text, uiX, uiY, 1.08f, scratchColor)
        }
        batch.end()
    }

    // --- Fast Single-Draw-Call Dynamic 3D Quad Batcher ---

    private fun beginQuadBatch() {
        quadCount = 0
    }

    private fun appendSkidQuads() {
        for (i in 0 until particles.skidCount()) {
            if (!particles.skidActive(i)) continue
            val sx = particles.skidX(i)
            val sy = particles.skidY(i)
            val sh = heightAt(sx, sy) + 0.7f
            val col = packColor(0.22f, 0.10f, 0.06f, particles.skidAlpha(i))
            pushGroundQuad(
                TerrainHeightfield.toWorldX(sx),
                sh,
                TerrainHeightfield.toWorldZ(sy),
                particles.skidAngle(i),
                4.0f,
                1.7f,
                col,
            )
        }
    }

    private fun appendParticleQuads(emissiveOnly: Boolean) {
        for (i in 0 until particles.particleCount()) {
            if (!particles.particleActive(i)) continue
            val kind = particles.particleKind(i)
            if (emissiveOnly && kind != ParticleKind.NITRO_FLAME && kind != ParticleKind.SPARK) continue

            val t = particles.particleLifeRatio(i)
            val px = particles.particleX(i)
            val py = particles.particleY(i)
            val wy = heightAt(px, py) + particles.particleZ(i)
            val baseSize = particles.particleSize(i)

            val half: Float
            val col: Float
            when (kind) {
                ParticleKind.DUST -> {
                    half = baseSize * (1.25f - t * 0.35f)
                    col = packColor(0.84f, 0.58f, 0.36f, t * 0.48f)
                }
                ParticleKind.MUD -> {
                    half = baseSize * (0.65f + t * 0.35f)
                    col = packColor(0.28f, 0.15f, 0.08f, t * 0.88f)
                }
                ParticleKind.WATER -> {
                    half = baseSize * (0.68f + t * 0.38f)
                    col = packColor(0.48f, 0.90f, 1.0f, t * 0.86f)
                }
                ParticleKind.NITRO_FLAME -> {
                    half = baseSize * (if (emissiveOnly) 1.15f else 0.90f) * (0.6f + t * 0.7f)
                    col = if (t > 0.44f) {
                        packColor(0.16f, 0.92f, 1.0f, t * 0.95f)
                    } else {
                        packColor(1.0f, 0.56f, 0.14f, t * 0.90f)
                    }
                }
                ParticleKind.SPARK -> {
                    half = baseSize * (if (emissiveOnly) 1.05f else 0.78f)
                    col = packColor(1.0f, 0.94f, 0.46f, t)
                }
            }
            pushBillboardQuad(TerrainHeightfield.toWorldX(px), wy, TerrainHeightfield.toWorldZ(py), half, half, col)
        }
    }

    private fun pushGroundQuad(
        cx: Float,
        cy: Float,
        cz: Float,
        headingRad: Float,
        halfLen: Float,
        halfWidth: Float,
        packedColor: Float,
    ) {
        if (quadCount >= MAX_BATCH_QUADS) return
        val fx = cos(headingRad.toDouble()).toFloat()
        val fz = -sin(headingRad.toDouble()).toFloat()
        val rx = -fz
        val rz = fx

        val dxF = fx * halfLen
        val dzF = fz * halfLen
        val dxR = rx * halfWidth
        val dzR = rz * halfWidth

        var base = quadCount * 16
        quadVerts[base++] = cx - dxF - dxR
        quadVerts[base++] = cy
        quadVerts[base++] = cz - dzF - dzR
        quadVerts[base++] = packedColor

        quadVerts[base++] = cx + dxF - dxR
        quadVerts[base++] = cy
        quadVerts[base++] = cz + dzF - dzR
        quadVerts[base++] = packedColor

        quadVerts[base++] = cx + dxF + dxR
        quadVerts[base++] = cy
        quadVerts[base++] = cz + dzF + dzR
        quadVerts[base++] = packedColor

        quadVerts[base++] = cx - dxF + dxR
        quadVerts[base++] = cy
        quadVerts[base++] = cz - dzF + dzR
        quadVerts[base] = packedColor
        quadCount++
    }

    private fun pushBillboardQuad(
        cx: Float,
        cy: Float,
        cz: Float,
        halfW: Float,
        halfH: Float,
        packedColor: Float,
    ) {
        if (quadCount >= MAX_BATCH_QUADS) return
        val rx = camRight.x * halfW
        val ry = camRight.y * halfW
        val rz = camRight.z * halfW
        val ux = camUp.x * halfH
        val uy = camUp.y * halfH
        val uz = camUp.z * halfH

        var base = quadCount * 16
        quadVerts[base++] = cx - rx - ux
        quadVerts[base++] = cy - ry - uy
        quadVerts[base++] = cz - rz - uz
        quadVerts[base++] = packedColor

        quadVerts[base++] = cx + rx - ux
        quadVerts[base++] = cy + ry - uy
        quadVerts[base++] = cz + rz - uz
        quadVerts[base++] = packedColor

        quadVerts[base++] = cx + rx + ux
        quadVerts[base++] = cy + ry + uy
        quadVerts[base++] = cz + rz + uz
        quadVerts[base++] = packedColor

        quadVerts[base++] = cx - rx + ux
        quadVerts[base++] = cy - ry + uy
        quadVerts[base++] = cz - rz + uz
        quadVerts[base] = packedColor
        quadCount++
    }

    private fun flushQuadBatch() {
        if (quadCount == 0) return
        val mesh = quadBatchMesh ?: return
        val shader = batchShader ?: return
        mesh.setVertices(quadVerts, 0, quadCount * 16)
        shader.bind()
        shader.setUniformMatrix("u_projView", cam3d.combined)
        mesh.render(shader, GL20.GL_TRIANGLES, 0, quadCount * 6)
        quadCount = 0
    }

    private fun packColor(r: Float, g: Float, b: Float, a: Float): Float {
        scratchColor.set(r, g, b, a)
        return scratchColor.toFloatBits()
    }

    private fun drawTruckWheel(
        shader: ShaderProgram,
        wheelMesh: Mesh,
        chassisMat: Matrix4,
        localX: Float,
        localY: Float,
        localZ: Float,
        steerDeg: Float,
        spinDeg: Float,
    ) {
        wheelMat.set(chassisMat)
            .translate(localX, localY, localZ)
            .rotate(Vector3.Y, steerDeg)
            .rotate(Vector3.Z, spinDeg)
        drawLitMesh(shader, wheelMesh, wheelMat, 1f, 1f, 1f, 0f)
    }

    private fun drawLitMesh(
        shader: ShaderProgram,
        mesh: Mesh,
        worldMat: Matrix4,
        tintR: Float,
        tintG: Float,
        tintB: Float,
        emissive: Float,
    ) {
        mvpMat.set(cam3d.combined).mul(worldMat)
        shader.setUniformMatrix("u_mvp", mvpMat)
        shader.setUniformMatrix("u_model", worldMat)
        shader.setUniformf("u_tint", tintR, tintG, tintB, 1f)
        shader.setUniformf("u_emissive", emissive)
        mesh.render(shader, GL20.GL_TRIANGLES)
    }

    private fun drawUnlitMesh(
        shader: ShaderProgram,
        mesh: Mesh,
        worldMat: Matrix4,
        r: Float,
        g: Float,
        b: Float,
        a: Float,
    ) {
        mvpMat.set(cam3d.combined).mul(worldMat)
        shader.setUniformMatrix("u_mvp", mvpMat)
        shader.setUniformf("u_color", r, g, b, a)
        mesh.render(shader, GL20.GL_TRIANGLES)
    }

    fun dispose() {
        bakedTrackTex?.dispose()
        bakedTrackTex = null
        terrainMesh?.dispose()
        terrainMesh = null
        waterMesh?.dispose()
        waterMesh = null
        guardrailsMesh?.dispose()
        guardrailsMesh = null
        stadiumBowlMesh?.dispose()
        stadiumBowlMesh = null
        stadiumCrowdMesh?.dispose()
        stadiumCrowdMesh = null
        stadiumSponsorWallMesh?.dispose()
        stadiumSponsorWallMesh = null
        for (i in truckChassisMeshes.indices) {
            truckChassisMeshes[i]?.dispose()
            truckChassisMeshes[i] = null
        }
        wheelMesh?.dispose()
        wheelMesh = null
        tireBarrierMesh?.dispose()
        tireBarrierMesh = null
        gantryArchMesh?.dispose()
        gantryArchMesh = null
        bannerArchMesh?.dispose()
        bannerArchMesh = null
        starterBoothMesh?.dispose()
        starterBoothMesh = null
        cashPickupMesh?.dispose()
        cashPickupMesh = null
        nitroPickupMesh?.dispose()
        nitroPickupMesh = null
        shadowDiscMesh?.dispose()
        shadowDiscMesh = null
        quadBatchMesh?.dispose()
        quadBatchMesh = null
        terrainShader?.dispose()
        terrainShader = null
        modelShader?.dispose()
        modelShader = null
        texturedWallShader?.dispose()
        texturedWallShader = null
        unlitShader?.dispose()
        unlitShader = null
        batchShader?.dispose()
        batchShader = null
        shadersCompiled = false
    }

    companion object {
        private const val MAX_BATCH_QUADS = 620
        private val SIDE_SIGNS = floatArrayOf(-1f, 1f)

        // Evaluates daylight sun / dual night floodlights + optional 4 dynamic truck headlights per vertex
        private const val TERRAIN_VERT = """
attribute vec3 a_position;
attribute vec3 a_normal;
attribute vec2 a_texCoord0;
attribute vec4 a_color;

uniform mat4 u_projView;
uniform vec3 u_camPos;
uniform vec3 u_floodColor;
uniform vec3 u_ambientColor;
uniform float u_dayFactor;
uniform float u_headlightStrength;
uniform vec3 u_lightPos[4];
uniform vec3 u_lightDir[4];

varying vec2 v_texCoord;
varying vec3 v_light;
varying vec3 v_specColor;
varying float v_texMask;
varying float v_grain;
varying float v_dayFactor;

void main() {
    vec3 N = normalize(a_normal);
    vec3 L1 = normalize(vec3(-0.46, 0.78, -0.42));
    vec3 L2 = normalize(vec3(0.46, 0.76, -0.44));
    vec3 Lsun = normalize(vec3(-0.32, 0.88, 0.34));
    float nightDiffuse = max(dot(N, L1), 0.0) * 0.62 + max(dot(N, L2), 0.0) * 0.52;
    float dayDiffuse = max(dot(N, Lsun), 0.0) * 0.78 + max(dot(N, L2), 0.0) * 0.16;
    float diffuse = mix(nightDiffuse, dayDiffuse, u_dayFactor);

    vec3 ambient = u_ambientColor * (0.65 + 0.35 * N.y);
    float keyScale = mix(0.96, 0.90, u_dayFactor);
    vec3 totalLight = (ambient + u_floodColor * diffuse * keyScale) * a_color.b;

    // 4 Dynamic 3D truck headlight cones evaluated cleanly at each terrain vertex (nighttime only)
    vec3 headLight = vec3(0.0);
    if (u_headlightStrength > 0.001) {
        for (int i = 0; i < 4; i++) {
            vec3 toVert = a_position - u_lightPos[i];
            float d2 = dot(toVert, toVert);
            if (d2 < 18225.0) {
                float invD = inversesqrt(max(d2, 1.0));
                vec3 dir = toVert * invD;
                float cone = dot(dir, normalize(u_lightDir[i]));
                float spot = smoothstep(0.66, 0.93, cone);
                float atten = 1.0 - smoothstep(14.0, 135.0, d2 * invD);
                headLight += vec3(1.0, 0.93, 0.72) * (spot * atten * 0.38 * u_headlightStrength);
            }
        }
    }
    v_light = totalLight + headLight;

    // Wet specular glint on mud bogs & water pools
    float wetness = a_color.r;
    if (wetness > 0.25) {
        vec3 V = normalize(u_camPos - a_position);
        vec3 H1 = normalize(mix(L1, Lsun, u_dayFactor) + V);
        vec3 H2 = normalize(L2 + V);
        float s = pow(max(dot(N, H1), 0.0), 18.0) + pow(max(dot(N, H2), 0.0), 18.0) * mix(1.0, 0.35, u_dayFactor);
        v_specColor = u_floodColor * (s * wetness * 0.38);
    } else {
        v_specColor = vec3(0.0);
    }

    v_texCoord = a_texCoord0;
    v_texMask = a_color.g;
    v_grain = sin(a_position.x * 0.28) * cos(a_position.z * 0.28);
    v_dayFactor = u_dayFactor;
    gl_Position = u_projView * vec4(a_position, 1.0);
}
"""

        // Ultra-lean terrain fragment shader (just 1 texture fetch + multiply, zero shared uniforms with vert!)
        private const val TERRAIN_FRAG = """
#ifdef GL_ES
precision mediump float;
#endif

varying vec2 v_texCoord;
varying vec3 v_light;
varying vec3 v_specColor;
varying float v_texMask;
varying float v_grain;
varying float v_dayFactor;

uniform sampler2D u_texture;

void main() {
    vec3 nightEarth = vec3(0.24, 0.135, 0.088);
    vec3 dayEarth = vec3(0.40, 0.255, 0.165);
    vec3 darkEarth = mix(nightEarth, dayEarth, v_dayFactor) + vec3(0.018, 0.011, 0.008) * v_grain;
    vec4 tex = texture2D(u_texture, v_texCoord);
    vec3 albedo = mix(darkEarth, tex.rgb, tex.a * v_texMask);
    vec3 lit = albedo * v_light + v_specColor;
    gl_FragColor = vec4(lit, 1.0);
}
"""

        private const val MODEL_VERT = """
attribute vec3 a_position;
attribute vec3 a_normal;
attribute vec4 a_color;

uniform mat4 u_mvp;
uniform mat4 u_model;
uniform vec3 u_camPos;
uniform vec3 u_floodColor;
uniform vec3 u_ambientColor;
uniform float u_dayFactor;
uniform vec4 u_tint;
uniform float u_emissive;

varying vec3 v_litColor;

void main() {
    vec4 wp = u_model * vec4(a_position, 1.0);
    vec3 N = normalize(mat3(u_model) * a_normal);
    vec3 V = normalize(u_camPos - wp.xyz);

    vec3 L1 = normalize(vec3(-0.42, 0.80, 0.38));
    vec3 L2 = normalize(vec3(0.45, 0.75, -0.45));
    float d1 = max(dot(N, L1), 0.0);
    float d2 = max(dot(N, L2), 0.0);

    vec3 base = a_color.rgb * u_tint.rgb;
    vec3 nightAmbient = mix(vec3(0.20, 0.24, 0.36), vec3(0.40, 0.43, 0.50), N.y * 0.5 + 0.5);
    vec3 dayAmbient = mix(u_ambientColor * 0.90, u_ambientColor * 1.24, N.y * 0.5 + 0.5);
    vec3 ambient = mix(nightAmbient, dayAmbient, u_dayFactor);
    float diffScale = mix(1.0, 0.72, u_dayFactor);
    vec3 lit = base * (ambient + u_floodColor * (d1 * 0.68 + d2 * 0.45) * diffScale);

    float rim = pow(clamp(1.0 - dot(N, V), 0.0, 1.0), 2.5);
    float rimScale = mix(0.24, 0.12, u_dayFactor);
    v_litColor = lit + u_floodColor * rim * rimScale + base * u_emissive;
    gl_Position = u_mvp * vec4(a_position, 1.0);
}
"""

        private const val MODEL_FRAG = """
#ifdef GL_ES
precision mediump float;
#endif

varying vec3 v_litColor;

void main() {
    gl_FragColor = vec4(v_litColor, 1.0);
}
"""

        private const val TEX_WALL_VERT = """
attribute vec3 a_position;
attribute vec3 a_normal;
attribute vec2 a_texCoord0;

uniform mat4 u_projView;
uniform vec3 u_floodColor;
uniform vec3 u_ambientColor;
uniform float u_dayFactor;
uniform float u_brightness;

varying vec2 v_texCoord;
varying vec3 v_shade;

void main() {
    vec3 N = normalize(a_normal);
    vec3 L1 = normalize(vec3(-0.35, 0.85, 0.40));
    vec3 L2 = normalize(vec3(0.35, 0.85, 0.40));
    float diff = max(dot(N, L1), 0.0) * 0.55 + max(dot(N, L2), 0.0) * 0.55;
    float minHeightShade = mix(0.55, 0.92, u_dayFactor);
    float heightShade = clamp(1.05 - (a_position.y / 210.0), minHeightShade, 1.05);
    vec3 wallAmbient = mix(vec3(0.36, 0.40, 0.52), u_ambientColor * 1.40, u_dayFactor);
    v_shade = (wallAmbient + u_floodColor * diff * mix(0.72, 0.60, u_dayFactor)) * heightShade * u_brightness;
    v_texCoord = a_texCoord0;
    gl_Position = u_projView * vec4(a_position, 1.0);
}
"""

        private const val TEX_WALL_FRAG = """
#ifdef GL_ES
precision mediump float;
#endif

varying vec2 v_texCoord;
varying vec3 v_shade;

uniform sampler2D u_texture;

void main() {
    vec3 tex = texture2D(u_texture, v_texCoord).rgb;
    gl_FragColor = vec4(tex * v_shade, 1.0);
}
"""

        private const val UNLIT_VERT = """
attribute vec3 a_position;
attribute vec3 a_normal;
attribute vec4 a_color;

uniform mat4 u_mvp;
uniform vec4 u_color;

varying vec4 v_color;

void main() {
    v_color = a_color * u_color;
    gl_Position = u_mvp * vec4(a_position, 1.0);
}
"""

        private const val UNLIT_FRAG = """
#ifdef GL_ES
precision mediump float;
#endif

varying vec4 v_color;

void main() {
    gl_FragColor = v_color;
}
"""

        private const val BATCH_VERT = """
attribute vec3 a_position;
attribute vec4 a_color;

uniform mat4 u_projView;

varying vec4 v_color;

void main() {
    v_color = a_color;
    gl_Position = u_projView * vec4(a_position, 1.0);
}
"""

        private const val BATCH_FRAG = """
#ifdef GL_ES
precision mediump float;
#endif

varying vec4 v_color;

void main() {
    gl_FragColor = v_color;
}
"""
    }
}
