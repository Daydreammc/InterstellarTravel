package com.interstellartravel.item;

import java.util.List;
import java.util.Locale;

import com.interstellartravel.core.registry.ModBlocks;
import com.interstellartravel.api.thruster.IThrusterTier;
import com.interstellartravel.api.thruster.ThrusterTierRegistry;

import net.minecraft.client.util.ITooltipFlag;
import net.minecraft.block.Block;
import net.minecraft.item.ItemStack;
import net.minecraft.util.text.TextFormatting;
import net.minecraft.util.text.translation.I18n;
import net.minecraft.world.World;

public class ItemThruster extends ModBlocks.ModItemBlock {

    /** 普通推进器等级数量：T1 ~ T5。 */
    public static final int TIER_COUNT = com.interstellartravel.block.BlockThruster.TIER_COUNT;

    /** 各等级的显示名。 */
    private static final String[] TIER_NAMES = {
            "基础推进器", "强化推进器", "高级推进器", "精英推进器", "终极推进器"
    };

    public ItemThruster(Block block) {
        super(block);
    }

    /** meta -> 等级；越界返回 {@code null}。 */
    public static IThrusterTier tierOf(int meta) {
        return ThrusterTierRegistry.INSTANCE.getByIndex(meta);
    }

    /** 物品堆 -> 等级；越界返回 {@code null}。 */
    public static IThrusterTier tierOf(ItemStack stack) {
        return (stack == null || stack.isEmpty()) ? null : tierOf(stack.getMetadata());
    }

    /** 等级 id（{@code T1} ~ {@code T5}）-> meta；未知 / 非普通等级（如霍尔）返回 -1。 */
    public static int metaOfTier(String tierId) {
        final IThrusterTier tier = ThrusterTierRegistry.INSTANCE.get(tierId);
        if (tier == null) {
            return -1;
        }
        final int index = tier.getIndex();
        return (index < 0 || index >= TIER_COUNT) ? -1 : index;
    }

    /** 造一个指定等级的推进器物品；未知等级退回 T1。 */
    public static ItemStack createTier(String tierId, int count) {
        return new ItemStack(ModBlocks.THRUSTER_BLOCK,
                Math.max(1, count), Math.max(0, metaOfTier(tierId)));
    }

    /* =====================================================================
     *  显示
     * ===================================================================== */

    @Override
    public void addInformation(ItemStack stack, World worldIn, List<String> tooltip,
                               ITooltipFlag flagIn) {
        final IThrusterTier tier = tierOf(stack);
        if (tier == null) {
            tooltip.add(TextFormatting.RED + tr("tooltip.interstellar_travel.thruster.unknown",
                    "未知推进器等级"));
            return;
        }
        tooltip.add(TextFormatting.GOLD + tierName(tier)
                + TextFormatting.GRAY + " (" + tier.getId() + ")");

        // 数值全部取自 ThrusterTierRegistry
        tooltip.add(TextFormatting.AQUA + tr("tooltip.interstellar_travel.thruster.thrust",
                "推力倍率") + ": " + TextFormatting.WHITE + format(tier.getThrustMultiplier()) + "x");
        tooltip.add(TextFormatting.AQUA + tr("tooltip.interstellar_travel.thruster.efficiency",
                "效率倍率") + ": " + TextFormatting.WHITE + format(tier.getEfficiencyMultiplier()) + "x");
        tooltip.add(TextFormatting.AQUA + tr("tooltip.interstellar_travel.thruster.speed_limit",
                "速度上限") + ": " + TextFormatting.WHITE + speedLimitText(tier));

        tooltip.add(TextFormatting.DARK_GRAY + tr("tooltip.interstellar_travel.thruster.count_rule",
                "每个方向、每个等级独立计算数量上限"));
    }

    private static String tierName(IThrusterTier tier) {
        final String key = tier.getTranslationKey();
        if (I18n.canTranslate(key)) {
            return I18n.translateToLocal(key);
        }
        final int index = tier.getIndex();
        if (index >= 0 && index < TIER_NAMES.length) {
            return TIER_NAMES[index];
        }
        return tier.getId();
    }

    private static String speedLimitText(IThrusterTier tier) {
        final double limit = tier.effectiveSpeedLimit();
        if (Double.isInfinite(limit)) {
            return tr("tooltip.interstellar_travel.thruster.unlimited", "无限制");
        }
        return format(limit) + " Au/s";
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
