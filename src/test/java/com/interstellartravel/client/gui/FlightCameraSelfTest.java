package com.interstellartravel.client.gui;

import net.minecraft.util.math.Vec3d;

/** Projection checks without a running Minecraft client or an OpenGL context. */
public final class FlightCameraSelfTest {
    private static void near(double expected, double actual) {
        if (!(Math.abs(expected - actual) < 1e-10)) {
            throw new AssertionError("expected " + expected + ", got " + actual);
        }
    }

    public static void main(String[] args) {
        Vec3d ship = new Vec3d(22, -19, 57);
        Vec3d forward = new Vec3d(0, 0, 1);
        for (int i = 0; i < 6; i++) {
            near(i, GuiController.directionAt(i * 88 / 6, 202).ordinal());
            near(i, GuiController.directionAt((i + 1) * 88 / 6 - 1, 215).ordinal());
        }
        if (GuiController.directionAt(88, 202) != null || GuiController.directionAt(0, 216) != null)
            throw new AssertionError("direction selector hitbox");
        int views = 0;
        for (Vec3d heading : new Vec3d[]{forward, new Vec3d(1, 2, -3), new Vec3d(0, 1, 0),
                new Vec3d(0, -1, 0), Vec3d.ZERO}) {
            for (int yaw = -180; yaw <= 180; yaw += 30) {
                for (int pitch : new int[]{-119, -30, 0, 30, 59}) {
                    FlightCamera camera = FlightCamera.flight(ship, heading, true, yaw, pitch);
                    Vec3d ray = ship.subtract(camera.eye());
                    near(10.0 / 1024.0, Math.sqrt(ray.lengthSquared()));
                    near(10.0 / 1024.0, ray.dotProduct(camera.forward()));
                    near(0, ray.dotProduct(camera.right()));
                    near(0, ray.dotProduct(camera.up()));
                    near(1, camera.right().lengthSquared());
                    near(1, camera.up().lengthSquared());
                    near(1, camera.projectDirection(camera.right()).x);
                    near(-1, camera.projectDirection(camera.up()).y);
                    near(1, camera.projectDirection(camera.forward()).z);
                    near(-1, camera.projectDirection(camera.forward().scale(-1)).z);
                    near(0, camera.projectDirection(Vec3d.ZERO).lengthSquared());
                    views++;
                }
            }
        }
        FlightCamera first = FlightCamera.flight(ship, forward, false, 0, 0);
        near(0, first.eye().subtract(ship).lengthSquared());
        near(1, first.forward().dotProduct(forward));
        FlightCamera third = FlightCamera.flight(ship, forward, true, 0, 0);
        near(-0.5, third.projectDirection(forward).y);
        near(1, third.projectDirection(new Vec3d(-0.000001, 0, 0)).x);
        near(1, FlightCamera.flight(ship, forward, true, 90, -30).projectDirection(forward).x * -1);
        near(0, FlightCamera.flight(ship.add(forward), forward, true, 0, 0)
                .eye().subtract(third.eye()).subtract(forward).lengthSquared());
        Vec3d nose = third.projectDirection(forward);
        Vec3d reverse = third.projectDirection(forward.scale(-1));
        var red = SpaceViewport.indicator(nose, nose, 48, true);
        var green = SpaceViewport.indicator(nose, nose, 48, false);
        near(red.angle(), green.angle());
        near(10, green.length() - red.length());
        near(180, Math.abs(SpaceViewport.indicator(reverse, nose, 48, false).angle() - red.angle()));
        if (SpaceViewport.indicator(Vec3d.ZERO, nose, 48, false) != null
                || SpaceViewport.indicator(nose, Vec3d.ZERO, 48, true) == null)
            throw new AssertionError("only heading should remain when stopped");
        var away = SpaceViewport.indicator(forward, forward.scale(-1), 48, true);
        var toward = SpaceViewport.indicator(forward.scale(-1), forward, 48, false);
        near(45, away.angle() - toward.angle());
        if (!away.inward() || toward.inward() || away.spokes() != 4 || toward.spokes() != 4)
            throw new AssertionError("axial indicators");
        System.out.println("Flight camera: " + views + " chase views, first person, tracking and motion passed");
    }
}
