package com.interstellartravel.tile;

import com.interstellartravel.math.ThrusterMode;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;

public abstract class TileThrusterBase extends TileEntity {
    private ThrusterMode mode = ThrusterMode.NORMAL;

    public final ThrusterMode mode() { return mode; }

    public final void toggleMode() {
        mode = mode == ThrusterMode.NORMAL ? ThrusterMode.OVERCLOCK : ThrusterMode.NORMAL;
        markDirty();
    }

    @Override public NBTTagCompound writeToNBT(NBTTagCompound tag) {
        super.writeToNBT(tag);
        tag.setBoolean("Overclock", mode == ThrusterMode.OVERCLOCK);
        return tag;
    }

    @Override public void readFromNBT(NBTTagCompound tag) {
        super.readFromNBT(tag);
        mode = tag.getBoolean("Overclock") ? ThrusterMode.OVERCLOCK : ThrusterMode.NORMAL;
    }
}
