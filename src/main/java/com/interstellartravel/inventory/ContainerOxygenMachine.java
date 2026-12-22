package com.interstellartravel.inventory;

import com.interstellartravel.tile.TileOxygenMachine;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.inventory.Slot;
import net.minecraft.item.ItemStack;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.SlotItemHandler;

public class ContainerOxygenMachine extends ContainerMachineBase {
    public static final int PLAYER_SLOTS = 36;
    public static final int INVENTORY_OFFSET = 12;

    private final TileOxygenMachine machine;
    private final int machineKind;

    public ContainerOxygenMachine(InventoryPlayer playerInventory, TileOxygenMachine machine, int machineKind) {
        super(playerInventory, machine, TileOxygenMachine.CONTAINER_SLOTS, 4);
        this.machine = machine;
        this.machineKind = machineKind;
        for (int index = 0; index < PLAYER_SLOTS; index++) getSlot(index).yPos += INVENTORY_OFFSET;

        IItemHandler handler = machine.getContainers();
        addSlotToContainer(new SlotItemHandler(handler, TileOxygenMachine.INPUT_CONTAINER, 9, 25));
        addSlotToContainer(new SlotItemHandler(handler, TileOxygenMachine.RETURN_CONTAINER, 9, 54));
        addSlotToContainer(new SlotItemHandler(handler, TileOxygenMachine.PRODUCT_CONTAINER, 151, 25));
        addSlotToContainer(new SlotItemHandler(handler, TileOxygenMachine.FINISHED_CONTAINER, 151, 54));
    }

    public int getMachineKind() { return machineKind; }
    public int getInputAmount() { return getSynced(0); }
    public int getOutputAmount() { return getSynced(1); }
    public int getEnergy() { return getSynced(2); }
    public int getProcessedAmount() { return getSynced(3); }

    @Override
    protected int[] readSyncValues() {
        return new int[]{machine.getInputTank().getFluidAmount(), machine.getOutputTank().getFluidAmount(),
                machine.getEnergyStored(), (int) Math.round(machine.getProgress() * TileOxygenMachine.PROCESS_RATE)};
    }

    @Override
    public ItemStack transferStackInSlot(EntityPlayer player, int index) {
        Slot slot = getSlot(index);
        if (slot == null || !slot.getHasStack()) return ItemStack.EMPTY;
        ItemStack stack = slot.getStack();
        ItemStack original = stack.copy();
        if (index >= PLAYER_SLOTS) {
            if (!mergeItemStack(stack, 0, PLAYER_SLOTS, true)) return ItemStack.EMPTY;
        } else {
            int destination = machine.hasContainerInput(stack)
                    ? TileOxygenMachine.INPUT_CONTAINER : TileOxygenMachine.PRODUCT_CONTAINER;
            ItemStack remainder = machine.getContainers().insertItem(destination, stack, false);
            if (remainder.getCount() == original.getCount()) return ItemStack.EMPTY;
            stack = remainder;
        }
        if (stack.isEmpty()) slot.putStack(ItemStack.EMPTY);
        else slot.putStack(stack);
        slot.onTake(player, original);
        return original;
    }
}
