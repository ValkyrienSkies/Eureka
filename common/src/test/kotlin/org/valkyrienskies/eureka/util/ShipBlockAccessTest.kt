package org.valkyrienskies.eureka.util

import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import net.minecraft.SharedConstants
import net.minecraft.core.BlockPos
import net.minecraft.core.Direction
import net.minecraft.server.Bootstrap
import net.minecraft.server.level.ServerLevel
import net.minecraft.world.InteractionHand
import net.minecraft.world.entity.player.Player
import net.minecraft.world.level.block.Blocks
import net.minecraft.world.level.chunk.LevelChunk
import net.minecraft.world.level.chunk.LevelChunkSection
import org.joml.Quaterniond
import org.joml.Vector3d
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeAll
import org.junit.jupiter.api.Test
import org.valkyrienskies.core.api.ships.ServerShip
import org.valkyrienskies.core.api.util.functions.IntBinaryConsumer
import xaero.pac.common.server.claims.protection.api.IChunkProtectionAPI

class ShipBlockAccessTest {
    companion object {
        @BeforeAll @JvmStatic fun bootstrap() {
            SharedConstants.tryDetectVersion()
            Bootstrap.bootStrap()
        }
    }

    private val helm = BlockPos(15, 70, 0)
    private val claimed = helm.east()
    private val level = mockk<ServerLevel>()
    private val player = mockk<Player>()
    private val protection = mockk<IChunkProtectionAPI>()
    private val access = ShipBlockAccess(level, player, OpenPacAccess(level, player, protection))

    init {
        every { player.level() } returns level
        every { player.isAlive } returns true
        every { player.mayBuild() } returns true
        every { player.isSpectator } returns false
        every { level.isInWorldBounds(any()) } returns true
        every { level.mayInteract(player, any()) } returns true
        every {
            protection.onBlockInteraction(player, InteractionHand.MAIN_HAND, null, level, any(), Direction.UP, true, false)
        } answers { arg<BlockPos>(4) == claimed }
    }

    @Test fun `an accessible helm cannot take a protected block across a chunk border`() {
        assertTrue(access.canRemove(helm))
        assertFalse(listOf(helm, claimed).all(access::canRemove))
        assertTrue(listOf(helm, helm.west()).all(access::canRemove))
    }

    @Test fun `placement and overwriting protected blocks are both checked`() {
        every { protection.onEntityPlaceBlock(player, level, claimed) } returns true
        assertFalse(access.canPlace(claimed))
        verify(exactly = 0) { level.getBlockState(claimed) }
        every { protection.onEntityPlaceBlock(player, level, claimed) } returns false
        every { level.getBlockState(claimed) } returns Blocks.CHEST.defaultBlockState()
        assertFalse(access.canPlace(claimed))
        every { level.getBlockState(claimed) } returns Blocks.AIR.defaultBlockState()
        assertTrue(access.canPlace(claimed))
    }

    @Test fun `denial on the second projected block leaves the entire ship untouched`() {
        val ship = mockk<ServerShip>()
        every { ship.transform.shipToWorldRotation } returns Quaterniond()
        every { ship.transform.shipToWorldScaling } returns Vector3d(1.0)
        every { ship.transform.positionInShip } returns Vector3d(32.0, -64.0, 0.0)
        every { ship.transform.positionInWorld } returns Vector3d(15.0, 70.0, 0.0)
        every { ship.activeChunksSet.forEach(any()) } answers { firstArg<IntBinaryConsumer>().accept(2, 0) }
        val chunk = mockk<LevelChunk>()
        val section = mockk<LevelChunkSection>()
        every { level.getChunk(2, 0) } returns chunk
        every { level.minBuildHeight } returns -64
        every { chunk.sections } returns arrayOf(section)
        every { section.hasOnlyAir() } returns false
        every { section.getBlockState(any(), any(), any()) } returns Blocks.AIR.defaultBlockState()
        every { section.getBlockState(0, 0, 0) } returns Blocks.STONE.defaultBlockState()
        every { section.getBlockState(1, 0, 0) } returns Blocks.CHEST.defaultBlockState()
        val checked = mutableListOf<BlockPos>()
        every { protection.onEntityPlaceBlock(player, level, capture(checked)) } answers { arg<BlockPos>(2) == claimed }
        every { level.getBlockState(helm) } returns Blocks.AIR.defaultBlockState()
        assertFalse(ShipAssembler.unfillShip(level, ship, access::canPlace))
        assertEquals(listOf(helm, claimed), checked)
        verify(exactly = 0) { ship.isStatic = any() }
        verify(exactly = 0) { level.players() }
    }
}
