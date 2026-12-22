package com.interstellartravel.inventory;

import com.interstellartravel.ShellMaterials;
import com.interstellartravel.tile.TileRocketPartsAssembler;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.inventory.ClickType;
import net.minecraft.inventory.InventoryCraftResult;
import net.minecraft.inventory.Slot;
import net.minecraft.item.ItemStack;
import net.minecraftforge.items.SlotItemHandler;

public class ContainerRocketPartsAssembler extends ContainerMachineBase {
    public static final int INPUT_SLOT = 36;
    public static final int OUTPUT_SLOT = 37;

    private final EntityPlayer player;
    private final TileRocketPartsAssembler assembler;
    private final InventoryCraftResult result = new InventoryCraftResult();

    public ContainerRocketPartsAssembler(InventoryPlayer inventory, TileRocketPartsAssembler assembler) {
        super(inventory, assembler, 2, 0);
        this.player = inventory.player;
        this.assembler = assembler;
        addSlotToContainer(new SlotItemHandler(assembler.getInventory(), 0, 48, 35) {
            @Override
            public boolean isItemValid(ItemStack stack) {
                return ShellMaterials.isRegistered(player, stack);
            }

            @Override
            public void onSlotChanged() {
                super.onSlotChanged();
                assembler.markDirty();
                refreshResult();
            }
        });
        addSlotToContainer(new Slot(result, 0, 112, 35) {
            @Override
            public boolean isItemValid(ItemStack stack) {
                return false;
            }

            @Override
            public ItemStack onTake(EntityPlayer player, ItemStack stack) {
                if (!player.world.isRemote && !stack.isEmpty()) {
                    assembler.getInventory().extractItem(0, ShellMaterials.PART_COST, false);
                    refreshResult();
                }
                return super.onTake(player, stack);
            }
        });
        refreshResult();
    }

    private void refreshResult() {
        if (!player.world.isRemote) {
            result.setInventorySlotContents(0, ShellMaterials.shellResult(
                    player, assembler.getInventory().getStackInSlot(0)));
        }
    }

    @Override
    public void detectAndSendChanges() {
        refreshResult();
        super.detectAndSendChanges();
    }

    @Override
    public ItemStack slotClick(int index, int button, ClickType type, EntityPlayer player) {
        if (!canInteractWith(player)) return ItemStack.EMPTY;
        if (index == OUTPUT_SLOT && type != ClickType.PICKUP && type != ClickType.QUICK_MOVE) return ItemStack.EMPTY;
        refreshResult();
        return super.slotClick(index, button, type, player);
    }

    @Override
    public boolean canMergeSlot(ItemStack stack, Slot slot) {
        return slot != getSlot(OUTPUT_SLOT) && super.canMergeSlot(stack, slot);
    }

    @Override
    public ItemStack transferStackInSlot(EntityPlayer player, int index) {
        if (!canInteractWith(player)) return ItemStack.EMPTY;
        refreshResult();
        Slot slot = getSlot(index);
        if (slot == null || !slot.getHasStack()) return ItemStack.EMPTY;
        ItemStack stack = slot.getStack();
        ItemStack original = stack.copy();
        boolean moved = index < INPUT_SLOT
                ? getSlot(INPUT_SLOT).isItemValid(stack) && mergeItemStack(stack, INPUT_SLOT, OUTPUT_SLOT, false)
                : mergeItemStack(stack, 0, INPUT_SLOT, true);
        if (!moved || stack.getCount() == original.getCount()) return ItemStack.EMPTY;
        if (stack.isEmpty()) slot.putStack(ItemStack.EMPTY);
        else slot.onSlotChanged();
        if (index == OUTPUT_SLOT) slot.onTake(player, original);
        return original;
    }
}
