package com.interstellartravel.api.rocket;

import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 一种「火箭强化属性」（设定文档 9.13 / 10.11 ~ 10.17）。
 *
 * <p>这是本模组最重要的扩展点之一：任何模组都可以在这里注册新的强化属性，
 * 而不需要修改 Interstellar Travel 的代码。注册得到的对象可以交给
 * {@code ItemRocketPaint}（涂料）使用，也可以在
 * {@link IRocketStatModifier} 里被动态修改。</p>
 *
 * <h2>两种属性形态</h2>
 * <ul>
 *   <li>{@link Kind#LEVELED}：分级属性，例如耐高温 I / II / III。
 *       值由 {@link #getValueForLevel(int)} 给出。</li>
 *   <li>{@link Kind#COUNTER}：计数属性，例如烧蚀层耐久、外壳强度。
 *       值由 {@link RocketStats#getCounter(RocketStat)} 直接读写。</li>
 * </ul>
 *
 * <h2>示例：新增「防辐射涂层」</h2>
 * <pre>{@code
 * public static final RocketStat RADIATION_SHIELD = RocketStat.register(
 *         "radiation_shield", RocketStat.Kind.LEVELED, 3,
 *         new double[] {0.0D, 0.25D, 0.5D, 0.8D},
 *         "rocket.stat.radiation_shield");
 * }</pre>
 */
public final class RocketStat {

    public enum Kind {
        /** 分级属性：0 级 = 未强化。 */
        LEVELED,
        /** 计数属性：一个可以加减的数值。 */
        COUNTER
    }

    private static final Map<String, RocketStat> REGISTRY = new LinkedHashMap<String, RocketStat>();

    /* =====================================================================
     *  内置属性
     * ===================================================================== */

    /**
     * 耐高温（隔热）等级。
     *
     * <p>值 = 减伤系数：受到的高温伤害会乘以 {@code (1 - value)}。
     * 设定文档只规定「基础(I) / 高级(II) / 终极(III)」三档，
     * 未给出具体数值，因此这里给出可被配置或 modifier 覆盖的默认值。</p>
     */
    public static final RocketStat HEAT_INSULATION = register(
            "heat_insulation", Kind.LEVELED, 3,
            new double[] {0.0D, 0.25D, 0.50D, 0.80D},
            "rocket.stat.heat_insulation");

    /**
     * 耐腐蚀等级。值 = 腐蚀减伤系数，与耐高温同构。
     */
    public static final RocketStat CORROSION_RESISTANCE = register(
            "corrosion_resistance", Kind.LEVELED, 3,
            new double[] {0.0D, 0.25D, 0.50D, 0.80D},
            "rocket.stat.corrosion_resistance");

    /**
     * 烧蚀层耐久。由「碳—碳复合烧蚀层」恢复（文档 10.17）。
     */
    public static final RocketStat ABLATION_LAYER = register(
            "ablation_layer", Kind.COUNTER, 0,
            new double[] {0.0D, 1000.0D, 3000.0D, 8000.0D},
            "rocket.stat.ablation_layer");

    /**
     * 外壳强度。用于文档判定逻辑 4.5：
     * {@code 外壳强度 < 质量 × 星球重力 × 重力载荷倍率} 或 {@code 外壳强度 < 气压值 × 气压载荷倍率} 则损坏。
     */
    public static final RocketStat SHELL_STRENGTH = register(
            "shell_strength", Kind.COUNTER, 0,
            new double[] {0.0D},
            "rocket.stat.shell_strength");

    /**
     * 额外推力倍率加成。值 = 在推进器等级倍率之外再乘的系数。
     * 供「火箭强化台」或其它模组做推力强化。
     */
    public static final RocketStat THRUST_BONUS = register(
            "thrust_bonus", Kind.LEVELED, 3,
            new double[] {0.0D, 0.10D, 0.25D, 0.50D},
            "rocket.stat.thrust_bonus");

    /* =====================================================================
     *  实例字段
     * ===================================================================== */

    private final String id;
    private final Kind kind;
    private final int maxLevel;
    private final double[] levelValues;
    private final String unlocalizedName;

    private RocketStat(String id, Kind kind, int maxLevel, double[] levelValues,
                       String unlocalizedName) {
        this.id = id;
        this.kind = kind;
        this.maxLevel = Math.max(0, maxLevel);
        this.levelValues = levelValues == null ? new double[] {0.0D} : levelValues.clone();
        this.unlocalizedName = unlocalizedName;
    }

    /* =====================================================================
     *  注册
     * ===================================================================== */

    /**
     * 注册一个新的强化属性。
     *
     * @param id              唯一 id，建议 {@code snake_case}
     * @param kind            {@link Kind#LEVELED} 或 {@link Kind#COUNTER}
     * @param maxLevel        最高等级；COUNTER 填 0
     * @param levelValues     每一级对应的值；下标 0 表示 0 级
     * @param unlocalizedName 语言文件 key
     * @throws IllegalArgumentException id 重复或 levelValues 长度不足
     */
    public static synchronized RocketStat register(String id, Kind kind, int maxLevel,
                                                   double[] levelValues, String unlocalizedName) {
        if (id == null || id.trim().isEmpty()) {
            throw new IllegalArgumentException("RocketStat id 不能为空");
        }
        if (REGISTRY.containsKey(id)) {
            throw new IllegalArgumentException("RocketStat id 重复: " + id);
        }
        if (kind == Kind.LEVELED && (levelValues == null || levelValues.length <= maxLevel)) {
            throw new IllegalArgumentException(
                    "RocketStat " + id + " 需要 " + (maxLevel + 1) + " 个等级值");
        }
        final RocketStat stat = new RocketStat(id, kind, maxLevel, levelValues, unlocalizedName);
        REGISTRY.put(id, stat);
        return stat;
    }

    /** 注销（主要给测试 / 数据包重载用）。 */
    public static synchronized RocketStat unregister(String id) {
        return REGISTRY.remove(id);
    }

    public static RocketStat get(String id) {
        return REGISTRY.get(id);
    }

    public static boolean contains(String id) {
        return REGISTRY.containsKey(id);
    }

    /** 全部已注册属性（不可变视图，按注册顺序）。 */
    public static Collection<RocketStat> values() {
        return Collections.unmodifiableCollection(REGISTRY.values());
    }

    /* =====================================================================
     *  访问器
     * ===================================================================== */

    public String getId() {
        return id;
    }

    public Kind getKind() {
        return kind;
    }

    public int getMaxLevel() {
        return maxLevel;
    }

    public String getTranslationKey() {
        return unlocalizedName;
    }

    /** 分级属性在指定等级下的值；越界会被夹到合法区间。 */
    public double getValueForLevel(int level) {
        if (kind == Kind.COUNTER) {
            return levelValues.length > 0 ? levelValues[0] : 0.0D;
        }
        final int l = Math.max(0, Math.min(level, maxLevel));
        return levelValues[Math.min(l, levelValues.length - 1)];
    }

    /** 是否已经满级。 */
    public boolean isMaxLevel(int level) {
        return kind == Kind.LEVELED && level >= maxLevel;
    }

    @Override
    public String toString() {
        return "RocketStat{" + id + ", " + kind + ", max=" + maxLevel + "}";
    }
}
