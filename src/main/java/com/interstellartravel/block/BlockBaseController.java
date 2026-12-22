package com.interstellartravel.block;

import com.interstellartravel.tile.TileBaseController;

import net.minecraft.block.material.Material;
import net.minecraft.block.properties.IProperty;
import net.minecraft.block.properties.PropertyDirection;
import net.minecraft.block.state.BlockStateContainer;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

/** 潜行右键查看正面一格的星系供氧状态。 */
public class BlockBaseController extends BlockMachineBase {

    /** 正面，水平四向。 */
    public static final PropertyDirection FACING =
            PropertyDirection.create("facing", EnumFacing.Plane.HORIZONTAL);

    public BlockBaseController() {
        super(Material.IRON, "base_controller");
        setHardness(5.0F);
        setResistance(15.0F);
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
        return getDefaultState().withProperty(FACING, EnumFacing.byHorizontalIndex(meta & 3));
    }

    @Override
    public int getMetaFromState(IBlockState state) {
        return state.getValue(FACING).getHorizontalIndex();
    }

    @Override
    public IBlockState getStateForPlacement(World world, BlockPos pos, EnumFacing facing,
                                            float hitX, float hitY, float hitZ, int meta,
                                            EntityLivingBase placer, EnumHand hand) {
        return getDefaultState().withProperty(FACING, BlockController.horizontalFacingOf(placer));
    }

    @Override
    public void onBlockPlacedBy(World world, BlockPos pos, IBlockState state,
                                EntityLivingBase placer, ItemStack stack) {
        super.onBlockPlacedBy(world, pos, state, placer, stack);
        final TileEntity tile = world.getTileEntity(pos);
        if (tile instanceof TileBaseController) {
            ((TileBaseController) tile).setFacing(state.getValue(FACING));
            ((TileBaseController) tile).markDirty();
        }
    }

    /* =====================================================================
     *  TileEntity / 手动触发
     * ===================================================================== */

    @Override
    public TileEntity createNewTileEntity(World world, int meta) {
        return new TileBaseController();
    }

    @Override
    public boolean onBlockActivated(World world, BlockPos pos, IBlockState state,
                                    EntityPlayer player, EnumHand hand, EnumFacing side,
                                    float hitX, float hitY, float hitZ) {
        if (!world.isRemote && player.isSneaking()) {
            final TileEntity tile = world.getTileEntity(pos);
            if (tile instanceof TileBaseController) {
                boolean breathable = ((TileBaseController) tile).isSealed();
                player.sendStatusMessage(new net.minecraft.util.text.TextComponentTranslation(
                        breathable ? "gui.interstellar_travel.air.present" : "gui.interstellar_travel.air.absent"), true);
            }
            return true;
        }
        return super.onBlockActivated(world, pos, state, player, hand, side, hitX, hitY, hitZ);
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
