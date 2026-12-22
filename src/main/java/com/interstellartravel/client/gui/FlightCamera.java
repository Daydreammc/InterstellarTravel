package com.interstellartravel.client.gui;

import com.interstellartravel.math.UnitConverter;
import net.minecraft.util.math.Vec3d;

/** A camera in celestial coordinates (Au). Screen right and up are shared by bodies and motion cues. */
record FlightCamera(Vec3d eye, Vec3d forward, Vec3d right, Vec3d up) {
    static final double DISTANCE_AU = UnitConverter.subToAu(10.0);
    private static final float CHASE_PITCH = 30.0f;

    static float clampPitch(boolean thirdPerson, float offset) {
        float initial = thirdPerson ? CHASE_PITCH : 0;
        return Math.clamp(offset, -89f - initial, 89f - initial);
    }

    static FlightCamera looking(Vec3d position, Vec3d heading) {
        Vec3d front = unit(heading, new Vec3d(0, 0, 1));
        Vec3d right = unit(new Vec3d(-front.z, 0, front.x), new Vec3d(-1, 0, 0));
        return new FlightCamera(position, front, right, right.crossProduct(front));
    }

    private static Vec3d unit(Vec3d v, Vec3d fallback) {
        double n = Math.sqrt(v.lengthSquared());
        return n > 1e-12 && Double.isFinite(n) ? v.scale(1.0 / n) : fallback;
    }

    static FlightCamera flight(Vec3d ship, Vec3d heading, boolean thirdPerson, double yaw, double pitch) {
        FlightCamera base = looking(ship, heading);
        double az = Math.toRadians(yaw);
        // Tilt in the ship's local frame so vertical flight still has a usable chase view.
        double el = Math.toRadians(Math.clamp((thirdPerson ? CHASE_PITCH : 0) + pitch, -89.0, 89.0));
        Vec3d level = base.forward.scale(Math.cos(az)).add(base.right.scale(Math.sin(az)));
        Vec3d side = base.right.scale(Math.cos(az)).subtract(base.forward.scale(Math.sin(az)));
        Vec3d front = level.scale(Math.cos(el)).subtract(base.up.scale(Math.sin(el)));
        Vec3d eye = thirdPerson ? ship.subtract(front.scale(DISTANCE_AU)) : ship;
        return new FlightCamera(eye, front, side, side.crossProduct(front));
    }

    // x/y point along the screen axes (down is positive), z points away from the camera.
    Vec3d projectDirection(Vec3d vector) {
        Vec3d direction = unit(vector, Vec3d.ZERO);
        return new Vec3d(direction.dotProduct(right), -direction.dotProduct(up), direction.dotProduct(forward));
    }
}
