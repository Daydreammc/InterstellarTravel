package com.interstellartravel.item;

import java.util.List;


import com.interstellartravel.api.rocket.RocketStat;
import com.interstellartravel.api.rocket.RocketStats;
import com.interstellartravel.core.registry.ModBlocks;

import net.minecraft.client.util.ITooltipFlag;
import net.minecraft.block.Block;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.text.TextFormatting;
import net.minecraft.util.text.translation.I18n;
import net.minecraft.world.World;

public class ItemController extends ModBlocks.ModItemBlock {

    /** NBT 键：强化属性数据。 */
    public static final String NBT_ROCKET_STATS = "RocketStats";

    public ItemController(Block block) {
        super(block);
    }

    /** 读取物品上的强化属性；没有则返回一份空数据（永远不为 null）。 */
    public static RocketStats readRocketStats(ItemStack stack) {
        final RocketStats stats = new RocketStats();
        if (stack == null || stack.isEmpty() || !stack.hasTagCompound()) {
            return stats;
        }
        final NBTTagCompound tag = stack.getTagCompound();
        if (tag.hasKey(NBT_ROCKET_STATS)) {
            stats.readFromNBT(tag.getCompoundTag(NBT_ROCKET_STATS));
        }
        return stats;
    }

    /** 把强化属性写回物品 NBT。 */
    public static void writeRocketStats(ItemStack stack, RocketStats stats) {
        if (stack == null || stack.isEmpty() || stats == null) {
            return;
        }
        NBTTagCompound tag = stack.getTagCompound();
        if (tag == null) {
            tag = new NBTTagCompound();
            stack.setTagCompound(tag);
        }
        tag.setTag(NBT_ROCKET_STATS, stats.writeToNBT(new NBTTagCompound()));
    }

    /** 便捷：造一个带指定强化属性的控制器物品（供火箭组装器 9.8 使用）。 */
    public static ItemStack createWithStats(RocketStats stats) {
        final ItemStack stack = new ItemStack(ModBlocks.CONTROLLER_BLOCK);
        if (stats != null) {
            writeRocketStats(stack, stats);
        }
        return stack;
    }

    /**
     * 便捷：让一个强化道具（涂料，文档 10.8 ~ 10.17）直接作用于本控制器物品。
     *
     * @return {@code true} 表示生效
     */
    public static boolean applyUpgrade(ItemStack controller, ItemStack paint,
                                       com.interstellartravel.api.rocket.RocketStatsContext ctx) {
        final RocketStats stats = readRocketStats(controller);
        final boolean applied = com.interstellartravel.api.rocket.RocketUpgradeRegistry
                .apply(paint, stats, ctx);
        if (applied) {
            writeRocketStats(controller, stats);
        }
        return applied;
    }

    /* =====================================================================
     *  显示
     * ===================================================================== */

    @Override
    public boolean hasEffect(ItemStack stack) {
        if (super.hasEffect(stack)) return true;
        final RocketStats stats = readRocketStats(stack);
        return stats.getRawLevel(RocketStat.HEAT_INSULATION) > 0
                || stats.getRawLevel(RocketStat.CORROSION_RESISTANCE) > 0
                || stats.getRawLevel(RocketStat.THRUST_BONUS) > 0
                || stats.getRawCounter(RocketStat.ABLATION_LAYER) > 0.0D
                || stats.getRawCounter(RocketStat.SHELL_STRENGTH) > 0.0D;
    }

    @Override
    public void addInformation(ItemStack stack, World worldIn, List<String> tooltip,
                               ITooltipFlag flagIn) {
        final RocketStats stats = readRocketStats(stack);
        tooltip.add(TextFormatting.GOLD + tr("tooltip.interstellar_travel.controller.ship_core",
                "飞船核心：正面方向 = 前进方向"));

        addStatLine(tooltip, stats, RocketStat.HEAT_INSULATION, "耐高温", true);
        addStatLine(tooltip, stats, RocketStat.CORROSION_RESISTANCE, "耐腐蚀", true);
        addStatLine(tooltip, stats, RocketStat.THRUST_BONUS, "额外推力", true);
        addStatLine(tooltip, stats, RocketStat.ABLATION_LAYER, "烧蚀层耐久", false);
        addStatLine(tooltip, stats, RocketStat.SHELL_STRENGTH, "外壳强度", false);

        if (stats.getOwnerId() != null) {
            tooltip.add(TextFormatting.DARK_GRAY + tr("tooltip.interstellar_travel.controller.owner",
                    "火箭主人") + ": " + stats.getOwnerId());
        }
    }

    private static void addStatLine(List<String> tooltip, RocketStats stats, RocketStat stat,
                                    String fallbackName, boolean leveled) {
        if (leveled) {
            final int level = stats.getRawLevel(stat);
            if (level <= 0) {
                return;
            }
            tooltip.add(TextFormatting.AQUA + tr(stat.getTranslationKey(), fallbackName)
                    + " " + roman(level));
        } else {
            final double value = stats.getRawCounter(stat);
            if (value <= 0.0D) {
                return;
            }
            tooltip.add(TextFormatting.AQUA + tr(stat.getTranslationKey(), fallbackName)
                    + ": " + format(value));
        }
    }

    /* ------------------------------------------------------------------ */

    private static String roman(int level) {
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
        return String.format(java.util.Locale.ROOT, "%.3f", value);
    }

    private static String tr(String key, String fallback) {
        return I18n.canTranslate(key) ? I18n.translateToLocal(key) : fallback;
    }
}
