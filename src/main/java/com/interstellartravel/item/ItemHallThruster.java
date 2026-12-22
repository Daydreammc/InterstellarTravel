package com.interstellartravel.item;

import java.util.List;
import java.util.Locale;

import com.interstellartravel.core.registry.ModBlocks;
import com.interstellartravel.math.Constants;
import com.interstellartravel.math.ThrusterMath;

import net.minecraft.client.util.ITooltipFlag;
import net.minecraft.block.Block;
import net.minecraft.item.ItemStack;
import net.minecraft.util.text.TextFormatting;
import net.minecraft.util.text.translation.I18n;
import net.minecraft.world.World;

public class ItemHallThruster extends ModBlocks.ModItemBlock {

    /** 提示里用来演示推力的 RF 消耗示例（RF/tick）。 */
    private static final double SAMPLE_RF = 10_000.0D;

    public ItemHallThruster(Block block) {
        super(block);
    }

    @Override
    public void addInformation(ItemStack stack, World worldIn, List<String> tooltip,
                               ITooltipFlag flagIn) {
        tooltip.add(TextFormatting.GOLD + tr("tooltip.interstellar_travel.hall.energy",
                "消耗 RF 产生推力，无速度上限"));

        tooltip.add(TextFormatting.AQUA + tr("tooltip.interstellar_travel.hall.k",
                "推力系数") + ": " + TextFormatting.WHITE + format(Constants.hallThrustCoefficient));
        tooltip.add(TextFormatting.AQUA + tr("tooltip.interstellar_travel.hall.formula",
                "推力公式") + ": " + TextFormatting.WHITE + formulaText() + " = "
                + format(ThrusterMath.hallThrust(Constants.hallThrustCoefficient, SAMPLE_RF))
                + "（" + format(SAMPLE_RF) + " RF/tick）");

        final long maxRf = Constants.hallThrusterDefaultMaxRF;
        tooltip.add(TextFormatting.AQUA + tr("tooltip.interstellar_travel.hall.max_rf",
                "默认最大 RF 消耗") + ": " + TextFormatting.WHITE
                + (maxRf <= 0L ? tr("tooltip.interstellar_travel.hall.unlimited", "无上限") : format(maxRf)));
        tooltip.add(TextFormatting.AQUA + tr("tooltip.interstellar_travel.hall.storage",
                "RF 存储上限") + ": " + TextFormatting.WHITE + Long.MAX_VALUE);

        tooltip.add(TextFormatting.DARK_GRAY + tr("tooltip.interstellar_travel.hall.count_rule",
                "每个方向独立计算数量上限，超限时不消耗 RF 也不产生推力"));
    }

    /** 当前生效的霍尔推力公式（由配置文件决定）。 */
    private static String formulaText() {
        return "F = " + ThrusterMath.hallFormula().expression();
    }

    private static String format(double value) {
        if (value == Math.floor(value) && !Double.isInfinite(value)) {
            return String.valueOf((long) value);
        }
        return String.format(Locale.ROOT, "%.3f", value);
    }

    private static String tr(String key, String fallback) {
        return I18n.canTranslate(key) ? I18n.translateToLocal(key) : fallback;
    }
}
