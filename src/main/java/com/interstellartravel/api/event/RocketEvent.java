package com.interstellartravel.api.event;

import com.interstellartravel.api.rocket.RocketStats;

import net.minecraftforge.fml.common.eventhandler.Cancelable;
import net.minecraftforge.fml.common.eventhandler.Event;

/**
 * 火箭飞行相关事件（设定文档 6.4 ~ 6.11 与判定逻辑 4.x）。
 */
public class RocketEvent extends Event {

    /** 火箭对象（可能是原版实体 / 部件组 / 自定义实现），交由监听者自行判定。 */
    private final Object rocket;

    protected RocketEvent(Object rocket) {
        this.rocket = rocket;
    }

    public Object getRocket() {
        return rocket;
    }

    /* ================================================================== */

    /** 起飞前触发。取消即无法起飞。 */
    @Cancelable
    public static class Launch extends RocketEvent {

        private final RocketStats stats;
        private final double mass;
        private final double gravity;
        private final double engineThrust;

        public Launch(Object rocket, RocketStats stats, double mass, double gravity,
                      double engineThrust) {
            super(rocket);
            this.stats = stats;
            this.mass = mass;
            this.gravity = gravity;
            this.engineThrust = engineThrust;
        }

        public RocketStats getStats() {
            return stats;
        }

        public double getMass() {
            return mass;
        }

        public double getGravity() {
            return gravity;
        }

        public double getEngineThrust() {
            return engineThrust;
        }

        /** 文档 6.4：{@code M × g < 发动机推力} 才能起飞。 */
        public boolean satisfiesThrustCondition() {
            return mass * gravity < engineThrust;
        }
    }

    /* ================================================================== */

    /** 火箭损坏判定（文档 4.5）。取消事件即视为「不损坏」。 */
    @Cancelable
    public static class DamageCheck extends RocketEvent {

        private final double shellStrength;
        private final double mass;
        private final double gravity;
        private final double pressure;
        private boolean damaged;

        public DamageCheck(Object rocket, double shellStrength, double mass, double gravity,
                           double pressure, boolean damaged) {
            super(rocket);
            this.shellStrength = shellStrength;
            this.mass = mass;
            this.gravity = gravity;
            this.pressure = pressure;
            this.damaged = damaged;
        }

        public double getShellStrength() {
            return shellStrength;
        }

        public double getMass() {
            return mass;
        }

        public double getGravity() {
            return gravity;
        }

        public double getPressure() {
            return pressure;
        }

        public boolean isDamaged() {
            return damaged;
        }

        public void setDamaged(boolean damaged) {
            this.damaged = damaged;
        }
    }

    /* ================================================================== */

    /** 到达停泊轨道判定（文档 6.6）。取消事件即阻止「传送至太空维度」。 */
    @Cancelable
    public static class OrbitArrival extends RocketEvent {

        private final double finalSpeed;
        private final double planetMass;
        private final double planetRadius;
        private boolean success;

        public OrbitArrival(Object rocket, double finalSpeed, double planetMass,
                            double planetRadius, boolean success) {
            super(rocket);
            this.finalSpeed = finalSpeed;
            this.planetMass = planetMass;
            this.planetRadius = planetRadius;
            this.success = success;
        }

        /** 相对起飞星球的入轨速度，单位 au/s。 */
        public double getFinalSpeed() {
            return finalSpeed;
        }

        public double getPlanetMass() {
            return planetMass;
        }

        public double getPlanetRadius() {
            return planetRadius;
        }

        public boolean isSuccess() {
            return success;
        }

        public void setSuccess(boolean success) {
            this.success = success;
        }
    }

    /* ================================================================== */

    /** 逐级分离（文档 6.10）。 */
    public static class StageSeparate extends RocketEvent {

        private final int remainingStages;

        public StageSeparate(Object rocket, int remainingStages) {
            super(rocket);
            this.remainingStages = remainingStages;
        }

        public int getRemainingStages() {
            return remainingStages;
        }
    }

    /* ================================================================== */

    /** 着陆时触发，可以改写着陆点（文档 6.9 / 6.11）。 */
    public static class Landing extends RocketEvent {

        private int x;
        private int y;
        private int z;

        public Landing(Object rocket, int x, int y, int z) {
            super(rocket);
            this.x = x;
            this.y = y;
            this.z = z;
        }

        public int getX() {
            return x;
        }

        public int getY() {
            return y;
        }

        public int getZ() {
            return z;
        }

        public void setPosition(int x, int y, int z) {
            this.x = x;
            this.y = y;
            this.z = z;
        }
    }
}
