package org.valkyrienskies.eureka.block

import net.minecraft.core.BlockPos
import net.minecraft.core.Direction
import net.minecraft.server.level.ServerLevel
import net.minecraft.world.entity.Entity
import net.minecraft.world.entity.projectile.Projectile
import net.minecraft.world.level.Level
import net.minecraft.world.level.block.Block
import net.minecraft.world.level.block.state.BlockState
import net.minecraft.world.phys.BlockHitResult
import org.valkyrienskies.core.api.VsBeta
import org.valkyrienskies.core.api.util.GameTickOnly
import org.valkyrienskies.eureka.EurekaConfig
import org.valkyrienskies.core.api.attachment.getAttachment
import org.valkyrienskies.eureka.ship.EurekaShipControl
import org.valkyrienskies.mod.common.getLoadedShipManagingPos
import org.valkyrienskies.mod.common.getShipManagingPos
import org.valkyrienskies.mod.common.getShipObjectManagingPos

/**
 * @param strength how many standard balloons this block is worth
 */
open class BalloonBlock @JvmOverloads constructor(
    properties: Properties,
    val strength: Int = 1
) : Block(properties) {

    override fun fallOn(level: Level, state: BlockState, blockPos: BlockPos, entity: Entity, f: Float) {
        entity.causeFallDamage(f, 0.2f, entity.damageSources().fall())
    }

    @OptIn(GameTickOnly::class)
    override fun onPlace(state: BlockState, level: Level, pos: BlockPos, oldState: BlockState, isMoving: Boolean) {
        super.onPlace(state, level, pos, oldState, isMoving)

        if (level.isClientSide) return
        level as ServerLevel

        if (oldState.block == this) return

        val ship = level.getLoadedShipManagingPos(pos) ?: level.getShipManagingPos(pos) ?: return
        EurekaShipControl.deferUntilLoaded(ship) { it.balloons += strength }
    }

    @OptIn(GameTickOnly::class, VsBeta::class)
    override fun onRemove(state: BlockState, level: Level, pos: BlockPos, newState: BlockState, isMoving: Boolean) {
        super.onRemove(state, level, pos, newState, isMoving)

        if (level.isClientSide) return
        level as ServerLevel

        if (newState.block == this) return

        val ship = level.getLoadedShipManagingPos(pos) ?: level.getShipManagingPos(pos) ?: return
        EurekaShipControl.deferUntilLoaded(ship) { it.balloons -= strength }
    }

    /**
     * Whether projectiles pop this balloon.
     */
    open fun canBePopped(level: Level, state: BlockState): Boolean = true

    override fun onProjectileHit(level: Level, state: BlockState, hit: BlockHitResult, projectile: Projectile) {
        if (level.isClientSide) return
        if (!canBePopped(level, state)) return

        level.destroyBlock(hit.blockPos, false)
        Direction.entries.forEach {
            val neighbor = hit.blockPos.relative(it)
            val neighborState = level.getBlockState(neighbor)
            if (neighborState.block == this && canBePopped(level, neighborState) &&
                level.random.nextFloat() < EurekaConfig.SERVER.popSideBalloonChance
            ) {
                level.destroyBlock(neighbor, false)
            }
        }
    }
}
