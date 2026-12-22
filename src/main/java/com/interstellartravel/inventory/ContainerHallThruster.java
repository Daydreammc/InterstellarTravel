package com.interstellartravel.inventory;

import com.interstellartravel.client.TileData;
import com.interstellartravel.math.Constants;
import com.interstellartravel.math.ThrusterMath;
import com.interstellartravel.tile.TileHallThruster;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.item.ItemStack;
import net.minecraftforge.items.SlotItemHandler;

/**
 * 11.4 霍尔推进器 GUI 的容器（文档 9.4 / 4.4）。
 *
 * <p>槽位：1 个「燃料 / 能量升级」槽 + 玩家背包。</p>
 *
 * <p>同步给 GUI 的 5 个 int：</p>
 * <ol start="0">
 *   <li>RF 存储 low</li>
 *   <li>RF 存储 high</li>
 *   <li>当前 1 tick 实际消耗的 RF（{@code min(最大消耗, 存量)}）</li>
 *   <li>最大 RF 消耗 low（负值表示「无上限」）</li>
 *   <li>当前推力（N，取整）</li>
 * </ol>
 */
public class ContainerHallThruster extends ContainerMachineBase {

    /** 槽位：能量 / 升级。 */
    public static final int SLOT_CHARGE = 0;

    private final TileHallThruster tile;

    public ContainerHallThruster(InventoryPlayer playerInventory, TileHallThruster tile) {
        super(playerInventory, tile, 1, 5);
        this.tile = tile;
        addSlotToContainer(new SlotItemHandler(fallback(itemHandler(), 1), SLOT_CHARGE, 8, 20));
    }

    public TileHallThruster getTile() {
        return this.tile;
    }

    /* ------------------------------------------------------------------
     *  读取方块状态（字段名由对端决定，这里按候选名探测）
     * ------------------------------------------------------------------ */

    /** RF 存储上限（文档 4.4：Long.MAX_VALUE）。 */
    public long getStoredRf() {
        return TileData.l(this.tile, 0L, "getEnergyStored", "energyStored", "rfStored",
                "getStoredRf", "getEnergy");
    }

    /** GUI 中设定的最大 RF 消耗；&lt;= 0 表示无上限（文档 4.4）。 */
    public long getMaxRfPerTick() {
        return TileData.l(this.tile, Constants.hallThrusterDefaultMaxRF, "getMaxRfPerTick",
                "maxRfPerTick", "getMaxRfConsumption", "getMaxRf");
    }

    /** 当前 1 tick 实际消耗的 RF。 */
    public long getConsumedRfPerTick() {
        return tile.getWorld().isRemote ? getSynced(2) : tile.getLastConsumedRf();
    }

    /** 当前推力。 */
    public double getCurrentThrust() {
        return tile.getWorld().isRemote ? getSynced(4) : tile.getCurrentThrust();
    }

    @Override
    protected int[] readSyncValues() {
        final long stored = getStoredRf();
        final long consumed = getConsumedRfPerTick();
        final long maxRf = getMaxRfPerTick();
        return new int[] {
                (int) (stored & 0xFFFFFFFFL),
                (int) (stored >>> 32),
                (int) Math.min(Integer.MAX_VALUE, consumed),
                (int) Math.max(Integer.MIN_VALUE, Math.min(Integer.MAX_VALUE, maxRf)),
                (int) Math.min(Integer.MAX_VALUE, Math.round(getCurrentThrust()))
        };
    }

    /**
     * 能量进度条比例（文档 11.4「能量存储」）。
     *
     * <p>文档 4.4 把存储上限写成 {@code Long.MAX_VALUE}，直接做除法永远接近 0，
     * 因此这里用对数尺度把「以 10 为底的数量级」摊到 0~1，
     * 界面文字仍然打印真实数字。</p>
     */
    public double getEnergyRatio() {
        final long stored = getStoredRf();
        if (stored <= 0L) {
            return 0.0D;
        }
        final double logMax = Math.log10((double) Long.MAX_VALUE);
        return Math.max(0.0D, Math.min(1.0D, Math.log10((double) stored) / logMax));
    }

    @Override
    public ItemStack transferStackInSlot(EntityPlayer player, int index) {
        return shiftClick(player, index);
    }
}
