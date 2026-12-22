package com.interstellartravel.block;

import com.interstellartravel.core.GuiIds;
import com.interstellartravel.tile.TileOxygenLiquefier;

import net.minecraft.block.material.Material;
import net.minecraft.block.state.IBlockState;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.world.World;

/**
 * 氧气液化机（设定文档 9.9 与判定逻辑「九、氧气机器判定逻辑」9.1 / 9.2）。
 *
 * <p>注册名 {@code interstellar_travel:oxygen_liquefier}；功能：氧气 → 液态氧；
 * 右键打开 {@link GuiIds#OXYGEN_MACHINE}。</p>
 *
 * <p>转换比例取自配置 {@code oxygen.liquefier.ratio}（文档 15.12 默认 1:1），
 * 由 {@link TileOxygenLiquefier} 读取并参与运算。</p>
 *
 * <p><b>管道规则</b>：输入 / 输出不能是同种管道。判定落在
 * {@link TileOxygenLiquefier#canAcceptInput(net.minecraftforge.fluids.capability.IFluidHandler)}
 * 与 {@code TileOxygenLiquefier#canOutputTo(...)} 上。</p>
 */
public class BlockOxygenLiquefier extends BlockMachineBase {

    public BlockOxygenLiquefier() {
        super(Material.IRON, "oxygen_liquefier");
        setHardness(4.0F);
        setResistance(12.0F);
    }

    @Override
    protected int guiId() {
        return GuiIds.OXYGEN_MACHINE;
    }

    @Override
    public TileEntity createNewTileEntity(World world, int meta) {
        return new TileOxygenLiquefier();
    }

    @Override
    public boolean isOpaqueCube(IBlockState state) {
        return false;
    }

    @Override
    public boolean isFullCube(IBlockState state) {
        return false;
    }
}
