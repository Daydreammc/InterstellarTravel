package com.interstellartravel.block;

import java.util.Random;

import com.interstellartravel.math.Constants;
import com.interstellartravel.tile.TileGravityGenerator;

import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.block.state.IBlockState;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumParticleTypes;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * 重力发生器方块（设定文档 9.5 / 8.2 与「六、太空维度判定逻辑 6.2」）。
 *
 * <p>注册名 {@code interstellar_travel:gravity_generator}；
 * 作用范围 {@code 33 × 33 × 33}（半径取自 {@link Constants#gravityGeneratorRange}）。</p>
 *
 * <p>范围判定必须调用 {@link TileGravityGenerator#isInsideRange(BlockPos)}，
 * 它内部使用 {@link Constants#gravityGeneratorRange}，
 * 保证与文档（33 × 33 × 33）一致。</p>
 */
public class BlockGravityGenerator extends BlockMachineBase {

    /** 方块自身的碰撞箱（比整块略小，便于看出是机器）。 */
    private static final AxisAlignedBB SHAPE = new AxisAlignedBB(
            0.0625D, 0.0D, 0.0625D, 0.9375D, 0.875D, 0.9375D);

    public BlockGravityGenerator() {
        super(Material.IRON, "gravity_generator");
        setHardness(6.0F);
        setResistance(20.0F);
        setLightLevel(0.5F);
    }

    /* =====================================================================
     *  TileEntity
     * ===================================================================== */

    @Override
    public TileEntity createNewTileEntity(World world, int meta) {
        return new TileGravityGenerator();
    }

    /* =====================================================================
     *  渲染 / 粒子
     * ===================================================================== */

    @Override
    public boolean isOpaqueCube(IBlockState state) {
        return false;
    }

    @Override
    public boolean isFullCube(IBlockState state) {
        return false;
    }

    @Override
    public AxisAlignedBB getBoundingBox(IBlockState state, IBlockAccess world, BlockPos pos) {
        return SHAPE;
    }

    @Override
    @SideOnly(Side.CLIENT)
    public void randomDisplayTick(IBlockState state, World world, BlockPos pos, Random rand) {
        final TileEntity tile = world.getTileEntity(pos);
        if (!(tile instanceof TileGravityGenerator) || !((TileGravityGenerator) tile).isActive()) {
            return;
        }
        // 工作时光柱粒子，纯客户端表现
        for (int i = 0; i < 2; i++) {
            final double x = pos.getX() + 0.5D + (rand.nextDouble() - 0.5D) * 0.8D;
            final double y = pos.getY() + 1.0D + rand.nextDouble() * 0.4D;
            final double z = pos.getZ() + 0.5D + (rand.nextDouble() - 0.5D) * 0.8D;
            world.spawnParticle(EnumParticleTypes.END_ROD, x, y, z, 0.0D, 0.02D, 0.0D);
        }
    }

    /* =====================================================================
     *  红石控制
     * ===================================================================== */

    @Override
    public void neighborChanged(IBlockState state, World world, BlockPos pos,
                                Block block, BlockPos fromPos) {
        if (world.isRemote) {
            return;
        }
        final TileEntity tile = world.getTileEntity(pos);
        if (tile instanceof TileGravityGenerator) {
            final TileGravityGenerator generator = (TileGravityGenerator) tile;
            // 红石信号也可以开关重力发生器（文档未定义，作为实现补充）
            generator.setActive(!world.isBlockPowered(pos));
        }
    }

    @Override
    public void onBlockAdded(World world, BlockPos pos, IBlockState state) {
        super.onBlockAdded(world, pos, state);
        if (!world.isRemote) {
            neighborChanged(state, world, pos, this, pos);
        }
    }

    /**
     * 判断某个坐标是否被重力发生器覆盖。
     *
     * <p><b>不要</b>用「遍历 33³ 找发生器」的方式实现（一次要查 35937 个位置，
     * 每 tick 调用会明显掉帧）。正确做法见文档 8.2「单独设置」：
     * 由维度逻辑维护每个空间站维度里的发生器列表，再用
     * {@link TileGravityGenerator#isInsideRange(BlockPos)} 逐个判断。</p>
     *
     * @return 覆盖该坐标的发生器；没有则返回 null
     */
    public static TileGravityGenerator findGeneratorAt(World world, BlockPos target) {
        return com.interstellartravel.world.GravityGeneratorHandler.find(world, target);
    }

    /** 与文档 6.2 / 8.2 一致的范围常量别名（33）。 */
    public static int range() {
        return Constants.gravityGeneratorRange;
    }
}
