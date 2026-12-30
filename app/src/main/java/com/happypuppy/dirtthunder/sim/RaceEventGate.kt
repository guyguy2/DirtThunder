package com.happypuppy.dirtthunder.sim

/**
 * Pure-Kotlin event gate that suppresses player-facing audio, haptics, screen shake,
 * and floating text popups while the background arena runs in [GameMode.ATTRACT].
 * Ambient visual particle cues (dust/mud/water/sparks) can still route to [ambientParticles].
 */
class RaceEventGate(
    private val isAttractMode: () -> Boolean,
    private val activeFeedback: RaceEventListener,
    private val ambientParticles: RaceEventListener? = null,
) : RaceEventListener {

    private fun targetForAmbient(): RaceEventListener? =
        if (isAttractMode()) ambientParticles else activeFeedback

    override fun onCountdownTick(number: Int) {
        if (!isAttractMode()) activeFeedback.onCountdownTick(number)
    }

    override fun onRaceGo() {
        if (!isAttractMode()) activeFeedback.onRaceGo()
    }

    override fun onNitroBoost(truck: TruckState) {
        if (!isAttractMode()) activeFeedback.onNitroBoost(truck)
    }

    override fun onJumpLaunch(truck: TruckState) {
        if (!isAttractMode()) activeFeedback.onJumpLaunch(truck)
    }

    override fun onLand(truck: TruckState, hardLanding: Boolean) {
        targetForAmbient()?.onLand(truck, hardLanding)
    }

    override fun onMudSplash(truck: TruckState) {
        targetForAmbient()?.onMudSplash(truck)
    }

    override fun onWaterSplash(truck: TruckState) {
        targetForAmbient()?.onWaterSplash(truck)
    }

    override fun onTruckBump(x: Float, y: Float, intensity: Float, involvesPlayer: Boolean) {
        targetForAmbient()?.onTruckBump(x, y, intensity, involvesPlayer)
    }

    override fun onTireBounce(x: Float, y: Float, involvesPlayer: Boolean) {
        targetForAmbient()?.onTireBounce(x, y, involvesPlayer)
    }

    override fun onPickupCollected(truck: TruckState, type: PickupType, x: Float, y: Float) {
        if (!isAttractMode()) activeFeedback.onPickupCollected(truck, type, x, y)
    }

    override fun onLapComplete(truck: TruckState, newLap: Int, isFinalLap: Boolean) {
        if (!isAttractMode()) activeFeedback.onLapComplete(truck, newLap, isFinalLap)
    }

    override fun onHeatFinished(playerPosition: Int, payout: Int, points: Int) {
        if (!isAttractMode()) activeFeedback.onHeatFinished(playerPosition, payout, points)
    }
}
