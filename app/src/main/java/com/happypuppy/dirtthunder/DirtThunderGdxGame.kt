package com.happypuppy.dirtthunder

import com.badlogic.gdx.ApplicationAdapter
import com.badlogic.gdx.Gdx
import com.badlogic.gdx.Input
import com.badlogic.gdx.InputProcessor
import com.badlogic.gdx.graphics.GL20
import com.badlogic.gdx.graphics.OrthographicCamera
import com.badlogic.gdx.graphics.Texture
import com.badlogic.gdx.graphics.g2d.BitmapFont
import com.badlogic.gdx.graphics.g2d.SpriteBatch
import com.badlogic.gdx.graphics.glutils.ShapeRenderer
import com.badlogic.gdx.math.Vector3
import com.badlogic.gdx.utils.viewport.ExtendViewport
import com.happypuppy.dirtthunder.audio.DirtAudioController
import com.happypuppy.dirtthunder.audio.MusicTrack
import com.happypuppy.dirtthunder.data.SaveRepository
import com.happypuppy.dirtthunder.input.TouchControlController
import com.happypuppy.dirtthunder.render.DirtSprites
import com.happypuppy.dirtthunder.render.GameFonts
import com.happypuppy.dirtthunder.render.GameUiPalette
import com.happypuppy.dirtthunder.render.GameUiPrimitives
import com.happypuppy.dirtthunder.render.ParticleKind
import com.happypuppy.dirtthunder.render.ParticlePool
import com.happypuppy.dirtthunder.render.RaceRenderer
import com.happypuppy.dirtthunder.render.RaceRenderer3D
import com.happypuppy.dirtthunder.render.StadiumPostFx
import com.happypuppy.dirtthunder.sim.GameMode
import com.happypuppy.dirtthunder.sim.GamePhase
import com.happypuppy.dirtthunder.sim.PickupType
import com.happypuppy.dirtthunder.sim.RaceEngine
import com.happypuppy.dirtthunder.sim.RaceEventGate
import com.happypuppy.dirtthunder.sim.RaceEventListener
import com.happypuppy.dirtthunder.sim.SpeedShop
import com.happypuppy.dirtthunder.sim.SteeringMode
import com.happypuppy.dirtthunder.sim.TruckState
import com.happypuppy.dirtthunder.sim.Tuning
import com.happypuppy.dirtthunder.sim.UpgradeStat
import com.happypuppy.dirtthunder.ui.DirtUiControls
import com.happypuppy.dirtthunder.ui.HudRenderer
import com.happypuppy.dirtthunder.ui.ModalReturnTracker
import com.happypuppy.dirtthunder.ui.OverlayRenderer
import com.happypuppy.dirtthunder.ui.StartupSplashController
import kotlin.math.cos
import kotlin.math.sin

class DirtThunderGdxGame(
    private val bridge: PlatformBridge = PlatformBridge(),
) : ApplicationAdapter(), InputProcessor, RaceEventListener {

    private lateinit var camera: OrthographicCamera
    private lateinit var viewport: ExtendViewport
    private lateinit var batch: SpriteBatch
    private lateinit var shapes: ShapeRenderer
    private lateinit var font: BitmapFont
    private lateinit var gameFonts: GameFonts

    private val sprites = DirtSprites()
    private val particles = ParticlePool()
    private val audio = DirtAudioController()
    private val save = SaveRepository()
    private val touchControls = TouchControlController()
    private val splash = StartupSplashController()
    private val postFx = StadiumPostFx()

    private lateinit var engine: RaceEngine
    private lateinit var raceRenderer: RaceRenderer
    private lateinit var raceRenderer3D: RaceRenderer3D
    private lateinit var hudRenderer: HudRenderer
    private lateinit var overlayRenderer: OverlayRenderer

    private var phase: GamePhase = GamePhase.INTRO
    private val modalReturns = ModalReturnTracker()
    private var selectedQuickTrack: Int = 0
    private var quickReversed: Boolean = false
    private var confirmResetVisible: Boolean = false

    private val attractAmbientParticles = object : RaceEventListener {
        override fun onLand(truck: TruckState, hardLanding: Boolean) {
            particles.spawnBurst(ParticleKind.DUST, truck.x, truck.y, 0f, 0f, if (hardLanding) 10 else 5)
        }

        override fun onMudSplash(truck: TruckState) {
            particles.spawnBurst(ParticleKind.MUD, truck.x, truck.y, -truck.vx * 0.25f, -truck.vy * 0.25f, 7)
        }

        override fun onWaterSplash(truck: TruckState) {
            particles.spawnBurst(ParticleKind.WATER, truck.x, truck.y, -truck.vx * 0.25f, -truck.vy * 0.25f, 8)
        }

        override fun onTruckBump(x: Float, y: Float, intensity: Float, involvesPlayer: Boolean) {
            particles.spawnBurst(ParticleKind.SPARK, x, y, 0f, 0f, 8)
        }

        override fun onTireBounce(x: Float, y: Float, involvesPlayer: Boolean) {
            particles.spawnBurst(ParticleKind.SPARK, x, y, 0f, 0f, 4)
        }
    }

    private val scratchTouch = Vector3()
    private val scratchInsetsPx = FloatArray(4)
    private var lastInsetScreenW = -1
    private var lastInsetScreenH = -1
    private var lastInsetTop = -1f
    private var lastInsetBottom = -1f
    private var lastInsetLeft = -1f
    private var lastInsetRight = -1f
    private var lastSteeringMode: SteeringMode? = null
    private var worldTopInset = 0f
    private var worldBottomInset = 0f
    private var worldLeftInset = 0f
    private var worldRightInset = 0f

    private var shakeTime = 0f
    private var shakeIntensity = 0f
    private var firstFrameNotified = false
    private var fpsLogTimer = 0f

    val shouldInterceptSystemBack: Boolean
        get() = phase != GamePhase.TITLE && phase != GamePhase.INTRO

    override fun create() {
        camera = OrthographicCamera()
        viewport = ExtendViewport(Tuning.WORLD_W, Tuning.WORLD_H, camera)
        viewport.apply(true)
        camera.position.set(Tuning.WORLD_W * 0.5f, Tuning.WORLD_H * 0.5f, 0f)
        camera.update()

        batch = SpriteBatch()
        shapes = ShapeRenderer()
        font = BitmapFont().apply {
            region.texture.setFilter(Texture.TextureFilter.Linear, Texture.TextureFilter.Linear)
            // Keep dynamic HUD numbers tabular so digits never jitter horizontally
            setFixedWidthGlyphs("0123456789$:.-/K+x")
            setUseIntegerPositions(false)
        }
        gameFonts = GameFonts(font).apply { load() }
        GameUiPrimitives.activeFonts = gameFonts

        sprites.load()
        audio.load()

        engine = RaceEngine()
        engine.eventListener = RaceEventGate(
            isAttractMode = { engine.mode == GameMode.ATTRACT },
            activeFeedback = this,
            ambientParticles = attractAmbientParticles,
        )
        save.loadAll(engine.championship, bridge.systemReducedMotionProvider())
        audio.soundEnabled = save.settings.soundEnabled
        audio.musicEnabled = save.settings.musicEnabled

        raceRenderer = RaceRenderer(sprites, particles)
        raceRenderer3D = RaceRenderer3D(sprites, particles).apply { init() }
        hudRenderer = HudRenderer(sprites)
        overlayRenderer = OverlayRenderer(sprites, bridge)
        postFx.init(Gdx.graphics.backBufferWidth, Gdx.graphics.backBufferHeight)

        engine.startAttractRace(0)
        if (raceRenderer3D.isReady) {
            raceRenderer3D.ensureTrackMesh(engine.track)
        } else {
            raceRenderer.ensureTrackTexture(engine.track)
        }

        Gdx.input.inputProcessor = this
        Gdx.input.setCatchKey(Input.Keys.BACK, true)
    }

    override fun resize(width: Int, height: Int) {
        viewport.update(width, height, true)
        camera.position.set(Tuning.WORLD_W * 0.5f, Tuning.WORLD_H * 0.5f, 0f)
        camera.update()
        postFx.resize(Gdx.graphics.backBufferWidth, Gdx.graphics.backBufferHeight)
        refreshSafeInsets()
    }

    private fun refreshSafeInsets() {
        val screenWInt = Gdx.graphics.width.coerceAtLeast(1)
        val screenHInt = Gdx.graphics.height.coerceAtLeast(1)
        bridge.safeInsetsPxReader(scratchInsetsPx)
        val activeSteeringMode = save.settings.steeringMode
        if (screenWInt == lastInsetScreenW &&
            screenHInt == lastInsetScreenH &&
            scratchInsetsPx[0] == lastInsetTop &&
            scratchInsetsPx[1] == lastInsetBottom &&
            scratchInsetsPx[2] == lastInsetLeft &&
            scratchInsetsPx[3] == lastInsetRight &&
            activeSteeringMode == lastSteeringMode
        ) {
            return
        }
        lastInsetScreenW = screenWInt
        lastInsetScreenH = screenHInt
        lastInsetTop = scratchInsetsPx[0]
        lastInsetBottom = scratchInsetsPx[1]
        lastInsetLeft = scratchInsetsPx[2]
        lastInsetRight = scratchInsetsPx[3]
        lastSteeringMode = activeSteeringMode

        val screenW = screenWInt.toFloat()
        val screenH = screenHInt.toFloat()
        val scaleX = viewport.worldWidth / screenW
        val scaleY = viewport.worldHeight / screenH
        worldTopInset = (scratchInsetsPx[0] * scaleY).coerceIn(0f, 44f)
        worldBottomInset = (scratchInsetsPx[1] * scaleY).coerceIn(0f, 36f)
        worldLeftInset = (scratchInsetsPx[2] * scaleX).coerceIn(0f, 56f)
        worldRightInset = (scratchInsetsPx[3] * scaleX).coerceIn(0f, 56f)

        val leftX = camera.position.x - viewport.worldWidth * 0.5f
        val rightX = camera.position.x + viewport.worldWidth * 0.5f
        val bottomY = camera.position.y - viewport.worldHeight * 0.5f
        val topY = camera.position.y + viewport.worldHeight * 0.5f

        touchControls.updateLayout(worldLeftInset, worldRightInset, worldBottomInset, leftX, rightX, bottomY, activeSteeringMode)
        hudRenderer.updateLayout(leftX, rightX, topY, worldLeftInset, worldRightInset, worldTopInset)
    }

    override fun render() {
        val rawDt = Gdx.graphics.deltaTime.coerceIn(0f, Tuning.MAX_DT)
        if (BuildConfig.DEBUG) {
            fpsLogTimer += rawDt
            if (fpsLogTimer >= 2.5f) {
                fpsLogTimer = 0f
                Gdx.app?.log("DirtThunderFPS", "fps=${Gdx.graphics.framesPerSecond} dtMs=${(Gdx.graphics.deltaTime * 1000f).toInt()} postFx=${postFx.isReady}")
            }
        }
        refreshSafeInsets()

        // Step active phase
        when (phase) {
            GamePhase.INTRO -> {
                splash.step(rawDt, save.settings.reducedMotion)
                engine.update(rawDt)
                updateArenaVisuals(rawDt, isRacing = true)
                if (!splash.isActive) {
                    enterPhase(GamePhase.TITLE)
                }
            }
            GamePhase.TITLE, GamePhase.QUICK_RACE_SELECT, GamePhase.ABOUT -> {
                engine.update(rawDt)
                updateArenaVisuals(rawDt, isRacing = true)
            }
            GamePhase.COUNTDOWN, GamePhase.RACING -> {
                touchControls.pollKeyboard(save.settings.steeringMode)
                if (Gdx.input.isKeyJustPressed(Input.Keys.ESCAPE) || Gdx.input.isKeyJustPressed(Input.Keys.P)) {
                    enterPhase(GamePhase.PAUSED)
                } else {
                    engine.playerSteerInput = touchControls.steeringOutput
                    engine.playerBrakeHeld = touchControls.brakeHeld
                    if (touchControls.consumeNitroTrigger()) {
                        engine.playerNitroTrigger = true
                    }
                    engine.update(rawDt)
                    if (phase == GamePhase.COUNTDOWN && !engine.isCountdownActive) {
                        phase = GamePhase.RACING
                    }
                    updateArenaVisuals(rawDt, isRacing = !engine.isCountdownActive)

                    val pt = engine.playerTruck
                    val speedRatio = pt.speed() / Tuning.TOP_SPEED_BY_LEVEL[pt.upgrades.topSpeed]
                    audio.updateEngineLoop(
                        active = !engine.isCountdownActive && !engine.isHeatComplete,
                        speedRatio = speedRatio,
                        nitroActive = pt.isNitroActive,
                    )
                }
            }
            else -> {
                audio.stopEngineLoop()
            }
        }

        // Screen shake camera offset (honors reducedMotion)
        var shakeOffX = 0f
        var shakeOffY = 0f
        if (shakeTime > 0f && !save.settings.reducedMotion) {
            shakeTime = (shakeTime - rawDt).coerceAtLeast(0f)
            val mag = shakeIntensity * (shakeTime / 0.25f).coerceIn(0f, 1f)
            shakeOffX = sin((shakeTime * 95f).toDouble()).toFloat() * mag
            shakeOffY = cos((shakeTime * 110f).toDouble()).toFloat() * mag
        }

        val showArena = phase != GamePhase.INTRO || splash.isRevealingUnderlying
        if (showArena) {
            ensureActiveTrackRendered()
            val activeMood = if (raceRenderer3D.isReady) raceRenderer3D.currentMood else raceRenderer.currentMood
            Gdx.gl.glClearColor(activeMood.skyClearR, activeMood.skyClearG, activeMood.skyClearB, 1f)
        } else {
            Gdx.gl.glClearColor(GameUiPalette.BG_CANVAS.r, GameUiPalette.BG_CANVAS.g, GameUiPalette.BG_CANVAS.b, 1f)
        }
        Gdx.gl.glClear(GL20.GL_COLOR_BUFFER_BIT or GL20.GL_DEPTH_BUFFER_BIT)

        val baseCamX = Tuning.WORLD_W * 0.5f
        val baseCamY = Tuning.WORLD_H * 0.5f
        val leftX = baseCamX - viewport.worldWidth * 0.5f
        val rightX = baseCamX + viewport.worldWidth * 0.5f
        val bottomY = baseCamY - viewport.worldHeight * 0.5f
        val topY = baseCamY + viewport.worldHeight * 0.5f

        val backW = Gdx.graphics.backBufferWidth.coerceAtLeast(1)
        val backH = Gdx.graphics.backBufferHeight.coerceAtLeast(1)

        if (showArena) {
            if (raceRenderer3D.isReady) {
                postFx.ensureFbos(backW, backH)
                raceRenderer3D.updateCamera(backW, backH, shakeOffX, shakeOffY)
                if (postFx.isReady) {
                    postFx.beginScene(raceRenderer3D.currentMood)
                    raceRenderer3D.renderScene3D(engine, save.settings.reducedMotion)
                    postFx.endScene()

                    postFx.beginEmissive()
                    raceRenderer3D.renderEmissive3D(engine, save.settings.reducedMotion)
                    postFx.endEmissive()

                    postFx.compositeToScreen(
                        mood = raceRenderer3D.currentMood,
                        animTime = raceRenderer3D.animationTime,
                        nitroKick = raceRenderer3D.nitroVisualKick,
                        reducedMotion = save.settings.reducedMotion,
                        screenWidth = backW,
                        screenHeight = backH,
                    )
                } else {
                    raceRenderer3D.renderScene3D(engine, save.settings.reducedMotion)
                    raceRenderer3D.renderEmissive3D(engine, save.settings.reducedMotion)
                }
                viewport.apply()
                camera.position.set(baseCamX, baseCamY, 0f)
                camera.update()
                batch.projectionMatrix = camera.combined
                shapes.projectionMatrix = camera.combined
                raceRenderer3D.renderProjectedPopups(
                    batch = batch,
                    font = font,
                    track = engine.track,
                    uiLeftX = leftX,
                    uiBottomY = bottomY,
                    uiViewW = viewport.worldWidth,
                    uiViewH = viewport.worldHeight,
                    screenW = backW,
                    screenH = backH,
                )
            } else {
                // 2D fallback path if 3D shaders are unavailable
                camera.position.set(baseCamX + shakeOffX, baseCamY + shakeOffY, 0f)
                camera.update()
                batch.projectionMatrix = camera.combined
                shapes.projectionMatrix = camera.combined
                raceRenderer.renderArenaScene(
                    batch = batch,
                    shapes = shapes,
                    engine = engine,
                    leftX = leftX,
                    bottomY = bottomY,
                    viewW = viewport.worldWidth,
                    viewH = viewport.worldHeight,
                    reducedMotion = save.settings.reducedMotion,
                    usingPostFx = false,
                )
                raceRenderer.renderPopups(batch, font)
            }
        }

        // UI camera (zero shake)
        camera.position.set(baseCamX, baseCamY, 0f)
        camera.update()
        batch.projectionMatrix = camera.combined
        shapes.projectionMatrix = camera.combined

        if (phase == GamePhase.COUNTDOWN || phase == GamePhase.RACING || phase == GamePhase.PAUSED) {
            hudRenderer.render(
                batch = batch,
                shapes = shapes,
                font = font,
                engine = engine,
                controls = touchControls,
                steeringMode = save.settings.steeringMode,
                muted = !save.settings.soundEnabled && !save.settings.musicEnabled,
                reducedMotion = save.settings.reducedMotion,
                worldLeft = leftX,
                worldRight = rightX,
                worldTop = topY,
                leftInset = worldLeftInset,
                topInset = worldTopInset,
                dt = rawDt,
            )
        }

        if (phase == GamePhase.INTRO) {
            overlayRenderer.renderIntro(batch, shapes, font, splash, leftX, bottomY, viewport.worldWidth, viewport.worldHeight)
        } else if (phase != GamePhase.COUNTDOWN && phase != GamePhase.RACING) {
            overlayRenderer.renderOverlay(
                phase = phase,
                batch = batch,
                shapes = shapes,
                font = font,
                engine = engine,
                save = save,
                selectedQuickTrack = selectedQuickTrack,
                quickReversed = quickReversed,
                confirmResetVisible = confirmResetVisible,
                leftX = leftX,
                bottomY = bottomY,
                viewW = viewport.worldWidth,
                viewH = viewport.worldHeight,
            )
        }

        if (!firstFrameNotified) {
            firstFrameNotified = true
            bridge.onFirstFrameRendered()
        }
    }

    private fun enterPhase(next: GamePhase) {
        phase = next
        touchControls.reset()
        confirmResetVisible = false
        when (next) {
            GamePhase.TITLE -> {
                audio.stopEngineLoop()
                if (engine.mode != GameMode.ATTRACT) {
                    engine.startAttractRace(0)
                    ensureActiveTrackRendered()
                }
                audio.playMusic(MusicTrack.TITLE)
            }
            GamePhase.COUNTDOWN -> {
                particles.clear()
                ensureActiveTrackRendered()
                val trackInLoop = engine.heatIndex % Tuning.TRACK_COUNT
                audio.playMusic(if (trackInLoop < 4) MusicTrack.RACE_A else MusicTrack.RACE_B)
            }
            GamePhase.PAUSED -> {
                audio.stopEngineLoop()
            }
            GamePhase.HEAT_RESULT, GamePhase.SPEED_SHOP, GamePhase.CHAMPIONSHIP_WIN -> {
                audio.stopEngineLoop()
                audio.playMusic(MusicTrack.SHOP)
            }
            else -> Unit
        }
    }

    fun handleSystemBack() {
        when (phase) {
            GamePhase.INTRO -> {
                splash.skip()
                enterPhase(GamePhase.TITLE)
            }
            GamePhase.COUNTDOWN, GamePhase.RACING -> enterPhase(GamePhase.PAUSED)
            GamePhase.PAUSED -> phase = if (engine.isCountdownActive) GamePhase.COUNTDOWN else GamePhase.RACING
            GamePhase.SETTINGS -> {
                if (confirmResetVisible) {
                    confirmResetVisible = false
                } else {
                    phase = modalReturns.closeSettings()
                }
            }
            GamePhase.ABOUT -> phase = modalReturns.closeAbout()
            GamePhase.QUICK_RACE_SELECT, GamePhase.SPEED_SHOP, GamePhase.CHAMPIONSHIP_WIN -> enterPhase(GamePhase.TITLE)
            GamePhase.HEAT_RESULT -> enterPhase(GamePhase.TITLE)
            GamePhase.TITLE -> bridge.onExitApp()
        }
    }

    override fun pause() {
        if (phase == GamePhase.RACING || phase == GamePhase.COUNTDOWN) {
            enterPhase(GamePhase.PAUSED)
        }
        postFx.releaseFbos()
        audio.pauseAll()
    }

    override fun resume() {
        raceRenderer3D.invalidateTrackTextureIfLost()
        raceRenderer.invalidateTrackTextureIfLost()
        audio.resumeMusicIfAllowed()
    }

    // --- RaceEventListener ---
    override fun onCountdownTick(number: Int) {
        audio.playCountdown(number)
        if (save.settings.hapticsEnabled) bridge.hapticDriver.lightTap()
    }

    override fun onRaceGo() {
        audio.playRaceGo()
        particles.spawnPopup("GO!", 480f, 290f, GameUiPalette.ACCENT_SUCCESS)
        if (save.settings.hapticsEnabled) bridge.hapticDriver.boostPulse()
    }

    override fun onNitroBoost(truck: TruckState) {
        audio.playNitro(truck.isPlayer)
        if (truck.isPlayer) {
            triggerShake(4.5f, 0.18f)
            if (save.settings.hapticsEnabled) bridge.hapticDriver.boostPulse()
        }
    }

    override fun onJumpLaunch(truck: TruckState) {
        audio.playJump(truck.isPlayer)
        if (truck.isPlayer) {
            particles.spawnPopup("BIG AIR!", truck.x, truck.y + 26f, GameUiPalette.ACCENT_PRIMARY)
            if (save.settings.hapticsEnabled) bridge.hapticDriver.lightTap()
        }
    }

    override fun onLand(truck: TruckState, hardLanding: Boolean) {
        audio.playLand(hardLanding, truck.isPlayer)
        particles.spawnBurst(ParticleKind.DUST, truck.x, truck.y, 0f, 0f, if (hardLanding) 10 else 5)
        if (truck.isPlayer && hardLanding) {
            triggerShake(5.5f, 0.20f)
            if (save.settings.hapticsEnabled) bridge.hapticDriver.impact(0.7f)
        }
    }

    override fun onMudSplash(truck: TruckState) {
        audio.playMud(truck.isPlayer)
        particles.spawnBurst(ParticleKind.MUD, truck.x, truck.y, -truck.vx * 0.25f, -truck.vy * 0.25f, 7)
    }

    override fun onWaterSplash(truck: TruckState) {
        audio.playWater(truck.isPlayer)
        particles.spawnBurst(ParticleKind.WATER, truck.x, truck.y, -truck.vx * 0.25f, -truck.vy * 0.25f, 8)
    }

    override fun onTruckBump(x: Float, y: Float, intensity: Float, involvesPlayer: Boolean) {
        audio.playBump(intensity, involvesPlayer)
        particles.spawnBurst(ParticleKind.SPARK, x, y, 0f, 0f, 8)
        if (involvesPlayer) {
            triggerShake(3.8f * intensity, 0.15f)
            if (save.settings.hapticsEnabled) bridge.hapticDriver.impact(intensity * 0.65f)
        }
    }

    override fun onTireBounce(x: Float, y: Float, involvesPlayer: Boolean) {
        audio.playTireBounce(involvesPlayer)
        particles.spawnBurst(ParticleKind.SPARK, x, y, 0f, 0f, 4)
        if (involvesPlayer && save.settings.hapticsEnabled) {
            bridge.hapticDriver.lightTap()
        }
    }

    override fun onPickupCollected(truck: TruckState, type: PickupType, x: Float, y: Float) {
        if (!truck.isPlayer) return
        when (type) {
            PickupType.CASH -> {
                audio.playPickupCash()
                particles.spawnPopup("+${SpeedShop.formatCash(Tuning.PICKUP_CASH_VALUE)}", x, y + 14f, GameUiPalette.ACCENT_GOLD)
            }
            PickupType.NITRO -> {
                audio.playPickupNitro()
                particles.spawnPopup("+NITRO", x, y + 14f, GameUiPalette.ACCENT_PRIMARY)
            }
        }
        if (save.settings.hapticsEnabled) bridge.hapticDriver.lightTap()
    }

    override fun onLapComplete(truck: TruckState, newLap: Int, isFinalLap: Boolean) {
        if (!truck.isPlayer) return
        audio.playLap(isFinalLap)
        val txt = if (isFinalLap) "FINAL LAP!" else "LAP $newLap/${Tuning.LAPS_PER_HEAT}"
        particles.spawnPopup(txt, 480f, 340f, if (isFinalLap) GameUiPalette.ACCENT_GOLD else GameUiPalette.ACCENT_PRIMARY)
    }

    override fun onHeatFinished(playerPosition: Int, payout: Int, points: Int) {
        audio.playFinish()
        val bestLap = engine.playerTruck.bestLapTime
        if (bestLap < Float.MAX_VALUE * 0.5f) {
            save.recordBestLap(engine.track.definition.index, bestLap)
        }
        enterPhase(GamePhase.HEAT_RESULT)
    }

    private fun triggerShake(intensity: Float, duration: Float) {
        if (save.settings.reducedMotion) return
        if (intensity >= shakeIntensity || shakeTime <= 0f) {
            shakeIntensity = intensity
            shakeTime = duration
        }
    }

    // --- InputProcessor (strict overlay input isolation!) ---
    private fun unprojectTouch(screenX: Int, screenY: Int) {
        scratchTouch.set(screenX.toFloat(), screenY.toFloat(), 0f)
        viewport.unproject(scratchTouch)
    }

    override fun touchDown(screenX: Int, screenY: Int, pointer: Int, button: Int): Boolean {
        unprojectTouch(screenX, screenY)
        val wx = scratchTouch.x
        val wy = scratchTouch.y

        if (phase == GamePhase.INTRO) {
            splash.skip()
            enterPhase(GamePhase.TITLE)
            return true
        }

        if (phase == GamePhase.COUNTDOWN || phase == GamePhase.RACING) {
            // Check top-right Tier 1 HUD buttons first
            for (ctrl in hudRenderer.hudControls) {
                if (ctrl.rect.contains(wx, wy)) {
                    when (ctrl.id) {
                        "hud_pause" -> {
                            tapHaptic()
                            enterPhase(GamePhase.PAUSED)
                            return true
                        }
                        "hud_mute" -> {
                            tapHaptic()
                            val allMuted = !save.settings.soundEnabled && !save.settings.musicEnabled
                            save.settings.soundEnabled = allMuted
                            save.settings.musicEnabled = allMuted
                            audio.soundEnabled = allMuted
                            audio.musicEnabled = allMuted
                            save.saveSettings()
                            return true
                        }
                    }
                }
            }
            return touchControls.onTouchDown(wx, wy, pointer, save.settings.steeringMode)
        }

        // Modal overlays consume ALL pointer events (zero touch passthrough!)
        if (pointer != 0) return true
        handleModalTap(wx, wy)
        return true
    }

    override fun touchDragged(screenX: Int, screenY: Int, pointer: Int): Boolean {
        if (phase != GamePhase.COUNTDOWN && phase != GamePhase.RACING) return true
        unprojectTouch(screenX, screenY)
        touchControls.onTouchDragged(scratchTouch.x, scratchTouch.y, pointer, save.settings.steeringMode)
        return true
    }

    override fun touchUp(screenX: Int, screenY: Int, pointer: Int, button: Int): Boolean {
        touchControls.onTouchUp(pointer, save.settings.steeringMode)
        return true
    }

    override fun touchCancelled(screenX: Int, screenY: Int, pointer: Int, button: Int): Boolean {
        touchControls.onTouchUp(pointer, save.settings.steeringMode)
        return true
    }

    private fun handleModalTap(wx: Float, wy: Float) {
        when (phase) {
            GamePhase.TITLE -> {
                for (c in DirtUiControls.titleControls()) {
                    if (!c.rect.contains(wx, wy)) continue
                    tapHaptic()
                    when (c.id) {
                        "title_championship" -> {
                            if (!engine.championship.active) {
                                engine.championship.resetNewChampionship()
                                save.saveChampionship(engine.championship)
                            }
                            engine.startChampionshipHeat(engine.championship.currentHeatIndex)
                            enterPhase(GamePhase.COUNTDOWN)
                        }
                        "title_quick_race", "title_records" -> {
                            selectedQuickTrack = selectedQuickTrack.coerceIn(0, engine.championship.highestTrackUnlocked)
                            enterPhase(GamePhase.QUICK_RACE_SELECT)
                        }
                        "title_settings" -> {
                            enterPhase(modalReturns.openSettings(GamePhase.TITLE))
                        }
                        "title_about" -> {
                            enterPhase(modalReturns.openAbout(GamePhase.TITLE))
                        }
                    }
                    return
                }
            }
            GamePhase.QUICK_RACE_SELECT -> {
                for (c in DirtUiControls.quickRaceControls()) {
                    if (!c.rect.contains(wx, wy)) continue
                    tapHaptic()
                    when {
                        c.id == "quick_close" -> enterPhase(GamePhase.TITLE)
                        c.id == "quick_dir_toggle" -> quickReversed = !quickReversed
                        c.id == "quick_start" -> {
                            engine.startQuickRace(selectedQuickTrack, quickReversed)
                            enterPhase(GamePhase.COUNTDOWN)
                        }
                        c.id.startsWith("quick_track_") -> {
                            val idx = c.id.removePrefix("quick_track_").toInt()
                            if (idx <= engine.championship.highestTrackUnlocked) {
                                selectedQuickTrack = idx
                            }
                        }
                    }
                    return
                }
            }
            GamePhase.PAUSED -> {
                for (c in DirtUiControls.pauseControls()) {
                    if (!c.rect.contains(wx, wy)) continue
                    tapHaptic()
                    when (c.id) {
                        "pause_resume" -> {
                            phase = if (engine.isCountdownActive) GamePhase.COUNTDOWN else GamePhase.RACING
                        }
                        "pause_restart" -> {
                            if (engine.mode == GameMode.CHAMPIONSHIP) {
                                engine.startChampionshipHeat(engine.championship.currentHeatIndex)
                            } else {
                                engine.startQuickRace(selectedQuickTrack, quickReversed)
                            }
                            enterPhase(GamePhase.COUNTDOWN)
                        }
                        "pause_settings" -> {
                            enterPhase(modalReturns.openSettings(GamePhase.PAUSED))
                        }
                        "pause_menu" -> enterPhase(GamePhase.TITLE)
                    }
                    return
                }
            }
            GamePhase.HEAT_RESULT -> {
                for (c in DirtUiControls.heatResultControls()) {
                    if (!c.rect.contains(wx, wy)) continue
                    tapHaptic()
                    when (c.id) {
                        "result_retry" -> {
                            if (engine.mode == GameMode.CHAMPIONSHIP) {
                                engine.startChampionshipHeat(engine.championship.currentHeatIndex)
                            } else {
                                engine.startQuickRace(selectedQuickTrack, quickReversed)
                            }
                            enterPhase(GamePhase.COUNTDOWN)
                        }
                        "result_next" -> {
                            if (engine.mode == GameMode.QUICK_RACE) {
                                enterPhase(GamePhase.QUICK_RACE_SELECT)
                            } else {
                                val hasMore = engine.advanceChampionshipHeat()
                                if (hasMore) {
                                    save.saveChampionship(engine.championship)
                                    enterPhase(GamePhase.SPEED_SHOP)
                                } else {
                                    val pts = engine.championship.totalPoints[0]
                                    if (pts > save.bestChampionshipPoints) save.bestChampionshipPoints = pts
                                    if (engine.championship.playerChampionshipRank() == 1) save.championshipsWon++
                                    save.saveChampionship(engine.championship)
                                    enterPhase(GamePhase.CHAMPIONSHIP_WIN)
                                }
                            }
                        }
                    }
                    return
                }
            }
            GamePhase.SPEED_SHOP -> {
                for (c in DirtUiControls.speedShopControls()) {
                    if (!c.rect.contains(wx, wy)) continue
                    when (c.id) {
                        "shop_speed" -> buyAndSave(UpgradeStat.TOP_SPEED)
                        "shop_accel" -> buyAndSave(UpgradeStat.ACCEL)
                        "shop_tires" -> buyAndSave(UpgradeStat.TIRES)
                        "shop_shocks" -> buyAndSave(UpgradeStat.SHOCKS)
                        "shop_nitro" -> buyAndSave(UpgradeStat.NITRO)
                        "shop_menu" -> {
                            tapHaptic()
                            save.saveChampionship(engine.championship)
                            enterPhase(GamePhase.TITLE)
                        }
                        "shop_next_race" -> {
                            tapHaptic()
                            save.saveChampionship(engine.championship)
                            engine.startChampionshipHeat(engine.championship.currentHeatIndex)
                            enterPhase(GamePhase.COUNTDOWN)
                        }
                    }
                    return
                }
            }
            GamePhase.CHAMPIONSHIP_WIN -> {
                for (c in DirtUiControls.championshipWinControls()) {
                    if (!c.rect.contains(wx, wy)) continue
                    tapHaptic()
                    when (c.id) {
                        "win_new" -> {
                            engine.championship.resetNewChampionship()
                            save.saveChampionship(engine.championship)
                            engine.startChampionshipHeat(0)
                            enterPhase(GamePhase.COUNTDOWN)
                        }
                        "win_menu" -> enterPhase(GamePhase.TITLE)
                    }
                    return
                }
            }
            GamePhase.SETTINGS -> {
                for (c in DirtUiControls.settingsControls(confirmResetVisible)) {
                    if (!c.rect.contains(wx, wy)) continue
                    tapHaptic()
                    when (c.id) {
                        "settings_close" -> {
                            confirmResetVisible = false
                            phase = modalReturns.closeSettings()
                        }
                        "settings_sound" -> {
                            save.settings.soundEnabled = !save.settings.soundEnabled
                            audio.soundEnabled = save.settings.soundEnabled
                            save.saveSettings()
                        }
                        "settings_music" -> {
                            save.settings.musicEnabled = !save.settings.musicEnabled
                            audio.musicEnabled = save.settings.musicEnabled
                            save.saveSettings()
                        }
                        "settings_haptics" -> {
                            save.settings.hapticsEnabled = !save.settings.hapticsEnabled
                            save.saveSettings()
                        }
                        "settings_reduced_motion" -> {
                            save.settings.reducedMotion = !save.settings.reducedMotion
                            save.saveSettings()
                        }
                        "settings_steering" -> {
                            save.settings.steeringMode = if (save.settings.steeringMode == SteeringMode.BUTTONS) {
                                SteeringMode.WHEEL
                            } else {
                                SteeringMode.BUTTONS
                            }
                            save.saveSettings()
                        }
                        "settings_about" -> {
                            phase = modalReturns.openAbout(GamePhase.SETTINGS)
                        }
                        "settings_privacy" -> bridge.onOpenPrivacyPolicy()
                        "settings_rate" -> bridge.onRateApp()
                        "settings_reset" -> confirmResetVisible = true
                        "settings_reset_cancel" -> confirmResetVisible = false
                        "settings_reset_confirm" -> {
                            save.clearAllProgress(engine.championship)
                            confirmResetVisible = false
                            modalReturns.reset()
                            selectedQuickTrack = 0
                            enterPhase(GamePhase.TITLE)
                        }
                    }
                    return
                }
            }
            GamePhase.ABOUT -> {
                for (c in DirtUiControls.aboutControls()) {
                    if (!c.rect.contains(wx, wy)) continue
                    tapHaptic()
                    when (c.id) {
                        "about_close" -> phase = modalReturns.closeAbout()
                        "about_privacy" -> bridge.onOpenPrivacyPolicy()
                        "about_rate" -> bridge.onRateApp()
                    }
                    return
                }
            }
            else -> Unit
        }
    }

    private fun buyAndSave(stat: UpgradeStat) {
        if (engine.buyShopItem(stat)) {
            audio.playShopWrench()
            tapHaptic()
            save.saveChampionship(engine.championship)
        }
    }

    private fun tapHaptic() {
        if (save.settings.hapticsEnabled) bridge.hapticDriver.lightTap()
    }

    override fun keyDown(keycode: Int): Boolean {
        if (keycode == Input.Keys.BACK) {
            handleSystemBack()
            return true
        }
        return false
    }

    override fun keyUp(keycode: Int): Boolean = false
    override fun keyTyped(character: Char): Boolean = false
    override fun mouseMoved(screenX: Int, screenY: Int): Boolean = false
    override fun scrolled(amountX: Float, amountY: Float): Boolean = false

    private fun updateArenaVisuals(dt: Float, isRacing: Boolean) {
        if (raceRenderer3D.isReady) {
            raceRenderer3D.updateVisuals(engine, dt, isRacing, save.settings.reducedMotion)
        } else {
            raceRenderer.updateVisuals(engine, dt, isRacing)
        }
    }

    private fun ensureActiveTrackRendered() {
        if (raceRenderer3D.isReady) {
            raceRenderer3D.ensureTrackMesh(engine.track)
        } else {
            raceRenderer.ensureTrackTexture(engine.track)
        }
    }

    override fun dispose() {
        audio.dispose()
        postFx.dispose()
        raceRenderer3D.dispose()
        raceRenderer.dispose()
        sprites.dispose()
        GameUiPrimitives.activeFonts = null
        gameFonts.dispose()
        font.dispose()
        shapes.dispose()
        batch.dispose()
    }
}
