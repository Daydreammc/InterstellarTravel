package com.interstellartravel.block;

import java.util.List;

import com.interstellartravel.api.thruster.IThrusterTier;
import com.interstellartravel.api.thruster.ThrusterTierRegistry;
import com.interstellartravel.tile.TileThruster;

import net.minecraft.block.material.Material;
import net.minecraft.block.properties.IProperty;
import net.minecraft.block.properties.PropertyDirection;
import net.minecraft.block.properties.PropertyInteger;
import net.minecraft.block.state.BlockStateContainer;
import net.minecraft.block.state.IBlockState;
import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.NonNullList;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * 普通推进器方块（设定文档 9.2 / 4.2 / 4.3）。
 *
 * <p>注册名 {@code interstellar_travel:thruster_block}；
 * {@code TIER} 0~4 对应 T1~T5，等级存储于方块实体；
 * {@code FACING} 为 6 向朝向（文档 9.2「可朝 6 个方向放置」）。</p>
 *
 * <p>推力 / 数量上限的数值计算全部在
 * {@link ThrusterTierRegistry} 与 {@code com.interstellartravel.math.ThrusterMath} 中，
 * 本类只负责方块状态。</p>
 */
public class BlockThruster extends BlockMachineBase {

    /** 等级 0~4 -> T1~T5（文档 4.2）。 */
    public static final PropertyInteger TIER = PropertyInteger.create("tier", 0, 4);

    /** 朝向，6 向。判定逻辑 2.2 用它判断「与控制器同轴」。 */
    public static final PropertyDirection FACING = PropertyDirection.create("facing");

    /** 变体总数：T1~T5。 */
    public static final int TIER_COUNT = 5;

    public BlockThruster() {
        super(Material.IRON, "thruster_block");
        setHardness(4.0F);
        setResistance(12.0F);
        setDefaultState(this.blockState.getBaseState()
                .withProperty(TIER, Integer.valueOf(0))
                .withProperty(FACING, EnumFacing.NORTH));
    }

    /* =====================================================================
     *  状态
     * ===================================================================== */

    @Override
    protected BlockStateContainer createBlockState() {
        return new BlockStateContainer(this, new IProperty[] { TIER, FACING });
    }
    @Override
    public IBlockState getStateFromMeta(int meta) {
        return getDefaultState().withProperty(FACING,EnumFacing.byIndex(meta & 7));
    }
    @Override
    public int getMetaFromState(IBlockState state) {
        return state.getValue(FACING).getIndex();
    }
    @Override
    public IBlockState getActualState(IBlockState state,net.minecraft.world.IBlockAccess world,BlockPos pos) {
        TileEntity tile=world.getTileEntity(pos);
        return tile instanceof TileThruster ? state.withProperty(TIER,((TileThruster)tile).getTier()) : state;
    }
    @Override
    public void getDrops(NonNullList<ItemStack> drops,net.minecraft.world.IBlockAccess world,BlockPos pos,IBlockState state,int fortune) {
        drops.add(new ItemStack(this,1,damageDropped(getActualState(state,world,pos))));
    }
    @Override
    public ItemStack getPickBlock(IBlockState state,net.minecraft.util.math.RayTraceResult target,World world,BlockPos pos,net.minecraft.entity.player.EntityPlayer player) {
        return new ItemStack(this,1,damageDropped(getActualState(state,world,pos)));
    }
    @Override
    public boolean removedByPlayer(IBlockState state,World world,BlockPos pos,net.minecraft.entity.player.EntityPlayer player,boolean harvest) {
        return harvest || super.removedByPlayer(state,world,pos,player,false);
    }
    @Override
    public void harvestBlock(World world,net.minecraft.entity.player.EntityPlayer player,BlockPos pos,IBlockState state,TileEntity tile,ItemStack tool) {
        super.harvestBlock(world,player,pos,getActualState(state,world,pos),tile,tool);
        world.setBlockToAir(pos);
    }
    @Override
    public IBlockState getStateForPlacement(World world, BlockPos pos, EnumFacing facing,
                                            float hitX, float hitY, float hitZ, int meta,
                                            EntityLivingBase placer, EnumHand hand) {
        return getDefaultState()
                .withProperty(TIER, Integer.valueOf(meta <= 0 ? 0 : (meta > 4 ? 4 : meta)))
                .withProperty(FACING, BlockController.facingOf(placer));
    }

    @Override
    public void onBlockPlacedBy(World world, BlockPos pos, IBlockState state,
                                EntityLivingBase placer, ItemStack stack) {
        super.onBlockPlacedBy(world, pos, state, placer, stack);
        final TileEntity tile = world.getTileEntity(pos);
        if (tile instanceof TileThruster) {
            final TileThruster thruster = (TileThruster) tile;
            thruster.setTier(stack.getMetadata());
            thruster.setFacing(state.getValue(FACING));
            thruster.markDirty();
            world.notifyBlockUpdate(pos,state,state,3);
        }
    }

    /* =====================================================================
     *  变体（文档 9.2：T1~T5）
     * ===================================================================== */

    @Override
    @SideOnly(Side.CLIENT)
    public void getSubBlocks(CreativeTabs tab, NonNullList<ItemStack> list) {
        for (int tier = 0; tier < TIER_COUNT; tier++) {
            list.add(new ItemStack(this, 1, tier));
        }
    }

    @Override
    public int damageDropped(IBlockState state) {
        return state.getValue(TIER).intValue();
    }

    /* =====================================================================
     *  TileEntity
     * ===================================================================== */

    @Override
    public TileEntity createNewTileEntity(World world, int meta) {
        final TileThruster tile = new TileThruster();
        tile.setFacing(EnumFacing.byIndex(meta & 7));
        return tile;
    }

    /* =====================================================================
     *  辅助
     * ===================================================================== */

    /** meta -> 等级 id（{@code T1}~{@code T5}）。文档 4.2。 */
    public static String tierId(int tier) {
        return "T" + (Math.max(0, Math.min(tier, TIER_COUNT - 1)) + 1);
    }

    /** meta -> 等级对象；非法 meta 退化为 T1。 */
    public static IThrusterTier tierOf(int tier) {
        IThrusterTier found = ThrusterTierRegistry.INSTANCE.get(tierId(tier));
        if (found == null) {
            found = ThrusterTierRegistry.INSTANCE.get("T1");
        }
        return found;
    }

    /** 该等级的速度上限（Au/s），T5 可能为无限。 */
    public static double speedLimitOf(int tier) {
        final IThrusterTier t = tierOf(tier);
        return t == null ? 0.0D : t.effectiveSpeedLimit();
    }

    /** 全部等级 id，供 GUI 展示（文档 11.1 的 T1~T5 计数行）。 */
    public static List<IThrusterTier> allTiers() {
        return ThrusterTierRegistry.INSTANCE.getNormalTiers();
    }
}
