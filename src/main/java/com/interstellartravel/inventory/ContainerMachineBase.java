package com.interstellartravel.inventory;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.inventory.Container;
import net.minecraft.inventory.IContainerListener;
import net.minecraft.inventory.Slot;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraftforge.items.CapabilityItemHandler;
import net.minecraftforge.items.IItemHandler;

/**
 * 机器类 GUI（9.7 ~ 9.13）容器的公共基类。
 *
 * <p>负责三件事：</p>
 * <ol>
 *   <li>从方块的能力里取出 {@link IItemHandler}（方块没实现该能力时返回 null，
 *       由子类决定用哪个内存背包兜底），这样槽位数量在客户端 / 服务端始终一致；</li>
 *   <li>统一添加玩家背包（3×9 + 快捷栏，坐标 8/84 与 8/142）；</li>
 *   <li>用原版 {@code sendWindowProperty} 通道同步一组 int 给客户端 GUI
 *       （进度、能量、流体量等）。</li>
 * </ol>
 */
public abstract class ContainerMachineBase extends Container {

    /** 机器自身槽位的数量（玩家背包从该下标开始）。 */
    protected final int machineSlotCount;

    private final TileEntity tile;
    private final int[] synced;

    protected ContainerMachineBase(InventoryPlayer playerInventory, TileEntity tile,
                                   int machineSlotCount, int syncedCount) {
        this.tile = tile;
        this.machineSlotCount = machineSlotCount;
        this.synced = new int[Math.max(0, syncedCount)];
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                addSlotToContainer(new Slot(playerInventory, col + row * 9 + 9,
                        8 + col * 18, 84 + row * 18));
            }
        }
        for (int col = 0; col < 9; col++) {
            addSlotToContainer(new Slot(playerInventory, col, 8 + col * 18, 142));
        }
    }

    public TileEntity getTile() {
        return this.tile;
    }

    /** 取第 index 个槽位（GUI 侧读栈用）。 */
    public Slot getSlot(int index) {
        return index >= 0 && index < this.inventorySlots.size()
                ? this.inventorySlots.get(index) : null;
    }

    /** 尝试获取方块的物品处理器；没有则返回 null。 */
    protected IItemHandler itemHandler() {
        if (this.tile == null) {
            return null;
        }
        return this.tile.getCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, null);
    }

    /* ------------------------------------------------------------------
     *  int 数组同步
     * ------------------------------------------------------------------ */

    /** 子类覆写：返回当前要同步的数值（长度必须等于构造时传入的 syncedCount）。 */
    protected int[] readSyncValues() {
        return this.synced;
    }

    protected int getSynced(int index) {
        return index >= 0 && index < this.synced.length ? this.synced[index] : 0;
    }

    @Override
    public void addListener(IContainerListener listener) {
        super.addListener(listener);
        final int[] values = readSyncValues();
        for (int i = 0; i < this.synced.length; i++) {
            this.synced[i] = i < values.length ? values[i] : 0;
            listener.sendWindowProperty(this, i, this.synced[i]);
        }
    }

    @Override
    public void detectAndSendChanges() {
        super.detectAndSendChanges();
        final int[] values = readSyncValues();
        for (int i = 0; i < this.synced.length; i++) {
            final int now = i < values.length ? values[i] : 0;
            if (now != this.synced[i]) {
                this.synced[i] = now;
                for (IContainerListener listener : this.listeners) {
                    listener.sendWindowProperty(this, i, now);
                }
            }
        }
    }

    @Override
    public void updateProgressBar(int id, int data) {
        if (id >= 0 && id < this.synced.length) {
            this.synced[id] = data;
        }
    }

    /* ------------------------------------------------------------------ */

    @Override
    public boolean canInteractWith(EntityPlayer player) {
        if (this.tile == null) {
            return true;
        }
        return this.tile.getWorld() != null
                && this.tile.getWorld().getTileEntity(this.tile.getPos()) == this.tile
                && player.getDistanceSq(this.tile.getPos().getX() + 0.5D,
                        this.tile.getPos().getY() + 0.5D,
                        this.tile.getPos().getZ() + 0.5D) <= 64.0D;
    }

    /** 通用的 Shift 点击：机器槽 <-> 玩家背包 双向搬运。 */
    protected ItemStack shiftClick(EntityPlayer player, int index) {
        ItemStack copy = ItemStack.EMPTY;
        final Slot slot = this.inventorySlots.get(index);
        if (slot == null || !slot.getHasStack()) {
            return copy;
        }
        final ItemStack inSlot = slot.getStack();
        copy = inSlot.copy();
        final int machineEnd = this.machineSlotCount;
        final int inventoryEnd = this.inventorySlots.size();
        if (index < machineEnd) {
            if (!mergeItemStack(inSlot, machineEnd, inventoryEnd, true)) {
                return copy;
            }
        } else if (!mergeIntoEnabledSlots(inSlot, 0, machineEnd)) {
            return copy;
        }
        if (inSlot.isEmpty()) {
            slot.putStack(ItemStack.EMPTY);
        } else {
            slot.onSlotChanged();
        }
        return copy;
    }

    /**
     * 把物品并入 {@code [start, end)} 区间里<b>已启用</b>的槽位。
     *
     * <p>原版 {@code mergeItemStack} 不知道 {@link Slot#isEnabled()}，
     * 而 9.7 的火箭配件制作台会在 7×7 与 3×3 之间切换、隐藏一部分槽位，
     * 因此这里用它替代。区间宽度最大 49（7×7），开销可忽略。</p>
     */
    protected boolean mergeIntoEnabledSlots(ItemStack stack, int start, int end) {
        boolean merged = false;
        final int maxStack = Math.min(stack.getMaxStackSize(), 64);
        // 第一遍：补进已有同类堆叠
        for (int i = start; i < end && !stack.isEmpty(); i++) {
            final Slot slot = this.inventorySlots.get(i);
            if (slot == null || !slot.isEnabled()) {
                continue;
            }
            final ItemStack existing = slot.getStack();
            if (!existing.isEmpty() && existing.isItemEqual(stack)
                    && ItemStack.areItemStackTagsEqual(existing, stack)) {
                final int room = maxStack - existing.getCount();
                if (room > 0) {
                    final int move = Math.min(room, stack.getCount());
                    existing.grow(move);
                    stack.shrink(move);
                    slot.onSlotChanged();
                    merged = true;
                }
            }
        }
        // 第二遍：放进空槽
        for (int i = start; i < end && !stack.isEmpty(); i++) {
            final Slot slot = this.inventorySlots.get(i);
            if (slot == null || !slot.isEnabled() || slot.getHasStack()
                    || !slot.isItemValid(stack)) {
                continue;
            }
            slot.putStack(stack.copy());
            slot.onSlotChanged();
            stack.setCount(0);
            merged = true;
        }
        return merged;
    }

    /**
     * 兜底：方块没有 IItemHandler 能力时也要保证槽位数量一致，
     * 因此用一个内存背包补足缺口。
     */
    protected static IItemHandler fallback(IItemHandler handler, int size) {
        return handler != null ? handler : new net.minecraftforge.items.ItemStackHandler(size);
    }
}
