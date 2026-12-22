package com.interstellartravel.core.ship;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import com.interstellartravel.InterstellarTravel;
import com.interstellartravel.tile.TileController;
import com.interstellartravel.api.celestial.ICelestialBody;
import com.interstellartravel.api.celestial.IStarSystem;
import com.interstellartravel.api.event.ShipEvent;
import com.interstellartravel.api.ship.IShip;
import com.interstellartravel.api.ship.IShipRegistry;
import com.interstellartravel.api.ship.ShipStatus;
import com.interstellartravel.core.celestial.CelestialRegistry;
import com.interstellartravel.core.data.ShipWorldData;
import com.interstellartravel.core.ship.Guidance.V;
import com.interstellartravel.math.Constants;
import com.interstellartravel.math.GravityMath;
import com.interstellartravel.math.MassMath;
import com.interstellartravel.math.OrbitMath;
import com.interstellartravel.math.RocketMath;
import com.interstellartravel.math.ThrusterMath;
import com.interstellartravel.math.UnitConverter;

import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.text.TextComponentString;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.common.FMLCommonHandler;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.PlayerEvent;

/**
 * 飞船注册表（设定文档 4.6 ~ 4.12、五、6.11 ~ 6.13、7.x、判定逻辑 11.x）。
 *
 * <p>服务端权威：位置、速度、燃料、质量全部只在服务端推进，客户端通过
 * {@code PacketCelestialSync} 之类的同步包拿到只读副本。</p>
 *
 * <h2>物理更新（判定逻辑 11.1）</h2>
 * <pre>
 * 每 tick：
 *   1. 计算总推力
 *   2. 计算总引力（仅引力范围内、且只算飞船附近的天体 —— 文档 12.4 / 11.2）
 *   3. a = (F - F_gravity) / m
 *   4. 更新速度
 *   5. 更新位置
 *   6. 消耗燃料
 *   7. 增量更新质量
 *   8. 检查碰撞
 * </pre>
 */
public class ShipRegistry implements IShipRegistry {

    /** 全局单例。{@code InterstellarTravel} 与 {@code CommonEventHandler} 都引用它。 */
    public static final ShipRegistry INSTANCE = new ShipRegistry();

    /** 1 tick = 1/20 秒。 */
    private static final double TICK_SECONDS = 1.0D / 20.0D;

    private final Map<UUID, IShip> shipsById = new LinkedHashMap<UUID, IShip>();

    /** 当前世界时间缓存（tick），由 tickAll 维护，用于事件与日志。 */
    private long currentWorldTime;
    private final Guidance guidance = new Guidance();
    private final Map<IShip, Guidance.Burn> burns = new java.util.WeakHashMap<>();

    /** 已经通过 loadFromWorld 加载过。（防止空存档时反复重建） */
    private boolean loaded;
    private ShipWorldData worldData;
    // A retired UUID prevents a stale core from registering the same ship again.
    // Pending entries contain only physical work, never a virtual ship object.
    private final java.util.Set<UUID> retired = new java.util.HashSet<>();
    // A null hull is pending its first complete scan. A finished UUID has no map entry.
    private final Map<UUID, ShipHull> wrecks = new LinkedHashMap<>();

    private void dirtyShips() {
        if (worldData != null) worldData.markDirty();
    }

    public void recordHull(ShipImpl ship, ShipHull hull) {
        ship.hull = hull;
        dirtyShips();
    }

    public boolean crashLocked(UUID id) {
        return retired.contains(id) && (!wrecks.containsKey(id) || wrecks.get(id) != null);
    }

    public boolean claimCrashedHull(UUID id, ShipHull hull) {
        if (!retired.contains(id)) return false;
        if (wrecks.containsKey(id) && wrecks.get(id) == null) {
            wrecks.put(id, hull);
            dirtyShips();
        }
        return true;
    }

    private void crash(IShip ship, ICelestialBody body) {
        UUID id = ship.getUuid();
        if (!retired.add(id)) return;
        cancelAutopilot(ship);
        burns.remove(ship);
        ShipHull hull = ship instanceof ShipImpl impl ? impl.hull : null;
        wrecks.put(id, hull);
        dirtyShips();
        try {
            destroyShip(ship, "飞船「" + ship.getName() + "」撞上了 "
                    + body.getDisplayName() + "，已在虚拟地图上移除");
            // Only the impact can kill players. Chunk loads and save recovery only clear blocks.
            ShipImpact.killNearby(ship, hull, body.getDisplayName());
        } finally {
            unregister(id);
        }
    }

    void clearWrecks(java.util.function.IntFunction<net.minecraft.world.World> worlds) {
        if (wrecks.isEmpty()) return;
        var jobs = wrecks.entrySet().iterator();
        while (jobs.hasNext()) {
            var job = jobs.next();
            ShipHull hull = job.getValue();
            if (hull == null) continue;
            var world = worlds.apply(hull.dimension);
            if (!com.interstellartravel.world.ModDimensions.isStationWorld(world)) continue;
            if (hull.clearLoaded(world, job.getKey())) dirtyShips();
            if (hull.finished()) jobs.remove();
        }
    }

    protected ShipRegistry() {}

    /* =====================================================================
     *  IShipRegistry
     * ===================================================================== */

    @Override
    public void register(IShip ship) {
        if (ship == null || ship.getUuid() == null) {
            throw new IllegalArgumentException("飞船与 UUID 都不能为 null");
        }
        if (retired.contains(ship.getUuid())) return;
        shipsById.put(ship.getUuid(), ship);
        dirtyShips();
        MinecraftForge.EVENT_BUS.post(new ShipEvent.Register(ship));
    }

    @Override
    public IShip unregister(UUID shipId) {
        final IShip removed = shipId == null ? null : shipsById.remove(shipId);
        if (removed != null) {
            dirtyShips();
            MinecraftForge.EVENT_BUS.post(new ShipEvent.Unregister(removed));
        }
        return removed;
    }

    @Override
    public IShip get(UUID shipId) {
        return shipId == null ? null : shipsById.get(shipId);
    }

    @Override
    public IShip getByName(String name) {
        if (name == null) {
            return null;
        }
        for (IShip ship : shipsById.values()) {
            if (name.equals(ship.getName())) {
                return ship;
            }
        }
        return null;
    }

    @Override
    public Collection<IShip> getAll() {
        return Collections.unmodifiableCollection(shipsById.values());
    }

    @Override
    public List<IShip> getByOwner(UUID ownerId) {
        final List<IShip> out = new ArrayList<IShip>();
        if (ownerId == null) {
            return out;
        }
        for (IShip ship : shipsById.values()) {
            if (ship.isOwnedBy(ownerId)) {
                out.add(ship);
            }
        }
        return out;
    }

    @Override
    public List<IShip> getVisibleTo(UUID playerId) {
        final List<IShip> out = new ArrayList<IShip>();
        for (IShip ship : shipsById.values()) {
            if (!ship.isDestroyed() && ship.isVisibleTo(playerId)) {
                out.add(ship);
            }
        }
        return out;
    }

    @Override
    public List<IShip> getAtCelestialBody(String celestialBodyId) {
        final List<IShip> out = new ArrayList<IShip>();
        if (celestialBodyId == null) {
            return out;
        }
        for (IShip ship : shipsById.values()) {
            if (!ship.isDestroyed() && celestialBodyId.equals(ship.getCelestialBodyId())) {
                out.add(ship);
            }
        }
        return out;
    }

    @Override
    public List<IShip> getInDimension(String dimensionId) {
        final List<IShip> out = new ArrayList<IShip>();
        if (dimensionId == null) {
            return out;
        }
        for (IShip ship : shipsById.values()) {
            if (dimensionId.equals(ship.getDimensionId())) {
                out.add(ship);
            }
        }
        return out;
    }

    @Override
    public boolean isMemberOf(UUID playerId, UUID shipId) {
        final IShip ship = get(shipId);
        if (ship == null || playerId == null) {
            return false;
        }
        return ship.isOwnedBy(playerId) || ship.getMembers().contains(playerId);
    }

    /* =====================================================================
     *  额外查询（供 GUI / 着陆判定使用）
     * ===================================================================== */

    /** 停泊在某个天体轨道上、且已经成型的飞船（文档 6.11 着陆判定的「有飞船」）。 */
    public List<IShip> getFormedShipsAt(String celestialBodyId) {
        final List<IShip> out = new ArrayList<IShip>();
        for (IShip ship : getAtCelestialBody(celestialBodyId)) {
            if (ship.getStatus() != ShipStatus.FORMING) {
                out.add(ship);
            }
        }
        return out;
    }

    /** 同一玩家的全部飞船（含被破坏的，用于「恢复」界面）。 */
    public List<IShip> getAllOf(UUID ownerId) {
        final List<IShip> out = new ArrayList<IShip>();
        if (ownerId == null) {
            return out;
        }
        for (IShip ship : shipsById.values()) {
            if (ship.isOwnedBy(ownerId)) {
                out.add(ship);
            }
        }
        return out;
    }

    /** 第一艘属于该玩家的成型飞船的控制器位置提示（文档 7.4 传送到控制器前）。 */
    public IShip getFirstFormedOf(UUID ownerId) {
        for (IShip ship : shipsById.values()) {
            if (ship.isOwnedBy(ownerId) && ship.getStatus() != ShipStatus.DESTROYED) {
                return ship;
            }
        }
        return null;
    }

    /* =====================================================================
     *  创建 / 成型（文档 1.2 / 6.13 / 10.2）
     * ===================================================================== */

    /**
     * 创建并登记一艘飞船。
     *
     * @param ownerId          主人（文档 6.8）
     * @param celestialBodyId  所在 / 停泊的天体
     * @param dimensionId      所在维度
     * @param blockMass        Σ(方块质量)
     * @param fuelMb           初始燃料
     */
    public ShipImpl createShip(UUID ownerId, String celestialBodyId, String dimensionId,
                               double blockMass, long fuelMb) {
        final ShipImpl ship = new ShipImpl(UUID.randomUUID());
        ship.setOwnerId(ownerId);
        ship.setCelestialBodyId(celestialBodyId);
        ship.setDimensionId(dimensionId);
        ship.setBlockMass(blockMass);
        ship.setStatus(ShipStatus.FORMING);
        ship.recalculateMass();
        register(ship);
        return ship;
    }

    /**
     * 空间站核心 + 飞船控制器完成气密检测 -> 飞船成型（文档 1.2 / 6.13 / 判定逻辑 10.2）。
     *
     * <p>成型之后：飞船位置 = 停泊轨道位置，飞船速度 = 停泊轨道速度。</p>
     */
    public void onShipFormed(IShip ship) {
        if (ship == null) {
            return;
        }
        ship.setStatus(ShipStatus.DOCKED);
        enterParkingOrbit(ship);
        MinecraftForge.EVENT_BUS.post(new ShipEvent.Formed(ship));
    }

    /**
     * 把飞船放到目标天体的停泊轨道上（文档 4.8 / 4.9）：
     * 位置 = 距中心 15R（小行星群 / 星云为「距离 + 5」），速度 = 该轨道圆速度。
     */
    public void enterParkingOrbit(IShip ship) {
        final ICelestialBody body = CelestialRegistry.INSTANCE.get(ship.getCelestialBodyId());
        if (body == null) {
            // TODO(星系): 目标天体应由星系兼容层注册；找不到时保持原位置不动
            return;
        }
        V radial=new V(ship.getX(),ship.getY(),ship.getZ()).sub(Guidance.position(body)).unit();
        if (radial.len()==0) radial=new V(1,0,0);
        V relative=relativeVelocity(ship,body);
        V normal=radial.cross(relative).unit();
        if (normal.len()==0) normal=radial.cross(radial.perpendicular()).unit();
        if (ship instanceof ShipImpl impl) {
            impl.parkingRadial=radial;
            impl.parkingNormal=normal;
        }
        placeOnCircle(ship,body,radial,normal);
    }

    private V bodyVelocity(ICelestialBody body) {
        var frame=guidance.motion.get(body.getId());
        return frame==null ? V.ZERO : frame.velocity();
    }

    private V relativeVelocity(IShip ship,ICelestialBody body) {
        return new V(ship.getVelocityX(),ship.getVelocityY(),ship.getVelocityZ()).sub(bodyVelocity(body));
    }

    private void placeOnCircle(IShip ship,ICelestialBody body,V radial,V normal) {
        double radius=parkingOrbitRadiusOf(body);
        double speed=OrbitMath.circularSpeed(Guidance.mu(body),radius);
        V tangent=normal.cross(radial).unit();
        V point=Guidance.position(body).add(radial.mul(radius));
        V velocity=bodyVelocity(body).add(tangent.mul(speed));
        if (ship instanceof ShipImpl impl) impl.initializeHeading(tangent);
        ship.setPosition(point.x(),point.y(),point.z());
        ship.setVelocity(velocity.x(),velocity.y(),velocity.z());
    }

    // Advance a parked circle by one tick without resetting its phase to world time.
    private void advanceParking(ShipImpl ship) {
        ICelestialBody body=CelestialRegistry.INSTANCE.get(ship.getCelestialBodyId());
        if (body==null || body.getType().usesRadialParkingOrbit()) return;
        if (ship.parkingRadial==null || ship.parkingNormal==null) enterParkingOrbit(ship);
        double radius=parkingOrbitRadiusOf(body);
        if (!(radius>0)) return;
        double speed=OrbitMath.circularSpeed(Guidance.mu(body),radius);
        // On the locked circular orbit kappa=1/r. The tangent and nose turn together.
        V rotation=ship.parkingNormal.mul(speed*TICK_SECONDS/radius);
        ship.rotateHeading(rotation);
        ship.parkingRadial=ship.parkingRadial.rotated(rotation).unit();
        placeOnCircle(ship,body,ship.parkingRadial,ship.parkingNormal);
    }

    /* =====================================================================
     *  破坏 / 恢复（文档 4.10、判定逻辑 1.3）
     * ===================================================================== */

    /**
     * 飞船被破坏（文档 4.10）：气密空间无法形成 -> 从虚拟地图去掉。
     *
     * <p>信息仍保留在注册表里（{@code DESTROYED} 状态），以便由空间站核心
     * 重新形成飞船；注册表本身刻意<b>不</b>移除条目。</p>
     */
    public void destroyShip(IShip ship) {
        destroyShip(ship, null);
    }

    /**
     * 飞船被破坏。
     *
     * @param reason 给在线玩家的一句提示，可为 null
     */
    public void destroyShip(IShip ship, String reason) {
        if (ship == null || ship.isDestroyed()) {
            return;
        }
        if (ship instanceof ShipImpl) {
            ((ShipImpl) ship).setDestroyed(true);
        } else {
            ship.setStatus(ShipStatus.DESTROYED);
        }
        MinecraftForge.EVENT_BUS.post(new ShipEvent.Destroyed(ship));
        broadcastToOwner(ship, reason == null
                ? "飞船「" + ship.getName() + "」的气密空间无法形成，已从虚拟地图上移除"
                : reason);
    }

    /**
     * 根据空间站核心存储的信息重新形成飞船（文档 4.10）。
     *
     * <p>「恢复内容：UUID、位置、速度、属性」——位置与速度重置到当前天体的
     * 停泊轨道（文档 4.8），UUID 与属性保持不变。</p>
     *
     * @return 恢复后的飞船；找不到或未被破坏时返回 {@code null}
     */
    public IShip restoreShip(UUID shipId) {
        final IShip ship = get(shipId);
        if (ship == null || retired.contains(shipId) || !ship.isDestroyed()) {
            return null;
        }
        if (ship instanceof ShipImpl) {
            ((ShipImpl) ship).setDestroyed(false);
        }
        ship.setStatus(ShipStatus.DOCKED);
        enterParkingOrbit(ship);
        // UUID、强化属性、成员表原样保留（文档 4.10「恢复内容：UUID、位置、速度、属性」）
        MinecraftForge.EVENT_BUS.post(new ShipEvent.Formed(ship));
        if (InterstellarTravel.logger != null) {
            InterstellarTravel.logger.info("已根据空间站核心记录恢复飞船 {}", ship.getName());
        }
        return ship;
    }

    /* =====================================================================
     *  11.1 飞船物理更新（每 tick）
     * ===================================================================== */

    /** 每 tick 更新全部航行中的飞船（由 {@code CommonEventHandler.onServerTick} 调用）。 */
    public void tickAll() {
        final MinecraftServer server = FMLCommonHandler.instance().getMinecraftServerInstance();
        if (server == null) {
            return; // 客户端 / 单机标题界面没有服务端
        }
        tickAll(server.getEntityWorld() == null ? 0L : server.getEntityWorld().getTotalWorldTime());
        clearWrecks(net.minecraftforge.common.DimensionManager::getWorld);
    }

    void tickAll(long now) {
        currentWorldTime=now;
        guidance.observe(CelestialRegistry.INSTANCE.getAll(), currentWorldTime);
        for (IShip ship : new ArrayList<IShip>(shipsById.values())) {
            if (ship.getStatus() == ShipStatus.TRAVELING) {
                tickTraveling(ship);
            } else if (ship instanceof ShipImpl impl && (ship.getStatus()==ShipStatus.COASTING
                    || ship.getStatus()==ShipStatus.DOCKED)) {
                tickManual(impl);
            }
        }
    }

    void tickManual(ShipImpl ship) {
        boolean docked = ship.getStatus() == ShipStatus.DOCKED;
        boolean controls=ship.hasManualControl();
        if (docked && !controls) {
            advanceParking(ship);
            return;
        }
        double mass = Math.max(1e-6,ship.getMass());
        ManualFlight.Burn burn = controls
                ? ManualFlight.compute(ship,ship.navigationController(),mass) : ManualFlight.Burn.NONE;
        if (docked) {
            if (burn.thrust() <= 0) {
                advanceParking(ship);
                return;
            }
            ship.setStatus(ShipStatus.COASTING);
        }
        advanceFlight(ship,mass,burn.force(),burn.fuelMb());
    }

    public IShip flyingShipInStation(net.minecraft.world.WorldServer station) {
        for (IShip ship : shipsById.values()) {
            if (!(ship instanceof ShipImpl impl) || ship.isDestroyed() || ship.getStatus()==ShipStatus.FORMING) continue;
            var controller = impl.navigationController();
            if (controller != null && controller.getWorld() == station) return ship;
        }
        return null;
    }

    private void tickTraveling(IShip ship) {
        final double mass = Math.max(1.0E-6D, ship.getMass());
        // ---- 1. 总推力（文档 12.3：F = 推力上限 × 油门）----
        String targetId=ship instanceof ShipImpl impl && impl.getTravelTargetBodyId()!=null
                ? impl.getTravelTargetBodyId() : ship.getCelestialBodyId();
        ICelestialBody target = CelestialRegistry.INSTANCE.get(targetId);
        if (target == null) { stopTravel(ship); return; }
        TileController controller=ship instanceof ShipImpl impl ? impl.navigationController() : null;
        double multiplier=ship.getRocketStats().thrustMultiplier();
        double available=ship instanceof ShipImpl impl ? impl.availableFuel() : ship.getFuel();
        TileController.NavigationPower power=controller==null ? TileController.NavigationPower.NONE
                : controller.navigationPower(1.0D, mass, available, multiplier);
        double electric=power.electric()*multiplier;
        double chemical=power.chemical()*multiplier;
        double perNewton=chemical > 0 ? MassMath.fuelConsumptionPerTick(power.fuelEquivalent()*multiplier/chemical) : 0;
        if (perNewton>0) chemical=Math.min(chemical,available/perNewton);
        double maxThrust=electric+chemical;
        double accel = Math.max(0,maxThrust) / (mass * UnitConverter.SUB_UNITS_PER_AU);
        Guidance.Burn burn = burns.computeIfAbsent(ship, ignored -> new Guidance.Burn());
        guidance.steer(burn,ship,target,CelestialRegistry.INSTANCE.getAll(),accel);
        if (burn.arrived) { dock(ship,target); return; }
        Guidance.V impulse = burn.impulse(accel*TICK_SECONDS);
        double scale = mass*UnitConverter.SUB_UNITS_PER_AU/TICK_SECONDS;
        double thrust=impulse.len()*scale;
        if (thrust > 0) {
            double usedElectric = electric > 0
                    ? power.fireElectric(Math.min(1, thrust / electric)) * multiplier : 0;
            double usedChemical = Math.min(chemical, Math.max(0, thrust - electric));
            double supplied = Math.min(thrust, usedElectric + usedChemical);
            advanceFlight(ship, mass, impulse.mul(scale * supplied / thrust), usedChemical * perNewton);
        } else {
            // 引力和惯性照常更新；没有导航脉冲就不消耗燃油或 RF。
            advanceFlight(ship, mass, Guidance.V.ZERO, 0);
        }
        if (ship.getStatus()==ShipStatus.TRAVELING && ship instanceof ShipImpl impl) impl.addTravelTick();
    }

    void advanceFlight(IShip ship,double mass,Guidance.V force,double fuelNeeded) {
        double x=ship.getX(),y=ship.getY(),z=ship.getZ();
        final GravitySample gravity = sampleGravity(ship,x,y,z,mass);
        if (ship instanceof ShipImpl impl) {
            // Capture even a stationary ship's attitude before its first impulse.
            impl.headingReference();
            var primary=gravity.primary;
            if (primary!=null) {
                V radial=new V(x,y,z).sub(Guidance.position(primary));
                V rate=Guidance.orbitalAngularVelocity(radial,relativeVelocity(ship,primary),Guidance.mu(primary));
                impl.rotateHeading(rate.mul(TICK_SECONDS));
            }
        }
        final double netThrustX = force.x();
        final double netThrustY = force.y();
        final double netThrustZ = force.z();
        final double ax = (netThrustX + gravity.fx) / (mass * 1024.0);
        final double ay = (netThrustY + gravity.fy) / (mass * 1024.0);
        final double az = (netThrustZ + gravity.fz) / (mass * 1024.0);

        // ---- 4. 更新速度（Au/s）----
        final double vx = ship.getVelocityX() + ax * TICK_SECONDS;
        final double vy = ship.getVelocityY() + ay * TICK_SECONDS;
        final double vz = ship.getVelocityZ() + az * TICK_SECONDS;
        ship.setVelocity(vx, vy, vz);

        // ---- 5. 更新位置（Au）----
        ship.setPosition(x + (vx - 0.5 * ax * TICK_SECONDS) * TICK_SECONDS, y + (vy - 0.5 * ay * TICK_SECONDS) * TICK_SECONDS, z + (vz - 0.5 * az * TICK_SECONDS) * TICK_SECONDS);

        // ---- 6. 消耗燃料（文档 12.3：燃料消耗 = 推力 × 时间 × 0.01）----
        if (fuelNeeded > 0 && Double.isFinite(fuelNeeded)) consumeFuel(ship, fuelNeeded);

        // ---- 8. 检查碰撞（文档 11.2）----
        final GravitySample again = sampleGravity(ship, ship.getX(), ship.getY(), ship.getZ(), mass);
        double dx = ship.getX()-x, dy = ship.getY()-y, dz = ship.getZ()-z;
        double lengthSquared = dx*dx + dy*dy + dz*dz;
        double first = Double.POSITIVE_INFINITY;
        for (ICelestialBody body : CelestialRegistry.INSTANCE.getAll()) {
            if (body.getMass() <= 0 || lengthSquared == 0) continue;
            double rx = body.getX()-x, ry = body.getY()-y, rz = body.getZ()-z;
            double radius = body.getRadius()/1024.0;
            double projection = rx*dx + ry*dy + rz*dz;
            double gap = rx*rx + ry*ry + rz*rz - radius*radius;
            double disc = projection*projection - lengthSquared*gap;
            if (disc < 0) continue;
            double hit = gap <= 0 ? 0 : (projection-Math.sqrt(disc))/lengthSquared;
            if (hit >= 0 && hit <= 1 && hit < first) {
                first = hit;
                again.collidedWith = body;
            }
        }
        if (again.collidedWith != null) {
            crash(ship, again.collidedWith);
            return;
        }

    }

    /** 停泊半径，内部坐标单位 Au。 */
    public static double parkingOrbitRadiusOf(ICelestialBody body) {
        if (body == null) {
            return 0.0D;
        }
        return body.getType() != null && body.getType().usesRadialParkingOrbit()
                ? OrbitMath.parkingOrbitRadiusForNebula(body.getRadialExtent())
                : UnitConverter.subToAu(OrbitMath.parkingOrbitRadiusForBody(body.getRadius()));
    }

    /** 到达目标：进入 15R 停泊轨道、状态改 DOCKED、发事件（文档 4.9 / 6.6）。 */
    private void dock(IShip ship,ICelestialBody target) {
        final String bodyId = target.getId();
        ship.setCelestialBodyId(bodyId);
        if (ship instanceof ShipImpl impl) impl.setTravelTargetBodyId(null);
        burns.remove(ship);
        ship.setStatus(ShipStatus.DOCKED);
        enterParkingOrbit(ship);
        MinecraftForge.EVENT_BUS.post(new ShipEvent.TravelArrive(ship, bodyId));
        MinecraftForge.EVENT_BUS.post(new ShipEvent.Docked(ship, bodyId));
        if (InterstellarTravel.logger != null) {
            InterstellarTravel.logger.debug("飞船 {} 已抵达 {} 的停泊轨道", ship.getName(), bodyId);
        }
    }

    /** 航行超时（文档 7.2 / 判定逻辑 5.3）：原地停船，不销毁飞船。 */
    private void stopTravel(IShip ship) {
        ship.setVelocity(0.0D, 0.0D, 0.0D);
        ship.setStatus(ShipStatus.DOCKED);
        if (ship instanceof ShipImpl) {
            ((ShipImpl) ship).setTravelTargetBodyId(null);
        }
        broadcastToOwner(ship, "飞船「" + ship.getName() + "」超出恒星系航行时间上限，已中断航行并停泊");
    }

    /**
     * 开始星际航行（文档 7.2 / 7.3）：设置目标、重置计时、状态改 TRAVELING。
     *
     * @param targetBodyId 目标天体 id
     * @return 是否成功开始（事件被取消时返回 false）
     */
    public boolean startTravel(IShip ship, String targetBodyId) {
        return startTravel(ship,targetBodyId,ship instanceof ShipImpl impl ? impl.navigationController() : null);
    }

    public boolean startTravel(IShip ship, String targetBodyId, com.interstellartravel.tile.TileController controller) {
        if (ship == null || ship.isDestroyed() || ship.getStatus()==ShipStatus.TRAVELING) return false;
        if (!(ship instanceof ShipImpl concrete) || controller==null || !controller.isOperational() || controller.getShip()!=ship) return false;
        TileController.NavigationPower power=controller.navigationPower(1.0D,ship.getMass());
        if (power.electric()<=0 && (power.chemical()<=0 || concrete.availableFuel()<=0)) return false;
        if (Constants.starChartEnabled && (controller == null || controller.getShip()!=ship
                || !controller.hasChartFor(targetBodyId))) return false;
        if (ship == null || targetBodyId == null || CelestialRegistry.INSTANCE.get(targetBodyId) == null) {
            return false;
        }
        final String fromBodyId = ship.getCelestialBodyId();
        final double distance = OrbitMath.distance(ship.getX(), ship.getY(), ship.getZ(),
                CelestialRegistry.INSTANCE.get(targetBodyId).getX(),
                CelestialRegistry.INSTANCE.get(targetBodyId).getY(),
                CelestialRegistry.INSTANCE.get(targetBodyId).getZ());
        final ShipEvent.TravelStart event =
                new ShipEvent.TravelStart(ship, fromBodyId, targetBodyId, distance);
        if (MinecraftForge.EVENT_BUS.post(event)) {
            return false; // 被取消
        }
        if (CelestialRegistry.INSTANCE.get(event.getTargetBodyId()) == null
                || (Constants.starChartEnabled && !controller.hasChartFor(event.getTargetBodyId()))) return false;
        concrete.bindNavigationController(controller);
        burns.remove(ship);
        controller.applyControlInput(0,0,0,0,0,false);
        ship.setStatus(ShipStatus.TRAVELING);
        if (ship instanceof ShipImpl) {
            final ShipImpl impl = (ShipImpl) ship;
            impl.setTravelTargetBodyId(event.getTargetBodyId());
            final boolean inside = CelestialRegistry.INSTANCE.isInsideAnyStarSystem(
                    ship.getX(), ship.getY(), ship.getZ());
            impl.resetTravelTimer(RocketMath.navigationTimeLimit(inside) * 20, inside);
        }
        return true;
    }

    /** 请求自动停泊（文档 4.9 / 11.3：距中心 ≤ 2R 且按住空格键）。 */
    public boolean cancelAutopilot(IShip ship) {
        if (ship==null || ship.getStatus()!=ShipStatus.TRAVELING) return false;
        burns.remove(ship);
        if (ship instanceof ShipImpl impl) {
            impl.setTravelTargetBodyId(null);
            impl.setControlState(0, 0, 0, 0);
        }
        ship.setStatus(ShipStatus.COASTING);
        return true;
    }

    public boolean requestDock(IShip ship) {
        if (ship == null || ship.getStatus()==ShipStatus.TRAVELING) {
            return false;
        }
        final ICelestialBody body = CelestialRegistry.INSTANCE.get(ship.getCelestialBodyId());
        if (body == null) {
            return false;
        }
        final double distance = OrbitMath.distance(ship.getX(), ship.getY(), ship.getZ(),
                body.getX(), body.getY(), body.getZ());
        if (!OrbitMath.canAutoDock(distance, UnitConverter.subToAu(body.getRadius()), true)) {
            return false;
        }
        ship.setStatus(ShipStatus.DOCKED);
        enterParkingOrbit(ship);
        MinecraftForge.EVENT_BUS.post(new ShipEvent.Docked(ship, body.getId()));
        return true;
    }

    /* =====================================================================
     *  引力采样（文档 11.2 / 12.4）
     * ===================================================================== */

    /** 一次引力采样的结果：合力向量 + 是否撞上了某个天体。 */
    public static final class GravitySample {
        public double fx;
        public double fy;
        public double fz;
        public ICelestialBody collidedWith;
        public int contributors;
        private ICelestialBody primary;
        private double strongestForce;
    }

    /**
     * 采样飞船受到的引力合力。
     *
     * <p>只遍历「飞船附近」的天体（文档 12.4），并且逐个用
     * {@link GravityMath#shouldApplyGravity} 判定：超出引力范围不算、太近（碰撞）不算。</p>
     */
    public static GravitySample sampleGravity(IShip ship, double x, double y, double z, double shipMass) {
        final GravitySample sample = new GravitySample();
        final double shipRadius = 0.0D; // 飞船半径由气密空间决定，虚拟地图上按 0 处理

        // 先用最大引力范围做一次粗筛，再逐个精算
        final double coarseRange = coarseGravityRange();
        final List<ICelestialBody> candidates =
                CelestialRegistry.INSTANCE.getBodiesInRange(x, y, z, coarseRange);
        for (ICelestialBody body : candidates) {
            if (body.getMass() <= 0.0D) {
                continue;
            }
            final double dx = body.getX() - x;
            final double dy = body.getY() - y;
            final double dz = body.getZ() - z;
            final double distance = Math.sqrt(dx * dx + dy * dy + dz * dz);
            if (distance <= body.getRadius()/1024.0) {
                sample.collidedWith = body;
                continue;
            }
            if (distance > UnitConverter.subToAu(body.getGravityRange())) continue;
            double force = GravityMath.gravitationalForce(body.getMass(), shipMass,
                    distance * 1024, body.getRadius(), shipRadius);
            // Use one osculating orbit for attitude, but all bodies for translation.
            if (force>sample.strongestForce) {
                sample.primary=body;
                sample.strongestForce=force;
            }
            sample.fx += force * dx / distance;
            sample.fy += force * dy / distance;
            sample.fz += force * dz / distance;
            sample.contributors++;
        }
        return sample;
    }

    /** 粗筛半径：所有天体引力范围的最大值（通常就是中心恒星）。 */
    private static double coarseGravityRange() {
        double max = 0.0D;
        for (ICelestialBody body : CelestialRegistry.INSTANCE.getAll()) {
            final double range = UnitConverter.subToAu(body.getGravityRange());
            if (range > max) {
                max = range;
            }
        }
        return max <= 0.0D ? Double.MAX_VALUE : max * 2.0D;
    }

    /* =====================================================================
     *  燃料
     * ===================================================================== */

    private long consumeFuel(IShip ship, double amountMb) {
        if (amountMb <= 0.0D) {
            return 0L;
        }
        if (ship instanceof ShipImpl) {
            return ((ShipImpl) ship).consumeFuel(amountMb);
        }
        final long wanted = (long) Math.ceil(amountMb);
        final long taken = Math.min(wanted, Math.max(0L, ship.getFuel()));
        ship.setFuel(ship.getFuel() - taken);
        return taken;
    }

    /* =====================================================================
     *  持久化
     * ===================================================================== */

    /**
     * 从存档读入全部飞船与天体运行期状态。
     *
     * <p>{@code InterstellarTravel.onServerStarting} 调用。</p>
     */
    public void loadFromWorld(MinecraftServer server) {
        if (server == null || server.getEntityWorld() == null) {
            return;
        }
        if (worldData != null) worldData.bindShipWriter(null);
        worldData = null;
        loaded = false;
        readShips(null);
        burns.clear();
        guidance.motion.clear();
        guidance.tick=Long.MIN_VALUE;
        try {
            final ShipWorldData data = ShipWorldData.get(server.getEntityWorld());
            readShips(data.getShipData());
            worldData = data;
            data.bindShipWriter(this::writeShips);
            final NBTTagCompound celestialData = data.getCelestialData();
            if (celestialData != null) {
                CelestialRegistry.INSTANCE.loadFromNBT(celestialData);
            }
            loaded = true;
            if (InterstellarTravel.logger != null) {
                InterstellarTravel.logger.info("已从存档载入 {} 艘飞船", shipsById.size());
            }
        } catch (Throwable t) {
            if (InterstellarTravel.logger != null) {
                InterstellarTravel.logger.error("载入飞船数据失败", t);
            }
        }
    }

    /**
     * 把全部飞船与天体运行期状态写回存档。
     *
     * <p>{@code InterstellarTravel.onServerStopping} 调用。</p>
     */
    public void saveToWorld() {
        final MinecraftServer server = FMLCommonHandler.instance().getMinecraftServerInstance();
        if (server == null || server.getEntityWorld() == null) {
            return;
        }
        try {
            final ShipWorldData data = ShipWorldData.get(server.getEntityWorld());
            data.setShipData(writeShips());

            final NBTTagCompound celestialData = new NBTTagCompound();
            CelestialRegistry.INSTANCE.saveToNBT(celestialData);
            data.setCelestialData(celestialData);
            data.markDirty();
        } catch (Throwable t) {
            if (InterstellarTravel.logger != null) {
                InterstellarTravel.logger.error("保存飞船数据失败", t);
            }
        }
    }

    NBTTagCompound writeShips() {
        final NBTTagList list = new NBTTagList();
        for (IShip ship : shipsById.values()) {
            if (ship instanceof ShipImpl) {
                list.appendTag(((ShipImpl) ship).writeToNBT(new NBTTagCompound()));
            } else {
                // 外部实现（兼容层）只保证接口，能写多少写多少
                final NBTTagCompound tag = new NBTTagCompound();
                tag.setString("Uuid", ship.getUuid().toString());
                tag.setString("Name", ship.getName());
                tag.setDouble("X", ship.getX());
                tag.setDouble("Y", ship.getY());
                tag.setDouble("Z", ship.getZ());
                tag.setLong("Fuel", ship.getFuel());
                tag.setString("Status", ship.getStatus().name());
                list.appendTag(tag);
            }
        }
        final NBTTagCompound shipData = new NBTTagCompound();
        shipData.setTag("Ships", list);
        var crashes = new NBTTagList();
        for (UUID id : retired) {
            var record = new NBTTagCompound();
            record.setUniqueId("Id", id);
            if (wrecks.containsKey(id)) {
                record.setBoolean("Pending", true);
                var hull = wrecks.get(id);
                if (hull != null) record.setTag("Hull", hull.write());
            }
            crashes.appendTag(record);
        }
        shipData.setTag("Crashes", crashes);
        return shipData;
    }

    void readShips(NBTTagCompound data) {
        shipsById.clear();
        wrecks.clear();
        retired.clear();
        if (data == null) return;
        var crashes = data.getTagList("Crashes", 10);
        for (int i = 0; i < crashes.tagCount(); i++) {
            var record = crashes.getCompoundTagAt(i);
            UUID id = record.getUniqueId("Id");
            retired.add(id);
            if (record.getBoolean("Pending"))
                wrecks.put(id, record.hasKey("Hull", 10) ? ShipHull.read(record.getCompoundTag("Hull")) : null);
        }
        var list = data.getTagList("Ships", 10);
        for (int i = 0; i < list.tagCount(); i++) {
            var ship = new ShipImpl();
            ship.readFromNBT(list.getCompoundTagAt(i));
            if (!retired.contains(ship.getUuid())) shipsById.put(ship.getUuid(), ship);
        }
    }

    public boolean isLoaded() {
        return loaded;
    }

    /* =====================================================================
     *  事件监听
     * ===================================================================== */

    /**
     * 玩家退出时把私有飞船的可见性缓存清掉（文档 1.4）。
     *
     * <p>目前引擎没有可见性缓存，这个方法保证以后加缓存时不用改调用方。</p>
     */
    @SubscribeEvent
    public void onPlayerLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        // 保留：可见性由 IShip#isVisibleTo 实时计算，无需缓存
    }

    /* =====================================================================
     *  工具
     * ===================================================================== */

    private void broadcastToOwner(IShip ship, String message) {
        if (message == null) {
            return;
        }
        final MinecraftServer server = FMLCommonHandler.instance().getMinecraftServerInstance();
        if (server == null) {
            return;
        }
        final String prefix = "[星际航行] ";
        for (EntityPlayerMP player : new ArrayList<EntityPlayerMP>(server.getPlayerList().getPlayers())) {
            final UUID id = player.getUniqueID();
            if (ship.isVisibleTo(id) || ship.isOwnedBy(id)) {
                player.sendMessage(new TextComponentString(prefix + message));
            }
        }
        if (InterstellarTravel.logger != null) {
            InterstellarTravel.logger.info("{}", message);
        }
    }

    /* =====================================================================
     *  单位换算便捷方法（文档 2）
     * ===================================================================== */


    /** 推进器数量上限（文档 4.3），便于 GUI 直接调用。 */
    public static int thrusterCountLimit(IShip ship) {
        return ThrusterMath.thrusterCountLimit(ship == null ? 0.0D : ship.getMass());
    }

    @Override
    public String toString() {
        return "ShipRegistry{飞船=" + shipsById.size() + ", 世界时间=" + currentWorldTime + "}";
    }
}
