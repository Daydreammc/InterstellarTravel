package com.interstellartravel.tile;

import net.minecraftforge.fluids.Fluid;

/**
 * 氧气汽化机 TileEntity（设定文档 9.10 / 15.12 与判定逻辑 9.1 / 9.2）。
 *
 * <p><b>液态氧 → 氧气</b>。转换比例取自配置 {@code oxygen.vaporizer.ratio}（默认 1:1）。</p>
 *
 * <p>管道规则与液化机一致：输入输出不能同种管道，因此两台机器可以直接对接着用
 * （液化机输出液态氧 → 汽化机输入液态氧，只要两端管道类型不同即可）。</p>
 */
public class TileOxygenVaporizer extends TileOxygenMachine {

    /** 配置键（文档 15.12）。 */
    public static final String RATIO_KEY = "oxygen.vaporizer.ratio";

    public TileOxygenVaporizer() {
        super();
    }

    @Override
    protected Fluid inputFluid() {
        return ModFluids.liquidOxygen();
    }

    @Override
    protected Fluid outputFluid() {
        return ModFluids.oxygen();
    }

    @Override
    public String ratioConfigKey() {
        return RATIO_KEY;
    }

    @Override
    public String machineName() {
        return "oxygen_vaporizer";
    }
}
