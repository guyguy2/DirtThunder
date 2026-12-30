package com.happypuppy.dirtthunder.ui

import com.badlogic.gdx.graphics.Color
import com.badlogic.gdx.graphics.g2d.BitmapFont
import com.badlogic.gdx.graphics.g2d.GlyphLayout
import com.badlogic.gdx.graphics.g2d.SpriteBatch
import com.badlogic.gdx.graphics.glutils.ShapeRenderer
import com.happypuppy.dirtthunder.input.TouchControlController
import com.happypuppy.dirtthunder.render.DirtSprites
import com.happypuppy.dirtthunder.render.GameUiPalette
import com.happypuppy.dirtthunder.render.GameUiPrimitives
import com.happypuppy.dirtthunder.render.UiIcons
import com.happypuppy.dirtthunder.sim.BakedTrack
import com.happypuppy.dirtthunder.sim.GameMode
import com.happypuppy.dirtthunder.sim.RaceEngine
import com.happypuppy.dirtthunder.sim.SpeedShop
import com.happypuppy.dirtthunder.sim.SteeringMode
import com.happypuppy.dirtthunder.sim.Tuning
import kotlin.math.sin

/**
 * Renders the top Option A tabular HUD bar, 3-2-1-GO start lights,
 * and safe-area-inset landscape touch controls (Buttons or Virtual Wheel + Nitro/Brake).
 */
class HudRenderer(
    private val sprites: DirtSprites,
) {
    private val layout = GlyphLayout()
    private val scratchColor = Color()
    private val countdownBanner = HitRect(480f - 130f, 270f - 46f, 260f, 92f)
    private var pulseTime = 0f

    private var topBarLayout: HudTopBarLayout = DirtUiControls.hudTopBarLayout()
    private var cachedLap: Int = -1
    private var cachedLapStr: String = ""
    private var cachedRightMode: GameMode? = null
    private var cachedCash: Int = Int.MIN_VALUE
    private var cachedTenths: Int = -1
    private var cachedRightStatStr: String = ""
    private var cachedTitleMode: GameMode? = null
    private var cachedTitleHeat: Int = -1
    private var cachedTitleTrack: BakedTrack? = null
    private var cachedTrackTitle: String = ""
    private var cachedNitroActive: Boolean = false
    private var cachedNitroStock: Int = -1
    private var cachedNitroLbl: String = ""

    val hudControls: List<UiControlSpec>
        get() = topBarLayout.controls

    fun updateLayout(
        worldLeft: Float,
        worldRight: Float,
        worldTop: Float,
        leftInset: Float,
        rightInset: Float,
        topInset: Float,
    ) {
        topBarLayout = DirtUiControls.hudTopBarLayout(worldLeft, worldRight, worldTop, leftInset, rightInset, topInset)
    }

    fun render(
        batch: SpriteBatch,
        shapes: ShapeRenderer,
        font: BitmapFont,
        engine: RaceEngine,
        controls: TouchControlController,
        steeringMode: SteeringMode,
        muted: Boolean,
        reducedMotion: Boolean,
        worldLeft: Float,
        worldRight: Float,
        worldTop: Float,
        leftInset: Float,
        topInset: Float,
        dt: Float,
    ) {
        pulseTime += dt
        val pt = engine.playerTruck
        val leftPill = topBarLayout.leftPill
        val centerPill = topBarLayout.centerPill

        // --- TOP HUD BAR SHAPES ---
        GameUiPrimitives.enableAlphaBlend()
        shapes.begin(ShapeRenderer.ShapeType.Filled)

        // Left stats pill (Position + Lap + Cash/Time)
        GameUiPrimitives.drawFramedCard(shapes, leftPill, GameUiPalette.SURFACE_HUD, GameUiPalette.BORDER_SUBTLE, 12f, 1.5f)

        // Position accent badge inside left pill
        val posColor = when (pt.finishPosition) {
            1 -> GameUiPalette.ACCENT_GOLD
            2 -> GameUiPalette.TRUCK_STEEL
            3 -> GameUiPalette.ACCENT_CLAY
            else -> GameUiPalette.SURFACE_ELEVATED
        }
        GameUiPrimitives.drawRoundedRectFilled(shapes, leftPill.x + 5f, leftPill.y + 5f, 58f, 36f, 8f, posColor)

        // Center track + nitro stock pill
        GameUiPrimitives.drawFramedCard(shapes, centerPill, GameUiPalette.SURFACE_HUD, GameUiPalette.BORDER_SUBTLE, 12f, 1.5f)

        // Nitro stock indicator pips inside center pill (up to 6 visible pips + numeric count if > 6)
        val shownPips = minOf(pt.nitroStock, 6)
        val pipW = 10f
        val pipGap = 4f
        val pipStartX = centerPill.centerX - ((6 * pipW + 5 * pipGap) * 0.5f)
        for (i in 0 until 6) {
            val col = if (i < shownPips) GameUiPalette.ACCENT_PRIMARY else GameUiPalette.SURFACE_ELEVATED
            GameUiPrimitives.drawRoundedRectFilled(shapes, pipStartX + i * (pipW + pipGap), centerPill.y + 6f, pipW, 8f, 3f, col)
        }

        // Top-right Tier 1 Icon-Only buttons (Mute + Pause)
        val controlsList = topBarLayout.controls
        for (i in controlsList.indices) {
            val ctrl = controlsList[i]
            GameUiPrimitives.drawFramedCard(shapes, ctrl.rect, GameUiPalette.SURFACE_HUD, GameUiPalette.BORDER_SUBTLE, 12f, 1.5f)
            when (ctrl.id) {
                "hud_mute" -> UiIcons.drawSound(shapes, ctrl.rect.centerX, ctrl.rect.centerY, 24f, muted, GameUiPalette.TEXT_PRIMARY)
                "hud_pause" -> UiIcons.drawPause(shapes, ctrl.rect.centerX, ctrl.rect.centerY, 22f, GameUiPalette.TEXT_PRIMARY)
            }
        }

        // --- BOTTOM TOUCH CONTROLS ---
        val steerHintPulse = if (!reducedMotion && engine.heatIndex == 0 && engine.raceElapsedSec < 4.5f && !engine.isCountdownActive) {
            0.5f + 0.5f * sin((pulseTime * 7f).toDouble()).toFloat()
        } else {
            0f
        }

        if (steeringMode == SteeringMode.WHEEL) {
            val wr = controls.wheelRect
            scratchColor.set(0.067f, 0.094f, 0.173f, 0.72f)
            shapes.color = scratchColor
            shapes.circle(wr.centerX, wr.centerY, wr.w * 0.5f, 28)
            UiIcons.drawSteeringWheel(
                shapes,
                wr.centerX,
                wr.centerY,
                wr.w * 0.44f,
                controls.wheelAngleDeg,
                if (steerHintPulse > 0.3f) GameUiPalette.ACCENT_PRIMARY else GameUiPalette.TEXT_PRIMARY,
                GameUiPalette.SURFACE_HUD,
            )
        } else {
            drawSteerPad(shapes, controls.leftButtonRect, pointingRight = false, pressed = controls.isLeftPressed, pulse = steerHintPulse)
            drawSteerPad(shapes, controls.rightButtonRect, pointingRight = true, pressed = controls.isRightPressed, pulse = steerHintPulse)
        }

        // Brake / Drift button
        val br = controls.brakeButtonRect
        val brakeBg = if (controls.brakeHeld) GameUiPalette.ACCENT_WARN else CONTROL_IDLE_BG
        val brakeBorder = if (controls.brakeHeld) GameUiPalette.TEXT_PRIMARY else GameUiPalette.ACCENT_WARN
        GameUiPrimitives.drawFramedCard(shapes, br, brakeBg, brakeBorder, 18f, 2f)
        UiIcons.drawBrakeIcon(shapes, br.centerX, br.centerY + 7f, 28f, if (controls.brakeHeld) GameUiPalette.TEXT_DARK else GameUiPalette.ACCENT_WARN)

        // Primary NITRO button (circular glowing ring)
        val nr = controls.nitroButtonRect
        val hasNitro = pt.nitroStock > 0
        val nitroPulse = if (!reducedMotion && hasNitro && !pt.isNitroActive) {
            0.5f + 0.5f * sin((pulseTime * 5f).toDouble()).toFloat()
        } else {
            0f
        }
        val ringColor = when {
            pt.isNitroActive -> GameUiPalette.ACCENT_GOLD
            hasNitro -> GameUiPalette.ACCENT_PRIMARY
            else -> GameUiPalette.BORDER_SUBTLE
        }
        shapes.color = ringColor
        shapes.circle(nr.centerX, nr.centerY, nr.w * 0.5f + nitroPulse * 2.5f, 28)
        scratchColor.set(
            if (controls.isNitroHeld || pt.isNitroActive) 0.09f else 0.067f,
            if (controls.isNitroHeld || pt.isNitroActive) 0.28f else 0.094f,
            if (controls.isNitroHeld || pt.isNitroActive) 0.36f else 0.173f,
            0.88f,
        )
        shapes.color = scratchColor
        shapes.circle(nr.centerX, nr.centerY, nr.w * 0.5f - 3.5f, 28)

        // Countdown Start Lights Banner
        if (engine.isCountdownActive) {
            GameUiPrimitives.drawFramedCard(shapes, countdownBanner, GameUiPalette.SURFACE_CARD, GameUiPalette.ACCENT_CLAY, 16f, 2f)
            val num = engine.lastCountdownNumber
            for (i in 0 until 3) {
                val lx = countdownBanner.centerX - 64f + i * 64f
                val ly = countdownBanner.y + 30f
                val lit = (3 - i) >= num && num in 1..3
                shapes.color = if (lit) GameUiPalette.ACCENT_WARN else GameUiPalette.SURFACE_ELEVATED
                shapes.circle(lx, ly, 16f, 18)
            }
        }
        shapes.end()

        // --- HUD TEXT & NITRO ICON PASS ---
        batch.begin()
        val posStr = when (pt.finishPosition) {
            1 -> "1ST"
            2 -> "2ND"
            3 -> "3RD"
            else -> "4TH"
        }
        val posTextCol = if (pt.finishPosition <= 3) GameUiPalette.TEXT_DARK else GameUiPalette.TEXT_PRIMARY
        GameUiPrimitives.drawCenteredText(batch, font, layout, posStr, leftPill.x + 34f, leftPill.centerY, 1.15f, posTextCol)

        if (pt.lap != cachedLap) {
            cachedLap = pt.lap
            cachedLapStr = "LAP ${pt.lap}/${Tuning.LAPS_PER_HEAT}"
        }
        GameUiPrimitives.drawLeftText(batch, font, layout, cachedLapStr, leftPill.x + 74f, leftPill.centerY, 1.1f, GameUiPalette.TEXT_PRIMARY)

        if (engine.mode == GameMode.CHAMPIONSHIP) {
            val liveCash = engine.displayChampionshipCash
            if (cachedRightMode != GameMode.CHAMPIONSHIP || cachedCash != liveCash) {
                cachedRightMode = GameMode.CHAMPIONSHIP
                cachedCash = liveCash
                cachedRightStatStr = SpeedShop.formatCash(liveCash)
            }
        } else {
            val tenths = (engine.raceElapsedSec * 10f).toInt()
            if (cachedRightMode != engine.mode || cachedTenths != tenths) {
                cachedRightMode = engine.mode
                cachedTenths = tenths
                cachedRightStatStr = formatTime(engine.raceElapsedSec)
            }
        }
        val rightStatCol = if (engine.mode == GameMode.CHAMPIONSHIP) GameUiPalette.ACCENT_GOLD else GameUiPalette.ACCENT_PRIMARY
        GameUiPrimitives.drawRightText(batch, font, layout, cachedRightStatStr, leftPill.right - 12f, leftPill.centerY, 1.1f, rightStatCol)

        // Track name + Heat/Rev badge
        if (cachedTitleMode != engine.mode || cachedTitleHeat != engine.heatIndex || cachedTitleTrack !== engine.track) {
            cachedTitleMode = engine.mode
            cachedTitleHeat = engine.heatIndex
            cachedTitleTrack = engine.track
            cachedTrackTitle = if (engine.mode == GameMode.CHAMPIONSHIP) {
                "H${engine.heatIndex + 1} ${engine.track.displayName}"
            } else {
                engine.track.displayName
            }
        }
        GameUiPrimitives.drawCenteredText(batch, font, layout, cachedTrackTitle, centerPill.centerX, centerPill.top - 15f, 0.92f, GameUiPalette.TEXT_PRIMARY)

        // Brake mini label
        GameUiPrimitives.drawCenteredText(
            batch,
            font,
            layout,
            "DRIFT",
            br.centerX,
            br.y + 15f,
            0.78f,
            if (controls.brakeHeld) GameUiPalette.TEXT_DARK else GameUiPalette.TEXT_SECONDARY,
        )

        // Nitro icon + count inside Nitro circle (scales cleanly for both 72vu stacked and 88vu wheel modes)
        val nTex = sprites.pickupNitro
        val nH = (nr.h * 0.39f).coerceAtLeast(26f)
        val nW = nH * (nTex.width.toFloat() / maxOf(1f, nTex.height.toFloat()))
        batch.setColor(1f, 1f, 1f, if (hasNitro) 1f else 0.35f)
        batch.draw(nTex, nr.centerX - nW * 0.5f, nr.centerY - 3f, nW, nH)
        batch.setColor(1f, 1f, 1f, 1f)
        if (cachedNitroActive != pt.isNitroActive || cachedNitroStock != pt.nitroStock) {
            cachedNitroActive = pt.isNitroActive
            cachedNitroStock = pt.nitroStock
            cachedNitroLbl = if (pt.isNitroActive) "BOOST!" else "x${pt.nitroStock}"
        }
        GameUiPrimitives.drawCenteredText(
            batch,
            font,
            layout,
            cachedNitroLbl,
            nr.centerX,
            nr.y + nr.h * 0.23f,
            if (nr.h < 80f) 0.85f else 0.95f,
            if (pt.isNitroActive) GameUiPalette.ACCENT_GOLD else if (hasNitro) GameUiPalette.TEXT_PRIMARY else GameUiPalette.TEXT_SECONDARY,
        )

        // Countdown label
        if (engine.isCountdownActive) {
            val label = when (engine.lastCountdownNumber) {
                3 -> "READY - 3"
                2 -> "SET - 2"
                1 -> "REV - 1"
                else -> "GO!"
            }
            GameUiPrimitives.drawCenteredText(batch, font, layout, label, 480f, 270f + 24f, 1.35f, GameUiPalette.ACCENT_GOLD)
        }
        batch.end()
    }

    private fun drawSteerPad(shapes: ShapeRenderer, rect: HitRect, pointingRight: Boolean, pressed: Boolean, pulse: Float) {
        val bg = if (pressed) GameUiPalette.ACCENT_PRIMARY else CONTROL_IDLE_BG
        val border = when {
            pressed -> GameUiPalette.TEXT_PRIMARY
            pulse > 0.35f -> GameUiPalette.ACCENT_PRIMARY
            else -> GameUiPalette.BORDER_SUBTLE
        }
        GameUiPrimitives.drawFramedCard(shapes, rect, bg, border, 18f, 2f)
        val arrowCol = if (pressed) GameUiPalette.TEXT_DARK else GameUiPalette.TEXT_PRIMARY
        UiIcons.drawArrow(shapes, rect.centerX, rect.centerY, 36f, pointingRight, arrowCol)
    }

    companion object {
        private val CONTROL_IDLE_BG = Color(0.067f, 0.094f, 0.173f, 0.78f)

        fun formatTime(sec: Float): String {
            if (!sec.isFinite() || sec <= 0f) return "--:--"
            val totalTenths = (sec * 10f).toInt()
            val mins = totalTenths / 600
            val secs = (totalTenths % 600) / 10
            val tenths = totalTenths % 10
            return if (mins > 0) {
                "$mins:${if (secs < 10) "0$secs" else "$secs"}.$tenths"
            } else {
                "${if (secs < 10) "0$secs" else "$secs"}.${tenths}s"
            }
        }
    }
}
