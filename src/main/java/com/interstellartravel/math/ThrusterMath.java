package com.interstellartravel.math;

/**
 * 推进器数值计算（设定文档 4.2 / 4.3 / 4.4 / 4.5 / 12.3 与判定逻辑 2.x）。
 */
public final class ThrusterMath {

    private ThrusterMath() {}

    private static volatile HallThrustFormula hallFormula = HallThrustFormula.DEFAULT;

    /** 关闭或解析失败时恢复默认平方根公式，防止沿用上一次配置。 */
    public static void configureHallFormula(boolean enabled, String expression) {
        hallFormula = HallThrustFormula.DEFAULT;
        if (enabled) hallFormula = HallThrustFormula.compile(expression);
    }

    public static HallThrustFormula hallFormula() {
        return hallFormula;
    }

    /* ------------------------------------------------------------------
     *  4.2 普通推进器等级
     *      速度上限 = thrusterBaseVelocity * 4^n，n = tierIndex；T5 解除限制
     * ------------------------------------------------------------------ */

    /** 等级对应的速度上限（Au/s）。index 从 0 起：T1=0, T5=4。 */
    public static double tierSpeedLimit(int tierIndex, boolean unlimited) {
        if (unlimited && Constants.thrusterT5Unlimited) {
            return Double.POSITIVE_INFINITY;
        }
        if (tierIndex >= 0 && tierIndex < Constants.tierSpeedLimits.length) {
            return Constants.tierSpeedLimits[tierIndex] * (Constants.thrusterBaseVelocity / 2.56D);
        }
        return Constants.thrusterBaseVelocity * Math.pow(4.0D, tierIndex);
    }

    /** 速度是否在等级允许范围内。 */
    public static boolean withinSpeedLimit(double speed, int tierIndex, boolean unlimited) {
        return speed <= tierSpeedLimit(tierIndex, unlimited);
    }

    /** 单个推进器的推力 = 默认最大推力 × 等级推力倍率 × 油门（0~1）。 */
    public static double thrusterThrust(double tierThrustMultiplier, double throttle) {
        return Constants.thrusterDefaultMaxThrust * tierThrustMultiplier * clamp01(throttle);
    }

    /** 整船平动推力 = Σ(各推进器推力)。传入已算好的单机推力数组。 */
    public static double totalThrust(double[] perThrusterThrust) {
        double sum = 0.0D;
        for (double t : perThrusterThrust) {
            sum += t;
        }
        return sum;
    }

    /* ------------------------------------------------------------------
     *  推进器数量限制，按推力方向和等级独立计算
     * ------------------------------------------------------------------ */

    /** 同一推力方向、同一等级的推进器数量上限。 */
    public static int thrusterCountLimit(double shipMass) {
        final double divisor = Constants.thrusterCountMassDivisor;
        if (divisor <= 0.0D) {
            return Integer.MAX_VALUE;
        }
        final double raw = Math.floor(shipMass / divisor);
        if (raw < 1.0D) {
            return 1;
        }
        if (raw > Integer.MAX_VALUE) {
            return Integer.MAX_VALUE;
        }
        return (int) raw;
    }

    /**
     * 按放置顺序排序后，第 {@code placementIndex} 个推进器是否工作。
     * 文档 4.3：超出上限的推进器不工作。
     */
    public static boolean isThrusterActive(int placementIndex, int countLimit) {
        return placementIndex < countLimit;
    }

    /** 统计「超出上限、因此不工作」的推进器数量。 */
    public static int inactiveThrusterCount(int placedCount, int countLimit) {
        return Math.max(0, placedCount - countLimit);
    }

    /** 油门是否在推进器等级允许的速度上限内（速度满了就不再加速）。 */
    public static double clampThrottleBySpeed(double throttle, double currentSpeed,
                                              int tierIndex, boolean unlimited) {
        final double limit = tierSpeedLimit(tierIndex, unlimited);
        if (Double.isInfinite(limit)) {
            return clamp01(throttle);
        }
        return currentSpeed >= limit ? 0.0D : clamp01(throttle);
    }

    /* ------------------------------------------------------------------
     *  4.4 霍尔推进器
     * ------------------------------------------------------------------ */

    /** 1 tick 实际消耗的 RF：{@code min(最大RF消耗, 当前RF)}。0/负数表示无上限。 */
    public static long hallRfConsumption(long maxRfPerTick, long storedRf) {
        if (maxRfPerTick <= 0L) {
            return Math.max(0L, storedRf);
        }
        return Math.min(maxRfPerTick, Math.max(0L, storedRf));
    }

    /** 输入为工作模式折算前的 RF 预算，输出为基准推力。 */
    public static double hallThrust(double coefficient, double rf) {
        return hallFormula.thrust(coefficient, rf);
    }

    public static double hallRfForThrust(double coefficient, double targetThrust) {
        return hallFormula.requiredRf(coefficient, targetThrust);
    }

    /* ------------------------------------------------------------------
     *  4.5 / 12.3 旋转推进器
     *      ω = E × 燃料消耗 / 飞船质量
     *      角速度 × 飞船质量 / 燃料消耗 = 常数
     * ------------------------------------------------------------------ */

    /** 由燃料消耗求角速度贡献。 */
    public static double rotationalAngularSpeed(double fuelConsumed, double shipMass) {
        if (shipMass <= 0.0D) {
            return 0.0D;
        }
        return Constants.rotationalAngularEfficiency * fuelConsumed / shipMass;
    }

    /** 由目标角速度反推所需燃料消耗。 */
    public static double rotationalFuelForAngularSpeed(double targetAngularSpeed, double shipMass) {
        if (Constants.rotationalAngularEfficiency <= 0.0D) {
            return 0.0D;
        }
        return targetAngularSpeed * shipMass / Constants.rotationalAngularEfficiency;
    }

    /** 角速度限幅（rotationalThruster.maxAngularSpeed）。 */
    public static double clampAngularSpeed(double angularSpeed) {
        final double max = Constants.rotationalMaxAngularSpeed;
        return Math.max(-max, Math.min(max, angularSpeed));
    }

    /**
     * 判定旋转推进器是否被禁用（文档 2.2）：
     * 与控制器同轴<b>且</b>方向沿该轴 -> 禁用。
     *
     * @param sameAxisAsController 是否与控制器同轴
     * @param alongThatAxis        推进器朝向是否沿该轴
     */
    public static boolean isRotationalThrusterDisabled(boolean sameAxisAsController,
                                                       boolean alongThatAxis) {
        return sameAxisAsController && alongThatAxis;
    }

    /** 多个推进器的角速度向量和（传入各分量之和）。 */
    public static double sumAngularVelocity(double[] components) {
        double sum = 0.0D;
        for (double c : components) {
            sum += c;
        }
        return clampAngularSpeed(sum);
    }

    /* ------------------------------------------------------------------
     *  工具
     * ------------------------------------------------------------------ */

    public static double clamp01(double v) {
        return v < 0.0D ? 0.0D : (v > 1.0D ? 1.0D : v);
    }

    public static double clamp(double v, double min, double max) {
        return v < min ? min : (v > max ? max : v);
    }
}
