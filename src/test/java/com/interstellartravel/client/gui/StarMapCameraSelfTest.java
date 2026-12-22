package com.interstellartravel.client.gui;

import java.util.List;
import net.minecraft.util.math.Vec3d;

public final class StarMapCameraSelfTest {
    private static void check(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
    }

    public static void main(String[] args) {
        var camera = new StarMapCamera();
        var original = camera.view();
        camera.rotate(40,0);
        check(camera.yaw < 0 && camera.view().forward().dotProduct(original.right()) > 0,"right turn");
        camera.rotate(-80,0);
        check(camera.view().forward().dotProduct(original.right()) < 0,"left turn");
        camera.rotate(40,0);
        camera.move(1,false,0,1,0);
        check(camera.position.x==.5,"normal speed");
        camera.move(1,true,0,1,0);
        check(camera.position.x==1.5,"Ctrl speed");
        camera.zoom = 2;
        camera.move(1,false,1,0,0);
        check(camera.position.z==.25,"wheel speed");
        var bodies = List.of(new SpaceViewport.Body(0,0,0,109,null),new SpaceViewport.Body(22,0,0,1,null),
                new SpaceViewport.Body(669,0,0,4,null),new SpaceViewport.Body(-100,-120,800,5,null));
        for (int fov : new int[]{30,70,110}) {
            camera.frame(bodies,304,144,fov);
            var axes = camera.view();
            for (var b : bodies) {
                var relative = StarMapCamera.point(b).subtract(camera.position);
                double depth = relative.dotProduct(axes.forward());
                double scale = 72 / Math.tan(Math.toRadians(fov/2.0)) / depth;
                check(depth > 0 && Math.abs(relative.dotProduct(axes.right())*scale)<152
                        && Math.abs(relative.dotProduct(axes.up())*scale)<72,"body outside map");
            }
        }
        camera.focus(bodies.get(1));
        Vec3d ray = StarMapCamera.point(bodies.get(1)).subtract(camera.position);
        check(ray.dotProduct(camera.view().forward()) == 6.0/1024,"focus");
        System.out.println("Star map: horizontal input, Ctrl, movement, framing and focus passed");
    }
}
