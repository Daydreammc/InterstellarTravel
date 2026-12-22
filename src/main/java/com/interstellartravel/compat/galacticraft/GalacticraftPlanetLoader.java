package com.interstellartravel.compat.galacticraft;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import com.interstellartravel.api.celestial.CelestialBody;
import com.interstellartravel.api.celestial.CelestialType;
import com.interstellartravel.api.celestial.ICelestialBody;
import com.interstellartravel.compat.ReflectHelper;
import com.interstellartravel.math.Constants;
import com.interstellartravel.core.celestial.CelestialRegistry;
import com.interstellartravel.core.celestial.SolarSystemIds;

import net.minecraftforge.common.DimensionManager;

/**
 * 「星系天体 → {@link ICelestialBody}」的映射工具（设定文档十七 / 十三）。
 *
 * <p>所有对星系 API 的读取都经过 {@link ReflectHelper}，因此本类<b>不依赖</b>
 * {@code micdoodle8.*} 的编译期存在。</p>
 *
 * <h2>字段推导规则（文档十三「星球预设内容列表」）</h2>
 * <table border="1">
 *   <tr><th>本模组字段</th><th>星系来源</th><th>推导规则</th></tr>
 *   <tr><td>id</td><td>无</td><td>{@code 命名空间 + ":" + 星系内部名}，星系内部名优先取
 *       {@code bodyName} 字段（机器名），退化为 {@code getTranslationKey()} 去掉前缀</td></tr>
 *   <tr><td>displayName</td><td>{@code getTranslationKey()}</td><td>直接沿用星系自己的 lang key
 *       （文档十三：其它模组中的星球使用其本身的名称 / 材质）</td></tr>
 *   <tr><td>type</td><td>类名</td><td>继承链里出现 {@code Star} → STAR、{@code Moon} → SATELLITE、
 *       {@code Planet} → PLANET</td></tr>
 *   <tr><td>radius R</td><td>{@code getRelativeSize()}</td><td>星系给的相对大小就定义为半径（1.0 = 地球）。
 *       缺失或 ≤ 0 时取 1.0</td></tr>
 *   <tr><td>mass M</td><td>无（星系 API 不提供质量）</td><td>见 {@link #readMass}</td></tr>
 *   <tr><td>轨道 a / c</td><td>{@code getOrbit()}</td><td>a = 半长轴，c = a × 离心率；
 *       退化为 {@code getRelativeDistance()}</td></tr>
 *   <tr><td>dimensionId</td><td>{@code getDimensionID()}</td><td>再用 Forge 的
 *       {@link DimensionManager#getProviderType(int)} 反查注册名</td></tr>
 *   <tr><td>pressure</td><td>{@code getPressure()} 等候选</td><td><b>无数据时用 0.0</b>
 *       （文档要求；0 表示不触发「外壳强度 &lt; 气压 × 气压载荷倍率」损坏判定）</td></tr>
 *   <tr><td>corrosive</td><td>{@code getCorrosive()} 等候选</td><td>无数据时 false</td></tr>
 *   <tr><td>gameStage</td><td>{@code getTierRequirement()} / {@code getReachable()}</td>
 *       <td>见 {@link #readGameStage}</td></tr>
 *   <tr><td>texture</td><td>{@code getTexture()} 等候选</td><td>取不到就留 {@code null}，
 *       表示「使用星系自身的材质」（文档十三）</td></tr>
 * </table>
 */
public final class GalacticraftPlanetLoader {

    private GalacticraftPlanetLoader() {}

    /** 星系天体统一使用的 id 命名空间。 */
    public static final String NAMESPACE = "galacticraft";

    /** 星系天体注册表的反射目标。 */
    public static final String GALAXY_REGISTRY_CLASS =
            "micdoodle8.mods.galacticraft.api.galaxies.GalaxyRegistry";

    /** 取不到恒星系时的兜底恒星系 id。 */
    public static final String DEFAULT_STAR_SYSTEM_ID = CelestialRegistry.DEFAULT_STAR_SYSTEM_ID;

    /** GameStages 阶段名前缀：`galacticraft:tier_N`。 */
    public static final String STAGE_PREFIX = "galacticraft:tier_";

    /** 星系里「不可到达」的星球使用的阶段名（没有任何玩家会拥有它，因此永远未解锁）。 */
    public static final String STAGE_UNREACHABLE = "galacticraft:unreachable";

    /**
     * 【推导参数】质量下限。
     *
     * <p>文档 3.4：引力范围 = 10 × √M。若 M &lt;= 0 则引力范围为 0，
     * 飞船在该天体附近永远无法被捕获、也无法停泊。真实质量极小的卫星（火卫一之类）
     * 因此统一抬到本下限。</p>
     */
    public static final double MIN_MASS = 0.1D;

    /** 【推导参数】半径下限，避免 g = M / R² 出现除零 / 天文数字。 */
    public static final double MIN_RADIUS = 0.05D;

    /**
     * 已知天体的预设质量表。
     *
     * <p>【推导参数】星系 API <b>不提供质量</b>，只提供相对大小（≈ 半径 R）。
     * 文档 3.2 给出地球 M = 32、R = 1。这里的预设值取「真实质量比 × 32」，
     * 未列入表中的天体按 {@link #readMass} 的等密度假设推导。</p>
     *
     * <p>键是星系内部小写名（{@code bodyName}），例如 {@code overworld}、{@code moon}。</p>
     */
    private static final Map<String, Double> PRESET_MASS = new LinkedHashMap<String, Double>();

    /**
     * 阶段名覆盖表：服务器整合包可以直接改写某个星球的解锁阶段。
     * 也可以通过 {@code CelestialEvent.Register} 事件在注册后修改。
     */
    private static final Map<String, String> GAME_STAGE_OVERRIDES =
            new ConcurrentHashMap<String, String>();

    /** 反射读到的「本模组天体 id → 星系维度数字 id」缓存，供 postInit 写重力用。 */
    private static final Map<String, Integer> BODY_DIMENSION_IDS =
            new ConcurrentHashMap<String, Integer>();

    static {
        PRESET_MASS.put("overworld", Constants.EARTH_MASS);   // 32（文档 3.2）
        PRESET_MASS.put("moon", 0.39D);
        PRESET_MASS.put("mars", 3.4D);
        PRESET_MASS.put("venus", 26.0D);
        PRESET_MASS.put("mercury", 1.76D);
        PRESET_MASS.put("asteroids", 0.9D);
        PRESET_MASS.put("ceres", 0.03D);
        PRESET_MASS.put("jupiter", 10160.0D);
        PRESET_MASS.put("saturn", 3040.0D);
        PRESET_MASS.put("uranus", 464.0D);
        PRESET_MASS.put("neptune", 544.0D);
        PRESET_MASS.put("pluto", 0.42D);
        PRESET_MASS.put("io", 0.28D);
        PRESET_MASS.put("europa", 0.15D);
        PRESET_MASS.put("ganymede", 0.47D);
        PRESET_MASS.put("callisto", 0.34D);
        PRESET_MASS.put("titan", 4.3D);
        PRESET_MASS.put("phobos", 0.1D);
        PRESET_MASS.put("deimos", 0.1D);
        PRESET_MASS.put("enceladus", 0.1D);
        PRESET_MASS.put("triton", 0.6D);
        PRESET_MASS.put("kuiper_belt", 0.5D);
    }

    /* =====================================================================
     *  主入口
     * ===================================================================== */

    /**
     * 把一个反射拿到的星系天体（{@code micdoodle8.mods.galacticraft.api.galaxies.CelestialBody}
     * 及其子类）映射成本模组的 {@link ICelestialBody}。
     *
     * @param gcBody       星系天体对象（反射拿到，因此类型是 {@link Object}）
     * @param starSystemId 所属恒星系 id（可为 null）
     * @return 映射结果；任何一步推导失败都返回 {@code null}（调用方记录 debug 日志并跳过该星球）
     */
    public static ICelestialBody fromGalacticraft(Object gcBody, String starSystemId) {
        return fromGalacticraft(gcBody, starSystemId, NAMESPACE, null, null);
    }

    /**
     * 完整版本。
     *
     * @param namespace       id 命名空间（默认 {@link #NAMESPACE}）
     * @param forcedType      强制天体类型（例如星系把它自己的中心恒星也当成 CelestialBody）
     * @param forcedParentId  强制中心天体 id（卫星用它指向已登记的行星）
     */
    public static ICelestialBody fromGalacticraft(Object gcBody, String starSystemId,
                                                  String namespace, CelestialType forcedType,
                                                  String forcedParentId) {
        if (gcBody == null) {
            return null;
        }
        final String bodyName = readBodyName(gcBody);
        if (bodyName == null) {
            ReflectHelper.debug("跳过无法读取内部名的星系天体: " + gcBody.getClass().getName());
            return null;
        }

        final String ns = (namespace == null || namespace.isEmpty()) ? NAMESPACE : namespace;
        final CelestialType type = forcedType != null ? forcedType : detectType(gcBody);
        starSystemId = SolarSystemIds.system(starSystemId);
        boolean solar = DEFAULT_STAR_SYSTEM_ID.equals(starSystemId);
        String sourceId = idOf(bodyName, ns);
        String id = solar ? SolarSystemIds.body(sourceId) : sourceId;
        String parentId = forcedParentId != null
                ? forcedParentId : resolveParentId(gcBody, type, ns);
        if (solar) parentId = SolarSystemIds.body(parentId);
        if (type == CelestialType.PLANET && parentId == null) {
            var system = CelestialRegistry.INSTANCE.getStarSystem(starSystemId);
            if (system != null) parentId = system.getCentralBodyId();
        }

        final double radius = readRadius(gcBody);
        final double mass = readMass(gcBody, bodyName, radius);

        double semiMajorAxis = readSemiMajorAxis(gcBody, type);
        if (semiMajorAxis <= 0.0D) {
            semiMajorAxis = 1.0D;   // 【推导参数】兜底，避免 a = 0 导致轨道退化为一个点
        }
        final double eccentricity = readEccentricity(gcBody);
        // c 必须小于 a（c >= a 时椭圆退化），因此夹在 [0, 0.95a]
        final double focalDistance = Math.max(0.0D,
                Math.min(semiMajorAxis * eccentricity, semiMajorAxis * 0.95D));

        // 相位：星系 getPhaseShift() 单位是弧度，正好对应轨道初始相位
        final double phase = ReflectHelper.asDouble(
                ReflectHelper.invokeNoArg(gcBody, "getPhaseShift"), 0.0D);

        final int orbitDirection = readOrbitDirection(gcBody);
        final Integer dimensionId = readDimensionId(gcBody);
        final String dimensionIdString = dimensionIdString(dimensionId);

        final CelestialBody body;
        try {
            ICelestialBody builtin = sourceId.equals(id) ? null : CelestialRegistry.INSTANCE.get(id);
            if (builtin != null && builtin.getType() == type) {
                // Keep physical units and display name, but use GC's actual world and unlock rules.
                String icon = readTexture(gcBody);
                body = CelestialBody.builder(id,builtin.getDisplayName(),type)
                        .starSystem(starSystemId).parent(builtin.getParentId())
                        .mass(builtin.getMass()).radius(builtin.getRadius())
                        .orbit(builtin.getSemiMajorAxis(),builtin.getFocalDistance(),builtin.getOrbitDirection())
                        .orbitPhase(builtin.getOrbitPhase()).terrainPreset(builtin.getTerrainPreset())
                        .texture(icon == null || icon.isEmpty() ? builtin.getTexture() : icon)
                        .dimension(dimensionIdString == null ? builtin.getDimensionId() : dimensionIdString)
                        .gameStage(readGameStage(gcBody,bodyName,type))
                        .pressure(builtin.getPressure()).corrosive(builtin.isCorrosive() || readCorrosive(gcBody)).build();
            } else body = CelestialBody.builder(id, readDisplayName(gcBody, bodyName), type)
                    .mass(mass)
                    .radius(radius)
                    .parent(parentId)
                    .orbit(semiMajorAxis, focalDistance, orbitDirection)
                    .orbitPhase(phase)
                    .starSystem(starSystemId)
                    .dimension(dimensionIdString)
                    .gameStage(readGameStage(gcBody, bodyName, type))
                    .pressure(readPressure(gcBody))
                    .corrosive(readCorrosive(gcBody))
                    .texture(readTexture(gcBody))
                    .build();
        } catch (Throwable t) {
            // 例如 id 为空、质量为负之类；绝不让它冒泡
            ReflectHelper.debug("构建天体失败 " + id + " : " + t);
            return null;
        }

        if (dimensionId != null) {
            BODY_DIMENSION_IDS.put(sourceId, dimensionId);
            BODY_DIMENSION_IDS.put(id, dimensionId);
        } else {
            BODY_DIMENSION_IDS.remove(sourceId);
            BODY_DIMENSION_IDS.remove(id);
        }
        ReflectHelper.debug("星系天体 -> " + id + " [" + type + "] M=" + mass + " R=" + radius
                + " a=" + semiMajorAxis + " dim=" + dimensionIdString + " stage=" + body.getGameStage());
        return body;
    }

    /* =====================================================================
     *  读取星系的注册表
     * ===================================================================== */

    /**
     * 读取 {@code GalaxyRegistry} 里的集合。
     *
     * <p>任务书里把 {@code getRegisteredPlanets()} 写成了「静态字段」，而真实星系 API 里
     * 它同时可能以方法或字段的形式存在，因此这里四条路径全试一遍（静态方法 → 实例方法 →
     * 同名字段 → 候选字段名），失败返回空表。</p>
     *
     * @param methodName      方法名，例如 {@code getRegisteredPlanets}
     * @param fieldCandidates 字段名候选，例如 {@code registeredPlanets}、{@code planets}
     */
    public static List<Object> readGalaxyRegistry(String methodName, String... fieldCandidates) {
        final Class<?> registry = ReflectHelper.findClass(GALAXY_REGISTRY_CLASS);
        if (registry == null) {
            return Collections.emptyList();
        }

        Object value = ReflectHelper.invokeStatic(registry, methodName, null, null);
        if (value == null) {
            final Object instance = ReflectHelper.getStaticField(registry, "INSTANCE");
            if (instance != null) {
                value = ReflectHelper.invokeNoArg(instance, methodName);
            }
        }
        if (value == null) {
            value = ReflectHelper.getStaticField(registry, methodName);
        }
        if (value == null && fieldCandidates != null) {
            for (String field : fieldCandidates) {
                value = ReflectHelper.getStaticField(registry, field);
                if (value != null) {
                    break;
                }
            }
        }
        if (value == null) {
            return Collections.emptyList();
        }
        return ReflectHelper.asList(value);
    }

    /* =====================================================================
     *  字段推导
     * ===================================================================== */

    /** 星系天体的内部机器名（{@code bodyName} 字段 → lang key 去前缀）。 */
    public static String readBodyName(Object gcBody) {
        if (gcBody == null) {
            return null;
        }
        final Object rawField = ReflectHelper.getField(gcBody, "bodyName");
        if (rawField instanceof String && !((String) rawField).isEmpty()) {
            return sanitize((String) rawField);
        }
        final Object translationKey = ReflectHelper.invokeFirst(gcBody,
                "getTranslationKey", "getTranslationKey", "getName");
        if (translationKey instanceof String && !((String) translationKey).isEmpty()) {
            return sanitize(stripPrefix((String) translationKey));
        }
        return null;
    }

    /** 显示名：优先用星系自己的 lang key，让客户端本地化（文档十三）。 */
    public static String readDisplayName(Object gcBody, String fallback) {
        final Object translationKey = ReflectHelper.invokeFirst(gcBody, "getTranslationKey", "getTranslationKey");
        if (translationKey instanceof String && !((String) translationKey).isEmpty()) {
            return (String) translationKey;
        }
        return fallback;
    }

    /** 天体类型：按继承链上的简单类名判断。 */
    public static CelestialType detectType(Object gcBody) {
        if (gcBody == null) {
            return CelestialType.PLANET;
        }
        for (Class<?> c = gcBody.getClass(); c != null; c = c.getSuperclass()) {
            final String simple = c.getSimpleName();
            if ("Star".equals(simple)) {
                return CelestialType.STAR;
            }
            if ("Moon".equals(simple)) {
                return CelestialType.SATELLITE;
            }
            if ("Planet".equals(simple)) {
                return CelestialType.PLANET;
            }
        }
        // 退一步：能拿到父天体的就是卫星
        return ReflectHelper.invokeFirst(gcBody, "getParent", "getParentPlanet") != null
                ? CelestialType.SATELLITE : CelestialType.PLANET;
    }

    /**
     * 由星系的父子关系推出中心天体 id。
     *
     * <p>卫星 → {@code getParent()} / {@code getParentPlanet()} 指向的行星；
     * 行星 → 其恒星系的主星（由 {@code GalacticraftCompat} 强制传入，避免多绕一层反射）。</p>
     */
    public static String resolveParentId(Object gcBody, CelestialType type, String namespace) {
        if (type != CelestialType.SATELLITE) {
            return null;
        }
        final Object parent = ReflectHelper.invokeFirst(gcBody, "getParent", "getParentPlanet");
        final String parentName = readBodyName(parent);
        if (parentName == null) {
            return null;
        }
        final String ns = (namespace == null || namespace.isEmpty()) ? NAMESPACE : namespace;
        String id = idOf(parentName, ns);
        return DEFAULT_STAR_SYSTEM_ID.equals(GalacticraftCompat.resolveStarSystemId(parent))
                ? SolarSystemIds.body(id) : id;
    }

    /** 半径 R：星系给的「相对大小」直接当作半径（1.0 = 地球半径）。 */
    public static double readRadius(Object gcBody) {
        final double size = ReflectHelper.asDouble(
                ReflectHelper.invokeFirst(gcBody, "getRelativeSize", "getSize", "getRadius"), 0.0D);
        return size > 0.0D ? Math.max(size, MIN_RADIUS) : 1.0D;
    }

    /**
     * 质量 M 的推导规则（星系不提供质量）。
     *
     * <ol>
     *   <li>命中 {@link #PRESET_MASS} 预设表 → 用预设值（真实质量比 × 32）；</li>
     *   <li>否则假设<b>与地球等密度</b>：{@code M = M_earth × (R / R_earth)³}，
     *       即 {@code 32 × R³}。该式与文档 3.2 的地球参数（M=32, R=1）自洽；</li>
     *   <li>最后统一抬到 {@link #MIN_MASS} 以上，保证文档 3.4 的引力范围不为 0。</li>
     * </ol>
     */
    public static double readMass(Object gcBody, String bodyName, double radius) {
        final String key = bodyName == null ? "" : bodyName.toLowerCase(Locale.ROOT);
        final Double preset = PRESET_MASS.get(key);
        final double mass = preset != null
                ? preset.doubleValue()
                : Constants.EARTH_MASS * radius * radius * radius;
        return Math.max(mass, MIN_MASS);
    }

    /** 轨道半长轴 a（Au）：{@code getOrbit().getSemiMajorAxis()} → {@code getRelativeDistance()}。 */
    public static double readSemiMajorAxis(Object gcBody, CelestialType type) {
        final Object orbit = ReflectHelper.invokeNoArg(gcBody, "getOrbit");
        if (orbit != null) {
            final double a = ReflectHelper.asDouble(
                    ReflectHelper.invokeNoArg(orbit, "getSemiMajorAxis"), 0.0D);
            if (a > 0.0D) {
                return a;
            }
        }
        // 部分版本只有 getRelativeDistance(double fromPos)：传 0 表示「相对恒星的距离」
        final double relative = ReflectHelper.asDouble(ReflectHelper.invoke(gcBody,
                "getRelativeDistance", new Class<?>[] { double.class }, new Object[] { Double.valueOf(0.0D) }),
                0.0D);
        if (relative > 0.0D) {
            return relative;
        }
        return ReflectHelper.asDouble(ReflectHelper.invokeNoArg(gcBody, "getRelativeDistance"), 0.0D);
    }

    /** 轨道离心率：{@code getOrbit().getEccentricity()}，取不到按圆轨道（0）处理。 */
    public static double readEccentricity(Object gcBody) {
        final Object orbit = ReflectHelper.invokeNoArg(gcBody, "getOrbit");
        if (orbit == null) {
            return 0.0D;
        }
        final double e = ReflectHelper.asDouble(
                ReflectHelper.invokeNoArg(orbit, "getEccentricity"), 0.0D);
        return (e > 0.0D && e < 1.0D) ? e : 0.0D;
    }

    /** 公转方向：取不到一律按 +1（逆时针）。 */
    public static int readOrbitDirection(Object gcBody) {
        final Object orbit = ReflectHelper.invokeNoArg(gcBody, "getOrbit");
        if (orbit != null) {
            final Object clockwise = ReflectHelper.invokeNoArg(orbit, "isClockwise");
            if (clockwise instanceof Boolean) {
                return ((Boolean) clockwise).booleanValue() ? -1 : 1;
            }
        }
        return 1;
    }

    /** GC defaults to -1 for an unconfigured planet. Forge also registers -1 as the Nether. */
    public static Integer readDimensionId(Object gcBody) {
        if (gcBody == null || Boolean.FALSE.equals(ReflectHelper.invokeNoArg(gcBody, "isReachable"))) return null;
        Object raw = ReflectHelper.invokeFirst(gcBody, "getDimensionID", "getDimensionId", "getDimension");
        if (raw == null) raw = ReflectHelper.getField(gcBody, "dimensionID");
        int value = ReflectHelper.asInt(raw, Integer.MIN_VALUE);
        return value == Integer.MIN_VALUE || value == -1 ? null : value;
    }

    /**
     * 维度数字 id → Forge 的维度注册名（例如 {@code moon}）。
     *
     * <p>拿不到名字就退化为数字字符串，保证 {@link ICelestialBody#getDimensionId()} 永远能表达
     * 「这个星球在哪个维度」。</p>
     */
    public static String dimensionIdString(Integer dimensionId) {
        if (dimensionId == null) {
            return null;
        }
        try {
            // 维度未注册时 getProviderType 会抛异常，因此必须包住
            final Object type = DimensionManager.getProviderType(dimensionId.intValue());
            if (type != null) {
                final Object name = ReflectHelper.invokeFirst(type, "getName", "getResourcePath");
                if (name instanceof String && !((String) name).isEmpty()) {
                    return (String) name;
                }
                return String.valueOf(type);
            }
        } catch (Throwable ignored) {
            // 交给下面的兜底
        }
        return String.valueOf(dimensionId);
    }

    /** 已知天体 id → 维度数字 id（由本类在映射时填充）。 */
    public static Integer dimensionIdOf(String bodyId) {
        return bodyId == null ? null : BODY_DIMENSION_IDS.get(bodyId);
    }

    /** 全部已记录的「天体 id → 维度 id」。 */
    public static Map<String, Integer> dimensionIds() {
        return Collections.unmodifiableMap(BODY_DIMENSION_IDS);
    }

    /**
     * 气压 press（文档十三：星球预设内容之一）。
     *
     * <p>按任务书要求：<b>无数据时用默认 0.0</b>。0 表示该星球不会触发
     * 「外壳强度 &lt; 气压 × 气压载荷倍率」的火箭损坏判定。</p>
     */
    public static double readPressure(Object gcBody) {
        final Object raw = ReflectHelper.invokeFirst(gcBody,
                "getPressure", "getAtmosphericPressure", "getAtmospherePressure", "getAirPressure");
        if (raw instanceof Number) {
            final double value = ((Number) raw).doubleValue();
            return value > 0.0D ? value : 0.0D;
        }
        final Object field = ReflectHelper.getField(gcBody, "pressure");
        if (field instanceof Number) {
            final double value = ((Number) field).doubleValue();
            return value > 0.0D ? value : 0.0D;
        }
        return 0.0D;
    }

    /** 腐蚀性（文档十三：corrosive，配合「耐腐蚀」强化属性）。无数据时 false。 */
    public static boolean readCorrosive(Object gcBody) {
        final Object raw = ReflectHelper.invokeFirst(gcBody,
                "getCorrosive", "isCorrosive", "getCorrosion", "hasCorrosiveAtmosphere");
        if (raw instanceof Boolean) {
            return ((Boolean) raw).booleanValue();
        }
        final Object field = ReflectHelper.getField(gcBody, "corrosive");
        return field instanceof Boolean && ((Boolean) field).booleanValue();
    }

    /** 外观材质：取不到返回 {@code null}，语义是「使用星系自身的材质」（文档十三）。 */
    public static String readTexture(Object gcBody) {
        final Object raw = ReflectHelper.invokeFirst(gcBody,
                "getBodyIcon", "getTexture", "getPlanetIcon", "getIcon");
        if (raw == null) {
            return null;
        }
        return String.valueOf(raw);
    }

    /**
     * 解锁所需的 GameStages 阶段名（文档 5.1 / 7.1）。
     *
     * <p>规则：</p>
     * <ol>
     *   <li>{@link #GAME_STAGE_OVERRIDES} 里有覆盖 → 用它；</li>
     *   <li>恒星（STAR）永远解锁（{@code null} = 无需阶段）——恒星维度是伤害区，必须能进去；</li>
     *   <li>星系标记为「不可到达」的非恒星天体 → {@link #STAGE_UNREACHABLE}，
     *       没有任何玩家会拥有这个阶段，于是它永远处于未解锁状态（文档 7.1）；</li>
     *   <li>其余按火箭等级：{@code galacticraft:tier_N}，N 为 0 时无需阶段。</li>
     * </ol>
     */
    public static String readGameStage(Object gcBody, String bodyName, CelestialType type) {
        final String key = bodyName == null ? "" : bodyName.toLowerCase(Locale.ROOT);
        final String override = GAME_STAGE_OVERRIDES.get(key);
        if (override != null) {
            return override.isEmpty() ? null : override;
        }
        if (type == CelestialType.STAR) {
            return null;
        }
        final Object reachable = ReflectHelper.invokeFirst(gcBody, "getReachable", "isReachable");
        if (reachable instanceof Boolean && !((Boolean) reachable).booleanValue()) {
            return STAGE_UNREACHABLE;
        }
        final int tier = ReflectHelper.asInt(ReflectHelper.invokeFirst(gcBody,
                "getTierRequirement", "getTier"), 0);
        return tier > 0 ? STAGE_PREFIX + tier : null;
    }

    /* =====================================================================
     *  覆盖入口 / 工具
     * ===================================================================== */

    /** 覆盖某个星系天体的质量（整合包调平衡用）。 */
    public static void overrideMass(String bodyName, double mass) {
        if (bodyName != null) {
            PRESET_MASS.put(bodyName.toLowerCase(Locale.ROOT), Math.max(mass, MIN_MASS));
        }
    }

    /** 覆盖某个星系天体的解锁阶段（传 {@code null} 或空串表示「无需解锁」）。 */
    public static void overrideGameStage(String bodyName, String stage) {
        if (bodyName != null) {
            GAME_STAGE_OVERRIDES.put(bodyName.toLowerCase(Locale.ROOT), stage == null ? "" : stage);
        }
    }

    /** 组装天体 id：{@code 命名空间:内部名}。 */
    public static String idOf(String bodyName, String namespace) {
        final String ns = (namespace == null || namespace.isEmpty()) ? NAMESPACE : namespace;
        return ns + ":" + sanitize(bodyName);
    }

    /** 只保留 {@code [a-z0-9_]}，用于把第三方名字变成稳定的 id。 */
    public static String sanitize(String raw) {
        if (raw == null) {
            return "";
        }
        final String lower = raw.toLowerCase(Locale.ROOT).trim();
        final StringBuilder sb = new StringBuilder(lower.length());
        for (int i = 0; i < lower.length(); i++) {
            final char c = lower.charAt(i);
            sb.append((c >= 'a' && c <= 'z') || (c >= '0' && c <= '9') || c == '_' ? c : '_');
        }
        return sb.toString();
    }

    /** 去掉 lang key 的前缀，例如 {@code planet.overworld} → {@code overworld}。 */
    public static String stripPrefix(String langKey) {
        if (langKey == null) {
            return null;
        }
        final int dot = langKey.lastIndexOf('.');
        return dot >= 0 && dot + 1 < langKey.length() ? langKey.substring(dot + 1) : langKey;
    }

    /** 供调试：当前预设质量表。 */
    public static Map<String, Double> presetMasses() {
        return Collections.unmodifiableMap(new LinkedHashMap<String, Double>(PRESET_MASS));
    }

    /** 供调试 / 外部工具：把任意集合规整成 List（转发到 ReflectHelper）。 */
    public static List<Object> asObjectList(Object value) {
        return new ArrayList<Object>(ReflectHelper.asList(value));
    }
}
