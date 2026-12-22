package com.interstellartravel.tile;

import java.util.List;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.WeakHashMap;
import java.util.NavigableMap;
import java.util.TreeMap;
import java.util.UUID;

import com.interstellartravel.api.capability.IRocketStatsHolder;
import com.interstellartravel.api.capability.IShipCore;
import com.interstellartravel.api.capability.IStarChartHolder;
import com.interstellartravel.api.rocket.RocketStats;
import com.interstellartravel.api.ship.IShip;
import com.interstellartravel.api.ship.ShipStatus;
import com.interstellartravel.core.registry.ModCapabilities;
import com.interstellartravel.core.ship.ThrustDirection;
import com.interstellartravel.math.MassMath;
import com.interstellartravel.math.ThrusterMath;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ITickable;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.items.ItemStackHandler;

/**
 * 飞船控制器 TileEntity（设定文档 9.1 / 4.11 / 7.3 与判定逻辑「一、飞船判定逻辑」）。
 *
 * <p>NBT 至少保存：燃料、目的地、航行状态、航线图物品、飞船名称、可见性、飞船 UUID。</p>
 *
 * <p>本类同时提供四种能力：</p>
 * <ul>
 *   <li>{@code IRocketStatsHolder}（{@link ModCapabilities.RocketStatsHolderImpl}）</li>
 *   <li>{@code IFuelStorage}（{@link TileFuelStorage}）</li>
 *   <li>{@code IStarChartHolder}（按需扩展的航线图存储）</li>
 *   <li>{@code IShipCore}（文档 1.2：是否完成气密检测）</li>
 * </ul>
 */
public class TileController extends TileEntity
        implements ITickable, IRocketStatsHolder, IStarChartHolder, IShipCore, DropsContents {

    /* =====================================================================
     *  能力实例
     * ===================================================================== */

    private final RocketStats rocketStats = new RocketStats();
    private final StarChartInventory starChartInventory = new StarChartInventory() {
        @Override protected void onContentsChanged(int slot) {
            super.onContentsChanged(slot);
            markDirty();
        }
    };

    /**
     * 非航线图模式下的「展示槽」（文档 11.1 控制器 GUI 的 1 个槽位）。
     *
     * <p>{@code ContainerController} 通过
     * {@code CapabilityItemHandler.ITEM_HANDLER_CAPABILITY} 取它。</p>
     */
    private final TileItemHandler displayInventory = new TileItemHandler(this, 1, "Display");

    /* =====================================================================
     *  飞船身份（文档 4.11 / 9.1）
     * ===================================================================== */

    private UUID shipUuid;
    private UUID ownerId;
    private String shipName = "";
    private boolean shipPublic = true;

    /* =====================================================================
     *  航行状态（文档 9.1：目的地 + 航行状态）
     * ===================================================================== */

    private String destinationId = "";
    private int navigationStatus = ShipStatus.FORMING.ordinal();
    private int navigationTicks;
    private double speedAuPerSecond;

    /* ---------------- 文档 11.1 控制器 GUI 的油门（-1 ~ +1） ---------------- */

    private double forwardThrottle;
    private double verticalThrottle;
    private double angularThrottle;
    /** 左右平移油门（A / D，文档十四：固定 ±1）。 */
    private double strafeThrottle;
    /** 方向微调油门（空格向上 / Alt 向下，文档十四：渐变）。 */
    private double adjustThrottle;
    /** 是否请求自动停泊（文档 4.9 / 按键 Tab）。 */
    private boolean dockingRequested;

    /* ---------------- 飞船位置快照（Au，文档 11.1「位置」行） ---------------- */

    private double shipX;
    private double shipY;
    private double shipZ;

    /** 总质量（kg，文档 4.7 / 11.1）。由飞船物理层写入。 */
    private double totalMass;

    /** 各等级推进器数量（文档 11.1 的 T1~T5 / 霍尔计数行）。 */
    private final int[] thrusterCounts = new int[6];

    /* =====================================================================
     *  核心发布的飞船结构
     * ===================================================================== */

    private EnumFacing lastKnownFacing = EnumFacing.NORTH;

    private TileSpaceStationCore stationCore;
    private ShipStructureScan structure;
    private TileController fuelController;
    private TileSpaceStationCore requestedCore;
    private boolean checkStructureOnLoad;

    @Override
    public void onLoad() {
        super.onLoad();
        checkStructureOnLoad = true;
    }

    /* =====================================================================
     *  ITickable
     * ===================================================================== */

    @Override
    public void update() {
        if (world == null || world.isRemote) {
            return;
        }
        if (checkStructureOnLoad) {
            checkStructureOnLoad = false;
            if (stationCore == null) refreshStructure();
        }
        pruneFuelTankReports();
    }

    /* =====================================================================
     *  IFuelStorage / IRocketStatsHolder / IStarChartHolder 转发
     * ===================================================================== */

    @Override
    public RocketStats getRocketStats() {
        return rocketStats;
    }

    /** 航线图能力实例本体（{@code IStarChartHolder} 由本类自身实现）。 */
    public IStarChartHolder getStarChartCapability() {
        return this;
    }

    @Override
    public StarChartInventory getStarChartInventory() {
        return starChartInventory;
    }

    /* =====================================================================
     *  IShipCore（文档 1.2）
     * ===================================================================== */

    @Override
    public IShip getShip() {
        if (shipUuid == null || (world != null && !world.isRemote && stationCore == null)) {
            return null;
        }
        try {
            if (!com.interstellartravel.api.InterstellarTravelAPI.isReady()) {
                return null;
            }
            return com.interstellartravel.api.InterstellarTravelAPI.ships().get(shipUuid);
        } catch (Throwable ignored) {
            // 注册表尚未初始化或该舰未注册；UUID 仍保存在 NBT 里，稍后可重新解析
            return null;
        }
    }

    @Override
    public void setShip(IShip ship) {
        this.shipUuid = ship == null ? null : ship.getUuid();
        if (ship instanceof com.interstellartravel.core.ship.ShipImpl impl) impl.attachFuelController(this);
        if (ship != null) {
            if (ship.getName() != null && !ship.getName().isEmpty()) {
                this.shipName = ship.getName();
            }
            this.shipPublic = ship.isPublic();
            if (ship.getOwnerId() != null) {
                this.ownerId = ship.getOwnerId();
            }
            this.navigationStatus = ship.getStatus().ordinal();
            this.destinationId = ship.getCelestialBodyId() == null ? "" : ship.getCelestialBodyId();
        }
        markDirty();
    }

    @Override
    public boolean isSealed() {
        return structure != null && !structure.air.isEmpty();
    }

    /** Pressure is read-only here. Only Galacticraft can change the atmosphere. */
    @Override
    public void setSealed(boolean sealed) {
        if (stationCore != null) stationCore.forceRefresh();
    }

    /* =====================================================================
     *  身份访问器
     * ===================================================================== */

    public UUID getShipUuid() {
        return shipUuid;
    }

    public void setShipUuid(UUID shipUuid) {
        if (this.shipUuid == null) {
            // 文档 4.11：UUID 创建后不可修改
            this.shipUuid = shipUuid;
            markDirty();
        }
    }

    public String getShipName() {
        return shipName;
    }

    public void setShipName(String shipName) {
        this.shipName = shipName == null ? "" : shipName;
        markDirty();
    }

    /** 文档 4.11：可见性 —— 公开 / 私有。 */
    public boolean isShipPublic() {
        return shipPublic;
    }

    public void setShipPublic(boolean shipPublic) {
        this.shipPublic = shipPublic;
        markDirty();
    }

    /** 文档 1.4：玩家是否可以看到这艘船。 */
    public boolean isVisibleTo(UUID playerId) {
        if (shipPublic) {
            return true;
        }
        if (playerId == null) {
            return false;
        }
        if (playerId.equals(ownerId)) {
            return true;
        }
        final IShip ship = getShip();
        return ship != null && ship.getMembers().contains(playerId);
    }

    public UUID getOwnerId() {
        return ownerId;
    }

    public void setOwnerId(UUID ownerId) {
        this.ownerId = ownerId;
        markDirty();
    }

    /* =====================================================================
     *  航行状态（文档 9.1 / 7.2）
     * ===================================================================== */

    public Set<BlockPos> navigationMounts() {
        return structure == null ? Set.of() : java.util.Collections.unmodifiableSet(structure.motors);
    }

    public Set<BlockPos> getStructureBlocks() {
        return stationCore == null ? Set.of() : stationCore.getStructureBlocks();
    }

    public double structureMass() {
        return structure == null ? 0 : structure.mass;
    }

    void installStructure(TileSpaceStationCore core, ShipStructureScan snapshot,
                          TileController primary, IShip ship) {
        requestedCore = null;
        stationCore = core;
        structure = snapshot;
        fuelController = primary;
        publishFuelMounts(primary == this ? snapshot.tanks : Set.of());
        reportedFuelTanks.values().removeIf(tank -> primary != this || !snapshot.tanks.contains(tank.getPos()));
        if (!java.util.Objects.equals(shipUuid, ship == null ? null : ship.getUuid())) setShip(ship);
        else if (ship != null) {
            shipName = ship.getName();
            shipPublic = ship.isPublic();
            markDirty();
        }
        totalMass = ship == null ? snapshot.mass : ship.getMass();
        if (ship == null) navigationStatus = ShipStatus.FORMING.ordinal();
    }

    void detachStructure(TileSpaceStationCore core) {
        if (core != stationCore) return;
        removeFuelMounts();
        reportedFuelTanks.clear();
        stationCore = null;
        requestedCore = null;
        structure = null;
        totalMass = 0;
        fuelController = null;
        setShip(null);
        navigationStatus = ShipStatus.FORMING.ordinal();
    }

    public boolean refreshStructure() {
        if (world == null || world.isRemote || !com.interstellartravel.world.ModDimensions.isStationWorld(world))
            return false;
        TileSpaceStationCore core = stationCore;
        if (core == null || core.isInvalid()) {
            double nearest = Double.POSITIVE_INFINITY;
            core = null;
            for (TileEntity tile : world.loadedTileEntityList) {
                if (tile instanceof TileSpaceStationCore candidate && !candidate.isInvalid()) {
                    double distance = pos.distanceSq(candidate.getPos());
                    if (distance < nearest) {
                        nearest = distance;
                        core = candidate;
                    }
                }
            }
        }
        if (core == null) return false;
        requestedCore = core;
        core.forceRefresh();
        return true;
    }

    public int refreshStatus() {
        TileSpaceStationCore core = requestedCore == null ? stationCore : requestedCore;
        if (core == null || core.isInvalid() || !world.isBlockLoaded(core.getPos())) {
            requestedCore = null;
            return 0;
        }
        if (core.isScanning()) return 1;
        if (core.waitingForChunks()) return 2;
        requestedCore = null;
        return 0;
    }

    public record FuelTotals(long amount, long capacity, double mass) {
        public static final FuelTotals EMPTY = new FuelTotals(0,0,0);
    }

    // Index the existing structural positions without loading or looking up fuel tanks.
    private static final Map<World, Map<BlockPos, Set<BlockPos>>> FUEL_MOUNTS = new WeakHashMap<>();
    private Set<BlockPos> publishedFuelMounts = Set.of();

    private void publishFuelMounts(Set<BlockPos> mounts) {
        if (publishedFuelMounts.equals(mounts)) return;
        removeFuelMounts();
        if (mounts.isEmpty()) return;
        Map<BlockPos, Set<BlockPos>> index = FUEL_MOUNTS.computeIfAbsent(world, key -> new HashMap<>());
        for (BlockPos mount : mounts) {
            index.computeIfAbsent(mount, key -> new TreeSet<>()).add(pos.toImmutable());
        }
        publishedFuelMounts = mounts;
    }

    private void removeFuelMounts() {
        if (publishedFuelMounts.isEmpty()) return;
        Map<BlockPos, Set<BlockPos>> index = FUEL_MOUNTS.get(world);
        for (BlockPos mount : publishedFuelMounts) {
            Set<BlockPos> controllers = index.get(mount);
            controllers.remove(pos);
            if (controllers.isEmpty()) index.remove(mount);
        }
        if (index.isEmpty()) FUEL_MOUNTS.remove(world);
        publishedFuelMounts = Set.of();
    }

    static TileController structuralFuelController(World world, BlockPos tankPos) {
        Map<BlockPos, Set<BlockPos>> index = FUEL_MOUNTS.get(world);
        if (index == null) return null;
        Set<BlockPos> candidates = index.get(tankPos);
        if (candidates == null) return null;
        for (BlockPos candidate : candidates) {
            if (world.isBlockLoaded(candidate)
                    && world.getTileEntity(candidate) instanceof TileController controller
                    && !controller.isInvalid()) return controller;
        }
        return null;
    }

    @Override
    public void invalidate() {
        if (stationCore != null) detachStructure(stationCore);
        super.invalidate();
    }

    @Override
    public void onChunkUnload() {
        if (stationCore != null) detachStructure(stationCore);
        super.onChunkUnload();
    }

    private final NavigableMap<Long, TileFuelTank> reportedFuelTanks = new TreeMap<>();

    void acceptFuelTankReport(TileFuelTank tank) {
        reportedFuelTanks.put(tank.getPos().toLong(), tank);
    }

    private void pruneFuelTankReports() {
        if (reportedFuelTanks.isEmpty()) return;
        long tick = world.getTotalWorldTime();
        reportedFuelTanks.values().removeIf(tank -> !tank.hasCurrentReport(this, tick));
    }

    private Iterable<TileFuelTank> fuelTanks() {
        if (world == null || world.isRemote) return List.of();
        if (fuelController == null || fuelController.isInvalid()) return List.of();
        fuelController.pruneFuelTankReports();
        return fuelController.reportedFuelTanks.values();
    }

    public FuelTotals fuelTotals() {
        long amount=0, capacity=0;
        double mass=0;
        for (TileFuelTank tank : fuelTanks()) {
            amount+=tank.fuelAmount();
            capacity+=TileFuelTank.capacityMb();
            mass+=tank.fuelMass();
        }
        return new FuelTotals(amount,capacity,mass);
    }

    public long consumeTankFuel(long amount) {
        long consumed=0;
        for (TileFuelTank tank : fuelTanks()) {
            if (consumed>=amount) break;
            consumed+=tank.consumeFuel((int)Math.min(amount-consumed,TileFuelTank.capacityMb()));
        }
        return consumed;
    }

    public long fillTanks(long amount) {
        long filled=0;
        for (TileFuelTank tank : fuelTanks()) {
            if (filled>=amount) break;
            filled+=tank.addFuel((int)Math.min(amount-filled,TileFuelTank.capacityMb()));
        }
        return filled;
    }

    public record NavigationPower(double chemical, double electric, double fuelEquivalent,
                                  java.util.List<TileHallThruster> hallThrusters, double throttle) {
        public static final NavigationPower NONE = new NavigationPower(0, 0, 0, java.util.List.of(), 0);

        /** 实际导航脉冲产生后才让霍尔推进器耗电。 */
        public double fireElectric(double fraction) {
            if (!(fraction > 0)) return 0;
            double thrust = 0;
            for (TileHallThruster hall : hallThrusters) {
                thrust += hall.fire(throttle * fraction);
            }
            return thrust;
        }
    }

    public TileEntity loadedMotor(BlockPos mount) {
        return world != null && world.isBlockLoaded(mount) ? world.getTileEntity(mount) : null;
    }

    /** One pass over the structure for all six directions, independent of throttle. */
    public int[] availableThrusterCounts() {
        int[] counts = new int[ThrustDirection.GROUPS];
        EnumFacing front = getLastKnownFacing();
        if (!front.getAxis().isHorizontal()) return counts;
        for (BlockPos mount : navigationMounts()) {
            var motor = loadedMotor(mount);
            if (motor instanceof TileThruster chemical && !chemical.isSuppressed() && chemical.hasFrontClearance()) {
                counts[ThrustDirection.relativeTo(front, chemical.getThrustDirection()).group(chemical.getTier())]++;
            } else if (motor instanceof TileHallThruster hall && !hall.isSuppressed() && hall.hasFrontClearance()) {
                counts[ThrustDirection.relativeTo(front, hall.getThrustDirection()).group(ThrustDirection.HALL)]++;
            }
        }
        return counts;
    }

    private static final class ThrustBank {
        final int[] used = new int[ThrustDirection.TIERS];
        final List<TileHallThruster> halls = new java.util.ArrayList<>();
        double chemical, electric, fuelEquivalent;

        double availableThrust(double fuel, double multiplier) {
            double needed = MassMath.fuelConsumptionPerTick(fuelEquivalent * multiplier);
            return electric + chemical * (needed > 0 ? Math.min(1, fuel / needed) : 1);
        }
    }

    public NavigationPower navigationPower(double throttle, double mass) {
        IShip ship = getShip();
        if (ship == null) return NavigationPower.NONE;
        double fuel = ship instanceof com.interstellartravel.core.ship.ShipImpl impl
                ? impl.availableFuel() : ship.getFuel();
        return navigationPower(throttle, mass, fuel, ship.getRocketStats().thrustMultiplier());
    }

    public NavigationPower navigationPower(double throttle, double mass, double fuel, double multiplier) {
        EnumFacing front = getLastKnownFacing();
        if (!isOperational() || !(throttle > 0) || !front.getAxis().isHorizontal()) return NavigationPower.NONE;
        throttle = Math.min(1.0D, throttle);
        var banks = new java.util.EnumMap<ThrustDirection, ThrustBank>(ThrustDirection.class);
        int limit = ThrusterMath.thrusterCountLimit(mass);
        for (BlockPos mount : navigationMounts()) {
            TileEntity tile = loadedMotor(mount);
            if (tile instanceof TileThruster motor && !motor.isSuppressed()) {
                var direction = ThrustDirection.relativeTo(front, motor.getThrustDirection());
                if (!direction.isLongitudinal()) continue;
                var bank = banks.computeIfAbsent(direction, ignored -> new ThrustBank());
                int tier = motor.getTier();
                if (bank.used[tier] >= limit) continue;
                double power = motor.getThrustAt(throttle);
                if (power > 0) {
                    bank.used[tier]++;
                    bank.chemical += power;
                    bank.fuelEquivalent += motor.mode().fuelEquivalent(power);
                }
            } else if (tile instanceof TileHallThruster hall && !hall.isSuppressed()) {
                var direction = ThrustDirection.relativeTo(front, hall.getThrustDirection());
                if (!direction.isLongitudinal()) continue;
                var bank = banks.computeIfAbsent(direction, ignored -> new ThrustBank());
                if (bank.used[ThrustDirection.HALL] >= limit) continue;
                double power = hall.getAvailableThrust() * throttle;
                if (power > 0) {
                    bank.used[ThrustDirection.HALL]++;
                    bank.electric += power;
                    bank.halls.add(hall);
                }
            }
        }

        // Guidance can turn the ship. Use the stronger available fore/aft bank, never both at once.
        ThrustBank best = null;
        double maximum = 0;
        for (var bank : banks.values()) {
            double available = bank.availableThrust(fuel, multiplier);
            if (available > maximum) {
                best = bank;
                maximum = available;
            }
        }
        return best == null ? NavigationPower.NONE : new NavigationPower(best.chemical,
                best.electric, best.fuelEquivalent, List.copyOf(best.halls), throttle);
    }

    public boolean hasChartFor(String target) {
        for (int i = 0; i < starChartInventory.getSlots(); i++) {
            net.minecraft.item.ItemStack chart = starChartInventory.getStackInSlot(i);
            if (chart.getItem() instanceof com.interstellartravel.item.ItemStarChart
                    && com.interstellartravel.item.ItemStarChart.isRouteTo(chart, target)) return true;
        }
        return false;
    }

    public String getDestinationId() {
        return destinationId;
    }

    public void setDestinationId(String destinationId) {
        this.destinationId = destinationId == null ? "" : destinationId;
        markDirty();
    }

    public int getNavigationStatus() {
        return navigationStatus;
    }

    public ShipStatus getNavigationShipStatus() {
        final ShipStatus[] values = ShipStatus.values();
        return navigationStatus >= 0 && navigationStatus < values.length
                ? values[navigationStatus] : ShipStatus.FORMING;
    }

    public void setNavigationStatus(int navigationStatus) {
        final ShipStatus[] values = ShipStatus.values();
        this.navigationStatus = Math.max(0, Math.min(navigationStatus, values.length - 1));
        markDirty();
    }

    public void setNavigationShipStatus(ShipStatus status) {
        setNavigationStatus(status == null ? ShipStatus.FORMING.ordinal() : status.ordinal());
    }

    public int getNavigationTicks() {
        return navigationTicks;
    }

    public void setNavigationTicks(int navigationTicks) {
        this.navigationTicks = Math.max(0, navigationTicks);
        markDirty();
    }

    /** 当前速率（Au/s），用于 GUI 11.1 的「速度: 12.3 Au/s」。 */
    public double getSpeedAuPerSecond() {
        return speedAuPerSecond;
    }

    public void setSpeedAuPerSecond(double speed) {
        this.speedAuPerSecond = speed;
    }

    /** 文档 7.2 / 5.3：本次航行是否已超过时间上限。 */
    public boolean isNavigationTimedOut(boolean insideStarSystem) {
        return navigationTicks / 20 > com.interstellartravel.math.RocketMath
                .navigationTimeLimit(insideStarSystem);
    }

    /* =====================================================================
     *  文档 11.1 控制器 GUI 读取的状态
     * ===================================================================== */

    /** 显示槽（非航线图模式）。 */
    public TileItemHandler getDisplayInventory() {
        return displayInventory;
    }

    public double getForwardThrottle() {
        return forwardThrottle;
    }

    public void setForwardThrottle(double forwardThrottle) {
        this.forwardThrottle = clampThrottle(forwardThrottle);
    }

    public double getVerticalThrottle() {
        return verticalThrottle;
    }

    public void setVerticalThrottle(double verticalThrottle) {
        this.verticalThrottle = clampThrottle(verticalThrottle);
    }

    public double getAngularThrottle() {
        return angularThrottle;
    }

    public void setAngularThrottle(double angularThrottle) {
        this.angularThrottle = clampThrottle(angularThrottle);
    }

    /** 车速别名（GUI 会依次尝试 getSpeed / getSpeedAuPerSecond）。 */
    public double getSpeed() {
        return speedAuPerSecond;
    }

    /* ------------------------------------------------------------------
     *  文档十四：按键 -> 油门快照（服务端唯一入口）
     * ------------------------------------------------------------------ */

    /** The last complete scan drives the controller, independently of oxygen coverage. */
    public boolean isOperational() {
        IShip current = getShip();
        return current != null && !current.isDestroyed() && current.getStatus() != ShipStatus.FORMING
                && stationCore != null && !stationCore.isInvalid() && !stationCore.waitingForChunks();
    }

    public void applyControlInput(double forward, double vertical, double strafe,
                                  double angular, double adjust, boolean docking) {
        final IShip ship = getShip();
        if (ship == null || !isOperational() || ship.getStatus() == ShipStatus.TRAVELING) return;
        setForwardThrottle(forward);
        setVerticalThrottle(vertical);
        setAngularThrottle(angular);
        this.strafeThrottle = clampThrottle(strafe);
        this.adjustThrottle = clampThrottle(adjust);
        this.dockingRequested = docking;
        if (ship instanceof com.interstellartravel.core.ship.ShipImpl impl) {
            impl.bindNavigationController(this);
            if (docking && com.interstellartravel.core.ship.ShipRegistry.INSTANCE.requestDock(ship)) {
                forwardThrottle = verticalThrottle = strafeThrottle = angularThrottle = adjustThrottle = 0;
            }
            impl.setControlState(forwardThrottle, verticalThrottle, angularThrottle, strafeThrottle, adjustThrottle);
        }
        markDirty();
    }

    public double getStrafeThrottle() {
        return strafeThrottle;
    }

    public double getAdjustThrottle() {
        return adjustThrottle;
    }

    public boolean isDockingRequested() {
        return dockingRequested;
    }

    public void setShipX(double x) {
        this.shipX = x;
    }

    public void setShipY(double y) {
        this.shipY = y;
    }

    public void setShipZ(double z) {
        this.shipZ = z;
    }

    public double getShipX() {
        return shipX;
    }

    public double getShipY() {
        return shipY;
    }

    public double getShipZ() {
        return shipZ;
    }

    public void setShipPosition(double x, double y, double z) {
        this.shipX = x;
        this.shipY = y;
        this.shipZ = z;
    }

    /** 飞船总质量（kg，文档 4.7：Σ(方块质量) + 燃料质量）。 */
    public double getTotalMass() {
        if (structure != null) return structure.mass + fuelTotals().mass();
        return totalMass;
    }

    public void setTotalMass(double totalMass) {
        this.totalMass = Math.max(0.0D, totalMass);
    }

    /** 文档 1.4 的可见性数值：0 = 私有，1 = 公开。 */
    public int getVisibility() {
        return shipPublic ? 1 : 0;
    }

    /**
     * 某等级推进器的数量（文档 11.1 的 {@code T1: 3/5} 计数行）。
     *
     * @param tierId {@code T1}~{@code T5} 或 {@code HALL}
     */
    public int getThrusterCount(String tierId) {
        final int index = thrusterIndex(tierId);
        return index < 0 ? 0 : thrusterCounts[index];
    }

    /** GUI 通过反射调用的 {@code getThrusterCount_T1} 形式。 */
    public int getThrusterCount_T1() { return thrusterCounts[0]; }
    public int getThrusterCount_T2() { return thrusterCounts[1]; }
    public int getThrusterCount_T3() { return thrusterCounts[2]; }
    public int getThrusterCount_T4() { return thrusterCounts[3]; }
    public int getThrusterCount_T5() { return thrusterCounts[4]; }
    public int getThrusterCount_HALL() { return thrusterCounts[5]; }

    /** 某等级推进器的数量上限：{@code max(1, M / 1000)}（文档 4.3）。 */
    public int getThrusterLimit(String tierId) {
        return com.interstellartravel.math.ThrusterMath.thrusterCountLimit(getTotalMass());
    }

    /** 设置某等级推进器数量（由飞船组成判定写入）。 */
    public void setThrusterCount(String tierId, int count) {
        final int index = thrusterIndex(tierId);
        if (index >= 0) {
            thrusterCounts[index] = Math.max(0, count);
        }
    }

    private static int thrusterIndex(String tierId) {
        if (tierId == null) {
            return -1;
        }
        if ("HALL".equalsIgnoreCase(tierId)) {
            return 5;
        }
        if (tierId.length() == 2 && (tierId.charAt(0) == 'T' || tierId.charAt(0) == 't')) {
            final int n = tierId.charAt(1) - '1';
            return n >= 0 && n <= 4 ? n : -1;
        }
        return -1;
    }

    private static double clampThrottle(double v) {
        return !Double.isFinite(v) ? 0 : v < -1.0D ? -1.0D : (v > 1.0D ? 1.0D : v);
    }

    /**
     * 读一次飞船注册表，刷新 GUI 显示用的位置 / 速度快照。
     *
     * <p>只有玩家打开 GUI 时才会调用，避免每 tick 访问注册表。</p>
     */
    public void refreshShipSnapshot() {
        final IShip ship = getShip();
        if (ship == null) {
            return;
        }
        setShipPosition(ship.getX(), ship.getY(), ship.getZ());
        speedAuPerSecond = ship.getSpeed();
        totalMass = ship.getMass();
    }

    public EnumFacing getLastKnownFacing() {
        return lastKnownFacing;
    }

    public void setLastKnownFacing(EnumFacing facing) {
        this.lastKnownFacing = facing == null ? EnumFacing.NORTH : facing;
        markDirty();
    }

    /* =====================================================================
     *  能力
     * ===================================================================== */

    @Override
    public boolean hasCapability(Capability<?> capability, EnumFacing facing) {
        if (capability == ModCapabilities.ROCKET_STATS
                || capability == ModCapabilities.SHIP_CORE
                || capability == ModCapabilities.STAR_CHART_HOLDER
                || capability == net.minecraftforge.items.CapabilityItemHandler.ITEM_HANDLER_CAPABILITY) {
            return true;
        }
        return super.hasCapability(capability, facing);
    }

    @Override
    public <T> T getCapability(Capability<T> capability, EnumFacing facing) {
        if (capability == ModCapabilities.ROCKET_STATS) {
            return ModCapabilities.ROCKET_STATS.cast(this);
        }
        if (capability == ModCapabilities.SHIP_CORE) {
            return ModCapabilities.SHIP_CORE.cast(this);
        }
        if (capability == ModCapabilities.STAR_CHART_HOLDER) {
            return ModCapabilities.STAR_CHART_HOLDER.cast(this);
        }
        if (capability == net.minecraftforge.items.CapabilityItemHandler.ITEM_HANDLER_CAPABILITY) {
            // 文档 11.1 控制器 GUI 的展示槽
            return net.minecraftforge.items.CapabilityItemHandler.ITEM_HANDLER_CAPABILITY
                    .cast(displayInventory);
        }
        return super.getCapability(capability, facing);
    }

    /* =====================================================================
     *  NBT
     * ===================================================================== */

    @Override
    public NBTTagCompound writeToNBT(NBTTagCompound compound) {
        super.writeToNBT(compound);
        // 文档 9.1：燃料
        // 文档 9.1：飞船 UUID / 名称 / 可见性
        compound.setString("ShipUuid", shipUuid == null ? "" : shipUuid.toString());
        compound.setString("ShipName", shipName);
        compound.setBoolean("ShipPublic", shipPublic);
        if (ownerId != null) {
            compound.setString("OwnerId", ownerId.toString());
        }
        // 文档 9.1：目的地 + 航行状态
        compound.setString("Destination", destinationId);
        compound.setInteger("NavStatus", navigationStatus);
        compound.setInteger("NavTicks", navigationTicks);
        // 保留已解锁的航线图槽位和其中的物品。
        compound.setTag("StarChart", starChartInventory.serializeNBT());
        // 文档 11.1：展示槽 + 油门 + 位置 / 质量 / 推进器计数
        displayInventory.writeToNBT(compound);
        compound.setDouble("StrafeThrottle", strafeThrottle);
        compound.setDouble("AdjustThrottle", adjustThrottle);
        compound.setDouble("ForwardThrottle", forwardThrottle);
        compound.setDouble("VerticalThrottle", verticalThrottle);
        compound.setDouble("AngularThrottle", angularThrottle);
        compound.setDouble("ShipX", shipX);
        compound.setDouble("ShipY", shipY);
        compound.setDouble("ShipZ", shipZ);
        compound.setDouble("TotalMass", totalMass);
        compound.setIntArray("ThrusterCounts", thrusterCounts.clone());
        // 强化属性（文档 9.13 会用到）
        rocketStats.writeToNBT(compound);
        compound.setInteger("Facing", lastKnownFacing.getIndex());
        return compound;
    }

    @Override
    public void readFromNBT(NBTTagCompound compound) {
        super.readFromNBT(compound);
        reportedFuelTanks.clear();

        shipUuid = parseUuid(compound.getString("ShipUuid"));
        shipName = compound.getString("ShipName");
        shipPublic = !compound.hasKey("ShipPublic") || compound.getBoolean("ShipPublic");
        ownerId = parseUuid(compound.getString("OwnerId"));
        destinationId = compound.getString("Destination");
        navigationStatus = compound.getInteger("NavStatus");
        navigationTicks = compound.getInteger("NavTicks");
        if (compound.hasKey("StarChart")) {
            starChartInventory.deserializeNBT(compound.getCompoundTag("StarChart"));
            for (int slot=0; slot<starChartInventory.getSlots(); slot++) {
                net.minecraft.item.ItemStack chart = starChartInventory.getStackInSlot(slot);
                if (chart.getItem() instanceof com.interstellartravel.item.ItemStarChart)
                    com.interstellartravel.item.ItemStarChart.migrateLegacy(chart);
            }
        }
        displayInventory.readFromNBT(compound);
        strafeThrottle = compound.getDouble("StrafeThrottle");
        adjustThrottle = compound.getDouble("AdjustThrottle");
        forwardThrottle = compound.getDouble("ForwardThrottle");
        verticalThrottle = compound.getDouble("VerticalThrottle");
        angularThrottle = compound.getDouble("AngularThrottle");
        shipX = compound.getDouble("ShipX");
        shipY = compound.getDouble("ShipY");
        shipZ = compound.getDouble("ShipZ");
        totalMass = compound.getDouble("TotalMass");
        final int[] counts = compound.getIntArray("ThrusterCounts");
        for (int i = 0; i < thrusterCounts.length && i < counts.length; i++) {
            thrusterCounts[i] = counts[i];
        }
        rocketStats.readFromNBT(compound);
        lastKnownFacing = EnumFacing.byIndex(compound.getInteger("Facing") & 7);
    }

    private static UUID parseUuid(String raw) {
        if (raw == null || raw.isEmpty()) {
            return null;
        }
        try {
            return UUID.fromString(raw);
        } catch (IllegalArgumentException ignored) {
            return null;
        }
    }

    /* =====================================================================
     *  便利
     * ===================================================================== */

    /** 已放置的航线图数量（文档 11.3）。 */
    public int getPlacedStarChartCount() {
        return IStarChartHolder.super.getPlacedStarChartCount();
    }

    @Override
    public void dropContents() {
        if (world == null || world.isRemote) {
            return;
        }
        for (int i = 0; i < starChartInventory.getSlots(); i++) {
            final net.minecraft.item.ItemStack stack = starChartInventory.getStackInSlot(i);
            if (!stack.isEmpty()) {
                net.minecraft.inventory.InventoryHelper.spawnItemStack(
                        world, pos.getX(), pos.getY(), pos.getZ(), stack);
                starChartInventory.setStackInSlot(i, net.minecraft.item.ItemStack.EMPTY);
            }
        }
        final net.minecraft.item.ItemStack display = displayInventory.getStackInSlot(0);
        if (!display.isEmpty()) {
            net.minecraft.inventory.InventoryHelper.spawnItemStack(
                    world, pos.getX(), pos.getY(), pos.getZ(), display);
            displayInventory.setStackInSlot(0, net.minecraft.item.ItemStack.EMPTY);
        }
    }
}
