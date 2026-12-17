package org.valkyrienskies.eureka.forge

import net.minecraft.core.Direction
import net.minecraft.resources.ResourceLocation
import net.minecraft.world.level.block.entity.BlockEntity
import net.minecraftforge.common.capabilities.Capability
import net.minecraftforge.common.capabilities.ForgeCapabilities
import net.minecraftforge.common.capabilities.ICapabilityProvider
import net.minecraftforge.common.util.LazyOptional
import net.minecraftforge.event.AttachCapabilitiesEvent
import net.minecraftforge.fluids.FluidStack
import net.minecraftforge.fluids.FluidType
import net.minecraftforge.fluids.capability.IFluidHandler
import org.valkyrienskies.eureka.EurekaMod
import org.valkyrienskies.eureka.blockentity.EngineBlockEntity

/**
 * Lets pipes fill the tanks of Eureka engines (and engines of addons extending [EngineBlockEntity]).
 */
object EngineFluidCapability {
    private val ID = ResourceLocation(EurekaMod.MOD_ID, "engine_tanks")

    fun attach(event: AttachCapabilitiesEvent<BlockEntity>) {
        val engine = event.`object` as? EngineBlockEntity ?: return
        val handler = LazyOptional.of<IFluidHandler> { EngineFluidHandler(engine) }
        event.addCapability(ID, object : ICapabilityProvider {
            override fun <T : Any?> getCapability(cap: Capability<T>, side: Direction?): LazyOptional<T> =
                if (cap == ForgeCapabilities.FLUID_HANDLER) handler.cast() else LazyOptional.empty()
        })
        event.addListener { handler.invalidate() }
    }
}

/**
 * Insert only fluid handler: tank 0 is the engine's fuel intake (liquid fuel is burned straight away),
 * the others are the engine's own [EngineBlockEntity.tanks].
 */
private class EngineFluidHandler(private val engine: EngineBlockEntity) : IFluidHandler {
    private val tanks get() = engine.tanks

    override fun getTanks(): Int = 1 + tanks.size

    override fun getFluidInTank(tank: Int): FluidStack {
        val t = tanks.getOrNull(tank - 1) ?: return FluidStack.EMPTY
        return if (t.isEmpty) FluidStack.EMPTY else FluidStack(t.fluid, t.amount)
    }

    override fun getTankCapacity(tank: Int): Int =
        if (tank == 0) FluidType.BUCKET_VOLUME else tanks.getOrNull(tank - 1)?.capacity ?: 0

    override fun isFluidValid(tank: Int, stack: FluidStack): Boolean {
        if (stack.hasTag()) return false
        if (tank == 0) return engine.isFluidFuel(stack.fluid)
        return tanks.getOrNull(tank - 1)?.isValid(stack.fluid) == true
    }

    override fun fill(resource: FluidStack, action: IFluidHandler.FluidAction): Int {
        if (resource.isEmpty || resource.hasTag()) return 0
        val burned = engine.insertFluidFuel(resource.fluid, resource.amount, action.simulate())
        if (burned > 0) return burned
        for (t in tanks) {
            val filled = t.fill(resource.fluid, resource.amount, action.simulate())
            if (filled > 0) return filled
        }
        return 0
    }

    override fun drain(resource: FluidStack, action: IFluidHandler.FluidAction): FluidStack = FluidStack.EMPTY

    override fun drain(maxDrain: Int, action: IFluidHandler.FluidAction): FluidStack = FluidStack.EMPTY
}
