package org.valkyrienskies.eureka.util

import it.unimi.dsi.fastutil.ints.IntArrayList
import net.minecraft.world.entity.player.Inventory
import net.minecraft.world.inventory.AbstractContainerMenu
import net.minecraft.world.inventory.ContainerData
import net.minecraft.world.inventory.Slot
import kotlin.reflect.KProperty

fun AbstractContainerMenu.inventorySlots(addSlot: (Slot) -> Slot, inventory: Inventory) {
    repeat(3) { j ->
        repeat(9) { k ->
            addSlot(Slot(inventory, k + j * 9 + 9, 8 + k * 18, 84 + j * 18))
        }
    }

    repeat(9) { j ->
        addSlot(Slot(inventory, j, 8 + j * 18, 142))
    }
}

interface IKtContainerData : ContainerData {
    /** Claim the next data slot */
    fun nextSlot(): Int

    operator fun provideDelegate(thisRef: Any, property: KProperty<*>): ContainerDataDelegate =
        ContainerDataDelegate(nextSlot(), this)

    /**
     * A value that uses two data slots. Vanilla sends data slots as 16 bit numbers, so use this for values that
     * can go above 32767. Declare it in the same order on the block entity and the menu.
     */
    fun wide(): WideContainerDataProvider = WideContainerDataProvider(this)
}

class WideContainerDataProvider(private val containerData: IKtContainerData) {
    operator fun provideDelegate(thisRef: Any, property: KProperty<*>): WideContainerDataDelegate =
        WideContainerDataDelegate(containerData.nextSlot(), containerData.nextSlot(), containerData)
}

class WideContainerDataDelegate(private val low: Int, private val high: Int, private val containerData: ContainerData) {
    operator fun getValue(thisRef: Any, property: KProperty<*>): Int =
        (containerData.get(high) shl 16) or (containerData.get(low) and 0xFFFF)

    operator fun setValue(thisRef: Any, property: KProperty<*>, value: Int) {
        containerData.set(low, value and 0xFFFF)
        containerData.set(high, value shr 16)
    }
}

class KtContainerData : IKtContainerData {
    private var values = IntArrayList()

    override fun nextSlot(): Int {
        values.add(0)
        return values.size - 1
    }

    override fun get(i: Int): Int = values.getInt(i)

    override fun set(i: Int, value: Int) {
        values.set(i, value)
    }

    override fun getCount(): Int = values.size

    fun clone(): ClonedKtContainerData = ClonedKtContainerData(this)
}

class ClonedKtContainerData(val parent: KtContainerData) : IKtContainerData {
    private var count = 0

    override fun nextSlot(): Int = count++

    override fun get(i: Int): Int = parent.get(i)

    override fun set(i: Int, value: Int) = parent.set(i, value)

    override fun getCount(): Int = parent.count
}

class ContainerDataDelegate(private val id: Int, private val containerData: ContainerData) {

    operator fun getValue(thisRef: Any, property: KProperty<*>): Int = containerData.get(id)

    operator fun setValue(thisRef: Any, property: KProperty<*>, value: Int) = containerData.set(id, value)
}
