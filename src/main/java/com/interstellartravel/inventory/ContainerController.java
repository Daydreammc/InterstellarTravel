package com.interstellartravel.inventory;

import com.interstellartravel.tile.TileController;
import com.interstellartravel.core.ship.ThrustDirection;
import com.interstellartravel.math.ThrusterMath;
import com.interstellartravel.tile.StarChartInventory;
import net.minecraft.inventory.ClickType;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.inventory.Container;
import net.minecraft.inventory.IContainerListener;
import net.minecraft.inventory.Slot;
import net.minecraft.item.ItemStack;
import net.minecraftforge.items.CapabilityItemHandler;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.ItemStackHandler;
import net.minecraftforge.items.SlotItemHandler;

/** 主控制器同步飞行数据，航行路线页仅同步物品和解锁格数。 */
public class ContainerController extends Container {
    public static final int COLUMNS = 9;
    public static final int VISIBLE_ROWS = 4;
    public static final int PITCH = 18;
    public static final int CHART_X = 9, CHART_Y = 25;
    public static final int PLAYER_X = 17, PLAYER_Y = 116;
    private static final int PLAYER_SLOTS = 36;
    private int firstChartRow;

    private final TileController tile;
    private final IItemHandler handler;
    private final boolean starChartMode;
    /** 0/1 = 燃料 low/high，2/3 = 上限 low/high。 */
    private static final int UNLOCKED_PROPERTY = 68;
    public java.util.UUID shipId() {
        return telemetry(8) == 0 ? null : new java.util.UUID(unpack(15), unpack(16));
    }
    private static final int THRUSTERS = UNLOCKED_PROPERTY + 1;
    public static final int REFRESH_STRUCTURE = 1;
    private static final int THRUSTER_LIMIT = THRUSTERS + 2 * ThrustDirection.GROUPS;
    private static final int BLOCK_COUNT = THRUSTER_LIMIT + 2;
    private static final int SCANNING = BLOCK_COUNT + 2;
    private static final int THROTTLE = SCANNING + 1;
    private static final int PUBLIC = THROTTLE + 5;
    private static final int NAME = PUBLIC + 1;
    private static final int READY = NAME + 32;
    private final int[] synced = new int[READY + 1];

    public boolean ready() { return synced[READY] == 1; }
    public boolean shipPublic() { return synced[PUBLIC] == 1; }
    public double throttle(int axis) { return (short)synced[THROTTLE + axis] / 100.0; }
    public String shipName() {
        var name = new StringBuilder();
        for (int i = NAME; i < READY && synced[i] != 0; i++) name.append((char)synced[i]);
        return name.toString();
    }
    private long refreshAfter;

    public int structureSize() {
        return readInt(BLOCK_COUNT);
    }

    public boolean scanning() {
        return synced[SCANNING] == 1;
    }

    public boolean waitingForChunks() {
        return synced[SCANNING] == 2;
    }

    @Override
    public boolean enchantItem(EntityPlayer player, int action) {
        if (action != REFRESH_STRUCTURE || starChartMode || tile == null || player.world.isRemote
                || player.openContainer != this || player.world != tile.getWorld() || !canInteractWith(player)
                || !tile.isVisibleTo(player.getUniqueID())) return false;
        long now = player.world.getTotalWorldTime();
        if (now < refreshAfter) return false;
        refreshAfter = now + 20;
        if (!tile.refreshStructure()) {
            player.sendStatusMessage(new net.minecraft.util.text.TextComponentTranslation(
                    "gui.interstellar_travel.controller.no_core"), true);
            return false;
        }
        nextCountTick = 0;
        detectAndSendChanges();
        return true;
    }
    private int[] counts;
    private long nextCountTick;

    public int thrusterCount(ThrustDirection direction, int tier) {
        return readInt(THRUSTERS + 2 * direction.group(tier));
    }

    public int thrusterLimit() { return readInt(THRUSTER_LIMIT); }

    private int readInt(int offset) {
        return (synced[offset] & 0xffff) | (synced[offset + 1] << 16);
    }

    // Vanilla window properties carry signed 16-bit words, including on dedicated servers.
    static void writeStructureData(int[] parts, int size, double mass, int[] counts) {
        writeInt(parts, BLOCK_COUNT, size);
        writeInt(parts, THRUSTER_LIMIT, ThrusterMath.thrusterCountLimit(mass));
        for (int i = 0; i < ThrustDirection.GROUPS; i++) writeInt(parts, THRUSTERS + 2 * i, counts[i]);
    }

    private static void writeInt(int[] parts, int offset, int value) {
        parts[offset] = value & 0xffff;
        parts[offset + 1] = value >>> 16;
    }

    public ContainerController(InventoryPlayer playerInventory, TileController tile) {
        this(playerInventory, tile, false);
    }

    public ContainerController(InventoryPlayer playerInventory, TileController tile,
                               boolean starChartMode) {
        this.tile = tile;
        this.starChartMode = starChartMode;
        if (!starChartMode) {
            IItemHandler resolved = tile == null ? null :
                    tile.getCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, null);
            this.handler = resolved != null ? resolved : new ItemStackHandler(1);
            return;
        }

        // The server owns the charts. Client windows receive their own copy via slot packets.
        this.handler = tile == null || (tile.getWorld() != null && tile.getWorld().isRemote)
                ? new StarChartInventory() {
                    // Only the server resizes storage. Local clicks and incoming slot updates
                    // may be applied in a different order from the unlock property.
                    @Override protected void onContentsChanged(int slot) {}
                } : tile.getStarChartInventory();
        // Keep player slot IDs fixed as more charts are unlocked.
        for (int i = 0; i < PLAYER_SLOTS; i++) {
            int inventoryIndex = (i + COLUMNS) % PLAYER_SLOTS;
            int y = PLAYER_Y + i / COLUMNS * PITCH + (i >= 27 ? 4 : 0);
            addSlotToContainer(new Slot(playerInventory, inventoryIndex, PLAYER_X + i % COLUMNS * PITCH, y));
        }
        syncChartSlots();
    }

    private void syncChartSlots() {
        while (unlockedChartSlots() > handler.getSlots()) {
            int end = inventorySlots.size() - 1;
            inventorySlots.remove(end);
            inventoryItemStacks.remove(end);
        }
        if (firstChartRow > maxChartRow()) setFirstChartRow(maxChartRow());
        while (unlockedChartSlots() < handler.getSlots()) {
            int index = unlockedChartSlots();
            addSlotToContainer(new SlotItemHandler(handler, index, CHART_X + index % COLUMNS * PITCH,
                    chartY(index)) {
                @Override public boolean isEnabled() { return yPos >= 0 && index < handler.getSlots(); }
                // Another viewer may have removed the tail before this window's next sync.
                @Override public ItemStack getStack() {
                    return index < handler.getSlots() ? super.getStack() : ItemStack.EMPTY;
                }
                @Override public int getItemStackLimit(ItemStack stack) { return 1; }
                @Override public boolean isItemValid(ItemStack stack) {
                    return handler.isItemValid(index, stack);
                }
            });
        }
    }

    public int unlockedChartSlots() {
        return starChartMode ? inventorySlots.size() - PLAYER_SLOTS : 0;
    }

    public int firstChartRow() { return firstChartRow; }

    public int maxChartRow() {
        return Math.max(0, (unlockedChartSlots() + COLUMNS - 1) / COLUMNS - VISIBLE_ROWS);
    }

    private int chartY(int index) {
        int row = index / COLUMNS - firstChartRow;
        return row >= 0 && row < VISIBLE_ROWS ? CHART_Y + row * PITCH : -10000;
    }

    // Scrolling only moves the client's slot hitboxes. Slot IDs always refer to the same stacks.
    public void setFirstChartRow(int requested) {
        int row = Math.max(0, Math.min(requested, maxChartRow()));
        if (row == firstChartRow) return;
        firstChartRow = row;
        for (int i = 0; i < unlockedChartSlots(); i++) {
            inventorySlots.get(PLAYER_SLOTS + i).yPos = chartY(i);
        }
    }

    @Override public ItemStack slotClick(int index, int button, ClickType type, EntityPlayer player) {
        if (starChartMode && (index >= inventorySlots.size() || index >= PLAYER_SLOTS + handler.getSlots()))
            return ItemStack.EMPTY;
        return super.slotClick(index, button, type, player);
    }

    public TileController getTile() {
        return this.tile;
    }

    public IItemHandler getItemHandler() {
        return this.handler;
    }

    public boolean isStarChartMode() {
        return this.starChartMode;
    }

    public int getPlacedChartCount() {
        int count = 0;
        for (int i = 0; i < unlockedChartSlots(); i++) {
            if (inventorySlots.get(PLAYER_SLOTS + i).getHasStack()) count++;
        }
        return count;
    }

    /* ------------------------------------------------------------------
     *  文档 4.6 燃料
     * ------------------------------------------------------------------ */

    /** 从控制器方块读燃料；方块没有该能力时返回 0。 */
    public long getFuel() { return unpack(0);
    }

    public long getMaxFuel() { return unpack(1);
    }

    /* ------------------------------------------------------------------
     *  同步：把 long 拆成两个 int 走原版 Container 通道
     * ------------------------------------------------------------------ */

    @Override
    public void addListener(IContainerListener listener) {
        if (starChartMode) {
            // The client must create the slots before receiving the initial WindowItems packet.
            syncChartSlots();
            synced[UNLOCKED_PROPERTY] = unlockedChartSlots();
            listener.sendWindowProperty(this, UNLOCKED_PROPERTY, unlockedChartSlots());
            super.addListener(listener);
            return;
        }
        super.addListener(listener);
        System.arraycopy(snapshot(),0,synced,0,synced.length);
        for (int i = 0; i < this.synced.length; i++) {
            listener.sendWindowProperty(this, i, this.synced[i]);
        }
    }

    @Override
    public void detectAndSendChanges() {
        if (starChartMode) {
            syncChartSlots();
            if (synced[UNLOCKED_PROPERTY] != unlockedChartSlots()) {
                synced[UNLOCKED_PROPERTY] = unlockedChartSlots();
                for (IContainerListener listener : listeners) {
                    listener.sendWindowProperty(this, UNLOCKED_PROPERTY, unlockedChartSlots());
                }
            }
            super.detectAndSendChanges();
            return;
        }
        super.detectAndSendChanges();
        int[] now = snapshot();
        for (int i = 0; i < now.length; i++) {
            if (now[i] != this.synced[i]) {
                this.synced[i] = now[i];
                for (IContainerListener listener : this.listeners) {
                    listener.sendWindowProperty(this, i, now[i]);
                }
            }
        }
    }

    private int[] snapshot() {
        long[] values=new long[17];
        var ship=tile==null ? null : tile.getShip();
        var tanks=ship instanceof com.interstellartravel.core.ship.ShipImpl impl ? impl.tankFuel()
                : tile==null ? TileController.FuelTotals.EMPTY : tile.fuelTotals();
        values[0]=tanks.amount();
        values[1]=tanks.capacity();
        double mass = ship != null ? ship.getMass() : tile != null ? tile.structureMass() + tanks.mass() : 0;
        if (ship == null) values[8] = Double.doubleToLongBits(mass);
        if(ship!=null) {
            values[15] = ship.getUuid().getMostSignificantBits();
            values[16] = ship.getUuid().getLeastSignificantBits();
            double[] view = ship instanceof com.interstellartravel.core.ship.ShipImpl impl
                    ? impl.viewDirection() : new double[]{ship.getVelocityX(),ship.getVelocityY(),ship.getVelocityZ()};
            double[] telemetry={ship.getX(),ship.getY(),ship.getZ(),ship.getVelocityX(),ship.getVelocityY(),
                    ship.getVelocityZ(),mass,ship.getSpeed(),tile.isOperational() ? 1 : 0,
                    ship.getStatus()==com.interstellartravel.api.ship.ShipStatus.TRAVELING ? 1 : 0,view[0],view[1],view[2]};
            for(int i=0;i<telemetry.length;i++) values[i+2]=Double.doubleToLongBits(telemetry[i]);
        }
        int[] parts=new int[synced.length];
        for(int i=0;i<values.length;i++) {
            for(int p=0;p<4;p++) parts[i*4+p]=(int)(values[i] >>> (16*p)) & 0xffff;
        }
        if (!starChartMode && tile != null && tile.getWorld() != null && !tile.getWorld().isRemote) {
            String name = ship == null ? tile.getShipName() : ship.getName();
            if (name != null) for (int i = 0; i < Math.min(name.length(), 32); i++)
                parts[NAME + i] = name.charAt(i);
            parts[PUBLIC] = (ship == null ? tile.isShipPublic() : ship.isPublic()) ? 1 : 0;
            double[] axes = ship instanceof com.interstellartravel.core.ship.ShipImpl impl
                    ? new double[] {impl.getThrottleForward(), impl.getVerticalThrottle(), impl.getStrafe(),
                            impl.getAngularThrottle(), impl.getAdjustThrottle()}
                    : new double[5];
            for (int i = 0; i < axes.length; i++) parts[THROTTLE + i] = (int)Math.round(axes[i]*100);
            parts[READY] = 1;
            int size = tile.getStructureBlocks().size();
            parts[SCANNING] = tile.refreshStatus();
            if (synced[SCANNING] != parts[SCANNING] || size != structureSize()) nextCountTick = 0;
            long tick = tile.getWorld().getTotalWorldTime();
            if (counts == null || tick >= nextCountTick) {
                counts = tile.availableThrusterCounts();
                nextCountTick = tick + 20;
            }
            writeStructureData(parts, size, mass, counts);
        }
        return parts;
    }

    private long unpack(int index) {
        long value=0;
        for(int p=0;p<4;p++) value|=(synced[index*4+p]&0xffffL) << (16*p);
        return value;
    }

    public double telemetry(int index) {
        return Double.longBitsToDouble(unpack(index+2));
    }

    @Override
    public void updateProgressBar(int id, int data) {
        if (id >= 0 && id < this.synced.length) {
            this.synced[id] = data;
            if (starChartMode && id == UNLOCKED_PROPERTY) {
                ((StarChartInventory) handler).syncUnlockedSlots(data);
                syncChartSlots();
            }
        }
    }

    /** 当前燃料比率（0~1），供进度条使用。 */
    public double getFuelRatio() {
        final long max = getMaxFuel();
        return max <= 0L ? 0.0D : Math.max(0.0D, Math.min(1.0D, (double) getFuel() / (double) max));
    }

    @Override
    public boolean canInteractWith(EntityPlayer player) {
        if (this.tile == null) {
            return true;
        }
        return this.tile.getWorld() != null
                && this.tile.getWorld().getTileEntity(this.tile.getPos()) == this.tile
                && player.getDistanceSq(
                        this.tile.getPos().getX() + 0.5D,
                        this.tile.getPos().getY() + 0.5D,
                        this.tile.getPos().getZ() + 0.5D) <= 64.0D;
    }

    @Override
    public ItemStack transferStackInSlot(EntityPlayer player, int index) {
        if (!starChartMode || index < 0 || index >= inventorySlots.size()) return ItemStack.EMPTY;
        Slot slot = inventorySlots.get(index);
        if (!slot.getHasStack()) return ItemStack.EMPTY;
        ItemStack inSlot = slot.getStack();
        ItemStack copy = inSlot.copy();
        boolean moved = index < PLAYER_SLOTS
                ? mergeItemStack(inSlot, PLAYER_SLOTS, inventorySlots.size(), false)
                : mergeItemStack(inSlot, 0, PLAYER_SLOTS, true);
        if (!moved) return ItemStack.EMPTY;
        if (inSlot.isEmpty()) {
            slot.putStack(ItemStack.EMPTY);
        } else {
            slot.onSlotChanged();
        }
        return copy;
    }
}
