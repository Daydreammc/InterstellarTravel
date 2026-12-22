package com.interstellartravel.entity;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.List;
import micdoodle8.mods.galacticraft.api.prefab.entity.EntityTieredRocket;
import micdoodle8.mods.galacticraft.api.entity.IRocketType.EnumRocketType;
import micdoodle8.mods.galacticraft.api.tile.IFuelDock;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidRegistry;
import java.util.UUID;

import com.interstellartravel.InterstellarTravel;
import com.interstellartravel.compat.galacticraft.RocketPads;
import com.interstellartravel.compat.galacticraft.OrbitalLanding;
import com.interstellartravel.world.ModDimensions;
import net.minecraft.entity.player.EntityPlayerMP;
import com.interstellartravel.math.RocketGeometry;
import com.interstellartravel.api.celestial.ICelestialBody;
import com.interstellartravel.api.event.RocketEvent;
import com.interstellartravel.api.rocket.RocketStats;
import com.interstellartravel.core.registry.ModItems;
import com.interstellartravel.item.ItemPackedRocket;
import com.interstellartravel.tile.TileRocketUpgradeStation;
import com.interstellartravel.api.ship.IShip;
import com.interstellartravel.core.celestial.CelestialRegistry;
import com.interstellartravel.core.ship.ShipRegistry;
import com.interstellartravel.math.Constants;
import com.interstellartravel.math.GravityMath;
import com.interstellartravel.math.MassMath;
import com.interstellartravel.math.RocketMath;
import com.interstellartravel.math.RocketState;

import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.datasync.DataParameter;
import net.minecraft.network.datasync.DataSerializers;
import net.minecraft.network.datasync.EntityDataManager;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraftforge.common.MinecraftForge;

/** Modular Galacticraft rocket. The assembly owns performance, geometry and flight checks. */
public class EntityRocket extends EntityTieredRocket {

    /** 火箭阶段（渲染与逻辑分派都看它）。 */
    public enum FlightPhase {
        /** 已放置，等待点火。 */
        READY,
        /** 上升中（文档 6.5）。 */
        ASCENDING,
        /** 已进入停泊轨道（文档 6.6 成功分支）。 */
        ORBIT,
        /** 降落中（文档 6.7）。 */
        DESCENDING,
        /** 已着陆。 */
        LANDED,
        /** 已坠毁。 */
        CRASHED,
        COUNTDOWN
    }

    /** 阶段同步到客户端用（Forge 会随实体追踪自动同步）。 */
    private static final DataParameter<String> SHELL=EntityDataManager.createKey(EntityRocket.class,DataSerializers.STRING);
    private static final DataParameter<Integer> BOOSTERS=EntityDataManager.createKey(EntityRocket.class,DataSerializers.VARINT);
    private static final DataParameter<NBTTagCompound> SEGMENTS =
            EntityDataManager.createKey(EntityRocket.class, DataSerializers.COMPOUND_TAG);
    private static final DataParameter<Integer> FUEL_AMOUNT = EntityDataManager.createKey(EntityRocket.class, DataSerializers.VARINT);
    private static final DataParameter<Integer> TANK_CAPACITY = EntityDataManager.createKey(EntityRocket.class, DataSerializers.VARINT);
    private static final DataParameter<Integer> BODIES = EntityDataManager.createKey(EntityRocket.class, DataSerializers.VARINT);

    public int getBodyCount() { return dataManager.get(BODIES); }

    private void syncBodyCount() {
        int count = Math.max(1, Math.min(com.interstellartravel.tile.TileRocketAssembler.ROWS - 1,
                partCounts.getOrDefault("body", 1)));
        dataManager.set(BODIES, count);
    }

    @Override public void notifyDataManagerChange(DataParameter<?> key) {
        super.notifyDataManagerChange(key);
        if (BODIES.equals(key)) setSize(2.5F, RocketGeometry.height(getBodyCount()));
    }

    public void setSegmentMaterial(int index, String material) {
        if (index < 0 || index >= getBodyCount()) return;
        NBTTagCompound next = dataManager.get(SEGMENTS).copy();
        String key = Integer.toString(index);
        if (material.equals(shellMaterial())) next.removeTag(key);
        else next.setString(key, material);
        dataManager.set(SEGMENTS, next);
    }

    public String segmentMaterial(int index) {
        NBTTagCompound materials = dataManager.get(SEGMENTS);
        String key = Integer.toString(index);
        return materials.hasKey(key, 8) ? materials.getString(key) : shellMaterial();
    }

    public String shellMaterial(){return dataManager.get(SHELL);}
    public void setAssemblyShell(String material) { dataManager.set(SHELL,material); }
    public int getBoosterCount(){return dataManager.get(BOOSTERS);}
    public void setBoosterCount(int count){dataManager.set(BOOSTERS,Math.max(0,Math.min(4,count)));}
    private static final DataParameter<Integer> PHASE =
            EntityDataManager.createKey(EntityRocket.class, DataSerializers.VARINT);

    /** UUID -> 实体 的弱引用表，供网络包 / 渲染器按 UUID 反查。 */
    private static final Map<UUID, java.lang.ref.WeakReference<EntityRocket>> BY_UUID =
            new java.util.concurrent.ConcurrentHashMap<UUID, java.lang.ref.WeakReference<EntityRocket>>();

    /* =====================================================================
     *  字段
     * ===================================================================== */

    /** 主人 UUID（文档 6.8：火箭放置时标记，阶段判定只看主人）。 */
    private UUID ownerId;
    /** 关联的飞船 UUID（文档 4.11：方块 NBT 只用 UUID 标记）。 */
    private UUID shipUuid;

    /** 外壳强度（文档判定逻辑 4.5）。 */
    private double shellStrength = 5000.0D;
    /** 燃料（mB）。 */
    private double fuelMb = Constants.fuelDefaultMax;
    /** 燃料密度（t/mB）。 */
    private double fuelDensity = Constants.fuelDefaultDensity;
    private String fuelFluid = "";
    /** 箭体 + 载荷结构质量（t）。 */
    private double bodyMass = 100_000.0D;
    /** 发动机总推力。 */
    private double engineThrust = Constants.rocketEnginePower;
    /** 助推器总推力。 */
    private double boosterThrust;
    /** 燃料效率 E（文档 6.5 第 7 步的分母）。 */
    private double fuelEfficiency = Constants.thrusterFuelEfficiency;
    /** 尚未抛弃的级数。 */
    private int stagesRemaining = 1;

    /** 数值积分状态（文档 6.5）。 */
    private RocketState rocketState = new RocketState();
    private boolean stateInitialised;

    /** 各级部件数量（渲染拼模型 + 6.10 逐级分离）。 */
    private final Map<String, Integer> partCounts = new LinkedHashMap<String, Integer>();
    /** 每个推进器等级的数量（{@code T1..T5} / {@code HALL}）。 */
    private final Map<String, Integer> thrusterCounts = new LinkedHashMap<String, Integer>();

    /** 目标天体 id（文档 6.11 / 7.1）。 */
    private String targetBodyId;
    /** 起飞所在天体 id。 */
    private String originBodyId;
    /** 所在维度 id。 */
    private String dimensionId;

    private static final int LAUNCH_DURATION_SECONDS = 20;
    private static final DataParameter<Integer> LAUNCH_SECONDS =
            EntityDataManager.createKey(EntityRocket.class, DataSerializers.VARINT);
    private long launchAtTick;
    private EntityPlayer launchPilot;
    private UUID flightPilotId;
    private FlightPhase phase = FlightPhase.READY;
    private boolean damaged;
    private float throttle = 1.0F;

    /** 发射平台坐标（文档 6.4：起飞时自动收起，存入火箭自带存储空间）。 */
    private BlockPos launchPadPos;
    /** 被收起的发射平台物品（惰性初始化，避免在类加载期碰物品注册表）。 */
    private ItemStack storedLaunchPad;
    private boolean launchPadCollected;

    /** 起飞时的地表 Y（block）。 */
    private double surfaceY;
    private double targetX, targetY, targetZ;
    private int lerpTicks;

    @Override
    public void setPositionAndRotationDirect(double x, double y, double z, float yaw, float pitch,
                                             int steps, boolean teleport) {
        if (ticksExisted == 0 || getDistanceSq(x,y,z) > 256) {
            lerpTicks = 0;
            setPosition(x,y,z);
            setRotation(yaw,pitch);
            return;
        }
        targetX = x;
        targetY = y;
        targetZ = z;
        lerpTicks = Math.max(1, Math.min(3, steps));
        setRotation(yaw, pitch);
    }
    /** 停泊轨道高度（block）。 */
    private double orbitY = Constants.rocketOrbitHeight;
    /** 降落目标高度（文档 6.7：降落点处最高方块的上表面）。 */
    private double landingY;
    private boolean temporaryDescent;
    public void setTemporaryDescent(boolean temporary) { temporaryDescent=temporary; }

    private double ablation = 1000;
    private RocketStats installedUpgrades;
    /** 降落已用时间（秒）。 */
    private double descentElapsedSeconds;

    /** 相对起飞星球的速度（block/s，向上为正，文档 12.5）。 */
    private double velocity;

    /** 起飞后经过的 tick 数。 */
    private int age;

    /* =====================================================================
     *  构造
     * ===================================================================== */

    public EntityRocket(World world) {
        super(world);
        rocketType = EnumRocketType.DEFAULT;
        stacks = net.minecraft.util.NonNullList.withSize(getSizeInventory(), ItemStack.EMPTY);
        setFuel(fuelMb);
        setSize(2.5F, RocketGeometry.height(getBodyCount()));
        this.noClip = true; // 位置完全由积分决定，不做方块碰撞
    }

    @Override
    protected void entityInit() {
        super.entityInit();
        dataManager.register(SHELL,"");
        dataManager.register(SEGMENTS,new NBTTagCompound());
        dataManager.register(BOOSTERS,0);
        dataManager.register(BODIES,1);
        dataManager.register(FUEL_AMOUNT,0);
        dataManager.register(TANK_CAPACITY,0);
        dataManager.register(LAUNCH_SECONDS, 0);
        this.dataManager.register(PHASE, Integer.valueOf(FlightPhase.READY.ordinal()));
    }

    /* =====================================================================
     *  getter / setter（客户端渲染器依赖前三个）
     * ===================================================================== */

    /** 关联的飞船 UUID；未关联时返回 {@code null}。 */
    public UUID getShipUuid() {
        return shipUuid;
    }

    public void setShipUuid(UUID shipUuid) {
        this.shipUuid = shipUuid;
    }

    /** 某等级推进器的数量（渲染器按等级拼模型，文档 13.4）。 */
    public int getThrusterCount(String tierId) {
        if (tierId == null) {
            return 0;
        }
        final Integer count = thrusterCounts.get(tierId);
        return count == null ? 0 : count.intValue();
    }

    public void setThrusterCount(String tierId, int count) {
        if (tierId != null) {
            thrusterCounts.put(tierId, Integer.valueOf(Math.max(0, count)));
        }
    }

    public Map<String, Integer> getThrusterCounts() {
        return new LinkedHashMap<String, Integer>(thrusterCounts);
    }

    public float getThrottle() {
        return throttle;
    }

    public void setThrottle(float throttle) {
        this.throttle = Math.max(0.0F, Math.min(1.0F, throttle));
    }

    public UUID getOwnerId() {
        return ownerId;
    }

    /** 标记主人（文档 6.8：放置者永久成为主人）。 */
    public void setOwnerId(UUID ownerId) {
        this.ownerId = ownerId;
    }

    public String getTargetBodyId() {
        return targetBodyId;
    }

    public void setTargetBodyId(String targetBodyId) {
        this.targetBodyId = targetBodyId;
    }

    public String getOriginBodyId() {
        return originBodyId;
    }

    public void setOriginBodyId(String originBodyId) {
        this.originBodyId = originBodyId;
    }

    public FlightPhase getPhase() {
        return phase;
    }

    public boolean isDamaged() {
        return damaged;
    }

    public double getShellStrength() {
        return shellStrength;
    }

    public void setShellStrength(double shellStrength) {
        this.shellStrength = Math.max(0.0D, shellStrength);
    }

    @Override public int getRocketTier() { return 1; }
    @Override public int getPreLaunchWait() { return LAUNCH_DURATION_SECONDS * 20; }
    @Override public float getCameraZoom() { return Math.max(15F, height * 1.5F); }
    @Override public boolean defaultThirdPerson() { return true; }
    @Override public int getFuelTankCapacity() {
        // EntitySpaceshipBase calls this virtual method before our parts have been read.
        if (partCounts == null) return 0;
        return world != null && world.isRemote ? dataManager.get(TANK_CAPACITY) : fuelCapacity();
    }
    @Override public int getMaxFuel() { return getFuelTankCapacity(); }
    @Override public boolean hasValidFuel() { return getFuel() > 0; }
    @Override public int getScaledFuelLevel(int scale) {
        return getMaxFuel() == 0 ? 0 : (int)(getFuel() * scale / getMaxFuel());
    }

    @Override public int addFuel(FluidStack liquid, boolean fill) {
        if (phase != FlightPhase.READY || liquid == null || liquid.amount <= 0
                || !com.interstellartravel.tile.TileFuelTank.isFuel(liquid)) return 0;
        String name = liquid.getFluid().getName();
        if (fuelMb > 0 && !fuelFluid.isEmpty() && !fuelFluid.equals(name)) return 0;
        int accepted = Math.min(liquid.amount, (int)(fuelCapacity() - fuelMb));
        if (fill && accepted > 0) {
            fuelFluid = name;
            fuelDensity = com.interstellartravel.api.fuel.FuelRegistry.INSTANCE.densityOf(name, Constants.fuelDefaultDensity);
            setFuel(fuelMb + accepted);
            stateInitialised = false;
        }
        return accepted;
    }

    @Override public FluidStack removeFuel(int amount) {
        if (phase != FlightPhase.READY || amount <= 0) return null;
        FluidStack drained = fuelTank.drain(amount, true);
        if (drained != null) {
            setFuel(fuelMb - drained.amount);
            stateInitialised = false;
        }
        return drained;
    }

    @Override public boolean isDockValid(IFuelDock dock) {
        return super.isDockValid(dock) || RocketPads.isRocketDock(dock);
    }

    @Override public void landEntity(BlockPos pos) {
        if (world == null || world.isRemote || phase != FlightPhase.READY
                || !pos.equals(launchPadPos) || !RocketPads.aligned(this, pos)
                || RocketPads.occupied(world,pos,this)) return;
        if (world.getTileEntity(pos) instanceof IFuelDock pad && isDockValid(pad)) setPad(pad);
    }

    @Override public List<ItemStack> getItemsDropped(List<ItemStack> drops) {
        drops.add(packedStack());
        return drops;
    }

    @Override public ItemStack getPickedResult(net.minecraft.util.math.RayTraceResult hit) {
        return packedStack();
    }

    // GC's space key and launch controllers must pass the same checks as our packet.
    @Override public void igniteCheckingCooldown() { igniteWithResult(); }
    @Override public boolean igniteWithResult() {
        if (world == null || world.isRemote || phase != FlightPhase.READY) return false;
        for (Entity rider : getPassengers()) {
            if (rider instanceof EntityPlayer player && canPilot(player)) {
                requestLaunch(player);
                return phase == FlightPhase.COUNTDOWN;
            }
        }
        return false;
    }

    private void syncGalacticraftPhase() {
        super.setLaunchPhase(switch (phase) {
            case COUNTDOWN -> EnumLaunchPhase.IGNITED;
            case ASCENDING, ORBIT -> EnumLaunchPhase.LAUNCHED;
            case DESCENDING -> EnumLaunchPhase.LANDING;
            default -> EnumLaunchPhase.UNIGNITED;
        });
        timeUntilLaunch = phase == FlightPhase.COUNTDOWN ? launchSecondsRemaining() * 20 : 0;
    }

    public double getFuel() {
        return world != null && world.isRemote ? dataManager.get(FUEL_AMOUNT) : fuelMb;
    }

    public int fuelCapacity() {
        return (int)Math.min(Integer.MAX_VALUE, (long)partCounts.getOrDefault("tank",1)
                * com.interstellartravel.tile.TileFuelTank.capacityMb());
    }

    public void setFuel(double fuelMb) {
        this.fuelMb = Math.max(0.0D, Math.min(fuelCapacity(),fuelMb));
        dataManager.set(FUEL_AMOUNT,(int)this.fuelMb);
        dataManager.set(TANK_CAPACITY,fuelCapacity());
        fuelTank.setCapacity(fuelCapacity());
        var fluid = FluidRegistry.getFluid(fuelFluid.isEmpty() ? "fuel" : fuelFluid);
        if (fluid == null && fuelFluid.isEmpty()) fluid = FluidRegistry.getFluid("fuelgc");
        fuelTank.setFluid(fluid == null || this.fuelMb < 1 ? null : new FluidStack(fluid,(int)this.fuelMb));
    }

    public double getBodyMass() {
        return bodyMass;
    }

    public void setBodyMass(double bodyMass) {
        this.bodyMass = Math.max(0.0D, bodyMass);
    }

    public double getEngineThrust() {
        return engineThrust;
    }

    public void setEngineThrust(double engineThrust) {
        this.engineThrust = Math.max(0.0D, engineThrust);
    }

    public double getBoosterThrust() {
        return boosterThrust;
    }

    public void setBoosterThrust(double boosterThrust) {
        this.boosterThrust = Math.max(0.0D, boosterThrust);
    }

    public int getStagesRemaining() {
        return stagesRemaining;
    }

    public void setStagesRemaining(int stagesRemaining) {
        this.stagesRemaining = Math.max(1, stagesRemaining);
    }

    /** 各级部件数量表（{@code head} / {@code body} / {@code tank} / {@code engine} / {@code booster}）。 */
    public Map<String, Integer> getPartCounts() {
        return new LinkedHashMap<String, Integer>(partCounts);
    }

    public void setPartCount(String partId, int count) {
        if (partId != null) {
            partCounts.put(partId, Integer.valueOf(Math.max(0, count)));
            if ("body".equals(partId)) syncBodyCount();
            if ("tank".equals(partId)) setFuel(fuelMb);
        }
    }

    public BlockPos getLaunchPadPos() {
        return launchPadPos;
    }

    public void setLaunchPadPos(BlockPos launchPadPos) {
        this.launchPadPos = launchPadPos;
    }

    public RocketState getRocketState() {
        return rocketState;
    }

    /** 当前速度（相对起飞星球，block/s）。 */
    public double getVelocity() {
        return velocity;
    }

    public void setVelocity(double velocity) {
        this.velocity = velocity;
    }

    /** 距地表高度（block）。 */
    public double getHeightAboveSurface() {
        return Math.max(0.0D, posY - surfaceY);
    }

    public double getOrbitHeight() {
        return orbitY;
    }

    public void setOrbitHeight(double orbitY) {
        this.orbitY = Math.max(0.0D, orbitY);
    }

    /** 已收起的发射平台物品（可为 EMPTY）。 */
    public ItemStack getStoredLaunchPad() {
        return storedLaunchPad == null ? ItemStack.EMPTY : storedLaunchPad;
    }

    public void setStoredLaunchPad(ItemStack stack) {
        this.storedLaunchPad = stack;
        this.launchPadCollected = true;
    }

    /** 引擎朝向（渲染用）。 */
    public EnumFacing getFacing() {
        return EnumFacing.UP;
    }

    /* =====================================================================
     *  每 tick
     * ===================================================================== */

    @Override
    public void onUpdate() {
        // Run vanilla bookkeeping once. GC's stock update also launches, moves and opens
        // the galaxy map, which would race the modular rocket's authoritative flight phases.
        super.onEntityUpdate();
        ticks++;
        timeSinceLaunch = getLaunched() ? timeSinceLaunch + 1 : 0;
        if (world == null) {
            return;
        }
        if (world.isRemote) {
            // 客户端位置由实体追踪同步，这里不动
            if (lerpTicks > 0) {
                setPosition(posX + (targetX - posX) / lerpTicks, posY + (targetY - posY) / lerpTicks,
                        posZ + (targetZ - posZ) / lerpTicks);
                lerpTicks--;
            }
            this.phase = parsePhase(this.dataManager.get(PHASE).intValue());
            syncGalacticraftPhase();
            return;
        }
        this.age++;
        if (phase == FlightPhase.COUNTDOWN) {
            tickCountdown();
            return;
        }

        if (phase == FlightPhase.ASCENDING) {
            tickAscending();
            return;
        }
        // A disconnected/dismounted pilot cannot complete the destination menu.
        if (phase == FlightPhase.ORBIT && landingPilot() == null) {
            returnToLaunch();
            return;
        }
        if (phase == FlightPhase.DESCENDING) {
            tickDescending();
        }
    }

    /* =====================================================================
     *  6.4 起飞
     * ===================================================================== */

    /**
     * 起飞判定（文档 6.4 / 判定逻辑 4.1）。
     *
     * <p>顺序很关键：先检查是否损坏，再检查 {@code M × g < 发动机推力}。</p>
     *
     * @return 是否可以起飞
     */
    public boolean tryLiftOff() {
        return !world.isRemote && phase == FlightPhase.COUNTDOWN
                && world.getTotalWorldTime() >= launchAtTick && launchFailure(launchPilot, true) == null;
    }

    // The launch event must only be posted at ignition, never by the countdown's repeated checks.
    private String launchFailure(EntityPlayer pilot, boolean ignite) {
        if (isDead || !canPilot(pilot)) return "pilot";
        if (!RocketPads.aligned(this, launchPadPos)) return "pad";
        if (RocketPads.occupied(world, launchPadPos, this)) return "occupied";
        if (fuelCapacity() <= 0) return "tank";
        if (!(fuelMb > 0)) return "fuel";
        if (!(engineThrust > 0)) return "engine";
        if (!clearAbove()) return "blocked";
        surfaceY = posY;
        originBodyId = OrbitalLanding.launchBody(world);
        stateInitialised = false;
        initRocketState();
        refreshDamageState();
        if (damaged) return ablation <= 0 ? "ablation" : "damage";
        double thrust = (engineThrust + boosterThrust) * thrustMultiplier();
        var launch = new RocketEvent.Launch(this, statsOf(), currentMass(), ModDimensions.isStationWorld(world) ? 0.0 : surfaceGravity(), thrust);
        if (!launch.satisfiesThrustCondition()) return "thrust";
        if (ignite && MinecraftForge.EVENT_BUS.post(launch)) return "cancelled";
        return null;
    }

    /** A completed Galacticraft pad has a landing pad tile at its centre. */
    public static boolean isRocketPad(World world, BlockPos center) {
        return RocketPads.isCenter(world, center);
    }

    private boolean isShell(ItemStack stack) {
        return stack.getItem() == com.interstellartravel.core.registry.ModItems.ROCKET_PART
                && stack.getMetadata() == 1;
    }

    @Override
    public net.minecraft.util.EnumActionResult applyPlayerInteraction(
            net.minecraft.entity.player.EntityPlayer player, net.minecraft.util.math.Vec3d hit,
            net.minecraft.util.EnumHand hand) {
        ItemStack stack = player.getHeldItem(hand);
        if (!isShell(stack)) return net.minecraft.util.EnumActionResult.PASS;
        if (phase != FlightPhase.READY || (getOwnerId() != null && !getOwnerId().equals(player.getUniqueID())))
            return net.minecraft.util.EnumActionResult.FAIL;

        // Hit coordinates are relative to the nozzle. The engine occupies the first block.
        int index = RocketGeometry.sectionAt(hit.y);
        boolean all = player.isSneaking();
        if (!world.isRemote) {
            String material = com.interstellartravel.ShellMaterials.shell(stack);
            String message;
            if (all) {
                dataManager.set(SHELL, material);
                dataManager.set(SEGMENTS, new NBTTagCompound());
                message = "已统一整枚火箭配色";
            } else if (index >= 0 && index < getBodyCount()) {
                setSegmentMaterial(index, material);
                message = "已更新自下而上第 " + (index + 1) + " 段箭体";
            } else {
                message = "请瞄准箭体，潜行右键可统一整船配色";
            }
            player.sendStatusMessage(new net.minecraft.util.text.TextComponentString(message), true);
        }
        return net.minecraft.util.EnumActionResult.SUCCESS;
    }

    private boolean packForUpgrade(net.minecraft.entity.player.EntityPlayer player) {
        if ((phase != FlightPhase.READY && phase != FlightPhase.LANDED) || !getPassengers().isEmpty()
                || isDead || temporaryDescent || (ownerId != null && !ownerId.equals(player.getUniqueID()))) return false;
        if (world.isRemote) return true;

        ItemStack item = packedStack();
        if (player.inventory.addItemStackToInventory(item)) setDead();
        else player.sendStatusMessage(new net.minecraft.util.text.TextComponentTranslation(
                "message.interstellar_travel.rocket_inventory_full"), true);
        return true;
    }

    public ItemStack packedStack() {
        ItemStack item = new ItemStack(ModItems.PACKED_ROCKET);
        NBTTagCompound tag = new NBTTagCompound();
        NBTTagCompound rocket = new NBTTagCompound();
        writeEntityToNBT(rocket);
        tag.setTag(ItemPackedRocket.ROCKET_DATA, rocket);
        RocketStats stats = new RocketStats();
        stats.readFromNBT(statsOf().writeToNBT(new NBTTagCompound()));
        if (stats.ablationDurability() > 0.0D) {
            stats.setRawCounter(com.interstellartravel.api.rocket.RocketStat.ABLATION_LAYER, ablation);
        }
        tag.setTag(TileRocketUpgradeStation.ROCKET_STATS_TAG, stats.writeToNBT(new NBTTagCompound()));
        item.setTagCompound(tag);
        return item;
    }

    public void unpack(ItemStack stack, BlockPos placement, float yaw) {
        readEntityFromNBT(stack.getTagCompound().getCompoundTag(ItemPackedRocket.ROCKET_DATA));
        installedUpgrades = TileRocketUpgradeStation.readStatsFrom(stack);
        phase = FlightPhase.READY;
        temporaryDescent = false;
        flightPilotId = null;
        launchPadPos = placement;
        velocity = 0.0D;
        surfaceY = RocketPads.top(world, placement);
        setLocationAndAngles(placement.getX() + .5D, surfaceY, placement.getZ() + .5D, yaw, 0);
        refreshDamageState();
        syncPhase();
    }

    @Override
    public boolean processInitialInteract(net.minecraft.entity.player.EntityPlayer player, net.minecraft.util.EnumHand hand) {
        if (hand == net.minecraft.util.EnumHand.MAIN_HAND && player.isSneaking()
                && player.getHeldItem(hand).isEmpty()) return packForUpgrade(player);
        if (phase == FlightPhase.LANDED) {
            if (!world.isRemote) launchMessage(player, "repack");
            return true;
        }
        if (phase != FlightPhase.READY || isShell(player.getHeldItem(hand))) return false;
        var heldFuel=net.minecraftforge.fluids.FluidUtil.getFluidContained(player.getHeldItem(hand));
        if (heldFuel != null) {
            if (!world.isRemote) {
                if (ownerId != null && !ownerId.equals(player.getUniqueID())) launchMessage(player, "owner");
                else if (!com.interstellartravel.tile.TileFuelTank.isFuel(heldFuel)) launchMessage(player, "wrongfuel");
                else refuel(player,hand,heldFuel);
            }
            return true;
        }
        if (world.isRemote) return true;
        if (!player.startRiding(this)) launchMessage(player, "seat");
        else if (fuelCapacity() <= 0) launchMessage(player, "tank");
        else if (fuelMb <= 0) launchMessage(player, "fuel");
        return true;
    }

    private void refuel(net.minecraft.entity.player.EntityPlayer player, net.minecraft.util.EnumHand hand,
                        net.minecraftforge.fluids.FluidStack supplied) {
        String name=supplied.getFluid().getName();
        if (fuelCapacity() <= 0) { launchMessage(player, "tank"); return; }
        if (fuelMb>0 && !fuelFluid.isEmpty() && !fuelFluid.equals(name)) { launchMessage(player, "mixed"); return; }
        if (fuelMb >= fuelCapacity()) { launchMessage(player, "full"); return; }
        var receiver=new net.minecraftforge.fluids.FluidTank(supplied.getFluid(),(int)fuelMb,fuelCapacity()) {
            @Override public boolean canFillFluidType(net.minecraftforge.fluids.FluidStack resource) {
                return com.interstellartravel.tile.TileFuelTank.isFuel(resource) && super.canFillFluidType(resource);
            }
        };
        receiver.setCanDrain(false);
        if (net.minecraftforge.fluids.FluidUtil.interactWithFluidHandler(player,hand,receiver)) {
            fuelFluid=name;
            setFuel(receiver.getFluidAmount());
            fuelDensity=com.interstellartravel.api.fuel.FuelRegistry.INSTANCE.densityOf(name,Constants.fuelDefaultDensity);
            stateInitialised=false;
            player.sendStatusMessage(new net.minecraft.util.text.TextComponentTranslation(
                    "message.interstellar_travel.fuel_tank", (int)fuelMb, fuelCapacity()), true);
        } else launchMessage(player, "transfer");
    }

    @Override
    public double getMountedYOffset() {
        return RocketGeometry.cockpitEyes(getBodyCount()) - 1.62;
    }

    @Override
    public void updatePassenger(Entity passenger) {
        if (isPassenger(passenger)) {
            passenger.setPosition(posX, posY + RocketGeometry.cockpitEyes(getBodyCount()) - passenger.getEyeHeight(), posZ);
        }
    }

    @Override
    protected boolean canFitPassenger(Entity passenger) {
        return getPassengers().size() < 3;
    }

    public int launchSecondsRemaining() {
        return dataManager.get(LAUNCH_SECONDS);
    }

    private boolean canPilot(EntityPlayer player) {
        return player != null && player.isEntityAlive() && player.world == world
                && player.getRidingEntity() == this && (ownerId == null || ownerId.equals(player.getUniqueID()));
    }

    private boolean clearAbove() {
        BlockPos pos = getPosition();
        for (int y = pos.getY() + 1; y < world.getHeight(); y++) {
            if (!world.isAirBlock(new BlockPos(pos.getX(), y, pos.getZ()))) return false;
        }
        return true;
    }

    public static void launchMessage(EntityPlayer player, String key, Object... args) {
        player.sendStatusMessage(new net.minecraft.util.text.TextComponentTranslation(
                "message.interstellar_travel.launch." + key, args), true);
    }

    private void reportFailure(EntityPlayer player, String reason) {
        if (player == null || !player.isEntityAlive()) return;
        if ("thrust".equals(reason)) {
            launchMessage(player, reason, Math.round((engineThrust + boosterThrust) * thrustMultiplier()),
                    Math.round(currentMass() * surfaceGravity()));
        } else launchMessage(player, reason);
    }

    public void requestLaunch(EntityPlayer player) {
        if (world.isRemote || player == null) return;
        if (ownerId != null && !ownerId.equals(player.getUniqueID())) {
            launchMessage(player, "owner");
            return;
        }
        if (phase == FlightPhase.COUNTDOWN) {
            launchMessage(player, "countdown", launchSecondsRemaining());
            return;
        }
        if (phase != FlightPhase.READY) {
            launchMessage(player, phase == FlightPhase.LANDED ? "pad" : "phase");
            return;
        }
        String failure = launchFailure(player, false);
        if (failure != null) {
            reportFailure(player, failure);
            return;
        }
        launchPilot = player;
        launchAtTick = world.getTotalWorldTime() + LAUNCH_DURATION_SECONDS * 20L;
        phase = FlightPhase.COUNTDOWN;
        dataManager.set(LAUNCH_SECONDS, LAUNCH_DURATION_SECONDS);
        syncPhase();
    }

    private void tickCountdown() {
        long remaining = Math.max(0L, launchAtTick - world.getTotalWorldTime());
        int seconds = (int)((remaining + 19L) / 20L);
        timeUntilLaunch = (int)remaining;
        String failure = null;
        if (!canPilot(launchPilot)) failure = "pilot";
        else if (!RocketPads.aligned(this, launchPadPos)) failure = "pad";
        else if (fuelMb <= 0) failure = "fuel";
        else if (remaining == 0) failure = launchFailure(launchPilot, true);
        else if (seconds != launchSecondsRemaining()) {
            if (!clearAbove()) failure = "blocked";
            else dataManager.set(LAUNCH_SECONDS, seconds);
        }
        if (failure != null) {
            reportFailure(launchPilot, failure);
            phase = FlightPhase.READY;
        } else if (remaining > 0) return;
        else {
            flightPilotId = launchPilot.getUniqueID();
            setPad(null);
            phase = FlightPhase.ASCENDING;
        }
        syncPhase();
        if (phase == FlightPhase.ASCENDING) onLaunch();
    }

    @Override public void onLaunch() {
        // Notify GC addons without collecting the launch pad or creating a second return rocket.
        if (phase == FlightPhase.ASCENDING && !world.isRemote)
            MinecraftForge.EVENT_BUS.post(new RocketLaunchEvent(this));
    }

    private void tickAscending() {
        double ceiling = surfaceY + Constants.rocketOrbitHeight;
        setPosition(posX, Math.min(ceiling, posY + 1), posZ);
        if (posY >= ceiling) onReachAtmosphere();
    }

    @Override public void onReachAtmosphere() {
        if (world == null || world.isRemote || phase != FlightPhase.ASCENDING
                || posY < surfaceY + Constants.rocketOrbitHeight) return;
        // A station already shares its host body's parking orbit.
        if (ModDimensions.isStationWorld(world)) {
            enterOrbit();
            return;
        }
        initRocketState();
        double thrust = (engineThrust + boosterThrust) * thrustMultiplier();
        double cost = engineThrust * Constants.engineEnergyPerImpulse + boosterThrust * Constants.boosterEnergyPerImpulse;
        var result = com.interstellartravel.math.Ascent.simulate(planetMass(), planetRadius(),
                bodyMass, fuelDensity, fuelMb, Constants.rocketFuelEnergyPerMb, thrust, cost);
        setFuel(result.fuel());
        rocketState.fuelMb = fuelMb;
        if (result.arrived()) handleOrbitArrival(result.speed());
        else {
            for (Entity passenger : getPassengers())
                if (passenger instanceof EntityPlayer player) launchMessage(player, "orbit");
            crash("Orbit failed");
        }
    }

    private void handleOrbitArrival(double relativeSpeed) {
        final double planetMass = planetMass();
        final double planetRadius = planetRadius();
        final boolean success =
                RocketMath.evaluateOrbitArrival(relativeSpeed, planetMass, planetRadius)
                        == RocketMath.OrbitOutcome.REACHED_SPACE;

        final RocketEvent.OrbitArrival event = new RocketEvent.OrbitArrival(
                this, relativeSpeed, planetMass, planetRadius, success);
        final boolean cancelled = MinecraftForge.EVENT_BUS.post(event);
        final boolean finalSuccess = !cancelled && event.isSuccess();

        if (finalSuccess) enterOrbit();
        else crash("火箭未能达到停泊轨道速度，在起飞位置爆炸");
    }

    private void enterOrbit() {
        phase = FlightPhase.ORBIT;
        velocity = 0;
        syncPhase();
        EntityPlayerMP pilot = landingPilot();
        if (pilot != null) OrbitalLanding.openRocket(pilot, this);
        else returnToLaunch();
    }

    public EntityPlayerMP landingPilot() {
        if (isDead || phase != FlightPhase.ORBIT) return null;
        for (Entity rider : getPassengers())
            if (rider instanceof EntityPlayerMP pilot && pilot.getUniqueID().equals(flightPilotId)
                    && canPilot(pilot)) return pilot;
        return null;
    }

    public boolean landOnPlanet(EntityPlayerMP pilot, String target) {
        if (pilot == null || landingPilot() != pilot || !ModDimensions.isStationWorld(world)
                || originBodyId == null || (target != null && !target.isBlank() && !originBodyId.equals(target)))
            return false;
        return com.interstellartravel.compat.galacticraft.StationFlight.landOnBody(pilot, this, originBodyId);
    }

    public void parkAfterTransfer() {
        BlockPos foot = new BlockPos(posX, posY - .001, posZ);
        launchPadPos = RocketPads.isCenter(world, foot) ? foot : null;
        if (launchPadPos != null) setPosition(foot.getX() + .5, RocketPads.top(world, foot), foot.getZ() + .5);
        phase = launchPadPos != null ? FlightPhase.READY : FlightPhase.LANDED;
        temporaryDescent = false;
        surfaceY = posY;
        landingY = posY;
        velocity = 0.0D;
        motionX = motionY = motionZ = 0.0D;
        syncPhase();
    }

    public void returnToLaunch() {
        if (phase == FlightPhase.ORBIT) beginDescent(surfaceY);
    }

    public void beginDescent(double targetY) {
        initRocketState();
        this.phase = FlightPhase.DESCENDING;
        this.landingY = Math.max(0.0D, targetY);
        this.descentElapsedSeconds = 0.0D;
        this.orbitY = landingY + 256;
        syncPhase();
    }

    private void tickDescending() {
        descentElapsedSeconds += RocketMath.TICK_SECONDS;
        double remaining = Math.max(0, 16 - descentElapsedSeconds);
        velocity = -2 * remaining;
        setPosition(posX, landingY + remaining * remaining, posZ);
        if (remaining <= 0) {
            completeLanding();
        }
    }

    /** 着陆完成（文档 6.7 最后一步：判定火箭是否损坏）。 */
    private void completeLanding() {
        ablation = Math.max(0, ablation - 10 * planetPressure());
        this.phase = FlightPhase.LANDED;
        this.velocity = 0.0D;
        this.setPosition(posX, landingY, posZ);
        refreshDamageState();

        final RocketEvent.Landing event = new RocketEvent.Landing(this,
                (int) Math.floor(posX), (int) Math.floor(landingY), (int) Math.floor(posZ));
        MinecraftForge.EVENT_BUS.post(event);
        if (event.getX() != (int)Math.floor(posX) || event.getY() != (int)Math.floor(landingY)
                || event.getZ() != (int)Math.floor(posZ))
            setPosition(event.getX() + .5, event.getY(), event.getZ() + .5);
        if (!temporaryDescent) parkAfterTransfer();
        if (temporaryDescent) {
            for (Entity rider : new java.util.ArrayList<>(getPassengers())) rider.dismountRidingEntity();
            setDead();
            return;
        }

        if (damaged && InterstellarTravel.logger != null) {
            // 降落后判定损坏 -> 由后续逻辑处理坠毁（文档判定逻辑 4.5）
            InterstellarTravel.logger.info("火箭着陆后判定为损坏，位置 ({}, {}, {})",
                    event.getX(), event.getY(), event.getZ());
        }
        syncPhase();
    }

    /* =====================================================================
     *  损坏判定（判定逻辑 4.5）
     * ===================================================================== */

    /** 重新计算损坏状态，并发出 {@link RocketEvent.DamageCheck}。 */
    public void refreshDamageState() {
        final double mass = currentMass();
        final double gravity = surfaceGravity();
        final double pressure = planetPressure();
        // 烧蚀层剩余耐久会削弱实际外壳强度（文档 9.13 / 10.17）
        final double effectiveShell = shellStrength * ablationFactor();
        final boolean result = ablation <= 0 || RocketMath.isDamaged(effectiveShell, mass, gravity, pressure);

        final RocketEvent.DamageCheck event = new RocketEvent.DamageCheck(
                this, effectiveShell, mass, gravity, pressure, result);
        final boolean cancelled = MinecraftForge.EVENT_BUS.post(event);
        // 取消事件即视为「不损坏」（见 RocketEvent.DamageCheck 的文档注释）
        this.damaged = !cancelled && event.isDamaged();
    }

    /* =====================================================================
     *  坠毁（文档 6.9）
     * ===================================================================== */

    private void crash(String reason) {
        setPosition(posX, surfaceY, posZ);
        this.phase = FlightPhase.CRASHED;
        this.setDead();
        syncPhase();
        if (InterstellarTravel.logger != null) {
            InterstellarTravel.logger.info("火箭坠毁：{}（位置 {} {} {}）", reason, posX, posY, posZ);
        }
        // TODO(星系): 爆炸威力应用 ExplosionMath + 星系的爆炸工具；
        //             未解锁星球着陆的坠毁点固定为 X=0, Z=0, Y=地表
        //             （RocketMath.CRASH_X / RocketMath.CRASH_Z）。
    }

    /* =====================================================================
     *  物理辅助
     * ===================================================================== */

    private void initRocketState() {
        if (stateInitialised) {
            return;
        }
        stateInitialised = true;
        if (surfaceY <= 0.0D) {
            surfaceY = posY;
        }
        rocketState = new RocketState(bodyMass, fuelDensity, planetMass(), planetRadius(),
                engineThrust, boosterThrust, fuelMb);
        rocketState.fuelEfficiency = fuelEfficiency;
        rocketState.stagesRemaining = stagesRemaining;
    }

    /** 当前总质量 {@code M = M_body + ρ × F}（文档 6.5 第 1 步）。 */
    public double currentMass() {
        return MassMath.totalMass(bodyMass, (long) Math.max(0.0D, fuelMb), fuelDensity);
    }

    /** 所在星球的质量；没有天体信息时用地球（文档 3.2）。 */
    private double planetMass() {
        final ICelestialBody body = originBodyId == null ? null
                : CelestialRegistry.INSTANCE.get(originBodyId);
        return body == null ? Constants.EARTH_MASS : body.getMass();
    }

    /** 所在星球的半径（au）。 */
    private double planetRadius() {
        final ICelestialBody body = originBodyId == null ? null
                : CelestialRegistry.INSTANCE.get(originBodyId);
        return body == null ? Constants.EARTH_RADIUS : body.getRadius();
    }

    /** 所在星球的气压（用于损坏判定）。 */
    private double planetPressure() {
        final ICelestialBody body = originBodyId == null ? null
                : CelestialRegistry.INSTANCE.get(originBodyId);
        return body == null ? 0.0D : body.getPressure();
    }

    /** 当前高度处的重力（文档 3.3 / 6.5 第 3 步）。 */
    private double surfaceGravity() {
        return GravityMath.surfaceGravity(planetMass(), planetRadius());
    }

    private double thrustMultiplier() {
        return installedUpgrades == null ? 1.0D
                : 1.0D + installedUpgrades.getValue(com.interstellartravel.api.rocket.RocketStat.THRUST_BONUS);
    }

    private RocketStats statsOf() {
        if (installedUpgrades != null) return installedUpgrades;
        if (shipUuid != null) {
            final IShip ship = ShipRegistry.INSTANCE.get(shipUuid);
            if (ship != null) {
                return ship.getRocketStats();
            }
        }
        return new RocketStats();
    }

    /**
     * 烧蚀层系数（文档 9.13 / 10.17：碳—碳复合烧蚀层可恢复火箭的烧蚀层耐久）。
     *
     * <p>设定文档没有给出「烧蚀层数值 → 外壳强度」的换算公式，这里采用最保守的约定：
     * 烧蚀层计数为 0 时不提供任何额外强度（系数 1.0），有计数时每 1 点提供 1% 强度，
     * 上限 2.0 倍。真正的换算表应由火箭强化台（别人写的）通过
     * {@code RocketStat.ABLATION_LAYER} 的数值语义统一决定。</p>
     */
    private double ablationFactor() {
        final double durability = installedUpgrades == null ? statsOf().ablationDurability()
                : Math.min(installedUpgrades.ablationDurability(), ablation);
        if (durability <= 0.0D) {
            return 1.0D;
        }
        return Math.min(2.0D, 1.0D + durability * 0.01D);
    }

    /* =====================================================================
     *  同步 / 注册表
     * ===================================================================== */

    private void syncPhase() {
        syncGalacticraftPhase();
        if (world != null && !world.isRemote) {
            if (phase != FlightPhase.COUNTDOWN) {
                launchPilot = null;
                launchAtTick = 0L;
                dataManager.set(LAUNCH_SECONDS, 0);
            }
            this.dataManager.set(PHASE, Integer.valueOf(phase.ordinal()));
        }
    }

    /** 按 UUID 找火箭（客户端渲染 / 网络包使用）。 */
    @Override public void onAddedToWorld() {
        super.onAddedToWorld();
        BY_UUID.put(getUniqueID(), new java.lang.ref.WeakReference<>(this));
    }

    @Override public void onRemovedFromWorld() {
        BY_UUID.computeIfPresent(getUniqueID(), (id, ref) -> ref.get() == this ? null : ref);
        super.onRemovedFromWorld();
    }

    public static EntityRocket getByUuid(UUID uuid) {
        if (uuid == null) {
            return null;
        }
        final java.lang.ref.WeakReference<EntityRocket> ref = BY_UUID.get(uuid);
        final EntityRocket rocket = ref == null ? null : ref.get();
        if (rocket == null) {
            BY_UUID.remove(uuid);
        }
        return rocket;
    }

    /** 应用一次服务端同步（由 {@code PacketRocketUpdate} 调用）。 */
    public void applyClientUpdate(double height, double velocity, double fuel, boolean damaged,
                                  int stagesRemaining, float throttle, String targetBodyId,
                                  Map<String, Integer> counts) {
        this.velocity = velocity;
        this.fuelMb = fuel;
        dataManager.set(FUEL_AMOUNT,(int)fuel);
        this.damaged = damaged;
        this.stagesRemaining = stagesRemaining;
        this.throttle = throttle;
        this.targetBodyId = targetBodyId;
        if (counts != null) {
            this.thrusterCounts.clear();
            this.thrusterCounts.putAll(counts);
        }
        // Only the entity tracker owns world coordinates. Height is relative to the launch site.
    }

    /* =====================================================================
     *  NBT
     * ===================================================================== */

    @Override
    protected void readEntityFromNBT(NBTTagCompound compound) {
        if (compound.hasKey("launchPhase")) super.readEntityFromNBT(compound);
        if (compound.hasKey(TileRocketUpgradeStation.ROCKET_STATS_TAG, 10)) {
            installedUpgrades = new RocketStats();
            installedUpgrades.readFromNBT(compound.getCompoundTag(TileRocketUpgradeStation.ROCKET_STATS_TAG));
        }
        if (compound.hasKey("Owner")) {
            try {
                ownerId = UUID.fromString(compound.getString("Owner"));
            } catch (IllegalArgumentException ignored) {
                ownerId = null;
            }
        }
        if (compound.hasKey("ShipUuid")) {
            try {
                shipUuid = UUID.fromString(compound.getString("ShipUuid"));
            } catch (IllegalArgumentException ignored) {
                shipUuid = null;
            }
        }
        shellStrength = compound.getDouble("ShellStrength");
        fuelMb = compound.getDouble("Fuel");
        fuelFluid=compound.getString("FuelFluid");
        fuelDensity = compound.hasKey("FuelDensity")
                ? compound.getDouble("FuelDensity") : Constants.fuelDefaultDensity;
        ablation = compound.hasKey("Ablation") ? compound.getDouble("Ablation") : 1000;
        dataManager.set(SHELL,compound.getString("ShellMaterial"));
        dataManager.set(SEGMENTS,compound.getCompoundTag("HullMaterials").copy());
        setBoosterCount(compound.getInteger("BoosterCount"));
        bodyMass = compound.getDouble("BodyMass");
        engineThrust = compound.hasKey("EngineThrust")
                ? compound.getDouble("EngineThrust") : Constants.rocketEnginePower;
        boosterThrust = compound.getDouble("BoosterThrust");
        fuelEfficiency = compound.hasKey("FuelEfficiency")
                ? compound.getDouble("FuelEfficiency") : Constants.thrusterFuelEfficiency;
        stagesRemaining = Math.max(1, compound.getInteger("Stages"));
        targetBodyId = compound.hasKey("Target") ? compound.getString("Target") : null;
        originBodyId = compound.hasKey("Origin") ? compound.getString("Origin") : null;
        dimensionId = compound.hasKey("DimensionId") ? compound.getString("DimensionId") : null;
        surfaceY = compound.getDouble("SurfaceY");
        orbitY = compound.hasKey("OrbitY")
                ? compound.getDouble("OrbitY") : Constants.rocketOrbitHeight;
        landingY = compound.getDouble("LandingY");
        temporaryDescent=compound.getBoolean("TemporaryDescent");
        damaged = compound.getBoolean("Damaged");
        throttle = compound.hasKey("Throttle") ? compound.getFloat("Throttle") : 1.0F;
        launchPadCollected = compound.getBoolean("LaunchPadCollected");
        if (compound.hasKey("LaunchPadX")) {
            launchPadPos = new BlockPos(compound.getInteger("LaunchPadX"),
                    compound.getInteger("LaunchPadY"), compound.getInteger("LaunchPadZ"));
        }
        if (compound.hasKey("StoredLaunchPad")) {
            storedLaunchPad = new ItemStack(compound.getCompoundTag("StoredLaunchPad"));
        }
        phase = parsePhase(compound.getInteger("Phase"));
        if (phase == FlightPhase.COUNTDOWN) phase = FlightPhase.READY;
        flightPilotId = compound.hasUniqueId("FlightPilot") ? compound.getUniqueId("FlightPilot") : null;
        if (compound.hasKey("Velocity")) {
            velocity = compound.getDouble("Velocity");
        }

        thrusterCounts.clear();
        final NBTTagCompound counts = compound.getCompoundTag("Thrusters");
        for (String key : counts.getKeySet()) {
            thrusterCounts.put(key, Integer.valueOf(counts.getInteger(key)));
        }
        partCounts.clear();
        final NBTTagCompound parts = compound.getCompoundTag("Parts");
        for (String key : parts.getKeySet()) {
            partCounts.put(key, Integer.valueOf(parts.getInteger(key)));
        }
        syncBodyCount();
        setFuel(fuelMb);
        stateInitialised = false;
        syncPhase();
    }

    @Override
    protected void writeEntityToNBT(NBTTagCompound compound) {
        if (world != null && !world.isRemote) super.writeEntityToNBT(compound);
        if (installedUpgrades != null) {
            compound.setTag(TileRocketUpgradeStation.ROCKET_STATS_TAG,
                    installedUpgrades.writeToNBT(new NBTTagCompound()));
        }
        if (ownerId != null) {
            compound.setString("Owner", ownerId.toString());
        }
        if (shipUuid != null) {
            compound.setString("ShipUuid", shipUuid.toString());
        }
        compound.setDouble("ShellStrength", shellStrength);
        compound.setDouble("Fuel", fuelMb);
        compound.setDouble("FuelDensity", fuelDensity);
        compound.setString("FuelFluid",fuelFluid);
        compound.setDouble("Ablation", ablation);
        compound.setString("ShellMaterial",shellMaterial());
        compound.setTag("HullMaterials",dataManager.get(SEGMENTS).copy());
        compound.setInteger("BoosterCount",getBoosterCount());
        compound.setDouble("BodyMass", bodyMass);
        compound.setDouble("EngineThrust", engineThrust);
        compound.setDouble("BoosterThrust", boosterThrust);
        compound.setDouble("FuelEfficiency", fuelEfficiency);
        compound.setInteger("Stages", stagesRemaining);
        if (targetBodyId != null) {
            compound.setString("Target", targetBodyId);
        }
        if (originBodyId != null) {
            compound.setString("Origin", originBodyId);
        }
        if (dimensionId != null) {
            compound.setString("DimensionId", dimensionId);
        }
        compound.setDouble("SurfaceY", surfaceY);
        compound.setDouble("OrbitY", orbitY);
        compound.setDouble("LandingY", landingY);
        compound.setBoolean("TemporaryDescent",temporaryDescent);
        compound.setBoolean("Damaged", damaged);
        compound.setFloat("Throttle", throttle);
        compound.setDouble("Velocity", velocity);
        compound.setBoolean("LaunchPadCollected", launchPadCollected);
        if (launchPadPos != null) {
            compound.setInteger("LaunchPadX", launchPadPos.getX());
            compound.setInteger("LaunchPadY", launchPadPos.getY());
            compound.setInteger("LaunchPadZ", launchPadPos.getZ());
        }
        if (storedLaunchPad != null && !storedLaunchPad.isEmpty()) {
            compound.setTag("StoredLaunchPad", storedLaunchPad.serializeNBT());
        }
        // A launch needs a live pilot and a fresh request after a reload.
        if (flightPilotId != null && (phase == FlightPhase.ASCENDING || phase == FlightPhase.ORBIT))
            compound.setUniqueId("FlightPilot", flightPilotId);
        compound.setInteger("Phase", (phase == FlightPhase.COUNTDOWN ? FlightPhase.READY : phase).ordinal());

        final NBTTagCompound counts = new NBTTagCompound();
        for (Map.Entry<String, Integer> e : thrusterCounts.entrySet()) {
            counts.setInteger(e.getKey(), e.getValue().intValue());
        }
        compound.setTag("Thrusters", counts);

        final NBTTagCompound parts = new NBTTagCompound();
        for (Map.Entry<String, Integer> e : partCounts.entrySet()) {
            parts.setInteger(e.getKey(), e.getValue().intValue());
        }
        compound.setTag("Parts", parts);
    }

    private static FlightPhase parsePhase(int ordinal) {
        final FlightPhase[] values = FlightPhase.values();
        if (ordinal < 0 || ordinal >= values.length) {
            return FlightPhase.READY;
        }
        return values[ordinal];
    }

    /* =====================================================================
     *  杂项
     * ===================================================================== */

    @Override
    public boolean canBeCollidedWith() {
        return !isDead;
    }

    /** 不受原版重力影响（位置由积分决定）。 */
    @Override
    public boolean hasNoGravity() {
        return true;
    }

    @Override
    public boolean shouldRiderSit() {
        return false;
    }

    /** 玩家右键火箭：登记主人（文档 6.8）。 */
    public boolean claimBy(EntityPlayer player) {
        if (player == null) {
            return false;
        }
        if (ownerId == null) {
            ownerId = player.getUniqueID();
            return true;
        }
        return ownerId.equals(player.getUniqueID());
    }

    @Override
    public String toString() {
        return "EntityRocket{" + getUniqueID() + ", " + phase + ", 高度=" + getHeightAboveSurface()
                + ", 燃料=" + fuelMb + ", 损坏=" + damaged + "}";
    }
}
