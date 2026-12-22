package com.interstellartravel.client.render;

import com.cleanroommc.modularui.screen.viewport.GuiContext;
import com.interstellartravel.ShellMaterials;
import com.interstellartravel.tile.TileRocketAssembler;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.renderer.GlStateManager;
import org.lwjgl.opengl.GL11;

/** Reuses the world renderer geometry without creating a client entity. */
public final class AssemblyPreview {
    private AssemblyPreview() {}

    public static void draw(GuiContext ctx, TileRocketAssembler tile, float x, float y,
                            float w, float h, float zoom) {
        Gui.drawRect((int)x, (int)y, (int)(x+w), (int)(y+h), 0xff000000);
        if (!tile.hasHead()) return;
        var mc = Minecraft.getMinecraft();
        int scale = new ScaledResolution(mc).getScaleFactor();
        int left = ctx.transformX(x,y), bottom = ctx.transformY(x+w,y+h);
        boolean culling = GL11.glIsEnabled(GL11.GL_CULL_FACE);
        boolean lighting = GL11.glIsEnabled(GL11.GL_LIGHTING);
        boolean depth = GL11.glIsEnabled(GL11.GL_DEPTH_TEST);
        GL11.glPushAttrib(GL11.GL_SCISSOR_BIT);
        GlStateManager.pushMatrix();
        try {
            GL11.glEnable(GL11.GL_SCISSOR_TEST);
            GL11.glScissor(left*scale, mc.displayHeight-bottom*scale,
                    (ctx.transformX(x+w,y+h)-left)*scale, (bottom-ctx.transformY(x,y))*scale);
            GlStateManager.translate(x+w/2, y+h/2, 65);
            int sections = tile.getBodyCount();
            float height = com.interstellartravel.math.RocketGeometry.height(sections);
            float size = zoom * Math.min((h-10) / (height + .6f), (w-10) / 4f);
            GlStateManager.scale(size, -size, size);
            GlStateManager.rotate(8, 1, 0, 0);
            GlStateManager.rotate((mc.world.getTotalWorldTime()+mc.getRenderPartialTicks())*1.4f, 0, 1, 0);
            GlStateManager.translate(0, -height / 2, 0);
            GlStateManager.enableDepth();
            GlStateManager.disableCull();
            GlStateManager.disableLighting();
            GlStateManager.color(1,1,1,1);
            mc.getTextureManager().bindTexture(RenderRocket.ROCKET_TEXTURE);
            int color = ShellMaterials.color(tile.shellMaterial());
            RocketExterior.draw(sections, tile.getBoosterCount(), color, i -> ShellMaterials.color(tile.segmentMaterial(i)));
        } finally {
            if (culling) GlStateManager.enableCull();
            if (lighting) GlStateManager.enableLighting();
            if (!depth) GlStateManager.disableDepth();
            GlStateManager.popMatrix();
            GL11.glPopAttrib();
            GlStateManager.color(1,1,1,1);
        }
    }
}
