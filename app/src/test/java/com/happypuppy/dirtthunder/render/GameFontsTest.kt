package com.happypuppy.dirtthunder.render

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class GameFontsTest {

    @Test
    fun tabularReadoutDetectsNumericTelemetryStrings() {
        assertTrue(GameFonts.isTabularReadout("04.5s"))
        assertTrue(GameFonts.isTabularReadout("$20K"))
        assertTrue(GameFonts.isTabularReadout("1:02.4"))
        assertTrue(GameFonts.isTabularReadout("x3"))
        assertTrue(GameFonts.isTabularReadout("v1.0.0"))
        assertTrue(GameFonts.isTabularReadout("+500"))
        assertFalse(GameFonts.isTabularReadout("DIRT THUNDER"))
        assertFalse(GameFonts.isTabularReadout("RACE TRACK"))
        assertFalse(GameFonts.isTabularReadout("CHAMPIONSHIP (16 HEATS)"))
        assertFalse(GameFonts.isTabularReadout("LAP 1/4"))
    }

    @Test
    fun bakedFontAtlasesExistInAssets() {
        val dir = File("src/main/assets/fonts")
        for (name in listOf("dt_display_lg", "dt_ui_md", "dt_mono_md")) {
            assertTrue("Missing $name.fnt", File(dir, "$name.fnt").isFile)
            assertTrue("Missing $name.png", File(dir, "$name.png").isFile)
        }
    }
}
