package com.interstellartravel.inventory;

import com.interstellartravel.api.rocket.RocketStats;
import com.interstellartravel.item.ItemPackedRocket;
import com.interstellartravel.tile.TileRocketUpgradeStation;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.inventory.Slot;
import net.minecraft.item.ItemStack;
import net.minecraftforge.items.SlotItemHandler;

public class ContainerRocketUpgradeStation extends ContainerMachineBase {
    public static final int PLAYER_SLOTS = 36;

    private final TileRocketUpgradeStation tile;

    public ContainerRocketUpgradeStation(InventoryPlayer playerInventory, TileRocketUpgradeStation tile) {
        super(playerInventory, tile, TileRocketUpgradeStation.SLOT_COUNT, 0);
        this.tile = tile;
        for (int i = 0; i < PLAYER_SLOTS; i++) {
            Slot slot = getSlot(i);
            slot.xPos += 39;
            slot.yPos += 36;
        }
        var handler = tile.getInventory();
        addSlotToContainer(new SlotItemHandler(handler, TileRocketUpgradeStation.SLOT_ROCKET, 16, 48));
        addSlotToContainer(new SlotItemHandler(handler, TileRocketUpgradeStation.SLOT_INPUT, 52, 48));
        addSlotToContainer(new SlotItemHandler(handler, TileRocketUpgradeStation.SLOT_RESULT, 100, 48) {
            @Override
            public boolean isItemValid(ItemStack stack) {
                return false;
            }
        });
    }

    public ItemStack displayedRocket() {
        ItemStack original = tile.getInventory().getStackInSlot(TileRocketUpgradeStation.SLOT_ROCKET);
        return ItemPackedRocket.isPackedRocket(original) ? original
                : tile.getInventory().getStackInSlot(TileRocketUpgradeStation.SLOT_RESULT);
    }

    public RocketStats displayedStats(ItemStack rocket) {
        if (rocket == tile.getInventory().getStackInSlot(TileRocketUpgradeStation.SLOT_RESULT)) {
            return TileRocketUpgradeStation.readStatsFrom(rocket);
        }
        return tile.displayStats(rocket, tile.getInventory().getStackInSlot(TileRocketUpgradeStation.SLOT_INPUT));
    }

    @Override
    public ItemStack transferStackInSlot(EntityPlayer player, int index) {
        if (!canInteractWith(player)) return ItemStack.EMPTY;
        Slot slot = getSlot(index);
        if (slot == null || !slot.getHasStack()) return ItemStack.EMPTY;
        ItemStack stack = slot.getStack();
        ItemStack original = stack.copy();

        if (index >= PLAYER_SLOTS) {
            if (!mergeItemStack(stack, 0, PLAYER_SLOTS, true)) return ItemStack.EMPTY;
        } else {
            int destination = ItemPackedRocket.isPackedRocket(stack)
                    ? TileRocketUpgradeStation.SLOT_ROCKET : TileRocketUpgradeStation.SLOT_INPUT;
            stack = tile.getInventory().insertItem(destination, stack, false);
            if (original.getCount() == stack.getCount()) return ItemStack.EMPTY;
        }
        slot.putStack(stack);
        slot.onTake(player, original);
        return original;
    }
}
