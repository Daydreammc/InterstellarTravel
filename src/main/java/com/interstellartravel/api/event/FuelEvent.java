package com.interstellartravel.api.event;

import net.minecraftforge.fml.common.eventhandler.Event;

/**
 * 燃料相关事件（设定文档 3.1 / 3.2 / 15.3）。
 */
public class FuelEvent extends Event {

    private final String fluidName;

    protected FuelEvent(String fluidName) {
        this.fluidName = fluidName;
    }

    public String getFluidName() {
        return fluidName;
    }

    /* ================================================================== */

    /** 白名单判定：可以把结果改成 true 放行其它流体。 */
    public static class WhitelistCheck extends FuelEvent {

        private boolean allowed;

        public WhitelistCheck(String fluidName, boolean allowed) {
            super(fluidName);
            this.allowed = allowed;
        }

        public boolean isAllowed() {
            return allowed;
        }

        public void setAllowed(boolean allowed) {
            this.allowed = allowed;
        }
    }

    /* ================================================================== */

    /** 密度查询：可以改写某种燃料的密度（t/mB）。 */
    public static class DensityQuery extends FuelEvent {

        private double density;

        public DensityQuery(String fluidName, double density) {
            super(fluidName);
            this.density = density;
        }

        public double getDensity() {
            return density;
        }

        public void setDensity(double density) {
            this.density = density;
        }
    }

    /* ================================================================== */

    /** 燃料箱容量计算（数量 × 单箱容量）。 */
    public static class TankCapacity extends Event {

        private final int tankLength;
        private long capacity;

        public TankCapacity(int tankLength, long capacity) {
            this.tankLength = tankLength;
            this.capacity = capacity;
        }

        public int getTankLength() {
            return tankLength;
        }

        public long getCapacity() {
            return capacity;
        }

        public void setCapacity(long capacity) {
            this.capacity = capacity;
        }
    }
}
