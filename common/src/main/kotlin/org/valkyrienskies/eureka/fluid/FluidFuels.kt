package org.valkyrienskies.eureka.fluid

import net.minecraft.world.item.ItemStack
import net.minecraft.world.item.Items
import net.minecraft.world.level.material.FlowingFluid
import net.minecraft.world.level.material.Fluid
import net.minecraft.world.level.material.Fluids
import org.valkyrienskies.eureka.registry.FuelRegistry

/**
 * Liquid fuels for engines. 1000 mB of a fluid burns as long as its bucket does as furnace fuel (lava: 20000 ticks),
 * so any mod's fuel works when its bucket is furnace fuel.
 */
object FluidFuels {
    /**
     * Burn time of 1000 mB of [fluid] in ticks (same scale as furnace fuel), or 0 if it is not a fuel.
     * Flowing variants count as their source fluid.
     */
    @JvmStatic
    fun burnTicksPerBucket(fluid: Fluid): Int {
        if (fluid == Fluids.EMPTY) return 0
        val source = (fluid as? FlowingFluid)?.source ?: fluid
        val bucket = source.bucket
        if (bucket == Items.AIR) return 0
        return FuelRegistry.INSTANCE.get(ItemStack(bucket))
    }

    @JvmStatic
    fun isFuel(fluid: Fluid): Boolean = burnTicksPerBucket(fluid) > 0
}
