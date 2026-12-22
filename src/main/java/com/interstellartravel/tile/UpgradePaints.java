package com.interstellartravel.tile;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import com.interstellartravel.api.rocket.RocketStat;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;

/**
 * 「涂料 / 烧蚀层 → 强化属性」的映射（设定文档 10.11 ~ 10.17 与 9.13）。
 *
 * <table border="1">
 *   <caption>文档对应关系</caption>
 *   <tr><th>文档</th><th>注册名</th><th>效果</th></tr>
 *   <tr><td>10.11</td><td>basic_rocket_heat_insulating_paint</td><td>耐高温 I</td></tr>
 *   <tr><td>10.12</td><td>advanced_rocket_heat_insulating_paint</td><td>耐高温 II</td></tr>
 *   <tr><td>10.13</td><td>ultimate_rocket_heat_insulating_paint</td><td>耐高温 III</td></tr>
 *   <tr><td>10.14</td><td>basic_rocket_corrosion_resistant_paint</td><td>耐腐蚀 I</td></tr>
 *   <tr><td>10.15</td><td>advanced_rocket_corrosion_resistant_paint</td><td>耐腐蚀 II</td></tr>
 *   <tr><td>10.16</td><td>ultimate_rocket_corrosion_resistant_paint</td><td>耐腐蚀 III</td></tr>
 *   <tr><td>10.17</td><td>carbon_carbon_composite_ablation_layer</td><td>恢复烧蚀层耐久</td></tr>
 * </table>
 *
 * <p>本类按<b>物品注册名</b>做映射，不直接依赖物品组（那样会与并行开发的物品层耦合）；
 * 同时也提供 {@link #register(Item, RocketStat, int)} 给其它模组扩展。</p>
 */
public final class UpgradePaints {

    private UpgradePaints() {}

    /** 一个升级计划：把某个属性提升到某等级，或给计数属性加值。 */
    public static final class InstallPlan {

        private final RocketStat stat;
        private final int level;
        private final double counterDelta;
        private final boolean counter;

        private InstallPlan(RocketStat stat, int level, double counterDelta, boolean counter) {
            this.stat = stat;
            this.level = level;
            this.counterDelta = counterDelta;
            this.counter = counter;
        }

        /** 分级属性：提升到 level 级（只升不降）。 */
        public static InstallPlan level(RocketStat stat, int level) {
            return new InstallPlan(stat, level, 0.0D, false);
        }

        /** 计数属性：增加 delta 点（例如烧蚀层耐久）。 */
        public static InstallPlan counter(RocketStat stat, double delta) {
            return new InstallPlan(stat, 0, delta, true);
        }

        public RocketStat getStat() {
            return stat;
        }

        public int getLevel() {
            return level;
        }

        public double getCounterDelta() {
            return counterDelta;
        }

        public boolean isCounter() {
            return counter;
        }

        @Override
        public String toString() {
            return counter ? (stat + " +" + counterDelta) : (stat + " -> Lv" + level);
        }
    }

    /* =====================================================================
     *  注册表
     * ===================================================================== */

    private static final Map<Item, InstallPlan> BY_ITEM = new ConcurrentHashMap<Item, InstallPlan>();

    /** 物品尚未注册时使用（按注册名占位）。 */
    private static final Map<String, InstallPlan> BY_NAME = new ConcurrentHashMap<String, InstallPlan>();

    /** 内置映射的注册名 -> 计划（文档 10.8 ~ 10.17）。 */
    private static final Map<String, InstallPlan> BUILTIN = new ConcurrentHashMap<String, InstallPlan>();

    /** 由其它模组 / 物品层调用：为一个物品登记升级计划。 */
    public static void register(Item item, RocketStat stat, int level) {
        if (item != null && stat != null) {
            BY_ITEM.put(item, InstallPlan.level(stat, level));
        }
    }

    /** 计数属性版本（例如烧蚀层）。 */
    public static void registerCounter(Item item, RocketStat stat, double delta) {
        if (item != null && stat != null) {
            BY_ITEM.put(item, InstallPlan.counter(stat, delta));
        }
    }

    /** 按注册名登记（物品层还没有 Item 实例时使用）。 */
    public static void registerByName(String registryName, RocketStat stat, int level) {
        if (registryName != null && stat != null) {
            BY_NAME.put(registryName, InstallPlan.level(stat, level));
        }
    }

    /** 按注册名登记计数属性。 */
    public static void registerCounterByName(String registryName, RocketStat stat, double delta) {
        if (registryName != null && stat != null) {
            BY_NAME.put(registryName, InstallPlan.counter(stat, delta));
        }
    }

    /** 覆盖 / 清除某个物品的映射。 */
    public static void unregister(Item item) {
        if (item != null) {
            BY_ITEM.remove(item);
        }
    }

    public static void clear() {
        BY_ITEM.clear();
        BY_NAME.clear();
    }

    /* =====================================================================
     *  内置映射（文档 10.11 ~ 10.17）
     * ===================================================================== */

    static {
        // 10.11 ~ 10.13 耐高温涂料
        BUILTIN.put("basic_rocket_heat_insulating_paint",
                InstallPlan.level(RocketStat.HEAT_INSULATION, 1));
        BUILTIN.put("advanced_rocket_heat_insulating_paint",
                InstallPlan.level(RocketStat.HEAT_INSULATION, 2));
        BUILTIN.put("ultimate_rocket_heat_insulating_paint",
                InstallPlan.level(RocketStat.HEAT_INSULATION, 3));

        // 10.14 ~ 10.16 耐腐蚀涂料
        BUILTIN.put("basic_rocket_corrosion_resistant_paint",
                InstallPlan.level(RocketStat.CORROSION_RESISTANCE, 1));
        BUILTIN.put("advanced_rocket_corrosion_resistant_paint",
                InstallPlan.level(RocketStat.CORROSION_RESISTANCE, 2));
        BUILTIN.put("ultimate_rocket_corrosion_resistant_paint",
                InstallPlan.level(RocketStat.CORROSION_RESISTANCE, 3));

        // 10.17 碳—碳复合烧蚀层：恢复烧蚀层耐久
        // 恢复量取 RocketStat.ABLATION_LAYER 的「最高等级值」作为满修基准
        BUILTIN.put("carbon_carbon_composite_ablation_layer",
                InstallPlan.counter(RocketStat.ABLATION_LAYER, ablationRestoreAmount()));

        // 10.8 ~ 10.10 普通涂料：文档未给出具体强化属性，映射到推力加成（作为强化台的通用入口）
        BUILTIN.put("basic_rocket_paint", InstallPlan.level(RocketStat.THRUST_BONUS, 1));
        BUILTIN.put("advanced_rocket_paint", InstallPlan.level(RocketStat.THRUST_BONUS, 2));
        BUILTIN.put("utimate_rocket_paint", InstallPlan.level(RocketStat.THRUST_BONUS, 3));
    }

    private static double ablationRestoreAmount() {
        // 文档 10.17 未给出恢复量，取属性表里"满级"对应的值（默认 8000）
        final double[] values = { 0.0D, 1000.0D, 3000.0D, 8000.0D };
        return values[values.length - 1];
    }

    /* =====================================================================
     *  查询
     * ===================================================================== */

    /** 查询某个 ItemStack 对应的升级计划；没有则返回 null。 */
    public static InstallPlan find(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return null;
        }
        final Item item = stack.getItem();
        InstallPlan plan = BY_ITEM.get(item);
        if (plan != null) {
            return plan;
        }
        final ResourceLocation name = Item.REGISTRY.getNameForObject(item);
        if (name == null) {
            return null;
        }
        plan = BY_NAME.get(name.toString());
        if (plan != null) {
            return plan;
        }
        // 内置表按「去掉命名空间的路径」匹配，兼容 interstellar_travel:xxx
        return BUILTIN.get(name.getPath());
    }

    /** 是否是可识别的升级物品。 */
    public static boolean isUpgradeItem(ItemStack stack) {
        return find(stack) != null;
    }
}
