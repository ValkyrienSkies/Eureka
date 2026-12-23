package org.valkyrienskies.eureka.util

import net.minecraft.core.BlockPos
import net.minecraft.core.Direction
import net.minecraft.server.level.ServerLevel
import net.minecraft.world.InteractionHand
import net.minecraft.world.entity.player.Player
import org.valkyrienskies.mod.common.ValkyrienSkiesMod
import xaero.pac.common.server.api.OpenPACServerAPI
import xaero.pac.common.server.claims.protection.api.IChunkProtectionAPI

internal fun Player.canOperateHelm(level: ServerLevel) =
    level() === level && isAlive && mayBuild() && !isSpectator

internal class ShipBlockAccess(
    private val level: ServerLevel,
    private val player: Player,
    private val claims: ((BlockPos, Boolean) -> Boolean)? = if (ValkyrienSkiesMod.platformUtils.isModLoaded("openpartiesandclaims")) {
        OpenPacAccess(level, player)
    } else null
) {
    fun canRemove(pos: BlockPos) = allowed(pos, false)
    fun canPlace(pos: BlockPos) = allowed(pos, true)

    private fun allowed(pos: BlockPos, placing: Boolean): Boolean =
        player.canOperateHelm(level) && level.isInWorldBounds(pos) && level.mayInteract(player, pos) &&
            claims?.invoke(pos, placing) != false
}

internal class OpenPacAccess(
    private val level: ServerLevel,
    private val player: Player,
    private val protection: IChunkProtectionAPI = OpenPACServerAPI.get(level.server).chunkProtection
) : (BlockPos, Boolean) -> Boolean {
    override fun invoke(pos: BlockPos, placing: Boolean): Boolean {
        if (placing) {
            if (protection.onEntityPlaceBlock(player, level, pos)) return false
            if (level.getBlockState(pos).isAir) return true
        }
        return !protection.onBlockInteraction(player, InteractionHand.MAIN_HAND, null, level, pos, Direction.UP, true, false)
    }
}
