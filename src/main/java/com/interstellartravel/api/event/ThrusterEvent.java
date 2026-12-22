package com.interstellartravel.api.event;

import com.interstellartravel.api.thruster.IThrusterTier;

import net.minecraftforge.fml.common.eventhandler.Cancelable;
import net.minecraftforge.fml.common.eventhandler.Event;

/**
 * 推进器相关事件（设定文档 4.2 ~ 4.5）。
 */
public class ThrusterEvent extends Event {

    private final IThrusterTier tier;

    protected ThrusterEvent(IThrusterTier tier) {
        this.tier = tier;
    }

    public IThrusterTier getTier() {
        return tier;
    }

    /* ================================================================== */

    /**
     * 计算某个等级的推进器数量上限时触发。
     * 默认上限为 {@code max(1, M / 1000000)}（文档 4.3）。
     */
    public static class CountLimit extends ThrusterEvent {

        private final double shipMass;
        private int limit;

        public CountLimit(IThrusterTier tier, double shipMass, int limit) {
            super(tier);
            this.shipMass = shipMass;
            this.limit = limit;
        }

        public double getShipMass() {
            return shipMass;
        }

        public int getLimit() {
            return limit;
        }

        public void setLimit(int limit) {
            this.limit = limit;
        }

        public void addLimit(int delta) {
            this.limit += delta;
        }
    }

    /* ================================================================== */

    /** 计算单个推进器推力时触发。 */
    public static class Thrust extends ThrusterEvent {

        private final double throttle;
        private double thrust;

        public Thrust(IThrusterTier tier, double throttle, double thrust) {
            super(tier);
            this.throttle = throttle;
            this.thrust = thrust;
        }

        public double getThrottle() {
            return throttle;
        }

        public double getThrust() {
            return thrust;
        }

        public void setThrust(double thrust) {
            this.thrust = thrust;
        }

        public void multiply(double factor) {
            this.thrust *= factor;
        }
    }

    /* ================================================================== */

    /** 计算速度上限时触发（文档 4.2，T5 可用配置解除限制）。 */
    public static class SpeedLimit extends ThrusterEvent {

        private double limit;

        public SpeedLimit(IThrusterTier tier, double limit) {
            super(tier);
            this.limit = limit;
        }

        /** 可能为 {@link Double#POSITIVE_INFINITY}。 */
        public double getLimit() {
            return limit;
        }

        public void setLimit(double limit) {
            this.limit = limit;
        }
    }

    /* ================================================================== */

    /** 旋转推进器是否被禁用（文档 2.2）。 */
    @Cancelable
    public static class RotationalDisabledCheck extends Event {

        private final boolean sameAxisAsController;
        private final boolean alongThatAxis;
        private boolean disabled;

        public RotationalDisabledCheck(boolean sameAxisAsController, boolean alongThatAxis,
                                       boolean disabled) {
            this.sameAxisAsController = sameAxisAsController;
            this.alongThatAxis = alongThatAxis;
            this.disabled = disabled;
        }

        public boolean isSameAxisAsController() {
            return sameAxisAsController;
        }

        public boolean isAlongThatAxis() {
            return alongThatAxis;
        }

        public boolean isDisabled() {
            return disabled;
        }

        public void setDisabled(boolean disabled) {
            this.disabled = disabled;
        }
    }
}
