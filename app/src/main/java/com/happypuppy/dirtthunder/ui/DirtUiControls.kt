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

    fun titleCardRect(): HitRect = HitRect(250f, 86f, 460f, 368f)

    fun titleControls(): List<UiControlSpec> {
        val card = titleCardRect()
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

    fun pauseCardRect(): HitRect = HitRect(270f, 108f, 420f, 324f)

    fun pauseControls(): List<UiControlSpec> {
        val card = pauseCardRect()
        val btnW = 340f
        val bx = card.centerX - btnW * 0.5f
        return listOf(
            UiControlSpec("pause_resume", "Resume race", ControlTier.TIER3_TEXT_CTA, HitRect(bx, card.y + 188f, btnW, 52f)),
            UiControlSpec("pause_restart", "Restart heat", ControlTier.TIER3_TEXT_CTA, HitRect(bx, card.y + 124f, btnW, 50f)),
            UiControlSpec("pause_settings", "Open Settings", ControlTier.TIER1_ICON_ONLY, HitRect(bx, card.y + 52f, 54f, 50f)),
            UiControlSpec("pause_menu", "Return to Main Menu", ControlTier.TIER3_TEXT_CTA, HitRect(bx + 66f, card.y + 52f, btnW - 66f, 50f)),
        )
    }

    fun speedShopCardRect(): HitRect = HitRect(56f, 34f, 848f, 472f)

    fun speedShopControls(): List<UiControlSpec> {
        val card = speedShopCardRect()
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

    fun settingsCardRect(): HitRect = HitRect(120f, 38f, 720f, 464f)

    fun settingsControls(confirmResetVisible: Boolean = false): List<UiControlSpec> {
        val card = settingsCardRect()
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

    fun aboutCardRect(): HitRect = HitRect(210f, 52f, 540f, 436f)

    fun aboutControls(): List<UiControlSpec> {
        val card = aboutCardRect()
        val btnW = 224f
        return listOf(
            UiControlSpec("about_close", "Close About", ControlTier.TIER1_ICON_ONLY, HitRect(card.right - 64f, card.top - 62f, 48f, 48f)),
            UiControlSpec("about_privacy", "Open Privacy Policy", ControlTier.TIER3_TEXT_CTA, HitRect(card.x + 36f, card.y + 62f, btnW, 48f)),
            UiControlSpec("about_rate", "Rate on Google Play", ControlTier.TIER3_TEXT_CTA, HitRect(card.right - 36f - btnW, card.y + 62f, btnW, 48f)),
        )
    }

    fun quickRaceCardRect(): HitRect = HitRect(64f, 34f, 832f, 472f)

    fun quickRaceControls(): List<UiControlSpec> {
        val card = quickRaceCardRect()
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

    fun heatResultCardRect(): HitRect = HitRect(210f, 54f, 540f, 432f)

    fun heatResultControls(): List<UiControlSpec> {
        val card = heatResultCardRect()
        return listOf(
            UiControlSpec("result_retry", "Retry this heat", ControlTier.TIER3_TEXT_CTA, HitRect(card.x + 36f, card.y + 26f, 180f, 52f)),
            UiControlSpec("result_next", "Proceed to Speed Shop or Next", ControlTier.TIER3_TEXT_CTA, HitRect(card.right - 284f, card.y + 26f, 248f, 52f)),
        )
    }

    fun championshipWinCardRect(): HitRect = HitRect(220f, 68f, 520f, 404f)

    fun championshipWinControls(): List<UiControlSpec> {
        val card = championshipWinCardRect()
        return listOf(
            UiControlSpec("win_new", "Start New Championship", ControlTier.TIER3_TEXT_CTA, HitRect(card.x + 36f, card.y + 28f, 224f, 52f)),
            UiControlSpec("win_menu", "Return to Main Menu", ControlTier.TIER3_TEXT_CTA, HitRect(card.right - 224f, card.y + 28f, 188f, 52f)),
        )
    }
}
