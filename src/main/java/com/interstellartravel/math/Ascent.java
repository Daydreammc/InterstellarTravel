package com.interstellartravel.math;

/** Radial ascent in au. Fuel is measured in mB, heat in energy per mB. */
public final class Ascent {
    /** Speed is relative to the launch body in au/s. */
    public record Result(boolean arrived, double speed, double fuel, double seconds) {}

    public static Result simulate(double mass, double radius, double dry, double density,
                                  double fuel, double heat, double thrust, double costRate) {
        if (!(mass > 0 && radius > 0 && dry > 0 && density >= 0 && fuel >= 0
                && heat > 0 && thrust > 0 && costRate > 0)) {
            throw new IllegalArgumentException("Invalid ascent parameters");
        }
        final double target = OrbitMath.parkingOrbitRadiusForBody(radius);
        double r = radius, speed = 0, time = 0;
        for (int step = 0; step < 200000; step++) {
            boolean burning = fuel > 0;
            double dt = burning ? Math.min(0.05, fuel * heat / costRate) : 0.05;
            double acceleration = (burning ? thrust / (dry + density * fuel) : 0)
                    - mass / (r * r);
            if (speed <= 0 && acceleration <= 0) break;
            if (acceleration < 0) dt = Math.min(dt, -speed / acceleration);
            double next = r + speed * dt + acceleration * dt * dt / 2;
            boolean crossing = next >= target;
            if (crossing) {
                double end = Math.sqrt(Math.max(0, speed * speed + 2 * acceleration * (target - r)));
                dt = 2 * (target - r) / (speed + end);
            }
            speed += acceleration * dt;
            time += dt;
            fuel = Math.max(0, fuel - costRate * dt / heat);
            if (crossing) {
                return new Result(OrbitMath.reachedParkingOrbit(speed, mass, radius), speed, fuel, time);
            }
            if (speed <= 0) break;
            r = next;
        }
        return new Result(false, speed, fuel, time);
    }
}
