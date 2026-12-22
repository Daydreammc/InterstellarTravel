package com.interstellartravel.tile;

import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.SoundEvent;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.IWorldEventListener;
import net.minecraft.world.World;

/** Observe native block replacements, including Galacticraft pressurization and leaks. */
final class StructureUpdates implements IWorldEventListener {
    private final TileSpaceStationCore core;

    StructureUpdates(TileSpaceStationCore core) {
        this.core = core;
    }

    @Override
    public void notifyBlockUpdate(World world, BlockPos pos, IBlockState oldState, IBlockState newState, int flags) {
        if (oldState != newState) core.blockChanged(pos, oldState.getBlock() != newState.getBlock());
    }

    @Override public void notifyLightSet(BlockPos pos) {}
    @Override public void markBlockRangeForRenderUpdate(int a, int b, int c, int d, int e, int f) {}
    @Override public void playSoundToAllNearExcept(EntityPlayer p, SoundEvent s, SoundCategory c,
            double x, double y, double z, float volume, float pitch) {}
    @Override public void playRecord(SoundEvent s, BlockPos pos) {}
    @Override public void spawnParticle(int id, boolean ignore, double x, double y, double z,
            double vx, double vy, double vz, int... data) {}
    @Override public void spawnParticle(int id, boolean ignore, boolean minimal, double x, double y,
            double z, double vx, double vy, double vz, int... data) {}
    @Override public void onEntityAdded(Entity entity) {}
    @Override public void onEntityRemoved(Entity entity) {}
    @Override public void broadcastSound(int id, BlockPos pos, int data) {}
    @Override public void playEvent(EntityPlayer player, int id, BlockPos pos, int data) {}
    @Override public void sendBlockBreakProgress(int id, BlockPos pos, int progress) {}
}
