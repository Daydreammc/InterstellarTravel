package com.interstellartravel.core.celestial;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.interstellartravel.InterstellarTravel;
import com.interstellartravel.api.celestial.CelestialBody;
import com.interstellartravel.api.celestial.CelestialType;
import com.interstellartravel.api.celestial.ICelestialBody;
import com.interstellartravel.api.celestial.ICelestialBodyRegistry;
import com.interstellartravel.api.celestial.IStarSystem;
import com.interstellartravel.api.event.CelestialEvent;
import com.interstellartravel.core.data.CelestialDataIO;
import com.interstellartravel.math.OrbitMath;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraftforge.common.MinecraftForge;

/**
 * 天体注册表（设定文档 3. 天体系统 / 12.2 天体轨道物理 / 5.1 星球解锁 / 7.2 时间限制）。
 *
 * <p>职责：</p>
 * <ol>
 *   <li>登记内置的默认恒星系（太阳系）与天体，并对外开放
 *       {@link ICelestialBodyRegistry} 接口给星系兼容层注入数据；</li>
 *   <li>每 tick 推进椭圆轨道（文档 12.2）；</li>
 *   <li>回答「离我最近的天体是谁」「我在哪个恒星系里」「这个玩家能看到哪些天体」；</li>
 *   <li>把天体的运行期位置落盘 / 读回。</li>
 * </ol>
 *
 * <h2>关于内置默认数值</h2>
 * <p>文档 3.2 / 3.3 给出的权威数值只有：地球质量 32、半径 1.0、表面重力 32，
 * 以及太阳质量 20000、半径 30（由本次实现要求指定）。其余轨道与环境数值
 * （半长轴、焦距、气压、材质路径、GameStage 名等）<b>都是示例值</b>，
 * 目的是让模组开箱即用；它们会被下面两类来源覆盖：</p>
 * <ul>
 *   <li>星系兼容层通过 {@link #register(ICelestialBody)} / {@link #unregister(String)}
 *       写入真实星球数据；</li>
 *   <li>调用方通过 {@link ICelestialBodyRegistry} 拿到天体后自行调整（材质 / 阶段等）。</li>
 * </ul>
 * <p>想要彻底换一套内置内容，只需改 {@link #registerBuiltinSolarSystem()}。</p>
 */
public class CelestialRegistry implements ICelestialBodyRegistry {

    /** 全局单例。{@code InterstellarTravel} 与 {@code CommonEventHandler} 都引用它。 */
    public static final CelestialRegistry INSTANCE = new CelestialRegistry();

    /** 内置恒星系 id。 */
    public static final String DEFAULT_STAR_SYSTEM_ID = "interstellar_travel:default";

    /* =====================================================================
     *  内置天体 id（其它类需要按 id 找天体时引用这些常量）
     * ===================================================================== */

    public static final String SUN_ID = "interstellar_travel:sun";
    public static final String EARTH_ID = "interstellar_travel:earth";
    public static final String MOON_ID = "interstellar_travel:moon";
    public static final String ASTEROID_BELT_ID = "interstellar_travel:asteroid_belt";
    public static final String NEBULA_ID = "interstellar_travel:nebula";

    /** 主世界维度 id，地球停在这里（文档 8. 维度系统）。 */
    public static final String OVERWORLD_DIMENSION = "overworld";

    /* =====================================================================
     *  状态
     * ===================================================================== */

    private final Map<String, ICelestialBody> bodiesById = new LinkedHashMap<String, ICelestialBody>();
    private final Map<String, IStarSystem> starSystemsById = new LinkedHashMap<String, IStarSystem>();

    /** 轨道推进状态：body id -> 平近点角（弧度）。不进 ICelestialBody 接口。 */
    private final Map<String, Double> meanAnomalyByBody = new LinkedHashMap<String, Double>();
    /** 轨道推进状态：body id -> 每 tick 的平近点角增量。 */
    private final Map<String, Double> meanMotionPerTick = new LinkedHashMap<String, Double>();
    /** 本 tick 已经算过位置的天体，避免同一父级被重复推进。 */
    private final Map<String, Long> positionTickStamp = new LinkedHashMap<String, Long>();

    /** 轨道推进累计时间（tick），落盘用。 */
    private long orbitWorldTime;

    private boolean initialised;
    private boolean frozen;

    protected CelestialRegistry() {}

    /* =====================================================================
     *  初始化
     * ===================================================================== */

    /**
     * 注册内置的默认恒星系（太阳系）。
     *
     * <p>由 {@code InterstellarTravel.preInit} 调用；重复调用是安全的
     * （第二次开始不会再写入内置天体）。</p>
     */
    public void init() {
        if (initialised) {
            return;
        }
        initialised = true;
        registerBuiltinSolarSystem();
        if (InterstellarTravel.logger != null) {
            InterstellarTravel.logger.info("已注册内置恒星系与 {} 个天体", bodiesById.size());
        }
    }

    private void registerBuiltinSolarSystem() {
        // ---- 恒星：太阳（质量 20000、半径 30，由本次实现要求指定）----
        final CelestialBody sun = CelestialBody
                .builder(SUN_ID, "太阳", CelestialType.STAR)
                .mass(1000000.0D)
                .radius(109.0D)
                .position(0.0D, 0.0D, 0.0D)
                .dimension("interstellar_travel:star")
                .texture("galacticraftcore:textures/gui/celestialbodies/sun.png")
                .starSystem(DEFAULT_STAR_SYSTEM_ID)
                .build();
        registerOrReplace(sun);

        // 恒星系边界：文档未直接给出，取中心恒星的引力范围 10 × √M
        // （与 3.1「小行星群在引力范围内、星云在引力范围外」的划分自洽）
        final StarSystem solarSystem = StarSystem
                .builder(DEFAULT_STAR_SYSTEM_ID, "太阳系", SUN_ID)
                .center(0.0D, 0.0D, 0.0D)
                .boundaryRadius(sun.getGravityRange())
                .dimensionPrefix("interstellar_travel:system_default")
                .build();
        registerStarSystem(solarSystem);

        // ---- 行星：地球（文档 3.2：质量 32、半径 1.0、表面重力 32）----
        //     半长轴 1.0 Au、焦距 0.05（示例值，可由兼容层覆盖）
        final CelestialBody earth = CelestialBody
                .builder(EARTH_ID, "地球", CelestialType.PLANET)
                .mass(32.0D)
                .radius(1.0D)
                .parent(SUN_ID)
                .orbit(22744.0 / 1024, 0, 1)
                .dimension(OVERWORLD_DIMENSION)
                .gameStage("stage_earth")
                .texture("galacticraftcore:textures/gui/celestialbodies/earth.png")
                .pressure(1.0D)
                .starSystem(DEFAULT_STAR_SYSTEM_ID)
                .build();
        registerOrReplace(earth);
        registerOrReplace(CelestialBody.builder("interstellar_travel:mercury", "水星", CelestialType.PLANET)
                .texture("galacticraftcore:textures/gui/celestialbodies/mercury.png")
                .parent(SUN_ID).mass(1.76).radius(0.382).pressure(0)
                .orbit(8873.0 / 1024, 0, 1).gameStage("stage_mercury")
                .starSystem(DEFAULT_STAR_SYSTEM_ID).build());
        registerOrReplace(CelestialBody.builder("interstellar_travel:venus", "金星", CelestialType.PLANET)
                .texture("galacticraftcore:textures/gui/celestialbodies/venus.png")
                .parent(SUN_ID).mass(26.08).radius(0.95).pressure(90)
                .orbit(16376.0 / 1024, 0, 1).gameStage("stage_venus")
                .starSystem(DEFAULT_STAR_SYSTEM_ID).build());
        registerOrReplace(CelestialBody.builder("interstellar_travel:mars", "火星", CelestialType.PLANET)
                .texture("galacticraftcore:textures/gui/celestialbodies/mars.png")
                .parent(SUN_ID).mass(3.424).radius(0.53).pressure(0)
                .orbit(34121.0 / 1024, 0, 1).gameStage("stage_mars")
                .starSystem(DEFAULT_STAR_SYSTEM_ID).build());
        registerOrReplace(CelestialBody.builder("interstellar_travel:jupiter", "木星", CelestialType.PLANET)
                .texture("galacticraftcore:textures/gui/celestialbodies/jupiter.png")
                .parent(SUN_ID).mass(10169.6).radius(11.2).pressure(1)
                .orbit(118261.0 / 1024, 0, 1).gameStage("stage_jupiter")
                .starSystem(DEFAULT_STAR_SYSTEM_ID).build());
        registerOrReplace(CelestialBody.builder("interstellar_travel:saturn", "土星", CelestialType.PLANET)
                .texture("galacticraftcore:textures/gui/celestialbodies/saturn.png")
                .parent(SUN_ID).mass(3046.4).radius(9.46).pressure(1)
                .orbit(216113.0 / 1024, 0, 1).gameStage("stage_saturn")
                .starSystem(DEFAULT_STAR_SYSTEM_ID).build());
        registerOrReplace(CelestialBody.builder("interstellar_travel:uranus", "天王星", CelestialType.PLANET)
                .texture("galacticraftcore:textures/gui/celestialbodies/uranus.png")
                .parent(SUN_ID).mass(464).radius(4).pressure(1)
                .orbit(436719.0 / 1024, 0, 1).gameStage("stage_uranus")
                .starSystem(DEFAULT_STAR_SYSTEM_ID).build());
        registerOrReplace(CelestialBody.builder("interstellar_travel:neptune", "海王星", CelestialType.PLANET)
                .texture("galacticraftcore:textures/gui/celestialbodies/neptune.png")
                .parent(SUN_ID).mass(547.2).radius(3.88).pressure(1)
                .orbit(684570.0 / 1024, 0, 1).gameStage("stage_neptune")
                .starSystem(DEFAULT_STAR_SYSTEM_ID).build());

        // ---- 卫星：月球（文档 3.1：中心天体是行星）----
        //     半径 0.27 au；轨道半径必须小于地球引力范围 10 × √32 ≈ 56.6 au
        final CelestialBody moon = CelestialBody
                .builder(MOON_ID, "月球", CelestialType.SATELLITE)
                .mass(0.393D)
                .radius(0.273D)
                .parent(EARTH_ID)
                .orbit(60.34 / 1024, 0, 1)
                .gameStage("stage_moon")
                .texture("galacticraftcore:textures/gui/celestialbodies/moon.png")
                .pressure(0.0D)
                .starSystem(DEFAULT_STAR_SYSTEM_ID)
                .build();
        registerOrReplace(moon);

        // ---- 小行星带：径向 3.0 Au（< 太阳引力范围，故质量为 0 的 ASTEROID_FIELD）----
        final CelestialBody asteroidBelt = CelestialBody
                .builder(ASTEROID_BELT_ID, "小行星带", CelestialType.ASTEROID_FIELD)
                .mass(0.0D)
                .radius(0.0D)
                .parent(SUN_ID)
                .radialExtent(61409.0 / 1024)
                .gameStage("stage_asteroid_belt")
                .starSystem(DEFAULT_STAR_SYSTEM_ID)
                .build();
        registerOrReplace(asteroidBelt);

        // ---- 星云：径向 40.0 Au ----
        // （文档 3.1 要求星云轨道半径 ≥ 中心天体引力范围；太阳的引力范围约 1414 Au，
        //   40 Au 的示例值并不满足该约束，这里按本次实现要求保留 40.0，
        //   真实数据请由兼容层 / 配置文件覆盖）
        final CelestialBody nebula = CelestialBody
                .builder(NEBULA_ID, "猎户座星云", CelestialType.NEBULA)
                .mass(0.0D)
                .radius(0.0D)
                .parent(SUN_ID)
                .radialExtent(1200000)
                .gameStage("stage_nebula")
                .starSystem(DEFAULT_STAR_SYSTEM_ID)
                .build();
        registerOrReplace(nebula);
    }

    /**
     * 注册完成后的第二遍通知（{@code InterstellarTravel.postInit} 调用）。
     *
     * <p>兼容层在 {@code init} 阶段注册完真实星球之后，大家再统一收一次
     * {@link CelestialEvent.Register}，便于做二次加工。</p>
     */
    public void firePostRegistration() {
        for (ICelestialBody body : new ArrayList<ICelestialBody>(bodiesById.values())) {
            MinecraftForge.EVENT_BUS.post(new CelestialEvent.Register(body, this));
        }
        for (IStarSystem system : new ArrayList<IStarSystem>(starSystemsById.values())) {
            MinecraftForge.EVENT_BUS.post(new CelestialEvent.StarSystemRegister(system));
        }
    }

    /** 冻结注册（{@code postInit} 之后不再接受新条目，防止运行期意外改动）。 */
    public void freeze() {
        frozen = true;
    }

    public boolean isFrozen() {
        return frozen;
    }

    /* =====================================================================
     *  12.2 天体轨道物理：每 tick 推进
     * ===================================================================== */

    /**
     * 推进全部天体的轨道位置（文档 12.2）。
     *
     * <p>椭圆轨道、中心天体在焦点；每 tick 用开普勒方程推进平近点角，
     * 再由真近点角求半径 {@code r = a(1-e²)/(1+e·cosν)}。
     * 恒星（没有中心天体）不动，位置由配置文件 / 兼容层给定。</p>
     *
     * <p>轨道平面取 XZ 平面，这是设定文档未规定、由实现选定的约定；
     * 未来若需要三维倾角，只需在图个位置加一个绕 X 轴的旋转。</p>
     */
    public void tickOrbits() {
        orbitWorldTime++;
        for (String id : new ArrayList<String>(bodiesById.keySet())) {
            updateOrbitRecursive(id, orbitWorldTime, true);
        }
    }

    /**
     * 递归推进：先把父级算完，再算子级。
     *
     * @return 该天体本 tick 的世界位置是否已经确定
     */
    private boolean updateOrbitRecursive(String id, long worldTime, boolean advance) {
        final ICelestialBody body = bodiesById.get(id);
        if (body == null) {
            return false;
        }
        final Long stamp = positionTickStamp.get(id);
        if (stamp != null && stamp.longValue() == worldTime) {
            return true; // 本 tick 已经算过
        }
        // 先标记，顺带起到「循环引用时不无限递归」的保护作用
        positionTickStamp.put(id, Long.valueOf(worldTime));

        final String parentId = body.getParentId();
        if (parentId == null || parentId.isEmpty()) {
            // 恒星：固定位置，不参与轨道推进
            return true;
        }
        final ICelestialBody parent = bodiesById.get(parentId);
        if (parent == null) {
            // 父级还没注册（例如兼容层的注册顺序问题），本 tick 跳过
            return false;
        }
        if (!updateOrbitRecursive(parentId, worldTime, advance)) {
            return false;
        }

        if (!(body.getType() == null ? false : body.getType().hasParent())) {
            // 没有中心天体的类型（理论上不会走到这里）同样跳过
            return false;
        }

        // 1. 平近点角推进：M += n × dt，dt = 1 tick
        final double meanMotion = meanMotionPerTickOf(body);
        double meanAnomaly = meanAnomalyOf(body) + (advance ? meanMotion : 0);
        // 防止长时间运行后数值无限增长
        final double twoPi = 2.0D * Math.PI;
        meanAnomaly = meanAnomaly - twoPi * Math.floor(meanAnomaly / twoPi);
        meanAnomalyByBody.put(id, Double.valueOf(meanAnomaly));

        // 2. 开普勒方程 M = E - e·sinE
        placeOnOrbit(body, parent, meanAnomaly);
        return true;
    }

    /** Initialise map coordinates without advancing the simulation clock. */
    public void refreshPositions() {
        positionTickStamp.clear();
        for (String id : bodiesById.keySet()) updateOrbitRecursive(id, orbitWorldTime, false);
    }

    static void placeOnOrbit(ICelestialBody body, ICelestialBody parent, double meanAnomaly) {
        final double eccentricity = OrbitMath.eccentricity(body.getSemiMajorAxis(), body.getFocalDistance());
        final double eccentricAnomaly = OrbitMath.solveKepler(meanAnomaly, eccentricity);
        final double trueAnomaly = OrbitMath.trueAnomaly(eccentricAnomaly, eccentricity);

        // 3. 轨道半径
        final double radius = OrbitMath.radiusAtTrueAnomaly(
                body.getSemiMajorAxis(), eccentricity, trueAnomaly);

        // 4. 以中心天体为原点的位置（轨道方向控制公转旋向）
        final double theta = trueAnomaly * (body.getOrbitDirection() >= 0 ? 1.0D : -1.0D);
        final double x = parent.getX() + radius * Math.cos(theta);
        final double z = parent.getZ() + radius * Math.sin(theta);
        body.setPosition(x, parent.getY(), z);
    }

    /** 当前平近点角；没有记录时用初始相位（文档 13「轨道方向」之外的相位字段）。 */
    private double meanAnomalyOf(ICelestialBody body) {
        final Double stored = meanAnomalyByBody.get(body.getId());
        if (stored != null) {
            return stored.doubleValue();
        }
        final double phase = body.getOrbitPhase();
        final double initial = Double.isNaN(phase) ? 0.0D : phase;
        meanAnomalyByBody.put(body.getId(), Double.valueOf(initial));
        return initial;
    }

    /** 每 tick 的平近点角增量 {@code n = sqrt(μ / a³)}。 */
    private double meanMotionPerTickOf(ICelestialBody body) {
        final Double cached = meanMotionPerTick.get(body.getId());
        if (cached != null) {
            return cached.doubleValue();
        }
        final String parentId = body.getParentId();
        final ICelestialBody parent = parentId == null ? null : bodiesById.get(parentId);
        final double centralMass = parent == null ? 0.0D : parent.getMass();
        final double semiMajorAxis = body.getSemiMajorAxis();
        final double n = semiMajorAxis <= 0.0D
                ? 0.0D
                : OrbitMath.meanMotion(OrbitMath.mu(centralMass),
                        com.interstellartravel.math.UnitConverter.auToSub(semiMajorAxis)) / 20.0D;
        meanMotionPerTick.put(body.getId(), Double.valueOf(n));
        return n;
    }

    /** 手动设定某个天体的平近点角（例如恒星系编辑器 / 调试）。 */
    public void setMeanAnomaly(String bodyId, double meanAnomalyRadians) {
        if (bodyId != null) {
            meanAnomalyByBody.put(bodyId, Double.valueOf(meanAnomalyRadians));
        }
    }

    public double getMeanAnomaly(String bodyId) {
        final Double v = meanAnomalyByBody.get(bodyId);
        return v == null ? 0.0D : v.doubleValue();
    }

    /** 轨道推进累计时间（tick）。 */
    public long getOrbitWorldTime() {
        return orbitWorldTime;
    }

    /* =====================================================================
     *  ICelestialBodyRegistry：注册
     * ===================================================================== */

    @Override
    public void register(ICelestialBody body) {
        if (body == null || body.getId() == null) {
            throw new IllegalArgumentException("天体与 id 都不能为 null");
        }
        if (bodiesById.containsKey(body.getId())) {
            throw new IllegalArgumentException("天体 id 重复: " + body.getId());
        }
        if (frozen) {
            throw new IllegalStateException("天体注册表已冻结，无法再注册: " + body.getId());
        }
        bodiesById.put(body.getId(), body);
        invalidateOrbitCaches(body.getId());
        MinecraftForge.EVENT_BUS.post(new CelestialEvent.Register(body, this));
    }

    /** 注册或覆写（内置内容与配置重载使用；会触发一次 Register 事件）。 */
    public void registerOrReplace(ICelestialBody body) {
        if (body == null || body.getId() == null) {
            throw new IllegalArgumentException("天体与 id 都不能为 null");
        }
        bodiesById.put(body.getId(), body);
        invalidateOrbitCaches(body.getId());
        MinecraftForge.EVENT_BUS.post(new CelestialEvent.Register(body, this));
    }

    @Override
    public ICelestialBody unregister(String id) {
        final ICelestialBody removed = bodiesById.remove(id);
        if (removed != null) {
            meanAnomalyByBody.remove(id);
            meanMotionPerTick.remove(id);
            positionTickStamp.remove(id);
            MinecraftForge.EVENT_BUS.post(new CelestialEvent.Unregister(removed));
        }
        return removed;
    }

    @Override
    public void registerStarSystem(IStarSystem starSystem) {
        if (starSystem == null || starSystem.getId() == null) {
            throw new IllegalArgumentException("恒星系与 id 都不能为 null");
        }
        starSystemsById.put(starSystem.getId(), starSystem);
        MinecraftForge.EVENT_BUS.post(new CelestialEvent.StarSystemRegister(starSystem));
    }

    /** 天体被替换之后，之前缓存的 n（平近点角速度）必须重算。 */
    private void invalidateOrbitCaches(String bodyId) {
        meanMotionPerTick.remove(bodyId);
        // 有可能该天体是别人的中心天体，父级质量变了，一起清掉
        for (ICelestialBody body : bodiesById.values()) {
            if (bodyId.equals(body.getParentId())) {
                meanMotionPerTick.remove(body.getId());
            }
        }
    }

    /* =====================================================================
     *  ICelestialBodyRegistry：查询
     * ===================================================================== */

    @Override
    public ICelestialBody get(String id) {
        if (id == null) return null;
        ICelestialBody direct = bodiesById.get(id);
        return direct != null ? direct : bodiesById.get(SolarSystemIds.body(id));
    }

    @Override
    public boolean contains(String id) {
        return id != null && bodiesById.containsKey(id);
    }

    @Override
    public Collection<ICelestialBody> getAll() {
        return Collections.unmodifiableCollection(bodiesById.values());
    }

    @Override
    public List<ICelestialBody> getByType(CelestialType type) {
        final List<ICelestialBody> out = new ArrayList<ICelestialBody>();
        for (ICelestialBody body : bodiesById.values()) {
            if (body.getType() == type) {
                out.add(body);
            }
        }
        return out;
    }

    @Override
    public List<ICelestialBody> getSatellitesOf(String planetId) {
        final List<ICelestialBody> out = new ArrayList<ICelestialBody>();
        if (planetId == null) {
            return out;
        }
        for (ICelestialBody body : bodiesById.values()) {
            if (body.getType() == CelestialType.SATELLITE && planetId.equals(body.getParentId())) {
                out.add(body);
            }
        }
        return out;
    }

    @Override
    public List<ICelestialBody> getByStarSystem(String starSystemId) {
        final List<ICelestialBody> out = new ArrayList<ICelestialBody>();
        if (starSystemId == null) {
            return out;
        }
        for (ICelestialBody body : bodiesById.values()) {
            if (starSystemId.equals(body.getStarSystemId())) {
                out.add(body);
            }
        }
        return out;
    }

    // Only called after the editor has checked ownership and retired the definition file.
    void unregisterEditorSystem(String id) {
        if (!StarSystemStore.canDelete(getStarSystem(id)))
            throw new IllegalArgumentException("不能删除内置或外部恒星系");
        starSystemsById.remove(id);
        for (var body : getByStarSystem(id)) unregister(body.getId());
        refreshPositions();
    }

    @Override
    public IStarSystem getStarSystem(String id) {
        return id == null ? null : starSystemsById.get(id);
    }

    @Override
    public Collection<IStarSystem> getStarSystems() {
        return Collections.unmodifiableCollection(starSystemsById.values());
    }

    @Override
    public IStarSystem getStarSystemOf(String bodyId) {
        final ICelestialBody body = get(bodyId);
        if (body == null) {
            return null;
        }
        final IStarSystem direct = getStarSystem(body.getStarSystemId());
        if (direct != null) {
            return direct;
        }
        // 兼容层可能没填 starSystemId，按坐标兜底
        return getStarSystemOf(body.getX(), body.getY(), body.getZ());
    }

    /* =====================================================================
     *  坐标查询（文档 7.2 / 11.2 / 6.11）
     * ===================================================================== */

    /**
     * 坐标落在哪个恒星系内（文档 7.2 的 600 / 2000 秒限制要靠它判定）。
     *
     * @return 包含该坐标的恒星系；都不包含时返回距离最近的那个；一个都没注册时返回 null
     */
    public IStarSystem getStarSystemOf(double x, double y, double z) {
        IStarSystem nearest = null;
        double nearestDistanceSq = Double.MAX_VALUE;
        for (IStarSystem system : starSystemsById.values()) {
            if (system.contains(x, y, z)) {
                return system;
            }
            final double dx = x - system.getCenterX();
            final double dy = y - system.getCenterY();
            final double dz = z - system.getCenterZ();
            final double distanceSq = dx * dx + dy * dy + dz * dz;
            if (distanceSq < nearestDistanceSq) {
                nearestDistanceSq = distanceSq;
                nearest = system;
            }
        }
        return nearest;
    }

    /** 坐标是否位于某个恒星系内部（深空判定）。 */
    public boolean isInsideAnyStarSystem(double x, double y, double z) {
        for (IStarSystem system : starSystemsById.values()) {
            if (system.contains(x, y, z)) {
                return true;
            }
        }
        return false;
    }

    /** 离给定坐标最近的天体（忽略质量为 0 的天体，除非没有别的选择）。 */
    public ICelestialBody getNearest(double x, double y, double z) {
        ICelestialBody nearest = null;
        double nearestDistance = Double.MAX_VALUE;
        ICelestialBody nearestAny = null;
        double nearestAnyDistance = Double.MAX_VALUE;
        for (ICelestialBody body : bodiesById.values()) {
            final double d = OrbitMath.distance(x, y, z, body.getX(), body.getY(), body.getZ());
            if (d < nearestAnyDistance) {
                nearestAnyDistance = d;
                nearestAny = body;
            }
            if (body.getMass() <= 0.0D) {
                continue;
            }
            if (d < nearestDistance) {
                nearestDistance = d;
                nearest = body;
            }
        }
        return nearest != null ? nearest : nearestAny;
    }

    /**
     * 只返回距离在 {@code maxDistance}（Au）以内的天体。
     *
     * <p>文档 12.4 / 11.2 要求「仅考虑星球对其引力范围内飞船的引力」，
     * 飞船物理每 tick 都用这个方法来避免遍历整个宇宙。</p>
     */
    public List<ICelestialBody> getBodiesInRange(double x, double y, double z, double maxDistance) {
        final List<ICelestialBody> out = new ArrayList<ICelestialBody>();
        for (ICelestialBody body : bodiesById.values()) {
            final double d = OrbitMath.distance(x, y, z, body.getX(), body.getY(), body.getZ());
            if (d <= maxDistance) {
                out.add(body);
            }
        }
        return out;
    }

    /**
     * 某个玩家能看到的天体（文档 5.1 / 1.4：未解锁星球不显示在三维地图与导航列表）。
     *
     * <p>解锁判定走 {@link CelestialEvent.PlanetUnlock}：事件以「已解锁」为默认值发布，
     * GameStages 兼容层监听到之后可以把它改成未解锁；<b>没有任何监听者时默认视为已解锁</b>。</p>
     *
     * <p>可见性再走一遍 {@link CelestialEvent.PlanetVisibility}，由监听者决定
     * 是否因为「私有 / 高级星球」等原因隐藏。</p>
     */
    public List<ICelestialBody> getVisibleTo(EntityPlayer player) {
        final List<ICelestialBody> out = new ArrayList<ICelestialBody>();
        for (ICelestialBody body : bodiesById.values()) {
            if (isUnlockedFor(body, player) && isVisibleFor(body, player)) {
                out.add(body);
            }
        }
        return out;
    }

    /**
     * 星球解锁判定（判定逻辑 5.1：火箭主人是否有对应游戏阶段）。
     *
     * <p>没有 {@code gameStage} 的天体直接视为已解锁。</p>
     */
    public boolean isUnlockedFor(ICelestialBody body, EntityPlayer player) {
        if (body == null) {
            return false;
        }
        if (body.getGameStage() == null || body.getGameStage().isEmpty()) {
            return true;
        }
        // TODO(星系): 没有装 GameStages 时这里永远返回已解锁；
        //             GameStages 兼容层应监听 CelestialEvent.PlanetUnlock 并给出真实结果。
        final CelestialEvent.PlanetUnlock event =
                new CelestialEvent.PlanetUnlock(body, player, true);
        MinecraftForge.EVENT_BUS.post(event);
        return event.isUnlocked();
    }

    /** 星球可见性判定（文档 7.1：{@code planetLock.hiddenWhenLocked}）。 */
    public boolean isVisibleFor(ICelestialBody body, EntityPlayer player) {
        if (body == null) {
            return false;
        }
        final boolean defaultVisible = !com.interstellartravel.math.Constants.planetLockHiddenWhenLocked
                || isUnlockedFor(body, player);
        final CelestialEvent.PlanetVisibility event =
                new CelestialEvent.PlanetVisibility(body, player, defaultVisible);
        MinecraftForge.EVENT_BUS.post(event);
        return event.isVisible();
    }

    /* =====================================================================
     *  NBT 持久化
     * ===================================================================== */

    /**
     * 保存天体运行期状态（位置 / 平近点角 / 累计时间）。
     *
     * <p>只写运行期数据。静态定义（质量、半径、材质……）由注册方负责，
     * 避免存档覆盖掉兼容层注入的星球。</p>
     */
    public void saveToNBT(NBTTagCompound tag) {
        if (tag == null) {
            return;
        }
        final NBTTagList list = new NBTTagList();
        for (ICelestialBody body : bodiesById.values()) {
            // 只记录有轨道（或位置会变）的天体
            list.appendTag(CelestialDataIO.writeBody(body, meanAnomalyOf(body), Double.NaN));
        }
        tag.setTag(CelestialDataIO.KEY_BODIES, list);
        tag.setDouble(CelestialDataIO.KEY_WORLD_TIME, orbitWorldTime);
    }

    /**
     * 读回天体运行期状态。
     *
     * <p>只覆盖位置与平近点角，不覆盖注册方注入的静态信息。</p>
     */
    public void loadFromNBT(NBTTagCompound tag) {
        if (tag == null || !tag.hasKey(CelestialDataIO.KEY_BODIES)) {
            return;
        }
        final NBTTagList list = tag.getTagList(CelestialDataIO.KEY_BODIES, 10);
        for (int i = 0; i < list.tagCount(); i++) {
            final NBTTagCompound entry = list.getCompoundTagAt(i);
            final String id = entry.getString(CelestialDataIO.KEY_ID);
            final ICelestialBody body = bodiesById.get(id);
            if (body == null) {
                // 存档里有、但当前没注册的天体（兼容层被卸载？）——忽略
                continue;
            }
            // The definition owns the centre and orbit. Only restore progress along an unchanged phase.
            if (body.getType().hasParent()) {
                double phase = body.getOrbitPhase();
                if (entry.hasKey(CelestialDataIO.KEY_MEAN_ANOMALY)
                        && entry.getDouble(CelestialDataIO.KEY_ORBIT_PHASE) == phase) {
                    double saved = entry.getDouble(CelestialDataIO.KEY_MEAN_ANOMALY);
                    if (Double.isFinite(saved)) phase = saved;
                }
                setMeanAnomaly(id, phase);
            }
        }
        if (tag.hasKey(CelestialDataIO.KEY_WORLD_TIME)) {
            orbitWorldTime = (long) tag.getDouble(CelestialDataIO.KEY_WORLD_TIME);
        }
        refreshPositions();
    }

    /* =====================================================================
     *  调试
     * ===================================================================== */

    @Override
    public String toString() {
        return "CelestialRegistry{天体=" + bodiesById.size()
                + ", 恒星系=" + starSystemsById.size() + "}";
    }
}
