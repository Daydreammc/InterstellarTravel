package com.interstellartravel.tile;

import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.NonNullList;
import net.minecraftforge.items.ItemStackHandler;

/**
 * 带 NBT 与「变更回调」的物品栏（本模组 TileEntity 通用）。
 *
 * <p>{@code ModCapabilities.StarChartHolderImpl} 内部的 {@code ItemStackHandler} 直接使用；
 * 其它机器（组装台、强化台等）用本类补齐「写进 NBT + 通知 TileEntity」两件事。</p>
 */
public class TileItemHandler extends ItemStackHandler {

    private final TileEntity owner;
    private final String nbtKey;

    public TileItemHandler(TileEntity owner, int size) {
        this(owner, size, "Items");
    }

    public TileItemHandler(TileEntity owner, int size, String nbtKey) {
        super(size);
        this.owner = owner;
        this.nbtKey = nbtKey;
    }

    public String getNbtKey() {
        return nbtKey;
    }

    /* =====================================================================
     *  变更回调
     * ===================================================================== */

    @Override
    protected void onContentsChanged(int slot) {
        if (owner != null) {
            owner.markDirty();
        }
    }

    @Override
    public void setStackInSlot(int slot, ItemStack stack) {
        super.setStackInSlot(slot, stack);
        if (owner != null) {
            owner.markDirty();
        }
    }

    @Override
    public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
        final ItemStack result = super.insertItem(slot, stack, simulate);
        if (!simulate && owner != null) {
            owner.markDirty();
        }
        return result;
    }

    @Override
    public ItemStack extractItem(int slot, int amount, boolean simulate) {
        final ItemStack result = super.extractItem(slot, amount, simulate);
        if (!simulate && owner != null) {
            owner.markDirty();
        }
        return result;
    }

    /* =====================================================================
     *  NBT / 工具
     * ===================================================================== */

    public NBTTagCompound writeToNBT(NBTTagCompound tag) {
        tag.setTag(nbtKey, serializeNBT());
        return tag;
    }

    public void readFromNBT(NBTTagCompound tag) {
        if (tag.hasKey(nbtKey)) {
            deserializeNBT(tag.getCompoundTag(nbtKey));
        }
    }

    /** 全部槽位里的非空物品（供掉落 / GUI 逻辑使用）。 */
    public NonNullList<ItemStack> nonEmptyStacks() {
        final NonNullList<ItemStack> list = NonNullList.create();
        for (int i = 0; i < getSlots(); i++) {
            final ItemStack stack = getStackInSlot(i);
            if (!stack.isEmpty()) {
                list.add(stack);
            }
        }
        return list;
    }

    /** 清空全部槽位（不触发掉落）。 */
    public void clearAll() {
        for (int i = 0; i < getSlots(); i++) {
            setStackInSlot(i, ItemStack.EMPTY);
        }
    }

    /** 统计非空槽位数量。 */
    public int filledSlotCount() {
        int count = 0;
        for (int i = 0; i < getSlots(); i++) {
            if (!getStackInSlot(i).isEmpty()) {
                count++;
            }
        }
        return count;
    }

    /** 该槽位是否为给定物品。 */
    public boolean isSlot(ItemStack stack, net.minecraft.item.Item item) {
        return !stack.isEmpty() && item != null && stack.getItem() == item;
    }
}
