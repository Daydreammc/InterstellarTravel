package com.interstellartravel.block;

import com.interstellartravel.ShellMaterials;
import com.interstellartravel.core.GuiIds;
import com.interstellartravel.tile.TileRocketPartsAssembler;
import net.minecraft.block.material.Material;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

public class BlockRocketPartsAssembler extends BlockMachineBase {
    public BlockRocketPartsAssembler() {
        super(Material.IRON, "rocket_parts_assembler");
        setHardness(5.0F);
        setResistance(15.0F);
    }

    @Override
    protected int guiId() {
        return GuiIds.ROCKET_PARTS_ASSEMBLER;
    }

    @Override
    public TileEntity createNewTileEntity(World world, int meta) {
        return new TileRocketPartsAssembler();
    }

    @Override
    public boolean onBlockActivated(World world, BlockPos pos, IBlockState state,
                                    EntityPlayer player, EnumHand hand, EnumFacing side,
                                    float hitX, float hitY, float hitZ) {
        if (player.isSneaking() && hand == EnumHand.MAIN_HAND && !player.getHeldItemMainhand().isEmpty()
                && player.canUseCommand(2, "itshell")) {
            if (player instanceof EntityPlayerMP serverPlayer) ShellMaterials.open(serverPlayer);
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
