package com.interstellartravel.tile;

import com.interstellartravel.math.Constants;
import com.interstellartravel.math.ThrusterMath;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.EnumFacing;

/**
 * 旋转推进器 TileEntity（设定文档 9.3 / 4.5 与判定逻辑「二、2.2」）。
 *
 * <p>输出为角速度（rad/tick）：{@code ω = E × 燃料消耗 / 飞船质量}，
 * 计算全部走 {@link ThrusterMath#rotationalAngularSpeed(double, double)}。</p>
 *
 * <p>禁用条件：与控制器同轴<b>且</b>方向沿该轴，
 * 判定走 {@link ThrusterMath#isRotationalThrusterDisabled(boolean, boolean)}。</p>
 */
public class TileRotationalThruster extends TileThrusterBase {

    private EnumFacing facing = EnumFacing.NORTH;

    /** 本推进器这一 tick 消耗的燃料（mB），由飞船物理层写入。 */
    private double fuelConsumedPerTick;

    /** 控制器朝向（用于同轴判定，由飞船逻辑同步；null = 未知，视为允许）。 */
    private EnumFacing controllerFacing;

    /** 控制器轴线（通常是控制器的正面法线），null = 未知。 */
    private EnumFacing controllerAxis;

    public TileRotationalThruster() {}

    /* =====================================================================
     *  朝向
     * ===================================================================== */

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
     *  角速度（文档 4.5 / 12.3）
     * ===================================================================== */

    /**
     * 本推进器对飞船角速度的贡献（rad/tick）。
     *
     * @param shipMass 飞船总质量 t（文档 4.7）
     */
    public double getAngularContribution(double shipMass) {
        if (isDisabled()) {
            return 0.0D;
        }
        final double raw = ThrusterMath.rotationalAngularSpeed(fuelConsumedPerTick, shipMass);
        return ThrusterMath.clampAngularSpeed(raw / (mode().output * mode().costPerImpulse)) * mode().output;
    }

    /** 在给定飞船质量下，要产生目标角速度需要多少燃料（mB/tick）。 */
    public static double fuelForAngularSpeed(double targetAngularSpeed, double shipMass) {
        return ThrusterMath.rotationalFuelForAngularSpeed(targetAngularSpeed, shipMass);
    }

    /** 本推进器能否产生「方向沿该轴」的力矩（文档 2.2）。 */
    public boolean isDisabled() {
        if (!hasFrontClearance()) return true;
        if (controllerAxis == null || controllerFacing == null) {
            return false;
        }
        final boolean sameAxis = facing.getAxis() == controllerAxis.getAxis();
        final boolean alongThatAxis = facing == controllerFacing || facing == controllerFacing.getOpposite();
        return ThrusterMath.isRotationalThrusterDisabled(sameAxis, alongThatAxis);
    }

    /* =====================================================================
     *  由飞船层写入的运动参数
     * ===================================================================== */

    public double getFuelConsumedPerTick() {
        return isDisabled() ? 0.0D : fuelConsumedPerTick;
    }

    /**
     * 设置本 tick 的燃料消耗。
     *
     * <p>同时按 {@code rotationalThruster.fuelConsumptionRate} 缩放，
     * 保证「角速度 × 飞船质量 / 燃料消耗 = 常数」这一条（文档 4.5）成立。</p>
     */
    public void setFuelConsumedPerTick(double fuelConsumedPerTick) {
        final double rate = Constants.rotationalFuelConsumptionRate;
        this.fuelConsumedPerTick = Math.max(0.0D, fuelConsumedPerTick) * (rate <= 0.0D ? 1.0D : rate);
    }

    public EnumFacing getControllerFacing() {
        return controllerFacing;
    }

    public EnumFacing getControllerAxis() {
        return controllerAxis;
    }

    /** 同步控制器朝向，用于判定逻辑 2.2 的「同轴 + 沿轴」判定。 */
    public void setControllerOrientation(EnumFacing controllerFacing, EnumFacing controllerAxis) {
        this.controllerFacing = controllerFacing;
        this.controllerAxis = controllerAxis;
    }

    /* =====================================================================
     *  NBT
     * ===================================================================== */

    @Override
    public NBTTagCompound writeToNBT(NBTTagCompound compound) {
        super.writeToNBT(compound);
        compound.setInteger("Facing", facing.getIndex());
        compound.setDouble("FuelPerTick", fuelConsumedPerTick);
        compound.setInteger("ControllerFacing",
                controllerFacing == null ? -1 : controllerFacing.getIndex());
        compound.setInteger("ControllerAxis", controllerAxis == null ? -1 : controllerAxis.getIndex());
        return compound;
    }

    @Override
    public void readFromNBT(NBTTagCompound compound) {
        super.readFromNBT(compound);
        facing = EnumFacing.byIndex(compound.getInteger("Facing") & 7);
        fuelConsumedPerTick = compound.getDouble("FuelPerTick");
        final int cf = compound.getInteger("ControllerFacing");
        controllerFacing = cf < 0 ? null : EnumFacing.byIndex(cf & 7);
        final int ca = compound.getInteger("ControllerAxis");
        controllerAxis = ca < 0 ? null : EnumFacing.byIndex(ca & 7);
    }
}
