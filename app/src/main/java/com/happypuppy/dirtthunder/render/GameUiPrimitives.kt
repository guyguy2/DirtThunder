package com.happypuppy.dirtthunder.render

import com.badlogic.gdx.Gdx
import com.badlogic.gdx.graphics.Color
import com.badlogic.gdx.graphics.GL20
import com.badlogic.gdx.graphics.g2d.BitmapFont
import com.badlogic.gdx.graphics.g2d.GlyphLayout
import com.badlogic.gdx.graphics.g2d.SpriteBatch
import com.badlogic.gdx.graphics.glutils.ShapeRenderer
import com.happypuppy.dirtthunder.ui.HitRect

/**
 * HappyPuppyApps Option A dark-first arcade surface palette & zero-alloc drawing helpers.
 */
object GameUiPalette {
    val BG_CANVAS: Color = Color.valueOf("0B1020")
    val SURFACE_HUD: Color = Color(0.067f, 0.094f, 0.173f, 0.94f)
    val SURFACE_CARD: Color = Color(0.067f, 0.094f, 0.173f, 0.96f)
    val SURFACE_ELEVATED: Color = Color.valueOf("18223D")
    val SURFACE_PRESSED: Color = Color.valueOf("223055")
    val BORDER_SUBTLE: Color = Color.valueOf("2B3A5C")
    val SCRIM_MODAL: Color = Color(0.027f, 0.043f, 0.086f, 0.74f)

    val TEXT_PRIMARY: Color = Color.valueOf("F8FAFC")
    val TEXT_SECONDARY: Color = Color.valueOf("94A3B8")
    val TEXT_DARK: Color = Color.valueOf("0B1020")

    val ACCENT_PRIMARY: Color = Color.valueOf("22D3EE")
    val ACCENT_CLAY: Color = Color.valueOf("F97316")
    val ACCENT_WARN: Color = Color.valueOf("F59E0B")
    val ACCENT_GOLD: Color = Color.valueOf("FACC15")
    val ACCENT_DANGER: Color = Color.valueOf("FB7185")
    val ACCENT_SUCCESS: Color = Color.valueOf("34D399")

    val TRUCK_RED: Color = Color.valueOf("EF4444")
    val TRUCK_STEEL: Color = Color.valueOf("CBD5E1")
    val TRUCK_BLUE: Color = Color.valueOf("3B82F6")
    val TRUCK_AMBER: Color = Color.valueOf("F59E0B")
}

object GameUiPrimitives {
    /** Optional crisp baked OFL font router; null keeps callers on the legacy [BitmapFont]. */
    var activeFonts: GameFonts? = null

    fun enableAlphaBlend() {
        Gdx.gl.glEnable(GL20.GL_BLEND)
        Gdx.gl.glBlendFunc(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA)
    }

    fun drawRoundedRectFilled(
        shapes: ShapeRenderer,
        x: Float,
        y: Float,
        w: Float,
        h: Float,
        radius: Float,
        color: Color,
    ) {
        val r = radius.coerceAtMost(minOf(w, h) * 0.5f)
        shapes.color = color
        // Three non-overlapping rectangles + four non-overlapping quarter-circle arcs (clean translucent alpha)
        shapes.rect(x + r, y, w - 2f * r, h)
        shapes.rect(x, y + r, r, h - 2f * r)
        shapes.rect(x + w - r, y + r, r, h - 2f * r)
        if (r > 0.5f) {
            shapes.arc(x + r, y + r, r, 180f, 90f, 10)
            shapes.arc(x + w - r, y + r, r, 270f, 90f, 10)
            shapes.arc(x + w - r, y + h - r, r, 0f, 90f, 10)
            shapes.arc(x + r, y + h - r, r, 90f, 90f, 10)
        }
    }

    fun drawFramedCard(
        shapes: ShapeRenderer,
        rect: HitRect,
        fill: Color = GameUiPalette.SURFACE_CARD,
        border: Color = GameUiPalette.BORDER_SUBTLE,
        radius: Float = 16f,
        borderPx: Float = 2f,
    ) {
        drawRoundedRectFilled(
            shapes,
            rect.x - borderPx,
            rect.y - borderPx,
            rect.w + borderPx * 2f,
            rect.h + borderPx * 2f,
            radius + borderPx,
            border,
        )
        drawRoundedRectFilled(shapes, rect.x, rect.y, rect.w, rect.h, radius, fill)
    }

    fun drawModalBackdropAndCard(
        shapes: ShapeRenderer,
        leftX: Float,
        bottomY: Float,
        worldW: Float,
        worldH: Float,
        card: HitRect,
        accentBorder: Color = GameUiPalette.ACCENT_CLAY,
    ) {
        enableAlphaBlend()
        shapes.begin(ShapeRenderer.ShapeType.Filled)
        shapes.color = GameUiPalette.SCRIM_MODAL
        shapes.rect(leftX, bottomY, worldW, worldH)
        drawFramedCard(shapes, card, GameUiPalette.SURFACE_CARD, accentBorder, 16f, 2f)
        shapes.end()
    }

    fun drawCenteredText(
        batch: SpriteBatch,
        font: BitmapFont,
        layout: GlyphLayout,
        text: String,
        centerX: Float,
        centerY: Float,
        scale: Float = 1f,
        color: Color = GameUiPalette.TEXT_PRIMARY,
    ) {
        val router = activeFonts
        val f = router?.selectFont(scale, text) ?: font
        val s = router?.scaleFor(f, scale) ?: scale
        f.data.setScale(s)
        f.color = color
        layout.setText(f, text)
        f.draw(batch, layout, centerX - layout.width * 0.5f, centerY + layout.height * 0.5f)
    }

    fun drawLeftText(
        batch: SpriteBatch,
        font: BitmapFont,
        layout: GlyphLayout,
        text: String,
        x: Float,
        centerY: Float,
        scale: Float = 1f,
        color: Color = GameUiPalette.TEXT_PRIMARY,
    ) {
        val router = activeFonts
        val f = router?.selectFont(scale, text) ?: font
        val s = router?.scaleFor(f, scale) ?: scale
        f.data.setScale(s)
        f.color = color
        layout.setText(f, text)
        f.draw(batch, layout, x, centerY + layout.height * 0.5f)
    }

    fun drawRightText(
        batch: SpriteBatch,
        font: BitmapFont,
        layout: GlyphLayout,
        text: String,
        rightX: Float,
        centerY: Float,
        scale: Float = 1f,
        color: Color = GameUiPalette.TEXT_PRIMARY,
    ) {
        val router = activeFonts
        val f = router?.selectFont(scale, text) ?: font
        val s = router?.scaleFor(f, scale) ?: scale
        f.data.setScale(s)
        f.color = color
        layout.setText(f, text)
        f.draw(batch, layout, rightX - layout.width, centerY + layout.height * 0.5f)
    }
}
