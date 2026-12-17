package org.valkyrienskies.eureka.api

import net.minecraft.core.BlockPos
import net.minecraft.core.Direction
import net.minecraft.server.level.ServerLevel
import net.minecraft.world.level.Level
import net.minecraft.world.level.block.state.BlockState
import org.joml.Math.lerp
import org.valkyrienskies.core.api.util.GameTickOnly
import org.valkyrienskies.eureka.EurekaConfig
import org.valkyrienskies.eureka.ship.EurekaShipControl
import org.valkyrienskies.mod.common.getLoadedShipManagingPos
import java.util.concurrent.CopyOnWriteArrayList

/**
 * Public API for Eureka addons.
 *
 * Everything in this package is considered stable; breaking changes will only happen in major Eureka versions.
 */
object EurekaApi {
    const val API_VERSION = 1

    private val signalOverrides = CopyOnWriteArrayList<SignalOverride>()

    /**
     * Get the Eureka ship control of the ship managing [pos], if the ship is loaded and has one.
     * Server side only.
     */
    @JvmStatic
    @OptIn(GameTickOnly::class)
    fun getShipControl(level: Level, pos: BlockPos): EurekaShipControl? {
        if (level !is ServerLevel) return null
        return level.getLoadedShipManagingPos(pos)?.getAttachment(EurekaShipControl::class.java)
    }

    /**
     * Add engine power to the ship managing [pos] for the current game tick.
     * Must be called every game tick the block should provide power (like Eureka's own engine).
     *
     * @param heat 0..1, how "hot" the engine is. 0 gives the minimum engine power, 1 the full engine power.
     * @param multiplier how many standard Eureka engines this source is worth.
     * @return true if the power was applied to a ship.
     */
    @JvmStatic
    @JvmOverloads
    fun addEnginePower(level: Level, pos: BlockPos, heat: Float, multiplier: Double = 1.0): Boolean {
        val control = getShipControl(level, pos) ?: return false
        addEnginePower(control, heat, multiplier)
        return true
    }

    @JvmStatic
    @JvmOverloads
    fun addEnginePower(control: EurekaShipControl, heat: Float, multiplier: Double = 1.0) {
        val h = heat.coerceIn(0f, 1f)
        control.powerLinear += lerp(
            EurekaConfig.SERVER.enginePowerLinearMin,
            EurekaConfig.SERVER.enginePowerLinear,
            h
        ) * multiplier
        control.powerAngular += lerp(
            EurekaConfig.SERVER.enginePowerAngularMin,
            EurekaConfig.SERVER.enginePowerAngular,
            h
        ) * multiplier
    }

    /**
     * Steer the ship managing [pos] like a seated player would, for the current game tick.
     * Ignored while a player is controlling the ship from a helm. Calls from several blocks in one tick are added
     * up (in any order) and clamped to -1..1; [facing] is the direction the controller faces, so controllers facing
     * different ways steer the ship the same way.
     *
     * @param forward -1..1 forward/backward impulse
     * @param left -1..1 turn impulse (positive is left)
     * @param up -1..1 vertical impulse
     */
    @JvmStatic
    fun submitControl(level: Level, pos: BlockPos, facing: Direction, forward: Float, left: Float, up: Float): Boolean {
        val control = getShipControl(level, pos) ?: return false
        control.submitExternalControl(facing, forward, left, up)
        return true
    }

    /**
     * Request a vertical velocity (m/s, positive is up) for the current game tick, used when nobody is
     * pressing up/down at a helm. The balloons of the ship are still the limit of how fast it can go up.
     * Requests from several blocks in one tick are averaged.
     */
    @JvmStatic
    fun submitVerticalVelocity(level: Level, pos: BlockPos, velocity: Double): Boolean {
        val control = getShipControl(level, pos) ?: return false
        control.submitVerticalVelocity(velocity)
        return true
    }

    /**
     * Register a redstone signal override. Eureka's ballast and floaters (and subclasses) use the highest of
     * the vanilla neighbour signal and all overrides, so an override can raise the signal but never hide real
     * redstone.
     */
    @JvmStatic
    fun registerSignalOverride(override: SignalOverride) {
        signalOverrides += override
    }

    @JvmStatic
    fun unregisterSignalOverride(override: SignalOverride) {
        signalOverrides -= override
    }

    /**
     * The signal a [SignalControlled] block at [pos] should use.
     */
    @JvmStatic
    fun getSignal(level: Level, pos: BlockPos): Int {
        var best = level.getBestNeighborSignal(pos)
        for (override in signalOverrides) {
            val s = override.getSignal(level, pos) ?: continue
            best = maxOf(best, s.coerceIn(0, 15))
        }
        return best
    }

    /**
     * Make the [SignalControlled] block at [pos] re-read its signal (call after your override changed).
     */
    @JvmStatic
    fun refreshSignal(level: Level, pos: BlockPos) {
        val state = level.getBlockState(pos)
        (state.block as? SignalControlled)?.updateSignal(state, level, pos)
    }
}

/**
 * Overrides the redstone signal seen by Eureka ballast and floaters.
 */
fun interface SignalOverride {
    /** @return the signal (0..15) to use, or null to not override. */
    fun getSignal(level: Level, pos: BlockPos): Int?
}

/**
 * A block whose behaviour depends on a redstone signal that can be overridden with [SignalOverride].
 */
interface SignalControlled {
    fun updateSignal(state: BlockState, level: Level, pos: BlockPos)
}
