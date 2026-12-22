package com.interstellartravel.tile;

import com.interstellartravel.core.ship.ShipImpl;
import com.interstellartravel.core.ship.ShipRegistry;
import com.interstellartravel.math.Constants;
import com.interstellartravel.world.ModDimensions;
import java.util.Collections;
import java.util.Set;
import java.util.UUID;

import com.interstellartravel.api.capability.IRocketStatsHolder;
import com.interstellartravel.api.rocket.RocketStats;
import com.interstellartravel.api.ship.IShip;
import com.interstellartravel.api.ship.ShipStatus;
import com.interstellartravel.core.registry.ModCapabilities;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.ITickable;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.TextComponentString;
import net.minecraftforge.common.capabilities.Capability;

/**
 * 空间站核心 TileEntity（设定文档「五、空间站核心」/ 9.11 与判定逻辑「十」）。
 *
 * <h2>存储内容</h2>
 * <ul>
 *   <li>飞船 UUID（创建后不可修改，文档 4.11）；</li>
 *   <li>飞船名称（可修改，仅控制器 + 空间站核心同步）；</li>
 *   <li>位置 (x, y, z)（Au，文档 12.1）；</li>
 *   <li>速度 (vx, vy, vz)（相对中心天体，Au/s）；</li>
 *   <li>由星系供氧的舱内空气与核心连通结构。</li>
 * </ul>
 *
 */
public class TileSpaceStationCore extends TileEntity implements IRocketStatsHolder, ITickable {

    /* =====================================================================
     *  飞船信息
     * ===================================================================== */

    private UUID shipUuid;
    private UUID ownerId;
    private String shipName = "";

    /** 位置（Au）。 */
    private double posX;
    private double posY;
    private double posZ;

    /** 速度（Au/s，相对中心天体）。 */
    private double velX;
    private double velY;
    private double velZ;

    /** 所在 / 停泊天体 id。 */
    private String celestialBodyId = "";

    /** 所在维度 id。 */
    private String dimensionId = "";

    /** 创建序号 n（文档 6.12：空间站坐标 (100000n, 128, 0)）。 */
    private int stationIndex;

    /** 飞船状态（判定逻辑 10.2：核心 + 控制器气密检测完成 = 成型）。 */
    private int shipStatus = ShipStatus.FORMING.ordinal();

    private final StructureUpdates updates = new StructureUpdates(this);
    private ShipStructureScan structure;
    private ShipStructureScan pending;
    private boolean listening;
    private boolean dirty = true;
    private boolean topologyChanged;
    private Set<Long> occupiedChunks = Set.of();
    private ShipStructureScan incomplete;
    private long credit;
    private long nextScanTick;

    /** 强化属性（与控制器同步）。 */
    private final RocketStats rocketStats = new RocketStats();

    /** 便于空间站的燃料统计（文档 4.6：燃料箱存储上限）。 */
    private final TileFuelStorage fuel = new TileFuelStorage(
            com.interstellartravel.math.Constants.fuelDefaultMax,
            "galacticraft:fuel",
            com.interstellartravel.math.Constants.fuelDefaultDensity);

    // Preserve the existing automation capability without exposing an inventory screen.
    private final TileItemHandler identifyInventory = new TileItemHandler(this, 1, "Identify");

    public TileSpaceStationCore() {}

    /* =====================================================================
     *  IRocketStatsHolder
     * ===================================================================== */

    @Override
    public RocketStats getRocketStats() {
        return rocketStats;
    }

    public TileFuelStorage getFuelStorage() {
        return fuel;
    }

    /* =====================================================================
     *  访问器
     * ===================================================================== */

    public UUID getShipUuid() {
        return shipUuid;
    }

    /** 文档 4.11：飞船 UUID 创建后存储于空间站核心，不可修改。 */
    public void setShipUuid(UUID shipUuid) {
        if (this.shipUuid == null) {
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

    public UUID getOwnerId() {
        return ownerId;
    }

    public void setOwnerId(UUID ownerId) {
        this.ownerId = ownerId;
        markDirty();
    }

    public double getPosX() {
        return posX;
    }

    public double getPosY() {
        return posY;
    }

    public double getPosZ() {
        return posZ;
    }

    public void setShipPosition(double x, double y, double z) {
        this.posX = x;
        this.posY = y;
        this.posZ = z;
        markDirty();
    }

    public double getVelX() {
        return velX;
    }

    public double getVelY() {
        return velY;
    }

    public double getVelZ() {
        return velZ;
    }

    public void setShipVelocity(double vx, double vy, double vz) {
        this.velX = vx;
        this.velY = vy;
        this.velZ = vz;
        markDirty();
    }

    /** 相对中心天体的速率（Au/s）。 */
    public double getSpeed() {
        return Math.sqrt(velX * velX + velY * velY + velZ * velZ);
    }

    public String getCelestialBodyId() {
        return celestialBodyId;
    }

    public void setCelestialBodyId(String celestialBodyId) {
        this.celestialBodyId = celestialBodyId == null ? "" : celestialBodyId;
        markDirty();
    }

    public String getDimensionId() {
        return dimensionId;
    }

    public void setDimensionId(String dimensionId) {
        this.dimensionId = dimensionId == null ? "" : dimensionId;
        markDirty();
    }

    public int getStationIndex() {
        return stationIndex;
    }

    public void setStationIndex(int stationIndex) {
        this.stationIndex = Math.max(0, stationIndex);
        markDirty();
    }

    public int getShipStatus() {
        return shipStatus;
    }

    public ShipStatus getShipStatusEnum() {
        final ShipStatus[] values = ShipStatus.values();
        return shipStatus >= 0 && shipStatus < values.length
                ? values[shipStatus] : ShipStatus.FORMING;
    }

    public void setShipStatus(ShipStatus status) {
        this.shipStatus = (status == null ? ShipStatus.FORMING : status).ordinal();
        markDirty();
    }

    public int getSealedBlockCount() {
        return structure == null ? 0 : structure.air.size();
    }

    public Set<BlockPos> getStructureBlocks() {
        return structure == null ? Set.of() : Collections.unmodifiableSet(structure.blocks);
    }

    boolean waitingForChunks() {
        return incomplete != null;
    }

    public boolean isScanning() {
        return dirty || pending != null;
    }

    void blockChanged(BlockPos changed, boolean replaced) {
        if (pending != null && replaced && pending.touches(changed)) topologyChanged = true;
        if (dirty) return;
        if ((structure != null && structure.touches(changed))
                || (pending != null && pending.touches(changed))
                || (incomplete != null && incomplete.touches(changed))) {
            dirty = true;
            nextScanTick = world.getTotalWorldTime() + 5;
        }
    }

    void forceRefresh() {
        // Coalesce simultaneous requests. The previous snapshot stays usable until commit.
        if (pending == null) dirty = true;
        nextScanTick = 0;
    }

    @Override
    public void update() {
        if (world == null || world.isRemote || !ModDimensions.isStationWorld(world)) return;
        if (ShipRegistry.INSTANCE.crashLocked(shipUuid)) return;
        if (!listening) {
            world.addEventListener(updates);
            listening = true;
        }
        long now = world.getTotalWorldTime();
        if (pending == null) {
            ShipStructureScan watched = incomplete != null ? incomplete : structure;
            if (!dirty && now % 20 == 0 && watched != null && watched.chunksChanged(world)) dirty = true;
            if (!dirty || now < nextScanTick) return;
            topologyChanged = false;
            pending = new ShipStructureScan(pos, world.provider.getDimension());
            dirty = false;
        }
        credit += Math.max(1, Constants.shipDetectionMaxBlocksPerSecond);
        int budget = (int) (credit / 20);
        credit %= 20;
        if (!pending.step(world, budget)) return;
        ShipStructureScan result = pending;
        pending = null;
        if (topologyChanged || result.chunksChanged(world)) {
            dirty = true;
            return;
        }
        result.finish();
        // Never replace a known ship with the fragment left by a chunk unload.
        if (result.missingKnownParts(occupiedChunks)) {
            incomplete = result;
            return;
        }
        incomplete = null;
        occupiedChunks = result.occupiedChunks;
        publish(result);
    }

    private void publish(ShipStructureScan result) {
        ShipRegistry registry = ShipRegistry.INSTANCE;
        // An older save can lack a hull if the ship crashed before the first scan.
        if (registry.claimCrashedHull(shipUuid, result.hull)) return;
        if (structure != null) {
            for (BlockPos old : structure.controllers) {
                if (!result.controllers.contains(old)) detach(old);
            }
        }
        structure = result;
        var controllers = result.controllers.stream().filter(world::isBlockLoaded)
                .map(world::getTileEntity).filter(TileController.class::isInstance)
                .map(TileController.class::cast).filter(tile -> !tile.isInvalid()).toList();
        boolean formed = !controllers.isEmpty();
        IShip ship = registry.get(shipUuid);
        if (formed && ship == null) {
            TileController first = controllers.get(0);
            if (ownerId == null) ownerId = first.getOwnerId();
            if (shipName.isEmpty()) shipName = first.getShipName();
            if (celestialBodyId.isEmpty()) {
                var body = com.interstellartravel.compat.galacticraft.StationFlight.orbitBody(world);
                celestialBodyId = body == null ? com.interstellartravel.core.celestial.CelestialRegistry.EARTH_ID : body.getId();
            }
            dimensionId = Integer.toString(world.provider.getDimension());
            var created = new ShipImpl(shipUuid);
            created.setOwnerId(ownerId);
            created.setName(shipName);
            created.setPublic(first.isShipPublic());
            created.setDimensionId(dimensionId);
            created.setCelestialBodyId(celestialBodyId);
            created.setStatus(ShipStatus.FORMING);
            shipUuid = created.getUuid();
            registry.register(created);
            ship = created;
        }
        if (!formed && ship != null && !ship.isDestroyed()) {
            registry.cancelAutopilot(ship);
            ship.setStatus(ShipStatus.FORMING);
            shipStatus = ShipStatus.FORMING.ordinal();
        }
        if (ship instanceof ShipImpl impl) {
            impl.setBlockMass(result.mass);
            registry.recordHull(impl, result.hull);
        }
        if (formed) {
            if (ship.isDestroyed()) registry.restoreShip(shipUuid);
            else if (ship.getStatus() == ShipStatus.FORMING) registry.onShipFormed(ship);
            refreshFromShipRegistry(null);
        }
        for (TileController controller : controllers) {
            controller.installStructure(this, result, controllers.get(0), formed ? ship : null);
        }
        if (formed && ship instanceof ShipImpl impl) impl.attachFuelController(controllers.get(0));
        markDirty();
    }

    private void detach(BlockPos at) {
        if (world.isBlockLoaded(at) && world.getTileEntity(at) instanceof TileController controller)
            controller.detachStructure(this);
    }

    private void unloadStructure() {
        if (listening) {
            world.removeEventListener(updates);
            listening = false;
        }
        if (structure != null) {
            for (BlockPos at : structure.controllers) detach(at);
        }
        structure = null;
        incomplete = null;
        pending = null;
        dirty = true;
    }

    @Override public void invalidate() {
        unloadStructure();
        super.invalidate();
    }

    @Override public void onChunkUnload() {
        unloadStructure();
        super.onChunkUnload();
    }

    public void refreshFromShipRegistry(EntityPlayer player) {
        if (world == null || world.isRemote) {
            return;
        }
        IShip ship = ShipRegistry.INSTANCE.get(shipUuid);
        if (ship != null) {
            setShipName(ship.getName());
            setOwnerId(ship.getOwnerId());
            setShipPosition(ship.getX(), ship.getY(), ship.getZ());
            setShipVelocity(ship.getVelocityX(), ship.getVelocityY(), ship.getVelocityZ());
            setCelestialBodyId(ship.getCelestialBodyId());
            setDimensionId(ship.getDimensionId());
            setShipStatus(ship.getStatus());
        }
        if (player != null) {
            boolean flying = ship != null && (ship.getStatus() == ShipStatus.TRAVELING
                    || ship.getStatus() == ShipStatus.COASTING);
            var body = com.interstellartravel.core.celestial.CelestialRegistry.INSTANCE.get(celestialBodyId);
            if (body == null) body = com.interstellartravel.compat.galacticraft.StationFlight.orbitBody(world);
            String dock = flying ? "未停泊" : body != null ? body.getDisplayName()
                    : celestialBodyId.isBlank() ? "未知" : celestialBodyId;
            player.sendStatusMessage(new TextComponentString("飞船 " + (shipName.isBlank() ? "未命名" : shipName)
                    + "  ·  停泊天体 " + dock), false);
        }
        markDirty();
    }

    /* =====================================================================
     *  能力
     * ===================================================================== */

    @Override
    public boolean hasCapability(Capability<?> capability, EnumFacing facing) {
        if (capability == ModCapabilities.ROCKET_STATS
                || capability == ModCapabilities.FUEL_STORAGE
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
        if (capability == ModCapabilities.FUEL_STORAGE) {
            return ModCapabilities.FUEL_STORAGE.cast(fuel);
        }
        if (capability == net.minecraftforge.items.CapabilityItemHandler.ITEM_HANDLER_CAPABILITY) {
            return net.minecraftforge.items.CapabilityItemHandler.ITEM_HANDLER_CAPABILITY
                    .cast(identifyInventory);
        }
        return super.getCapability(capability, facing);
    }

    /** 识别槽（供 GUI / 其它逻辑直接访问）。 */
    public TileItemHandler getIdentifyInventory() {
        return identifyInventory;
    }

    /** 识别槽里是否放了东西。 */
    public boolean hasShip() {
        return shipUuid != null;
    }

    /** 是否已经成型（判定逻辑 10.2：核心 + 控制器气密检测完成）。 */
    public boolean isFormed() {
        return shipUuid != null
                && getShipStatusEnum() != ShipStatus.FORMING
                && getShipStatusEnum() != ShipStatus.DESTROYED;
    }

    /* =====================================================================
     *  NBT
     * ===================================================================== */

    @Override
    public NBTTagCompound writeToNBT(NBTTagCompound compound) {
        super.writeToNBT(compound);
        compound.setString("ShipUuid", shipUuid == null ? "" : shipUuid.toString());
        compound.setString("OwnerId", ownerId == null ? "" : ownerId.toString());
        compound.setString("ShipName", shipName);
        compound.setDouble("PosX", posX);
        compound.setDouble("PosY", posY);
        compound.setDouble("PosZ", posZ);
        compound.setDouble("VelX", velX);
        compound.setDouble("VelY", velY);
        compound.setDouble("VelZ", velZ);
        compound.setString("BodyId", celestialBodyId == null ? "" : celestialBodyId);
        compound.setString("DimId", dimensionId == null ? "" : dimensionId);
        compound.setInteger("StationIndex", stationIndex);
        compound.setInteger("ShipStatus", shipStatus);
        int[] chunks = new int[occupiedChunks.size() * 2];
        int index = 0;
        for (long key : occupiedChunks) {
            chunks[index++] = (int) (key >>> 32);
            chunks[index++] = (int) key;
        }
        compound.setIntArray("StructureChunks", chunks);
        rocketStats.writeToNBT(compound);
        fuel.writeToNBT(compound);
        identifyInventory.writeToNBT(compound);
        return compound;
    }

    @Override
    public void readFromNBT(NBTTagCompound compound) {
        super.readFromNBT(compound);
        shipUuid = parseUuid(compound.getString("ShipUuid"));
        ownerId = parseUuid(compound.getString("OwnerId"));
        shipName = compound.getString("ShipName");
        posX = compound.getDouble("PosX");
        posY = compound.getDouble("PosY");
        posZ = compound.getDouble("PosZ");
        velX = compound.getDouble("VelX");
        velY = compound.getDouble("VelY");
        velZ = compound.getDouble("VelZ");
        celestialBodyId = compound.getString("BodyId");
        dimensionId = compound.getString("DimId");
        stationIndex = compound.getInteger("StationIndex");
        shipStatus = compound.getInteger("ShipStatus");
        int[] chunks = compound.getIntArray("StructureChunks");
        occupiedChunks = new java.util.HashSet<>();
        for (int i = 0; i + 1 < chunks.length; i += 2)
            occupiedChunks.add(((long) chunks[i] << 32) | (chunks[i + 1] & 0xffffffffL));
        rocketStats.readFromNBT(compound);
        fuel.readFromNBT(compound);
        identifyInventory.readFromNBT(compound);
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
}
