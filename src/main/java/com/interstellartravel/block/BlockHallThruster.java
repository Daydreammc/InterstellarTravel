package com.interstellartravel.block;

import com.interstellartravel.core.GuiIds;
import com.interstellartravel.tile.TileHallThruster;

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
 * 霍尔推进器方块（设定文档 9.4 / 4.4 / 11.4）。
 *
 * <p>注册名 {@code interstellar_travel:hall_thruster_block}；右键打开
 * {@link GuiIds#HALL_THRUSTER}（11.4 霍尔推进器 GUI）。</p>
 *
 * <p>能量来源为 RF：方块与 TileEntity 都是 Forge Energy（{@code IEnergyStorage}）接收器，
 * 容量 {@code Long.MAX_VALUE}，推力由
 * {@code com.interstellartravel.math.ThrusterMath#hallThrust(double, double)} 给出，
 * 消耗由 {@code ThrusterMath#hallRfConsumption(long, long)} 给出。</p>
 */
public class BlockHallThruster extends BlockMachineBase {

    /** 朝向，6 向。 */
    public static final PropertyDirection FACING = PropertyDirection.create("facing");

    public BlockHallThruster() {
        super(Material.IRON, "hall_thruster_block");
        setHardness(4.0F);
        setResistance(12.0F);
        setDefaultState(this.blockState.getBaseState().withProperty(FACING, EnumFacing.NORTH));
    }

    @Override
    protected int guiId() {
        return GuiIds.HALL_THRUSTER;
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
        if (tile instanceof TileHallThruster) {
            ((TileHallThruster) tile).setFacing(state.getValue(FACING));
            ((TileHallThruster) tile).markDirty();
        }
    }

    /* =====================================================================
     *  TileEntity
     * ===================================================================== */

    @Override
    public TileEntity createNewTileEntity(World world, int meta) {
        final TileHallThruster tile = new TileHallThruster();
        tile.setFacing(EnumFacing.byIndex(meta & 7));
        return tile;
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
