package com.interstellartravel.item;

import java.util.List;
import java.util.Locale;

import com.interstellartravel.core.registry.ModBlocks;
import com.interstellartravel.math.Constants;

import net.minecraft.client.util.ITooltipFlag;
import net.minecraft.block.Block;
import net.minecraft.item.ItemStack;
import net.minecraft.util.text.TextFormatting;
import net.minecraft.util.text.translation.I18n;
import net.minecraft.world.World;

public class ItemRotationalThruster extends ModBlocks.ModItemBlock {

    public ItemRotationalThruster(Block block) {
        super(block);
    }

    @Override
    public void addInformation(ItemStack stack, World worldIn, List<String> tooltip,
                               ITooltipFlag flagIn) {
        tooltip.add(TextFormatting.GOLD + tr("tooltip.interstellar_travel.rotational.output",
                "输出角速度（rad/tick），多个推进器取向量和"));

        tooltip.add(TextFormatting.AQUA + tr("tooltip.interstellar_travel.rotational.efficiency",
                "角速度效率 E") + ": " + TextFormatting.WHITE
                + format(Constants.rotationalAngularEfficiency));
        tooltip.add(TextFormatting.AQUA + tr("tooltip.interstellar_travel.rotational.fuel_rate",
                "燃料消耗系数") + ": " + TextFormatting.WHITE
                + format(Constants.rotationalFuelConsumptionRate));
        tooltip.add(TextFormatting.AQUA + tr("tooltip.interstellar_travel.rotational.max_speed",
                "最大角速度") + ": " + TextFormatting.WHITE
                + format(Constants.rotationalMaxAngularSpeed) + " rad/tick");

        tooltip.add(TextFormatting.DARK_GRAY + tr("tooltip.interstellar_travel.rotational.formula",
                "ω = E × 燃料消耗 / 飞船质量"));
        tooltip.add(TextFormatting.DARK_GRAY + tr("tooltip.interstellar_travel.rotational.disabled",
                "与控制器同轴且方向沿该轴时禁用"));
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
