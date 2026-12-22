package com.interstellartravel.tile;

import com.interstellartravel.item.ItemStarChart;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.util.NonNullList;
import net.minecraftforge.items.ItemStackHandler;

public class StarChartInventory extends ItemStackHandler {
    // WindowItems encodes the entire window size as a signed short, including the backpack.
    private static final int MAX_CHARTS = Short.MAX_VALUE - 36;

    // Shift-click can empty the stack in place before the handler gets notified.
    private int lastOccupied = -1;

    public StarChartInventory() {
        super(NonNullList.create());
        stacks.add(ItemStack.EMPTY);
    }

    public int unlockedSlots() { return getSlots(); }

    public void syncUnlockedSlots(int count) {
        int size = Math.max(Math.max(1, lastOccupied + 1), Math.min(MAX_CHARTS, count));
        while (stacks.size() > size) stacks.remove(stacks.size() - 1);
        while (stacks.size() < size) stacks.add(ItemStack.EMPTY);
    }

    public boolean isUnlocked(int slot) {
        return slot >= 0 && slot < getSlots();
    }

    @Override public boolean isItemValid(int slot, ItemStack stack) {
        return isUnlocked(slot) && stack.getItem() instanceof ItemStarChart;
    }

    @Override public int getSlotLimit(int slot) { return 1; }

    @Override public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
        return isItemValid(slot, stack) ? super.insertItem(slot, stack, simulate) : stack;
    }

    @Override protected void onContentsChanged(int slot) {
        if (!getStackInSlot(slot).isEmpty()) {
            lastOccupied = Math.max(lastOccupied, slot);
            if (slot == getSlots() - 1) syncUnlockedSlots(slot + 2);
        } else if (slot == lastOccupied) {
            // Keep the vacated slot even when there are gaps before it.
            findLastOccupied(slot - 1);
            syncUnlockedSlots(slot + 1);
        }
    }

    private void findLastOccupied(int from) {
        lastOccupied = from;
        while (lastOccupied >= 0 && getStackInSlot(lastOccupied).isEmpty()) lastOccupied--;
    }

    @Override public NBTTagCompound serializeNBT() {
        NBTTagCompound tag = super.serializeNBT();
        tag.setInteger("Unlocked", getSlots());
        return tag;
    }

    @Override public void deserializeNBT(NBTTagCompound tag) {
        // Preserve gaps and the insertion slot, even when the last chart was removed.
        int size = Math.max(1, tag.getInteger("Unlocked"));
        NBTTagList items = tag.getTagList("Items", 10);
        for (int i = 0; i < items.tagCount(); i++) {
            int slot = items.getCompoundTagAt(i).getInteger("Slot");
            if (slot >= 0 && slot < MAX_CHARTS) size = Math.max(size, slot + 2);
        }
        NBTTagCompound inventory = tag.copy();
        inventory.setInteger("Size", Math.min(size, MAX_CHARTS));
        super.deserializeNBT(inventory);
        // Forge restores a fixed-size list. Subsequent insertions must be able to append.
        NonNullList<ItemStack> restored = stacks;
        stacks = NonNullList.create();
        stacks.addAll(restored);
        findLastOccupied(getSlots() - 1);
    }
}
