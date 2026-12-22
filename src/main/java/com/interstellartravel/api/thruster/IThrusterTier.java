package com.interstellartravel.api.thruster;

import com.interstellartravel.math.Constants;

/**
 * 一个普通推进器等级（设定文档 4.2）。
 *
 * <p>内置 T1~T5；其它模组可以用
 * {@link ThrusterTierRegistry#register(IThrusterTier)} 追加 T6、T7……
 * 或者用 {@link ThrusterTierRegistry#registerOrReplace(IThrusterTier)}
 * 覆写内置等级的数值。</p>
 */
public interface IThrusterTier {

    /** 唯一 id，建议形如 {@code T1}。 */
    String getId();

    /** 序号，T1 为 0。速度上限由此推导：{@code 0.001 × 4^index}。 */
    int getIndex();

    /** 推力倍率。 */
    double getThrustMultiplier();

    /** 效率倍率。 */
    double getEfficiencyMultiplier();

    /** 文档 4.2 表中给出的速度上限（Au/s）。{@link #isUnlimitedSpeed()} 为 true 时忽略。 */
    double getSpeedLimit();

    /** 是否解除速度限制（T5）。 */
    boolean isUnlimitedSpeed();

    /** 语言文件 key。 */
    String getTranslationKey();

    /* ------------------------------------------------------------------ */

    /** 实际生效的速度上限，考虑配置里「关闭 T5 无限制」的开关。 */
    default double effectiveSpeedLimit() {
        if (isUnlimitedSpeed() && Constants.thrusterT5Unlimited) {
            return Double.POSITIVE_INFINITY;
        }
        return getSpeedLimit();
    }

    /** 单个推进器在给定油门下的推力（未计入火箭强化属性）。 */
    default double thrustAt(double throttle) {
        final double t = throttle < 0.0D ? 0.0D : (throttle > 1.0D ? 1.0D : throttle);
        return Constants.thrusterDefaultMaxThrust * getThrustMultiplier() * t;
    }

    /** 燃料效率（越大越省油）。 */
    default double fuelEfficiency() {
        return Constants.thrusterFuelEfficiency * getEfficiencyMultiplier();
    }

    /** 速度是否已达到该等级上限。 */
    default boolean isSpeedCapped(double currentSpeed) {
        final double limit = effectiveSpeedLimit();
        return !Double.isInfinite(limit) && currentSpeed >= limit;
    }
}
