package org.valkyrienskies.eureka.block

import net.minecraft.core.BlockPos
import net.minecraft.server.level.ServerLevel
import net.minecraft.world.level.Level
import net.minecraft.world.level.block.Block
import net.minecraft.world.level.block.SoundType
import net.minecraft.world.level.block.state.BlockState
import net.minecraft.world.level.block.state.StateDefinition
import net.minecraft.world.level.block.state.properties.BlockStateProperties.POWER
import net.minecraft.world.level.material.MapColor
import org.valkyrienskies.core.api.VsBeta
import org.valkyrienskies.core.api.util.GameTickOnly
import org.valkyrienskies.eureka.api.EurekaApi
import org.valkyrienskies.eureka.api.SignalControlled
import org.valkyrienskies.eureka.ship.EurekaShipControl
import org.valkyrienskies.mod.common.getLoadedShipManagingPos
import org.valkyrienskies.mod.common.getShipManagingPos

/**
 * @param strength how many standard floaters this block is worth
 */
open class FloaterBlock @JvmOverloads constructor(
    properties: Properties = defaultProperties(),
    val strength: Int = 1
) : Block(properties), SignalControlled {

    companion object {
        @JvmStatic
        fun defaultProperties(): Properties = Properties.of().mapColor(MapColor.WOOD)
            .sound(SoundType.WOOL).strength(1.0f, 2.0f)
    }

    init {
        registerDefaultState(defaultBlockState().setValue(POWER, 0))
    }

    override fun createBlockStateDefinition(builder: StateDefinition.Builder<Block, BlockState>) {
        super.createBlockStateDefinition(builder)
        builder.add(POWER)
    }

    @OptIn(GameTickOnly::class)
    override fun onPlace(state: BlockState, level: Level, pos: BlockPos, oldState: BlockState, isMoving: Boolean) {
        super.onPlace(state, level, pos, oldState, isMoving)

        if (level.isClientSide) return
        level as ServerLevel
        // Power changes are handled in updateSignal
        if (oldState.block == this) return

        val floaterPower = (15 - state.getValue(POWER)) * strength

        val ship = level.getLoadedShipManagingPos(pos) ?: level.getShipManagingPos(pos) ?: return
        EurekaShipControl.deferUntilLoaded(ship) { it.floaters += floaterPower }
    }

    override fun neighborChanged(
        state: BlockState,
        level: Level,
        pos: BlockPos,
        block: Block,
        fromPos: BlockPos,
        isMoving: Boolean
    ) {
        super.neighborChanged(state, level, pos, block, fromPos, isMoving)
        updateSignal(state, level, pos)
    }

    @OptIn(GameTickOnly::class, VsBeta::class)
    override fun updateSignal(state: BlockState, level: Level, pos: BlockPos) {
        if (level as? ServerLevel == null) return

        val signal = EurekaApi.getSignal(level, pos)
        val currentPower = state.getValue(POWER)
        if (signal == currentPower) return

        val ship = level.getLoadedShipManagingPos(pos) ?: level.getShipManagingPos(pos)
        if (ship != null) EurekaShipControl.deferUntilLoaded(ship) { it.floaters += (currentPower - signal) * strength }

        level.setBlock(pos, state.setValue(POWER, signal), 2)
    }

    @OptIn(GameTickOnly::class, VsBeta::class)
    override fun onRemove(state: BlockState, level: Level, pos: BlockPos, newState: BlockState, isMoving: Boolean) {
        super.onRemove(state, level, pos, newState, isMoving)

        if (level.isClientSide) return
        level as ServerLevel
        // Power changes are handled in updateSignal
        if (newState.block == this) return

        val floaterPower = (15 - state.getValue(POWER)) * strength

        val ship = level.getLoadedShipManagingPos(pos) ?: level.getShipManagingPos(pos) ?: return
        EurekaShipControl.deferUntilLoaded(ship) { it.floaters -= floaterPower }
    }
}
