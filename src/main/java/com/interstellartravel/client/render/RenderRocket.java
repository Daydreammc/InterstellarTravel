package com.interstellartravel.client.render;

import com.interstellartravel.Tags;
import com.interstellartravel.entity.EntityRocket;

import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.entity.Render;
import net.minecraft.client.renderer.entity.RenderManager;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/** The assembler preview and the tracked entity share the same geometry. */
@SideOnly(Side.CLIENT)
public class RenderRocket extends Render<EntityRocket> {

    /** 文档 13.4 的部件纹理（材质包替换入口）。 */
    public static final ResourceLocation ROCKET_TEXTURE =
            new ResourceLocation(Tags.MODID, "textures/entity/rocket.png");
    /** 降落伞纹理。 */
    public static final ResourceLocation PARACHUTE_TEXTURE =
            new ResourceLocation(Tags.MODID, "textures/entity/parachute.png");

    public RenderRocket(RenderManager renderManager) {
        super(renderManager);
        this.shadowSize = 1.2F;
        this.shadowOpaque = 0.8F;
    }

    /* =====================================================================
     *  入口
     * ===================================================================== */

    @Override
    public void doRender(EntityRocket entity, double x, double y, double z,
                         float entityYaw, float partialTicks) {
        // The opaque exterior would surround the rider's first-person camera.
        if (entity == null || entity.isDead || (renderManager.options != null && renderManager.options.thirdPersonView == 0
                && renderManager.renderViewEntity != null && renderManager.renderViewEntity.getRidingEntity() == entity)) {
            return;
        }


        GlStateManager.pushMatrix();
        GlStateManager.translate(x, y, z);
        // 控制器正面方向 = 前进方向（文档 4.1 / 9.1）
        GlStateManager.rotate(-entityYaw, 0.0F, 1.0F, 0.0F);
        GlStateManager.enableRescaleNormal();
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
        bindTexture(ROCKET_TEXTURE);

        RocketExterior.draw(entity.getBodyCount(), entity.getBoosterCount(),
                com.interstellartravel.ShellMaterials.color(entity.shellMaterial()),
                index -> com.interstellartravel.ShellMaterials.color(entity.segmentMaterial(index)));
        GlStateManager.color(1,1,1,1);
        if (entity.getPhase() == EntityRocket.FlightPhase.DESCENDING) drawParachute(entity.height + .6);
        GlStateManager.disableRescaleNormal();
        GlStateManager.popMatrix();

        // 原版基类负责画名牌与阴影（阴影大小见构造函数里的 shadowSize）
        super.doRender(entity, x, y, z, entityYaw, partialTicks);
    }

    /* =====================================================================
     *  几何
     * ===================================================================== */

    /** 画一个以 (0, baseY, 0) 为底、高 height、半径 radius 的方柱。 */
    private void drawBox(double centerX, double baseY, double radius, double height) {
        final double x0 = centerX - radius;
        final double x1 = centerX + radius;
        final double z0 = -radius;
        final double z1 = radius;
        final double y0 = baseY;
        final double y1 = baseY + height;
        // 6 个面（原版 Tessellator 的四边形按逆时针给点）
        // 下面
        quad(x0, y0, z0, x1, y0, z0, x1, y0, z1, x0, y0, z1);
        // 上面
        quad(x0, y1, z1, x1, y1, z1, x1, y1, z0, x0, y1, z0);
        // -Z
        quad(x0, y0, z0, x0, y1, z0, x1, y1, z0, x1, y0, z0);
        // +Z
        quad(x1, y0, z1, x1, y1, z1, x0, y1, z1, x0, y0, z1);
        // -X
        quad(x0, y0, z1, x0, y1, z1, x0, y1, z0, x0, y0, z0);
        // +X
        quad(x1, y0, z0, x1, y1, z0, x1, y1, z1, x1, y0, z1);
    }

    private void drawParachute(double baseY) {
        GlStateManager.pushMatrix();
        GlStateManager.disableLighting();
        bindTexture(PARACHUTE_TEXTURE);
        // 伞盖
        drawBox(0.0D, baseY + 1.2D, 1.6D, 0.25D);
        drawBox(0.0D, baseY + 1.0D, 1.1D, 0.25D);
        // 伞绳（4 根细柱）
        for (int i = 0; i < 4; i++) {
            final double angle = Math.PI / 2.0D * i;
            final double rx = Math.cos(angle) * 1.2D;
            final double rz = Math.sin(angle) * 1.2D;
            drawBox(rx, baseY, 0.06D, 1.0D);
            drawBox(rz, baseY + 0.5D, 0.06D, 0.5D);
        }
        bindTexture(ROCKET_TEXTURE);
        GlStateManager.enableLighting();
        GlStateManager.popMatrix();
    }

    /** 画一个四边形（原版 Tessellator，不需要法线也能看清）。 */
    private void quad(double x0, double y0, double z0, double x1, double y1, double z1,
                      double x2, double y2, double z2, double x3, double y3, double z3) {
        final net.minecraft.client.renderer.Tessellator tessellator =
                net.minecraft.client.renderer.Tessellator.getInstance();
        final net.minecraft.client.renderer.BufferBuilder buffer = tessellator.getBuffer();
        buffer.begin(org.lwjgl.opengl.GL11.GL_QUADS,
                net.minecraft.client.renderer.vertex.DefaultVertexFormats.POSITION_TEX);
        buffer.pos(x0, y0, z0).tex(0.0D, 0.0D).endVertex();
        buffer.pos(x1, y1, z1).tex(1.0D, 0.0D).endVertex();
        buffer.pos(x2, y2, z2).tex(1.0D, 1.0D).endVertex();
        buffer.pos(x3, y3, z3).tex(0.0D, 1.0D).endVertex();
        tessellator.draw();
    }

    @Override
    protected ResourceLocation getEntityTexture(EntityRocket entity) {
        return ROCKET_TEXTURE;
    }
}
