package com.interstellartravel.tile;

import net.minecraftforge.fluids.Fluid;

/**
 * 氧气液化机 TileEntity（设定文档 9.9 / 15.12 与判定逻辑 9.1 / 9.2）。
 *
 * <p><b>氧气 → 液态氧</b>。转换比例取自配置 {@code oxygen.liquefier.ratio}（默认 1:1）。</p>
 *
 * <p>管道规则：输入输出不能同种管道；输入侧使用
 * {@code canAcceptInput(PipeKind)}，输出侧使用 {@code canOutputTo(PipeKind)} 判定。</p>
 */
public class TileOxygenLiquefier extends TileOxygenMachine {

    /** 配置键（文档 15.12）。 */
    public static final String RATIO_KEY = "oxygen.liquefier.ratio";

    public TileOxygenLiquefier() {
        super();
    }

    @Override
    protected Fluid inputFluid() {
        return ModFluids.oxygen();
    }

    @Override
    protected Fluid outputFluid() {
        return ModFluids.liquidOxygen();
    }

    @Override
    public String ratioConfigKey() {
        return RATIO_KEY;
    }

    @Override
    public String machineName() {
        return "oxygen_liquefier";
    }
}
