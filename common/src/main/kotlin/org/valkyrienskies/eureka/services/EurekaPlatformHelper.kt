package org.valkyrienskies.eureka.services

import net.minecraft.world.level.material.Fluid
import java.util.ServiceLoader

/**
 * Loader specific helpers, implemented in the Forge and Fabric modules.
 */
interface EurekaPlatformHelper {
    fun isModLoaded(modId: String): Boolean

    /**
     * The colour (0xRRGGBB) a fluid's texture is tinted with when drawn without a world, like in a GUI.
     * Client side only.
     */
    fun fluidTint(fluid: Fluid): Int

    companion object {
        @JvmStatic
        val INSTANCE: EurekaPlatformHelper by lazy {
            ServiceLoader.load(EurekaPlatformHelper::class.java).findFirst()
                .orElseThrow { IllegalStateException("No EurekaPlatformHelper found") }
        }
    }
}
