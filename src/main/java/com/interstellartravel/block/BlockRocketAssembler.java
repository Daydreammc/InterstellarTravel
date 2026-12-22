package com.interstellartravel.block;

import com.interstellartravel.core.GuiIds;
import com.interstellartravel.api.mass.IMassAnchor;
import com.interstellartravel.tile.TileRocketAssembler;
import net.minecraft.block.material.EnumPushReaction;
import net.minecraft.block.material.Material;
import net.minecraft.block.properties.PropertyDirection;
import net.minecraft.block.properties.PropertyInteger;
import net.minecraft.block.state.BlockStateContainer;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumBlockRenderType;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

public class BlockRocketAssembler extends BlockMachineBase implements IMassAnchor {
    public static final PropertyDirection FACING =
            PropertyDirection.create("facing", EnumFacing.Plane.HORIZONTAL);
    public static final PropertyInteger SECTION = PropertyInteger.create("section", 0, 2);

    public BlockRocketAssembler() {
        super(Material.IRON, "rocket_assembler");
        setHardness(5.0F);
        setResistance(15.0F);
        setDefaultState(blockState.getBaseState().withProperty(FACING, EnumFacing.NORTH)
                .withProperty(SECTION, 0));
    }

    @Override
    public boolean carriesMachineMass(IBlockState state) {
        return state.getValue(SECTION) == 0;
    }

    @Override
    protected int guiId() { return GuiIds.ROCKET_ASSEMBLER; }

    @Override
    protected BlockStateContainer createBlockState() {
        return new BlockStateContainer(this, FACING, SECTION);
    }

    @Override
    public IBlockState getStateFromMeta(int meta) {
        return getDefaultState().withProperty(FACING, EnumFacing.byHorizontalIndex(meta & 3))
                .withProperty(SECTION, Math.min(2, (meta & 15) >> 2));
    }

    @Override
    public int getMetaFromState(IBlockState state) {
        return state.getValue(FACING).getHorizontalIndex() | (state.getValue(SECTION) << 2);
    }

    private boolean hasSpace(World world, BlockPos base, IBlockState existingBase) {
        if (world.isOutsideBuildHeight(base.up(2))) return false;
        for (int section = 1; section <= 2; section++) {
            BlockPos p = base.up(section);
            if (existingBase != null && world.getBlockState(p) == existingBase.withProperty(SECTION, section)) continue;
            if (!world.getWorldBorder().contains(p) || !world.isAirBlock(p)
                    || !world.checkNoEntityCollision(new AxisAlignedBB(p))) return false;
        }
        return true;
    }

    @Override
    public boolean canPlaceBlockAt(World world, BlockPos pos) {
        return super.canPlaceBlockAt(world, pos) && hasSpace(world, pos, null);
    }

    @Override
    public IBlockState getStateForPlacement(World world, BlockPos pos, EnumFacing facing,
            float hitX, float hitY, float hitZ, int meta, EntityLivingBase placer, EnumHand hand) {
        return getDefaultState().withProperty(FACING, BlockController.horizontalFacingOf(placer));
    }

    // Also used when an existing single-block machine is loaded from an older save.
    public boolean completeColumn(World world, BlockPos pos, IBlockState base) {
        if (base.getBlock() != this || base.getValue(SECTION) != 0) return false;
        IBlockState middle = base.withProperty(SECTION, 1);
        IBlockState top = base.withProperty(SECTION, 2);
        if (world.getBlockState(pos.up()) == middle && world.getBlockState(pos.up(2)) == top) return true;
        if (!hasSpace(world, pos, base)) return false;
        world.setBlockState(pos.up(), middle, 2);
        world.setBlockState(pos.up(2), top, 2);
        world.notifyNeighborsOfStateChange(pos.up(), this, false);
        world.notifyNeighborsOfStateChange(pos.up(2), this, false);
        return world.getBlockState(pos.up()) == middle && world.getBlockState(pos.up(2)) == top;
    }

    @Override
    public void onBlockPlacedBy(World world, BlockPos pos, IBlockState state,
                                EntityLivingBase placer, ItemStack stack) {
        super.onBlockPlacedBy(world, pos, state, placer, stack);
        if (!world.isRemote) completeColumn(world, pos, state);
        TileEntity tile = world.getTileEntity(pos);
        if (tile instanceof TileRocketAssembler) ((TileRocketAssembler) tile).setFacing(state.getValue(FACING));
    }

    @Override
    public boolean onBlockActivated(World world, BlockPos pos, IBlockState state, EntityPlayer player,
                                    EnumHand hand, EnumFacing side, float x, float y, float z) {
        BlockPos base = pos.down(state.getValue(SECTION));
        if (!(world.getTileEntity(base) instanceof TileRocketAssembler)) return false;
        return super.onBlockActivated(world, base, world.getBlockState(base), player, hand, side, x, y, z);
    }

    @Override
    public void breakBlock(World world, BlockPos pos, IBlockState state) {
        super.breakBlock(world, pos, state);
        if (world.isRemote || world.restoringBlockSnapshots) return;
        int section = state.getValue(SECTION);
        BlockPos base = pos.down(section);
        for (int i = 0; i < 3; i++) {
            BlockPos part = base.up(i);
            if (i != section && world.getBlockState(part) == state.withProperty(SECTION, i)) {
                world.setBlockToAir(part);
            }
        }
    }

    @Override
    public boolean hasTileEntity(IBlockState state) { return state.getValue(SECTION) == 0; }

    @Override
    public TileEntity createNewTileEntity(World world, int meta) {
        return (meta & 12) == 0 ? new TileRocketAssembler() : null;
    }

    @Override
    public EnumBlockRenderType getRenderType(IBlockState state) { return EnumBlockRenderType.MODEL; }

    @Override
    public EnumPushReaction getPushReaction(IBlockState state) { return EnumPushReaction.BLOCK; }
}
