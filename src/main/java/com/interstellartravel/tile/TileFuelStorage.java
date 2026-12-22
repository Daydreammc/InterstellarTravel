package com.interstellartravel.tile;

import com.interstellartravel.core.registry.ModCapabilities;

import net.minecraft.nbt.NBTTagCompound;

/**
 * 可持久化的燃料存储（设定文档 4.6 / 9.1）。
 *
 * <p>直接复用 {@link ModCapabilities.FuelStorageImpl}（接口默认实现必须原样使用），
 * 这里只补上 NBT 序列化与容量配置。</p>
 *
 * <p><b>注意</b>：{@link ModCapabilities.FuelStorageImpl#setFuel(long)} 会按 maxFuel 夹取，
 * 因此 {@link #readFromNBT(NBTTagCompound)} 必须<b>先</b>恢复 maxFuel 再恢复 fuel。</p>
 */
public class TileFuelStorage extends ModCapabilities.FuelStorageImpl {

    /** 数据变更时设置，供 TileEntity 调 {@code markDirty()}。 */
    private boolean dirty;

    public TileFuelStorage() {
        this(com.interstellartravel.math.Constants.fuelDefaultMax,
             "galacticraft:fuel",
             com.interstellartravel.math.Constants.fuelDefaultDensity);
    }

    public TileFuelStorage(long maxFuel, String fuelType, double density) {
        setMaxFuel(maxFuel);
        setFuelType(fuelType);
        setDensity(density);
    }

    /* =====================================================================
     *  NBT
     * ===================================================================== */

    public NBTTagCompound writeToNBT(NBTTagCompound tag) {
        tag.setLong("Fuel", getFuel());
        tag.setLong("MaxFuel", getMaxFuel());
        tag.setString("FuelType", getFuelType());
        tag.setDouble("FuelDensity", super.getFuelDensity());
        return tag;
    }

    public void readFromNBT(NBTTagCompound tag) {
        // 顺序很重要：先容器上限，再液位
        setMaxFuel(tag.getLong("MaxFuel"));
        if (tag.hasKey("FuelType")) {
            setFuelType(tag.getString("FuelType"));
        }
        if (tag.hasKey("FuelDensity")) {
            setDensity(tag.getDouble("FuelDensity"));
        }
        setFuel(tag.getLong("Fuel"));
    }

    /* =====================================================================
     *  覆盖：变更时打脏标记
     * ===================================================================== */

    @Override
    public void setFuel(long fuelMb) {
        final long before = getFuel();
        super.setFuel(fuelMb);
        if (before != getFuel()) {
            dirty = true;
        }
    }

    @Override
    public long receiveFuel(long amount) {
        final long accepted = super.receiveFuel(amount);
        if (accepted != 0L) {
            dirty = true;
        }
        return accepted;
    }

    @Override
    public long extractFuel(long amount) {
        final long taken = super.extractFuel(amount);
        if (taken != 0L) {
            dirty = true;
        }
        return taken;
    }

    /* =====================================================================
     *  辅助
     * ===================================================================== */

    public boolean isDirty() {
        return dirty;
    }

    public void clearDirty() {
        dirty = false;
    }

    /** 是否有足够燃料（文档 4.6 白名单 + 余量判断的「余量」部分）。 */
    public boolean hasFuel() {
        return getFuel() > 0L;
    }

    /** 按燃料密度换算成质量（文档 4.7：燃料质量 = 数量 × 密度）。 */
    @Override
    public double getFuelDensity() {
        return com.interstellartravel.api.fuel.FuelRegistry.INSTANCE.configuredDensity(getFuelType(),super.getFuelDensity());
    }

    public double getFuelMass() {
        return com.interstellartravel.math.MassMath.fuelMass(getFuel(), getFuelDensity());
    }

    /** 扩容到指定上限（燃料箱拼接时会用到，数量 × 单箱容量）。 */
    public void setMaxFuelAndKeep(long maxFuel) {
        setMaxFuel(maxFuel);
        dirty = true;
    }

    /** 直接设置燃料类型，并按白名单重算密度（文档 3.1 / 3.2）。 */
    public void setFuelTypeWithDensity(String fluidName) {
        setFuelType(fluidName);
        setDensity(com.interstellartravel.api.fuel.FuelRegistry.INSTANCE
                .densityOf(fluidName, com.interstellartravel.math.Constants.fuelDefaultDensity));
        dirty = true;
    }
}
