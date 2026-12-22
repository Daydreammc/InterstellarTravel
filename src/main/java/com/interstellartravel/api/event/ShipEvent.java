package com.interstellartravel.api.event;

import com.interstellartravel.api.ship.IShip;

import net.minecraftforge.fml.common.eventhandler.Cancelable;
import net.minecraftforge.fml.common.eventhandler.Event;

/**
 * 飞船 / 空间站相关事件（设定文档 4.7 / 4.10 ~ 4.12 / 6.11 / 6.13）。
 */
public class ShipEvent extends Event {

    private final IShip ship;

    protected ShipEvent(IShip ship) {
        this.ship = ship;
    }

    public IShip getShip() {
        return ship;
    }

    /* ================================================================== */

    /** 计算飞船质量时触发（文档 4.7）。 */
    public static class Mass extends ShipEvent {

        private double blockMass;
        private double fuelMass;
        private double totalMass;

        public Mass(IShip ship, double blockMass, double fuelMass, double totalMass) {
            super(ship);
            this.blockMass = blockMass;
            this.fuelMass = fuelMass;
            this.totalMass = totalMass;
        }

        public double getBlockMass() {
            return blockMass;
        }

        public void setBlockMass(double blockMass) {
            this.blockMass = blockMass;
        }

        public double getFuelMass() {
            return fuelMass;
        }

        public void setFuelMass(double fuelMass) {
            this.fuelMass = fuelMass;
        }

        public double getTotalMass() {
            return totalMass;
        }

        public void setTotalMass(double totalMass) {
            this.totalMass = totalMass;
            if (totalMass != this.blockMass + this.fuelMass) {
                final double extra = totalMass - (this.blockMass + this.fuelMass);
                this.blockMass += extra;
            }
        }

        /** 整体乘以一个系数（例如「船上有额外配重」）。 */
        public void multiplyTotal(double factor) {
            setTotalMass(this.totalMass * factor);
        }
    }

    /* ================================================================== */

    /** 飞船注册到全局表时触发。 */
    public static class Register extends ShipEvent {
        public Register(IShip ship) {
            super(ship);
        }
    }

    /** 飞船被移除时触发。 */
    public static class Unregister extends ShipEvent {
        public Unregister(IShip ship) {
            super(ship);
        }
    }

    /* ================================================================== */

    /** 飞船成型（空间站核心 + 控制器气密检测通过，文档 1.2 / 6.13）。 */
    public static class Formed extends ShipEvent {
        public Formed(IShip ship) {
            super(ship);
        }
    }

    /** 飞船被破坏（气密空间无法形成，文档 1.3 / 4.10）。 */
    public static class Destroyed extends ShipEvent {
        public Destroyed(IShip ship) {
            super(ship);
        }
    }

    /* ================================================================== */

    /** 飞船开始星际航行。 */
    @Cancelable
    public static class TravelStart extends ShipEvent {

        private final String fromBodyId;
        private String targetBodyId;
        private double distance;

        public TravelStart(IShip ship, String fromBodyId, String targetBodyId, double distance) {
            super(ship);
            this.fromBodyId = fromBodyId;
            this.targetBodyId = targetBodyId;
            this.distance = distance;
        }

        public String getFromBodyId() {
            return fromBodyId;
        }

        public String getTargetBodyId() {
            return targetBodyId;
        }

        public void setTargetBodyId(String targetBodyId) {
            this.targetBodyId = targetBodyId;
        }

        public double getDistance() {
            return distance;
        }

        public void setDistance(double distance) {
            this.distance = distance;
        }
    }

    /** 飞船抵达目标。 */
    public static class TravelArrive extends ShipEvent {

        private final String targetBodyId;

        public TravelArrive(IShip ship, String targetBodyId) {
            super(ship);
            this.targetBodyId = targetBodyId;
        }

        public String getTargetBodyId() {
            return targetBodyId;
        }
    }

    /** 飞船自动停泊（文档 4.9 / 11.3）。 */
    public static class Docked extends ShipEvent {

        private final String bodyId;

        public Docked(IShip ship, String bodyId) {
            super(ship);
            this.bodyId = bodyId;
        }

        public String getBodyId() {
            return bodyId;
        }
    }
}
