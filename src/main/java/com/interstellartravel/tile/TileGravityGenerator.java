package com.interstellartravel.tile;

import com.interstellartravel.math.Constants;
import com.interstellartravel.math.GravityMath;

import com.interstellartravel.world.GravityGeneratorHandler;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.play.server.SPacketUpdateTileEntity;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.ITickable;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;

/**
 * 重力发生器 TileEntity（设定文档 9.5 / 8.2 与判定逻辑「六、6.2 重力发生器判定」）。
 *
 * <ul>
 *   <li>作用范围 {@code 33 × 33 × 33}（{@link Constants#gravityGeneratorRange}）；</li>
 *   <li>默认重力与主世界一致（{@link Constants#gravityGeneratorDefaultGravity}）；</li>
 *   <li>支持按维度配置（文档 8.2「单独设置」），见 {@link #getGravityFor(String)}。</li>
 * </ul>
 *
 * <p>范围内判定必须走 {@link #isInsideRange(BlockPos)} / {@link #isInsideRange(Vec3d)}。</p>
 */
public class TileGravityGenerator extends TileEntity implements ITickable {

    /** 当前是否工作（可被红石关闭，或配置整体关闭）。 */
    private boolean active = true;

    /** 以方块为中心的作用范围边长（格）。 */
    private int range = Math.max(1, Constants.gravityGeneratorRange);

    /** 该发生器所属维度 id（文档 8.2：每个维度独立设置）。 */
    private String dimensionId = "";

    /** 已累计的作用 tick 数（用于状态显示）。 */
    private long activeTicks;

    /** 按维度单独设置的重力倍率（文档 8.2）；&lt;= 0 表示使用默认值。 */
    private double customGravity;

    /* =====================================================================
     *  ITickable
     * ===================================================================== */

    private double syncedGravity = Double.NaN;
    private boolean checkPower;

    @Override
    public void onLoad() {
        super.onLoad();
        if (!world.isRemote) {
            refreshRange();
            dimensionId = world.provider.getDimensionType().getName();
            checkPower = true;
        }
        GravityGeneratorHandler.load(this);
    }

    @Override
    public void invalidate() {
        GravityGeneratorHandler.unload(this);
        super.invalidate();
    }

    @Override
    public void onChunkUnload() {
        GravityGeneratorHandler.unload(this);
        super.onChunkUnload();
    }

    @Override
    public void update() {
        if (world == null || world.isRemote) return;
        if (checkPower) {
            checkPower = false;
            setActive(!world.isBlockPowered(pos));
        }
        if (range != Math.max(1, Constants.gravityGeneratorRange) ||
                syncedGravity != effectiveGravity()) {
            refreshRange();
            syncField();
        }
        if (isActive()) activeTicks++;
    }

    private double effectiveGravity() {
        return active && Constants.gravityGeneratorEnabled
                ? getGravityFor(dimensionId) : -1;
    }

    private void syncField() {
        markDirty();
        if (world == null || world.isRemote) return;
        syncedGravity = effectiveGravity();
        var state = world.getBlockState(pos);
        world.notifyBlockUpdate(pos, state, state, 2);
    }

    @Override
    public NBTTagCompound getUpdateTag() {
        NBTTagCompound tag = writeToNBT(new NBTTagCompound());
        tag.setDouble("FieldGravity", effectiveGravity());
        return tag;
    }

    @Override
    public SPacketUpdateTileEntity getUpdatePacket() {
        return new SPacketUpdateTileEntity(pos, 0, getUpdateTag());
    }

    @Override
    public void onDataPacket(NetworkManager network, SPacketUpdateTileEntity packet) {
        handleUpdateTag(packet.getNbtCompound());
    }

    @Override
    public void handleUpdateTag(NBTTagCompound tag) {
        super.handleUpdateTag(tag);
        syncedGravity = tag.getDouble("FieldGravity");
    }

    /* =====================================================================
     *  范围（判定逻辑 6.2）
     * ===================================================================== */

    /** 作用范围边长（33）。 */
    public int getRange() {
        return range;
    }

    /** 由配置刷新范围（配置重载后调用）。 */
    public void refreshRange() {
        range = Math.max(1, Constants.gravityGeneratorRange);
    }

    /**
     * 目标方块是否落在作用范围内。
     *
     * <p>文档 8.2 的范围是 33×33×33 的立方体，因此取切比雪夫距离
     * （三轴各自差值都 ≤ 半范围）。</p>
     */
    public boolean isInsideRange(BlockPos target) {
        if (target == null || pos == null) {
            return false;
        }
        return inAxis(target.getX() - pos.getX()) && inAxis(target.getY() - pos.getY())
                && inAxis(target.getZ() - pos.getZ());
    }

    private boolean inAxis(int offset) {
        return offset >= -(range / 2) && offset < range - range / 2;
    }

    public boolean isInsideRange(Vec3d target) {
        return target != null && isInsideRange(new BlockPos(target));
    }

    public boolean isInsideRange(double x, double y, double z) {
        return isInsideRange(new Vec3d(x, y, z));
    }

    /* =====================================================================
     *  重力（文档 8.2 / 6.2）
     * ===================================================================== */

    /** 该发生器当前能否对目标生效（工作 + 在范围内）。 */
    public boolean appliesTo(BlockPos target) {
        return isActive() && isInsideRange(target);
    }

    /**
     * 范围内的重力倍率（1.0 = 主世界）。
     *
     * <p>按维度查询：文档 8.2 允许「单独设置」，这里用 {@code dimensionId} 作为键，
     * 由飞船 / 维度逻辑写入自定义值；未设置时用默认值。</p>
     */
    public double getGravityFor(String dimension) {
        if (world != null && world.isRemote && !Double.isNaN(syncedGravity)) return Math.max(0, syncedGravity);
        if (!active || !Constants.gravityGeneratorEnabled) {
            return 0.0D;
        }
        if (dimension != null && !dimension.isEmpty()
                && dimension.equalsIgnoreCase(dimensionId)
                && customGravity > 0.0D) {
            return customGravity;
        }
        return Constants.gravityGeneratorDefaultGravity;
    }

    /** 以主世界表面重力为基准的实际重力加速度（block/s²）。 */
    public double getGravityAcceleration(String dimension) {
        return GravityMath.surfaceGravity(Constants.EARTH_MASS, Constants.EARTH_RADIUS)
                * getGravityFor(dimension);
    }

    /* ------------------------------------------------------------------ */

    public double getCustomGravity() {
        return customGravity;
    }

    /** 按维度单独设置重力倍率（文档 8.2）。{@code <= 0} 表示回落到默认值。 */
    public void setCustomGravity(double customGravity) {
        this.customGravity = customGravity;
        syncField();
    }

    public boolean isActive() {
        if (world != null && world.isRemote && !Double.isNaN(syncedGravity)) return syncedGravity >= 0;
        return active && Constants.gravityGeneratorEnabled;
    }

    public void setActive(boolean active) {
        if (this.active != active) {
            this.active = active;
            syncField();
        }
    }

    public String getDimensionId() {
        return dimensionId;
    }

    public long getActiveTicks() {
        return activeTicks;
    }

    /* =====================================================================
     *  NBT
     * ===================================================================== */

    @Override
    public NBTTagCompound writeToNBT(NBTTagCompound compound) {
        super.writeToNBT(compound);
        compound.setBoolean("Active", active);
        compound.setInteger("Range", range);
        compound.setString("DimensionId", dimensionId == null ? "" : dimensionId);
        compound.setDouble("CustomGravity", customGravity);
        compound.setLong("ActiveTicks", activeTicks);
        return compound;
    }

    @Override
    public void readFromNBT(NBTTagCompound compound) {
        super.readFromNBT(compound);
        active = !compound.hasKey("Active") || compound.getBoolean("Active");
        range = Math.max(1, compound.hasKey("Range") ? compound.getInteger("Range") : Constants.gravityGeneratorRange);
        dimensionId = compound.getString("DimensionId");
        customGravity = compound.getDouble("CustomGravity");
        activeTicks = compound.getLong("ActiveTicks");
    }
}
