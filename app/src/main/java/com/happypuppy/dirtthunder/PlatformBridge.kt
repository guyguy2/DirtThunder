package com.happypuppy.dirtthunder

interface HapticDriver {
    fun lightTap() {}
    fun impact(intensity: Float = 0.6f) {}
    fun boostPulse() {}
}

class PlatformBridge(
    val hapticDriver: HapticDriver = object : HapticDriver {},
    val safeInsetsPxReader: (FloatArray) -> Unit = { out -> out.fill(0f) },
    val systemReducedMotionProvider: () -> Boolean = { false },
    val appVersionName: String = "1.0.0",
    val appVersionCode: Int = 1,
    val rateAppSubtitle: String = "Rate on Google Play",
    val privacyPolicyUrl: String = "https://guyguy2.github.io/happypuppyapps/privacy-policy.html",
    val onRateApp: () -> Unit = {},
    val onOpenPrivacyPolicy: () -> Unit = {},
    val onFirstFrameRendered: () -> Unit = {},
    val onExitApp: () -> Unit = {},
)
