package com.happypuppy.dirtthunder.ui

import com.happypuppy.dirtthunder.sim.GamePhase

/**
 * Pure-Kotlin modal return-phase tracker that separates Settings and About return targets
 * so opening About from inside Settings never overwrites the Settings return phase.
 */
class ModalReturnTracker {
    private var settingsReturnPhase: GamePhase = GamePhase.TITLE
    private var aboutReturnPhase: GamePhase = GamePhase.TITLE

    fun openSettings(from: GamePhase): GamePhase {
        if (from != GamePhase.SETTINGS && from != GamePhase.ABOUT) {
            settingsReturnPhase = from
        }
        return GamePhase.SETTINGS
    }

    fun openAbout(from: GamePhase): GamePhase {
        if (from != GamePhase.ABOUT) {
            aboutReturnPhase = from
        }
        return GamePhase.ABOUT
    }

    fun closeAbout(): GamePhase = aboutReturnPhase

    fun closeSettings(): GamePhase = settingsReturnPhase

    fun reset() {
        settingsReturnPhase = GamePhase.TITLE
        aboutReturnPhase = GamePhase.TITLE
    }
}
