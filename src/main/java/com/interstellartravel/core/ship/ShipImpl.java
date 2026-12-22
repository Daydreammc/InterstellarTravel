package com.interstellartravel.core.ship;

import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.UUID;

import com.interstellartravel.api.event.ShipEvent;
import com.interstellartravel.api.rocket.RocketStats;
import com.interstellartravel.api.ship.IShip;
import com.interstellartravel.api.ship.ShipStatus;
import com.interstellartravel.core.celestial.CelestialRegistry;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraftforge.common.MinecraftForge;

/**
 * {@link IShip} 的默认实现（设定文档 4.6 ~ 4.12、五、6.13 与判定逻辑 1.x / 11.x）。
 *
 * <p>坐标一律是「恒星系坐标系」（Au），速度相对中心天体（文档 12.1）。</p>
 *
 * <h2>质量</h2>
 * <p>文档 4.7：{@code 飞船质量 = Σ(方块质量) + 燃料质量}。
 * 运行期走两条路：</p>
 * <ul>
 *   <li>全量重算：{@link #recalculateMass()}，用于读档 / 方块增减；</li>
 *   <li>增量更新：{@link #applyMassDelta(double, long)}，对应判定逻辑 11.1 第 7 步。</li>
 * </ul>
 * <p>两条路都会发出 {@link ShipEvent.Mass}，其它模组可以覆写总质量。</p>
 */
public class ShipImpl implements IShip {

    /* ---------------- 身份 ---------------- */
    private UUID uuid;
    private String name = "未命名飞船";
    private UUID ownerId;
    private boolean isPublic = true;
    private final Set<UUID> members = new LinkedHashSet<UUID>();

    /* ---------------- 状态 ---------------- */
    private ShipStatus status = ShipStatus.FORMING;

    /* ---------------- 运动（Au / Au·s⁻¹） ---------------- */
    private double x;
    private double y;
    private double z;
    private double velocityX;
    private double velocityY;
    private double velocityZ;

    /* ---------------- 物理 ---------------- */
    private double blockMass;
    private double cachedMass;
    private double lastFuelMass = Double.NaN;

    /* ---------------- 位置归属 ---------------- */
    private String celestialBodyId;
    private String dimensionId;

    /* ---------------- 强化属性（9.13 火箭强化台） ---------------- */
    private final RocketStats rocketStats = new RocketStats();

    private boolean destroyed;
    ShipHull hull;

    /* ---------------- 航行状态（不进 IShip 接口，供 ShipRegistry 使用） ---------------- */
    private String travelTargetBodyId;
    private net.minecraft.util.math.BlockPos navigationController;
    private int navigationDimension;

    public void attachFuelController(com.interstellartravel.tile.TileController controller) {
        if (controller.getWorld()!=null && !controller.getWorld().isRemote && navigationController() == null)
            bindNavigationController(controller);
    }

    public com.interstellartravel.tile.TileController.FuelTotals tankFuel() {
        var controller=navigationController();
        return controller==null ? com.interstellartravel.tile.TileController.FuelTotals.EMPTY : controller.fuelTotals();
    }

    public void bindNavigationController(com.interstellartravel.tile.TileController controller) {
        navigationController=controller.getPos();
        navigationDimension=controller.getWorld().provider.getDimension();
    }

    com.interstellartravel.tile.TileController navigationController() {
        if (navigationController==null) return null;
        net.minecraft.world.World world=net.minecraftforge.common.DimensionManager.getWorld(navigationDimension);
        if (world==null || !world.isBlockLoaded(navigationController)) return null;
        return world.getTileEntity(navigationController) instanceof com.interstellartravel.tile.TileController controller
                && controller.getShip() == this ? controller : null;
    }
    private int travelTicks;
    private int travelTimeLimitTicks;
    private boolean travelStartedInsideStarSystem;

    /* ---------------- 控制输入（文档 11.1 / 十四、按键绑定） ---------------- */
    /** 前进 / 后退油门，-1 ~ +1。 */
    private double throttleForward;
    /** 向上 / 向下油门，-1 ~ +1。 */
    private double throttleVertical;
    private double adjustThrottle;
    /** 转向油门，-1 ~ +1。 */
    private double angularThrottle;
    // One inertial nose direction for manual flight, autopilot and parking.
    private Guidance.V heading;
    // The parked circle keeps its phase, plane and direction independently of the nose.
    Guidance.V parkingRadial, parkingNormal;

    void initializeHeading(Guidance.V direction) {
        if (heading==null && direction.len()>1e-15) heading=direction.unit();
    }

    Guidance.V headingReference() {
        if (heading==null) {
            initializeHeading(new Guidance.V(velocityX, velocityY, velocityZ));
            if (heading==null) heading=new Guidance.V(0,0,1);
        }
        return heading;
    }

    public double[] viewDirection() {
        var v=headingReference();
        return new double[]{v.x(),v.y(),v.z()};
    }

    void rotateHeading(Guidance.V rotation) {
        heading=headingReference().rotated(rotation).unit();
    }

    void rotateManual(double delta) { rotateHeading(new Guidance.V(0,-delta,0)); }

    /** 左右平移，-1 ~ +1（A / D 固定为 ±1）。 */
    private double strafe;

    public ShipImpl(UUID uuid) {
        this.uuid = uuid == null ? UUID.randomUUID() : uuid;
        this.rocketStats.setOwnerId(this.uuid);
    }

    public ShipImpl() {
        this(UUID.randomUUID());
    }

    /* =====================================================================
     *  身份（文档 4.11）
     * ===================================================================== */

    @Override public UUID getUuid() { return uuid; }
    @Override public String getName() { return name; }
    @Override public void setName(String name) { this.name = name == null ? "" : name; }
    @Override public UUID getOwnerId() { return ownerId; }

    @Override
    public void setOwnerId(UUID ownerId) {
        this.ownerId = ownerId;
        if (ownerId != null) {
            this.rocketStats.setOwnerId(ownerId);
        }
    }

    @Override public boolean isPublic() { return isPublic; }
    @Override public void setPublic(boolean isPublic) { this.isPublic = isPublic; }

    @Override
    public Set<UUID> getMembers() {
        return Collections.unmodifiableSet(members);
    }

    @Override
    public void addMember(UUID playerId) {
        if (playerId != null && !playerId.equals(uuid)) {
            members.add(playerId);
        }
    }

    @Override
    public void removeMember(UUID playerId) {
        if (playerId != null) {
            members.remove(playerId);
        }
    }

    @Override public ShipStatus getStatus() { return status; }
    @Override public void setStatus(ShipStatus status) {
        this.status = status == null ? ShipStatus.FORMING : status;
        if (this.status != ShipStatus.DOCKED) parkingRadial=parkingNormal=null;
        if (this.status != ShipStatus.COASTING) {
            setControlState(0, 0, 0, 0);
        }
    }

    /* =====================================================================
     *  运动
     * ===================================================================== */

    @Override public double getX() { return x; }
    @Override public double getY() { return y; }
    @Override public double getZ() { return z; }

    @Override
    public void setPosition(double x, double y, double z) {
        this.x = x;
        this.y = y;
        this.z = z;
    }

    /** 额外提供：按中心天体为原点设置位置（文档 12.1：全部相对中心天体）。 */
    public void setPositionRelativeTo(String centralBodyId, double radius, double angleRadians) {
        final com.interstellartravel.api.celestial.ICelestialBody central =
                CelestialRegistry.INSTANCE.get(centralBodyId);
        final double cx = central == null ? 0.0D : central.getX();
        final double cy = central == null ? 0.0D : central.getY();
        final double cz = central == null ? 0.0D : central.getZ();
        setPosition(cx + radius * Math.cos(angleRadians), cy, cz + radius * Math.sin(angleRadians));
    }

    @Override public double getVelocityX() { return velocityX; }
    @Override public double getVelocityY() { return velocityY; }
    @Override public double getVelocityZ() { return velocityZ; }

    @Override
    public void setVelocity(double vx, double vy, double vz) {
        this.velocityX = vx;
        this.velocityY = vy;
        this.velocityZ = vz;
        if (heading==null) initializeHeading(new Guidance.V(vx,vy,vz));
    }

    /** 相对中心天体的速率（Au/s）。 */
    @Override
    public double getSpeed() {
        return Math.sqrt(velocityX * velocityX + velocityY * velocityY + velocityZ * velocityZ);
    }

    /* =====================================================================
     *  物理属性（文档 4.6 / 4.7 / 判定逻辑 11.1 第 7 步）
     * ===================================================================== */

    @Override
    public double getMass() {
        double fuelMass=tankFuel().mass();
        if (cachedMass<=0 || Double.compare(fuelMass,lastFuelMass)!=0) recalculateMass(fuelMass);
        return cachedMass;
    }

    /**
     * 全量重算质量：{@code M = Σ(方块质量) + 燃料数量 × 燃料密度}（文档 4.7）。
     *
     * <p>结果经过 {@link ShipEvent.Mass}，其它模组可以覆写总质量。</p>
     */
    public double recalculateMass() {
        return recalculateMass(tankFuel().mass());
    }

    private double recalculateMass(double fuelMass) {
        lastFuelMass=fuelMass;
        double total=blockMass+fuelMass;
        final ShipEvent.Mass event = new ShipEvent.Mass(this, blockMass, fuelMass, total);
        MinecraftForge.EVENT_BUS.post(event);
        this.blockMass = event.getBlockMass();
        this.cachedMass = event.getTotalMass();
        return cachedMass;
    }

    /**
     * 增量更新质量（判定逻辑 11.1 第 7 步）：
     * 「在原有基础上对增减的燃料或方块的质量进行加减」。
     *
     * @param blockMassDelta 方块质量变化量（t）
     * @param fuelMbDelta    燃料变化量（mB，可为负）
     */
    public double applyMassDelta(double blockMassDelta, long fuelMbDelta) {
        this.blockMass = Math.max(0.0D, this.blockMass + blockMassDelta);
        return recalculateMass();
    }

    /** 设置方块总质量（重新成型 / 方块增减时调用）。 */
    public void setBlockMass(double blockMass) {
        this.blockMass = Math.max(0.0D, blockMass);
        recalculateMass();
    }

    public double getBlockMass() {
        return blockMass;
    }

    /** 直接写入缓存质量（读档用，不触发事件）。 */
    public void setCachedMass(double mass) {
        this.cachedMass = Math.max(0.0D, mass);
    }

    @Override public long getFuel() { return tankFuel().amount(); }
    @Override public long getMaxFuel() { return tankFuel().capacity(); }

    @Override
    public void setFuel(long desired) {
        long current=getFuel();
        if(desired<current) {
            var controller=navigationController();
            if(controller!=null) controller.consumeTankFuel(current-Math.max(0,desired));
        } else if(desired>current) receiveFuel(desired-current);
    }

    public long receiveFuel(long amount) {
        var controller=navigationController();
        return controller==null || amount<=0 ? 0 : controller.fillTanks(amount);
    }

    // Tanks store integer mB. Keep the unused fraction of the last paid mB across ticks and saves.
    private double paidFuel;
    public double availableFuel() { return getFuel() + paidFuel; }

    public long consumeFuel(double amountMb) {
        var controller=navigationController();
        if (controller == null || !(amountMb > 0)) return 0;
        long taken = controller.consumeTankFuel((long)Math.ceil(Math.max(0, amountMb - paidFuel)));
        paidFuel = Math.max(0, paidFuel + taken - amountMb);
        return taken;
    }

    /* =====================================================================
     *  位置归属
     * ===================================================================== */

    @Override public String getCelestialBodyId() { return celestialBodyId; }
    @Override public void setCelestialBodyId(String celestialBodyId) {
        this.celestialBodyId = celestialBodyId;
    }

    @Override public String getDimensionId() { return dimensionId; }
    @Override public void setDimensionId(String dimensionId) {
        this.dimensionId = dimensionId;
    }

    @Override public boolean isDestroyed() { return destroyed; }

    /** 标记为已破坏（文档 4.10：从虚拟地图去掉）。 */
    public void setDestroyed(boolean destroyed) {
        this.destroyed = destroyed;
        if (destroyed) {
            setStatus(ShipStatus.DESTROYED);
        }
    }

    /* =====================================================================
     *  强化 / 可见性
     * ===================================================================== */

    @Override public RocketStats getRocketStats() { return rocketStats; }

    /* =====================================================================
     *  航行状态（6.11 / 7.2 / 7.4）
     * ===================================================================== */

    public String getTravelTargetBodyId() {
        return travelTargetBodyId;
    }

    public void setTravelTargetBodyId(String travelTargetBodyId) {
        this.travelTargetBodyId = travelTargetBodyId;
    }

    public int getTravelTicks() {
        return travelTicks;
    }

    public void resetTravelTimer(int limitTicks, boolean insideStarSystem) {
        this.travelTicks = 0;
        this.travelTimeLimitTicks = limitTicks;
        this.travelStartedInsideStarSystem = insideStarSystem;
    }

    public void addTravelTick() {
        this.travelTicks++;
    }

    public boolean isTravelTimedOut() {
        return travelTimeLimitTicks > 0 && travelTicks >= travelTimeLimitTicks;
    }

    public int getTravelTimeLimitTicks() {
        return travelTimeLimitTicks;
    }

    public boolean isTravelStartedInsideStarSystem() {
        return travelStartedInsideStarSystem;
    }

    /* =====================================================================
     *  控制输入（文档 11.1 与「十四、按键绑定」）
     * ===================================================================== */

    /**
     * 写入一次来自客户端控制器的输入。
     *
     * <p>角速度用 {@code ThrusterMath.clampAngularSpeed} 限幅后存入，
     * 保证客户端改包也灌不进超限的角速度。</p>
     *
     * @param forward   前进 / 后退油门，-1 ~ +1
     * @param vertical  向上 / 向下油门，-1 ~ +1
     * @param angular   转向油门，-1 ~ +1
     * @param side      左右平移，-1 ~ +1
     */
    public void setControlState(double forward, double vertical, double angular, double side) {
        setControlState(forward, vertical, angular, side, 0);
    }

    public void setControlState(double forward, double vertical, double angular, double side, double adjust) {
        this.throttleForward = normalizeThrottle(forward);
        this.throttleVertical = normalizeThrottle(vertical);
        this.strafe = normalizeThrottle(side);
        this.angularThrottle = normalizeThrottle(angular);
        this.adjustThrottle = normalizeThrottle(adjust);
    }

    /** 净前进油门：W 与 S 同时按下会相互抵消（文档「按键冲突」）。 */
    public double getThrottleForward() {
        return throttleForward;
    }

    public double getThrottleVertical() {
        return normalizeThrottle(throttleVertical + adjustThrottle);
    }

    public double getVerticalThrottle() {
        return throttleVertical;
    }

    public double getAdjustThrottle() {
        return adjustThrottle;
    }

    public double getAngularThrottle() {
        return angularThrottle;
    }

    public double getAngularVelocity() {
        return angularThrottle * com.interstellartravel.math.Constants.rotationalMaxAngularSpeed;
    }

    public boolean hasManualControl() {
        return getControlThrottle() > 0 || getAngularVelocity() != 0;
    }

    public double getStrafe() {
        return strafe;
    }

    /** 综合油门强度（0 ~ 1），供物理更新使用（不进 IShip 接口，避免与 UI 用的 getThrottle 冲突）。 */
    public double getControlThrottle() {
        final double forward = Math.abs(throttleForward);
        final double vertical = Math.abs(getThrottleVertical());
        final double lateral = Math.abs(strafe);
        final double raw = forward + vertical + lateral;
        return raw > 1.0D ? 1.0D : raw;
    }

    /** 与控制器按百分比同步的精度一致，避免显示为 0% 时仍然有微小推力。 */
    private static double normalizeThrottle(double v) {
        if (!Double.isFinite(v)) return 0.0D;
        return Math.round(Math.max(-1.0D, Math.min(1.0D, v)) * 100) / 100.0D;
    }

    /* =====================================================================
     *  NBT（文档 4.11：UUID 存于空间站核心，方块 NBT 只用 UUID 标记）
     * ===================================================================== */

    public NBTTagCompound writeToNBT(NBTTagCompound tag) {
        tag.setString("Uuid", uuid.toString());
        tag.setString("Name", name);
        if (ownerId != null) {
            tag.setString("Owner", ownerId.toString());
        }
        tag.setBoolean("Public", isPublic);
        final NBTTagList memberList = new NBTTagList();
        for (UUID member : members) {
            final NBTTagCompound entry = new NBTTagCompound();
            entry.setString("Id", member.toString());
            memberList.appendTag(entry);
        }
        tag.setTag("Members", memberList);

        tag.setString("Status", status.name());
        tag.setDouble("X", x);
        tag.setDouble("Y", y);
        tag.setDouble("Z", z);
        tag.setDouble("VX", velocityX);
        tag.setDouble("VY", velocityY);
        tag.setDouble("VZ", velocityZ);

        tag.setDouble("BlockMass", blockMass);
        tag.setDouble("CachedMass", cachedMass);


        if (celestialBodyId != null) {
            tag.setString("CelestialBody", celestialBodyId);
        }
        if (dimensionId != null) {
            tag.setString("Dimension", dimensionId);
        }
        tag.setBoolean("Destroyed", destroyed);
        if (navigationController!=null) {
            tag.setLong("NavigationController",navigationController.toLong());
            tag.setInteger("NavigationDimension",navigationDimension);
        }
        if (travelTargetBodyId != null) {
            tag.setString("TravelTarget", travelTargetBodyId);
        }
        tag.setInteger("TravelTicks", travelTicks);
        tag.setInteger("TravelTimeLimit", travelTimeLimitTicks);
        tag.setBoolean("TravelStartedInside", travelStartedInsideStarSystem);
        tag.setDouble("ThrottleForward", throttleForward);
        tag.setDouble("ThrottleVertical", throttleVertical);
        writeDirection(tag,"Heading",heading);
        writeDirection(tag,"ParkingRadial",parkingRadial);
        writeDirection(tag,"ParkingNormal",parkingNormal);
        tag.removeTag("ManualYaw");
        tag.setDouble("PaidFuel", paidFuel);
        tag.setDouble("AngularVelocity", getAngularVelocity());
        tag.setDouble("AngularThrottle", angularThrottle);
        tag.setDouble("AdjustThrottle", adjustThrottle);
        tag.setDouble("Strafe", strafe);
        if (hull != null) tag.setTag("Hull", hull.write());
        rocketStats.writeToNBT(tag);
        return tag;
    }

    public void readFromNBT(NBTTagCompound tag) {
        if (tag == null) {
            return;
        }
        if (tag.hasKey("Uuid")) {
            try {
                this.uuid = UUID.fromString(tag.getString("Uuid"));
            } catch (IllegalArgumentException ignored) {
                // 保留原 UUID
            }
        }
        this.name = tag.getString("Name");
        if (tag.hasKey("Owner")) {
            try {
                setOwnerId(UUID.fromString(tag.getString("Owner")));
            } catch (IllegalArgumentException ignored) {
                this.ownerId = null;
            }
        }
        this.isPublic = !tag.hasKey("Public") || tag.getBoolean("Public");
        members.clear();
        final NBTTagList memberList = tag.getTagList("Members", 10);
        for (int i = 0; i < memberList.tagCount(); i++) {
            try {
                members.add(UUID.fromString(memberList.getCompoundTagAt(i).getString("Id")));
            } catch (IllegalArgumentException ignored) {
                // 跳过非法条目
            }
        }

        this.status = parseStatus(tag.getString("Status"));
        this.x = tag.getDouble("X");
        this.y = tag.getDouble("Y");
        this.z = tag.getDouble("Z");
        this.velocityX = tag.getDouble("VX");
        this.velocityY = tag.getDouble("VY");
        this.velocityZ = tag.getDouble("VZ");

        this.blockMass = tag.getDouble("BlockMass");
        this.cachedMass = 0;
        this.lastFuelMass = Double.NaN;

        this.celestialBodyId = tag.hasKey("CelestialBody") ? tag.getString("CelestialBody") : null;
        this.dimensionId = tag.hasKey("Dimension") ? tag.getString("Dimension") : null;
        this.destroyed = tag.getBoolean("Destroyed");
        navigationController=tag.hasKey("NavigationController") ? net.minecraft.util.math.BlockPos.fromLong(tag.getLong("NavigationController")) : null;
        navigationDimension=tag.getInteger("NavigationDimension");
        this.travelTargetBodyId = tag.hasKey("TravelTarget") ? tag.getString("TravelTarget") : null;
        this.travelTicks = tag.getInteger("TravelTicks");
        this.travelTimeLimitTicks = tag.getInteger("TravelTimeLimit");
        this.travelStartedInsideStarSystem = tag.getBoolean("TravelStartedInside");
        heading=readDirection(tag,"Heading");
        if (tag.hasKey("ManualYaw") && tag.getDouble("ManualYaw")!=0) rotateManual(tag.getDouble("ManualYaw"));
        parkingRadial=status==ShipStatus.DOCKED ? readDirection(tag,"ParkingRadial") : null;
        parkingNormal=status==ShipStatus.DOCKED ? readDirection(tag,"ParkingNormal") : null;
        paidFuel = tag.getDouble("PaidFuel");
        if (!(paidFuel >= 0 && paidFuel < 1)) paidFuel = 0;
        double maxAngular = com.interstellartravel.math.Constants.rotationalMaxAngularSpeed;
        double angular = tag.hasKey("AngularThrottle") ? tag.getDouble("AngularThrottle")
                : maxAngular > 0 ? tag.getDouble("AngularVelocity") / maxAngular : 0;
        if (status == ShipStatus.COASTING) {
            setControlState(tag.getDouble("ThrottleForward"), tag.getDouble("ThrottleVertical"),
                    angular, tag.getDouble("Strafe"), tag.getDouble("AdjustThrottle"));
        } else {
            setControlState(0, 0, 0, 0);
        }
        hull = tag.hasKey("Hull", 10) ? ShipHull.read(tag.getCompoundTag("Hull")) : null;
        rocketStats.readFromNBT(tag);
    }

    private static void writeDirection(NBTTagCompound tag,String key,Guidance.V direction) {
        if (direction==null) {
            tag.removeTag(key+"X");
            tag.removeTag(key+"Y");
            tag.removeTag(key+"Z");
            return;
        }
        tag.setDouble(key+"X",direction.x());
        tag.setDouble(key+"Y",direction.y());
        tag.setDouble(key+"Z",direction.z());
    }

    private static Guidance.V readDirection(NBTTagCompound tag,String key) {
        var v=new Guidance.V(tag.getDouble(key+"X"),tag.getDouble(key+"Y"),tag.getDouble(key+"Z")).unit();
        return v.len()>0 ? v : null;
    }

    private static ShipStatus parseStatus(String name) {
        if (name == null || name.isEmpty()) {
            return ShipStatus.FORMING;
        }
        try {
            return ShipStatus.valueOf(name);
        } catch (IllegalArgumentException ignored) {
            return ShipStatus.FORMING;
        }
    }

    @Override
    public String toString() {
        return "Ship{" + uuid + ", '" + name + "', " + status
                + ", 位置=(" + x + ", " + y + ", " + z + ") Au, 质量=" + getMass() + "}";
    }
}
