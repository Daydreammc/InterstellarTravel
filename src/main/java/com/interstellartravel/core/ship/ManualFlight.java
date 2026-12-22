package com.interstellartravel.core.ship;

import com.interstellartravel.math.Constants;
import com.interstellartravel.math.MassMath;
import com.interstellartravel.math.ThrusterMath;
import com.interstellartravel.tile.TileController;
import com.interstellartravel.tile.TileHallThruster;
import com.interstellartravel.tile.TileRotationalThruster;
import com.interstellartravel.tile.TileThruster;
import net.minecraft.util.EnumFacing;

/** Convert each installed motor's block-facing direction to the pilot's flight frame. */
final class ManualFlight {
    private ManualFlight() {}
    record Burn(Guidance.V force, double thrust, double fuelMb) {
        static final Burn NONE = new Burn(Guidance.V.ZERO,0,0);
    }

    static Guidance.V forward(ShipImpl ship) {
        return ship.headingReference();
    }

    static Burn compute(ShipImpl ship, TileController controller, double mass) {
        if (!ship.hasManualControl() || controller == null || !controller.isOperational()) return Burn.NONE;
        EnumFacing front = controller.getLastKnownFacing();
        if (!front.getAxis().isHorizontal()) return Burn.NONE;
        var chemical = Guidance.V.ZERO;
        var electric = Guidance.V.ZERO;
        double combustion = 0, powered = 0, fuelEquivalent = 0;
        int[] used = new int[ThrustDirection.GROUPS];
        int limit = ThrusterMath.thrusterCountLimit(mass);
        int normalRotors = 0, fastRotors = 0;
        for (var pos : controller.navigationMounts()) {
            var tile = controller.loadedMotor(pos);
            if (tile instanceof TileRotationalThruster rotor) {
                if (ship.getAngularVelocity()!=0 && rotor.getFacing().getAxis()!=front.getAxis()
                        && !rotor.isDisabled()) {
                    if (rotor.mode() == com.interstellartravel.math.ThrusterMode.NORMAL) normalRotors++;
                    else fastRotors++;
                }
                continue;
            }
            EnumFacing dir;
            int tier;
            if (tile instanceof TileThruster motor && !motor.isSuppressed()) {
                dir = motor.getThrustDirection();
                tier = motor.getTier();
            } else if (tile instanceof TileHallThruster hall) {
                dir = hall.getThrustDirection();
                tier = ThrustDirection.HALL;
            } else continue;
            var direction = ThrustDirection.relativeTo(front, dir);
            int group = direction.group(tier);
            if (used[group] >= limit) continue;
            Guidance.V axis = new Guidance.V(direction.forward, direction.vertical, direction.lateral);
            double request = axis.x()*ship.getThrottleForward()+axis.y()*ship.getThrottleVertical()
                    +axis.z()*ship.getStrafe();
            if (request <= 0) continue;
            double power = tile instanceof TileThruster motor ? motor.getThrustAt(request)
                    : ((TileHallThruster)tile).fire(request);
            if (!(power > 0)) continue;
            used[group]++;
            power *= ship.getRocketStats().thrustMultiplier();
            if (tier == ThrustDirection.HALL) {
                electric = electric.add(axis.mul(power));
                powered += power;
            } else {
                chemical = chemical.add(axis.mul(power));
                combustion += power;
                fuelEquivalent += ((TileThruster)tile).mode().fuelEquivalent(power);
            }
        }
        int rotors = normalRotors + fastRotors;
        if (rotors > 0 && ship.availableFuel() > 0) {
            // The steering input was a single ship-wide angular speed. Split it among active rotors.
            double share = ship.getAngularVelocity() / rotors;
            var normal = com.interstellartravel.math.ThrusterMode.NORMAL;
            var fast = com.interstellartravel.math.ThrusterMode.OVERCLOCK;
            double speed = share * (normalRotors * normal.output + fastRotors * fast.output);
            double billable = normalRotors * normal.demand(Math.abs(share)) + fastRotors * fast.demand(Math.abs(share));
            double cost = TileRotationalThruster.fuelForAngularSpeed(billable, mass) * Constants.rotationalFuelConsumptionRate;
            if (cost > 0) {
                double spent = Math.min(cost, ship.availableFuel());
                ship.consumeFuel(spent);
                ship.rotateManual(speed * spent / cost);
            }
        }
        double needed = MassMath.fuelConsumptionPerTick(fuelEquivalent);
        double fraction = needed > 0 ? Math.min(1,ship.availableFuel()/needed) : 1;
        var local = chemical.mul(fraction).add(electric);
        return new Burn(worldForce(ship, local),combustion*fraction+powered,needed*fraction);
    }

    static Guidance.V worldForce(ShipImpl ship, Guidance.V local) {
        var forward = forward(ship);
        var right = forward.cross(new Guidance.V(0,1,0)).unit();
        if (right.len()==0) right = new Guidance.V(-1,0,0);
        var up = right.cross(forward).unit();
        return forward.mul(local.x()).add(up.mul(local.y())).add(right.mul(local.z()));
    }
}
