package org.valkyrienskies.eureka.util

import io.mockk.every
import io.mockk.mockk
import net.minecraft.SharedConstants
import net.minecraft.core.BlockPos
import net.minecraft.server.Bootstrap
import net.minecraft.server.level.ServerLevel
import net.minecraft.world.entity.player.Player
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeAll
import org.junit.jupiter.api.Test

class VanillaShipBlockAccessTest {
    companion object {
        @BeforeAll @JvmStatic fun bootstrap() {
            SharedConstants.tryDetectVersion()
            Bootstrap.bootStrap()
        }
    }

    @Test fun `vanilla restrictions and current player state apply without a claims mod`() {
        val level = mockk<ServerLevel>()
        val player = mockk<Player>()
        val pos = BlockPos(15, 70, 0)
        val access = ShipBlockAccess(level, player, null)
        every { player.level() } returns level
        every { player.mayBuild() } returns true
        every { player.isSpectator } returns false
        every { player.isAlive } returns true
        every { level.isInWorldBounds(pos) } returns true
        every { level.mayInteract(player, pos) } returns true
        assertTrue(access.canRemove(pos))
        assertTrue(access.canPlace(pos))
        every { level.mayInteract(player, pos) } returns false
        assertFalse(access.canRemove(pos))
        every { level.mayInteract(player, pos) } returns true
        every { player.mayBuild() } returns false
        assertFalse(access.canPlace(pos))
        every { player.mayBuild() } returns true
        every { player.isSpectator } returns true
        assertFalse(access.canPlace(pos))
        every { player.isSpectator } returns false
        every { player.isAlive } returns false
        assertFalse(access.canPlace(pos))
        every { player.isAlive } returns true
        every { player.level() } returns mockk<ServerLevel>()
        assertFalse(access.canRemove(pos))
    }
}
