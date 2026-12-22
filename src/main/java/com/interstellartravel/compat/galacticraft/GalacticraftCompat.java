package com.interstellartravel.compat.galacticraft;

import java.io.File;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.interstellartravel.InterstellarTravel;
import com.interstellartravel.Tags;
import com.interstellartravel.api.celestial.CelestialType;
import com.interstellartravel.api.celestial.ICelestialBody;
import com.interstellartravel.api.celestial.IStarSystem;
import com.interstellartravel.compat.ReflectHelper;
import com.interstellartravel.core.celestial.CelestialRegistry;
import com.interstellartravel.core.celestial.SolarSystemIds;
import com.interstellartravel.math.GravityMath;

import net.minecraft.server.MinecraftServer;
import net.minecraft.world.World;
import net.minecraft.world.WorldProvider;
import net.minecraftforge.common.config.Configuration;
import net.minecraftforge.event.world.WorldEvent;
import net.minecraftforge.fml.common.FMLCommonHandler;
import net.minecraftforge.fml.common.Loader;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;

/**
 * 星系（Galacticraft）兼容（设定文档十七、12.1 核心架构）。
 *
 * <h2>三阶段职责</h2>
 * <ul>
 *   <li><b>preInit</b>：用 {@link Loader#isModLoaded(String)} 检查 {@code galacticraftcore} /
 *       {@code galacticraftplanets}（以及部分整合包用的合并 id {@code galacticraft}）是否存在；</li>
 *   <li><b>init</b>：反射读取星系的星球数据（恒星系 / 行星 / 卫星），转成
 *       {@link ICelestialBody} 登记进 {@link CelestialRegistry}；<b>任何一步失败只跳过该星球</b>；</li>
 *   <li><b>postInit</b>：按文档 12.1 把表面重力 {@code g = M / R²}
 *       <b>计算一次后直接保存</b>（写入配置文件 + 本类缓存 + {@link ICelestialBody} 自带缓存），
 *       之后除非 M 或 R 发生变化，否则不再重复计算；并尽力写入对应维度的
 *       {@link WorldProvider}。</li>
 * </ul>
 *
 * <h2>尚未完成的部分</h2>
 * <pre>
 * TODO(星系): 禁用原版火箭 / 星图传送（文档十七）。
 * TODO(星系): 使用其环地空间站维度（文档 8.1 / 6.12）。
 * </pre>
 * 详见文件末尾的说明块。
 */
@Mod.EventBusSubscriber(modid = Tags.MODID)
public final class GalacticraftCompat {

    private GalacticraftCompat() {}

    /* =====================================================================
     *  常量
     * ===================================================================== */

    public static final String MODID_CORE = "galacticraftcore";
    public static final String MODID_PLANETS = "galacticraftplanets";
    /** 部分整合包把两个 jar 合并成一个 id。 */
    public static final String MODID_MERGED = "galacticraft";

    public static final String CLASS_GALAXY_REGISTRY = GalacticraftPlanetLoader.GALAXY_REGISTRY_CLASS;
    public static final String CLASS_GALACTICRAFT_REGISTRY =
            "micdoodle8.mods.galacticraft.api.galaxies.GalacticraftRegistry";
    public static final String CLASS_GC_WORLD_PROVIDER =
            "micdoodle8.mods.galacticraft.api.world.IGalacticraftWorldProvider";

    /** 重力缓存配置文件（文档 12.1：计算一次后直接保存）。 */
    public static final String GRAVITY_CONFIG_NAME = "interstellar_travel_gravity.cfg";
    private static final String GRAVITY_CATEGORY = "surface_gravity";

    /* =====================================================================
     *  状态
     * ===================================================================== */

    private static boolean coreLoaded;
    private static boolean planetsLoaded;
    private static boolean mergedLoaded;

    /** 由本兼容层登记的天体 id（postInit 只处理这些）。 */
    private static final Set<String> REGISTERED_BODY_IDS = new LinkedHashSet<String>();

    /** 登记过的恒星系（postInit 需要收紧它们的边界半径）。 */
    private static final Map<String, GalacticraftStarSystem> STAR_SYSTEMS =
            new LinkedHashMap<String, GalacticraftStarSystem>();

    /** 最终生效的表面重力（天体 id → g）。 */
    private static final Map<String, Double> SURFACE_GRAVITY = new LinkedHashMap<String, Double>();

    private static Configuration gravityConfig;
    private static boolean postInitDone;

    /* =====================================================================
     *  preInit
     * ===================================================================== */

    /** 文档十七：先确认星系是否在场，缺失时优雅降级。 */
    public static void preInit() {
        coreLoaded = isModPresent(MODID_CORE);
        planetsLoaded = isModPresent(MODID_PLANETS);
        mergedLoaded = isModPresent(MODID_MERGED);

        if (!isGalacticraftLoaded()) {
            InterstellarTravel.logger.info("[兼容层/星系] 未检测到星系，"
                    + "所有星系相关兼容功能（星球数据读取、空间站维度、原版火箭接管）已停用");
            return;
        }
        InterstellarTravel.logger.info("[兼容层/星系] galacticraftcore={} galacticraftplanets={} galacticraft={}",
                Boolean.valueOf(coreLoaded), Boolean.valueOf(planetsLoaded), Boolean.valueOf(mergedLoaded));
        if (ReflectHelper.findClass(CLASS_GALAXY_REGISTRY) == null) {
            InterstellarTravel.logger.warn("[兼容层/星系] 星系存在但找不到 {}，星球数据读取将被跳过",
                    CLASS_GALAXY_REGISTRY);
        }
        if (ReflectHelper.findClass(CLASS_GC_WORLD_PROVIDER) == null) {
            InterstellarTravel.logger.warn("[兼容层/星系] 找不到 {}，维度重力写入将退化为只写本模组缓存",
                    CLASS_GC_WORLD_PROVIDER);
        }
    }

    /* =====================================================================
     *  init：读取星球数据
     * ===================================================================== */

    /**
     * 文档十七 / 12.1：反射读取星系的星球数据并登记为 {@link ICelestialBody}。
     *
     * <p>读取顺序：恒星系（含中心恒星）→ 行星 → 卫星。顺序不能颠倒，
     * 因为行星要挂在恒星上、卫星要挂在行星上。</p>
     */
    public static void init() {
        if (!isGalacticraftLoaded()) {
            return;
        }
        final Class<?> galaxyRegistry = ReflectHelper.findClass(CLASS_GALAXY_REGISTRY);
        if (galaxyRegistry == null) {
            InterstellarTravel.logger.warn("[兼容层/星系] GalaxyRegistry 不可用，跳过星球数据读取");
            return;
        }

        int systemCount = 0;
        int starCount = 0;
        int planetCount = 0;
        int moonCount = 0;

        /* ---------- 1) 恒星系 + 中心恒星 ---------- */
        final List<Object> systems = GalacticraftPlanetLoader.readGalaxyRegistry(
                "getRegisteredSolarSystems", "registeredSolarSystems", "solarSystems");
        for (Object system : systems) {
            final String systemName = readSystemName(system);
            if (systemName == null) {
                ReflectHelper.debug("跳过无法读取名字的星系恒星系: " + system.getClass().getName());
                continue;
            }
            final String systemId = SolarSystemIds.system("galacticraft:" + systemName);
            // Sol already has a central star, position and physical model.
            if (CelestialRegistry.DEFAULT_STAR_SYSTEM_ID.equals(systemId)) continue;
            String centralStarId = null;

            final Object star = ReflectHelper.invokeFirst(system, "getMainStar", "getStar", "getCenter");
            if (star != null) {
                final ICelestialBody starBody = GalacticraftPlanetLoader.fromGalacticraft(
                        star, systemId, GalacticraftPlanetLoader.NAMESPACE, CelestialType.STAR, null);
                if (starBody != null) {
                    // 已被别的兼容层登记也没关系，中心天体 id 仍然可用
                    register(starBody);
                    centralStarId = starBody.getId();
                    starCount++;
                }
            }
            registerStarSystem(system, systemId, centralStarId);
            systemCount++;
        }

        /* ---------- 2) 行星 ---------- */
        final List<Object> planets = GalacticraftPlanetLoader.readGalaxyRegistry(
                "getRegisteredPlanets", "registeredPlanets", "planets");
        for (Object planet : planets) {
            final String systemId = resolveStarSystemId(planet);
            final ICelestialBody body = GalacticraftPlanetLoader.fromGalacticraft(
                    planet, systemId, GalacticraftPlanetLoader.NAMESPACE, null, null);
            if (register(body)) {
                planetCount++;
            }
        }

        /* ---------- 3) 卫星 ---------- */
        final List<Object> moons = GalacticraftPlanetLoader.readGalaxyRegistry(
                "getRegisteredMoons", "registeredMoons", "moons");
        for (Object moon : moons) {
            final String parentId = GalacticraftPlanetLoader.resolveParentId(
                    moon, CelestialType.SATELLITE, GalacticraftPlanetLoader.NAMESPACE);
            String systemId = null;
            if (parentId != null) {
                final ICelestialBody parent = CelestialRegistry.INSTANCE.get(parentId);
                if (parent != null) {
                    systemId = parent.getStarSystemId();
                }
            }
            final ICelestialBody body = GalacticraftPlanetLoader.fromGalacticraft(
                    moon, systemId, GalacticraftPlanetLoader.NAMESPACE, CelestialType.SATELLITE, parentId);
            if (register(body)) {
                moonCount++;
            }
        }

        InterstellarTravel.logger.info("[兼容层/星系] 已读取恒星系 {} 个、恒星 {} 个、行星 {} 个、卫星 {} 个",
                Integer.valueOf(systemCount), Integer.valueOf(starCount),
                Integer.valueOf(planetCount), Integer.valueOf(moonCount));
    }

    /* =====================================================================
     *  postInit：计算并保存表面重力（文档 12.1）
     * ===================================================================== */

    /**
     * 文档 12.1：
     * <blockquote>
     *   将星球的维度重力设置为根据引力公式计算出的结果直接保存到星球的数据中，
     *   此后如果不进行修改则不再计算。
     * </blockquote>
     *
     * <p>落地方式：</p>
     * <ol>
     *   <li>重力值写进 {@code config/interstellar_travel_gravity.cfg}，
     *       每条记录同时保存当时的 M 与 R；</li>
     *   <li>下次启动时若配置文件里的 M、R 与当前一致，<b>直接复用</b>保存值，不再算；</li>
     *   <li>同时触发 {@link ICelestialBody#getSurfaceGravity()} 的内部缓存；</li>
     *   <li>尽力把值写进对应维度的 {@link WorldProvider}（若该维度此刻还没加载，
     *       则在 {@link WorldEvent.Load} 时写入——写的仍然是缓存值，不重新计算）。</li>
     * </ol>
     */
    public static void postInit() {
        if (postInitDone || !isGalacticraftLoaded() || REGISTERED_BODY_IDS.isEmpty()) {
            return;
        }
        postInitDone = true;

        openGravityConfig();

        int computed = 0;
        int reused = 0;
        for (String bodyId : REGISTERED_BODY_IDS) {
            final ICelestialBody body = CelestialRegistry.INSTANCE.get(bodyId);
            if (body == null) {
                continue;
            }
            final double[] result = resolveSurfaceGravity(body);
            final double gravity = result[0];
            if (result[1] > 0.5D) {
                computed++;
            } else {
                reused++;
            }
            SURFACE_GRAVITY.put(bodyId, Double.valueOf(gravity));

            // 触发 ICelestialBody 自带的「由 M、R 推导并缓存」逻辑，
            // 这样其它代码任何时候取值都不会再算一次
            body.getSurfaceGravity();

            applyGravityToLoadedDimension(bodyId, gravity);
        }

        if (gravityConfig != null && gravityConfig.hasChanged()) {
            gravityConfig.save();
        }
        tightenStarSystemBoundaries();

        InterstellarTravel.logger.info("[兼容层/星系] 表面重力已固化：新计算 {} 个，复用配置中的 {} 个（文档 12.1）",
                Integer.valueOf(computed), Integer.valueOf(reused));
        applyAllGravityToLoadedDimensions();
    }

    /**
     * 取得（必要时计算并保存）某个天体的表面重力。
     *
     * @return 长度为 2 的数组：{@code [0]} = 重力值，{@code [1]} = 1 表示本次新算的、0 表示复用
     */
    private static double[] resolveSurfaceGravity(ICelestialBody body) {
        final String id = body.getId();
        final double mass = body.getMass();
        final double radius = body.getRadius();

        if (gravityConfig != null) {
            final double storedMass = readConfigDouble(id + ".mass");
            final double storedRadius = readConfigDouble(id + ".radius");
            final double storedGravity = readConfigDouble(id + ".value");
            // M 与 R 都没变 -> 直接复用，绝不重算
            if (storedGravity > 0.0D && storedMass > 0.0D && storedRadius > 0.0D
                    && Math.abs(storedMass - mass) < 1.0E-9D
                    && Math.abs(storedRadius - radius) < 1.0E-9D) {
                return new double[] { storedGravity, 0.0D };
            }
        }

        final double gravity = GravityMath.surfaceGravity(mass, radius);
        if (gravityConfig != null) {
            writeConfigDouble(id + ".mass", mass);
            writeConfigDouble(id + ".radius", radius);
            writeConfigDouble(id + ".value", gravity);
        }
        return new double[] { gravity, 1.0D };
    }

    private static void openGravityConfig() {
        if (gravityConfig != null) {
            return;
        }
        try {
            
            gravityConfig = new Configuration(com.interstellartravel.config.ConfigFiles.file("gravity.cfg", GRAVITY_CONFIG_NAME));
            gravityConfig.load();
            gravityConfig.setCategoryComment(GRAVITY_CATEGORY,
                    "天体表面重力缓存，供游戏自动维护。质量和半径采用天体编辑器的单位，重力单位为格/秒²。\n"
                  + "每条形如 <天体id>.mass / .radius / .value。\n"
                  + "只要 mass 与 radius 与当前星球数据一致，启动时就直接复用 value，不再重新计算。\n"
                  + "删除对应的三行即可强制重新计算。");
        } catch (Throwable t) {
            InterstellarTravel.logger.warn("[兼容层/星系] 无法打开重力缓存配置，本次将只使用内存缓存", t);
            gravityConfig = null;
        }
    }

    private static double readConfigDouble(String key) {
        if (gravityConfig == null) {
            return -1.0D;
        }
        try {
            // 用字符串属性读写，避免不同 Forge 版本 Property 数值 API 的差异
            final String raw = gravityConfig.get(GRAVITY_CATEGORY, key, "-1").getString();
            return Double.parseDouble(raw.trim());
        } catch (Throwable ignored) {
            return -1.0D;
        }
    }

    private static void writeConfigDouble(String key, double value) {
        if (gravityConfig == null) {
            return;
        }
        try {
            gravityConfig.get(GRAVITY_CATEGORY, key, "-1").set(Double.toString(value));
        } catch (Throwable t) {
            ReflectHelper.debug("写入重力缓存失败 " + key + " : " + t);
        }
    }

    /* =====================================================================
     *  重力写入维度
     * ===================================================================== */

    /** postInit 时服务端通常还不存在，因此这里基本是空操作，真正的写入在 {@link #onWorldLoad}。 */
    private static void applyAllGravityToLoadedDimensions() {
        final MinecraftServer server = serverOrNull();
        if (server == null) {
            ReflectHelper.debug("postInit 阶段服务端尚未启动，维度重力将在 WorldEvent.Load 时写入缓存值");
            return;
        }
        for (Map.Entry<String, Double> entry : SURFACE_GRAVITY.entrySet()) {
            applyGravityToLoadedDimension(entry.getKey(), entry.getValue().doubleValue());
        }
    }

    private static void applyGravityToLoadedDimension(String bodyId, double gravity) {
        final Integer dimensionId = GalacticraftPlanetLoader.dimensionIdOf(bodyId);
        if (dimensionId == null) {
            return;
        }
        final MinecraftServer server = serverOrNull();
        if (server == null) {
            return;
        }
        final World world = server.getWorld(dimensionId.intValue());
        if (world == null) {
            // 不主动加载维度：只在该维度已经加载时写入
            return;
        }
        applyGravityToProvider(world.provider, gravity, bodyId);
    }

    /**
     * 尽力把重力写进维度。
     *
     * <p>原版与星系的 {@link WorldProvider} 并不保证暴露可写的重力：星系侧的契约是
     * {@code IGalacticraftWorldProvider#getGravity()}（通常是常量）。因此这里的策略是
     * 「能写就写，写不了就只依赖本模组自己的缓存」——所有物理计算一律读
     * {@link ICelestialBody#getSurfaceGravity()} / {@link #getSurfaceGravity(String, double)}。</p>
     */
    private static void applyGravityToProvider(WorldProvider provider, double gravity, String bodyId) {
        if (provider == null) {
            return;
        }
        // 1) 先读一下当前值，仅用于日志（星系 IGalacticraftWorldProvider#getGravity 返回 float）
        final Object previous = ReflectHelper.invokeNoArg(provider, "getGravity");

        boolean written = false;
        // 2) setter 优先
        if (ReflectHelper.hasMethod(provider.getClass(), "setGravity", new Class<?>[] { double.class })) {
            ReflectHelper.invoke(provider, "setGravity", new Class<?>[] { double.class },
                    new Object[] { Double.valueOf(gravity) });
            written = true;
        } else if (ReflectHelper.hasMethod(provider.getClass(), "setGravity", new Class<?>[] { float.class })) {
            ReflectHelper.invoke(provider, "setGravity", new Class<?>[] { float.class },
                    new Object[] { Float.valueOf((float) gravity) });
            written = true;
        }
        // 3) 再退化为直接写字段（自动处理 double / float 差异）
        if (!written) {
            written = ReflectHelper.setField(provider, "gravity", Double.valueOf(gravity));
        }

        InterstellarTravel.logger.debug("[兼容层/星系] 维度重力写入 {} : 原值 {} -> {}（成功={}）",
                bodyId, previous, Double.valueOf(gravity), Boolean.valueOf(written));
    }

    /**
     * 维度加载时把<b>已缓存</b>的重力写进去（文档 12.1：此处不重新计算）。
     */
    @SubscribeEvent
    public static void onWorldLoad(WorldEvent.Load event) {
        try {
            final World world = event.getWorld();
            if (world == null || world.isRemote || SURFACE_GRAVITY.isEmpty()) {
                return;
            }
            final int dimensionId = world.provider.getDimension();
            for (Map.Entry<String, Double> entry : SURFACE_GRAVITY.entrySet()) {
                final Integer bodyDimension = GalacticraftPlanetLoader.dimensionIdOf(entry.getKey());
                if (bodyDimension != null && bodyDimension.intValue() == dimensionId) {
                    applyGravityToProvider(world.provider, entry.getValue().doubleValue(), entry.getKey());
                }
            }
        } catch (Throwable t) {
            // 事件处理器绝不抛异常
            InterstellarTravel.logger.warn("[兼容层/星系] 维度加载时写入重力失败", t);
        }
    }

    /* =====================================================================
     *  恒星系登记
     * ===================================================================== */

    private static void registerStarSystem(Object system, String systemId, String centralStarId) {
        try {
            if (CelestialRegistry.INSTANCE.getStarSystem(systemId) != null) {
                return;
            }
            final String display = ReflectHelper.asString(
                    ReflectHelper.invokeFirst(system, "getTranslationKey", "getTranslationKey", "getName"),
                    systemId);
            final GalacticraftStarSystem starSystem =
                    new GalacticraftStarSystem(systemId, display, centralStarId);
            CelestialRegistry.INSTANCE.registerStarSystem(starSystem);
            STAR_SYSTEMS.put(systemId, starSystem);
            ReflectHelper.debug("登记星系恒星系 " + systemId + "（中心恒星 " + centralStarId + "）");
        } catch (Throwable t) {
            InterstellarTravel.logger.warn("[兼容层/星系] 登记恒星系 {} 失败：{}", systemId, t.toString());
        }
    }

    /**
     * 用「最远轨道 × 1.25」收紧恒星系边界（文档 5.3：系内 600 秒 / 系外 2000 秒）。
     *
     * <p>星系本身只有一个太阳系，边界取不到任何数据时保留 {@link GalacticraftStarSystem#DEFAULT_BOUNDARY}。</p>
     */
    private static void tightenStarSystemBoundaries() {
        for (Map.Entry<String, GalacticraftStarSystem> entry : STAR_SYSTEMS.entrySet()) {
            try {
                final List<ICelestialBody> bodies =
                        CelestialRegistry.INSTANCE.getByStarSystem(entry.getKey());
                double furthest = 0.0D;
                for (ICelestialBody body : bodies) {
                    if (body.getType() == CelestialType.STAR) {
                        continue;
                    }
                    final double a = body.getSemiMajorAxis();
                    if (a > furthest) {
                        furthest = a;
                    }
                    final double radial = body.getRadialExtent();
                    if (radial > furthest) {
                        furthest = radial;
                    }
                }
                if (furthest > 0.0D) {
                    entry.getValue().setBoundaryRadius(furthest * 1.25D);
                }
            } catch (Throwable t) {
                ReflectHelper.debug("计算恒星系边界失败 " + entry.getKey() + " : " + t);
            }
        }
    }

    /* =====================================================================
     *  工具
     * ===================================================================== */

    /** 星系是否可用（core 或合并包任一存在即视为可用）。 */
    public static boolean isGalacticraftLoaded() {
        if (coreLoaded || planetsLoaded || mergedLoaded) {
            return true;
        }
        // preInit 之前被调用时兜底再查一次
        coreLoaded = isModPresent(MODID_CORE);
        planetsLoaded = isModPresent(MODID_PLANETS);
        mergedLoaded = isModPresent(MODID_MERGED);
        return coreLoaded || planetsLoaded || mergedLoaded;
    }

    /** 星系行星包（{@code galacticraftplanets}）是否存在。 */
    public static boolean isPlanetsLoaded() {
        return planetsLoaded;
    }

    /** 已固化的表面重力；没有记录时返回 {@code fallback}。 */
    public static double getSurfaceGravity(String bodyId, double fallback) {
        final Double value = SURFACE_GRAVITY.get(bodyId);
        return value == null ? fallback : value.doubleValue();
    }

    /** 是否已经为该天体固化过表面重力。 */
    public static boolean hasComputedGravity(String bodyId) {
        return SURFACE_GRAVITY.containsKey(bodyId);
    }

    /** 由本兼容层登记的全部天体 id。 */
    public static Set<String> registeredBodyIds() {
        return java.util.Collections.unmodifiableSet(REGISTERED_BODY_IDS);
    }

    private static boolean register(ICelestialBody body) {
        if (body == null) {
            return false;
        }
        final String id = body.getId();
        if (CelestialRegistry.INSTANCE.contains(id)) {
            if (CelestialRegistry.DEFAULT_STAR_SYSTEM_ID.equals(body.getStarSystemId())
                    && id.startsWith("interstellar_travel:") && REGISTERED_BODY_IDS.add(id)) {
                CelestialRegistry.INSTANCE.registerOrReplace(body);
                return true;
            }
            ReflectHelper.debug("天体已登记，跳过: " + id);
            return false;
        }
        try {
            CelestialRegistry.INSTANCE.register(body);
            REGISTERED_BODY_IDS.add(id);
            return true;
        } catch (Throwable t) {
            // 单颗星球失败绝不影响其它星球
            InterstellarTravel.logger.warn("[兼容层/星系] 登记天体 {} 失败：{}", id, t.toString());
            return false;
        }
    }

    /**
     * 行星所属恒星系 id（通过 {@code getParentSolarSystem()} 反推）。
     *
     * <p>公开给附属模组的兼容层（Extra Planets 等）复用，保证同一个天体在
     * 「星系本体读取」与「附属模组读取」两条路径下得到完全一致的 id 与恒星系归属。</p>
     */
    public static String resolveStarSystemId(Object planet) {
        final Object system = ReflectHelper.invokeFirst(planet,
                "getParentSolarSystem", "getSolarSystem", "getParent");
        final String name = readSystemName(system);
        return SolarSystemIds.system(name == null ? null : "galacticraft:" + name);
    }

    private static String readSystemName(Object system) {
        if (system == null) {
            return null;
        }
        final Object raw = ReflectHelper.invokeFirst(system,
                "getTranslationKey", "getTranslationKey", "getName", "getBodyName");
        if (!(raw instanceof String) || ((String) raw).isEmpty()) {
            final Object field = ReflectHelper.getField(system, "bodyName");
            if (!(field instanceof String) || ((String) field).isEmpty()) {
                return null;
            }
            return GalacticraftPlanetLoader.sanitize((String) field);
        }
        return GalacticraftPlanetLoader.sanitize(
                GalacticraftPlanetLoader.stripPrefix((String) raw));
    }

    private static boolean isModPresent(String modid) {
        try {
            return Loader.isModLoaded(modid);
        } catch (Throwable t) {
            // Loader 未就绪（单元测试 / 早期阶段）
            return false;
        }
    }

    private static MinecraftServer serverOrNull() {
        try {
            return FMLCommonHandler.instance().getMinecraftServerInstance();
        } catch (Throwable t) {
            return null;
        }
    }

    /* =====================================================================
     *  恒星系的简单实现
     * ===================================================================== */

    /**
     * 星系恒星系的 {@link IStarSystem} 适配。
     *
     * <p>边界半径先给一个宽松默认值，{@code postInit} 时按「最远轨道 × 1.25」收紧。</p>
     */
    private static final class GalacticraftStarSystem implements IStarSystem {

        /** 【推导参数】拿不到轨道数据时的默认边界半径（Au）。 */
        static final double DEFAULT_BOUNDARY = 100.0D;

        private final String id;
        private final String displayName;
        private final String centralBodyId;
        private double boundaryRadius = DEFAULT_BOUNDARY;

        GalacticraftStarSystem(String id, String displayName, String centralBodyId) {
            this.id = id;
            this.displayName = displayName == null ? id : displayName;
            this.centralBodyId = centralBodyId;
        }

        void setBoundaryRadius(double boundaryRadius) {
            this.boundaryRadius = Math.max(1.0D, boundaryRadius);
        }

        @Override public String getId() { return id; }
        @Override public String getDisplayName() { return displayName; }
        @Override public String getCentralBodyId() { return centralBodyId; }
        @Override public double getCenterX() { return 0.0D; }
        @Override public double getCenterY() { return 0.0D; }
        @Override public double getCenterZ() { return 0.0D; }
        @Override public double getBoundaryRadius() { return boundaryRadius; }
        /** 文档 8.1：空间站维度 id 为 {@code space}，由星系提供。 */
        @Override public String getDimensionPrefix() { return "space"; }
    }

    /* =====================================================================
     *  TODO 说明块
     * ===================================================================== */

    /*
     * =====================================================================
     * TODO(星系): 禁用原版火箭 / 星图传送（文档十七）
     * =====================================================================
     * 需求：本模组用「火箭组装器 + 自有数值积分」取代星系的原版火箭与星图传送，
     *       因此必须在星系侧把这两条路径掐掉，否则玩家可以绕过本模组的物理与解锁判定。
     *
     * 应该挂的事件（包名已给出，具体类名 / 子类需按真实 jar 核对）：
     *   - micdoodle8.mods.galacticraft.api.event.rocket.RocketLaunchEvent
     *       （星系在火箭起飞前 post 的可取消事件，可能还有 .Pre / .Post 子类）
     *       -> 在 Pre 阶段 event.setCanceled(true) 即可阻止原版火箭起飞；
     *   - micdoodle8.mods.galacticraft.api.event.rocket.* 下的其余火箭事件
     *       （如 RocketEntityUpdateEvent 之类）用于接管上升过程；
     *   - 星图传送（Galacticraft 的 schematic / 星图 GUI）没有公开事件，
     *     通常做法是给「星系星图物品」加 use 拦截，或直接在本模组侧屏蔽对应 GUI。
     *
     * 为什么现在只留 TODO：
     *   Forge 的事件总线要求监听方法的参数类型与事件类型<b>精确一致</b>，
     *   「完全用反射注册一个参数类型都是 Object 的监听器」是行不通的。
     *   正确的落地方式是：
     *     1) 在 src/apistubs 里加一份星系的编译期桩（已有该源集），
     *     2) 用真实类型写出 @SubscribeEvent 方法，
     *     3) 运行时再判断 Loader.isModLoaded("galacticraftcore") 决定是否注册。
     *   本类目前只在事件参数类型不依赖星系的前提下工作（见 onWorldLoad）。
     *
     * =====================================================================
     * TODO(星系): 使用其环地空间站维度（文档 8.1 / 6.12）
     * =====================================================================
     * 需求：文档 8.1 规定空间站维度 id 为 `space` 且「来源：星系本身」，
     *       文档 6.12 又要求「每个星球独立一个空间站维度，坐标 (100000n, 128, 0)」。
     *       因此本模组不应该自己新建空间站维度，而应该：
     *         - 用 micdoodle8.mods.galacticraft.core.dimension.SpaceStationWorldData
     *           读取 / 创建某个星球的环地空间站数据；
     *         - 用 micdoodle8.mods.galacticraft.core.util.WorldUtil
     *           的 getSpaceStationDimensionID(...) / getSpaceStationWorldData(...) 拿到维度 id；
     *         - 用 micdoodle8.mods.galacticraft.api.galaxies.GalacticraftRegistry
     *           里与空间站相关的注册项做补充查询。
     *       这些类名同样需要按真实 jar 核对后写进 src/apistubs，再用反射调用。
     */
}
