package com.interstellartravel.client.render;

import java.nio.FloatBuffer;
import java.util.ArrayList;
import java.util.Comparator;

import com.interstellartravel.Tags;
import com.interstellartravel.api.celestial.CelestialType;
import com.interstellartravel.math.UnitConverter;
import com.interstellartravel.network.PacketCelestialSync.ClientCelestialCache;
import com.interstellartravel.network.PacketCelestialSync.Entry;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.Vec3d;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;

/** Draws server-synchronized celestial bodies in the space station sky. */
@SideOnly(Side.CLIENT)
public final class RenderCelestialBodies {

    private RenderCelestialBodies() {}

    /** 天空球半径（方块）。角度只取决于方向，半径取多少不影响观感。 */
    public static final double SKY_RADIUS = 120.0D;
    private static final double MIN_SCREEN_PIXELS = 4.0D;
    private static final FloatBuffer SKY_MATRIX = BufferUtils.createFloatBuffer(16);

    private static final String TEXTURE_PREFIX = "textures/celestial/";

    private record Billboard(Entry entry, double distance, double x, double y, double z, double half) {}

    public static int size() {
        var frame = ClientCelestialCache.INSTANCE.stationFrame(Minecraft.getMinecraft().world);
        return frame == null ? 0 : frame.bodies().size();
    }

    private static Vec3d interpolate(Vec3d previous, Vec3d current, double progress) {
        return previous.add(current.subtract(previous).scale(progress));
    }

    public static void render(float partialTicks) {
        final Minecraft mc = Minecraft.getMinecraft();
        if (mc == null || mc.player == null || mc.world == null) {
            return;
        }
        var cache = ClientCelestialCache.INSTANCE;
        var frame = cache.stationFrame(mc.world);
        if (frame == null) return;
        var previous = cache.previousStationFrame();
        double progress = cache.stationProgress(mc.world, partialTicks);
        Vec3d eye = previous == null ? frame.observer()
                : interpolate(previous.observer(), frame.observer(), progress);

        // Read the camera rotation before drawing the quads in view coordinates.
        GL11.glGetFloatv(GL11.GL_MODELVIEW_MATRIX, SKY_MATRIX);
        final float rightX = SKY_MATRIX.get(0);
        final float rightY = SKY_MATRIX.get(4);
        final float rightZ = SKY_MATRIX.get(8);
        final float upX = SKY_MATRIX.get(1);
        final float upY = SKY_MATRIX.get(5);
        final float upZ = SKY_MATRIX.get(9);
        final float backX = SKY_MATRIX.get(2);
        final float backY = SKY_MATRIX.get(6);
        final float backZ = SKY_MATRIX.get(10);
        GL11.glGetFloatv(GL11.GL_PROJECTION_MATRIX, SKY_MATRIX);
        final double focalPixels = Math.abs(SKY_MATRIX.get(5)) * mc.displayHeight / 2.0D;

        var billboards = new ArrayList<Billboard>();
        for (Entry entry : frame.bodies().values()) {
            if (CelestialType.ASTEROID_FIELD.name().equals(entry.type)
                    || CelestialType.NEBULA.name().equals(entry.type)) continue;
            Vec3d position = new Vec3d(entry.x, entry.y, entry.z);
            Entry before = previous == null ? null : previous.bodies().get(entry.id);
            if (before != null) {
                position = interpolate(new Vec3d(before.x, before.y, before.z), position, progress);
            }
            Vec3d ray = position.subtract(eye);
            double distance = Math.sqrt(ray.lengthSquared());
            double radius = UnitConverter.subToAu(entry.radius);
            if (!(distance > radius && radius > 0.0D)) continue;
            double angularHalf = radius / Math.sqrt(distance * distance - radius * radius);
            if (2.0D * angularHalf * focalPixels < MIN_SCREEN_PIXELS) continue;

            double viewX = (rightX * ray.x + rightY * ray.y + rightZ * ray.z) / distance;
            double viewY = (upX * ray.x + upY * ray.y + upZ * ray.z) / distance;
            double viewZ = (backX * ray.x + backY * ray.y + backZ * ray.z) / distance;
            if (viewZ >= -0.05D) continue;

            // The quads are parallel to the screen and all fragments are tested at sky depth.
            billboards.add(new Billboard(entry, distance, viewX, viewY, viewZ, -viewZ * angularHalf));
        }
        billboards.sort(Comparator.comparingDouble(Billboard::distance).reversed());

        GlStateManager.pushMatrix();
        GlStateManager.loadIdentity();
        GlStateManager.disableLighting();
        // 天空盒：写入颜色但不写深度，保证天体永远在背景
        GlStateManager.enableDepth();
        GlStateManager.enableBlend();
        GlStateManager.blendFunc(org.lwjgl.opengl.GL11.GL_SRC_ALPHA,
                org.lwjgl.opengl.GL11.GL_ONE_MINUS_SRC_ALPHA);
        GlStateManager.depthMask(false);
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);

        try {
            for (Billboard body : billboards) {
                drawBillboard(body.entry(), body.x(), body.y(), body.z(), body.half());
            }
        } finally {
            GlStateManager.depthMask(true);
            GlStateManager.disableBlend();
            GlStateManager.enableDepth();
            GlStateManager.enableLighting();
            GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
            GlStateManager.popMatrix();
        }
    }

    /** 画一个正对玩家的方块 / 色块（文档 13.1「始终正对玩家」）。 */
    private static void drawBillboard(Entry entry, double x, double y, double z, double half) {
        bindTexture(entry);
        final Tessellator tessellator = Tessellator.getInstance();
        final BufferBuilder buffer = tessellator.getBuffer();
        buffer.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION_TEX);
        buffer.pos(x - half, y - half, z).tex(0.0D, 1.0D).endVertex();
        buffer.pos(x + half, y - half, z).tex(1.0D, 1.0D).endVertex();
        buffer.pos(x + half, y + half, z).tex(1.0D, 0.0D).endVertex();
        buffer.pos(x - half, y + half, z).tex(0.0D, 0.0D).endVertex();
        tessellator.draw();
    }

    /**
     * 绑定天体纹理（文档「十三、星球预设内容列表」：自定义星球用版本文件夹下的图片路径）。
     *
     * <p>路径解析顺序：</p>
     * <ol>
     *   <li>天体自己的 {@code getTexture()}（可以是完整 {@code modid:path} 或纯路径）；</li>
     *   <li>回落到 {@code interstellar_travel:textures/celestial/<id 末段>.png}；
     *       该文件不存在时原版会画紫黑格，不会崩溃。</li>
     * </ol>
     */
    private static void bindTexture(Entry entry) {
        ResourceLocation location = null;
        final String raw = entry.texture;
        if (raw != null && !raw.isEmpty()) {
            try {
                location = raw.indexOf(':') >= 0
                        ? new ResourceLocation(raw)
                        : new ResourceLocation(Tags.MODID, raw);
            } catch (Throwable ignored) {
                location = null;
            }
        }
        if (location == null) {
            final String id = entry.id == null ? "unknown" : entry.id;
            final String path = id.indexOf(':') >= 0 ? id.substring(id.indexOf(':') + 1) : id;
            location = new ResourceLocation(Tags.MODID, TEXTURE_PREFIX + path + ".png");
        }
        Minecraft.getMinecraft().getTextureManager().bindTexture(location);
    }

}
