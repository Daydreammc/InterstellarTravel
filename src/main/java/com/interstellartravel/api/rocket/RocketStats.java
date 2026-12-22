package com.interstellartravel.api.rocket;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

import net.minecraft.nbt.NBTTagCompound;

/**
 * 一艘火箭 / 一个飞船当前拥有的强化属性数据。
 *
 * <p>这是一个纯数据容器，可以被：
 * <ul>
 *   <li>挂在火箭实体上（{@code api.capability.IRocketStatsHolder}）；</li>
 *   <li>存在火箭部件的 NBT 里；</li>
 *   <li>由「火箭强化台」读写（文档 9.13）。</li>
 * </ul>
 *
 * <p>所有查询都会经过 {@link RocketStatModifierRegistry}，因此其它模组注册的
 * modifier 与 {@code RocketStatsEvent} 监听器都会生效。</p>
 */
public final class RocketStats {

    /** 分级属性的等级表。 */
    private final Map<RocketStat, Integer> levels = new LinkedHashMap<RocketStat, Integer>();
    /** 计数属性的数值表。 */
    private final Map<RocketStat, Double> counters = new LinkedHashMap<RocketStat, Double>();

    /** 拥有者（火箭主人 / 玩家 UUID），可为 null。 */
    private UUID ownerId;

    public RocketStats() {}

    /* =====================================================================
     *  原始读写（不经过 modifier）
     * ===================================================================== */

    /** 直接读取等级，不经过 modifier。 */
    public int getRawLevel(RocketStat stat) {
        final Integer v = levels.get(stat);
        return v == null ? 0 : v;
    }

    /** 直接写入等级，不经过 modifier。 */
    public void setRawLevel(RocketStat stat, int level) {
        if (stat == null) {
            return;
        }
        final int clamped = Math.max(0, Math.min(level, Math.max(0, stat.getMaxLevel())));
        if (clamped == 0) {
            levels.remove(stat);
        } else {
            levels.put(stat, clamped);
        }
    }

    public double getRawCounter(RocketStat stat) {
        final Double v = counters.get(stat);
        return v == null ? 0.0D : v;
    }

    public void setRawCounter(RocketStat stat, double value) {
        if (stat == null) {
            return;
        }
        if (value == 0.0D) {
            counters.remove(stat);
        } else {
            counters.put(stat, value);
        }
    }

    /* =====================================================================
     *  对外读写（经过 modifier / 事件）
     * ===================================================================== */

    /** 读取等级（应用全部 modifier 与事件）。 */
    public int getLevel(RocketStat stat) {
        return RocketStatModifierRegistry.INSTANCE.applyLevel(
                stat, getRawLevel(stat), this, RocketStatsContext.unknown());
    }

    public int getLevel(RocketStat stat, RocketStatsContext ctx) {
        return RocketStatModifierRegistry.INSTANCE.applyLevel(stat, getRawLevel(stat), this, ctx);
    }

    /**
     * 尝试提升到目标等级（只升不降）。
     *
     * @return 是否发生了变化
     */
    public boolean upgrade(RocketStat stat, int targetLevel, RocketStatsContext ctx) {
        if (stat == null || stat.getKind() != RocketStat.Kind.LEVELED) {
            return false;
        }
        if (!RocketStatModifierRegistry.INSTANCE.canUpgrade(stat, targetLevel, this, ctx)) {
            return false;
        }
        final int current = getRawLevel(stat);
        if (targetLevel <= current) {
            return false;
        }
        setRawLevel(stat, targetLevel);
        return true;
    }

    /** 便捷：提升到「至少」某个等级。 */
    public boolean upgradeAtLeast(RocketStat stat, int targetLevel) {
        return upgrade(stat, targetLevel, RocketStatsContext.unknown());
    }

    /** 读取属性的最终值（分级属性取值，计数属性取计数器）。 */
    public double getValue(RocketStat stat) {
        return getValue(stat, RocketStatsContext.unknown());
    }

    public double getValue(RocketStat stat, RocketStatsContext ctx) {
        if (stat == null) {
            return 0.0D;
        }
        final int level = getLevel(stat, ctx);
        final double raw = stat.getKind() == RocketStat.Kind.COUNTER
                ? getRawCounter(stat)
                : stat.getValueForLevel(level);
        return RocketStatModifierRegistry.INSTANCE.applyValue(stat, level, raw, this, ctx);
    }

    /* =====================================================================
     *  语义化读取（供物理 / 判定代码使用）
     * ===================================================================== */

    /** 耐高温减伤系数：受热伤害 × (1 - 该值)。 */
    public double heatInsulationFactor() {
        return clamp01(getValue(RocketStat.HEAT_INSULATION));
    }

    /** 耐腐蚀减伤系数。 */
    public double corrosionResistanceFactor() {
        return clamp01(getValue(RocketStat.CORROSION_RESISTANCE));
    }

    /** 烧蚀层剩余耐久。 */
    public double ablationDurability() {
        return Math.max(0.0D, getValue(RocketStat.ABLATION_LAYER));
    }

    /** 外壳强度（用于文档判定逻辑 4.5）。 */
    public double shellStrength() {
        return Math.max(0.0D, getValue(RocketStat.SHELL_STRENGTH));
    }

    /** 额外推力倍率，返回 {@code 1 + bonus}。 */
    public double thrustMultiplier() {
        return 1.0D + Math.max(0.0D, getValue(RocketStat.THRUST_BONUS));
    }

    /** 产生一份经过全部 modifier 的「快照」，适合做 GUI 展示。 */
    public Map<String, Double> snapshot() {
        final Map<String, Double> map = new LinkedHashMap<String, Double>();
        for (RocketStat stat : RocketStat.values()) {
            map.put(stat.getId(), getValue(stat));
        }
        return Collections.unmodifiableMap(map);
    }

    /* =====================================================================
     *  NBT
     * ===================================================================== */

    public NBTTagCompound writeToNBT(NBTTagCompound tag) {
        final NBTTagCompound levelTag = new NBTTagCompound();
        for (Map.Entry<RocketStat, Integer> e : levels.entrySet()) {
            levelTag.setInteger(e.getKey().getId(), e.getValue());
        }
        final NBTTagCompound counterTag = new NBTTagCompound();
        for (Map.Entry<RocketStat, Double> e : counters.entrySet()) {
            counterTag.setDouble(e.getKey().getId(), e.getValue());
        }
        tag.setTag("RocketStatLevels", levelTag);
        tag.setTag("RocketStatCounters", counterTag);
        if (ownerId != null) {
            tag.setString("RocketStatOwner", ownerId.toString());
        }
        return tag;
    }

    public void readFromNBT(NBTTagCompound tag) {
        levels.clear();
        counters.clear();
        final NBTTagCompound levelTag = tag.getCompoundTag("RocketStatLevels");
        for (String key : levelTag.getKeySet()) {
            final RocketStat stat = RocketStat.get(key);
            if (stat != null) {
                levels.put(stat, levelTag.getInteger(key));
            }
        }
        final NBTTagCompound counterTag = tag.getCompoundTag("RocketStatCounters");
        for (String key : counterTag.getKeySet()) {
            final RocketStat stat = RocketStat.get(key);
            if (stat != null) {
                counters.put(stat, counterTag.getDouble(key));
            }
        }
        if (tag.hasKey("RocketStatOwner")) {
            try {
                ownerId = UUID.fromString(tag.getString("RocketStatOwner"));
            } catch (IllegalArgumentException ignored) {
                ownerId = null;
            }
        }
    }

    public RocketStats copy() {
        final RocketStats copy = new RocketStats();
        copy.levels.putAll(levels);
        copy.counters.putAll(counters);
        copy.ownerId = ownerId;
        return copy;
    }

    /* ===================================================================== */

    public UUID getOwnerId() {
        return ownerId;
    }

    public void setOwnerId(UUID ownerId) {
        this.ownerId = ownerId;
    }

    private static double clamp01(double v) {
        return v < 0.0D ? 0.0D : (v > 1.0D ? 1.0D : v);
    }

    @Override
    public String toString() {
        return "RocketStats{levels=" + levels + ", counters=" + counters + "}";
    }
}
