package com.interstellartravel.block;

import com.interstellartravel.core.GuiIds;
import com.interstellartravel.tile.TileRocketUpgradeStation;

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
 * 火箭强化台（设定文档 9.13 与 10.11 ~ 10.17）。
 *
 * <p>注册名 {@code interstellar_travel:rocket_upgrade_station}（文档 9.13 写作
 * 「Rocket Upgrade Station」，按模组注册名规范落地为 snake_case）；右键打开
 * {@link GuiIds#ROCKET_UPGRADE_STATION}。</p>
 *
 * <p>功能：为火箭添加耐高温（{@code heat_insulation}）、耐腐蚀
 * （{@code corrosion_resistance}）等强化属性，并用碳—碳复合烧蚀层修复
 * {@code ablation_layer} 耐久。实际强化逻辑在
 * {@link TileRocketUpgradeStation#applyUpgrade(net.minecraft.entity.player.EntityPlayer)}，
 * 内部调用 {@code RocketStats.upgrade(...)} 并广播
 * {@code RocketStatsEvent.Applied}。</p>
 */
public class BlockRocketUpgradeStation extends BlockMachineBase {

    /** 正面，水平四向。 */
    public static final PropertyDirection FACING =
            PropertyDirection.create("facing", EnumFacing.Plane.HORIZONTAL);

    public BlockRocketUpgradeStation() {
        super(Material.IRON, "rocket_upgrade_station");
        setHardness(5.0F);
        setResistance(15.0F);
        setDefaultState(this.blockState.getBaseState().withProperty(FACING, EnumFacing.NORTH));
    }

    @Override
    protected int guiId() {
        return GuiIds.ROCKET_UPGRADE_STATION;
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
        if (tile instanceof TileRocketUpgradeStation) {
            ((TileRocketUpgradeStation) tile).setFacing(state.getValue(FACING));
            ((TileRocketUpgradeStation) tile).markDirty();
        }
    }

    /* =====================================================================
     *  TileEntity
     * ===================================================================== */

    @Override
    public TileEntity createNewTileEntity(World world, int meta) {
        return new TileRocketUpgradeStation();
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
