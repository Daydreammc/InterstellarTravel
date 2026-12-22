package com.interstellartravel.tile;

import com.cleanroommc.modularui.api.IGuiHolder;
import com.cleanroommc.modularui.api.drawable.IKey;
import com.cleanroommc.modularui.factory.PosGuiData;
import com.cleanroommc.modularui.screen.ModularPanel;
import com.cleanroommc.modularui.screen.UISettings;
import com.cleanroommc.modularui.value.sync.PanelSyncManager;
import com.interstellartravel.inventory.MachineWidgets;


import com.interstellartravel.api.event.RocketStatsEvent;
import com.interstellartravel.item.ItemPackedRocket;
import com.interstellartravel.api.rocket.RocketStat;
import com.interstellartravel.api.rocket.RocketStats;
import com.interstellartravel.api.rocket.RocketStatsContext;
import com.interstellartravel.api.rocket.RocketUpgradeRegistry;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.InventoryHelper;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ITickable;
import net.minecraft.util.text.TextComponentTranslation;
import net.minecraftforge.common.MinecraftForge;

/**
 * 火箭强化台 TileEntity（设定文档 9.13 与 10.11 ~ 10.17）。
 *
 * <h2>槽位</h2>
 * <ul>
 *   <li>{@link #SLOT_INPUT}：涂料 / 烧蚀层；</li>
 *   <li>{@link #SLOT_ROCKET}：火箭部件（头部 / 箭体 / 燃料箱等）。</li>
 * </ul>
 *
 * <h2>强化流程</h2>
 * <ol>
 *   <li>{@link UpgradePaints} 把涂料映射到 {@link RocketStat} 与目标等级；</li>
 *   <li>调用 {@link RocketStats#upgrade(RocketStat, int, RocketStatsContext)}（分级属性）
 *       或直接累加计数器（烧蚀层耐久，文档 10.17）；</li>
 *   <li>成功后 {@code MinecraftForge.EVENT_BUS.post(new RocketStatsEvent.Applied(...))}；</li>
 *   <li>消耗一个涂料 / 烧蚀层。</li>
 * </ol>
 */
public class TileRocketUpgradeStation extends TileEntity implements IGuiHolder<PosGuiData>, ITickable, DropsContents {

    /** 输入槽：涂料 / 烧蚀层（文档 10.8 ~ 10.17）。 */
    public static final int SLOT_INPUT = 0;
    /** 火箭部件槽（文档 9.13：被强化的火箭 / 待强化部件）。 */
    public static final int SLOT_ROCKET = 1;
    /** GUI 侧的别名（{@code ContainerRocketUpgradeStation} 用 {@code SLOT_PAINT}）。 */
    public static final int SLOT_PAINT = SLOT_INPUT;
    /** 槽位总数。 */
    public static final int SLOT_RESULT = 2;
    public static final int SLOT_COUNT = 3;

    /** 强化耗时（tick）【推导参数：文档未定义，取 2 秒】。 */
    public static final int UPGRADE_TICKS = 40;

    /** 火箭部件上保存强化数据的 NBT 键（与 {@code RocketStats#writeToNBT} 一致）。 */
    public static final String ROCKET_STATS_TAG = "InterstellarRocketStats";

    private final TileItemHandler inventory = new TileItemHandler(this, SLOT_COUNT, "Upgrade") {
        @Override
        public int getSlotLimit(int slot) {
            return slot == SLOT_INPUT ? 64 : 1;
        }

        @Override
        public boolean isItemValid(int slot, ItemStack stack) {
            return switch (slot) {
                case SLOT_ROCKET -> ItemPackedRocket.isPackedRocket(stack);
                case SLOT_INPUT -> UpgradePaints.isUpgradeItem(stack) || RocketUpgradeRegistry.hasUpgrade(stack);
                default -> false;
            };
        }

        @Override
        protected void onContentsChanged(int slot) {
            super.onContentsChanged(slot);
            if (slot != SLOT_RESULT) {
                progress = 0;
                ready = false;
            }
        }
    };

    private EnumFacing facing = EnumFacing.NORTH;

    private int progress;
    private boolean ready;

    /** 最近一次应用的结果描述（供 GUI 显示）。 */
    private String lastResult = "";

    public TileRocketUpgradeStation() {}

    /* =====================================================================
     *  物品栏
     * ===================================================================== */

    @Override
    public ModularPanel buildUI(PosGuiData data, PanelSyncManager sync, UISettings settings) {
        var panel = MachineWidgets.panel("rocket_upgrade_station", 254, 202,
                "tile.interstellar_travel.rocket_upgrade_station.name");
        panel.child(MachineWidgets.slot(sync, inventory, "rocket", SLOT_ROCKET, 16, 48, true));
        panel.child(MachineWidgets.slot(sync, inventory, "material", SLOT_INPUT, 52, 48, true));
        panel.child(MachineWidgets.slot(sync, inventory, "result", SLOT_RESULT, 100, 48, false));
        panel.child(MachineWidgets.label(IKey.lang("gui.interstellar_travel.upgrade.rocket"), 16, 72, 32));
        panel.child(MachineWidgets.label(IKey.lang("gui.interstellar_travel.upgrade.material"), 52, 72, 36));
        panel.child(MachineWidgets.label(IKey.lang("gui.interstellar_travel.upgrade.output"), 100, 72, 30));

        var information = new com.cleanroommc.modularui.widget.ScrollWidget<>(
                new com.cleanroommc.modularui.widget.scroll.VerticalScrollData())
                .pos(134, 20).size(110, 83);
        int row = 0;
        for (RocketStat stat : RocketStat.values()) {
            information.child(MachineWidgets.label(IKey.lang(stat.getTranslationKey()), 2, row * 22, 99));
            information.child(MachineWidgets.label(IKey.dynamic(() -> displayValue(stat)), 2, row * 22 + 10, 99));
            row++;
        }
        panel.child(information);
        return panel;
    }

    private String displayValue(RocketStat stat) {
        ItemStack rocket = inventory.getStackInSlot(SLOT_ROCKET);
        RocketStats stats;
        if (ItemPackedRocket.isPackedRocket(rocket)) {
            stats = displayStats(rocket, inventory.getStackInSlot(SLOT_INPUT));
        } else {
            rocket = inventory.getStackInSlot(SLOT_RESULT);
            if (rocket.isEmpty()) return "";
            stats = readStatsFrom(rocket);
        }
        if (stat.getKind() == RocketStat.Kind.LEVELED) {
            return stats.getLevel(stat) + "   " + Math.round(stats.getValue(stat) * 100) + "%";
        }
        return String.format(java.util.Locale.ROOT, "%.2f", stats.getValue(stat));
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

    public String getLastResult() {
        return lastResult;
    }

    /* =====================================================================
     *  文档 9.13 / 10.11 ~ 10.17：GUI 展示的强化数值
     * ===================================================================== */

    /** 当前火箭部件的强化属性（没有则返回空实例）。 */
    public RocketStats getRocketPartStats() {
        return readStatsFrom(inventory.getStackInSlot(SLOT_ROCKET));
    }

    /** 当前耐高温等级 0~3（文档 10.11 ~ 10.13）。 */
    public int getHeatInsulationLevel() {
        return getRocketPartStats().getRawLevel(RocketStat.HEAT_INSULATION);
    }

    /** 当前耐腐蚀等级 0~3（文档 10.14 ~ 10.16）。 */
    public int getCorrosionResistanceLevel() {
        return getRocketPartStats().getRawLevel(RocketStat.CORROSION_RESISTANCE);
    }

    /** 烧蚀层剩余耐久（文档 10.17）。 */
    public double getAblationDurability() {
        return getRocketPartStats().getRawCounter(RocketStat.ABLATION_LAYER);
    }

    /** 烧蚀层耐久上限（用于画进度条）；未定义时用属性表里的满级值。 */
    public double getAblationMax() {
        final double fromApi = RocketUpgradeRegistry.valueForLevel(RocketStat.ABLATION_LAYER, 3, 0.0D);
        return fromApi > 0.0D ? fromApi : 8000.0D;
    }

    /* =====================================================================
     *  校验
     * ===================================================================== */

    /** 输入槽里是否有可识别的强化物品。 */
    public boolean hasUpgradeItem() {
        return inventory.isItemValid(SLOT_INPUT, inventory.getStackInSlot(SLOT_INPUT));
    }

    /** 是否放了火箭部件。 */
    public boolean hasRocketPart() {
        return ItemPackedRocket.isPackedRocket(inventory.getStackInSlot(SLOT_ROCKET));
    }

    /** 能否开始强化。 */
    public boolean canUpgrade() {
        return hasUpgradeItem() && hasRocketPart() && inventory.getStackInSlot(SLOT_RESULT).isEmpty();
    }

    /* =====================================================================
     *  ITickable
     * ===================================================================== */

    @Override
    public void update() {
        if (world == null || world.isRemote) {
            return;
        }
        if (!canUpgrade()) {
            if (progress != 0 || ready) {
                progress = 0;
                ready = false;
                markDirty();
            }
            return;
        }
        if (ready) {
            return;
        }
        progress++;
        if (progress >= UPGRADE_TICKS) {
            progress = UPGRADE_TICKS;
            ready = true;
            applyUpgrade(null);
            markDirty();
        }
    }

    public int getProgress() {
        return progress;
    }

    public double getProgressFraction() {
        return (double) progress / (double) UPGRADE_TICKS;
    }

    public boolean isReady() {
        return ready;
    }

    /* =====================================================================
     *  强化（文档 9.13 / 10.11 ~ 10.17）
     * ===================================================================== */

    /**
     * 应用一次强化。
     *
     * <p>处理顺序：</p>
     * <ol>
     *   <li>物品在 {@link RocketUpgradeRegistry} 里注册过（本模组的 10 种涂料由
     *       {@code ItemRocketPaint} 自行登记）→ 直接交给它执行（它内部会
     *       {@code RocketStats.upgrade(...)} 并广播 {@code RocketStatsEvent.Applied}）；</li>
     *   <li>否则回落到 {@link UpgradePaints} 的按名映射（同样调用
     *       {@code RocketStats.upgrade(stat, level, ctx)} 并广播
     *       {@code new RocketStatsEvent.Applied(...)}）。</li>
     * </ol>
     *
     * @param player 触发者（可为 null）
     * @return 是否成功
     */
    public boolean applyUpgrade(EntityPlayer player) {
        if (world == null || world.isRemote) {
            return false;
        }
        final ItemStack input = inventory.getStackInSlot(SLOT_INPUT);
        if (!canUpgrade()) return false;
        final ItemStack rocketPart = inventory.getStackInSlot(SLOT_ROCKET).copy();

        // 强化数据写在火箭部件物品的 NBT 上（文档 9.13：为火箭添加强化属性）
        final NBTTagCompound itemTag = rocketPart.getTagCompound() == null
                ? new NBTTagCompound() : rocketPart.getTagCompound();
        final RocketStats stats = readStatsFrom(rocketPart);
        final double previousAblation = stats.ablationDurability();
        if (player != null) {
            stats.setOwnerId(player.getUniqueID());
        }

        final RocketStatsContext ctx = RocketStatsContext.builder()
                .owner(this)
                .ownerId(stats.getOwnerId())
                .pos(pos == null ? 0.0D : pos.getX(),
                     pos == null ? 0.0D : pos.getY(),
                     pos == null ? 0.0D : pos.getZ())
                .dimension(world.provider.getDimensionType().getName())
                .build();

        // 1) 公开扩展点：其它模组 / 本模组物品自行注册的强化道具
        boolean applied;
        final RocketStat targetStat;
        final int before;
        final int after;

        if (RocketUpgradeRegistry.hasUpgrade(input)) {
            final RocketUpgradeRegistry.IRocketUpgrade upgrade =
                    RocketUpgradeRegistry.get(input);
            targetStat = upgrade == null ? null : upgrade.getTargetStat();
            before = targetStat == null ? 0 : stats.getRawLevel(targetStat);
            applied = RocketUpgradeRegistry.apply(input.copy(), stats, ctx);
            after = targetStat == null ? 0 : stats.getRawLevel(targetStat);
            if (!applied) {
                lastResult = "gui.interstellar_travel.upgrade.no_change";
                return false;
            }
        } else {
            // 2) 回落：按注册名映射直接应用
            final UpgradePaints.InstallPlan plan = UpgradePaints.find(input);
            if (plan == null || plan.getStat() == null) {
                lastResult = "gui.interstellar_travel.upgrade.unknown_item";
                return false;
            }
            targetStat = plan.getStat();
            before = plan.isCounter() ? 0 : stats.getRawLevel(targetStat);

            if (plan.isCounter()) {
                // 计数属性（烧蚀层耐久，文档 10.17）：恢复到 plan 给出的值，只恢复不削减
                final double current = stats.getRawCounter(targetStat);
                if (current >= plan.getCounterDelta()) {
                    lastResult = "gui.interstellar_travel.upgrade.already_full";
                    return false;
                }
                stats.setRawCounter(targetStat, plan.getCounterDelta());
                applied = true;
            } else {
                applied = stats.upgrade(targetStat, plan.getLevel(), ctx);
                if (!applied) {
                    lastResult = "gui.interstellar_travel.upgrade.no_change";
                    return false;
                }
            }
            after = plan.isCounter() ? 0 : stats.getRawLevel(targetStat);
            // 文档要求强化台在应用成功后广播事件
            MinecraftForge.EVENT_BUS.post(new RocketStatsEvent.Applied(
                    targetStat, before, after, stats, ctx));
        }

        // 写回物品 NBT
        final NBTTagCompound out = new NBTTagCompound();
        stats.writeToNBT(out);
        itemTag.setTag(ROCKET_STATS_TAG, out);
        if (stats.ablationDurability() != previousAblation) {
            NBTTagCompound rocketData = itemTag.getCompoundTag(ItemPackedRocket.ROCKET_DATA);
            rocketData.setDouble("Ablation", stats.ablationDurability());
            itemTag.setTag(ItemPackedRocket.ROCKET_DATA, rocketData);
        }
        rocketPart.setTagCompound(itemTag);
        inventory.setStackInSlot(SLOT_ROCKET, ItemStack.EMPTY);
        inventory.setStackInSlot(SLOT_RESULT, rocketPart);

        // 消耗一个涂料 / 烧蚀层
        input.shrink(1);
        if (input.isEmpty()) {
            inventory.setStackInSlot(SLOT_INPUT, ItemStack.EMPTY);
        } else {
            inventory.setStackInSlot(SLOT_INPUT, input);
        }

        lastResult = "gui.interstellar_travel.upgrade.success";
        ready = false;
        progress = 0;
        markDirty();

        if (player != null && targetStat != null) {
            player.sendStatusMessage(new TextComponentTranslation(
                    "gui.interstellar_travel.upgrade.success",
                    new TextComponentTranslation(targetStat.getTranslationKey())), true);
        }
        return true;
    }

    /**
     * 把强化数据从部件物品读出（供 GUI / 物理层查询）。
     *
     * @return 该物品上的强化属性；没有则返回空实例
     */
    public RocketStats displayStats(ItemStack rocket, ItemStack material) {
        RocketStats stats = readStatsFrom(rocket);
        UpgradePaints.InstallPlan plan = UpgradePaints.find(material);
        if (plan != null) {
            if (plan.isCounter()) {
                stats.setRawCounter(plan.getStat(),
                        Math.max(stats.getRawCounter(plan.getStat()), plan.getCounterDelta()));
            } else {
                stats.upgrade(plan.getStat(), plan.getLevel(), RocketStatsContext.builder()
                        .owner(this).ownerId(stats.getOwnerId())
                        .pos(pos.getX(), pos.getY(), pos.getZ())
                        .dimension(world.provider.getDimensionType().getName()).build());
            }
        }
        return stats;
    }

    public static RocketStats readStatsFrom(ItemStack stack) {
        final RocketStats stats = new RocketStats();
        if (stack != null && !stack.isEmpty() && stack.hasTagCompound()
                && stack.getTagCompound().hasKey(ROCKET_STATS_TAG)) {
            stats.readFromNBT(stack.getTagCompound().getCompoundTag(ROCKET_STATS_TAG));
        }
        return stats;
    }

    /* =====================================================================
     *  掉落
     * ===================================================================== */

    public void dropContents() {
        if (world == null || world.isRemote) {
            return;
        }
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
        inventory.writeToNBT(compound);
        compound.setInteger("Facing", facing.getIndex());
        compound.setInteger("Progress", progress);
        compound.setBoolean("Ready", ready);
        compound.setString("LastResult", lastResult == null ? "" : lastResult);
        return compound;
    }

    @Override
    public void readFromNBT(NBTTagCompound compound) {
        super.readFromNBT(compound);
        if (compound.hasKey(inventory.getNbtKey(), 10)) {
            NBTTagCompound slots = compound.getCompoundTag(inventory.getNbtKey()).copy();
            slots.setInteger("Size", SLOT_COUNT);
            inventory.deserializeNBT(slots);
        }
        facing = EnumFacing.byIndex(compound.getInteger("Facing") & 7);
        progress = compound.getInteger("Progress");
        ready = compound.getBoolean("Ready");
        lastResult = compound.getString("LastResult");
    }
}
