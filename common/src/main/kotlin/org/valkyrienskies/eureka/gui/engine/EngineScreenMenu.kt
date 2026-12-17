package org.valkyrienskies.eureka.gui.engine

import net.minecraft.world.Container
import net.minecraft.world.SimpleContainer
import net.minecraft.world.entity.player.Inventory
import net.minecraft.world.entity.player.Player
import net.minecraft.world.inventory.AbstractContainerMenu
import net.minecraft.world.inventory.FurnaceFuelSlot.isBucket
import net.minecraft.world.item.ItemStack
import org.valkyrienskies.eureka.EurekaScreens
import org.valkyrienskies.eureka.blockentity.EngineBlockEntity
import org.valkyrienskies.eureka.registry.FuelRegistry
import org.valkyrienskies.eureka.util.KtContainerData
import org.valkyrienskies.eureka.util.inventorySlots

class EngineScreenMenu(syncId: Int, playerInv: Inventory, val blockEntity: EngineBlockEntity?) :
    AbstractContainerMenu(EurekaScreens.ENGINE.get(), syncId) {

    constructor(syncId: Int, playerInv: Inventory) : this(syncId, playerInv, null)

    private val container: Container = blockEntity ?: SimpleContainer(1)
    private val data = blockEntity?.data?.clone() ?: KtContainerData()
    var heatLevel by data
    // Same order as in EngineBlockEntity
    var fuelLeft by data.wide()
    var fuelTotal by data.wide()
    var leftTankFluid by data
    var leftTankAmount by data.wide()
    var leftTankCapacity by data.wide()
    var rightTankFluid by data
    var rightTankAmount by data.wide()
    var rightTankCapacity by data.wide()

    init {
        // Add the fuel slot
        addSlot(FuelSlot(container, 0, 80, 57))

        // Make inventory
        inventorySlots(::addSlot, playerInv)

        // Synced data
        addDataSlots(data)
    }

    override fun stillValid(player: Player): Boolean = container.stillValid(player)

    override fun quickMoveStack(player: Player, index: Int): ItemStack {
        val slot = this.slots[index]
        if (slot != null && slot.hasItem() && (isBucket(slot.item) || FuelRegistry.INSTANCE.get(slot.item) > 0 )) {
            if (index != 0) {
                this.moveItemStackTo(slot.item, 0, 1, false)
                slot.setChanged()
            } else {
                slot.onTake(player, slot.item)
                this.moveItemStackTo(slot.item, 1, 37, true)
            }
        }

        return ItemStack.EMPTY
    }

    companion object {
        val factory: (syncId: Int, playerInv: Inventory) -> EngineScreenMenu = ::EngineScreenMenu
    }
}
