package com.interstellartravel.client.render;

import com.interstellartravel.math.Constants;

/**
 * 8.5 星云天空盒。
 *
 * <pre>
 *   颜色      自定义（调色盘）
 *   透明度    75%
 * </pre>
 *
 * <p>透明度取自 {@link Constants#nebulaTransparency}（文档 15.7 的
 * {@code nebula.transparency}，出厂值 0.75），因此可以在配置文件里改。</p>
 *
 * <p>「自定义颜色」由天体的 {@code ICelestialBody#getTexture()} / id 决定：
 * 这里用一段稳定的哈希把天体 id 映射到调色盘上的一个色调，
 * 保证同一个星云每次进游戏都是同一个颜色。</p>
 */
public final class SkyBoxNebula {

    private SkyBoxNebula() {}

    /** 默认调色盘（红 / 紫 / 青 / 绿 / 金），文档 8.5「自定义（调色盘）」。 */
    public static final int[] PALETTE = {
            0xCC4466, 0x8844CC, 0x44AACC, 0x44CC88, 0xCCA844
    };

    /** 星云渲染用的层数。 */
    public static final int LAYERS = 3;

    /** 文档 15.7：星云透明度，默认 0.75。 */
    public static float transparency() {
        return (float) Math.max(0.0D, Math.min(1.0D, Constants.nebulaTransparency));
    }

    /** 按天体 id 取调色盘里的颜色（同一个 id 永远得到同一个颜色）。 */
    public static int colorFor(String celestialBodyId) {
        return PALETTE[paletteIndex(celestialBodyId)];
    }

    /** 调色盘下标；id 为 null / 空时返回 0。 */
    public static int paletteIndex(String celestialBodyId) {
        if (celestialBodyId == null || celestialBodyId.isEmpty()) {
            return 0;
        }
        int hash = 7;
        for (int i = 0; i < celestialBodyId.length(); i++) {
            hash = hash * 31 + celestialBodyId.charAt(i);
        }
        final int index = Math.abs(hash % PALETTE.length);
        return index;
    }

    /**
     * 第 layer 层的淡色（越靠上的层越亮，模拟星云厚度）。
     *
     * @param layer 0 ~ {@code LAYERS - 1}
     */
    public static int layerColor(int baseColor, int layer) {
        final double factor = 1.0D + 0.25D * layer;
        final int r = Math.min(255, (int) (((baseColor >> 16) & 0xFF) * factor));
        final int g = Math.min(255, (int) (((baseColor >> 8) & 0xFF) * factor));
        final int b = Math.min(255, (int) ((baseColor & 0xFF) * factor));
        return (r << 16) | (g << 8) | b;
    }
}
