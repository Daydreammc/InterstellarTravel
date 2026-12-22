package com.interstellartravel.tile;

import com.interstellartravel.api.thruster.IThrusterTier;
import com.interstellartravel.api.thruster.ThrusterTierRegistry;
import com.interstellartravel.math.ThrusterMath;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.EnumFacing;

/**
 * 普通推进器 TileEntity（设定文档 9.2 / 4.2 / 4.3 与判定逻辑「二、2.1」）。
 *
 * <p>保存等级（tier，0~4 = T1~T5）与朝向（facing）。</p>
 *
 * <p>推力必须调用
 * {@code ThrusterTierRegistry.INSTANCE.get("T" + (tier + 1)).thrustAt(throttle)}，
 * 这样配置文件对等级数值的覆写（{@code thruster.T3.thrustMultiplier} 等）会自动生效。</p>
 */
public class TileThruster extends TileThrusterBase {

    /** 0~4 -> T1~T5（文档 4.2）。 */
    public static final int MAX_TIER = 4;

    private int tier;
    private EnumFacing facing = EnumFacing.NORTH;

    /** GUI / 物理模拟写入的当前油门（0~1）。 */
    private double throttle;

    /** 当前是否因为超出数量上限而不工作（文档判定逻辑 2.1）。 */
    private boolean suppressed;

    public TileThruster() {}

    /* =====================================================================
     *  等级 / 朝向
     * ===================================================================== */

    public int getTier() {
        return tier;
    }

    public void setTier(int tier) {
        this.tier = Math.max(0, Math.min(tier, MAX_TIER));
        markDirty();
    }

    /** 等级 id：{@code T1} ~ {@code T5}（文档 4.2）。 */
    public String getTierId() {
        return "T" + (tier + 1);
    }

    public IThrusterTier getTierDefinition() {
        IThrusterTier found = ThrusterTierRegistry.INSTANCE.get(getTierId());
        if (found == null) {
            found = ThrusterTierRegistry.INSTANCE.get("T1");
        }
        return found;
    }

    public boolean hasFrontClearance() {
        return ThrusterClearance.isClear(world, pos, facing);
    }

    public EnumFacing getThrustDirection() {
        return facing.getOpposite();
    }

    public EnumFacing getFacing() {
        return facing;
    }

    public void setFacing(EnumFacing facing) {
        this.facing = facing == null ? EnumFacing.NORTH : facing;
        markDirty();
    }

    /* =====================================================================
     *  推力（文档 4.2 / 12.3）
     * ===================================================================== */

    /**
     * 单个推进器在给定油门下的推力。
     *
     * <p>按规定使用注册表：
     * {@code ThrusterTierRegistry.INSTANCE.get("T"+(tier+1)).thrustAt(throttle)}。</p>
     */
    public double getThrustAt(double throttle) {
        final IThrusterTier definition = getTierDefinition();
        if (definition == null || !hasFrontClearance()) {
            return 0.0D;
        }
        return definition.thrustAt(throttle) * mode().output;
    }

    /** 使用本 TE 自己记录油门的推力。 */
    public double getCurrentThrust() {
        if (suppressed) {
            return 0.0D;
        }
        return getThrustAt(throttle);
    }

    public double getThrottle() {
        return throttle;
    }

    public void setThrottle(double throttle) {
        this.throttle = ThrusterMath.clamp01(throttle);
    }

    /** 该等级的速度上限（Au/s）；T5 在配置允许时返回 {@code Infinity}。 */
    public double getSpeedLimit() {
        final IThrusterTier definition = getTierDefinition();
        return definition == null ? 0.0D : definition.effectiveSpeedLimit();
    }

    /** 当前速度是否已被该等级的速度上限限制住（文档 4.2 注）。 */
    public boolean isSpeedCapped(double currentSpeed) {
        final IThrusterTier definition = getTierDefinition();
        return definition != null && definition.isSpeedCapped(currentSpeed);
    }

    /** 燃料效率（文档 4.2 效率倍率），用于推动燃料消耗计算。 */
    public double getFuelEfficiency() {
        final IThrusterTier definition = getTierDefinition();
        return definition == null ? 0.0D : definition.fuelEfficiency();
    }

    /* =====================================================================
     *  数量上限（按推力方向和等级独立计算）
     * ===================================================================== */

    public boolean isSuppressed() {
        return suppressed;
    }

    public void setSuppressed(boolean suppressed) {
        this.suppressed = suppressed;
    }

    /** 在给定飞船质量下，本等级允许同时工作的推进器数量上限。 */
    public int countLimitFor(double shipMass) {
        return ThrusterTierRegistry.INSTANCE.countLimit(getTierId(), shipMass);
    }

    /* =====================================================================
     *  NBT
     * ===================================================================== */

    @Override
    public NBTTagCompound writeToNBT(NBTTagCompound compound) {
        super.writeToNBT(compound);
        compound.setInteger("Tier", tier);
        compound.setInteger("Facing", facing.getIndex());
        compound.setDouble("Throttle", throttle);
        return compound;
    }

    @Override
    public void readFromNBT(NBTTagCompound compound) {
        super.readFromNBT(compound);
        tier = Math.max(0, Math.min(compound.getInteger("Tier"), MAX_TIER));
        facing = EnumFacing.byIndex(compound.getInteger("Facing") & 7);
        throttle = compound.getDouble("Throttle");
    }
    @Override
    public NBTTagCompound getUpdateTag(){return writeToNBT(new NBTTagCompound());}
    @Override
    public net.minecraft.network.play.server.SPacketUpdateTileEntity getUpdatePacket(){
        return new net.minecraft.network.play.server.SPacketUpdateTileEntity(pos,0,getUpdateTag());
    }
    @Override
    public void onDataPacket(net.minecraft.network.NetworkManager manager,net.minecraft.network.play.server.SPacketUpdateTileEntity packet){
        readFromNBT(packet.getNbtCompound());
        world.markBlockRangeForRenderUpdate(pos,pos);
    }
}
