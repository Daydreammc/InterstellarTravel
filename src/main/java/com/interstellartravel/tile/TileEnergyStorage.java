package com.interstellartravel.tile;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraftforge.energy.IEnergyStorage;

/**
 * Forge Energy（RF）存储，供霍尔推进器使用（设定文档 4.4 / 9.4 / 11.4）。
 *
 * <p>容量默认 {@code Long.MAX_VALUE}（文档 4.4「RF 存储上限」）。</p>
 *
 * <p>Forge Energy 接口本身使用 {@code int}，而文档要求 long 级容量，
 * 因此本实现内部全部用 {@code long}，只在跨接口处做饱和转换。</p>
 */
public class TileEnergyStorage implements IEnergyStorage {

    /** 文档 4.4：RF 存储上限 = Long.MAX_VALUE。 */
    public static final long UNLIMITED = Long.MAX_VALUE;

    private final long capacity;
    private final long receiveLimit;
    private final long extractLimit;

    private long energy;
    private boolean dirty;

    public TileEnergyStorage() {
        this(UNLIMITED, UNLIMITED, UNLIMITED);
    }

    public TileEnergyStorage(long capacity, long maxReceive, long maxExtract) {
        this.capacity = capacity <= 0L ? UNLIMITED : capacity;
        this.receiveLimit = maxReceive <= 0L ? UNLIMITED : maxReceive;
        this.extractLimit = maxExtract <= 0L ? UNLIMITED : maxExtract;
    }

    /* =====================================================================
     *  IEnergyStorage
     * ===================================================================== */

    @Override
    public int receiveEnergy(int maxReceive, boolean simulate) {
        if (maxReceive <= 0) {
            return 0;
        }
        final long accepted = receiveEnergyInternal(maxReceive, simulate);
        return accepted > Integer.MAX_VALUE ? Integer.MAX_VALUE : (int) accepted;
    }

    @Override
    public int extractEnergy(int maxExtract, boolean simulate) {
        if (maxExtract <= 0) {
            return 0;
        }
        final long taken = extractEnergyInternal(maxExtract, simulate);
        return taken > Integer.MAX_VALUE ? Integer.MAX_VALUE : (int) taken;
    }

    @Override
    public int getEnergyStored() {
        return energy > Integer.MAX_VALUE ? Integer.MAX_VALUE : (int) energy;
    }

    @Override
    public int getMaxEnergyStored() {
        return capacity > Integer.MAX_VALUE ? Integer.MAX_VALUE : (int) capacity;
    }

    @Override
    public boolean canExtract() {
        return extractLimit > 0L;
    }

    @Override
    public boolean canReceive() {
        return receiveLimit > 0L;
    }

    /* =====================================================================
     *  long 版本（内部使用）
     * ===================================================================== */

    public long getEnergyStoredLong() {
        return energy;
    }

    public long getMaxEnergyStoredLong() {
        return capacity;
    }

    public void setEnergyStored(long value) {
        final long clamped = value < 0L ? 0L : (value > capacity ? capacity : value);
        if (clamped != energy) {
            energy = clamped;
            dirty = true;
        }
    }

    public long receiveEnergyInternal(long amount, boolean simulate) {
        if (amount <= 0L || !canReceive()) {
            return 0L;
        }
        final long accepted = Math.min(Math.min(amount, receiveLimit), capacity - energy);
        if (accepted <= 0L) {
            return 0L;
        }
        if (!simulate) {
            energy += accepted;
            dirty = true;
        }
        return accepted;
    }

    public long extractEnergyInternal(long amount, boolean simulate) {
        if (amount <= 0L || !canExtract()) {
            return 0L;
        }
        final long taken = Math.min(Math.min(amount, extractLimit), energy);
        if (taken <= 0L) {
            return 0L;
        }
        if (!simulate) {
            energy -= taken;
            dirty = true;
        }
        return taken;
    }

    /* =====================================================================
     *  辅助
     * ===================================================================== */

    /** 能量填充比例（GUI 11.4 的能量存储进度条）。 */
    public double getFillFraction() {
        if (capacity == UNLIMITED) {
            // 无上限时用一个便于显示的参考量（1 亿 RF）作为满格基准
            return Math.min(1.0D, energy / 100_000_000.0D);
        }
        return (double) energy / (double) capacity;
    }

    public boolean isEmpty() {
        return energy <= 0L;
    }

    public boolean isDirty() {
        return dirty;
    }

    public void clearDirty() {
        dirty = false;
    }

    /* =====================================================================
     *  NBT
     * ===================================================================== */

    public NBTTagCompound writeToNBT(NBTTagCompound tag) {
        tag.setLong("Energy", energy);
        return tag;
    }

    public void readFromNBT(NBTTagCompound tag) {
        setEnergyStored(tag.getLong("Energy"));
        dirty = false;
    }

    @Override
    public String toString() {
        return "TileEnergyStorage{" + energy + "/" + (capacity == UNLIMITED ? "MAX" : capacity) + " RF}";
    }
}
