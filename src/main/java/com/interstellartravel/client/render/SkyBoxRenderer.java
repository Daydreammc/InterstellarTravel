package com.interstellartravel.client.render;

import com.interstellartravel.api.InterstellarTravelAPI;
import com.interstellartravel.api.celestial.CelestialType;
import com.interstellartravel.api.celestial.ICelestialBody;
import com.interstellartravel.client.TileData;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * 8.4 / 8.5 天空盒总调度：按当前维度（维度里住着哪个天体）选择
 * 小行星群天空盒或星云天空盒。
 *
 * <ul>
 *   <li>{@link CelestialType#ASTEROID_FIELD} → {@link SkyBoxAsteroidField}（文档 8.4）；</li>
 *   <li>{@link CelestialType#NEBULA} → {@link SkyBoxNebula}（文档 8.5）；</li>
 *   <li>其它 → 在天体云上画 {@link RenderCelestialBodies} 的内容（文档 13.1）。</li>
 * </ul>
 *
 * <p><b>接入点</b>：在 {@code RenderWorldLastEvent} 里调用
 * {@link #render(float)} 即可（{@code ClientEventHandler} 已经这么做了）。
 * 这一帧里会把深度测试关掉，画完恢复，因此天空盒永远在最后面。</p>
 */
@SideOnly(Side.CLIENT)
public final class SkyBoxRenderer {

    private SkyBoxRenderer() {}

    /** 当前维度对应的天体（由 {@code ClientEventHandler} 或服务端包设置）。 */
    private static String currentBodyId;
    /** 当前维度 id。 */
    private static int currentDimension = Integer.MIN_VALUE;
    /** 当前维度中天体的类型。 */
    private static CelestialType currentType;

    /** 由 {@code ClientEventHandler} 在每个世界 tick 调用，用于识别「现在在哪个天体维度」。 */
    public static void updateContext(int dimensionId, String celestialBodyId) {
        if (dimensionId == currentDimension
                && (celestialBodyId == null ? currentBodyId == null
                        : celestialBodyId.equals(currentBodyId))) {
            return;
        }
        currentDimension = dimensionId;
        currentBodyId = celestialBodyId;
        currentType = resolveType(celestialBodyId);
    }

    /** 手工指定（例如从别的模组的维度事件里设置）。 */
    public static void setCelestialBody(String celestialBodyId) {
        currentBodyId = celestialBodyId;
        currentType = resolveType(celestialBodyId);
    }

    public static String getCurrentBodyId() {
        return currentBodyId;
    }

    public static CelestialType getCurrentType() {
        return currentType;
    }

    /* =====================================================================
     *  渲染
     * ===================================================================== */

    /** 每帧调用：清屏之后、世界渲染之后画天空盒。 */
    public static void render(float partialTicks) {
        // RenderWorldLast already has terrain depth. Place the sky at the far plane.
        org.lwjgl.opengl.GL11.glDepthRange(1.0D, 1.0D);
        GlStateManager.depthFunc(org.lwjgl.opengl.GL11.GL_LEQUAL);
        try {
            if (currentType == CelestialType.ASTEROID_FIELD) {
                renderAsteroidField(partialTicks);
            } else if (currentType == CelestialType.NEBULA) {
                renderNebula(partialTicks);
            }
            RenderCelestialBodies.render(partialTicks);
        } finally {
            org.lwjgl.opengl.GL11.glDepthRange(0.0D, 1.0D);
        }
    }

    /* ------------------------------------------------------------------
     *  8.4 小行星群
     * ------------------------------------------------------------------ */

    private static void renderAsteroidField(float partialTicks) {
        // 文档 8.4 的三个时间常数：100 秒更新、10 秒渐变、每秒 10% 透明度
        final double seconds = (System.currentTimeMillis() % 10_000_000L) / 1000.0D;
        final SkyBoxAsteroidField.Star[] stars = SkyBoxAsteroidField.stars(seconds);
        final float globalAlpha = SkyBoxAsteroidField.alpha(seconds);
        if (globalAlpha <= 0.01F) {
            return;
        }

        GlStateManager.pushMatrix();
        GlStateManager.disableLighting();
        GlStateManager.enableDepth();
        GlStateManager.depthMask(false);
        GlStateManager.enableBlend();
        GlStateManager.blendFunc(org.lwjgl.opengl.GL11.GL_SRC_ALPHA,
                org.lwjgl.opengl.GL11.GL_ONE_MINUS_SRC_ALPHA);
        GlStateManager.disableTexture2D();

        for (int i = 0; i < stars.length; i++) {
            final SkyBoxAsteroidField.Star star = stars[i];
            final float size = SkyBoxAsteroidField.starSize(seconds, i);
            drawSkyQuad(star.x, star.y, star.z, size, star.color, globalAlpha);
        }

        GlStateManager.enableTexture2D();
        GlStateManager.depthMask(true);
        GlStateManager.enableDepth();
        GlStateManager.disableBlend();
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
        GlStateManager.popMatrix();
    }

    /* ------------------------------------------------------------------
     *  8.5 星云
     * ------------------------------------------------------------------ */

    private static void renderNebula(float partialTicks) {
        final float alpha = SkyBoxNebula.transparency();
        final int base = SkyBoxNebula.colorFor(currentBodyId);

        GlStateManager.pushMatrix();
        GlStateManager.disableLighting();
        GlStateManager.enableDepth();
        GlStateManager.depthMask(false);
        GlStateManager.enableBlend();
        GlStateManager.blendFunc(org.lwjgl.opengl.GL11.GL_SRC_ALPHA,
                org.lwjgl.opengl.GL11.GL_ONE_MINUS_SRC_ALPHA);
        GlStateManager.disableTexture2D();

        // 用几层大色块铺满整个天空，形成「自定义颜色 + 75% 透明度」的星云
        final float[] dirs = { -1.0F, 1.0F };
        for (int layer = 0; layer < SkyBoxNebula.LAYERS; layer++) {
            final int color = SkyBoxNebula.layerColor(base, layer);
            final float size = 90.0F + layer * 25.0F;
            final float layerAlpha = Math.max(0.05F, alpha - layer * 0.15F);
            for (float sign : dirs) {
                drawSkyQuad(0.0F, 0.52F * sign * (1.0F - layer * 0.2F), 0.0F,
                        size, color, layerAlpha);
                drawSkyQuad(0.85F, 0.1F * sign, 0.2F, size * 0.8F, color, layerAlpha * 0.7F);
                drawSkyQuad(-0.85F, -0.15F * sign, -0.2F, size * 0.8F, color, layerAlpha * 0.7F);
            }
        }

        GlStateManager.enableTexture2D();
        GlStateManager.depthMask(true);
        GlStateManager.enableDepth();
        GlStateManager.disableBlend();
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
        GlStateManager.popMatrix();
    }

    /* ------------------------------------------------------------------
     *  绘制原语
     * ------------------------------------------------------------------ */

    /**
     * 在「单位方向 + 距离」处画一个正对玩家的方块（不需要纹理）。
     *
     * @param dirX / dirY / dirZ 单位方向（会被归一化）
     * @param size               边长（方块）
     * @param rgb                0xRRGGBB
     * @param alpha              0~1
     */
    private static void drawSkyQuad(double dirX, double dirY, double dirZ,
                                    float size, int rgb, float alpha) {
        final double length = Math.sqrt(dirX * dirX + dirY * dirY + dirZ * dirZ);
        if (length <= 1.0E-6D) {
            return;
        }
        final double nx = dirX / length;
        final double ny = dirY / length;
        final double nz = dirZ / length;

        // 用 RenderMath 的同一套角度约定，保证点与天体在同一张天空球上
        final float[] angles = com.interstellartravel.math.RenderMath
                .projectToSkyAngle(nx, ny, nz);
        final float yaw = angles[0] - 90.0F;
        final float pitch = angles[1];

        final float r = ((rgb >> 16) & 0xFF) / 255.0F;
        final float g = ((rgb >> 8) & 0xFF) / 255.0F;
        final float b = (rgb & 0xFF) / 255.0F;

        GlStateManager.pushMatrix();
        GlStateManager.rotate(yaw, 0.0F, 1.0F, 0.0F);
        GlStateManager.rotate(pitch, 1.0F, 0.0F, 0.0F);
        GlStateManager.translate(0.0D, 0.0D, -RenderCelestialBodies.SKY_RADIUS);

        final float half = size * 0.5F;
        final Tessellator tessellator = Tessellator.getInstance();
        final BufferBuilder buffer = tessellator.getBuffer();
        buffer.begin(org.lwjgl.opengl.GL11.GL_QUADS, DefaultVertexFormats.POSITION_COLOR);
        buffer.pos(-half, -half, 0.0D).color(r, g, b, alpha).endVertex();
        buffer.pos(half, -half, 0.0D).color(r, g, b, alpha).endVertex();
        buffer.pos(half, half, 0.0D).color(r, g, b, alpha).endVertex();
        buffer.pos(-half, half, 0.0D).color(r, g, b, alpha).endVertex();
        tessellator.draw();

        GlStateManager.popMatrix();
    }

    /* ------------------------------------------------------------------
     *  天体类型解析
     * ------------------------------------------------------------------ */

    private static CelestialType resolveType(String celestialBodyId) {
        if (celestialBodyId == null || celestialBodyId.isEmpty()) {
            return null;
        }
        try {
            final ICelestialBody body =
                    InterstellarTravelAPI.celestial().get(celestialBodyId);
            return body == null ? null : body.getType();
        } catch (Throwable ignored) {
            return null;
        }
    }

    /**
     * 兜底识别：有些实现把天体 id 存在维度的 TileEntity / 世界数据里，
     * 这时可以用 {@link #updateContext(int, String)} 之外的方式传进来。
     * 这里保留一个「从玩家身上找标记」的钩子，配合对端写入的 NBT 使用。
     */
    public static String detectBodyIdFromPlayer(Object player) {
        return TileData.s(player, null, "getCelestialBodyId", "celestialBodyId",
                "getCurrentCelestialBodyId");
    }

    /** 供 HUD 使用：当前维度的天体显示名。 */
    public static String getCurrentBodyName() {
        if (currentBodyId == null) {
            return null;
        }
        try {
            final ICelestialBody body =
                    InterstellarTravelAPI.celestial().get(currentBodyId);
            return body == null ? currentBodyId : body.getDisplayName();
        } catch (Throwable ignored) {
            return currentBodyId;
        }
    }

    /** 是否有天空盒需要绘制。 */
    public static boolean hasSkyBox() {
        return currentType == CelestialType.ASTEROID_FIELD
                || currentType == CelestialType.NEBULA;
    }

    /** 当前 Minecraft 实例是否可用（内部使用，避免重复判空）。 */
    static boolean clientReady() {
        final Minecraft mc = Minecraft.getMinecraft();
        return mc != null && mc.world != null;
    }
}
