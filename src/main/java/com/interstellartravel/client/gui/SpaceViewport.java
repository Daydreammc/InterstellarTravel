package com.interstellartravel.client.gui;

import com.interstellartravel.core.celestial.CelestialRegistry;
import com.interstellartravel.math.UnitConverter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Random;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.Vec3d;
import org.lwjgl.opengl.GL11;

final class SpaceViewport {
    private SpaceViewport() {}
    record Body(double x,double y,double z,double radius,String texture,String id,String name,String type) {
        Body(double x,double y,double z,double radius,String texture) {
            this(x,y,z,radius,texture,"","","");
        }
        boolean target() { return "PLANET".equals(type) || "SATELLITE".equals(type); }
    }
    record Disc(Body body, double distance, int x, int y, int radius) {}

    static void draw(Minecraft mc,int x,int y,int width,int height,Vec3d origin,Vec3d heading,boolean showBodies) {
        draw(mc,x,y,width,height,origin,heading,showBodies ? bodies() : java.util.List.of());
    }

    static java.util.List<Body> bodies() {
        var cache = com.interstellartravel.network.PacketCelestialSync.ClientCelestialCache.INSTANCE;
        var mc = Minecraft.getMinecraft();
        var frame = cache.stationFrame(mc.world);
        var remote = frame != null ? frame.bodies().values()
                : mc.world != null && !mc.isSingleplayer() ? cache.getAll()
                : java.util.List.<com.interstellartravel.network.PacketCelestialSync.Entry>of();
        if(!remote.isEmpty()) return remote.stream().filter(body -> body.unlocked)
                .map(body -> new Body(body.x,body.y,body.z,body.radius,body.texture,body.id,body.displayName,body.type)).toList();
        return CelestialRegistry.INSTANCE.getAll().stream()
                .map(body -> new Body(body.getX(),body.getY(),body.getZ(),body.getRadius(),body.getTexture(),body.getId(),body.getDisplayName(),body.getType().name())).toList();
    }

    static void drawFlight(Minecraft mc, int w, int h, float partial, Vec3d position, Vec3d heading,
                           Vec3d velocity, float yaw, float pitch, java.util.UUID shipId, boolean thirdPerson) {
        var cache = com.interstellartravel.network.PacketCelestialSync.ClientCelestialCache.INSTANCE;
        var now = cache.stationFrame(mc.world);
        var old = cache.previousStationFrame();
        var visible = bodies();
        if (now != null) {
            double t = cache.stationProgress(mc.world, partial);
            // The controller supplies the precise eye for its own ship. Only interpolate
            // a matching station view, never another vessel in the same dimension.
            boolean sameShip = java.util.Objects.equals(shipId, now.shipId());
            if (sameShip) position = now.observer();
            if (old != null) {
                if (sameShip) position = old.observer().add(position.subtract(old.observer()).scale(t));
                visible = visible.stream().map(body -> {
                    var a = old.bodies().get(body.id);
                    if (a == null) return body;
                    return new Body(a.x+(body.x-a.x)*t, a.y+(body.y-a.y)*t, a.z+(body.z-a.z)*t,
                            body.radius,body.texture,body.id,body.name,body.type);
                }).toList();
            }
        }
        boolean chase = thirdPerson && shipId != null;
        FlightCamera camera = FlightCamera.flight(position, heading, chase, yaw, pitch);
        draw(mc, 0, 0, w, h, camera, visible);
        if (chase) drawShip(w, h, camera.projectDirection(velocity), camera.projectDirection(heading));
    }

    static java.util.List<Disc> draw(Minecraft mc,int x,int y,int width,int height,Vec3d origin,Vec3d heading,java.util.List<Body> bodies) {
        return draw(mc, x, y, width, height, FlightCamera.looking(origin, heading), bodies);
    }

    static java.util.List<Disc> draw(Minecraft mc, int x, int y, int width, int height,
                                             FlightCamera camera, java.util.List<Body> bodies) {
        Gui.drawRect(x,y,x+width,y+height,0xff060911);
        Vec3d origin = camera.eye(), front = camera.forward(), side = camera.right(), up = camera.up();
        double focal=height*.5/Math.tan(Math.toRadians(mc.gameSettings.fovSetting*.5));
        Random stars=new Random(41085);
        for(int i=0;i<1000;i++) {
            Vec3d ray=new Vec3d(stars.nextDouble()*2-1,stars.nextDouble()*2-1,stars.nextDouble()*2-1).normalize();
            double depth=ray.dotProduct(front);
            if(depth<=0) continue;
            int sx=(int)(x+width*.5+focal*ray.dotProduct(side)/depth);
            int sy=(int)(y+height*.5-focal*ray.dotProduct(up)/depth);
            if(sx>=x && sx<x+width && sy>=y && sy<y+height) Gui.drawRect(sx,sy,sx+1,sy+1,0xff91a5bd);
        }
        var discs=new ArrayList<Disc>();
        for(var body:bodies) {
            Vec3d relative=new Vec3d(body.x,body.y,body.z).subtract(origin);
            double depth=relative.dotProduct(front);
            if(depth<=1e-10) continue;
            int radius=(int)Math.max(2,Math.min(width,focal*UnitConverter.subToAu(body.radius)/depth));
            double sx=x+width*.5+focal*relative.dotProduct(side)/depth;
            double sy=y+height*.5-focal*relative.dotProduct(up)/depth;
            if(sx+radius>=x && sx-radius<x+width && sy+radius>=y && sy-radius<y+height)
                discs.add(new Disc(body,relative.lengthSquared(),(int)sx,(int)sy,radius));
        }
        discs.sort(Comparator.comparingDouble(Disc::distance).reversed());
        int scale=new ScaledResolution(mc).getScaleFactor();
        GL11.glEnable(GL11.GL_SCISSOR_TEST);
        GL11.glScissor(x*scale,mc.displayHeight-(y+height)*scale,width*scale,height*scale);
        try {
            for(Disc disc:discs) {
                String path=disc.body.texture;
                if(path!=null && !path.isEmpty()) {
                    ResourceLocation texture=path.contains(":") ? new ResourceLocation(path) : new ResourceLocation(com.interstellartravel.Tags.MODID,path);
                    if(available(mc,texture)) {
                        mc.getTextureManager().bindTexture(texture);
                        GlStateManager.enableBlend();
                        GlStateManager.color(1,1,1,1);
                        Gui.drawModalRectWithCustomSizedTexture(disc.x-disc.radius,disc.y-disc.radius,0,0,
                                disc.radius*2,disc.radius*2,disc.radius*2,disc.radius*2);
                        GlStateManager.disableBlend();
                        continue;
                    }
                }
                for(int dy=-disc.radius;dy<=disc.radius;dy++) {
                    int dx=(int)Math.sqrt(disc.radius*disc.radius-dy*dy);
                    Gui.drawRect(disc.x-dx,disc.y+dy,disc.x+dx+1,disc.y+dy+1,0xffaabddb);
                }
            }
        } finally { GL11.glDisable(GL11.GL_SCISSOR_TEST); }
        return discs;
    }
    private static final int INK = 0xff001712, MINT = 0xff60ffc0, RED = 0xffff4848;
    private static final double AXIAL = 0.025;

    record Arrow(float angle, int length, int spokes, boolean inward) {}

    // Both vectors are in camera coordinates. Leave a visible green tip beyond
    // the red one when their screen projections coincide, even at different depths.
    static Arrow indicator(Vec3d direction, Vec3d other, int room, boolean bow) {
        if (room < 14) return null;
        double projection = Math.hypot(direction.x, direction.y);
        double adjacent = Math.hypot(other.x, other.y);
        if (projection <= AXIAL) {
            if (Math.abs(direction.z) < 0.99) return null;
            // Place the four depth cues between the other direction's spokes.
            float angle = adjacent > AXIAL ? angleOf(other) + 45 : bow ? 45 : 0;
            return new Arrow(angle, Math.min(19, room - 6), 4, direction.z > 0);
        }
        int length = Math.min(room, (int) Math.round(21 + 24 * projection));
        if (bow && adjacent > AXIAL
                && direction.x * other.x + direction.y * other.y > .9 * projection * adjacent) {
            int greenLength = Math.min(room, (int) Math.round(21 + 24 * adjacent));
            length = Math.min(length, Math.max(10, greenLength - 10));
        }
        return new Arrow(angleOf(direction), length, 1, false);
    }

    private static float angleOf(Vec3d direction) {
        return (float) Math.toDegrees(Math.atan2(direction.x, -direction.y));
    }

    private static void drawIndicator(int cx, int cy, Arrow cue, int color) {
        if (cue == null) return;
        for (int i = 0; i < cue.spokes(); i++) {
            GlStateManager.pushMatrix();
            try {
                GlStateManager.translate(cx + 0.5, cy + 0.5, 0);
                GlStateManager.rotate(cue.angle() + 90 * i, 0, 0, 1);
                if (cue.inward()) {
                    GlStateManager.translate(0, -cue.length() - 7, 0);
                    GlStateManager.rotate(180, 0, 0, 1);
                }
                GlStateManager.translate(-0.5, -0.5, 0);
                arrow(cue.length(), 1, INK);
                arrow(cue.length(), 0, color);
            } finally {
                GlStateManager.popMatrix();
            }
        }
    }

    private static void drawShip(int width, int height, Vec3d motion, Vec3d heading) {
        int cx = width / 2, cy = height / 2;
        int room = Math.min(cx - 112, cy - 58);
        drawIndicator(cx, cy, indicator(motion, heading, room, false), MINT);
        drawIndicator(cx, cy, indicator(heading, motion, room, true), RED);
        // A high-contrast point stays visible against both black sky and bright planets.
        Gui.drawRect(cx-4, cy-3, cx+5, cy+4, INK);
        Gui.drawRect(cx-3, cy-4, cx+4, cy+5, INK);
        Gui.drawRect(cx-3, cy-2, cx+4, cy+3, MINT);
        Gui.drawRect(cx-2, cy-3, cx+3, cy+4, MINT);
        Gui.drawRect(cx-1, cy-1, cx+2, cy+2, 0xffffffff);
    }

    private static void arrow(int length, int border, int color) {
        Gui.drawRect(-border, -length+2, 1+border, -5, color);
        for (int i = 0; i < 4; i++) {
            int y = -length + i;
            Gui.drawRect(-i-border, y-border, i+1+border, y+1+border, color);
        }
    }

    private static final java.util.Map<ResourceLocation,Boolean> textureExists=new java.util.HashMap<>();
    private static boolean available(Minecraft mc, ResourceLocation texture) {
        return textureExists.computeIfAbsent(texture,location -> {
            try (var resource=mc.getResourceManager().getResource(location)) {
                return resource!=null;
            } catch(java.io.IOException missing) { return false; }
        });
    }
}
