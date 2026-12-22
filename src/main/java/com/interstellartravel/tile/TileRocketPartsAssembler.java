package com.interstellartravel.tile;

import com.cleanroommc.modularui.api.IGuiHolder;
import com.cleanroommc.modularui.api.drawable.IKey;
import com.cleanroommc.modularui.factory.PosGuiData;
import com.cleanroommc.modularui.screen.ModularPanel;
import com.cleanroommc.modularui.screen.UISettings;
import com.cleanroommc.modularui.value.sync.PanelSyncManager;
import com.interstellartravel.inventory.MachineWidgets;


import net.minecraft.inventory.InventoryHelper;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;

public class TileRocketPartsAssembler extends TileEntity implements IGuiHolder<PosGuiData>, DropsContents {
    private final TileItemHandler inventory = new TileItemHandler(this, 1, "ShellInput");

    @Override
    public ModularPanel buildUI(PosGuiData data, PanelSyncManager sync, UISettings settings) {
        var preview = new net.minecraftforge.items.ItemStackHandler(1);
        var player = data.getPlayer();
        Runnable refresh = () -> preview.setStackInSlot(0, com.interstellartravel.ShellMaterials.shellResult(
                player, inventory.getStackInSlot(0)));
        if (!sync.isClient()) {
            refresh.run();
            sync.onServerTick(refresh);
        }

        var panel = MachineWidgets.panel("rocket_parts_assembler", 176, 166,
                "tile.interstellar_travel.rocket_parts_assembler.name");
        var input = new com.cleanroommc.modularui.widgets.slot.ModularSlot(inventory, 0)
                .filter(stack -> com.interstellartravel.ShellMaterials.isRegistered(player, stack));
        sync.registerSlotGroup(com.cleanroommc.modularui.widgets.slot.SlotGroup.singleton("shellInput", 10));
        input.slotGroup("shellInput");
        panel.child(new com.cleanroommc.modularui.widgets.slot.ItemSlot().slot(input).pos(48, 35));
        var result = new com.cleanroommc.modularui.widgets.slot.ModularSlot(preview, 0) {
            @Override
            public boolean canTakeStack(net.minecraft.entity.player.EntityPlayer actor) {
                if (!super.canTakeStack(actor)) return false;
                if (actor.world.isRemote) return true;
                ItemStack expected = com.interstellartravel.ShellMaterials.shellResult(
                        actor, inventory.getStackInSlot(0));
                return !expected.isEmpty() && ItemStack.areItemStacksEqual(preview.getStackInSlot(0), expected);
            }

            @Override
            public ItemStack onTake(net.minecraft.entity.player.EntityPlayer actor, ItemStack stack) {
                if (!actor.world.isRemote) {
                    TileRocketPartsAssembler.this.inventory.extractItem(0, com.interstellartravel.ShellMaterials.PART_COST, false);
                    refresh.run();
                }
                return super.onTake(actor, stack);
            }
        };
        panel.child(new com.cleanroommc.modularui.widgets.slot.ItemSlot().slot(result.canPut(false)).pos(112, 35));
        panel.child(MachineWidgets.label(IKey.str("→"), 78, 39, 18));
        return panel;
    }

    public TileItemHandler getInventory() {
        return inventory;
    }

    @Override
    public void dropContents() {
        if (world == null || world.isRemote) return;
        ItemStack input = inventory.getStackInSlot(0);
        if (!input.isEmpty()) {
            InventoryHelper.spawnItemStack(world, pos.getX(), pos.getY(), pos.getZ(), input);
            inventory.setStackInSlot(0, ItemStack.EMPTY);
        }
    }

    @Override
    public NBTTagCompound writeToNBT(NBTTagCompound tag) {
        super.writeToNBT(tag);
        return inventory.writeToNBT(tag);
    }

    @Override
    public void readFromNBT(NBTTagCompound tag) {
        super.readFromNBT(tag);
        inventory.readFromNBT(tag);
    }
}
