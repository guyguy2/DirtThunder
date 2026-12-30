package com.happypuppy.dirtthunder.render

import com.badlogic.gdx.Gdx
import com.badlogic.gdx.graphics.Texture
import com.badlogic.gdx.graphics.g2d.BitmapFont

/**
 * Crisp 2x-supersampled OFL bitmap fonts replacing libGDX's tiny 15px default BitmapFont:
 * - Space Grotesk Bold (`displayLg`) for titles & modal headers (`scale >= 1.4f`)
 * - Inter SemiBold (`uiMd`) for buttons, labels, and captions
 * - JetBrains Mono Bold (`monoMd`) for tabular numerals (`04.5s`, `$20K`, `v1.0.0`, `x3`)
 *
 * Total asset footprint ~78 KB, zero native .so libs, zero atlas bleed, natural dot kerning.
 * Falls back cleanly to the provided default [BitmapFont] if an atlas is unavailable.
 */
class GameFonts(private val fallback: BitmapFont) {
    private var displayLgFont: BitmapFont? = null
    private var uiMdFont: BitmapFont? = null
    private var monoMdFont: BitmapFont? = null
    private var loaded = false

    val isLoaded: Boolean get() = loaded

    fun load() {
        if (loaded) return
        displayLgFont = loadOne("fonts/dt_display_lg.fnt")
        uiMdFont = loadOne("fonts/dt_ui_md.fnt")
        monoMdFont = loadOne("fonts/dt_mono_md.fnt")
        loaded = displayLgFont != null && uiMdFont != null && monoMdFont != null
    }

    private fun loadOne(path: String): BitmapFont? {
        return try {
            val fh = Gdx.files.internal(path)
            if (!fh.exists()) return null
            BitmapFont(fh, false).apply {
                region.texture.setFilter(Texture.TextureFilter.Linear, Texture.TextureFilter.Linear)
                setUseIntegerPositions(false)
            }
        } catch (t: Throwable) {
            Gdx.app?.error("GameFonts", "Failed loading baked font $path", t)
            null
        }
    }

    fun selectFont(scale: Float, text: String): BitmapFont {
        if (!loaded) return fallback
        if (scale >= DISPLAY_THRESHOLD) return displayLgFont ?: fallback
        if (isTabularReadout(text)) return monoMdFont ?: fallback
        return uiMdFont ?: fallback
    }

    fun scaleFor(font: BitmapFont, logicalScale: Float): Float {
        if (!loaded || font === fallback) return logicalScale
        return when {
            font === displayLgFont -> logicalScale * DISPLAY_SCALE_RATIO
            font === monoMdFont -> logicalScale * MONO_SCALE_RATIO
            else -> logicalScale * UI_SCALE_RATIO
        }
    }

    fun dispose() {
        displayLgFont?.dispose(); displayLgFont = null
        uiMdFont?.dispose(); uiMdFont = null
        monoMdFont?.dispose(); monoMdFont = null
        loaded = false
    }

    companion object {
        private const val DISPLAY_THRESHOLD = 1.40f
        // Ratio converting legacy 15px default BitmapFont cap-height (~11vu) to baked 2x OFL atlases
        private const val DISPLAY_SCALE_RATIO = 0.285f
        private const val UI_SCALE_RATIO = 0.405f
        private const val MONO_SCALE_RATIO = 0.395f

        /**
         * Identifies compact numeric/telemetry readouts (e.g. "04.5s", "$20K", "12:34.5", "x3",
         * "LAP 1/4", "v1.0.0") so they render in JetBrains Mono with tabular digits & natural dots.
         */
        internal fun isTabularReadout(text: String): Boolean {
            if (text.isEmpty() || text.length > 10) return false
            var hasDigit = false
            for (i in text.indices) {
                val c = text[i]
                if (c in '0'..'9') {
                    hasDigit = true
                } else if (c != '.' && c != ':' && c != '$' && c != '/' && c != '-' && c != '+' && c != 'x' && c != 's' && c != 'K' && c != 'v' && c != ' ') {
                    return false
                }
            }
            return hasDigit
        }
    }
}
