package com.interstellartravel.tile;

import com.interstellartravel.math.Constants;
import com.interstellartravel.math.ThrusterMath;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ITickable;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.energy.CapabilityEnergy;
import net.minecraftforge.energy.IEnergyStorage;

/**
 * 霍尔推进器 TileEntity（设定文档 9.4 / 4.4 / 11.4 与判定逻辑「二、2.3」）。
 *
 * <ul>
 *   <li>RF 存储上限 {@code Long.MAX_VALUE}；</li>
 *   <li>{@code maxRfPerTick}：GUI 中可设置的每 tick 最大 RF 消耗，0 = 无上限；</li>
 *   <li>推力 = {@link ThrusterMath#hallThrust(double, double)}；</li>
 *   <li>消耗 = {@link ThrusterMath#hallRfConsumption(long, long)}；</li>
 *   <li>超出数量上限时不消耗 RF、不产生推力（判定逻辑 2.3）。</li>
 * </ul>
 */
public class TileHallThruster extends TileThrusterBase implements ITickable, IEnergyStorage {

    /** RF 存储（容量 Long.MAX_VALUE，文档 4.4）。 */
    private final TileEnergyStorage energy = new TileEnergyStorage();

    /** 文档 11.4：1 个「能量 / 升级」槽。 */
    private final TileItemHandler inventory = new TileItemHandler(this, 1, "Charge");

    private EnumFacing facing = EnumFacing.NORTH;

    /** GUI 11.4：最大 RF 消耗，0 = 无上限。 */
    private long maxRfPerTick = Constants.hallThrusterDefaultMaxRF;

    /** 上一个 tick 经工作模式和预付余额折算后实际扣除的 RF。 */
    private long lastConsumedRf;
    private double lastThrust;
    private double paidRf;
    private long lastBurnTick = Long.MIN_VALUE;

    /** 由飞船层写入：是否因超出数量上限而不工作（判定逻辑 2.3）。 */
    private boolean suppressed;

    public TileHallThruster() {}

    /** 设备自身的 tick 只更新显示状态，所有耗电由实际推进请求产生。 */
    @Override
    public void update() {
        if (world == null || world.isRemote) return;
        if (suppressed || world.getTotalWorldTime() - 1 > lastBurnTick) {
            lastConsumedRf = 0L;
            lastThrust = 0.0D;
        }
    }

    /** 依据当前储能试算满油门推力，不提取能量。 */
    public double getAvailableThrust() {
        if (suppressed || !hasFrontClearance()) return 0.0D;
        if (world != null && lastBurnTick == world.getTotalWorldTime()) return 0.0D;
        long budget = planConsumption(maxRfPerTick, energy.getEnergyStoredLong());
        return thrustFor(budget) * mode().output;
    }

    /**
     * 由服务端飞船物理层在实际产生推力时调用。
     * 油门按比例折算满油门推力与耗电量，保留工作模式的冲量效率。
     */
    public double fire(double throttle) {
        if (!(throttle > 0) || (world != null && world.isRemote)) return 0.0D;
        double fraction = Math.min(1.0D, throttle);
        double thrust = getAvailableThrust() * fraction;
        if (!(thrust > 0) || !Double.isFinite(thrust)) return 0.0D;
        long budget = planConsumption(maxRfPerTick, energy.getEnergyStoredLong());
        double cost = mode().demand(budget) * fraction;
        lastConsumedRf = energy.extractEnergyInternal((long) Math.ceil(Math.max(0, cost - paidRf)), false);
        paidRf = Math.max(0, paidRf + lastConsumedRf - cost);
        lastThrust = thrust;
        if (world != null) lastBurnTick = world.getTotalWorldTime();
        markDirty();
        return thrust;
    }

    /** 直接根据传入的储量试算一次（不修改状态），供 GUI 预览 / 物理层调用。 */
    public static long planConsumption(long maxRfPerTick, long storedRf) {
        return ThrusterMath.hallRfConsumption(maxRfPerTick, storedRf);
    }

    /* =====================================================================
     *  推力（文档 4.4）
     * ===================================================================== */

    /** 本 tick 实际消耗的 RF。 */
    public long getLastConsumedRf() {
        return lastConsumedRf;
    }

    /** 当前推力由已加载的霍尔公式与工作模式决定。 */
    public double getCurrentThrust() {
        if (suppressed || !hasFrontClearance()) {
            return 0.0D;
        }
        return lastThrust;
    }

    /** 在给定消耗量下的推力（不依赖本 tick 状态）。 */
    public static double thrustFor(double consumedRf) {
        return ThrusterMath.hallThrust(Constants.hallThrustCoefficient, consumedRf);
    }

    /** 反向计算：要达到目标推力，每 tick 需要多少 RF。 */
    public static double rfForThrust(double targetThrust) {
        return ThrusterMath.hallRfForThrust(Constants.hallThrustCoefficient, targetThrust);
    }

    /** 文档 4.4：霍尔推进器无速度上限，返回 {@code Infinity}。 */
    public double getSpeedLimit() {
        return Double.POSITIVE_INFINITY;
    }

    /* =====================================================================
     *  GUI 11.4 用到的字段
     * ===================================================================== */

    public long getMaxRfPerTick() {
        return maxRfPerTick;
    }

    /** 设置每 tick 最大 RF 消耗；{@code <= 0} 视为无上限（文档 11.4）。 */
    public void setMaxRfPerTick(long maxRfPerTick) {
        this.maxRfPerTick = maxRfPerTick <= 0L ? 0L : maxRfPerTick;
        markDirty();
    }

    /** 是否无上限消耗。 */
    public boolean isUnlimitedRf() {
        return maxRfPerTick <= 0L;
    }

    public TileEnergyStorage getEnergyStorage() {
        return energy;
    }

    /** 文档 11.4 的「能量 / 升级」槽。 */
    public TileItemHandler getInventory() {
        return inventory;
    }

    public boolean hasFrontClearance() {
        return ThrusterClearance.isClear(world, pos, facing);
    }

    public EnumFacing getThrustDirection() {
        return facing.getOpposite();
    }

    public EnumFacing getFacing() {
        return facing;
    }

    public void setFacing(EnumFacing facing) {
        this.facing = facing == null ? EnumFacing.NORTH : facing;
        markDirty();
    }

    public boolean isSuppressed() {
        return suppressed;
    }

    public void setSuppressed(boolean suppressed) {
        this.suppressed = suppressed;
    }

    /* =====================================================================
     *  IEnergyStorage 转发（方块 / TE 都是 RF 接收器）
     * ===================================================================== */

    @Override
    public int receiveEnergy(int maxReceive, boolean simulate) {
        final int accepted = energy.receiveEnergy(maxReceive, simulate);
        if (!simulate && accepted != 0) {
            markDirty();
        }
        return accepted;
    }

    @Override
    public int extractEnergy(int maxExtract, boolean simulate) {
        final int taken = energy.extractEnergy(maxExtract, simulate);
        if (!simulate && taken != 0) {
            markDirty();
        }
        return taken;
    }

    @Override
    public int getEnergyStored() {
        return energy.getEnergyStored();
    }

    @Override
    public int getMaxEnergyStored() {
        return energy.getMaxEnergyStored();
    }

    @Override
    public boolean canExtract() {
        return true;
    }

    @Override
    public boolean canReceive() {
        return true;
    }

    /* =====================================================================
     *  能力
     * ===================================================================== */

    @Override
    public boolean hasCapability(Capability<?> capability, EnumFacing side) {
        if (capability == CapabilityEnergy.ENERGY
                || capability == net.minecraftforge.items.CapabilityItemHandler.ITEM_HANDLER_CAPABILITY) {
            return true;
        }
        return super.hasCapability(capability, side);
    }

    @Override
    public <T> T getCapability(Capability<T> capability, EnumFacing side) {
        if (capability == CapabilityEnergy.ENERGY) {
            return CapabilityEnergy.ENERGY.cast(this);
        }
        if (capability == net.minecraftforge.items.CapabilityItemHandler.ITEM_HANDLER_CAPABILITY) {
            return net.minecraftforge.items.CapabilityItemHandler.ITEM_HANDLER_CAPABILITY
                    .cast(inventory);
        }
        return super.getCapability(capability, side);
    }

    /* =====================================================================
     *  NBT
     * ===================================================================== */

    @Override
    public NBTTagCompound writeToNBT(NBTTagCompound compound) {
        super.writeToNBT(compound);
        energy.writeToNBT(compound);
        compound.setLong("MaxRfPerTick", maxRfPerTick);
        compound.setDouble("PaidRF", paidRf);
        compound.setInteger("Facing", facing.getIndex());
        inventory.writeToNBT(compound);
        return compound;
    }

    @Override
    public void readFromNBT(NBTTagCompound compound) {
        super.readFromNBT(compound);
        energy.readFromNBT(compound);
        if (compound.hasKey("MaxRfPerTick")) maxRfPerTick = compound.getLong("MaxRfPerTick");
        paidRf = compound.getDouble("PaidRF");
        if (!(paidRf >= 0 && paidRf < 1)) paidRf = 0;
        facing = EnumFacing.byIndex(compound.getInteger("Facing") & 7);
        inventory.readFromNBT(compound);
    }
}
