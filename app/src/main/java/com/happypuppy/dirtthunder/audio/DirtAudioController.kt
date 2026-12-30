package com.happypuppy.dirtthunder.audio

import com.badlogic.gdx.Gdx
import com.badlogic.gdx.audio.Music
import com.badlogic.gdx.audio.Sound
import com.badlogic.gdx.utils.TimeUtils

enum class MusicTrack(val assetPath: String) {
    TITLE("music/theme_title.wav"),
    RACE_A("music/theme_race_a.wav"),
    RACE_B("music/theme_race_b.wav"),
    SHOP("music/theme_shop.wav"),
}

/**
 * 16-bit audio controller:
 * - 4 looping hybrid rock music tracks (-6.0 dB peak)
 * - 16 synthesized SFX clips (-0.7 dB peak), including pitch-swept seamless engine loop
 * - Per-effect cooldown caps (45-60 ms) to prevent multi-collision clipping
 * - Immediate silencing on pause / mute / Android onPause()
 */
class DirtAudioController {
    var soundEnabled: Boolean = true
        set(value) {
            field = value
            if (!value) stopEngineLoop()
        }

    var musicEnabled: Boolean = true
        set(value) {
            field = value
            if (!value) {
                activeMusic?.pause()
            } else {
                activeMusic?.let {
                    it.volume = MUSIC_VOLUME
                    if (!it.isPlaying) it.play()
                }
            }
        }

    private val musics = HashMap<MusicTrack, Music>()
    private var currentTrack: MusicTrack? = null
    private var activeMusic: Music? = null

    private var sfxEngine: Sound? = null
    private var sfxNitro: Sound? = null
    private var sfxJump: Sound? = null
    private var sfxLandSoft: Sound? = null
    private var sfxLandHard: Sound? = null
    private var sfxMud: Sound? = null
    private var sfxWater: Sound? = null
    private var sfxBump: Sound? = null
    private var sfxTire: Sound? = null
    private var sfxCash: Sound? = null
    private var sfxPickupNitro: Sound? = null
    private var sfxCountdown: Sound? = null
    private var sfxRaceGo: Sound? = null
    private var sfxLap: Sound? = null
    private var sfxFinish: Sound? = null
    private var sfxWrench: Sound? = null

    private var engineLoopId: Long = -1L

    private var lastBumpMs: Long = 0L
    private var lastTireMs: Long = 0L
    private var lastMudMs: Long = 0L
    private var lastWaterMs: Long = 0L

    fun load() {
        for (track in MusicTrack.entries) {
            try {
                val m = Gdx.audio.newMusic(Gdx.files.internal(track.assetPath))
                m.isLooping = true
                m.volume = MUSIC_VOLUME
                musics[track] = m
            } catch (_: Exception) {
            }
        }

        sfxEngine = loadSound("sfx/engine_loop.wav")
        sfxNitro = loadSound("sfx/nitro_boost.wav")
        sfxJump = loadSound("sfx/jump_launch.wav")
        sfxLandSoft = loadSound("sfx/land_soft.wav")
        sfxLandHard = loadSound("sfx/land_hard.wav")
        sfxMud = loadSound("sfx/mud_splat.wav")
        sfxWater = loadSound("sfx/water_splash.wav")
        sfxBump = loadSound("sfx/truck_bump.wav")
        sfxTire = loadSound("sfx/tire_bounce.wav")
        sfxCash = loadSound("sfx/pickup_cash.wav")
        sfxPickupNitro = loadSound("sfx/pickup_nitro.wav")
        sfxCountdown = loadSound("sfx/countdown_beep.wav")
        sfxRaceGo = loadSound("sfx/race_go_horn.wav")
        sfxLap = loadSound("sfx/lap_fanfare.wav")
        sfxFinish = loadSound("sfx/finish_victory.wav")
        sfxWrench = loadSound("sfx/shop_wrench.wav")
    }

    private fun loadSound(path: String): Sound? = try {
        Gdx.audio.newSound(Gdx.files.internal(path))
    } catch (_: Exception) {
        null
    }

    fun playMusic(track: MusicTrack) {
        if (currentTrack == track) {
            if (musicEnabled && activeMusic?.isPlaying == false) {
                activeMusic?.volume = MUSIC_VOLUME
                activeMusic?.play()
            }
            return
        }
        activeMusic?.stop()
        currentTrack = track
        activeMusic = musics[track]
        if (musicEnabled) {
            activeMusic?.volume = MUSIC_VOLUME
            activeMusic?.play()
        }
    }

    fun pauseAll() {
        stopEngineLoop()
        activeMusic?.pause()
    }

    fun resumeMusicIfAllowed() {
        if (musicEnabled) {
            activeMusic?.let {
                it.volume = MUSIC_VOLUME
                if (!it.isPlaying) it.play()
            }
        }
    }

    fun updateEngineLoop(active: Boolean, speedRatio: Float, nitroActive: Boolean) {
        val snd = sfxEngine ?: return
        if (!active || !soundEnabled) {
            stopEngineLoop()
            return
        }
        val clamped = speedRatio.coerceIn(0f, 1.4f)
        val pitch = (0.72f + clamped * 0.72f + if (nitroActive) 0.24f else 0f).coerceIn(0.65f, 1.95f)
        val vol = (0.18f + clamped * 0.14f).coerceIn(0.16f, 0.34f)
        if (engineLoopId < 0L) {
            engineLoopId = snd.loop(vol, pitch, 0f)
        } else {
            snd.setPitch(engineLoopId, pitch)
            snd.setVolume(engineLoopId, vol)
        }
    }

    fun stopEngineLoop() {
        if (engineLoopId >= 0L) {
            sfxEngine?.stop(engineLoopId)
            engineLoopId = -1L
        }
    }

    fun playCountdown(number: Int) {
        if (!soundEnabled) return
        val pitch = when (number) {
            3 -> 0.92f
            2 -> 1.00f
            else -> 1.08f
        }
        sfxCountdown?.play(0.75f, pitch, 0f)
    }

    fun playRaceGo() {
        if (!soundEnabled) return
        sfxRaceGo?.play(0.85f)
    }

    fun playNitro(isPlayer: Boolean) {
        if (!soundEnabled) return
        sfxNitro?.play(if (isPlayer) 0.85f else 0.35f, if (isPlayer) 1.0f else 1.08f, 0f)
    }

    fun playJump(isPlayer: Boolean) {
        if (!soundEnabled) return
        sfxJump?.play(if (isPlayer) 0.72f else 0.28f)
    }

    fun playLand(hard: Boolean, isPlayer: Boolean) {
        if (!soundEnabled) return
        val vol = if (isPlayer) 0.78f else 0.30f
        if (hard) sfxLandHard?.play(vol) else sfxLandSoft?.play(vol)
    }

    fun playMud(isPlayer: Boolean) {
        if (!soundEnabled) return
        val now = TimeUtils.millis()
        if (now - lastMudMs < 60L) return
        lastMudMs = now
        sfxMud?.play(if (isPlayer) 0.65f else 0.22f)
    }

    fun playWater(isPlayer: Boolean) {
        if (!soundEnabled) return
        val now = TimeUtils.millis()
        if (now - lastWaterMs < 60L) return
        lastWaterMs = now
        sfxWater?.play(if (isPlayer) 0.68f else 0.24f)
    }

    fun playBump(intensity: Float, involvesPlayer: Boolean) {
        if (!soundEnabled) return
        val now = TimeUtils.millis()
        if (now - lastBumpMs < 55L) return
        lastBumpMs = now
        val vol = (if (involvesPlayer) 0.75f else 0.28f) * intensity.coerceIn(0.4f, 1f)
        sfxBump?.play(vol, 0.92f + intensity * 0.16f, 0f)
    }

    fun playTireBounce(involvesPlayer: Boolean) {
        if (!soundEnabled) return
        val now = TimeUtils.millis()
        if (now - lastTireMs < 55L) return
        lastTireMs = now
        sfxTire?.play(if (involvesPlayer) 0.65f else 0.22f)
    }

    fun playPickupCash() {
        if (!soundEnabled) return
        sfxCash?.play(0.88f)
    }

    fun playPickupNitro() {
        if (!soundEnabled) return
        sfxPickupNitro?.play(0.88f)
    }

    fun playLap(isFinalLap: Boolean) {
        if (!soundEnabled) return
        sfxLap?.play(0.85f, if (isFinalLap) 1.12f else 1.0f, 0f)
    }

    fun playFinish() {
        if (!soundEnabled) return
        sfxFinish?.play(0.90f)
    }

    fun playShopWrench() {
        if (!soundEnabled) return
        sfxWrench?.play(0.82f)
    }

    fun dispose() {
        stopEngineLoop()
        for (m in musics.values) m.dispose()
        musics.clear()
        sfxEngine?.dispose()
        sfxNitro?.dispose()
        sfxJump?.dispose()
        sfxLandSoft?.dispose()
        sfxLandHard?.dispose()
        sfxMud?.dispose()
        sfxWater?.dispose()
        sfxBump?.dispose()
        sfxTire?.dispose()
        sfxCash?.dispose()
        sfxPickupNitro?.dispose()
        sfxCountdown?.dispose()
        sfxRaceGo?.dispose()
        sfxLap?.dispose()
        sfxFinish?.dispose()
        sfxWrench?.dispose()
    }

    companion object {
        private const val MUSIC_VOLUME = 0.56f
    }
}
