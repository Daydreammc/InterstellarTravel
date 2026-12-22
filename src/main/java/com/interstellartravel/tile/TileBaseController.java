package com.interstellartravel.tile;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;

/** The base controller only reads Galacticraft's atmospheric blocks. */
public class TileBaseController extends TileEntity {
    private EnumFacing facing = EnumFacing.NORTH;

    public EnumFacing getFacing() { return facing; }

    public void setFacing(EnumFacing facing) {
        this.facing = facing == null ? EnumFacing.NORTH : facing;
        markDirty();
    }

    public boolean isSealed() {
        BlockPos front = pos.offset(facing);
        return world != null && world.isBlockLoaded(front)
                && ShipStructureScan.breathable(world.getBlockState(front).getBlock());
    }

    @Override
    public NBTTagCompound writeToNBT(NBTTagCompound compound) {
        super.writeToNBT(compound);
        compound.setInteger("Facing", facing.getIndex());
        return compound;
    }

    @Override
    public void readFromNBT(NBTTagCompound compound) {
        super.readFromNBT(compound);
        facing = EnumFacing.byIndex(compound.getInteger("Facing") & 7);
    }
}
