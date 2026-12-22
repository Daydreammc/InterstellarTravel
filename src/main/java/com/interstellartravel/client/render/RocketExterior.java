package com.interstellartravel.client.render;

import com.interstellartravel.math.RocketGeometry;
import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;

/** Bind interstellar_travel:textures/entity/rocket.png before drawing. Origin at nozzle. */
public final class RocketExterior {
    private static void face(BufferBuilder b, double[][] points, int[] order,
                             double u, double v, double w, double h, int rgb) {
        for (int i=0;i<4;i++) {
            double[] p=points[order[i]];
            b.pos(p[0]/16,p[1]/16,p[2]/16)
             .tex((u+(i==1||i==2?w:0))/256,(v+(i<2?h:0))/128).color(rgb>>16,(rgb>>8)&255,rgb&255,255).endVertex();
        }
    }
    private static void box(BufferBuilder b,double x,double y,double z,double X,double Y,double Z,double u,double v,int paint) {
        int rgb=(u==0 && v==0)?paint:0xffffff;
        double[][] p={{x,y,z},{X,y,z},{X,Y,z},{x,Y,z},{x,y,Z},{X,y,Z},{X,Y,Z},{x,Y,Z}};
        face(b,p,new int[]{4,5,6,7},u,v,X-x,Y-y,rgb);
        face(b,p,new int[]{1,0,3,2},u,v,X-x,Y-y,rgb);
        face(b,p,new int[]{5,1,2,6},u,v,Z-z,Y-y,rgb);
        face(b,p,new int[]{0,4,7,3},u,v,Z-z,Y-y,rgb);
        face(b,p,new int[]{7,6,2,3},u,v,X-x,Z-z,rgb);
        face(b,p,new int[]{0,1,5,4},u,v,X-x,Z-z,rgb);
    }
    public static void draw(int sections,int boosters,int basePaint,java.util.function.IntUnaryOperator segmentColor) {
        Tessellator tess=Tessellator.getInstance();
        BufferBuilder buffer=tess.getBuffer();
        buffer.begin(7,DefaultVertexFormats.POSITION_TEX_COLOR);
        int paint = basePaint;
        // Engine
        box(buffer, -14.0, 0, -9.0, 14.0, 3, 9.0, 128, 0,paint);
        box(buffer, -9.0, 0, -14.0, 9.0, 3, -9.0, 128, 0,paint);
        box(buffer, -11.5, 0, -11.5, -9.0, 3, -9.0, 128, 0,paint);
        box(buffer, 9.0, 0, -11.5, 11.5, 3, -9.0, 128, 0,paint);
        box(buffer, -9.0, 0, 9.0, 9.0, 3, 14.0, 128, 0,paint);
        box(buffer, -11.5, 0, 9.0, -9.0, 3, 11.5, 128, 0,paint);
        box(buffer, 9.0, 0, 9.0, 11.5, 3, 11.5, 128, 0,paint);
        box(buffer, -12.0, 3, -8.0, 12.0, 7, 8.0, 128, 64,paint);
        box(buffer, -8.0, 3, -12.0, 8.0, 7, -8.0, 128, 64,paint);
        box(buffer, -10.0, 3, -10.0, -8.0, 7, -8.0, 128, 64,paint);
        box(buffer, 8.0, 3, -10.0, 10.0, 7, -8.0, 128, 64,paint);
        box(buffer, -8.0, 3, 8.0, 8.0, 7, 12.0, 128, 64,paint);
        box(buffer, -10.0, 3, 8.0, -8.0, 7, 10.0, 128, 64,paint);
        box(buffer, 8.0, 3, 8.0, 10.0, 7, 10.0, 128, 64,paint);
        box(buffer, -10.0, 7, -6.0, 10.0, 11, 6.0, 128, 0,paint);
        box(buffer, -6.0, 7, -10.0, 6.0, 11, -6.0, 128, 0,paint);
        box(buffer, -8.0, 7, -8.0, -6.0, 11, -6.0, 128, 0,paint);
        box(buffer, 6.0, 7, -8.0, 8.0, 11, -6.0, 128, 0,paint);
        box(buffer, -6.0, 7, 6.0, 6.0, 11, 10.0, 128, 0,paint);
        box(buffer, -8.0, 7, 6.0, -6.0, 11, 8.0, 128, 0,paint);
        box(buffer, 6.0, 7, 6.0, 8.0, 11, 8.0, 128, 0,paint);
        box(buffer, -12.0, 11, -8.0, 12.0, 14, 8.0, 128, 64,paint);
        box(buffer, -8.0, 11, -12.0, 8.0, 14, -8.0, 128, 64,paint);
        box(buffer, -10.0, 11, -10.0, -8.0, 14, -8.0, 128, 64,paint);
        box(buffer, 8.0, 11, -10.0, 10.0, 14, -8.0, 128, 64,paint);
        box(buffer, -8.0, 11, 8.0, 8.0, 14, 12.0, 128, 64,paint);
        box(buffer, -10.0, 11, 8.0, -8.0, 14, 10.0, 128, 64,paint);
        box(buffer, 8.0, 11, 8.0, 10.0, 14, 10.0, 128, 64,paint);
        box(buffer, -18.0, 14, -11.0, 18.0, 16, 11.0, 128, 0,paint);
        box(buffer, -11.0, 14, -18.0, 11.0, 16, -11.0, 128, 0,paint);
        box(buffer, -14.5, 14, -14.5, -11.0, 16, -11.0, 128, 0,paint);
        box(buffer, 11.0, 14, -14.5, 14.5, 16, -11.0, 128, 0,paint);
        box(buffer, -11.0, 14, 11.0, 11.0, 16, 18.0, 128, 0,paint);
        box(buffer, -14.5, 14, 11.0, -11.0, 16, 14.5, 128, 0,paint);
        box(buffer, 11.0, 14, 11.0, 14.5, 16, 14.5, 128, 0,paint);
        for (int i = 0; i < sections; i++) {
            int y = RocketGeometry.bottom(i);
            paint = segmentColor.applyAsInt(i);
            box(buffer, -20.0, y, -12.0, 20.0, y + 1, 12.0, 128, 0,paint);
            box(buffer, -12.0, y, -20.0, 12.0, y + 1, -12.0, 128, 0,paint);
            box(buffer, -16.0, y, -16.0, -12.0, y + 1, -12.0, 128, 0,paint);
            box(buffer, 12.0, y, -16.0, 16.0, y + 1, -12.0, 128, 0,paint);
            box(buffer, -12.0, y, 12.0, 12.0, y + 1, 20.0, 128, 0,paint);
            box(buffer, -16.0, y, 12.0, -12.0, y + 1, 16.0, 128, 0,paint);
            box(buffer, 12.0, y, 12.0, 16.0, y + 1, 16.0, 128, 0,paint);
            box(buffer, -19.994, y + 1, -12.0, 19.994, y + 13, 12.0, 0, 0,paint);
            box(buffer, -12.0, y + 1, -19.994, 12.0, y + 13, -12.0, 0, 0,paint);
            box(buffer, -16.0, y + 1, -16.0, -12.0, y + 13, -12.0, 0, 0,paint);
            box(buffer, 12.0, y + 1, -16.0, 16.0, y + 13, -12.0, 0, 0,paint);
            box(buffer, -12.0, y + 1, 12.0, 12.0, y + 13, 19.994, 0, 0,paint);
            box(buffer, -16.0, y + 1, 12.0, -12.0, y + 13, 16.0, 0, 0,paint);
            box(buffer, 12.0, y + 1, 12.0, 16.0, y + 13, 16.0, 0, 0,paint);
            box(buffer, -20.0, y + 13, -12.0, 20.0, y + 15, 12.0, 192, 0,paint);
            box(buffer, -12.0, y + 13, -20.0, 12.0, y + 15, -12.0, 192, 0,paint);
            box(buffer, -16.0, y + 13, -16.0, -12.0, y + 15, -12.0, 192, 0,paint);
            box(buffer, 12.0, y + 13, -16.0, 16.0, y + 15, -12.0, 192, 0,paint);
            box(buffer, -12.0, y + 13, 12.0, 12.0, y + 15, 20.0, 192, 0,paint);
            box(buffer, -16.0, y + 13, 12.0, -12.0, y + 15, 16.0, 192, 0,paint);
            box(buffer, 12.0, y + 13, 12.0, 16.0, y + 15, 16.0, 192, 0,paint);
            box(buffer, -20.0, y + 15, -12.0, 20.0, y + 16, 12.0, 64, 0,paint);
            box(buffer, -12.0, y + 15, -20.0, 12.0, y + 16, -12.0, 64, 0,paint);
            box(buffer, -16.0, y + 15, -16.0, -12.0, y + 16, -12.0, 64, 0,paint);
            box(buffer, 12.0, y + 15, -16.0, 16.0, y + 16, -12.0, 64, 0,paint);
            box(buffer, -12.0, y + 15, 12.0, 12.0, y + 16, 20.0, 64, 0,paint);
            box(buffer, -16.0, y + 15, 12.0, -12.0, y + 16, 16.0, 64, 0,paint);
            box(buffer, 12.0, y + 15, 12.0, 16.0, y + 16, 16.0, 64, 0,paint);
            box(buffer, -10.0, y + 3, -20.0, -4.0, y + 4, -19.96, 128, 64,paint);
            box(buffer, -10.0, y + 5, -20.0, -4.0, y + 6, -19.96, 128, 64,paint);
            box(buffer, -10.0, y + 7, -20.0, -4.0, y + 8, -19.96, 128, 64,paint);
            box(buffer, -10.5, y + 11, -20.0, -9.5, y + 12, -19.96, 64, 0,paint);
            box(buffer, 9.5, y + 11, -20.0, 10.5, y + 12, -19.96, 64, 0,paint);
            box(buffer, 4.0, y + 3, 19.96, 10.0, y + 4, 20.0, 128, 64,paint);
            box(buffer, 4.0, y + 5, 19.96, 10.0, y + 6, 20.0, 128, 64,paint);
            box(buffer, 4.0, y + 7, 19.96, 10.0, y + 8, 20.0, 128, 64,paint);
            box(buffer, -10.5, y + 11, 19.96, -9.5, y + 12, 20.0, 64, 0,paint);
            box(buffer, 9.5, y + 11, 19.96, 10.5, y + 12, 20.0, 64, 0,paint);
        }
        paint = basePaint;
        int nose = RocketGeometry.bottom(sections);
        box(buffer, -22.0, nose, -14.0, 22.0, nose + 2, 14.0, 128, 0,paint);
        box(buffer, -14.0, nose, -22.0, 14.0, nose + 2, -14.0, 128, 0,paint);
        box(buffer, -18.0, nose, -18.0, -14.0, nose + 2, -14.0, 128, 0,paint);
        box(buffer, 14.0, nose, -18.0, 18.0, nose + 2, -14.0, 128, 0,paint);
        box(buffer, -14.0, nose, 14.0, 14.0, nose + 2, 22.0, 128, 0,paint);
        box(buffer, -18.0, nose, 14.0, -14.0, nose + 2, 18.0, 128, 0,paint);
        box(buffer, 14.0, nose, 14.0, 18.0, nose + 2, 18.0, 128, 0,paint);
        box(buffer, -24.0, nose + 2, -15.0, 24.0, nose + 11, 15.0, 0, 0,paint);
        box(buffer, -15.0, nose + 2, -24.0, 15.0, nose + 11, -15.0, 0, 0,paint);
        box(buffer, -19.5, nose + 2, -19.5, -15.0, nose + 11, -15.0, 0, 0,paint);
        box(buffer, 15.0, nose + 2, -19.5, 19.5, nose + 11, -15.0, 0, 0,paint);
        box(buffer, -15.0, nose + 2, 15.0, 15.0, nose + 11, 24.0, 0, 0,paint);
        box(buffer, -19.5, nose + 2, 15.0, -15.0, nose + 11, 19.5, 0, 0,paint);
        box(buffer, 15.0, nose + 2, 15.0, 19.5, nose + 11, 19.5, 0, 0,paint);
        box(buffer, -24.0, nose + 11, -15.0, 24.0, nose + 13, 15.0, 128, 0,paint);
        box(buffer, -15.0, nose + 11, -24.0, 15.0, nose + 13, -15.0, 128, 0,paint);
        box(buffer, -19.5, nose + 11, -19.5, -15.0, nose + 13, -15.0, 128, 0,paint);
        box(buffer, 15.0, nose + 11, -19.5, 19.5, nose + 13, -15.0, 128, 0,paint);
        box(buffer, -15.0, nose + 11, 15.0, 15.0, nose + 13, 24.0, 128, 0,paint);
        box(buffer, -19.5, nose + 11, 15.0, -15.0, nose + 13, 19.5, 128, 0,paint);
        box(buffer, 15.0, nose + 11, 15.0, 19.5, nose + 13, 19.5, 128, 0,paint);
        box(buffer, -23.992800000000003, nose + 13, -15.0, 23.992800000000003, nose + 23, 15.0, 0, 64,paint);
        box(buffer, -15.0, nose + 13, -23.992800000000003, 15.0, nose + 23, -15.0, 0, 64,paint);
        box(buffer, -19.5, nose + 13, -19.5, -15.0, nose + 23, -15.0, 0, 64,paint);
        box(buffer, 15.0, nose + 13, -19.5, 19.5, nose + 23, -15.0, 0, 64,paint);
        box(buffer, -15.0, nose + 13, 15.0, 15.0, nose + 23, 23.992800000000003, 0, 64,paint);
        box(buffer, -19.5, nose + 13, 15.0, -15.0, nose + 23, 19.5, 0, 64,paint);
        box(buffer, 15.0, nose + 13, 15.0, 19.5, nose + 23, 19.5, 0, 64,paint);
        box(buffer, -24.0, nose + 23, -15.0, 24.0, nose + 25, 15.0, 128, 0,paint);
        box(buffer, -15.0, nose + 23, -24.0, 15.0, nose + 25, -15.0, 128, 0,paint);
        box(buffer, -19.5, nose + 23, -19.5, -15.0, nose + 25, -15.0, 128, 0,paint);
        box(buffer, 15.0, nose + 23, -19.5, 19.5, nose + 25, -15.0, 128, 0,paint);
        box(buffer, -15.0, nose + 23, 15.0, 15.0, nose + 25, 24.0, 128, 0,paint);
        box(buffer, -19.5, nose + 23, 15.0, -15.0, nose + 25, 19.5, 128, 0,paint);
        box(buffer, 15.0, nose + 23, 15.0, 19.5, nose + 25, 19.5, 128, 0,paint);
        box(buffer, -24.0, nose + 25, -15.0, 24.0, nose + 30, 15.0, 0, 0,paint);
        box(buffer, -15.0, nose + 25, -24.0, 15.0, nose + 30, -15.0, 0, 0,paint);
        box(buffer, -19.5, nose + 25, -19.5, -15.0, nose + 30, -15.0, 0, 0,paint);
        box(buffer, 15.0, nose + 25, -19.5, 19.5, nose + 30, -15.0, 0, 0,paint);
        box(buffer, -15.0, nose + 25, 15.0, 15.0, nose + 30, 24.0, 0, 0,paint);
        box(buffer, -19.5, nose + 25, 15.0, -15.0, nose + 30, 19.5, 0, 0,paint);
        box(buffer, 15.0, nose + 25, 15.0, 19.5, nose + 30, 19.5, 0, 0,paint);
        box(buffer, -20.0, nose + 30, -12.0, 20.0, nose + 35, 12.0, 0, 0,paint);
        box(buffer, -12.0, nose + 30, -20.0, 12.0, nose + 35, -12.0, 0, 0,paint);
        box(buffer, -16.0, nose + 30, -16.0, -12.0, nose + 35, -12.0, 0, 0,paint);
        box(buffer, 12.0, nose + 30, -16.0, 16.0, nose + 35, -12.0, 0, 0,paint);
        box(buffer, -12.0, nose + 30, 12.0, 12.0, nose + 35, 20.0, 0, 0,paint);
        box(buffer, -16.0, nose + 30, 12.0, -12.0, nose + 35, 16.0, 0, 0,paint);
        box(buffer, 12.0, nose + 30, 12.0, 16.0, nose + 35, 16.0, 0, 0,paint);
        box(buffer, -16.0, nose + 35, -10.0, 16.0, nose + 40, 10.0, 0, 0,paint);
        box(buffer, -10.0, nose + 35, -16.0, 10.0, nose + 40, -10.0, 0, 0,paint);
        box(buffer, -13.0, nose + 35, -13.0, -10.0, nose + 40, -10.0, 0, 0,paint);
        box(buffer, 10.0, nose + 35, -13.0, 13.0, nose + 40, -10.0, 0, 0,paint);
        box(buffer, -10.0, nose + 35, 10.0, 10.0, nose + 40, 16.0, 0, 0,paint);
        box(buffer, -13.0, nose + 35, 10.0, -10.0, nose + 40, 13.0, 0, 0,paint);
        box(buffer, 10.0, nose + 35, 10.0, 13.0, nose + 40, 13.0, 0, 0,paint);
        box(buffer, -12.0, nose + 40, -8.0, 12.0, nose + 45, 8.0, 0, 0,paint);
        box(buffer, -8.0, nose + 40, -12.0, 8.0, nose + 45, -8.0, 0, 0,paint);
        box(buffer, -10.0, nose + 40, -10.0, -8.0, nose + 45, -8.0, 0, 0,paint);
        box(buffer, 8.0, nose + 40, -10.0, 10.0, nose + 45, -8.0, 0, 0,paint);
        box(buffer, -8.0, nose + 40, 8.0, 8.0, nose + 45, 12.0, 0, 0,paint);
        box(buffer, -10.0, nose + 40, 8.0, -8.0, nose + 45, 10.0, 0, 0,paint);
        box(buffer, 8.0, nose + 40, 8.0, 10.0, nose + 45, 10.0, 0, 0,paint);
        box(buffer, -8.0, nose + 45, -5.0, 8.0, nose + 50, 5.0, 0, 0,paint);
        box(buffer, -5.0, nose + 45, -8.0, 5.0, nose + 50, -5.0, 0, 0,paint);
        box(buffer, -6.5, nose + 45, -6.5, -5.0, nose + 50, -5.0, 0, 0,paint);
        box(buffer, 5.0, nose + 45, -6.5, 6.5, nose + 50, -5.0, 0, 0,paint);
        box(buffer, -5.0, nose + 45, 5.0, 5.0, nose + 50, 8.0, 0, 0,paint);
        box(buffer, -6.5, nose + 45, 5.0, -5.0, nose + 50, 6.5, 0, 0,paint);
        box(buffer, 5.0, nose + 45, 5.0, 6.5, nose + 50, 6.5, 0, 0,paint);
        box(buffer, -4.0, nose + 50, -3.0, 4.0, nose + 55, 3.0, 0, 0,paint);
        box(buffer, -3.0, nose + 50, -4.0, 3.0, nose + 55, -3.0, 0, 0,paint);
        box(buffer, -3.5, nose + 50, -3.5, -3.0, nose + 55, -3.0, 0, 0,paint);
        box(buffer, 3.0, nose + 50, -3.5, 3.5, nose + 55, -3.0, 0, 0,paint);
        box(buffer, -3.0, nose + 50, 3.0, 3.0, nose + 55, 4.0, 0, 0,paint);
        box(buffer, -3.5, nose + 50, 3.0, -3.0, nose + 55, 3.5, 0, 0,paint);
        box(buffer, 3.0, nose + 50, 3.0, 3.5, nose + 55, 3.5, 0, 0,paint);
        box(buffer, -2.0, nose + 55, -1.0, 2.0, nose + 59, 1.0, 192, 0,paint);
        box(buffer, -1.0, nose + 55, -2.0, 1.0, nose + 59, -1.0, 192, 0,paint);
        box(buffer, -1.5, nose + 55, -1.5, -1.0, nose + 59, -1.0, 192, 0,paint);
        box(buffer, 1.0, nose + 55, -1.5, 1.5, nose + 59, -1.0, 192, 0,paint);
        box(buffer, -1.0, nose + 55, 1.0, 1.0, nose + 59, 2.0, 192, 0,paint);
        box(buffer, -1.5, nose + 55, 1.0, -1.0, nose + 59, 1.5, 192, 0,paint);
        box(buffer, 1.0, nose + 55, 1.0, 1.5, nose + 59, 1.5, 192, 0,paint);
        box(buffer, -14.0, nose + 13, -24.0, -12.0, nose + 23, -23.96, 128, 0,paint);
        box(buffer, -24.0, nose + 13, -14.0, -23.96, nose + 23, -12.0, 128, 0,paint);
        box(buffer, -1.0, nose + 13, -24.0, 1.0, nose + 23, -23.96, 128, 0,paint);
        box(buffer, -24.0, nose + 13, -1.0, -23.96, nose + 23, 1.0, 128, 0,paint);
        box(buffer, 12.0, nose + 13, -24.0, 14.0, nose + 23, -23.96, 128, 0,paint);
        box(buffer, -24.0, nose + 13, 12.0, -23.96, nose + 23, 14.0, 128, 0,paint);
        box(buffer, 3.0, nose + 15, -24.0, 5.0, nose + 16, -23.96, 64, 64,paint);
        box(buffer, -24.0, nose + 15, 3.0, -23.96, nose + 16, 5.0, 64, 64,paint);
        box(buffer, 4.0, nose + 16, -24.0, 6.0, nose + 17, -23.96, 64, 64,paint);
        box(buffer, -24.0, nose + 16, 4.0, -23.96, nose + 17, 6.0, 64, 64,paint);
        box(buffer, 5.0, nose + 17, -24.0, 7.0, nose + 18, -23.96, 64, 64,paint);
        box(buffer, -24.0, nose + 17, 5.0, -23.96, nose + 18, 7.0, 64, 64,paint);
        box(buffer, 6.0, nose + 18, -24.0, 8.0, nose + 19, -23.96, 64, 64,paint);
        box(buffer, -24.0, nose + 18, 6.0, -23.96, nose + 19, 8.0, 64, 64,paint);
        box(buffer, -14.0, nose + 13, 23.96, -12.0, nose + 23, 24.0, 128, 0,paint);
        box(buffer, 23.96, nose + 13, -14.0, 24.0, nose + 23, -12.0, 128, 0,paint);
        box(buffer, -1.0, nose + 13, 23.96, 1.0, nose + 23, 24.0, 128, 0,paint);
        box(buffer, 23.96, nose + 13, -1.0, 24.0, nose + 23, 1.0, 128, 0,paint);
        box(buffer, 12.0, nose + 13, 23.96, 14.0, nose + 23, 24.0, 128, 0,paint);
        box(buffer, 23.96, nose + 13, 12.0, 24.0, nose + 23, 14.0, 128, 0,paint);
        box(buffer, 3.0, nose + 15, 23.96, 5.0, nose + 16, 24.0, 64, 64,paint);
        box(buffer, 23.96, nose + 15, 3.0, 24.0, nose + 16, 5.0, 64, 64,paint);
        box(buffer, 4.0, nose + 16, 23.96, 6.0, nose + 17, 24.0, 64, 64,paint);
        box(buffer, 23.96, nose + 16, 4.0, 24.0, nose + 17, 6.0, 64, 64,paint);
        box(buffer, 5.0, nose + 17, 23.96, 7.0, nose + 18, 24.0, 64, 64,paint);
        box(buffer, 23.96, nose + 17, 5.0, 24.0, nose + 18, 7.0, 64, 64,paint);
        box(buffer, 6.0, nose + 18, 23.96, 8.0, nose + 19, 24.0, 64, 64,paint);
        box(buffer, 23.96, nose + 18, 6.0, 24.0, nose + 19, 8.0, 64, 64,paint);
        // Booster_1
        if (boosters >= 1) {
            box(buffer, -2.0, 20, -23.0, 2.0, 28, -19.0, 128, 0,paint);
            box(buffer, -3.0, 1, -29.0, 3.0, 4, -23.0, 128, 0,paint);
            box(buffer, -2.0, 4, -28.0, 2.0, 7, -24.0, 128, 64,paint);
            box(buffer, -4.0, 7, -30.0, 4.0, 10, -22.0, 192, 0,paint);
            box(buffer, -4.0, 10, -30.0, 4.0, 34, -22.0, 0, 0,paint);
            box(buffer, -4.0, 34, -30.0, 4.0, 36, -22.0, 192, 0,paint);
            box(buffer, -4.0, 36, -30.0, 4.0, 40, -22.0, 0, 0,paint);
            box(buffer, -3.0, 40, -29.0, 3.0, 43, -23.0, 0, 0,paint);
            box(buffer, -2.0, 43, -28.0, 2.0, 45, -24.0, 0, 0,paint);
            box(buffer, -1.0, 45, -27.0, 1.0, 47, -25.0, 64, 0,paint);
        }
        // Booster_2
        if (boosters >= 2) {
            box(buffer, -2.0, 20, 19.0, 2.0, 28, 23.0, 128, 0,paint);
            box(buffer, -3.0, 1, 23.0, 3.0, 4, 29.0, 128, 0,paint);
            box(buffer, -2.0, 4, 24.0, 2.0, 7, 28.0, 128, 64,paint);
            box(buffer, -4.0, 7, 22.0, 4.0, 10, 30.0, 192, 0,paint);
            box(buffer, -4.0, 10, 22.0, 4.0, 34, 30.0, 0, 0,paint);
            box(buffer, -4.0, 34, 22.0, 4.0, 36, 30.0, 192, 0,paint);
            box(buffer, -4.0, 36, 22.0, 4.0, 40, 30.0, 0, 0,paint);
            box(buffer, -3.0, 40, 23.0, 3.0, 43, 29.0, 0, 0,paint);
            box(buffer, -2.0, 43, 24.0, 2.0, 45, 28.0, 0, 0,paint);
            box(buffer, -1.0, 45, 25.0, 1.0, 47, 27.0, 64, 0,paint);
        }
        // Booster_3
        if (boosters >= 3) {
            box(buffer, -23.0, 20, -2.0, -19.0, 28, 2.0, 128, 0,paint);
            box(buffer, -29.0, 1, -3.0, -23.0, 4, 3.0, 128, 0,paint);
            box(buffer, -28.0, 4, -2.0, -24.0, 7, 2.0, 128, 64,paint);
            box(buffer, -30.0, 7, -4.0, -22.0, 10, 4.0, 192, 0,paint);
            box(buffer, -30.0, 10, -4.0, -22.0, 34, 4.0, 0, 0,paint);
            box(buffer, -30.0, 34, -4.0, -22.0, 36, 4.0, 192, 0,paint);
            box(buffer, -30.0, 36, -4.0, -22.0, 40, 4.0, 0, 0,paint);
            box(buffer, -29.0, 40, -3.0, -23.0, 43, 3.0, 0, 0,paint);
            box(buffer, -28.0, 43, -2.0, -24.0, 45, 2.0, 0, 0,paint);
            box(buffer, -27.0, 45, -1.0, -25.0, 47, 1.0, 64, 0,paint);
        }
        // Booster_4
        if (boosters >= 4) {
            box(buffer, 19.0, 20, -2.0, 23.0, 28, 2.0, 128, 0,paint);
            box(buffer, 23.0, 1, -3.0, 29.0, 4, 3.0, 128, 0,paint);
            box(buffer, 24.0, 4, -2.0, 28.0, 7, 2.0, 128, 64,paint);
            box(buffer, 22.0, 7, -4.0, 30.0, 10, 4.0, 192, 0,paint);
            box(buffer, 22.0, 10, -4.0, 30.0, 34, 4.0, 0, 0,paint);
            box(buffer, 22.0, 34, -4.0, 30.0, 36, 4.0, 192, 0,paint);
            box(buffer, 22.0, 36, -4.0, 30.0, 40, 4.0, 0, 0,paint);
            box(buffer, 23.0, 40, -3.0, 29.0, 43, 3.0, 0, 0,paint);
            box(buffer, 24.0, 43, -2.0, 28.0, 45, 2.0, 0, 0,paint);
            box(buffer, 25.0, 45, -1.0, 27.0, 47, 1.0, 64, 0,paint);
        }
        tess.draw();
    }
}
