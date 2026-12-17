package org.valkyrienskies.eureka

import net.minecraft.core.Registry
import net.minecraft.resources.ResourceLocation
import net.minecraft.world.level.block.state.BlockState
import net.minecraft.world.level.block.state.properties.BlockStateProperties
import org.valkyrienskies.core.internal.world.chunks.VsiBlockType
import org.valkyrienskies.eureka.block.BallastBlock
import org.valkyrienskies.mod.common.BlockStateInfo
import org.valkyrienskies.mod.common.BlockStateInfoProvider

object EurekaWeights : BlockStateInfoProvider {
    override val priority: Int
        get() = 200

    override fun getBlockStateMass(blockState: BlockState): Double? {
        val block = blockState.block
        if (block is BallastBlock) {
            val full = EurekaConfig.SERVER.ballastWeight
            val none = EurekaConfig.SERVER.ballastNoWeight
            // Goes from full weight towards no weight as the redstone signal gets stronger
            val powered = (blockState.getValue(BlockStateProperties.POWER) + 1) / 16.0
            return block.weightMultiplier * (full + (none - full) * powered)
        }

        return null
    }

    override fun getBlockStateType(blockState: BlockState): VsiBlockType? {
        return null
    }

    fun register() {
        Registry.register(BlockStateInfo.REGISTRY, ResourceLocation(EurekaMod.MOD_ID, "ballast"), this)
    }
}
