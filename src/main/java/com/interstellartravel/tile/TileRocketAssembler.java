package com.interstellartravel.tile;

import com.cleanroommc.modularui.api.IGuiHolder;
import com.cleanroommc.modularui.api.drawable.IKey;
import com.cleanroommc.modularui.factory.PosGuiData;
import com.cleanroommc.modularui.screen.ModularPanel;
import com.cleanroommc.modularui.screen.UISettings;
import com.cleanroommc.modularui.value.sync.PanelSyncManager;
import com.interstellartravel.inventory.MachineWidgets;


import com.interstellartravel.item.ItemRocketPart;
import static com.interstellartravel.item.ItemRocketPart.PartType.*;
import com.interstellartravel.block.BlockRocketAssembler;
import net.minecraft.block.state.IBlockState;

import net.minecraft.inventory.InventoryHelper;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ITickable;

/** Two slots per row. Only the inputs persist, the output belongs to the open menu. */
public class TileRocketAssembler extends TileEntity implements IGuiHolder<PosGuiData>, ITickable, DropsContents {

    public static final int MAX_BOOSTERS = 4;
    public static final int ROWS=64;
    private NBTTagCompound legacy;
    private final TileItemHandler inventory = new TileItemHandler(this, ROWS*2, "AssemblyRows") {
        @Override public int getSlotLimit(int slot) {
            return slot > 0 && slot % 2 == 0 ? MAX_BOOSTERS : 1;
        }
        @Override protected int getStackLimit(int slot, ItemStack stack) {
            return assemblyStackLimit(slot, stack);
        }
        @Override public boolean isItemValid(int slot, ItemStack stack) { return accepts(slot,stack); }
        @Override protected void onContentsChanged(int slot) { revision++; super.onContentsChanged(slot); }
    };

    private EnumFacing facing = EnumFacing.NORTH;

    private boolean columnComplete;
    private int columnRetryTicks;
    private long revision;


    public TileRocketAssembler() {}

    /* =====================================================================
     *  物品栏
     * ===================================================================== */

    @Override
    public ModularPanel buildUI(PosGuiData data, PanelSyncManager sync, UISettings settings) {
        var panel = MachineWidgets.panel("rocket_assembler", 236, 232,
                "tile.interstellar_travel.rocket_assembler.name");
        var scroll = new com.cleanroommc.modularui.widget.scroll.VerticalScrollData();
        scroll.setScrollSpeed(20);
        var rows = new com.cleanroommc.modularui.widget.ScrollWidget<>(scroll).pos(12, 25).size(82, 100);
        var slots = new com.cleanroommc.modularui.widgets.slot.ItemSlot[ROWS * 2];
        for (int i = 0; i < slots.length; i++) {
            final int index = i;
            String key = "part" + i;
            sync.registerSlotGroup(com.cleanroommc.modularui.widgets.slot.SlotGroup.singleton(key,
                    com.cleanroommc.modularui.widgets.slot.SlotGroup.STORAGE_SLOT_PRIO));
            var input = new com.cleanroommc.modularui.widgets.slot.ModularSlot(inventory, i)
                    .filter(stack -> accepts(index,stack)).slotGroup(key);
            slots[i] = new com.cleanroommc.modularui.widgets.slot.ItemSlot().slot(input)
                    .pos(i % 2 * 44 + 7, i / 2 * 20);
            slots[i].setEnabled(isAssemblySlotVisible(i));
            rows.child(slots[i]);
        }
        panel.child(rows);
        int[] visible = {-1};
        Runnable layout = () -> {
            int count = activeRows();
            if (visible[0] != count) {
                visible[0] = count;
                for (int i = 0; i < slots.length; i++) slots[i].setEnabled(i != 0 && i < count * 2);
                if (sync.isClient()) rows.scheduleResize();
            }
            if (sync.isClient()) {
                scroll.setScrollSize(count * 20);
                scroll.clamp(rows.getScrollArea());
            }
        };
        sync.onCommonTick(layout);
        var preview = new net.minecraftforge.items.ItemStackHandler(1);
        long[] previous = {-1};
        if (!sync.isClient()) {
            Runnable refresh = () -> {
                if (previous[0] != revision) {
                    previous[0] = revision;
                    preview.setStackInSlot(0, assemblyResult());
                }
            };
            refresh.run();
            sync.onServerTick(refresh);
        }
        var result = new com.cleanroommc.modularui.widgets.slot.ModularSlot(preview, 0) {
            @Override public boolean canTakeStack(net.minecraft.entity.player.EntityPlayer player) {
                if (!super.canTakeStack(player)) return false;
                if (player.world.isRemote) return true;
                return previous[0] == revision && !preview.getStackInSlot(0).isEmpty() && isAssemblyValid();
            }
            @Override public ItemStack onTake(net.minecraft.entity.player.EntityPlayer player, ItemStack stack) {
                if (!player.world.isRemote) {
                    TileRocketAssembler.this.inventory.clearAll();
                    preview.setStackInSlot(0, ItemStack.EMPTY);
                }
                return super.onTake(player, stack);
            }
        };
        panel.child(MachineWidgets.arrow(96, 65, 20, 20));
        panel.child(new com.cleanroommc.modularui.widgets.slot.ItemSlot().slot(result.canPut(false)).pos(120, 66));
        float[] zoom = {1};
        com.cleanroommc.modularui.api.drawable.IDrawable model = (ctx, x, y, w, h, theme) ->
                com.interstellartravel.client.render.AssemblyPreview.draw(ctx, this, x, y, w, h, zoom[0]);
        panel.child(new com.cleanroommc.modularui.widgets.ButtonWidget<>()
                .pos(145, 19).size(82, 112).background(model).hoverBackground(model)
                .onMouseScrolled((dir, amount) -> {
                    zoom[0] = Math.max(.3f, Math.min(4f, zoom[0] * (dir.isUp() ? 1.15f : 1 / 1.15f)));
                    return true;
                }));
        sync.registerSyncedAction("recover", false, true, buffer -> recoverLegacy(data.getPlayer()));
        var recover = new com.cleanroommc.modularui.widgets.ButtonWidget<>()
                .pos(96, 112).size(46, 16).overlay(IKey.lang("gui.interstellar_travel.assembly.recover").scale(MachineWidgets.TEXT_SCALE))
                .onMousePressed(button -> {
                    if (button == 0) {
                        sync.callSyncedAction("recover");
                        return true;
                    }
                    return false;
                });
        var legacy = MachineWidgets.number(sync, "legacy", () -> hasLegacyParts() ? 1 : 0);
        sync.onClientTick(() -> recover.setEnabled(legacy.getIntValue() != 0));
        return panel.child(recover);
    }

    public TileItemHandler getInventory() {
        return inventory;
    }

    public EnumFacing getFacing() {
        return facing;
    }

    public void setFacing(EnumFacing facing) {
        this.facing = facing == null ? EnumFacing.NORTH : facing;
        markDirty();
    }

    /* =====================================================================
     *  装配数量统计
     * ===================================================================== */

    /** 箭体数量（文档 6.3：长度固定为 1，这里按槽位堆叠数计）。 */
    private static ItemRocketPart.PartType type(ItemStack stack) {
        return stack.getItem() instanceof ItemRocketPart ? ItemRocketPart.typeOf(stack) : null;
    }

    public int activeRows() {
        for(int row=ROWS-1;row>=0;row--) {
            if (!inventory.getStackInSlot(row*2).isEmpty() || !inventory.getStackInSlot(row*2+1).isEmpty())
                return Math.min(ROWS,row+2);
        }
        return 1;
    }

    public int assemblyStackLimit(int slot, ItemStack stack) {
        return Math.min(inventory.getSlotLimit(slot), type(stack) == BOOSTER ? stack.getMaxStackSize() : 1);
    }

    public boolean isAssemblySlotVisible(int slot) {
        return slot / 2 < activeRows() && (slot != 0 || !inventory.getStackInSlot(0).isEmpty());
    }

    private boolean accepts(int slot,ItemStack stack) {
        if(slot==0 || slot/2>=activeRows()) return false;
        var part=type(stack);
        if(part==null) return false;
        if(slot==1) return part==HEAD;
        var opposite=type(inventory.getStackInSlot(slot^1));
        if(slot%2==0) {
            if(part==BOOSTER) return opposite!=BODY && opposite!=HEAD;
            return opposite==BODY && (part==FUEL_TANK || part==ENGINE);
        }
        if(part==HEAD) return false;
        if(part==BODY) return opposite!=BOOSTER;
        return part==ENGINE && (opposite==null || opposite==BOOSTER);
    }

    private int count(ItemRocketPart.PartType part) {
        int count=0;
        for(int slot=0;slot<inventory.getSlots();slot++)
            if(type(inventory.getStackInSlot(slot))==part) count+=inventory.getStackInSlot(slot).getCount();
        return count;
    }

    public int getBodyCount() { return count(BODY); }
    public int getTankCount() { return count(FUEL_TANK); }
    public int getEngineCount() { return count(ENGINE); }
    public int getBoosterCount() { return count(BOOSTER); }
    public boolean hasHead() { return type(inventory.getStackInSlot(1))==HEAD; }

    public boolean isAssemblyValid() {
        if(!hasHead() || getBodyCount()==0 || getEngineCount()==0 || getBoosterCount()>MAX_BOOSTERS) return false;
        int lastUsed=activeRows();
        if(inventory.getStackInSlot((lastUsed-1)*2).isEmpty()
                && inventory.getStackInSlot((lastUsed-1)*2+1).isEmpty()) lastUsed--;
        for(int row=0;row<lastUsed;row++) {
            ItemStack left=inventory.getStackInSlot(row*2),right=inventory.getStackInSlot(row*2+1);
            if(left.isEmpty() && right.isEmpty()) return false;
            if (right.getCount() > 1 || left.getCount() > assemblyStackLimit(row*2,left)) return false;
            if((!left.isEmpty() && !accepts(row*2,left)) || (!right.isEmpty() && !accepts(row*2+1,right))) return false;
        }
        return true;
    }

    public boolean canAssemble() { return isAssemblyValid(); }
    public boolean isComplete() { return isAssemblyValid(); }
    public int getSegmentCount() { return (hasHead()?1:0)+getBodyCount()+getTankCount()+getEngineCount()+getBoosterCount(); }
    public int getPartCount() { return getSegmentCount(); }

    public String shellMaterial() {
        for (int i = 3; i < inventory.getSlots(); i += 2) {
            ItemStack stack = inventory.getStackInSlot(i);
            if (type(stack) == BODY) return com.interstellartravel.ShellMaterials.shell(stack);
        }
        return "";
    }

    // The workbench is ordered nose-first, the exterior is drawn nozzle-first.
    public String segmentMaterial(int index) {
        for (int slot = inventory.getSlots() - 1; slot >= 3; slot -= 2) {
            ItemStack stack = inventory.getStackInSlot(slot);
            if (type(stack) == BODY && index-- == 0) return com.interstellartravel.ShellMaterials.shell(stack);
        }
        return shellMaterial();
    }

    private ItemStack assemblyResult() {
        if (!isAssemblyValid()) return ItemStack.EMPTY;
        // A preview is not a spawned rocket. GC requests network data in its client-world constructor.
        var rocket = new com.interstellartravel.entity.EntityRocket(null);
        rocket.setEngineThrust(getEngineCount()*com.interstellartravel.math.Constants.rocketEnginePower);
        rocket.setBoosterThrust(getBoosterCount()*com.interstellartravel.math.Constants.rocketBoosterPower);
        rocket.setBoosterCount(getBoosterCount());
        rocket.setPartCount("body",getBodyCount());
        rocket.setPartCount("tank",getTankCount());
        rocket.setFuel(0);
        rocket.setPartCount("engine",getEngineCount());
        rocket.setPartCount("booster",getBoosterCount());
        double mass=0;
        for(ItemStack stack:inventory.nonEmptyStacks()) {
            mass+=type(stack).getMass()*stack.getCount();
            if(type(stack)==BODY && rocket.shellMaterial().isEmpty())
                rocket.setAssemblyShell(com.interstellartravel.ShellMaterials.shell(stack));
        }
        for (int i = 0; i < rocket.getBodyCount(); i++) rocket.setSegmentMaterial(i, segmentMaterial(i));
        rocket.setBodyMass(mass);
        return rocket.packedStack();
    }

    @Override
    public void update() {
        if (world == null || world.isRemote) {
            return;
        }
        if (!columnComplete) {
            if (columnRetryTicks > 0) {
                columnRetryTicks--;
                return;
            }
            IBlockState base = world.getBlockState(pos);
            columnComplete = base.getBlock() instanceof BlockRocketAssembler
                    && ((BlockRocketAssembler) base.getBlock()).completeColumn(world, pos, base);
            if (!columnComplete) {
                columnRetryTicks = 19;
                return;
            }
        }
    }

    public boolean hasLegacyParts() { return legacy!=null; }

    public boolean recoverLegacy(net.minecraft.entity.player.EntityPlayer player) {
        if(legacy==null || world.isRemote) return false;
        TileItemHandler previous=new TileItemHandler(null,9,"Assembly");
        previous.deserializeNBT(legacy);
        legacy=null;
        for(ItemStack stack:previous.nonEmptyStacks()) {
            if(player!=null) player.inventory.addItemStackToInventory(stack);
            if(!stack.isEmpty()) InventoryHelper.spawnItemStack(world,pos.getX(),pos.getY(),pos.getZ(),stack);
        }
        markDirty();
        return true;
    }

    public void dropContents() {
        if (world == null || world.isRemote) {
            return;
        }
        if (legacy!=null) recoverLegacy(null);
        for (int i = 0; i < inventory.getSlots(); i++) {
            final ItemStack stack = inventory.getStackInSlot(i);
            if (!stack.isEmpty()) {
                InventoryHelper.spawnItemStack(world, pos.getX(), pos.getY(), pos.getZ(), stack);
                inventory.setStackInSlot(i, ItemStack.EMPTY);
            }
        }
    }

    /* =====================================================================
     *  NBT
     * ===================================================================== */

    @Override
    public NBTTagCompound writeToNBT(NBTTagCompound compound) {
        super.writeToNBT(compound);
        if(legacy!=null) compound.setTag("Assembly",legacy);
        inventory.writeToNBT(compound);
        compound.setInteger("Facing", facing.getIndex());
        return compound;
    }

    @Override
    public void readFromNBT(NBTTagCompound compound) {
        super.readFromNBT(compound);
        inventory.readFromNBT(compound);
        legacy=compound.hasKey("Assembly",10)
                ? compound.getCompoundTag("Assembly").copy() : null;
        facing = EnumFacing.byIndex(compound.getInteger("Facing") & 7);
    }
}
