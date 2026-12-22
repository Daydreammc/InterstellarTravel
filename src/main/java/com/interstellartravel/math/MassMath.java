package com.interstellartravel.math;

/**
 * 质量与燃料计算（设定文档 4.6 / 4.7 / 3.1 / 3.2 / 12.3）。
 */
public final class MassMath {

    private MassMath() {}

    /* ------------------------------------------------------------------
     *  4.7 / 3.2 质量
     * ------------------------------------------------------------------ */

    /** 燃料质量 = 燃料数量(mB) × 燃料密度(t/mB)。 */
    public static double fuelMass(long fuelMb, double density) {
        return fuelMb * density;
    }

    /** 飞船 / 火箭总质量 = Σ(方块质量) + 燃料质量。 */
    public static double totalMass(double sumBlockMass, long fuelMb, double density) {
        return sumBlockMass + fuelMass(fuelMb, density);
    }

    /**
     * 文档 11.1 第 7 步：增量更新质量。
     * 只在已有质量上加减「变化的方块质量 + 变化的燃料质量」。
     */
    public static double applyMassDelta(double currentMass, double blockMassDelta,
                                        long fuelMbDelta, double density) {
        return currentMass + blockMassDelta + fuelMass(fuelMbDelta, density);
    }

    /* ------------------------------------------------------------------
     *  4.6 燃料箱
     * ------------------------------------------------------------------ */

    /** 燃料箱总容量 = 数量 × 单箱容量（mB）。 */
    public static long tankCapacity(int length) {
        return Math.max(0L, (long)length * Constants.fuelTankCapacityMb);
    }

    /* ------------------------------------------------------------------
     *  12.3 燃料消耗：燃料消耗 = 推力 × 时间 × 0.01
     * ------------------------------------------------------------------ */

    /** 燃料消耗量（mB）。 */
    public static double fuelConsumption(double thrust, double seconds) {
        return thrust * seconds * Constants.fuelBurnRate;
    }

    /** 以 tick 为单位：1 tick = 1/20 秒。 */
    public static double fuelConsumptionPerTick(double thrust) {
        return fuelConsumption(thrust, 1.0D / 20.0D);
    }

    /** 由燃料消耗反推可运行时间（秒）。 */
    public static double burnTime(long fuelMb, double thrust) {
        final double perSecond = fuelConsumption(thrust, 1.0D);
        return perSecond <= 0.0D ? Double.POSITIVE_INFINITY : fuelMb / perSecond;
    }

    /** 燃料是否在白名单中（实际白名单由 api.fuel.FuelRegistry 提供）。 */
    public static boolean isFuelAllowed(boolean whitelisted) {
        return whitelisted;
    }

    /* ------------------------------------------------------------------
     *  12.3 加速度
     * ------------------------------------------------------------------ */

    /** a = F / m，带 physics.maxAcceleration 限幅。 */
    public static double acceleration(double force, double mass) {
        if (mass <= 0.0D) {
            return 0.0D;
        }
        final double a = force / mass;
        final double max = Constants.maxAcceleration;
        return Math.max(-max, Math.min(max, a));
    }

    /** 合加速度 a = (F - F_gravity) / m（文档 11.1 第 3 步）。 */
    public static double netAcceleration(double thrust, double gravityForce, double mass) {
        return acceleration(thrust - gravityForce, mass);
    }
}
