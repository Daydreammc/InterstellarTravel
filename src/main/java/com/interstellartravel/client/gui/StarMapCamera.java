package com.interstellartravel.client.gui;

import com.interstellartravel.math.UnitConverter;
import java.util.List;
import net.minecraft.util.math.Vec3d;

/** Star map axes: +X right, +Y up and +Z forward at zero rotation. Positions are in Au. */
final class StarMapCamera {
    Vec3d position = Vec3d.ZERO;
    double yaw, pitch, zoom = 1;

    void rotate(double dx, double dy) {
        yaw = Math.IEEEremainder(yaw - dx * .15, 360);
        pitch = Math.clamp(pitch + dy * .15, -89, 89);
    }

    FlightCamera view() {
        double a = Math.toRadians(yaw), b = Math.toRadians(pitch);
        Vec3d front = new Vec3d(-Math.sin(a)*Math.cos(b), -Math.sin(b), Math.cos(a)*Math.cos(b));
        Vec3d right = new Vec3d(Math.cos(a),0,Math.sin(a));
        return new FlightCamera(position, front, right, front.crossProduct(right));
    }

    void move(double seconds, boolean ctrl, int forward, int strafe, int vertical) {
        var axes = view();
        Vec3d delta = axes.forward().scale(forward).add(axes.right().scale(strafe)).add(0,vertical,0);
        position = position.add(delta.normalize().scale(seconds * (ctrl ? 1 : .5) / zoom));
    }

    void focus(SpaceViewport.Body body) {
        yaw = pitch = 0;
        position = point(body).add(0, 0, -Math.max(.00001, UnitConverter.subToAu(body.radius()) * 6));
    }

    static Vec3d point(SpaceViewport.Body body) {
        return new Vec3d(body.x(), body.y(), body.z());
    }

    void frame(List<SpaceViewport.Body> bodies, int width, int height, double fov) {
        if (bodies.isEmpty()) return;
        yaw = -18; pitch = 38; zoom = 1;
        double x0 = Double.MAX_VALUE, y0 = x0, z0 = x0;
        double x1 = -x0, y1 = -y0, z1 = -z0;
        for (var b : bodies) {
            x0 = Math.min(x0,b.x()); x1 = Math.max(x1,b.x());
            y0 = Math.min(y0,b.y()); y1 = Math.max(y1,b.y());
            z0 = Math.min(z0,b.z()); z1 = Math.max(z1,b.z());
        }
        Vec3d center = new Vec3d((x0+x1)/2,(y0+y1)/2,(z0+z1)/2);
        FlightCamera axes = view();
        double focal = height * .5 / Math.tan(Math.toRadians(fov * .5));
        double distance = 0.00001;
        for (var b : bodies) {
            Vec3d offset = point(b).subtract(center);
            double radius = UnitConverter.subToAu(b.radius());
            double dx = (Math.abs(offset.dotProduct(axes.right())) + radius) / (width * .40);
            double dy = (Math.abs(offset.dotProduct(axes.up())) + radius) / (height * .38);
            distance = Math.max(distance, focal * Math.max(dx,dy) + radius - offset.dotProduct(axes.forward()));
        }
        position = center.subtract(axes.forward().scale(distance));
    }
}
