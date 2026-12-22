package com.interstellartravel.core.registry;

import com.interstellartravel.api.mass.BlockMassRegistry;
import com.interstellartravel.math.Constants;

import net.minecraft.block.Block;


/**
 * 常见方块的质量表（设定文档 4.7 / 12.3：{@code 飞船质量 = Σ(方块质量) + 燃料质量}）。
 *
 * <p>文档没有给出「每种方块多少 kg」，因此这里给出一份<b>贴近真实密度</b>的默认表，
 * 单位 kg / 格（按 1 格 = 1 m³ 计算）。质量越小越省事，但会破坏「推进器数量上限
 * {@code max(1, M / 1000000)}」这条平衡线，所以数值取真实量级。</p>
 *
 * <p>调用时机：{@code FMLPreInitializationEvent} 里、{@link ModBlocks#register()} 之后，
 * 这样本模组的方块也能被登记。</p>
 */
public final class BlockMassDefaults {

    private BlockMassDefaults() {}

    public static void register() {
        com.interstellartravel.config.MassConfig.load();
    }

    /** 由配置文件给出的默认方块质量（文档未定义时的兜底）。 */
    public static double defaultBlockMass() {
        return BlockMassRegistry.getDefaultBlockMass() > 0.0D
                ? BlockMassRegistry.getDefaultBlockMass()
                : 1.0D;
    }

    /** 供 GUI / 调试显示：某个方块的质量。 */
    public static double massOf(Block block, int meta) {
        return BlockMassRegistry.getMass(block, meta);
    }

    /** 文档 4.7 的燃料密度兜底值。 */
    public static double defaultFuelDensity() {
        return Constants.fuelDefaultDensity;
    }
}
