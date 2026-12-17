package org.valkyrienskies.eureka.fluid

import net.minecraft.core.registries.BuiltInRegistries
import net.minecraft.nbt.CompoundTag
import net.minecraft.resources.ResourceLocation
import net.minecraft.world.level.material.Fluid
import net.minecraft.world.level.material.Fluids

/**
 * A loader independent fluid tank in mB, used by engines. The platform code exposes it to pipes
 * (IFluidHandler on Forge, Storage<FluidVariant> on Fabric) as insert only.
 */
class EngineTank(
    private val capacitySupplier: () -> Int,
    private val validator: (Fluid) -> Boolean,
    private val onChanged: () -> Unit = {}
) {
    var fluid: Fluid = Fluids.EMPTY
        private set
    var amount: Int = 0
        private set

    val capacity: Int get() = capacitySupplier().coerceAtLeast(0)
    val isEmpty: Boolean get() = amount <= 0 || fluid == Fluids.EMPTY

    fun isValid(f: Fluid): Boolean = f != Fluids.EMPTY && validator(f)

    /** @return mB filled (or that would be filled if [simulate]) */
    fun fill(f: Fluid, mb: Int, simulate: Boolean): Int {
        if (mb <= 0 || !isValid(f)) return 0
        if (!isEmpty && fluid != f) return 0
        val filled = minOf(mb, capacity - amount).coerceAtLeast(0)
        if (!simulate && filled > 0) {
            fluid = f
            amount += filled
            onChanged()
        }
        return filled
    }

    /** @return mB drained */
    fun drain(mb: Int, simulate: Boolean): Int {
        if (isEmpty || mb <= 0) return 0
        val drained = minOf(mb, amount)
        if (!simulate) {
            amount -= drained
            if (amount <= 0) {
                amount = 0
                fluid = Fluids.EMPTY
            }
            onChanged()
        }
        return drained
    }

    /** For transactional platform wrappers */
    fun setState(f: Fluid, mb: Int) {
        fluid = if (mb <= 0) Fluids.EMPTY else f
        amount = mb.coerceAtLeast(0)
    }

    fun save(tag: CompoundTag, key: String) {
        val t = CompoundTag()
        t.putString("Fluid", BuiltInRegistries.FLUID.getKey(fluid).toString())
        t.putInt("Amount", amount)
        tag.put(key, t)
    }

    fun load(tag: CompoundTag, key: String) {
        if (!tag.contains(key)) return setState(Fluids.EMPTY, 0)
        val t = tag.getCompound(key)
        val id = ResourceLocation.tryParse(t.getString("Fluid")) ?: return setState(Fluids.EMPTY, 0)
        setState(BuiltInRegistries.FLUID.get(id), t.getInt("Amount"))
    }
}
