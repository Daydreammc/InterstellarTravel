package com.interstellartravel.block;

import com.interstellartravel.Tags;
import com.interstellartravel.config.Config;
import com.interstellartravel.core.GuiIds;
import com.interstellartravel.tile.TileController;

import net.minecraft.block.BlockContainer;
import net.minecraft.block.material.Material;
import net.minecraft.block.properties.IProperty;
import net.minecraft.block.properties.PropertyDirection;
import net.minecraft.block.state.BlockStateContainer;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumBlockRenderType;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

/**
 * 飞船控制器方块（设定文档 9.1 / 4.1 / 11.1）。
 *
 * <p>注册名 {@code interstellar_travel:controller_block}；正面方向 = 飞船前进方向。</p>
 *
 * <p>能力（{@code IRocketStatsHolder} / {@code IFuelStorage} / {@code IStarChartHolder} /
 * {@code IShipCore}）全部由 {@link TileController} 提供，方块本身只做转发。</p>
 */
public class BlockController extends BlockMachineBase {

    /** 正面（= 飞船前进方向），水平四向。文档 9.1。 */
    public static final PropertyDirection FACING =
            PropertyDirection.create("facing", EnumFacing.Plane.HORIZONTAL);

    public BlockController() {
        super(Material.IRON, "controller_block");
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
        return getDefaultState().withProperty(FACING,
                EnumFacing.fromAngle(placer == null ? 0.0D : placer.rotationYaw).getOpposite());
    }

    @Override
    public void onBlockPlacedBy(World world, BlockPos pos, IBlockState state,
                                EntityLivingBase placer, ItemStack stack) {
        super.onBlockPlacedBy(world, pos, state, placer, stack);
        if (world.isRemote || !(placer instanceof EntityPlayer)) {
            return;
        }
        final TileEntity tile = world.getTileEntity(pos);
        if (tile instanceof TileController) {
            final TileController controller = (TileController) tile;
            // 文档 4.11 / 9.1：飞船名称可修改，创建时默认用放置者名字，仅控制器 + 空间站核心同步
            if (stack.hasTagCompound() && stack.getTagCompound().hasKey(
                    com.interstellartravel.item.ItemController.NBT_ROCKET_STATS, 10)) {
                controller.getRocketStats().readFromNBT(stack.getTagCompound().getCompoundTag(
                        com.interstellartravel.item.ItemController.NBT_ROCKET_STATS));
            }
            controller.setShipName(placer.getName());
            controller.setOwnerId(placer.getUniqueID());
            controller.setShipPublic(true);
            controller.setLastKnownFacing(state.getValue(FACING));
            controller.markDirty();
        }
    }

    /* =====================================================================
     *  TileEntity / GUI
     * ===================================================================== */

    @Override
    public TileEntity createNewTileEntity(World world, int meta) {
        return new TileController();
    }

    @Override
    protected int guiId() {
        return GuiIds.CONTROLLER;
    }

    @Override
    public boolean onBlockActivated(World world, BlockPos pos, IBlockState state,
                                    EntityPlayer player, EnumHand hand, EnumFacing side,
                                    float hitX, float hitY, float hitZ) {
        if (!world.isRemote && player.isSneaking()) {
            final TileEntity tile = world.getTileEntity(pos);
            if (tile instanceof TileController controller) {
                controller.refreshStructure();
            }
            return true;
        }
        return super.onBlockActivated(world, pos, state, player, hand, side, hitX, hitY, hitZ);
    }

    /* =====================================================================
     *  渲染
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
    public EnumBlockRenderType getRenderType(IBlockState state) {
        return EnumBlockRenderType.MODEL;
    }

    /* ------------------------------------------------------------------ */

    /** 由 yaw 求水平朝向（其它方块也会用到）。 */
    static EnumFacing horizontalFacingOf(EntityLivingBase placer) {
        return EnumFacing.fromAngle(placer == null ? 0.0D : placer.rotationYaw).getOpposite();
    }

    /** 由 pitch / yaw 求六向朝向（文档 9.2 / 9.3 / 9.4：推进器可朝 6 个方向放置）。 */
    static EnumFacing facingOf(EntityLivingBase placer) {
        if (placer == null) {
            return EnumFacing.NORTH;
        }
        final float pitch = placer.rotationPitch;
        if (pitch > 60.0F) {
            return EnumFacing.UP;
        }
        if (pitch < -60.0F) {
            return EnumFacing.DOWN;
        }
        return EnumFacing.fromAngle(placer.rotationYaw).getOpposite();
    }
}

/**
 * 机器方块基类（包内共享，不单独占用文件）。
 *
 * <p>统一处理：注册名、创造模式标签、GUI 右键、{@code ITileEntityProvider}。</p>
 */
abstract class BlockMachineBase extends BlockContainer {
    @Override
    public EnumBlockRenderType getRenderType(IBlockState state) {
        return EnumBlockRenderType.MODEL;
    }


    private final String blockName;

    protected BlockMachineBase(Material material, String blockName) {
        super(material);
        this.blockName = blockName;
        setRegistryName(Tags.MODID, blockName);
        setTranslationKey(Tags.MODID + "." + blockName);
        setCreativeTab(com.interstellartravel.core.registry.ModBlocks.machineTab());
    }

    public String getBlockName() {
        return blockName;
    }

    /** 右键打开的 GUI 编号；返回负数表示不打开 GUI。 */
    protected int guiId() {
        return -1;
    }

    @Override
    public boolean onBlockActivated(World world, BlockPos pos, IBlockState state,
                                    EntityPlayer player, EnumHand hand, EnumFacing side,
                                    float hitX, float hitY, float hitZ) {
        if (hand == EnumHand.MAIN_HAND && player.getHeldItem(hand).isEmpty()
                && world.getTileEntity(pos) instanceof com.interstellartravel.tile.TileThrusterBase motor
                && (player.isSneaking() || guiId() < 0)) {
            if (!world.isRemote) {
                if (player.isSneaking() && player.canPlayerEdit(pos, side, player.getHeldItem(hand)))
                    motor.toggleMode();
                String key = motor.mode() == com.interstellartravel.math.ThrusterMode.NORMAL ? "normal" : "overclock";
                player.sendStatusMessage(new net.minecraft.util.text.TextComponentTranslation(
                        "message.interstellar_travel.thruster." + key), true);
            }
            return true;
        }
        final int id = guiId();
        if (id < 0) {
            return super.onBlockActivated(world, pos, state, player, hand, side, hitX, hitY, hitZ);
        }
        if (world.isRemote) {
            return true;
        }
        if (world.getTileEntity(pos) instanceof com.cleanroommc.modularui.api.IGuiHolder<?>) {
            com.cleanroommc.modularui.factory.GuiFactories.tileEntity().open(player, pos);
            return true;
        }
        player.openGui(com.interstellartravel.InterstellarTravel.instance, id,
                world, pos.getX(), pos.getY(), pos.getZ());
        return true;
    }

    /**
     * 读取配置中「氧气机器比例」之类的运行时参数。
     *
     * <p>集中放在基类里，避免每个方块各写一遍空值判断。</p>
     */
    protected static boolean configReady() {
        return Config.configuration != null;
    }

    @Override
    public void breakBlock(World world, BlockPos pos, IBlockState state) {
        // 带物品栏的机器：统一通过 DropsContents 掉落内容
        final TileEntity tile = world.getTileEntity(pos);
        if (tile instanceof com.interstellartravel.tile.DropsContents) {
            ((com.interstellartravel.tile.DropsContents) tile).dropContents();
        }
        super.breakBlock(world, pos, state);
    }
}
