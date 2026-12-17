package org.valkyrienskies.eureka.api

/**
 * Stats for engines based on Eureka's engine.
 *
 * @param powerMultiplier how many standard engines worth of power this engine gives at the same heat
 * @param fuelMultiplier multiplier on burn time of fuel (higher is more fuel efficient)
 * @param heatGainMultiplier multiplier on how fast the engine heats up
 */
data class EngineStats @JvmOverloads constructor(
    val powerMultiplier: Double = 1.0,
    val fuelMultiplier: Float = 1f,
    val heatGainMultiplier: Float = 1f
) {
    companion object {
        @JvmField
        val DEFAULT = EngineStats()
    }
}
