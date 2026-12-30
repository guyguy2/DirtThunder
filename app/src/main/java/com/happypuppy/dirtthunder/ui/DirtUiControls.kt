package com.happypuppy.dirtthunder.ui

/**
 * Pure-Kotlin 3-tier UI control registry and layout calculator (ZERO libGDX or Android imports).
 * Tested directly by UiIconControlsTest for >= 48 touch targets, >= 8 gaps, unique IDs, and no overlaps.
 */
data class HitRect(
    val x: Float,
    val y: Float,
    val w: Float,
    val h: Float,
) {
    val right: Float get() = x + w
    val top: Float get() = y + h
    val centerX: Float get() = x + w * 0.5f
    val centerY: Float get() = y + h * 0.5f

    fun contains(px: Float, py: Float): Boolean = px >= x && px <= right && py >= y && py <= top

    fun overlaps(other: HitRect): Boolean =
        x < other.right && right > other.x && y < other.top && top > other.y

    fun minGapTo(other: HitRect): Float {
        if (overlaps(other)) return -1f
        val dx = maxOf(0f, maxOf(other.x - right, x - other.right))
        val dy = maxOf(0f, maxOf(other.y - top, y - other.top))
        return maxOf(dx, dy)
    }
}

enum class ControlTier {
    TIER1_ICON_ONLY,
    TIER2_ICON_AND_LABEL,
    TIER3_TEXT_CTA,
}

data class UiControlSpec(
    val id: String,
    val contentDescription: String,
    val tier: ControlTier,
    val rect: HitRect,
)

data class HudTopBarLayout(
    val leftPill: HitRect,
    val centerPill: HitRect,
    val controls: List<UiControlSpec>,
)

object DirtUiControls {
    const val MIN_TOUCH_TARGET = 48f
    const val MIN_GAP = 8f

    fun hudControls(worldRight: Float = 960f, worldTop: Float = 540f, rightInset: Float = 0f, topInset: Float = 0f): List<UiControlSpec> {
        val btnSize = 48f
        val y = worldTop - topInset - btnSize - 8f
        val pauseX = worldRight - rightInset - btnSize - 12f
        val muteX = pauseX - btnSize - 10f
        return listOf(
            UiControlSpec("hud_mute", "Mute or unmute audio", ControlTier.TIER1_ICON_ONLY, HitRect(muteX, y, btnSize, btnSize)),
            UiControlSpec("hud_pause", "Pause race", ControlTier.TIER1_ICON_ONLY, HitRect(pauseX, y, btnSize, btnSize)),
        )
    }

    /**
     * Responsive top HUD bar layout guaranteeing >= 10 virtual units separation between
     * [leftPill], [centerPill], and right-aligned icon controls across 16:9, 20:9, and display cutouts.
     */
    fun hudTopBarLayout(
        worldLeft: Float = 0f,
        worldRight: Float = 960f,
        worldTop: Float = 540f,
        leftInset: Float = 0f,
        rightInset: Float = 0f,
        topInset: Float = 0f,
    ): HudTopBarLayout {
        val controls = hudControls(worldRight, worldTop, rightInset, topInset)
        val muteLeft = controls[0].rect.x
        val topY = worldTop - topInset - 54f
        val safeLeft = worldLeft + leftInset + 14f
        val gap = 10f
        val available = (muteLeft - gap) - safeLeft
        val leftW = minOf(304f, (available - gap) * 0.50f).coerceAtLeast(220f)
        val centerW = minOf(280f, available - leftW - gap).coerceAtLeast(200f)
        val leftPill = HitRect(safeLeft, topY, leftW, 46f)
        val minCenterX = leftPill.right + gap
        val maxCenterX = (muteLeft - gap - centerW).coerceAtLeast(minCenterX)
        val centerX = (480f - centerW * 0.5f).coerceIn(minCenterX, maxCenterX)
        val centerPill = HitRect(centerX, topY, centerW, 46f)
        return HudTopBarLayout(leftPill, centerPill, controls)
    }

    private val TITLE_CARD = HitRect(250f, 86f, 460f, 368f)
    private val TITLE_CONTROLS: List<UiControlSpec> = buildTitleControls()
    private val PAUSE_CARD = HitRect(270f, 108f, 420f, 324f)
    private val PAUSE_CONTROLS: List<UiControlSpec> = buildPauseControls()
    private val SPEED_SHOP_CARD = HitRect(56f, 34f, 848f, 472f)
    private val SPEED_SHOP_CONTROLS: List<UiControlSpec> = buildSpeedShopControls()
    private val SETTINGS_CARD = HitRect(120f, 38f, 720f, 464f)
    private val SETTINGS_CONTROLS_DEFAULT: List<UiControlSpec> = buildSettingsControls(false)
    private val SETTINGS_CONTROLS_CONFIRM: List<UiControlSpec> = buildSettingsControls(true)
    private val ABOUT_CARD = HitRect(210f, 52f, 540f, 436f)
    private val ABOUT_CONTROLS: List<UiControlSpec> = buildAboutControls()
    private val QUICK_RACE_CARD = HitRect(64f, 34f, 832f, 472f)
    private val QUICK_RACE_CONTROLS: List<UiControlSpec> = buildQuickRaceControls()
    private val HEAT_RESULT_CARD = HitRect(210f, 54f, 540f, 432f)
    private val HEAT_RESULT_CONTROLS: List<UiControlSpec> = buildHeatResultControls()
    private val CHAMPIONSHIP_WIN_CARD = HitRect(220f, 68f, 520f, 404f)
    private val CHAMPIONSHIP_WIN_CONTROLS: List<UiControlSpec> = buildChampionshipWinControls()

    fun titleCardRect(): HitRect = TITLE_CARD

    fun titleControls(): List<UiControlSpec> = TITLE_CONTROLS

    private fun buildTitleControls(): List<UiControlSpec> {
        val card = TITLE_CARD
        val ctaW = 360f
        val ctaX = card.centerX - ctaW * 0.5f
        val iconY = card.y + 22f
        val iconSize = 50f
        val gap = 16f
        val rowW = iconSize * 3f + gap * 2f
        val rowX = card.centerX - rowW * 0.5f
        return listOf(
            UiControlSpec("title_championship", "Start or continue Championship", ControlTier.TIER3_TEXT_CTA, HitRect(ctaX, card.y + 164f, ctaW, 56f)),
            UiControlSpec("title_quick_race", "Quick Race track select", ControlTier.TIER3_TEXT_CTA, HitRect(ctaX, card.y + 96f, ctaW, 52f)),
            UiControlSpec("title_settings", "Open Settings", ControlTier.TIER1_ICON_ONLY, HitRect(rowX, iconY, iconSize, iconSize)),
            UiControlSpec("title_records", "Open Records and Quick Race stats", ControlTier.TIER1_ICON_ONLY, HitRect(rowX + iconSize + gap, iconY, iconSize, iconSize)),
            UiControlSpec("title_about", "About Dirt Thunder", ControlTier.TIER1_ICON_ONLY, HitRect(rowX + (iconSize + gap) * 2f, iconY, iconSize, iconSize)),
        )
    }

    fun pauseCardRect(): HitRect = PAUSE_CARD

    fun pauseControls(): List<UiControlSpec> = PAUSE_CONTROLS

    private fun buildPauseControls(): List<UiControlSpec> {
        val card = PAUSE_CARD
        val btnW = 340f
        val bx = card.centerX - btnW * 0.5f
        return listOf(
            UiControlSpec("pause_resume", "Resume race", ControlTier.TIER3_TEXT_CTA, HitRect(bx, card.y + 188f, btnW, 52f)),
            UiControlSpec("pause_restart", "Restart heat", ControlTier.TIER3_TEXT_CTA, HitRect(bx, card.y + 124f, btnW, 50f)),
            UiControlSpec("pause_settings", "Open Settings", ControlTier.TIER1_ICON_ONLY, HitRect(bx, card.y + 52f, 54f, 50f)),
            UiControlSpec("pause_menu", "Return to Main Menu", ControlTier.TIER3_TEXT_CTA, HitRect(bx + 66f, card.y + 52f, btnW - 66f, 50f)),
        )
    }

    fun speedShopCardRect(): HitRect = SPEED_SHOP_CARD

    fun speedShopControls(): List<UiControlSpec> = SPEED_SHOP_CONTROLS

    private fun buildSpeedShopControls(): List<UiControlSpec> {
        val card = SPEED_SHOP_CARD
        val out = ArrayList<UiControlSpec>(7)
        val tileW = 148f
        val tileH = 192f
        val gap = 14f
        val totalW = tileW * 5f + gap * 4f
        val startX = card.centerX - totalW * 0.5f
        val tileY = card.y + 104f
        val names = arrayOf("speed", "accel", "tires", "shocks", "nitro")
        val descs = arrayOf("Upgrade Top Speed", "Upgrade Acceleration", "Upgrade Tires", "Upgrade Shocks", "Buy Nitro Canister")
        for (i in 0 until 5) {
            out.add(
                UiControlSpec(
                    id = "shop_${names[i]}",
                    contentDescription = descs[i],
                    tier = ControlTier.TIER2_ICON_AND_LABEL,
                    rect = HitRect(startX + i * (tileW + gap), tileY, tileW, tileH),
                ),
            )
        }
        out.add(
            UiControlSpec(
                id = "shop_menu",
                contentDescription = "Save and return to Main Menu",
                tier = ControlTier.TIER1_ICON_ONLY,
                rect = HitRect(card.x + 24f, card.y + 22f, 54f, 52f),
            ),
        )
        out.add(
            UiControlSpec(
                id = "shop_next_race",
                contentDescription = "Start Next Championship Heat",
                tier = ControlTier.TIER3_TEXT_CTA,
                rect = HitRect(card.right - 252f, card.y + 22f, 228f, 52f),
            ),
        )
        return out
    }

    fun settingsCardRect(): HitRect = SETTINGS_CARD

    fun settingsControls(confirmResetVisible: Boolean = false): List<UiControlSpec> =
        if (confirmResetVisible) SETTINGS_CONTROLS_CONFIRM else SETTINGS_CONTROLS_DEFAULT

    private fun buildSettingsControls(confirmResetVisible: Boolean): List<UiControlSpec> {
        val card = SETTINGS_CARD
        val close = UiControlSpec(
            id = "settings_close",
            contentDescription = "Close Settings",
            tier = ControlTier.TIER1_ICON_ONLY,
            rect = HitRect(card.right - 64f, card.top - 62f, 48f, 48f),
        )
        if (confirmResetVisible) {
            return listOf(
                close,
                UiControlSpec("settings_reset_cancel", "Cancel reset save", ControlTier.TIER3_TEXT_CTA, HitRect(card.centerX - 180f, card.y + 120f, 168f, 54f)),
                UiControlSpec("settings_reset_confirm", "Confirm clear all save data", ControlTier.TIER3_TEXT_CTA, HitRect(card.centerX + 12f, card.y + 120f, 168f, 54f)),
            )
        }
        val colW = 316f
        val leftX = card.x + 32f
        val rightX = card.right - 32f - colW
        val rowH = 50f
        return listOf(
            close,
            UiControlSpec("settings_sound", "Toggle Sound Effects", ControlTier.TIER3_TEXT_CTA, HitRect(leftX, card.y + 320f, colW, rowH)),
            UiControlSpec("settings_music", "Toggle Music", ControlTier.TIER3_TEXT_CTA, HitRect(rightX, card.y + 320f, colW, rowH)),
            UiControlSpec("settings_haptics", "Toggle Haptics", ControlTier.TIER3_TEXT_CTA, HitRect(leftX, card.y + 256f, colW, rowH)),
            UiControlSpec("settings_reduced_motion", "Toggle Reduced Motion", ControlTier.TIER3_TEXT_CTA, HitRect(rightX, card.y + 256f, colW, rowH)),
            UiControlSpec("settings_steering", "Toggle Steering Buttons or Virtual Wheel", ControlTier.TIER3_TEXT_CTA, HitRect(leftX, card.y + 190f, colW * 2f + (rightX - (leftX + colW)), rowH)),
            UiControlSpec("settings_about", "Open About Dirt Thunder", ControlTier.TIER3_TEXT_CTA, HitRect(leftX, card.y + 114f, colW, rowH)),
            UiControlSpec("settings_privacy", "Open Privacy Policy", ControlTier.TIER3_TEXT_CTA, HitRect(rightX, card.y + 114f, colW, rowH)),
            UiControlSpec("settings_rate", "Rate on Google Play", ControlTier.TIER3_TEXT_CTA, HitRect(leftX, card.y + 38f, colW, rowH)),
            UiControlSpec("settings_reset", "Reset Save Data", ControlTier.TIER3_TEXT_CTA, HitRect(rightX, card.y + 38f, colW, rowH)),
        )
    }

    fun aboutCardRect(): HitRect = ABOUT_CARD

    fun aboutControls(): List<UiControlSpec> = ABOUT_CONTROLS

    private fun buildAboutControls(): List<UiControlSpec> {
        val card = ABOUT_CARD
        val btnW = 224f
        return listOf(
            UiControlSpec("about_close", "Close About", ControlTier.TIER1_ICON_ONLY, HitRect(card.right - 64f, card.top - 62f, 48f, 48f)),
            UiControlSpec("about_privacy", "Open Privacy Policy", ControlTier.TIER3_TEXT_CTA, HitRect(card.x + 36f, card.y + 62f, btnW, 48f)),
            UiControlSpec("about_rate", "Rate on Google Play", ControlTier.TIER3_TEXT_CTA, HitRect(card.right - 36f - btnW, card.y + 62f, btnW, 48f)),
        )
    }

    fun quickRaceCardRect(): HitRect = QUICK_RACE_CARD

    fun quickRaceControls(): List<UiControlSpec> = QUICK_RACE_CONTROLS

    private fun buildQuickRaceControls(): List<UiControlSpec> {
        val card = QUICK_RACE_CARD
        val out = ArrayList<UiControlSpec>(11)
        out.add(
            UiControlSpec("quick_close", "Back to Title", ControlTier.TIER1_ICON_ONLY, HitRect(card.right - 64f, card.top - 62f, 48f, 48f)),
        )
        val cols = 4
        val tileW = 182f
        val tileH = 128f
        val gapX = 14f
        val gapY = 14f
        val gridW = cols * tileW + (cols - 1) * gapX
        val startX = card.centerX - gridW * 0.5f
        val topRowY = card.y + 236f
        for (i in 0 until 8) {
            val c = i % cols
            val r = i / cols
            val x = startX + c * (tileW + gapX)
            val y = topRowY - r * (tileH + gapY)
            out.add(
                UiControlSpec(
                    id = "quick_track_$i",
                    contentDescription = "Select track ${i + 1}",
                    tier = ControlTier.TIER2_ICON_AND_LABEL,
                    rect = HitRect(x, y, tileW, tileH),
                ),
            )
        }
        out.add(
            UiControlSpec("quick_dir_toggle", "Toggle Forward or Reverse direction", ControlTier.TIER3_TEXT_CTA, HitRect(card.x + 32f, card.y + 22f, 250f, 50f)),
        )
        out.add(
            UiControlSpec("quick_start", "Start Quick Race", ControlTier.TIER3_TEXT_CTA, HitRect(card.right - 252f, card.y + 22f, 220f, 50f)),
        )
        return out
    }

    fun heatResultCardRect(): HitRect = HEAT_RESULT_CARD

    fun heatResultControls(): List<UiControlSpec> = HEAT_RESULT_CONTROLS

    private fun buildHeatResultControls(): List<UiControlSpec> {
        val card = HEAT_RESULT_CARD
        return listOf(
            UiControlSpec("result_retry", "Retry this heat", ControlTier.TIER3_TEXT_CTA, HitRect(card.x + 36f, card.y + 26f, 180f, 52f)),
            UiControlSpec("result_next", "Proceed to Speed Shop or Next", ControlTier.TIER3_TEXT_CTA, HitRect(card.right - 284f, card.y + 26f, 248f, 52f)),
        )
    }

    fun championshipWinCardRect(): HitRect = CHAMPIONSHIP_WIN_CARD

    fun championshipWinControls(): List<UiControlSpec> = CHAMPIONSHIP_WIN_CONTROLS

    private fun buildChampionshipWinControls(): List<UiControlSpec> {
        val card = CHAMPIONSHIP_WIN_CARD
        return listOf(
            UiControlSpec("win_new", "Start New Championship", ControlTier.TIER3_TEXT_CTA, HitRect(card.x + 36f, card.y + 28f, 224f, 52f)),
            UiControlSpec("win_menu", "Return to Main Menu", ControlTier.TIER3_TEXT_CTA, HitRect(card.right - 224f, card.y + 28f, 188f, 52f)),
        )
    }
}
