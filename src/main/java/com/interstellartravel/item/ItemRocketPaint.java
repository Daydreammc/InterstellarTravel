package com.interstellartravel.item;

import java.util.List;
import java.util.Locale;

import com.interstellartravel.Tags;
import com.interstellartravel.api.rocket.RocketStat;
import com.interstellartravel.api.rocket.RocketStats;
import com.interstellartravel.api.rocket.RocketStatsContext;
import com.interstellartravel.api.rocket.RocketUpgradeRegistry;

import net.minecraft.client.util.ITooltipFlag;
import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.text.TextFormatting;
import net.minecraft.util.text.translation.I18n;
import net.minecraft.world.World;

/**
 * 火箭涂料 / 通用强化道具（设定文档 10.8 ~ 10.17，以及 9.13 火箭强化台）。
 *
 * <p>本类同时是<b>通用强化道具</b>：只要在构造时给出要作用的 {@link RocketStat}，
 * 它的行为就会自动登记到 {@link RocketUpgradeRegistry}，火箭强化台（9.13）只需要
 * 调用 {@code RocketUpgradeRegistry.apply(stack, rocketStats, ctx)} 即可。</p>
 *
 * <h2>两种构造方式</h2>
 * <ul>
 *   <li>{@link #ItemRocketPaint(String, RocketStat, int)}：<b>分级属性</b>涂料，例如
 *       耐高温（{@link RocketStat#HEAT_INSULATION}）I / II / III —— 文档 10.11 ~ 10.16；</li>
 *   <li>{@link #ItemRocketPaint(String, RocketStat, double)}：<b>计数属性</b>涂料，例如
 *       碳—碳复合烧蚀层恢复烧蚀层耐久（{@link RocketStat#ABLATION_LAYER}）—— 文档 10.17。</li>
 * </ul>
 * <p>{@code stat == null} 表示<b>普通涂料</b>：不改动任何属性数值，
 * 只把「修复外壳外观」这件事交给强化台处理。</p>
 *
 * <h2>给其它模组</h2>
 * <pre>{@code
 * // 自己造一个「防辐射涂料」，不需要改本模组任何代码
 * RocketStat RADIATION = RocketStat.register("radiation_shield", RocketStat.Kind.LEVELED, 3,
 *         new double[] {0.0D, 0.25D, 0.5D, 0.8D}, "rocket.stat.radiation_shield");
 * Item radiationPaint = new ItemRocketPaint("radiation_paint", RADIATION, 3);
 * // 或者给已有物品登记：
 * RocketUpgradeRegistry.registerStatPaint(MyItems.PATCH, RocketStat.SHELL_STRENGTH, 0);
 * }</pre>
 */
public class ItemRocketPaint extends Item {

    /** 本物品的注册名（去掉 {@code interstellar_travel:} 前缀）。 */
    private final String itemName;
    /** 作用的属性；{@code null} = 普通涂料（无属性）。 */
    private final RocketStat stat;
    /** 分级属性的目标等级（1 ~ 3）。 */
    private final int level;
    /** 是否是计数属性涂料。 */
    private final boolean counterPaint;
    /** 计数属性恢复到的数值。 */
    private final double counterValue;

    /* =====================================================================
     *  构造
     * ===================================================================== */

    /**
     * 分级属性涂料。
     *
     * @param name  注册名，例如 {@code basic_rocket_heat_insulating_paint}
     * @param stat  作用的属性；{@code null} 表示普通涂料
     * @param level 目标等级（使用后「达到」该等级，只升不降）
     */
    public ItemRocketPaint(String name, RocketStat stat, int level) {
        this.itemName = name;
        this.stat = stat;
        this.level = Math.max(0, level);
        this.counterPaint = false;
        this.counterValue = 0.0D;
        initCommon(name);
        if (stat != null) {
            // 登记到公开扩展点：强化台据此把属性加到火箭上
            RocketUpgradeRegistry.registerStatPaint(this, stat, this.level);
        } else {
            // 普通涂料：不改数值，只让强化台执行「修复外壳外观」
            registerCosmetic();
        }
    }

    /**
     * 计数属性涂料。
     *
     * @param name         注册名
     * @param counterStat  作用的计数属性，例如 {@link RocketStat#ABLATION_LAYER}
     * @param counterValue 恢复到的数值
     */
    public ItemRocketPaint(String name, RocketStat counterStat, double counterValue) {
        this.itemName = name;
        this.stat = counterStat;
        this.level = 0;
        this.counterPaint = true;
        this.counterValue = Math.max(0.0D, counterValue);
        initCommon(name);
        if (counterStat != null) {
            RocketUpgradeRegistry.registerCounterPaint(this, counterStat, this.counterValue);
        }
    }

    private void initCommon(String name) {
        setTranslationKey(Tags.MODID + "." + name);
        setMaxStackSize(16);
        setCreativeTab(CreativeTabs.MISC);
    }

    /**
     * 普通涂料的登记：不改动任何 {@link RocketStats} 数值，
     * 返回 {@code true} 只是告诉强化台「可以消耗本道具并执行修复外壳外观」。
     */
    private void registerCosmetic() {
        final String name = this.itemName;
        RocketUpgradeRegistry.register(this, new RocketUpgradeRegistry.IRocketUpgrade() {
            @Override
            public boolean apply(RocketStats stats, RocketStatsContext ctx, ItemStack stack) {
                // 文档 10.8：普通涂料「无属性，仅修复外壳外观」——外观由强化台负责
                return stats != null;
            }

            @Override
            public String toString() {
                return "CosmeticPaint{" + name + "}";
            }
        });
    }

    /* =====================================================================
     *  访问器（强化台 / GUI / 其它模组使用）
     * ===================================================================== */

    public String getItemName() {
        return itemName;
    }

    /** 作用的属性；普通涂料返回 {@code null}。 */
    public RocketStat getStat() {
        return stat;
    }

    /** 分级属性的目标等级；计数属性 / 普通涂料返回 0。 */
    public int getLevel() {
        return level;
    }

    /** 是否是计数属性涂料。 */
    public boolean isCounterPaint() {
        return counterPaint;
    }

    /** 计数属性恢复到的数值；非计数涂料返回 0。 */
    public double getCounterValue() {
        return counterValue;
    }

    /** 是否是普通涂料。 */
    public boolean isCosmetic() {
        return stat == null;
    }

    /**
     * 让本涂料作用于一份火箭强化属性（等价于
     * {@code RocketUpgradeRegistry.apply(new ItemStack(this), stats, ctx)}）。
     *
     * @return {@code true} = 生效
     */
    public boolean applyTo(RocketStats stats, RocketStatsContext ctx) {
        return RocketUpgradeRegistry.apply(new ItemStack(this), stats, ctx);
    }

    /* =====================================================================
     *  显示
     * ===================================================================== */

    @Override
    public boolean hasEffect(ItemStack stack) {
        return stat != null;
    }

    @Override
    public void addInformation(ItemStack stack, World worldIn, List<String> tooltip,
                               ITooltipFlag flagIn) {
        if (stat == null) {
            tooltip.add(TextFormatting.GRAY + tr("tooltip.interstellar_travel.paint.cosmetic",
                    "普通涂料：不改变强化属性，仅修复外壳外观"));
            tooltip.add(TextFormatting.DARK_GRAY + tr("tooltip.interstellar_travel.paint.station",
                    "在火箭强化台上对火箭使用"));
            return;
        }

        if (counterPaint) {
            tooltip.add(TextFormatting.GOLD + statName(stat) + ": "
                    + TextFormatting.WHITE + format(counterValue));
            tooltip.add(TextFormatting.DARK_GRAY + tr("tooltip.interstellar_travel.paint.restore",
                    "在火箭强化台上使用以恢复该耐久"));
        } else {
            tooltip.add(TextFormatting.GOLD + statName(stat) + " "
                    + TextFormatting.WHITE + roman(level));
            tooltip.add(TextFormatting.AQUA + tr("tooltip.interstellar_travel.paint.value",
                    "属性值") + ": " + TextFormatting.WHITE
                    + format(stat.getValueForLevel(level)));
            tooltip.add(TextFormatting.DARK_GRAY + tr("tooltip.interstellar_travel.paint.upgrade",
                    "在火箭强化台上使用以「达到」该等级（只升不降）"));
        }
        tooltip.add(TextFormatting.DARK_GRAY + tr("tooltip.interstellar_travel.paint.station",
                "在火箭强化台上对火箭使用"));
    }

    /* ------------------------------------------------------------------ */

    /** 属性的可读名称（没有语言文件时的兜底，按文档 10.11 ~ 10.17 的用词）。 */
    public static String statName(RocketStat stat) {
        if (stat == null) {
            return "?";
        }
        if (I18n.canTranslate(stat.getTranslationKey())) {
            return I18n.translateToLocal(stat.getTranslationKey());
        }
        if (stat == RocketStat.HEAT_INSULATION) {
            return "耐高温";
        }
        if (stat == RocketStat.CORROSION_RESISTANCE) {
            return "耐腐蚀";
        }
        if (stat == RocketStat.ABLATION_LAYER) {
            return "烧蚀层耐久";
        }
        if (stat == RocketStat.SHELL_STRENGTH) {
            return "外壳强度";
        }
        if (stat == RocketStat.THRUST_BONUS) {
            return "额外推力";
        }
        return stat.getId();
    }

    public static String roman(int level) {
        switch (level) {
            case 1: return "I";
            case 2: return "II";
            case 3: return "III";
            case 4: return "IV";
            case 5: return "V";
            default: return String.valueOf(level);
        }
    }

    private static String format(double value) {
        if (value == Math.floor(value) && !Double.isInfinite(value)) {
            return String.valueOf((long) value);
        }
        return String.format(Locale.ROOT, "%.4f", value);
    }

    private static String tr(String key, String fallback) {
        return I18n.canTranslate(key) ? I18n.translateToLocal(key) : fallback;
    }
}
