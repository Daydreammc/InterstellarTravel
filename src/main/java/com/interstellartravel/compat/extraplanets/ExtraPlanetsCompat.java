package com.interstellartravel.compat.extraplanets;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import com.interstellartravel.InterstellarTravel;
import com.interstellartravel.api.celestial.CelestialType;
import com.interstellartravel.api.celestial.ICelestialBody;
import com.interstellartravel.compat.ReflectHelper;
import com.interstellartravel.compat.galacticraft.GalacticraftCompat;
import com.interstellartravel.compat.galacticraft.GalacticraftPlanetLoader;
import com.interstellartravel.core.celestial.CelestialRegistry;

import net.minecraftforge.fml.common.Loader;

/**
 * Extra Planets 兼容（设定文档十七：星系附属「读取星球数据」）。
 *
 * <h2>做法</h2>
 * <p>Extra Planets 是星系（Galacticraft）的附属模组，它把自己的星球注册进星系的
 * {@code GalaxyRegistry}。因此「读取 Extra Planets 的星球数据」有两条路径：</p>
 * <ol>
 *   <li><b>主路径</b>：反射访问 {@code extraplanets.api} 下的 API 类，
 *       直接拿到它自己的星球对象列表；</li>
 *   <li><b>回退路径</b>：扫描星系 {@code GalaxyRegistry}，把<b>尚未被登记</b>的天体
 *       当作「星系附属模组的星球」登记进来（{@link GalacticraftCompat} 已经登记过星系本体的星球）。</li>
 * </ol>
 *
 * <p>两条路径最终都走 {@link GalacticraftPlanetLoader#fromGalacticraft}，
 * 因此气压 / 腐蚀性 / 质量等推导规则与星系本体完全一致，
 * 并且只要 EP 的 API 对象上存在 {@code getPressure()} / {@code isCorrosive()} 之类的 getter，
 * 就会被自动读取（{@code GalacticraftPlanetLoader} 采用「多候选方法名 + 无数据默认 0.0」策略）。</p>
 */
public final class ExtraPlanetsCompat {

    private ExtraPlanetsCompat() {}

    public static final String MODID = "extraplanets";

    /**
     * {@code extraplanets.api} 下的候选 API 类名。
     *
     * <p>TODO(ExtraPlanets): 这些类名是<b>按包名推测</b>的候选列表，需要用真实的
     * Extra Planets 1.12.2 jar 核对（不同大版本把它从 {@code extraplanets.api} 挪到过
     * {@code extraplanets.planets} / {@code extraplanets.util}）。核对方法：
     * 打开 jar 看 {@code extraplanets/api/} 目录，把真正的入口类补到本数组最前面。</p>
     */
    private static final String[] API_CLASSES = {
            "extraplanets.api.ExtraPlanetsAPI",
            "extraplanets.api.EPPlanets",
            "extraplanets.api.ExtraPlanets",
            "extraplanets.api.IExtraPlanets",
            "extraplanets.api.PlanetAPI",
            "extraplanets.ExtraPlanets"
    };

    /** API 类上读取星球集合的候选方法 / 字段名。 */
    private static final String[] API_COLLECTION_NAMES = {
            "getPlanets", "getRegisteredPlanets", "getPlanetList", "planets",
            "getMoons", "getRegisteredMoons", "getCelestialBodies"
    };

    /** 由本兼容层登记的 Extra Planets 天体 id。 */
    private static final Set<String> REGISTERED_IDS = new LinkedHashSet<String>();

    /** 登记返回码：跳过（已存在 / 失败）。 */
    private static final int CODE_SKIPPED = 0;
    /** 登记返回码：新登记。 */
    private static final int CODE_REGISTERED = 1;
    /** 登记返回码：覆盖刷新已有条目。 */
    private static final int CODE_REFRESHED = 2;

    private static boolean apiAvailable;

    /* =====================================================================
     *  阶段方法
     * ===================================================================== */

    /**
     * 文档十七：读取 Extra Planets 的星球数据并登记进 {@link CelestialRegistry}。
     *
     * <p>必须在 {@link GalacticraftCompat#init()} <b>之后</b>执行。</p>
     */
    public static void init() {
        if (!isLoaded()) {
            ReflectHelper.debug("未检测到 Extra Planets，跳过");
            return;
        }
        if (!GalacticraftCompat.isGalacticraftLoaded()) {
            InterstellarTravel.logger.warn("[兼容层/ExtraPlanets] 检测到 Extra Planets 但没有检测到星系，"
                    + "无法读取星球数据（Extra Planets 是星系附属模组）");
            return;
        }

        int registered = 0;
        int refreshed = 0;

        /* ---------- 主路径：extraplanets.api ---------- */
        final List<Object> apiBodies = probeApi();
        for (Object body : apiBodies) {
            final int code = registerOrRefresh(body, null);
            if (code == CODE_REGISTERED) {
                registered++;
            } else if (code == CODE_REFRESHED) {
                refreshed++;
            }
        }

        /* ---------- 回退路径：GalaxyRegistry 里尚未登记的天体 ---------- */
        final List<Object> planets = GalacticraftPlanetLoader.readGalaxyRegistry(
                "getRegisteredPlanets", "registeredPlanets", "planets");
        for (Object planet : planets) {
            if (registerIfAbsent(planet, null) == CODE_REGISTERED) {
                registered++;
            }
        }
        final List<Object> moons = GalacticraftPlanetLoader.readGalaxyRegistry(
                "getRegisteredMoons", "registeredMoons", "moons");
        for (Object moon : moons) {
            final String parentId = GalacticraftPlanetLoader.resolveParentId(
                    moon, CelestialType.SATELLITE, GalacticraftPlanetLoader.NAMESPACE);
            if (registerIfAbsent(moon, parentId) == CODE_REGISTERED) {
                registered++;
            }
        }

        InterstellarTravel.logger.info("[兼容层/ExtraPlanets] 新增登记星系附属天体 {} 个，"
                + "用 API 数据刷新 {} 个（API 可用={}）",
                Integer.valueOf(registered), Integer.valueOf(refreshed),
                Boolean.valueOf(apiAvailable));
    }

    /** 汇总统计，便于整合包排查（例如维度 id 没读到的星球）。 */
    public static void postInit() {
        if (!isLoaded() || REGISTERED_IDS.isEmpty()) {
            return;
        }
        int missingDimension = 0;
        for (String id : REGISTERED_IDS) {
            final ICelestialBody body = CelestialRegistry.INSTANCE.get(id);
            if (body != null && (body.getDimensionId() == null || body.getDimensionId().isEmpty())) {
                missingDimension++;
            }
        }
        InterstellarTravel.logger.info("[兼容层/ExtraPlanets] 共登记 {} 个附属天体，其中 {} 个未能解析维度 id",
                Integer.valueOf(REGISTERED_IDS.size()), Integer.valueOf(missingDimension));
        if (missingDimension > 0) {
            InterstellarTravel.logger.warn("[兼容层/ExtraPlanets] 有 {} 个附属星球解析不出维度 id："
                    + "它们在虚拟地图上可导航，但无法把表面重力写入对应维度。"
                    + "请用真实 jar 核对 CelestialBody#getDimensionID()", Integer.valueOf(missingDimension));
        }
    }

    public static boolean isLoaded() {
        try {
            return Loader.isModLoaded(MODID);
        } catch (Throwable t) {
            return false;
        }
    }

    /* =====================================================================
     *  API 探测
     * ===================================================================== */

    /**
     * 反射访问 {@code extraplanets.api}。
     *
     * @return API 直接给出的星球 / 卫星对象；一个候选类都找不到时返回空表（并打完 TODO 日志后优雅退出）
     */
    private static List<Object> probeApi() {
        final List<Object> bodies = new ArrayList<Object>();
        apiAvailable = false;

        for (String className : API_CLASSES) {
            final Class<?> api = ReflectHelper.findClass(className);
            if (api == null) {
                continue;
            }
            apiAvailable = true;
            InterstellarTravel.logger.info("[兼容层/ExtraPlanets] 找到 API 类 {}", className);

            for (String name : API_COLLECTION_NAMES) {
                Object value = ReflectHelper.invokeStatic(api, name, null, null);
                if (value == null) {
                    value = ReflectHelper.getStaticField(api, name);
                }
                if (value == null) {
                    final Object instance = ReflectHelper.getStaticField(api, "INSTANCE");
                    if (instance != null) {
                        value = ReflectHelper.invokeNoArg(instance, name);
                    }
                }
                if (value != null) {
                    bodies.addAll(ReflectHelper.asList(value));
                }
            }
        }

        if (!apiAvailable) {
            // TODO(ExtraPlanets): 未能定位 extraplanets.api 的入口类。
            // 目前可用的信息不足（不同大版本包名 / 类名都不同），因此这里优雅退出，
            // 不影响加载，也仍然靠 GalaxyRegistry 回退路径把 EP 的星球登记进来。
            InterstellarTravel.logger.warn("[兼容层/ExtraPlanets] 未找到 extraplanets.api 下的任何候选入口类 "
                    + "{}；将只使用星系 GalaxyRegistry 回退路径（TODO(ExtraPlanets)：核对真实 jar 的 API 包名）",
                    java.util.Arrays.toString(API_CLASSES));
        }
        return bodies;
    }

    /* =====================================================================
     *  登记
     * ===================================================================== */

    /**
     * 把星系注册表里的一个天体登记进来（若尚未登记）。
     *
     * @param forcedParentId 卫星的强制中心天体 id
     * @return 见 {@link #registerOrRefresh} 的返回码约定
     */
    private static int registerIfAbsent(Object gcBody, String forcedParentId) {
        if (gcBody == null) {
            return CODE_SKIPPED;
        }
        try {
            final ICelestialBody body = build(gcBody, forcedParentId);
            if (body == null) {
                return CODE_SKIPPED;
            }
            if (CelestialRegistry.INSTANCE.contains(body.getId())) {
                // 说明它已经在 GalacticraftCompat.init() 里被登记过了（EP 的星球同时也注册在
                // 星系的 GalaxyRegistry 中），这里不重复登记。
                ReflectHelper.debug("附属天体已由星系读取阶段登记，跳过: " + body.getId());
                return CODE_SKIPPED;
            }
            CelestialRegistry.INSTANCE.register(body);
            REGISTERED_IDS.add(body.getId());
            InterstellarTravel.logger.debug("[兼容层/ExtraPlanets] 登记 {}", body.getId());
            return CODE_REGISTERED;
        } catch (Throwable t) {
            // 单颗星球失败不影响其它星球
            InterstellarTravel.logger.warn("[兼容层/ExtraPlanets] 登记附属天体失败：{}", t.toString());
            return CODE_SKIPPED;
        }
    }

    /**
     * 主路径：用 {@code extraplanets.api} 给出的对象重新推导并登记。
     *
     * <p>EP 的星球通常已经在 {@link GalacticraftCompat#init()} 读取 {@code GalaxyRegistry}
     * 时被登记过；用 API 对象再推一遍的目的是吃到 EP 自己挂在对象上的 getter
     * （气压 / 腐蚀性 / 质量 / 维度），从而修正星系本体推导规则的近似值。</p>
     *
     * <p>「先注销再登记」在本阶段是安全的：飞船 / 导航数据此时还没有引用任何天体
     * （飞船注册表为空，服务端 tick 尚未开始）。</p>
     *
     * @return {@link #CODE_REGISTERED} 新登记、{@link #CODE_REFRESHED} 覆盖已有、{@link #CODE_SKIPPED} 跳过
     */
    private static int registerOrRefresh(Object gcBody, String forcedParentId) {
        if (gcBody == null) {
            return CODE_SKIPPED;
        }
        try {
            final ICelestialBody body = build(gcBody, forcedParentId);
            if (body == null) {
                return CODE_SKIPPED;
            }
            final boolean existing = CelestialRegistry.INSTANCE.contains(body.getId());
            if (existing) {
                CelestialRegistry.INSTANCE.unregister(body.getId());
            }
            CelestialRegistry.INSTANCE.register(body);
            REGISTERED_IDS.add(body.getId());
            if (existing) {
                InterstellarTravel.logger.debug("[兼容层/ExtraPlanets] 已用 API 数据刷新 {}", body.getId());
                return CODE_REFRESHED;
            }
            InterstellarTravel.logger.debug("[兼容层/ExtraPlanets] 登记 {}", body.getId());
            return CODE_REGISTERED;
        } catch (Throwable t) {
            InterstellarTravel.logger.warn("[兼容层/ExtraPlanets] 刷新附属天体失败：{}", t.toString());
            return CODE_SKIPPED;
        }
    }

    /** 由反射拿到的星系天体构建本模组天体（含恒星系归属推导）。 */
    private static ICelestialBody build(Object gcBody, String forcedParentId) {
        final CelestialType type = GalacticraftPlanetLoader.detectType(gcBody);
        final String parentId = forcedParentId != null ? forcedParentId
                : GalacticraftPlanetLoader.resolveParentId(
                        gcBody, type, GalacticraftPlanetLoader.NAMESPACE);

        String systemId = null;
        if (parentId != null) {
            final ICelestialBody parent = CelestialRegistry.INSTANCE.get(parentId);
            if (parent != null) {
                systemId = parent.getStarSystemId();
            }
        }
        if (systemId == null) {
            systemId = GalacticraftCompat.resolveStarSystemId(gcBody);
        }

        // 命名空间沿用 galacticraft：星系本体与全部附属模组的星球共用同一个注册表命名空间，
        // 这样同一个天体在两条读取路径（星系本体 / 附属）下得到的 id 完全一致，不会重复登记。
        return GalacticraftPlanetLoader.fromGalacticraft(
                gcBody, systemId, GalacticraftPlanetLoader.NAMESPACE, null, parentId);
    }

    /** 由本兼容层登记的天体 id。 */
    public static Set<String> registeredIds() {
        return Collections.unmodifiableSet(REGISTERED_IDS);
    }

    /** {@code extraplanets.api} 是否可用（false 表示只走了 GalaxyRegistry 回退路径）。 */
    public static boolean isApiAvailable() {
        return apiAvailable;
    }
}
