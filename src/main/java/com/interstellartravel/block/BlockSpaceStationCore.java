package com.interstellartravel.block;

import java.util.Random;

import com.interstellartravel.Tags;
import com.interstellartravel.tile.TileSpaceStationCore;

import net.minecraft.block.Block;
import net.minecraft.block.material.EnumPushReaction;
import net.minecraft.block.material.Material;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.Explosion;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import net.minecraftforge.event.world.BlockEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;

/**
 * 空间站核心方块（设定文档「五、空间站核心」/ 9.11 与判定逻辑「十、空间站判定逻辑」）。
 *
 * <p>注册名 {@code interstellar_travel:space_station_core}。</p>
 *
 * <h2>不可破坏</h2>
 * <ul>
 *   <li>{@code getBlockHardness} 返回 -1（原版「基岩」语义）；</li>
 *   <li>{@code canEntityDestroy} / {@code canHarvestBlock} 返回 false；</li>
 *   <li>抗爆强度设为极大值，且用 {@link BlockEvent.BreakEvent} 兜底。</li>
 * </ul>
 *
 * <h2>不可移动</h2>
 * <ul>
 *   <li>{@code getBlockHardness} 返回 -1：原版 {@code BlockPistonBase#canPush} 对
 *       硬度为 -1 的方块直接返回 false（与基岩同款），活塞无法推动 / 拉回；</li>
 *   <li>额外覆写 {@link #getPushReaction(IBlockState)} 返回
 *       {@code EnumPushReaction.BLOCK}，把这一语义显式写出来，
 *       其它模组的移动 / 框架类逻辑也会据此跳过本方块；</li>
 *   <li>抗爆强度极大，配合硬度 -1，爆炸也无法移除。</li>
 * </ul>
 *
 * <p>静态监听方法集中在本类内，通过 {@code @Mod.EventBusSubscriber} 自动注册。</p>
 */
@Mod.EventBusSubscriber(modid = Tags.MODID)
public class BlockSpaceStationCore extends BlockMachineBase {

    public BlockSpaceStationCore() {
        super(Material.IRON, "space_station_core");
        setHardness(-1.0F);          // 文档「五」：无法以任何手段破坏
        setResistance(6_000_000.0F); // 抗爆：高于原版防爆石
        setLightLevel(0.6F);
    }

    @Override
    protected int guiId() {
        return -1;
    }

    /* =====================================================================
     *  不可破坏
     * ===================================================================== */

    @Override
    public float getBlockHardness(IBlockState state, World world, BlockPos pos) {
        return -1.0F;
    }

    @Override
    public float getExplosionResistance(World world, BlockPos pos, Entity exploder, Explosion explosion) {
        return 6_000_000.0F;
    }

    @Override
    public boolean canEntityDestroy(IBlockState state, IBlockAccess world, BlockPos pos, Entity entity) {
        return false;
    }

    @Override
    public boolean canHarvestBlock(IBlockAccess world, BlockPos pos, EntityPlayer player) {
        return false;
    }

    @Override
    public boolean canSilkHarvest(World world, BlockPos pos, IBlockState state, EntityPlayer player) {
        return false;
    }

    @Override
    public int quantityDropped(Random random) {
        return 0;
    }

    @Override
    public boolean onBlockActivated(World world, BlockPos pos, IBlockState state,
                                    EntityPlayer player, EnumHand hand, EnumFacing side,
                                    float hitX, float hitY, float hitZ) {
        if (!world.isRemote && !player.isSneaking()
                && world.getTileEntity(pos) instanceof TileSpaceStationCore core) {
            core.refreshFromShipRegistry(player);
        }
        return true;
    }

    /* =====================================================================
     *  TileEntity
     * ===================================================================== */

    @Override
    public TileEntity createNewTileEntity(World world, int meta) {
        return new TileSpaceStationCore();
    }

    @Override
    public boolean isOpaqueCube(IBlockState state) {
        return false;
    }

    @Override
    public boolean isFullCube(IBlockState state) {
        return false;
    }

    /* =====================================================================
     *  不可移动 / 不可破坏
     * ===================================================================== */

    /**
     * 文档「五」：无法移动。
     *
     * <p>{@code BLOCK} 表示任何活塞 / 移动装置都不能推拉本方块。</p>
     */
    @Override
    public EnumPushReaction getPushReaction(IBlockState state) {
        return EnumPushReaction.BLOCK;
    }

    /** 文档「五」：无法以任何手段破坏（兜底：即使有模组绕过硬度检查也取消）。 */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onBlockBreak(BlockEvent.BreakEvent event) {
        if (isCore(event.getState())) {
            event.setCanceled(true);
        }
    }

    private static boolean isCore(IBlockState state) {
        return state != null && state.getBlock() instanceof BlockSpaceStationCore;
    }

    /** 便利：某个 ItemStack 是否为空间站核心（防止被工具 / 模组移动）。 */
    public static boolean isStationCoreStack(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return false;
        }
        final Block block = Block.getBlockFromItem(stack.getItem());
        return block instanceof BlockSpaceStationCore;
    }
}
