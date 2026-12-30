package com.happypuppy.dirtthunder.data

import com.badlogic.gdx.Gdx
import com.badlogic.gdx.Preferences
import com.happypuppy.dirtthunder.sim.ChampionshipState
import com.happypuppy.dirtthunder.sim.SteeringMode
import com.happypuppy.dirtthunder.sim.Tuning

data class GameSettings(
    var soundEnabled: Boolean = true,
    var musicEnabled: Boolean = true,
    var hapticsEnabled: Boolean = true,
    var reducedMotion: Boolean = false,
    var steeringMode: SteeringMode = SteeringMode.BUTTONS,
)

/**
 * Atomic, corruption-safe Preferences repository for Dirt Thunder.
 */
class SaveRepository {
    private val prefs: Preferences by lazy { Gdx.app.getPreferences(PREFS_NAME) }

    val settings: GameSettings = GameSettings()
    val bestLapByTrack: FloatArray = FloatArray(Tuning.TRACK_COUNT) { 0f }
    var championshipsWon: Int = 0
    var bestChampionshipPoints: Int = 0

    fun loadAll(championship: ChampionshipState, systemReducedMotion: Boolean) {
        try {
            settings.soundEnabled = prefs.getBoolean(KEY_SOUND, true)
            settings.musicEnabled = prefs.getBoolean(KEY_MUSIC, true)
            settings.hapticsEnabled = prefs.getBoolean(KEY_HAPTICS, true)
            settings.reducedMotion = prefs.getBoolean(KEY_REDUCED_MOTION, systemReducedMotion)
            val steerName = prefs.getString(KEY_STEERING_MODE, SteeringMode.BUTTONS.name)
            settings.steeringMode = try {
                SteeringMode.valueOf(steerName)
            } catch (_: Exception) {
                SteeringMode.BUTTONS
            }

            championshipsWon = prefs.getInteger(KEY_CHAMPS_WON, 0).coerceAtLeast(0)
            bestChampionshipPoints = prefs.getInteger(KEY_BEST_POINTS, 0).coerceAtLeast(0)
            for (i in 0 until Tuning.TRACK_COUNT) {
                val lap = prefs.getFloat("best_lap_$i", 0f)
                bestLapByTrack[i] = if (lap.isFinite() && lap > 2f && lap < 300f) lap else 0f
            }

            championship.active = prefs.getBoolean(KEY_CHAMP_ACTIVE, false)
            championship.currentHeatIndex = prefs.getInteger(KEY_CHAMP_HEAT, 0)
                .coerceIn(0, Tuning.TOTAL_CHAMPIONSHIP_HEATS - 1)
            championship.cash = prefs.getInteger(KEY_CHAMP_CASH, Tuning.STARTING_CASH).coerceAtLeast(0)
            championship.nitroStock = prefs.getInteger(KEY_CHAMP_NITRO, Tuning.NITRO_START_STOCK)
                .coerceIn(0, Tuning.NITRO_MAX_STOCK)
            championship.upgrades.topSpeed = prefs.getInteger(KEY_UPG_SPEED, 0).coerceIn(0, Tuning.MAX_UPGRADE_LEVEL)
            championship.upgrades.accel = prefs.getInteger(KEY_UPG_ACCEL, 0).coerceIn(0, Tuning.MAX_UPGRADE_LEVEL)
            championship.upgrades.tires = prefs.getInteger(KEY_UPG_TIRES, 0).coerceIn(0, Tuning.MAX_UPGRADE_LEVEL)
            championship.upgrades.shocks = prefs.getInteger(KEY_UPG_SHOCKS, 0).coerceIn(0, Tuning.MAX_UPGRADE_LEVEL)
            championship.highestTrackUnlocked = prefs.getInteger(
                KEY_HIGHEST_TRACK,
                Tuning.QUICK_RACE_INITIAL_UNLOCKED - 1,
            ).coerceIn(Tuning.QUICK_RACE_INITIAL_UNLOCKED - 1, Tuning.TRACK_COUNT - 1)
            for (i in 0 until 4) {
                championship.totalPoints[i] = prefs.getInteger("champ_pts_$i", 0).coerceAtLeast(0)
            }
        } catch (_: Exception) {
            // Safe fallback defaults already set
        }
    }

    fun saveSettings() {
        try {
            prefs.putBoolean(KEY_SOUND, settings.soundEnabled)
            prefs.putBoolean(KEY_MUSIC, settings.musicEnabled)
            prefs.putBoolean(KEY_HAPTICS, settings.hapticsEnabled)
            prefs.putBoolean(KEY_REDUCED_MOTION, settings.reducedMotion)
            prefs.putString(KEY_STEERING_MODE, settings.steeringMode.name)
            prefs.flush()
        } catch (_: Exception) {
        }
    }

    fun saveChampionship(championship: ChampionshipState) {
        try {
            prefs.putBoolean(KEY_CHAMP_ACTIVE, championship.active)
            prefs.putInteger(KEY_CHAMP_HEAT, championship.currentHeatIndex)
            prefs.putInteger(KEY_CHAMP_CASH, championship.cash)
            prefs.putInteger(KEY_CHAMP_NITRO, championship.nitroStock)
            prefs.putInteger(KEY_UPG_SPEED, championship.upgrades.topSpeed)
            prefs.putInteger(KEY_UPG_ACCEL, championship.upgrades.accel)
            prefs.putInteger(KEY_UPG_TIRES, championship.upgrades.tires)
            prefs.putInteger(KEY_UPG_SHOCKS, championship.upgrades.shocks)
            prefs.putInteger(KEY_HIGHEST_TRACK, championship.highestTrackUnlocked)
            for (i in 0 until 4) {
                prefs.putInteger("champ_pts_$i", championship.totalPoints[i])
            }
            prefs.putInteger(KEY_CHAMPS_WON, championshipsWon)
            prefs.putInteger(KEY_BEST_POINTS, bestChampionshipPoints)
            prefs.flush()
        } catch (_: Exception) {
        }
    }

    fun recordBestLap(trackIndex: Int, lapSec: Float): Boolean {
        if (trackIndex !in bestLapByTrack.indices || !lapSec.isFinite() || lapSec <= 2f) return false
        val prev = bestLapByTrack[trackIndex]
        if (prev <= 0f || lapSec < prev) {
            bestLapByTrack[trackIndex] = lapSec
            try {
                prefs.putFloat("best_lap_$trackIndex", lapSec)
                prefs.flush()
            } catch (_: Exception) {
            }
            return true
        }
        return false
    }

    fun clearAllProgress(championship: ChampionshipState) {
        championship.resetNewChampionship()
        championship.active = false
        championship.highestTrackUnlocked = Tuning.QUICK_RACE_INITIAL_UNLOCKED - 1
        championshipsWon = 0
        bestChampionshipPoints = 0
        bestLapByTrack.fill(0f)
        try {
            for (i in 0 until Tuning.TRACK_COUNT) {
                prefs.putFloat("best_lap_$i", 0f)
            }
            saveChampionship(championship)
        } catch (_: Exception) {
        }
    }

    companion object {
        private const val PREFS_NAME = "dirt_thunder_save_v1"
        private const val KEY_SOUND = "sound_enabled"
        private const val KEY_MUSIC = "music_enabled"
        private const val KEY_HAPTICS = "haptics_enabled"
        private const val KEY_REDUCED_MOTION = "reduced_motion"
        private const val KEY_STEERING_MODE = "steering_mode"
        private const val KEY_CHAMPS_WON = "championships_won"
        private const val KEY_BEST_POINTS = "best_championship_points"
        private const val KEY_CHAMP_ACTIVE = "champ_active"
        private const val KEY_CHAMP_HEAT = "champ_heat"
        private const val KEY_CHAMP_CASH = "champ_cash"
        private const val KEY_CHAMP_NITRO = "champ_nitro"
        private const val KEY_UPG_SPEED = "upg_speed"
        private const val KEY_UPG_ACCEL = "upg_accel"
        private const val KEY_UPG_TIRES = "upg_tires"
        private const val KEY_UPG_SHOCKS = "upg_shocks"
        private const val KEY_HIGHEST_TRACK = "highest_track_unlocked"
    }
}
