package com.happypuppy.dirtthunder.ui

import com.badlogic.gdx.graphics.Color
import com.badlogic.gdx.graphics.g2d.BitmapFont
import com.badlogic.gdx.graphics.g2d.GlyphLayout
import com.badlogic.gdx.graphics.g2d.SpriteBatch
import com.badlogic.gdx.graphics.glutils.ShapeRenderer
import com.happypuppy.dirtthunder.PlatformBridge
import com.happypuppy.dirtthunder.data.SaveRepository
import com.happypuppy.dirtthunder.render.DirtSprites
import com.happypuppy.dirtthunder.render.GameUiPalette
import com.happypuppy.dirtthunder.render.GameUiPrimitives
import com.happypuppy.dirtthunder.render.UiIcons
import com.happypuppy.dirtthunder.sim.BakedTrack
import com.happypuppy.dirtthunder.sim.GameMode
import com.happypuppy.dirtthunder.sim.GamePhase
import com.happypuppy.dirtthunder.sim.RaceEngine
import com.happypuppy.dirtthunder.sim.SpeedShop
import com.happypuppy.dirtthunder.sim.SteeringMode
import com.happypuppy.dirtthunder.sim.TrackCatalog
import com.happypuppy.dirtthunder.sim.TruckArchetype
import com.happypuppy.dirtthunder.sim.Tuning
import com.happypuppy.dirtthunder.sim.UpgradeStat

/**
 * Renders all Option A modals and screens (Intro, Title, Quick Race, Pause, Heat Result,
 * 5-Stat Speed Shop, Championship Victory, Settings, and About).
 */
class OverlayRenderer(
    private val sprites: DirtSprites,
    private val bridge: PlatformBridge,
) {
    private val layout = GlyphLayout()
    private val scratchColor = Color()

    private val heatResultRowRects: Array<HitRect> = Array(4) { i ->
        val card = DirtUiControls.heatResultCardRect()
        HitRect(card.x + 32f, card.top - 146f - i * 44f, card.w - 64f, 36f)
    }
    private val champWinRowRects: Array<HitRect> = Array(4) { i ->
        val card = DirtUiControls.championshipWinCardRect()
        HitRect(card.x + 36f, card.top - 156f - i * 40f, card.w - 72f, 34f)
    }
    private val shopPreviewBox: HitRect = DirtUiControls.speedShopCardRect().let { card ->
        HitRect(card.right - 230f, card.top - 102f, 204f, 82f)
    }
    private val shopPillRects: Array<HitRect> = Array(5) { i ->
        val ctrl = DirtUiControls.speedShopControls()[i]
        HitRect(ctrl.rect.x + 14f, ctrl.rect.y + 12f, ctrl.rect.w - 28f, 34f)
    }
    private val aboutTrustRect: HitRect = DirtUiControls.aboutCardRect().let { card ->
        HitRect(card.centerX - 185f, card.y + 132f, 370f, 32f)
    }

    fun renderIntro(
        batch: SpriteBatch,
        shapes: ShapeRenderer,
        font: BitmapFont,
        splash: StartupSplashController,
        leftX: Float,
        bottomY: Float,
        viewW: Float,
        viewH: Float,
    ) {
        val bgAlpha = splash.backdropAlpha
        val fgAlpha = splash.contentAlpha

        GameUiPrimitives.enableAlphaBlend()
        shapes.begin(ShapeRenderer.ShapeType.Filled)
        scratchColor.set(GameUiPalette.BG_CANVAS.r, GameUiPalette.BG_CANVAS.g, GameUiPalette.BG_CANVAS.b, bgAlpha)
        shapes.color = scratchColor
        shapes.rect(leftX, bottomY, viewW, viewH)

        if (fgAlpha > 0.01f) {
            // Subtle progress bar near bottom
            val barW = 240f
            val barX = 480f - barW * 0.5f
            val barY = 74f
            scratchColor.set(GameUiPalette.SURFACE_ELEVATED.r, GameUiPalette.SURFACE_ELEVATED.g, GameUiPalette.SURFACE_ELEVATED.b, fgAlpha)
            GameUiPrimitives.drawRoundedRectFilled(shapes, barX, barY, barW, 8f, 4f, scratchColor)
            scratchColor.set(GameUiPalette.ACCENT_CLAY.r, GameUiPalette.ACCENT_CLAY.g, GameUiPalette.ACCENT_CLAY.b, fgAlpha)
            GameUiPrimitives.drawRoundedRectFilled(shapes, barX, barY, barW * splash.progress, 8f, 4f, scratchColor)
        }
        shapes.end()

        if (fgAlpha > 0.01f) {
            batch.begin()
            val logo = sprites.happyPuppyLogo
            val s = splash.contentScale
            val logoH = 112f * s
            val logoW = logoH * (logo.width.toFloat() / maxOf(1f, logo.height.toFloat()))
            batch.setColor(1f, 1f, 1f, fgAlpha)
            batch.draw(logo, 480f - logoW * 0.5f, 290f - logoH * 0.25f, logoW, logoH)
            batch.setColor(1f, 1f, 1f, 1f)

            scratchColor.set(GameUiPalette.TEXT_SECONDARY.r, GameUiPalette.TEXT_SECONDARY.g, GameUiPalette.TEXT_SECONDARY.b, fgAlpha)
            GameUiPrimitives.drawCenteredText(batch, font, layout, "HAPPY PUPPY APPS PRESENTS", 480f, 240f, 1.0f, scratchColor)

            scratchColor.set(GameUiPalette.ACCENT_GOLD.r, GameUiPalette.ACCENT_GOLD.g, GameUiPalette.ACCENT_GOLD.b, fgAlpha)
            GameUiPrimitives.drawCenteredText(batch, font, layout, "DIRT THUNDER", 480f, 184f, 2.25f * s, scratchColor)

            scratchColor.set(GameUiPalette.TEXT_SECONDARY.r, GameUiPalette.TEXT_SECONDARY.g, GameUiPalette.TEXT_SECONDARY.b, fgAlpha * 0.8f)
            GameUiPrimitives.drawCenteredText(batch, font, layout, "TAP TO SKIP", 480f, 48f, 0.9f, scratchColor)
            batch.end()
        }
    }

    fun renderOverlay(
        phase: GamePhase,
        batch: SpriteBatch,
        shapes: ShapeRenderer,
        font: BitmapFont,
        engine: RaceEngine,
        save: SaveRepository,
        selectedQuickTrack: Int,
        quickReversed: Boolean,
        confirmResetVisible: Boolean,
        leftX: Float,
        bottomY: Float,
        viewW: Float,
        viewH: Float,
    ) {
        when (phase) {
            GamePhase.TITLE -> renderTitle(batch, shapes, font, engine, save, leftX, bottomY, viewW, viewH)
            GamePhase.QUICK_RACE_SELECT -> renderQuickRace(batch, shapes, font, engine, save, selectedQuickTrack, quickReversed, leftX, bottomY, viewW, viewH)
            GamePhase.PAUSED -> renderPause(batch, shapes, font, engine, leftX, bottomY, viewW, viewH)
            GamePhase.HEAT_RESULT -> renderHeatResult(batch, shapes, font, engine, leftX, bottomY, viewW, viewH)
            GamePhase.SPEED_SHOP -> renderSpeedShop(batch, shapes, font, engine, leftX, bottomY, viewW, viewH)
            GamePhase.CHAMPIONSHIP_WIN -> renderChampionshipWin(batch, shapes, font, engine, save, leftX, bottomY, viewW, viewH)
            GamePhase.SETTINGS -> renderSettings(batch, shapes, font, save, confirmResetVisible, leftX, bottomY, viewW, viewH)
            GamePhase.ABOUT -> renderAbout(batch, shapes, font, leftX, bottomY, viewW, viewH)
            else -> Unit
        }
    }

    private fun renderTitle(
        batch: SpriteBatch,
        shapes: ShapeRenderer,
        font: BitmapFont,
        engine: RaceEngine,
        save: SaveRepository,
        leftX: Float,
        bottomY: Float,
        viewW: Float,
        viewH: Float,
    ) {
        val card = DirtUiControls.titleCardRect()
        val controls = DirtUiControls.titleControls()
        GameUiPrimitives.drawModalBackdropAndCard(shapes, leftX, bottomY, viewW, viewH, card, GameUiPalette.ACCENT_CLAY)

        GameUiPrimitives.enableAlphaBlend()
        shapes.begin(ShapeRenderer.ShapeType.Filled)
        // Top clay accent stripe
        GameUiPrimitives.drawRoundedRectFilled(shapes, card.x + 24f, card.top - 102f, card.w - 48f, 4f, 2f, GameUiPalette.ACCENT_CLAY)

        for (i in controls.indices) {
            val c = controls[i]
            when (c.id) {
                "title_championship" -> GameUiPrimitives.drawFramedCard(shapes, c.rect, GameUiPalette.ACCENT_CLAY, GameUiPalette.ACCENT_GOLD, 12f, 2f)
                "title_quick_race" -> GameUiPrimitives.drawFramedCard(shapes, c.rect, GameUiPalette.SURFACE_ELEVATED, GameUiPalette.ACCENT_PRIMARY, 12f, 2f)
                else -> {
                    GameUiPrimitives.drawFramedCard(shapes, c.rect, GameUiPalette.SURFACE_ELEVATED, GameUiPalette.BORDER_SUBTLE, 12f, 1.5f)
                    when (c.id) {
                        "title_settings" -> UiIcons.drawGear(shapes, c.rect.centerX, c.rect.centerY, 24f, GameUiPalette.TEXT_PRIMARY, GameUiPalette.SURFACE_ELEVATED)
                        "title_records" -> UiIcons.drawTrophy(shapes, c.rect.centerX, c.rect.centerY, 24f, GameUiPalette.ACCENT_GOLD)
                        "title_about" -> UiIcons.drawInfo(shapes, c.rect.centerX, c.rect.centerY, 24f, GameUiPalette.ACCENT_PRIMARY, GameUiPalette.SURFACE_ELEVATED)
                    }
                }
            }
        }
        shapes.end()

        batch.begin()
        // Small red truck emblem beside title
        val truckTex = sprites.truckRed
        batch.draw(truckTex, card.x + 30f, card.top - 86f, 28f, 48f)
        val steelTex = sprites.truckSteel
        batch.draw(steelTex, card.right - 60f, card.top - 86f, 32f, 48f)

        GameUiPrimitives.drawCenteredText(batch, font, layout, "DIRT THUNDER", card.centerX, card.top - 48f, 2.1f, GameUiPalette.ACCENT_GOLD)
        GameUiPrimitives.drawCenteredText(batch, font, layout, "16-BIT FLOODLIT STADIUM RACING", card.centerX, card.top - 84f, 0.95f, GameUiPalette.TEXT_SECONDARY)

        val champLabel = if (engine.championship.active) {
            "CONTINUE HEAT ${engine.championship.currentHeatIndex + 1}/16"
        } else {
            "CHAMPIONSHIP (16 HEATS)"
        }
        val champCtrl = controls[0]
        GameUiPrimitives.drawCenteredText(batch, font, layout, champLabel, champCtrl.rect.centerX, champCtrl.rect.centerY, 1.25f, GameUiPalette.TEXT_DARK)

        val quickCtrl = controls[1]
        GameUiPrimitives.drawCenteredText(batch, font, layout, "QUICK RACE", quickCtrl.rect.centerX, quickCtrl.rect.centerY, 1.2f, GameUiPalette.TEXT_PRIMARY)

        if (save.championshipsWon > 0 || save.bestChampionshipPoints > 0) {
            val statsLine = "TROPHIES: ${save.championshipsWon}  |  BEST PTS: ${save.bestChampionshipPoints}"
            GameUiPrimitives.drawCenteredText(batch, font, layout, statsLine, card.centerX, card.y + 82f, 0.85f, GameUiPalette.ACCENT_SUCCESS)
        }
        batch.end()
    }

    private fun renderQuickRace(
        batch: SpriteBatch,
        shapes: ShapeRenderer,
        font: BitmapFont,
        engine: RaceEngine,
        save: SaveRepository,
        selectedIdx: Int,
        reversed: Boolean,
        leftX: Float,
        bottomY: Float,
        viewW: Float,
        viewH: Float,
    ) {
        val card = DirtUiControls.quickRaceCardRect()
        val controls = DirtUiControls.quickRaceControls()
        GameUiPrimitives.drawModalBackdropAndCard(shapes, leftX, bottomY, viewW, viewH, card, GameUiPalette.ACCENT_PRIMARY)

        GameUiPrimitives.enableAlphaBlend()
        shapes.begin(ShapeRenderer.ShapeType.Filled)
        for (i in controls.indices) {
            val c = controls[i]
            when {
                c.id == "quick_close" -> {
                    GameUiPrimitives.drawFramedCard(shapes, c.rect, GameUiPalette.SURFACE_ELEVATED, GameUiPalette.BORDER_SUBTLE, 12f, 1.5f)
                    UiIcons.drawCloseX(shapes, c.rect.centerX, c.rect.centerY, 22f, GameUiPalette.TEXT_PRIMARY)
                }
                c.id.startsWith("quick_track_") -> {
                    val idx = c.id.removePrefix("quick_track_").toInt()
                    val unlocked = idx <= engine.championship.highestTrackUnlocked
                    val isSelected = idx == selectedIdx
                    val fill = when {
                        isSelected -> GameUiPalette.SURFACE_PRESSED
                        unlocked -> GameUiPalette.SURFACE_ELEVATED
                        else -> LOCKED_TILE_FILL
                    }
                    val border = when {
                        isSelected -> GameUiPalette.ACCENT_GOLD
                        unlocked -> GameUiPalette.BORDER_SUBTLE
                        else -> LOCKED_TILE_BORDER
                    }
                    GameUiPrimitives.drawFramedCard(shapes, c.rect, fill, border, 12f, if (isSelected) 2.5f else 1.5f)
                    // Draw crisp vector track minimap inside tile!
                    val baked = TrackCatalog.getTrack(idx, reversed)
                    drawTrackMinimap(
                        shapes,
                        baked,
                        c.rect.x + 16f,
                        c.rect.y + 34f,
                        c.rect.w - 32f,
                        56f,
                        if (unlocked) GameUiPalette.ACCENT_CLAY else GameUiPalette.TEXT_SECONDARY,
                    )
                }
                c.id == "quick_dir_toggle" -> {
                    GameUiPrimitives.drawFramedCard(shapes, c.rect, GameUiPalette.SURFACE_ELEVATED, GameUiPalette.ACCENT_PRIMARY, 12f, 1.5f)
                }
                c.id == "quick_start" -> {
                    GameUiPrimitives.drawFramedCard(shapes, c.rect, GameUiPalette.ACCENT_CLAY, GameUiPalette.ACCENT_GOLD, 12f, 2f)
                }
            }
        }
        shapes.end()

        batch.begin()
        GameUiPrimitives.drawCenteredText(batch, font, layout, "QUICK RACE - SELECT ARENA", card.centerX, card.top - 32f, 1.45f, GameUiPalette.ACCENT_GOLD)

        for (c in controls) {
            if (c.id.startsWith("quick_track_")) {
                val idx = c.id.removePrefix("quick_track_").toInt()
                val def = TrackCatalog.definitions[idx]
                val unlocked = idx <= engine.championship.highestTrackUnlocked
                val titleCol = if (unlocked) GameUiPalette.TEXT_PRIMARY else GameUiPalette.TEXT_SECONDARY
                GameUiPrimitives.drawCenteredText(batch, font, layout, "${idx + 1}. ${def.name}", c.rect.centerX, c.rect.top - 16f, 0.88f, titleCol)
                val sub = if (unlocked) {
                    val best = save.bestLapByTrack[idx]
                    if (best > 0f) "${def.difficulty} | BEST ${HudRenderer.formatTime(best)}" else def.difficulty
                } else {
                    "UNLOCK AT HEAT ${idx + 1}"
                }
                val subCol = if (unlocked) GameUiPalette.ACCENT_PRIMARY else GameUiPalette.ACCENT_WARN
                GameUiPrimitives.drawCenteredText(batch, font, layout, sub, c.rect.centerX, c.rect.y + 15f, 0.78f, subCol)
            } else if (c.id == "quick_dir_toggle") {
                val lbl = if (reversed) "DIRECTION: REVERSE (L2)" else "DIRECTION: FORWARD (L1)"
                GameUiPrimitives.drawCenteredText(batch, font, layout, lbl, c.rect.centerX, c.rect.centerY, 0.98f, GameUiPalette.TEXT_PRIMARY)
            } else if (c.id == "quick_start") {
                GameUiPrimitives.drawCenteredText(batch, font, layout, "RACE TRACK", c.rect.centerX, c.rect.centerY, 1.2f, GameUiPalette.TEXT_DARK)
            }
        }
        batch.end()
    }

    private fun renderPause(
        batch: SpriteBatch,
        shapes: ShapeRenderer,
        font: BitmapFont,
        engine: RaceEngine,
        leftX: Float,
        bottomY: Float,
        viewW: Float,
        viewH: Float,
    ) {
        val card = DirtUiControls.pauseCardRect()
        val controls = DirtUiControls.pauseControls()
        GameUiPrimitives.drawModalBackdropAndCard(shapes, leftX, bottomY, viewW, viewH, card, GameUiPalette.ACCENT_PRIMARY)

        GameUiPrimitives.enableAlphaBlend()
        shapes.begin(ShapeRenderer.ShapeType.Filled)
        for (i in controls.indices) {
            val c = controls[i]
            when (c.id) {
                "pause_resume" -> GameUiPrimitives.drawFramedCard(shapes, c.rect, GameUiPalette.ACCENT_CLAY, GameUiPalette.ACCENT_GOLD, 12f, 2f)
                "pause_restart" -> GameUiPrimitives.drawFramedCard(shapes, c.rect, GameUiPalette.SURFACE_ELEVATED, GameUiPalette.ACCENT_PRIMARY, 12f, 1.5f)
                "pause_settings" -> {
                    GameUiPrimitives.drawFramedCard(shapes, c.rect, GameUiPalette.SURFACE_ELEVATED, GameUiPalette.BORDER_SUBTLE, 12f, 1.5f)
                    UiIcons.drawGear(shapes, c.rect.centerX, c.rect.centerY, 24f, GameUiPalette.TEXT_PRIMARY, GameUiPalette.SURFACE_ELEVATED)
                }
                "pause_menu" -> GameUiPrimitives.drawFramedCard(shapes, c.rect, GameUiPalette.SURFACE_ELEVATED, GameUiPalette.BORDER_SUBTLE, 12f, 1.5f)
            }
        }
        shapes.end()

        batch.begin()
        GameUiPrimitives.drawCenteredText(batch, font, layout, "PAUSED", card.centerX, card.top - 36f, 1.65f, GameUiPalette.TEXT_PRIMARY)
        val info = "${engine.track.displayName}  -  LAP ${engine.playerTruck.lap}/${Tuning.LAPS_PER_HEAT}"
        GameUiPrimitives.drawCenteredText(batch, font, layout, info, card.centerX, card.top - 66f, 0.95f, GameUiPalette.TEXT_SECONDARY)

        GameUiPrimitives.drawCenteredText(batch, font, layout, "RESUME", controls[0].rect.centerX, controls[0].rect.centerY, 1.25f, GameUiPalette.TEXT_DARK)
        GameUiPrimitives.drawCenteredText(batch, font, layout, "RESTART HEAT", controls[1].rect.centerX, controls[1].rect.centerY, 1.1f, GameUiPalette.TEXT_PRIMARY)
        GameUiPrimitives.drawCenteredText(batch, font, layout, "MAIN MENU", controls[3].rect.centerX, controls[3].rect.centerY, 1.1f, GameUiPalette.TEXT_PRIMARY)

        if (engine.mode == GameMode.CHAMPIONSHIP) {
            GameUiPrimitives.drawCenteredText(batch, font, layout, "Championship progress auto-saved", card.centerX, card.y + 24f, 0.82f, GameUiPalette.ACCENT_SUCCESS)
        }
        batch.end()
    }

    private fun renderHeatResult(
        batch: SpriteBatch,
        shapes: ShapeRenderer,
        font: BitmapFont,
        engine: RaceEngine,
        leftX: Float,
        bottomY: Float,
        viewW: Float,
        viewH: Float,
    ) {
        val summary = engine.lastSummary ?: return
        val card = DirtUiControls.heatResultCardRect()
        val controls = DirtUiControls.heatResultControls()
        val accent = if (summary.playerPosition == 1) GameUiPalette.ACCENT_GOLD else GameUiPalette.ACCENT_PRIMARY
        GameUiPrimitives.drawModalBackdropAndCard(shapes, leftX, bottomY, viewW, viewH, card, accent)

        GameUiPrimitives.enableAlphaBlend()
        shapes.begin(ShapeRenderer.ShapeType.Filled)
        // Standings rows
        for (i in summary.standings.indices) {
            val rowRect = heatResultRowRects[i]
            val st = summary.standings[i]
            val fill = if (st.isPlayer) GameUiPalette.SURFACE_PRESSED else GameUiPalette.SURFACE_ELEVATED
            val border = if (st.isPlayer) GameUiPalette.ACCENT_GOLD else GameUiPalette.BORDER_SUBTLE
            GameUiPrimitives.drawFramedCard(shapes, rowRect, fill, border, 8f, 1.5f)
            // Color swatch for truck
            shapes.color = truckSwatchColor(st.archetype)
            shapes.rect(card.x + 84f, rowRect.y + 8f, 10f, 20f)
        }

        // Action buttons
        GameUiPrimitives.drawFramedCard(shapes, controls[0].rect, GameUiPalette.SURFACE_ELEVATED, GameUiPalette.BORDER_SUBTLE, 12f, 1.5f)
        GameUiPrimitives.drawFramedCard(shapes, controls[1].rect, GameUiPalette.ACCENT_CLAY, GameUiPalette.ACCENT_GOLD, 12f, 2f)
        shapes.end()

        batch.begin()
        val title = when (summary.playerPosition) {
            1 -> "1ST PLACE - VICTORY!"
            2 -> "2ND PLACE - PODIUM!"
            3 -> "3RD PLACE - PODIUM"
            else -> "4TH PLACE - KEEP PUSHING"
        }
        GameUiPrimitives.drawCenteredText(batch, font, layout, title, card.centerX, card.top - 36f, 1.55f, accent)
        val sub = "${summary.trackName}${if (summary.reversed) " (REVERSE)" else ""}  -  BEST LAP ${HudRenderer.formatTime(summary.playerBestLapSec)}"
        GameUiPrimitives.drawCenteredText(batch, font, layout, sub, card.centerX, card.top - 68f, 0.95f, GameUiPalette.TEXT_SECONDARY)

        for (i in summary.standings.indices) {
            val st = summary.standings[i]
            val cy = card.top - 128f - i * 44f
            GameUiPrimitives.drawLeftText(batch, font, layout, "${st.position}.", card.x + 48f, cy, 1.1f, GameUiPalette.ACCENT_GOLD)
            val name = if (st.isPlayer) "${st.archetype.displayName} (YOU)" else st.archetype.displayName
            GameUiPrimitives.drawLeftText(batch, font, layout, name, card.x + 104f, cy, 1.02f, GameUiPalette.TEXT_PRIMARY)
            GameUiPrimitives.drawRightText(batch, font, layout, "+${st.pointsAwarded} PTS", card.right - 120f, cy, 0.98f, GameUiPalette.ACCENT_PRIMARY)
            GameUiPrimitives.drawRightText(batch, font, layout, HudRenderer.formatTime(st.finishTime), card.right - 46f, cy, 0.95f, GameUiPalette.TEXT_SECONDARY)
        }

        if (engine.mode == GameMode.CHAMPIONSHIP) {
            val purseLine = "PRIZE ${SpeedShop.formatCash(summary.podiumPayout)}  +  PICKUPS ${SpeedShop.formatCash(summary.pickupCashBonus)}  |  CASH: ${SpeedShop.formatCash(engine.displayChampionshipCash)}"
            GameUiPrimitives.drawCenteredText(batch, font, layout, purseLine, card.centerX, card.y + 106f, 0.95f, GameUiPalette.ACCENT_SUCCESS)
        }

        GameUiPrimitives.drawCenteredText(batch, font, layout, "RETRY", controls[0].rect.centerX, controls[0].rect.centerY, 1.15f, GameUiPalette.TEXT_PRIMARY)
        val nextLbl = when {
            engine.mode == GameMode.QUICK_RACE -> "TRACK SELECT"
            engine.championship.currentHeatIndex + 1 >= Tuning.TOTAL_CHAMPIONSHIP_HEATS -> "FINAL PODIUM"
            else -> "SPEED SHOP"
        }
        GameUiPrimitives.drawCenteredText(batch, font, layout, nextLbl, controls[1].rect.centerX, controls[1].rect.centerY, 1.2f, GameUiPalette.TEXT_DARK)
        batch.end()
    }

    private fun renderSpeedShop(
        batch: SpriteBatch,
        shapes: ShapeRenderer,
        font: BitmapFont,
        engine: RaceEngine,
        leftX: Float,
        bottomY: Float,
        viewW: Float,
        viewH: Float,
    ) {
        val card = DirtUiControls.speedShopCardRect()
        val controls = DirtUiControls.speedShopControls()
        val champ = engine.championship
        val nextTrack = TrackCatalog.trackForHeat(champ.currentHeatIndex)

        GameUiPrimitives.drawModalBackdropAndCard(shapes, leftX, bottomY, viewW, viewH, card, GameUiPalette.ACCENT_GOLD)

        GameUiPrimitives.enableAlphaBlend()
        shapes.begin(ShapeRenderer.ShapeType.Filled)

        // Next Track minimap preview box in top-right of Speed Shop header
        GameUiPrimitives.drawFramedCard(shapes, shopPreviewBox, GameUiPalette.SURFACE_ELEVATED, GameUiPalette.BORDER_SUBTLE, 10f, 1.5f)
        drawTrackMinimap(shapes, nextTrack, shopPreviewBox.x + 12f, shopPreviewBox.y + 10f, shopPreviewBox.w - 24f, 44f, GameUiPalette.ACCENT_CLAY)

        for (i in 0 until 5) {
            val ctrl = controls[i]
            val stat = SHOP_STATS[i]
            val affordable = SpeedShop.canAfford(stat, champ.cash, champ.upgrades, champ.nitroStock)
            val fill = if (affordable) GameUiPalette.SURFACE_ELEVATED else UNAFFORDABLE_SHOP_FILL
            val border = if (affordable) GameUiPalette.ACCENT_PRIMARY else GameUiPalette.BORDER_SUBTLE
            GameUiPrimitives.drawFramedCard(shapes, ctrl.rect, fill, border, 12f, if (affordable) 2f else 1.5f)

            // 5-segment progress bar (or nitro stock bar)
            val barY = ctrl.rect.y + 58f
            if (stat == UpgradeStat.NITRO) {
                val frac = champ.nitroStock.toFloat() / Tuning.NITRO_MAX_STOCK.toFloat()
                GameUiPrimitives.drawRoundedRectFilled(shapes, ctrl.rect.x + 14f, barY, ctrl.rect.w - 28f, 12f, 4f, GameUiPalette.BG_CANVAS)
                if (frac > 0f) {
                    GameUiPrimitives.drawRoundedRectFilled(shapes, ctrl.rect.x + 14f, barY, (ctrl.rect.w - 28f) * frac, 12f, 4f, GameUiPalette.ACCENT_PRIMARY)
                }
            } else {
                val lvl = champ.upgrades.levelOf(stat)
                val segGap = 4f
                val segW = (ctrl.rect.w - 28f - segGap * 4f) / 5f
                for (s in 0 until 5) {
                    val col = if (s < lvl) GameUiPalette.ACCENT_GOLD else GameUiPalette.BG_CANVAS
                    GameUiPrimitives.drawRoundedRectFilled(shapes, ctrl.rect.x + 14f + s * (segW + segGap), barY, segW, 12f, 3f, col)
                }
            }

            // Cost pill at bottom of tile
            val pillRect = shopPillRects[i]
            val pillColor = if (affordable) GameUiPalette.ACCENT_SUCCESS else GameUiPalette.SURFACE_CARD
            GameUiPrimitives.drawRoundedRectFilled(shapes, pillRect.x, pillRect.y, pillRect.w, pillRect.h, 8f, pillColor)
        }

        // Bottom controls: Home icon + NEXT RACE CTA
        val homeCtrl = controls[5]
        GameUiPrimitives.drawFramedCard(shapes, homeCtrl.rect, GameUiPalette.SURFACE_ELEVATED, GameUiPalette.BORDER_SUBTLE, 12f, 1.5f)
        UiIcons.drawHome(shapes, homeCtrl.rect.centerX, homeCtrl.rect.centerY, 24f, GameUiPalette.TEXT_PRIMARY, GameUiPalette.SURFACE_ELEVATED)

        val nextCtrl = controls[6]
        GameUiPrimitives.drawFramedCard(shapes, nextCtrl.rect, GameUiPalette.ACCENT_CLAY, GameUiPalette.ACCENT_GOLD, 12f, 2f)
        shapes.end()

        batch.begin()
        GameUiPrimitives.drawLeftText(batch, font, layout, "SPEED SHOP", card.x + 28f, card.top - 36f, 1.75f, GameUiPalette.ACCENT_GOLD)
        val statusLine = "CASH: ${SpeedShop.formatCash(champ.cash)}   |   RANK #${champ.playerChampionshipRank()} (${champ.totalPoints[0]} PTS)"
        GameUiPrimitives.drawLeftText(batch, font, layout, statusLine, card.x + 28f, card.top - 72f, 1.15f, GameUiPalette.ACCENT_SUCCESS)

        // Next track preview label
        val nextLbl = "NEXT: H${champ.currentHeatIndex + 1}/16 ${nextTrack.displayName}"
        GameUiPrimitives.drawCenteredText(batch, font, layout, nextLbl, shopPreviewBox.centerX, shopPreviewBox.top - 14f, 0.78f, GameUiPalette.TEXT_PRIMARY)

        // 5 stat tiles: 16-bit icon + label + cost
        for (i in 0 until 5) {
            val ctrl = controls[i]
            val stat = SHOP_STATS[i]
            val icon = sprites.shopIcon(stat)
            val iconH = 52f
            val iconW = iconH * (icon.width.toFloat() / maxOf(1f, icon.height.toFloat()))
            batch.draw(icon, ctrl.rect.centerX - iconW * 0.5f, ctrl.rect.top - 84f, iconW, iconH)

            GameUiPrimitives.drawCenteredText(batch, font, layout, stat.displayName, ctrl.rect.centerX, ctrl.rect.top - 18f, 1.0f, GameUiPalette.TEXT_PRIMARY)

            val lvlText = if (stat == UpgradeStat.NITRO) {
                "STOCK ${champ.nitroStock}/${Tuning.NITRO_MAX_STOCK}"
            } else {
                "LV ${champ.upgrades.levelOf(stat)}/5"
            }
            GameUiPrimitives.drawCenteredText(batch, font, layout, lvlText, ctrl.rect.centerX, ctrl.rect.y + 88f, 0.88f, GameUiPalette.TEXT_SECONDARY)

            val cost = SpeedShop.nextUpgradeCost(stat, champ.upgrades)
            val affordable = SpeedShop.canAfford(stat, champ.cash, champ.upgrades, champ.nitroStock)
            val costText = when {
                stat == UpgradeStat.NITRO && champ.nitroStock >= Tuning.NITRO_MAX_STOCK -> "FULL"
                cost == null -> "MAXED"
                else -> "BUY ${SpeedShop.formatCash(cost)}"
            }
            val costCol = if (affordable) GameUiPalette.TEXT_DARK else GameUiPalette.TEXT_SECONDARY
            GameUiPrimitives.drawCenteredText(batch, font, layout, costText, ctrl.rect.centerX, ctrl.rect.y + 29f, 0.96f, costCol)
        }

        GameUiPrimitives.drawLeftText(batch, font, layout, "Auto-saved", homeCtrl.rect.right + 14f, homeCtrl.rect.centerY, 0.9f, GameUiPalette.TEXT_SECONDARY)
        GameUiPrimitives.drawCenteredText(batch, font, layout, "NEXT RACE", nextCtrl.rect.centerX, nextCtrl.rect.centerY, 1.25f, GameUiPalette.TEXT_DARK)
        batch.end()
    }

    private fun renderChampionshipWin(
        batch: SpriteBatch,
        shapes: ShapeRenderer,
        font: BitmapFont,
        engine: RaceEngine,
        save: SaveRepository,
        leftX: Float,
        bottomY: Float,
        viewW: Float,
        viewH: Float,
    ) {
        val card = DirtUiControls.championshipWinCardRect()
        val controls = DirtUiControls.championshipWinControls()
        val champ = engine.championship
        val rank = champ.playerChampionshipRank()
        val won = rank == 1
        GameUiPrimitives.drawModalBackdropAndCard(shapes, leftX, bottomY, viewW, viewH, card, if (won) GameUiPalette.ACCENT_GOLD else GameUiPalette.ACCENT_PRIMARY)

        GameUiPrimitives.enableAlphaBlend()
        shapes.begin(ShapeRenderer.ShapeType.Filled)
        UiIcons.drawTrophy(shapes, card.centerX, card.top - 52f, 44f, if (won) GameUiPalette.ACCENT_GOLD else GameUiPalette.TRUCK_STEEL)

        val order = TruckArchetype.entries.sortedByDescending { champ.totalPoints[it.ordinal] }
        for (i in order.indices) {
            val arch = order[i]
            val rowRect = champWinRowRects[i]
            val isPlayer = arch == TruckArchetype.PLAYER_RED
            GameUiPrimitives.drawFramedCard(
                shapes,
                rowRect,
                if (isPlayer) GameUiPalette.SURFACE_PRESSED else GameUiPalette.SURFACE_ELEVATED,
                if (isPlayer) GameUiPalette.ACCENT_GOLD else GameUiPalette.BORDER_SUBTLE,
                8f,
                1.5f,
            )
            shapes.color = truckSwatchColor(arch)
            shapes.rect(card.x + 84f, rowRect.y + 7f, 10f, 20f)
        }

        GameUiPrimitives.drawFramedCard(shapes, controls[0].rect, GameUiPalette.ACCENT_CLAY, GameUiPalette.ACCENT_GOLD, 12f, 2f)
        GameUiPrimitives.drawFramedCard(shapes, controls[1].rect, GameUiPalette.SURFACE_ELEVATED, GameUiPalette.BORDER_SUBTLE, 12f, 1.5f)
        shapes.end()

        batch.begin()
        val title = if (won) "STADIUM CHAMPION!" else "SEASON COMPLETE - #$rank"
        GameUiPrimitives.drawCenteredText(batch, font, layout, title, card.centerX, card.top - 96f, 1.45f, GameUiPalette.ACCENT_GOLD)

        for (i in order.indices) {
            val arch = order[i]
            val cy = card.top - 139f - i * 40f
            GameUiPrimitives.drawLeftText(batch, font, layout, "${i + 1}.", card.x + 50f, cy, 1.05f, GameUiPalette.ACCENT_GOLD)
            val label = if (arch == TruckArchetype.PLAYER_RED) "${arch.displayName} (YOU)" else arch.displayName
            GameUiPrimitives.drawLeftText(batch, font, layout, label, card.x + 104f, cy, 1.0f, GameUiPalette.TEXT_PRIMARY)
            GameUiPrimitives.drawRightText(batch, font, layout, "${champ.totalPoints[arch.ordinal]} PTS", card.right - 50f, cy, 1.05f, GameUiPalette.ACCENT_PRIMARY)
        }

        GameUiPrimitives.drawCenteredText(
            batch,
            font,
            layout,
            "TOTAL TROPHIES: ${save.championshipsWon}  |  BEST: ${save.bestChampionshipPoints} PTS",
            card.centerX,
            card.y + 98f,
            0.9f,
            GameUiPalette.ACCENT_SUCCESS,
        )
        GameUiPrimitives.drawCenteredText(batch, font, layout, "NEW SEASON", controls[0].rect.centerX, controls[0].rect.centerY, 1.1f, GameUiPalette.TEXT_DARK)
        GameUiPrimitives.drawCenteredText(batch, font, layout, "MAIN MENU", controls[1].rect.centerX, controls[1].rect.centerY, 1.1f, GameUiPalette.TEXT_PRIMARY)
        batch.end()
    }

    private fun renderSettings(
        batch: SpriteBatch,
        shapes: ShapeRenderer,
        font: BitmapFont,
        save: SaveRepository,
        confirmReset: Boolean,
        leftX: Float,
        bottomY: Float,
        viewW: Float,
        viewH: Float,
    ) {
        val card = DirtUiControls.settingsCardRect()
        val controls = DirtUiControls.settingsControls(confirmReset)
        GameUiPrimitives.drawModalBackdropAndCard(shapes, leftX, bottomY, viewW, viewH, card, GameUiPalette.ACCENT_PRIMARY)

        GameUiPrimitives.enableAlphaBlend()
        shapes.begin(ShapeRenderer.ShapeType.Filled)
        for (i in controls.indices) {
            val c = controls[i]
            when (c.id) {
                "settings_close" -> {
                    GameUiPrimitives.drawFramedCard(shapes, c.rect, GameUiPalette.SURFACE_ELEVATED, GameUiPalette.BORDER_SUBTLE, 12f, 1.5f)
                    UiIcons.drawCloseX(shapes, c.rect.centerX, c.rect.centerY, 22f, GameUiPalette.TEXT_PRIMARY)
                }
                "settings_reset", "settings_reset_confirm" -> {
                    GameUiPrimitives.drawFramedCard(shapes, c.rect, GameUiPalette.SURFACE_ELEVATED, GameUiPalette.ACCENT_DANGER, 12f, 2f)
                }
                "settings_reset_cancel" -> {
                    GameUiPrimitives.drawFramedCard(shapes, c.rect, GameUiPalette.ACCENT_PRIMARY, GameUiPalette.TEXT_PRIMARY, 12f, 2f)
                }
                else -> {
                    val active = when (c.id) {
                        "settings_sound" -> save.settings.soundEnabled
                        "settings_music" -> save.settings.musicEnabled
                        "settings_haptics" -> save.settings.hapticsEnabled
                        "settings_reduced_motion" -> save.settings.reducedMotion
                        "settings_steering" -> true
                        else -> false
                    }
                    val border = if (active) GameUiPalette.ACCENT_PRIMARY else GameUiPalette.BORDER_SUBTLE
                    GameUiPrimitives.drawFramedCard(shapes, c.rect, GameUiPalette.SURFACE_ELEVATED, border, 12f, 1.5f)
                }
            }
        }
        shapes.end()

        batch.begin()
        GameUiPrimitives.drawCenteredText(batch, font, layout, "SETTINGS", card.centerX, card.top - 34f, 1.55f, GameUiPalette.TEXT_PRIMARY)

        if (confirmReset) {
            GameUiPrimitives.drawCenteredText(batch, font, layout, "CLEAR ALL SAVED PROGRESS?", card.centerX, card.centerY + 42f, 1.3f, GameUiPalette.ACCENT_DANGER)
            GameUiPrimitives.drawCenteredText(batch, font, layout, "Resets Championship season, cash, upgrades, and best laps.", card.centerX, card.centerY + 6f, 0.95f, GameUiPalette.TEXT_SECONDARY)
            GameUiPrimitives.drawCenteredText(batch, font, layout, "CANCEL", controls[1].rect.centerX, controls[1].rect.centerY, 1.15f, GameUiPalette.TEXT_DARK)
            GameUiPrimitives.drawCenteredText(batch, font, layout, "CLEAR SAVE", controls[2].rect.centerX, controls[2].rect.centerY, 1.15f, GameUiPalette.ACCENT_DANGER)
        } else {
            val s = save.settings
            drawSettingLabel(batch, font, controls[1].rect, "SOUND SFX", if (s.soundEnabled) "ON" else "OFF", s.soundEnabled)
            drawSettingLabel(batch, font, controls[2].rect, "MUSIC", if (s.musicEnabled) "ON" else "OFF", s.musicEnabled)
            drawSettingLabel(batch, font, controls[3].rect, "HAPTICS", if (s.hapticsEnabled) "ON" else "OFF", s.hapticsEnabled)
            drawSettingLabel(batch, font, controls[4].rect, "REDUCED MOTION", if (s.reducedMotion) "ON" else "OFF", s.reducedMotion)

            val steerStr = if (s.steeringMode == SteeringMode.WHEEL) "VIRTUAL WHEEL" else "LEFT / RIGHT BUTTONS"
            drawSettingLabel(batch, font, controls[5].rect, "STEERING MODE", steerStr, true)

            GameUiPrimitives.drawCenteredText(batch, font, layout, "ABOUT DIRT THUNDER (v${bridge.appVersionName})", controls[6].rect.centerX, controls[6].rect.centerY, 0.95f, GameUiPalette.TEXT_PRIMARY)
            GameUiPrimitives.drawCenteredText(batch, font, layout, "PRIVACY POLICY", controls[7].rect.centerX, controls[7].rect.centerY, 0.98f, GameUiPalette.TEXT_PRIMARY)
            GameUiPrimitives.drawCenteredText(batch, font, layout, bridge.rateAppSubtitle.uppercase(), controls[8].rect.centerX, controls[8].rect.centerY, 0.95f, GameUiPalette.ACCENT_PRIMARY)
            GameUiPrimitives.drawCenteredText(batch, font, layout, "RESET SAVE DATA", controls[9].rect.centerX, controls[9].rect.centerY, 0.98f, GameUiPalette.ACCENT_DANGER)
        }
        batch.end()
    }

    private fun drawSettingLabel(batch: SpriteBatch, font: BitmapFont, rect: HitRect, title: String, value: String, enabled: Boolean) {
        GameUiPrimitives.drawLeftText(batch, font, layout, title, rect.x + 18f, rect.centerY, 0.98f, GameUiPalette.TEXT_PRIMARY)
        val col = if (enabled) GameUiPalette.ACCENT_SUCCESS else GameUiPalette.TEXT_SECONDARY
        GameUiPrimitives.drawRightText(batch, font, layout, value, rect.right - 18f, rect.centerY, 1.0f, col)
    }

    private fun renderAbout(
        batch: SpriteBatch,
        shapes: ShapeRenderer,
        font: BitmapFont,
        leftX: Float,
        bottomY: Float,
        viewW: Float,
        viewH: Float,
    ) {
        val card = DirtUiControls.aboutCardRect()
        val controls = DirtUiControls.aboutControls()
        GameUiPrimitives.drawModalBackdropAndCard(shapes, leftX, bottomY, viewW, viewH, card, GameUiPalette.ACCENT_GOLD)

        GameUiPrimitives.enableAlphaBlend()
        shapes.begin(ShapeRenderer.ShapeType.Filled)
        // Trust pill
        GameUiPrimitives.drawFramedCard(shapes, aboutTrustRect, GameUiPalette.SURFACE_ELEVATED, GameUiPalette.ACCENT_SUCCESS, 16f, 1.5f)

        for (i in controls.indices) {
            val c = controls[i]
            if (c.id == "about_close") {
                GameUiPrimitives.drawFramedCard(shapes, c.rect, GameUiPalette.SURFACE_ELEVATED, GameUiPalette.BORDER_SUBTLE, 12f, 1.5f)
                UiIcons.drawCloseX(shapes, c.rect.centerX, c.rect.centerY, 22f, GameUiPalette.TEXT_PRIMARY)
            } else {
                GameUiPrimitives.drawFramedCard(shapes, c.rect, GameUiPalette.SURFACE_ELEVATED, GameUiPalette.ACCENT_PRIMARY, 12f, 1.5f)
            }
        }
        shapes.end()

        batch.begin()
        val logo = sprites.happyPuppyLogo
        val logoH = 74f
        val logoW = logoH * (logo.width.toFloat() / maxOf(1f, logo.height.toFloat()))
        batch.draw(logo, card.centerX - logoW * 0.5f, card.top - 102f, logoW, logoH)

        GameUiPrimitives.drawCenteredText(batch, font, layout, "DIRT THUNDER", card.centerX, card.top - 126f, 1.6f, GameUiPalette.ACCENT_GOLD)
        GameUiPrimitives.drawCenteredText(
            batch,
            font,
            layout,
            "v${bridge.appVersionName} (${bridge.appVersionCode})",
            card.centerX,
            card.top - 158f,
            0.98f,
            GameUiPalette.ACCENT_PRIMARY,
        )
        GameUiPrimitives.drawCenteredText(
            batch,
            font,
            layout,
            "16-bit floodlit off-road stadium arcade racing.",
            card.centerX,
            card.top - 190f,
            0.95f,
            GameUiPalette.TEXT_SECONDARY,
        )
        GameUiPrimitives.drawCenteredText(
            batch,
            font,
            layout,
            "Offline - Ad-free - No data collected",
            card.centerX,
            aboutTrustRect.centerY,
            0.92f,
            GameUiPalette.ACCENT_SUCCESS,
        )

        GameUiPrimitives.drawCenteredText(batch, font, layout, "PRIVACY POLICY", controls[1].rect.centerX, controls[1].rect.centerY, 0.98f, GameUiPalette.TEXT_PRIMARY)
        GameUiPrimitives.drawCenteredText(batch, font, layout, bridge.rateAppSubtitle.uppercase(), controls[2].rect.centerX, controls[2].rect.centerY, 0.92f, GameUiPalette.ACCENT_PRIMARY)

        GameUiPrimitives.drawCenteredText(batch, font, layout, "Happy Puppy Apps", card.centerX, card.y + 28f, 0.95f, GameUiPalette.TEXT_SECONDARY)
        batch.end()
    }

    private fun drawTrackMinimap(
        shapes: ShapeRenderer,
        track: BakedTrack,
        x: Float,
        y: Float,
        w: Float,
        h: Float,
        color: Color,
    ) {
        val wps = track.waypoints
        val n = wps.size
        shapes.color = color
        val step = 2
        for (i in 0 until n step step) {
            val a = wps[i]
            val b = wps[(i + step) % n]
            val ax = x + ((a.x - 100f) / 760f).coerceIn(0f, 1f) * w
            val ay = y + ((a.y - 90f) / 360f).coerceIn(0f, 1f) * h
            val bx = x + ((b.x - 100f) / 760f).coerceIn(0f, 1f) * w
            val by = y + ((b.y - 90f) / 360f).coerceIn(0f, 1f) * h
            shapes.rectLine(ax, ay, bx, by, 3.2f)
        }
        // Start line dot
        val s = track.startLineCenter
        val sx = x + ((s.x - 100f) / 760f).coerceIn(0f, 1f) * w
        val sy = y + ((s.y - 90f) / 360f).coerceIn(0f, 1f) * h
        shapes.color = GameUiPalette.ACCENT_GOLD
        shapes.circle(sx, sy, 3.5f, 10)
    }

    private fun truckSwatchColor(archetype: TruckArchetype): Color = when (archetype) {
        TruckArchetype.PLAYER_RED -> GameUiPalette.TRUCK_RED
        TruckArchetype.STEEL_ACE -> GameUiPalette.TRUCK_STEEL
        TruckArchetype.COBALT_BRAWLER -> GameUiPalette.TRUCK_BLUE
        TruckArchetype.AMBER_DRIFTER -> GameUiPalette.TRUCK_AMBER
    }

    companion object {
        private val LOCKED_TILE_FILL = Color(0.08f, 0.11f, 0.20f, 0.9f)
        private val LOCKED_TILE_BORDER = Color(0.18f, 0.22f, 0.34f, 0.8f)
        private val UNAFFORDABLE_SHOP_FILL = Color(0.08f, 0.11f, 0.20f, 0.92f)
        private val SHOP_STATS = arrayOf(
            UpgradeStat.TOP_SPEED,
            UpgradeStat.ACCEL,
            UpgradeStat.TIRES,
            UpgradeStat.SHOCKS,
            UpgradeStat.NITRO,
        )
    }
}
