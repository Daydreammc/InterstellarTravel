package com.interstellartravel.block;

import com.interstellartravel.math.ThrusterMath;
import com.interstellartravel.tile.TileRotationalThruster;

import net.minecraft.block.material.Material;
import net.minecraft.block.properties.IProperty;
import net.minecraft.block.properties.PropertyDirection;
import net.minecraft.block.state.BlockStateContainer;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

/**
 * 旋转推进器方块（设定文档 9.3 / 4.5 与判定逻辑 2.2）。
 *
 * <p>注册名 {@code interstellar_travel:rotational_thruster_block}；6 向朝向。</p>
 *
 * <p>输出为角速度（rad/tick），由 {@link ThrusterMath#rotationalAngularSpeed(double, double)}
 * 计算；「与控制器同轴且方向沿该轴」时禁用（判定逻辑 2.2）。</p>
 */
public class BlockRotationalThruster extends BlockMachineBase {

    /** 朝向，6 向。 */
    public static final PropertyDirection FACING = PropertyDirection.create("facing");

    public BlockRotationalThruster() {
        super(Material.IRON, "rotational_thruster_block");
        setHardness(4.0F);
        setResistance(12.0F);
        setDefaultState(this.blockState.getBaseState().withProperty(FACING, EnumFacing.NORTH));
    }

    /* =====================================================================
     *  状态
     * ===================================================================== */

    @Override
    protected BlockStateContainer createBlockState() {
        return new BlockStateContainer(this, new IProperty[] { FACING });
    }

    @Override
    public IBlockState getStateFromMeta(int meta) {
        return getDefaultState().withProperty(FACING, EnumFacing.byIndex(meta & 7));
    }

    @Override
    public int getMetaFromState(IBlockState state) {
        return state.getValue(FACING).getIndex();
    }

    @Override
    public IBlockState getStateForPlacement(World world, BlockPos pos, EnumFacing facing,
                                            float hitX, float hitY, float hitZ, int meta,
                                            EntityLivingBase placer, EnumHand hand) {
        return getDefaultState().withProperty(FACING, BlockController.facingOf(placer));
    }

    @Override
    public void onBlockPlacedBy(World world, BlockPos pos, IBlockState state,
                                EntityLivingBase placer, ItemStack stack) {
        super.onBlockPlacedBy(world, pos, state, placer, stack);
        final TileEntity tile = world.getTileEntity(pos);
        if (tile instanceof TileRotationalThruster) {
            ((TileRotationalThruster) tile).setFacing(state.getValue(FACING));
            ((TileRotationalThruster) tile).markDirty();
        }
    }

    /* =====================================================================
     *  TileEntity
     * ===================================================================== */

    @Override
    public TileEntity createNewTileEntity(World world, int meta) {
        final TileRotationalThruster tile = new TileRotationalThruster();
        tile.setFacing(EnumFacing.byIndex(meta & 7));
        return tile;
    }

    /* =====================================================================
     *  渲染（薄机身，非完整方块）
     * ===================================================================== */

    @Override
    public boolean isOpaqueCube(IBlockState state) {
        return false;
    }

    @Override
    public boolean isFullCube(IBlockState state) {
        return false;
    }
}
