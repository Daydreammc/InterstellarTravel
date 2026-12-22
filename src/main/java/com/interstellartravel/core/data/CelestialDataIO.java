package com.interstellartravel.core.data;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.interstellartravel.api.celestial.CelestialType;
import com.interstellartravel.api.celestial.ICelestialBody;
import com.interstellartravel.math.Constants;
import com.interstellartravel.math.GravityMath;
import com.interstellartravel.math.OrbitMath;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;

/**
 * 天体数据的 NBT 读写工具（供 {@code CelestialRegistry} 与星系兼容层使用）。
 *
 * <p>本类只读 {@link ICelestialBody} 接口、只写 {@code setPosition(...)}，
 * 因此对「只提供接口」的外部天体实现同样安全。</p>
 *
 * <h2>字段映射 —— 设定文档「十三、星球预设内容列表」</h2>
 * <pre>
 *   质量        M               -> "Mass"            double
 *   半径        R               -> "Radius"          double
 *   位置/轨道：
 *       恒星                    -> "X" "Y" "Z"       double（Au）
 *       行星、卫星              -> "Parent" "SemiMajorAxis" "FocalDistance" "OrbitDirection"
 *       小行星带/星云           -> "Parent" "RadialExtent"
 *   游戏阶段    gamestage       -> "GameStage"       String
 *   星球外观    材质            -> "Texture"         String
 *   气压        press           -> "Pressure"        double
 *   腐蚀性      corrosive       -> "Corrosive"       boolean
 *   重力加速度  g               -> 不写入 NBT。文档明确要求「g 根据 M 和 R 计算后
 *                                  直接存储在星球信息中，不需要设置」，
 *                                  因此落盘只存 M、R，g 由
 *                                  {@link #computeSurfaceGravity(double, double)} 运行期缓存。
 * </pre>
 *
 * <p>「轨道推进用的平近点角」不属于 {@link ICelestialBody} 接口，由
 * {@code CelestialRegistry} 自己持有，通过 {@link #writeBody(ICelestialBody, double, double)}
 * 一起落盘。</p>
 */
public final class CelestialDataIO {

    private CelestialDataIO() {}

    /* =====================================================================
     *  NBT 键名（集中管理，避免各处写错字符串）
     * ===================================================================== */

    public static final String KEY_ID = "Id";
    public static final String KEY_NAME = "DisplayName";
    public static final String KEY_TYPE = "Type";
    public static final String KEY_MASS = "Mass";
    public static final String KEY_RADIUS = "Radius";
    public static final String KEY_X = "X";
    public static final String KEY_Y = "Y";
    public static final String KEY_Z = "Z";
    public static final String KEY_PARENT = "Parent";
    public static final String KEY_SEMI_MAJOR_AXIS = "SemiMajorAxis";
    public static final String KEY_FOCAL_DISTANCE = "FocalDistance";
    public static final String KEY_ORBIT_DIRECTION = "OrbitDirection";
    public static final String KEY_ORBIT_PHASE = "OrbitPhase";
    public static final String KEY_MEAN_ANOMALY = "MeanAnomaly";
    public static final String KEY_RADIAL_EXTENT = "RadialExtent";
    public static final String KEY_DIMENSION = "Dimension";
    public static final String KEY_GAME_STAGE = "GameStage";
    public static final String KEY_TEXTURE = "Texture";
    public static final String KEY_PRESSURE = "Pressure";
    public static final String KEY_CORROSIVE = "Corrosive";
    public static final String KEY_STAR_SYSTEM = "StarSystem";
    /** 由 M、R 计算出来的 g 也顺便写进去，方便人工查看存档；读档时会被忽略。 */
    public static final String KEY_SURFACE_GRAVITY = "SurfaceGravity_Computed";

    /** 天体列表所在键。 */
    public static final String KEY_BODIES = "Bodies";
    /** 恒星系列表所在键。 */
    public static final String KEY_STAR_SYSTEMS = "StarSystems";
    /** 轨道推进累计的世界时间（tick）。 */
    public static final String KEY_WORLD_TIME = "WorldTime";

    /* =====================================================================
     *  派生量（只算不存）
     * ===================================================================== */

    /**
     * 星球表面重力 {@code g = M / R²}（文档 3.3，不乘任何常数）。
     */
    public static double computeSurfaceGravity(double mass, double radius) {
        if (radius <= 0.0D) {
            return 0.0D;
        }
        return GravityMath.surfaceGravity(mass, radius);
    }

    /** 引力范围 {@code 10 × √M}（文档 3.4）。 */
    public static double computeGravityRange(double mass) {
        return GravityMath.gravityRange(mass);
    }

    /** 停泊轨道半径（文档 4.8），按天体类型分别计算。 */
    public static double computeParkingOrbitRadius(CelestialType type, double radius, double radialExtent) {
        if (type != null && type.usesRadialParkingOrbit()) {
            return radialExtent + Constants.nebulaParkingOrbitExtra;
        }
        return OrbitMath.parkingOrbitRadiusForBody(radius);
    }

    /** 自动停泊触发距离 = 2 × 星球半径（文档 4.9）。 */
    public static double computeAutoDockTriggerDistance(double radius) {
        return OrbitMath.autoDockTriggerDistance(radius);
    }

    /* =====================================================================
     *  写入
     * ===================================================================== */

    /** 序列化一个天体（不含轨道推进状态）。 */
    public static NBTTagCompound writeBody(ICelestialBody body) {
        return writeBody(body, Double.NaN, Double.NaN);
    }

    /**
     * 序列化一个天体。
     *
     * @param meanAnomaly  当前平近点角（弧度）；NaN 表示不写入
     * @param worldTime    轨道推进累计时间（tick）；NaN 表示不写入
     */
    public static NBTTagCompound writeBody(ICelestialBody body, double meanAnomaly, double worldTime) {
        final NBTTagCompound tag = new NBTTagCompound();
        if (body == null) {
            return tag;
        }
        tag.setString(KEY_ID, body.getId());
        tag.setString(KEY_NAME, body.getDisplayName());
        tag.setString(KEY_TYPE,
                body.getType() == null ? CelestialType.PLANET.name() : body.getType().name());
        tag.setDouble(KEY_MASS, body.getMass());
        tag.setDouble(KEY_RADIUS, body.getRadius());
        tag.setDouble(KEY_SURFACE_GRAVITY, body.getSurfaceGravity());
        tag.setDouble(KEY_X, body.getX());
        tag.setDouble(KEY_Y, body.getY());
        tag.setDouble(KEY_Z, body.getZ());
        if (body.getParentId() != null) {
            tag.setString(KEY_PARENT, body.getParentId());
        }
        tag.setDouble(KEY_SEMI_MAJOR_AXIS, body.getSemiMajorAxis());
        tag.setDouble(KEY_FOCAL_DISTANCE, body.getFocalDistance());
        tag.setInteger(KEY_ORBIT_DIRECTION, body.getOrbitDirection());
        tag.setDouble(KEY_ORBIT_PHASE, body.getOrbitPhase());
        tag.setDouble(KEY_RADIAL_EXTENT, body.getRadialExtent());
        if (body.getDimensionId() != null) {
            tag.setString(KEY_DIMENSION, body.getDimensionId());
        }
        if (body.getGameStage() != null) {
            tag.setString(KEY_GAME_STAGE, body.getGameStage());
        }
        if (body.getTexture() != null) {
            tag.setString(KEY_TEXTURE, body.getTexture());
        }
        tag.setDouble(KEY_PRESSURE, body.getPressure());
        tag.setBoolean(KEY_CORROSIVE, body.isCorrosive());
        if (body.getStarSystemId() != null) {
            tag.setString(KEY_STAR_SYSTEM, body.getStarSystemId());
        }
        if (!Double.isNaN(meanAnomaly)) {
            tag.setDouble(KEY_MEAN_ANOMALY, meanAnomaly);
        }
        if (!Double.isNaN(worldTime)) {
            tag.setDouble(KEY_WORLD_TIME, worldTime);
        }
        return tag;
    }

    /** 把一串天体写成一个 {@link NBTTagList}（不写轨道推进状态）。 */
    public static NBTTagList writeBodies(Iterable<? extends ICelestialBody> bodies) {
        final NBTTagList list = new NBTTagList();
        if (bodies == null) {
            return list;
        }
        for (ICelestialBody body : bodies) {
            if (body != null) {
                list.appendTag(writeBody(body));
            }
        }
        return list;
    }

    /* =====================================================================
     *  读取
     * ===================================================================== */

    /**
     * 从 NBT 反序列化一个天体的静态定义（位置 / 轨道根数 / 环境）。
     *
     * @return 结果；{@code tag} 缺少 id 时返回 {@code null}
     */
    public static SavedBody readBody(NBTTagCompound tag) {
        if (tag == null || !tag.hasKey(KEY_ID)) {
            return null;
        }
        final SavedBody out = new SavedBody();
        out.id = tag.getString(KEY_ID);
        out.displayName = tag.hasKey(KEY_NAME) ? tag.getString(KEY_NAME) : out.id;
        out.type = parseType(tag.getString(KEY_TYPE));
        out.mass = tag.getDouble(KEY_MASS);
        out.radius = tag.getDouble(KEY_RADIUS);
        out.x = tag.getDouble(KEY_X);
        out.y = tag.getDouble(KEY_Y);
        out.z = tag.getDouble(KEY_Z);
        out.parentId = tag.hasKey(KEY_PARENT) ? tag.getString(KEY_PARENT) : null;
        out.semiMajorAxis = tag.getDouble(KEY_SEMI_MAJOR_AXIS);
        out.focalDistance = tag.getDouble(KEY_FOCAL_DISTANCE);
        out.orbitDirection = tag.hasKey(KEY_ORBIT_DIRECTION) ? tag.getInteger(KEY_ORBIT_DIRECTION) : 1;
        out.orbitPhase = tag.getDouble(KEY_ORBIT_PHASE);
        out.radialExtent = tag.getDouble(KEY_RADIAL_EXTENT);
        out.dimensionId = tag.hasKey(KEY_DIMENSION) ? tag.getString(KEY_DIMENSION) : null;
        out.gameStage = tag.hasKey(KEY_GAME_STAGE) ? tag.getString(KEY_GAME_STAGE) : null;
        out.texture = tag.hasKey(KEY_TEXTURE) ? tag.getString(KEY_TEXTURE) : null;
        out.pressure = tag.getDouble(KEY_PRESSURE);
        out.corrosive = tag.getBoolean(KEY_CORROSIVE);
        out.starSystemId = tag.hasKey(KEY_STAR_SYSTEM) ? tag.getString(KEY_STAR_SYSTEM) : null;
        out.meanAnomaly = tag.hasKey(KEY_MEAN_ANOMALY) ? tag.getDouble(KEY_MEAN_ANOMALY) : Double.NaN;
        out.hasMeanAnomaly = tag.hasKey(KEY_MEAN_ANOMALY);
        return out;
    }

    /** 读取天体列表（已解析成 {@link SavedBody}）。 */
    public static List<SavedBody> readBodies(NBTTagList list) {
        final List<SavedBody> out = new ArrayList<SavedBody>();
        if (list == null) {
            return out;
        }
        for (int i = 0; i < list.tagCount(); i++) {
            final SavedBody body = readBody(list.getCompoundTagAt(i));
            if (body != null) {
                out.add(body);
            }
        }
        return out;
    }

    /**
     * 把存档里的运行期状态（位置 / 平近点角）回填到一个已注册天体上。
     *
     * <p>只动位置与「轨道推进状态」这两类运行期数据；其它模组通过 API 注入的
     * 材质 / 阶段 / 质量等静态信息不覆盖，避免读档把兼容层的数据改掉。</p>
     *
     * @return 回填后的平近点角；存档里没有时返回 {@code NaN}
     */
    public static double applySavedState(ICelestialBody target, NBTTagCompound saved) {
        if (target == null || saved == null) {
            return Double.NaN;
        }
        target.setPosition(saved.getDouble(KEY_X), saved.getDouble(KEY_Y),
                saved.getDouble(KEY_Z));
        return saved.hasKey(KEY_MEAN_ANOMALY) ? saved.getDouble(KEY_MEAN_ANOMALY) : Double.NaN;
    }

    /** 把 {@link NBTTagList} 转成「id -> compound」的索引，便于按 id 回填。 */
    public static Map<String, NBTTagCompound> indexById(NBTTagList list) {
        final Map<String, NBTTagCompound> out = new LinkedHashMap<String, NBTTagCompound>();
        if (list == null) {
            return out;
        }
        for (int i = 0; i < list.tagCount(); i++) {
            final NBTTagCompound tag = list.getCompoundTagAt(i);
            if (tag.hasKey(KEY_ID)) {
                out.put(tag.getString(KEY_ID), tag);
            }
        }
        return out;
    }

    /* =====================================================================
     *  工具
     * ===================================================================== */

    /** 宽松解析天体类型，非法值回落到 {@link CelestialType#PLANET}。 */
    public static CelestialType parseType(String name) {
        if (name == null) {
            return CelestialType.PLANET;
        }
        try {
            return CelestialType.valueOf(name);
        } catch (IllegalArgumentException ignored) {
            return CelestialType.PLANET;
        }
    }

    /** 打印用：一行摘要，便于日志排查。 */
    public static String describe(ICelestialBody body) {
        if (body == null) {
            return "null";
        }
        return body.getId() + "[M=" + body.getMass() + ", R=" + body.getRadius()
                + ", g=" + body.getSurfaceGravity() + ", 引力范围=" + body.getGravityRange()
                + ", 位置=(" + body.getX() + ", " + body.getY() + ", " + body.getZ() + ")]";
    }

    /* =====================================================================
     *  存档里的天体数据
     * ===================================================================== */

    /** 从 NBT 读出来的天体静态定义。 */
    public static final class SavedBody {
        public String id;
        public String displayName;
        public CelestialType type = CelestialType.PLANET;
        public double mass;
        public double radius;
        public double x;
        public double y;
        public double z;
        public String parentId;
        public double semiMajorAxis;
        public double focalDistance;
        public int orbitDirection = 1;
        public double orbitPhase;
        public double radialExtent;
        public String dimensionId;
        public String gameStage;
        public String texture;
        public double pressure;
        public boolean corrosive;
        public String starSystemId;
        public double meanAnomaly = Double.NaN;
        public boolean hasMeanAnomaly;

        @Override
        public String toString() {
            return "SavedBody{" + id + ", M=" + mass + ", R=" + radius + "}";
        }
    }
}
