package com.happypuppy.dirtthunder.input

import com.happypuppy.dirtthunder.sim.GamePhase
import com.happypuppy.dirtthunder.sim.SteeringMode
import com.happypuppy.dirtthunder.ui.DirtUiControls
import com.happypuppy.dirtthunder.ui.PocLayout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TouchControlControllerTest {

    @Test
    fun defaultRectsMatchSplitEdgeSteeringOn960x540() {
        val fresh = TouchControlController()
        val updated = TouchControlController().apply {
            updateLayout(0f, 0f, 0f, 0f, 960f, 0f, SteeringMode.BUTTONS)
        }
        assertEquals(updated.leftButtonRect, fresh.leftButtonRect)
        assertEquals(updated.rightButtonRect, fresh.rightButtonRect)
        assertEquals(updated.wheelRect, fresh.wheelRect)
        assertEquals(updated.brakeButtonRect, fresh.brakeButtonRect)
        assertEquals(updated.nitroButtonRect, fresh.nitroButtonRect)

        // Left sits on the left half/edge; Right sits on the right half/edge
        assertTrue(fresh.leftButtonRect.x < 100f)
        assertTrue(fresh.rightButtonRect.right > 860f)
        assertTrue(fresh.brakeButtonRect.right < fresh.nitroButtonRect.x)
        assertTrue(fresh.nitroButtonRect.right < fresh.rightButtonRect.x)
    }

    @Test
    fun buttonsModeHasNoOverlapAndMeetsTargetsAndGapsAcrossViewportsAndInsets() {
        val viewports = listOf(
            Triple("16:9", 0f, 960f),
            Triple("20:9", -126f, 1086f),
        )
        val sideInsets = listOf(0f, 28f, 56f)
        val bottomInsets = listOf(0f, 18f, 36f)
        val topInsets = listOf(0f, 22f, 44f)

        val ctrl = TouchControlController()
        for ((label, worldLeft, worldRight) in viewports) {
            for (leftInset in sideInsets) {
                for (rightInset in sideInsets) {
                    for (bottomInset in bottomInsets) {
                        for (topInset in topInsets) {
                            val ctx = "$label L=$leftInset R=$rightInset B=$bottomInset T=$topInset"
                            ctrl.updateLayout(
                                leftInset = leftInset,
                                rightInset = rightInset,
                                bottomInset = bottomInset,
                                worldLeft = worldLeft,
                                worldRight = worldRight,
                                worldBottom = 0f,
                                mode = SteeringMode.BUTTONS,
                            )

                            // Left pinned to left safe edge, Right pinned to right safe edge
                            assertEquals("$ctx left edge", worldLeft + leftInset + TouchControlController.SIDE_MARGIN, ctrl.leftButtonRect.x, 0.001f)
                            assertEquals("$ctx right edge", worldRight - rightInset - TouchControlController.SIDE_MARGIN, ctrl.rightButtonRect.right, 0.001f)

                            val topBar = DirtUiControls.hudTopBarLayout(
                                worldLeft = worldLeft,
                                worldRight = worldRight,
                                worldTop = 540f,
                                leftInset = leftInset,
                                rightInset = rightInset,
                                topInset = topInset,
                            )
                            val switcher = PocLayout.switcherRect(
                                phase = GamePhase.RACING,
                                worldLeft = worldLeft,
                                worldRight = worldRight,
                                worldTop = 540f,
                                worldBottom = 0f,
                                leftInset = leftInset,
                                rightInset = rightInset,
                                topInset = topInset,
                                bottomInset = bottomInset,
                            )

                            val touchRects = listOf(
                                "left" to ctrl.leftButtonRect,
                                "right" to ctrl.rightButtonRect,
                                "brake" to ctrl.brakeButtonRect,
                                "nitro" to ctrl.nitroButtonRect,
                            )
                            for ((name, r) in touchRects) {
                                assertTrue("$ctx $name w=${r.w} < 48", r.w >= DirtUiControls.MIN_TOUCH_TARGET)
                                assertTrue("$ctx $name h=${r.h} < 48", r.h >= DirtUiControls.MIN_TOUCH_TARGET)
                                assertTrue("$ctx $name intrudes left inset", r.x >= worldLeft + leftInset)
                                assertTrue("$ctx $name intrudes right inset", r.right <= worldRight - rightInset)
                                assertTrue("$ctx $name intrudes bottom inset", r.y >= bottomInset)
                                // Stay in bottom stadium apron clear of track sightline
                                assertTrue("$ctx $name top=${r.top} rises above bottom apron", r.top <= bottomInset + 104f)
                            }

                            val allRects = touchRects + listOf(
                                "top_leftPill" to topBar.leftPill,
                                "top_centerPill" to topBar.centerPill,
                                "top_mute" to topBar.controls[0].rect,
                                "top_pause" to topBar.controls[1].rect,
                                "poc_switcher" to switcher,
                            )
                            for (i in allRects.indices) {
                                for (j in i + 1 until allRects.size) {
                                    val (na, ra) = allRects[i]
                                    val (nb, rb) = allRects[j]
                                    assertFalse("$ctx $na overlaps $nb", ra.overlaps(rb))
                                    val gap = ra.minGapTo(rb)
                                    assertTrue("$ctx gap($na, $nb)=$gap < 8", gap >= DirtUiControls.MIN_GAP)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    @Test
    fun wheelModeKeepsActionsOnRightSafeEdgeWithNoOverlap() {
        val viewports = listOf(
            Triple("16:9", 0f, 960f),
            Triple("20:9", -126f, 1086f),
        )
        val ctrl = TouchControlController()
        for ((label, worldLeft, worldRight) in viewports) {
            for (inset in listOf(0f, 28f, 56f)) {
                ctrl.updateLayout(inset, inset, 18f, worldLeft, worldRight, 0f, SteeringMode.WHEEL)
                assertEquals("$label I=$inset nitro flush right", worldRight - inset - TouchControlController.SIDE_MARGIN, ctrl.nitroButtonRect.right, 0.001f)
                assertTrue("$label I=$inset brake left of nitro", ctrl.brakeButtonRect.right < ctrl.nitroButtonRect.x)

                val topBar = DirtUiControls.hudTopBarLayout(worldLeft, worldRight, 540f, inset, inset, 18f)
                val switcher = PocLayout.switcherRect(GamePhase.RACING, worldLeft, worldRight, 540f, 0f, inset, inset, 18f, 18f)
                val allRects = listOf(
                    "wheel" to ctrl.wheelRect,
                    "brake" to ctrl.brakeButtonRect,
                    "nitro" to ctrl.nitroButtonRect,
                    "top_leftPill" to topBar.leftPill,
                    "top_centerPill" to topBar.centerPill,
                    "top_mute" to topBar.controls[0].rect,
                    "top_pause" to topBar.controls[1].rect,
                    "poc_switcher" to switcher,
                )
                for (i in allRects.indices) {
                    for (j in i + 1 until allRects.size) {
                        val (na, ra) = allRects[i]
                        val (nb, rb) = allRects[j]
                        assertFalse("$label I=$inset $na overlaps $nb", ra.overlaps(rb))
                        assertTrue("$label I=$inset gap($na, $nb)=${ra.minGapTo(rb)}", ra.minGapTo(rb) >= DirtUiControls.MIN_GAP)
                    }
                }
            }
        }
    }

    @Test
    fun buttonsMultiTouchPointersAreStrictlyIsolated() {
        val ctrl = TouchControlController()
        ctrl.updateLayout(0f, 0f, 0f, 0f, 960f, 0f, SteeringMode.BUTTONS)

        // Hold Left (p0), Nitro (p1), Brake (p2) simultaneously
        assertTrue(ctrl.onTouchDown(ctrl.leftButtonRect.centerX, ctrl.leftButtonRect.centerY, 0, SteeringMode.BUTTONS))
        assertTrue(ctrl.onTouchDown(ctrl.nitroButtonRect.centerX, ctrl.nitroButtonRect.centerY, 1, SteeringMode.BUTTONS))
        assertTrue(ctrl.onTouchDown(ctrl.brakeButtonRect.centerX, ctrl.brakeButtonRect.centerY, 2, SteeringMode.BUTTONS))

        assertEquals(1f, ctrl.steeringOutput, 0.001f)
        assertTrue(ctrl.isLeftPressed)
        assertFalse(ctrl.isRightPressed)
        assertTrue(ctrl.isNitroHeld)
        assertTrue(ctrl.brakeHeld)
        assertTrue(ctrl.consumeNitroTrigger())
        assertFalse(ctrl.consumeNitroTrigger())

        // Dragging p0 across screen into Right/Brake/Nitro does NOT steal or misfire
        ctrl.onTouchDragged(ctrl.rightButtonRect.centerX, ctrl.rightButtonRect.centerY, 0, SteeringMode.BUTTONS)
        assertEquals(1f, ctrl.steeringOutput, 0.001f)
        assertTrue(ctrl.isLeftPressed)
        assertFalse(ctrl.isRightPressed)

        // Tap Right on a separate pointer (p3) -> last-press wins (-1f), then releasing p3 restores Left (+1f)
        assertTrue(ctrl.onTouchDown(ctrl.rightButtonRect.centerX, ctrl.rightButtonRect.centerY, 3, SteeringMode.BUTTONS))
        assertEquals(-1f, ctrl.steeringOutput, 0.001f)
        assertTrue(ctrl.isLeftPressed)
        assertTrue(ctrl.isRightPressed)

        ctrl.onTouchUp(3, SteeringMode.BUTTONS)
        assertEquals(1f, ctrl.steeringOutput, 0.001f)
        assertTrue(ctrl.isLeftPressed)
        assertFalse(ctrl.isRightPressed)
        assertTrue(ctrl.isNitroHeld)
        assertTrue(ctrl.brakeHeld)

        // Release Nitro (p1) and Brake (p2) independently
        ctrl.onTouchUp(1, SteeringMode.BUTTONS)
        assertFalse(ctrl.isNitroHeld)
        assertTrue(ctrl.brakeHeld)
        assertEquals(1f, ctrl.steeringOutput, 0.001f)

        ctrl.onTouchUp(2, SteeringMode.BUTTONS)
        assertFalse(ctrl.brakeHeld)
        assertEquals(1f, ctrl.steeringOutput, 0.001f)

        // Dragging p0 off Left keeps it latched until touchUp
        ctrl.onTouchDragged(480f, 270f, 0, SteeringMode.BUTTONS)
        assertEquals(1f, ctrl.steeringOutput, 0.001f)

        ctrl.onTouchUp(0, SteeringMode.BUTTONS)
        assertEquals(0f, ctrl.steeringOutput, 0.001f)
        assertFalse(ctrl.isLeftPressed)
    }

    @Test
    fun wheelModeDeadzoneAndMultiTouchIsolationWork() {
        val ctrl = TouchControlController()
        ctrl.updateLayout(0f, 0f, 0f, 0f, 960f, 0f, SteeringMode.WHEEL)

        // Press wheel center (p0) + Nitro (p1) + Brake (p2)
        assertTrue(ctrl.onTouchDown(ctrl.wheelRect.centerX, ctrl.wheelRect.centerY, 0, SteeringMode.WHEEL))
        assertEquals(0f, ctrl.steeringOutput, 0.001f)
        assertTrue(ctrl.onTouchDown(ctrl.nitroButtonRect.centerX, ctrl.nitroButtonRect.centerY, 1, SteeringMode.WHEEL))
        assertTrue(ctrl.onTouchDown(ctrl.brakeButtonRect.centerX, ctrl.brakeButtonRect.centerY, 2, SteeringMode.WHEEL))

        // Inside 12% deadzone stays 0
        ctrl.onTouchDragged(ctrl.wheelRect.centerX + 4f, ctrl.wheelRect.centerY, 0, SteeringMode.WHEEL)
        assertEquals(0f, ctrl.steeringOutput, 0.001f)

        // Full left drag -> +1f steeringOutput (CCW), negative visual wheel angle
        ctrl.onTouchDragged(ctrl.wheelRect.x, ctrl.wheelRect.centerY, 0, SteeringMode.WHEEL)
        assertEquals(1f, ctrl.steeringOutput, 0.01f)
        assertTrue(ctrl.wheelAngleDeg < -60f)

        // Full right drag -> -1f steeringOutput (CW), positive visual wheel angle
        ctrl.onTouchDragged(ctrl.wheelRect.right, ctrl.wheelRect.centerY, 0, SteeringMode.WHEEL)
        assertEquals(-1f, ctrl.steeringOutput, 0.01f)
        assertTrue(ctrl.wheelAngleDeg > 60f)

        // Actions unaffected
        assertTrue(ctrl.isNitroHeld)
        assertTrue(ctrl.brakeHeld)

        ctrl.reset()
        assertEquals(0f, ctrl.steeringOutput, 0.001f)
        assertFalse(ctrl.isNitroHeld)
        assertFalse(ctrl.brakeHeld)
        assertEquals(0f, ctrl.wheelAngleDeg, 0.001f)
    }

    @Test
    fun draggingOppositeControlOutsideButtonDoesNotMisfire() {
        val ctrl = TouchControlController()
        ctrl.updateLayout(0f, 0f, 0f, 0f, 960f, 0f, SteeringMode.BUTTONS)

        // Touch starts on right pad (p0), drags into nitro button (still latched to right, no nitro triggered)
        assertTrue(ctrl.onTouchDown(ctrl.rightButtonRect.centerX, ctrl.rightButtonRect.centerY, 0, SteeringMode.BUTTONS))
        ctrl.onTouchDragged(ctrl.nitroButtonRect.centerX, ctrl.nitroButtonRect.centerY, 0, SteeringMode.BUTTONS)
        assertEquals(-1f, ctrl.steeringOutput, 0.001f)
        assertFalse(ctrl.isNitroHeld)
        assertFalse(ctrl.consumeNitroTrigger())

        // Touch down on empty middle returns false
        assertFalse(ctrl.onTouchDown(480f, 60f, 1, SteeringMode.BUTTONS))
    }
}
