package com.interstellartravel.block;

import com.interstellartravel.tile.TileFuelTank;
import net.minecraft.block.material.Material;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.TextComponentTranslation;
import net.minecraft.world.World;
import net.minecraftforge.fluids.FluidUtil;

public class BlockFuelTank extends BlockMachineBase {
    public BlockFuelTank() {
        super(Material.IRON, "fuel_tank");
        setHardness(3.0F);
        setResistance(8.0F);
    }

    @Override public TileEntity createNewTileEntity(World world, int meta) { return new TileFuelTank(); }

    @Override
    public boolean onBlockActivated(World world, BlockPos pos, IBlockState state, EntityPlayer player,
                                    EnumHand hand, EnumFacing side, float x, float y, float z) {
        if (!(world.getTileEntity(pos) instanceof TileFuelTank tank)) return false;
        if (!world.isRemote && !FluidUtil.interactWithFluidHandler(player, hand, world, pos, side))
            player.sendStatusMessage(new TextComponentTranslation("message.interstellar_travel.fuel_tank",
                    tank.fuelAmount(), TileFuelTank.capacityMb()), true);
        return true;
    }
}
