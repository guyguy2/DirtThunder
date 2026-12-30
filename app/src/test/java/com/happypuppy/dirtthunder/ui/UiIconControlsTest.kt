package com.happypuppy.dirtthunder.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Verifies HappyPuppyApps 3-tier icon-first button rules across every screen:
 * - Every control has >= 48 virtual units width and height
 * - Every pair of controls on a screen has >= 8 virtual units separation (zero overlap)
 * - Every control has a unique non-blank ID and accessible contentDescription
 */
class UiIconControlsTest {

    @Test
    fun allScreenControlRegistriesMeetTouchTargetGapAndA11yStandards() {
        val screens: List<Pair<String, List<UiControlSpec>>> = listOf(
            "HUD" to DirtUiControls.hudControls(),
            "TITLE" to DirtUiControls.titleControls(),
            "PAUSE" to DirtUiControls.pauseControls(),
            "SPEED_SHOP" to DirtUiControls.speedShopControls(),
            "SETTINGS" to DirtUiControls.settingsControls(confirmResetVisible = false),
            "SETTINGS_RESET_CONFIRM" to DirtUiControls.settingsControls(confirmResetVisible = true),
            "ABOUT" to DirtUiControls.aboutControls(),
            "QUICK_RACE" to DirtUiControls.quickRaceControls(),
            "HEAT_RESULT" to DirtUiControls.heatResultControls(),
            "CHAMPIONSHIP_WIN" to DirtUiControls.championshipWinControls(),
        )

        for ((screenName, controls) in screens) {
            assertTrue("$screenName must have at least 2 controls", controls.size >= 2)
            val ids = HashSet<String>()
            for (c in controls) {
                assertTrue("$screenName duplicate id ${c.id}", ids.add(c.id))
                assertTrue("$screenName control ${c.id} needs contentDescription", c.contentDescription.isNotBlank())
                assertTrue(
                    "$screenName control ${c.id} width ${c.rect.w} < ${DirtUiControls.MIN_TOUCH_TARGET}",
                    c.rect.w >= DirtUiControls.MIN_TOUCH_TARGET,
                )
                assertTrue(
                    "$screenName control ${c.id} height ${c.rect.h} < ${DirtUiControls.MIN_TOUCH_TARGET}",
                    c.rect.h >= DirtUiControls.MIN_TOUCH_TARGET,
                )
            }

            for (i in controls.indices) {
                for (j in i + 1 until controls.size) {
                    val a = controls[i]
                    val b = controls[j]
                    assertFalse(
                        "$screenName controls ${a.id} and ${b.id} overlap",
                        a.rect.overlaps(b.rect),
                    )
                    val gap = a.rect.minGapTo(b.rect)
                    assertTrue(
                        "$screenName gap between ${a.id} and ${b.id} is $gap (< ${DirtUiControls.MIN_GAP})",
                        gap >= DirtUiControls.MIN_GAP,
                    )
                }
            }
        }
    }

    @Test
    fun tier1IconOnlyControlsUsedForUniversalUtilityActions() {
        val hud = DirtUiControls.hudControls().associateBy { it.id }
        assertEquals(ControlTier.TIER1_ICON_ONLY, hud["hud_pause"]?.tier)
        assertEquals(ControlTier.TIER1_ICON_ONLY, hud["hud_mute"]?.tier)

        val settings = DirtUiControls.settingsControls().associateBy { it.id }
        assertEquals(ControlTier.TIER1_ICON_ONLY, settings["settings_close"]?.tier)

        val about = DirtUiControls.aboutControls().associateBy { it.id }
        assertEquals(ControlTier.TIER1_ICON_ONLY, about["about_close"]?.tier)
    }

    @Test
    fun startupSplashSupportsSkipAndReducedMotion() {
        val splash = StartupSplashController()
        assertTrue(splash.isActive)
        splash.step(0.016f, reducedMotion = false)
        assertTrue(splash.contentAlpha > 0f)
        assertTrue(splash.skip())
        assertFalse(splash.isActive)
        assertFalse(splash.skip())
    }

    @Test
    fun modalReturnTrackerPreventsSettingsAboutSoftLock() {
        val tracker = ModalReturnTracker()

        // TITLE -> SETTINGS -> ABOUT -> close -> SETTINGS -> close -> TITLE
        assertEquals(com.happypuppy.dirtthunder.sim.GamePhase.SETTINGS, tracker.openSettings(com.happypuppy.dirtthunder.sim.GamePhase.TITLE))
        assertEquals(com.happypuppy.dirtthunder.sim.GamePhase.ABOUT, tracker.openAbout(com.happypuppy.dirtthunder.sim.GamePhase.SETTINGS))
        assertEquals(com.happypuppy.dirtthunder.sim.GamePhase.SETTINGS, tracker.closeAbout())
        assertEquals(com.happypuppy.dirtthunder.sim.GamePhase.TITLE, tracker.closeSettings())

        // PAUSED -> SETTINGS -> ABOUT -> close -> ABOUT -> close -> close -> PAUSED
        assertEquals(com.happypuppy.dirtthunder.sim.GamePhase.SETTINGS, tracker.openSettings(com.happypuppy.dirtthunder.sim.GamePhase.PAUSED))
        assertEquals(com.happypuppy.dirtthunder.sim.GamePhase.ABOUT, tracker.openAbout(com.happypuppy.dirtthunder.sim.GamePhase.SETTINGS))
        assertEquals(com.happypuppy.dirtthunder.sim.GamePhase.SETTINGS, tracker.closeAbout())
        assertEquals(com.happypuppy.dirtthunder.sim.GamePhase.ABOUT, tracker.openAbout(com.happypuppy.dirtthunder.sim.GamePhase.SETTINGS))
        assertEquals(com.happypuppy.dirtthunder.sim.GamePhase.SETTINGS, tracker.closeAbout())
        assertEquals(com.happypuppy.dirtthunder.sim.GamePhase.PAUSED, tracker.closeSettings())

        // Direct TITLE -> ABOUT -> close -> TITLE
        assertEquals(com.happypuppy.dirtthunder.sim.GamePhase.ABOUT, tracker.openAbout(com.happypuppy.dirtthunder.sim.GamePhase.TITLE))
        assertEquals(com.happypuppy.dirtthunder.sim.GamePhase.TITLE, tracker.closeAbout())
    }

    @Test
    fun topHudBarNeverOverlapsAcross16x9And20x9WithDisplayCutouts() {
        val viewports = listOf(
            Triple("16:9", 0f, 960f),
            Triple("20:9", -126f, 1086f),
        )
        val insets = listOf(0f, 28f, 56f)

        for ((label, worldLeft, worldRight) in viewports) {
            for (leftInset in insets) {
                for (rightInset in insets) {
                    val layout = DirtUiControls.hudTopBarLayout(
                        worldLeft = worldLeft,
                        worldRight = worldRight,
                        worldTop = 540f,
                        leftInset = leftInset,
                        rightInset = rightInset,
                        topInset = 18f,
                    )
                    val rects = listOf(
                        "leftPill" to layout.leftPill,
                        "centerPill" to layout.centerPill,
                        "hud_mute" to layout.controls[0].rect,
                        "hud_pause" to layout.controls[1].rect,
                    )
                    for ((name, rect) in rects) {
                        assertTrue(
                            "$label (L=$leftInset,R=$rightInset) $name left=${rect.x} intrudes left inset",
                            rect.x >= worldLeft + leftInset,
                        )
                        assertTrue(
                            "$label (L=$leftInset,R=$rightInset) $name right=${rect.right} intrudes right inset",
                            rect.right <= worldRight - rightInset,
                        )
                    }
                    for (i in rects.indices) {
                        for (j in i + 1 until rects.size) {
                            val (na, ra) = rects[i]
                            val (nb, rb) = rects[j]
                            assertFalse(
                                "$label (L=$leftInset,R=$rightInset) $na overlaps $nb",
                                ra.overlaps(rb),
                            )
                            val gap = ra.minGapTo(rb)
                            assertTrue(
                                "$label (L=$leftInset,R=$rightInset) gap($na, $nb)=$gap < ${DirtUiControls.MIN_GAP}",
                                gap >= DirtUiControls.MIN_GAP,
                            )
                        }
                    }
                }
            }
        }
    }
}
