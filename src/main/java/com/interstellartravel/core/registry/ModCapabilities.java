package com.interstellartravel.core.registry;

import java.util.concurrent.Callable;

import com.interstellartravel.api.capability.IFuelStorage;
import com.interstellartravel.api.capability.IRocketStatsHolder;
import com.interstellartravel.api.capability.IShipCore;
import com.interstellartravel.api.capability.IStarChartHolder;
import com.interstellartravel.api.rocket.RocketStats;

import net.minecraft.nbt.NBTBase;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.EnumFacing;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.CapabilityInject;
import net.minecraftforge.common.capabilities.CapabilityManager;
import com.interstellartravel.tile.StarChartInventory;

/**
 * Forge 能力注册（设定文档 4.6 / 4.11 / 9.1）。
 *
 * <p>其它模组获取示例：</p>
 * <pre>{@code
 * IFuelStorage fuel = stack.getCapability(ModCapabilities.FUEL_STORAGE, null);
 * }</pre>
 */
public final class ModCapabilities {

    private ModCapabilities() {}

    @CapabilityInject(IRocketStatsHolder.class)
    public static Capability<IRocketStatsHolder> ROCKET_STATS;

    @CapabilityInject(IFuelStorage.class)
    public static Capability<IFuelStorage> FUEL_STORAGE;

    @CapabilityInject(IStarChartHolder.class)
    public static Capability<IStarChartHolder> STAR_CHART_HOLDER;

    @CapabilityInject(IShipCore.class)
    public static Capability<IShipCore> SHIP_CORE;

    public static void register() {
        CapabilityManager.INSTANCE.register(IRocketStatsHolder.class,
                new RocketStatsStorage(), RocketStatsHolderImpl::new);
        CapabilityManager.INSTANCE.register(IFuelStorage.class,
                new FuelStorageStorage(), FuelStorageImpl::new);
        CapabilityManager.INSTANCE.register(IStarChartHolder.class,
                new StarChartStorage(), StarChartHolderImpl::new);
        CapabilityManager.INSTANCE.register(IShipCore.class,
                new ShipCoreStorage(), ShipCoreImpl::new);
    }

    /* =====================================================================
     *  默认实现
     * ===================================================================== */

    /** 只为「有燃料的物件」持有强化属性数据。 */
    public static class RocketStatsHolderImpl implements IRocketStatsHolder {
        private final RocketStats stats = new RocketStats();

        @Override
        public RocketStats getRocketStats() {
            return stats;
        }
    }

    public static class FuelStorageImpl implements IFuelStorage {
        private long fuel;
        private long maxFuel = 1000L;
        private String fuelType = "galacticraft:fuel";
        private double density = 0.001D;

        @Override public long getFuel() { return fuel; }
        @Override public void setFuel(long fuelMb) { this.fuel = Math.max(0L, Math.min(fuelMb, maxFuel)); }
        @Override public long getMaxFuel() { return maxFuel; }
        @Override public String getFuelType() { return fuelType; }
        @Override public double getFuelDensity() { return density; }

        public void setMaxFuel(long maxFuel) { this.maxFuel = Math.max(0L, maxFuel); }
        public void setFuelType(String fuelType) { this.fuelType = fuelType; }
        public void setDensity(double density) { this.density = density; }

        @Override
        public long receiveFuel(long amount) {
            if (amount <= 0L) {
                return 0L;
            }
            final long accepted = Math.min(amount, maxFuel - fuel);
            fuel += accepted;
            return accepted;
        }

        @Override
        public long extractFuel(long amount) {
            if (amount <= 0L) {
                return 0L;
            }
            final long taken = Math.min(amount, fuel);
            fuel -= taken;
            return taken;
        }
    }

    public static class StarChartHolderImpl implements IStarChartHolder {
        private final StarChartInventory handler = new StarChartInventory();

        @Override
        public net.minecraftforge.items.IItemHandler getStarChartInventory() {
            return handler;
        }
    }

    public static class ShipCoreImpl implements IShipCore {
        private com.interstellartravel.api.ship.IShip ship;
        private boolean sealed;

        @Override public com.interstellartravel.api.ship.IShip getShip() { return ship; }
        @Override public void setShip(com.interstellartravel.api.ship.IShip ship) { this.ship = ship; }
        @Override public boolean isSealed() { return sealed; }
        @Override public void setSealed(boolean sealed) { this.sealed = sealed; }
    }

    /* =====================================================================
     *  存储（NBT）
     * ===================================================================== */

    public static class RocketStatsStorage implements Capability.IStorage<IRocketStatsHolder> {
        @Override
        public NBTBase writeNBT(Capability<IRocketStatsHolder> capability,
                                IRocketStatsHolder instance, EnumFacing side) {
            final NBTTagCompound tag = new NBTTagCompound();
            instance.getRocketStats().writeToNBT(tag);
            return tag;
        }

        @Override
        public void readNBT(Capability<IRocketStatsHolder> capability,
                            IRocketStatsHolder instance, EnumFacing side, NBTBase nbt) {
            if (nbt instanceof NBTTagCompound) {
                instance.getRocketStats().readFromNBT((NBTTagCompound) nbt);
            }
        }
    }

    public static class FuelStorageStorage implements Capability.IStorage<IFuelStorage> {
        @Override
        public NBTBase writeNBT(Capability<IFuelStorage> capability,
                                IFuelStorage instance, EnumFacing side) {
            final NBTTagCompound tag = new NBTTagCompound();
            tag.setLong("Fuel", instance.getFuel());
            tag.setLong("MaxFuel", instance.getMaxFuel());
            tag.setString("FuelType", instance.getFuelType());
            tag.setDouble("Density", instance.getFuelDensity());
            return tag;
        }

        @Override
        public void readNBT(Capability<IFuelStorage> capability,
                            IFuelStorage instance, EnumFacing side, NBTBase nbt) {
            if (!(nbt instanceof NBTTagCompound)) {
                return;
            }
            final NBTTagCompound tag = (NBTTagCompound) nbt;
            if (instance instanceof FuelStorageImpl) {
                final FuelStorageImpl impl = (FuelStorageImpl) instance;
                impl.setMaxFuel(tag.getLong("MaxFuel"));
                impl.setFuelType(tag.getString("FuelType"));
                impl.setDensity(tag.getDouble("Density"));
                instance.setFuel(tag.getLong("Fuel"));
            }
        }
    }

    public static class StarChartStorage implements Capability.IStorage<IStarChartHolder> {
        @Override
        public NBTBase writeNBT(Capability<IStarChartHolder> capability,
                                IStarChartHolder instance, EnumFacing side) {
            if (instance instanceof StarChartHolderImpl) {
                return ((StarChartHolderImpl) instance).handler.serializeNBT();
            }
            return new NBTTagCompound();
        }

        @Override
        public void readNBT(Capability<IStarChartHolder> capability,
                            IStarChartHolder instance, EnumFacing side, NBTBase nbt) {
            if (instance instanceof StarChartHolderImpl && nbt instanceof NBTTagCompound) {
                ((StarChartHolderImpl) instance).handler.deserializeNBT((NBTTagCompound) nbt);
            }
        }
    }

    public static class ShipCoreStorage implements Capability.IStorage<IShipCore> {
        @Override
        public NBTBase writeNBT(Capability<IShipCore> capability,
                                IShipCore instance, EnumFacing side) {
            final NBTTagCompound tag = new NBTTagCompound();
            tag.setBoolean("Sealed", instance.isSealed());
            if (instance.getShip() != null) {
                tag.setString("Ship", instance.getShip().getUuid().toString());
            }
            return tag;
        }

        @Override
        public void readNBT(Capability<IShipCore> capability,
                            IShipCore instance, EnumFacing side, NBTBase nbt) {
            if (!(nbt instanceof NBTTagCompound)) {
                return;
            }
            final NBTTagCompound tag = (NBTTagCompound) nbt;
            instance.setSealed(tag.getBoolean("Sealed"));
            if (tag.hasKey("Ship")) {
                try {
                    instance.setShip(com.interstellartravel.core.ship.ShipRegistry.INSTANCE
                            .get(java.util.UUID.fromString(tag.getString("Ship"))));
                } catch (IllegalArgumentException ignored) {
                    // 非法 UUID，忽略
                }
            }
        }
    }

    /* ------------------------------------------------------------------ */

    /** 供 {@code AttachCapabilitiesEvent} 使用的 Callable 工厂。 */
    public static final Callable<IRocketStatsHolder> ROCKET_STATS_FACTORY = RocketStatsHolderImpl::new;
}
