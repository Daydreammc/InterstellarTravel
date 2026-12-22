package com.interstellartravel.client.render;

/**
 * 8.4 小行星群天空盒。
 *
 * <pre>
 *   颜色      淡蓝 (#88CCFF) + 灰 (#CCCCCC)
 *   数量      20 ~ 40 个
 *   更新间隔  100 秒
 *   渐变时间  10 秒
 *   透明度变化 每 1 秒 10%
 * </pre>
 *
 * <p>点由 {@link java.util.Random} 以「更新序号」为种子生成，因此在两次更新之间
 * 位置完全稳定；每次更新换一个种子，整片星空就会换一批点。</p>
 *
 * <p>透明度的处理：每个更新周期分为三段——前 {@value #FADE_SECONDS} 秒淡入、
 * 中间保持、最后 {@value #FADE_SECONDS} 秒淡出；淡入淡出正好是
 * 「每秒变化 10%」（10 秒走完 100%），中间段保持恒定。</p>
 */
public final class SkyBoxAsteroidField {

    private SkyBoxAsteroidField() {}

    public static final int COLOR_LIGHT_BLUE = 0x88CCFF;
    public static final int COLOR_GRAY = 0xCCCCCC;

    /** 最少 / 最多点数（文档 8.4：20 ~ 40 个）。 */
    public static final int MIN_STARS = 20;
    public static final int MAX_STARS = 40;

    /** 更新间隔（秒）。 */
    public static final double UPDATE_SECONDS = 100.0D;
    /** 渐变时间（秒）。 */
    public static final double FADE_SECONDS = 10.0D;
    /** 透明度变化速率：每 1 秒 10%。 */
    public static final double ALPHA_STEP_PER_SECOND = 0.10D;

    /** 点的位置与颜色（单位球面上的坐标）。 */
    public static final class Star {
        public final double x;
        public final double y;
        public final double z;
        public final int color;

        Star(double x, double y, double z, int color) {
            this.x = x;
            this.y = y;
            this.z = z;
            this.color = color;
        }
    }

    private static int cachedSeed = Integer.MIN_VALUE;
    private static Star[] cachedStars = new Star[0];

    /**
     * 取当前这一批点（按 100 秒为周期）。
     *
     * @param elapsedSeconds 从世界开始（或某个固定起点）累计的秒数
     */
    public static Star[] stars(double elapsedSeconds) {
        final int seed = (int) Math.floor(elapsedSeconds / UPDATE_SECONDS);
        if (seed != cachedSeed) {
            cachedSeed = seed;
            cachedStars = generate(seed);
        }
        return cachedStars;
    }

    private static Star[] generate(int seed) {
        final java.util.Random random = new java.util.Random(seed * 0x9E3779B97F4A7C15L);
        final int count = MIN_STARS + random.nextInt(MAX_STARS - MIN_STARS + 1);
        final Star[] stars = new Star[count];
        for (int i = 0; i < count; i++) {
            // 均匀取球面方向
            final double u = random.nextDouble() * 2.0D - 1.0D;
            final double theta = random.nextDouble() * Math.PI * 2.0D;
            final double r = Math.sqrt(Math.max(0.0D, 1.0D - u * u));
            final double x = r * Math.cos(theta);
            final double z = r * Math.sin(theta);
            // 淡蓝与灰各占一半
            final int color = random.nextBoolean() ? COLOR_LIGHT_BLUE : COLOR_GRAY;
            stars[i] = new Star(x, u, z, color);
        }
        return stars;
    }

    /**
     * 当前整体透明度（0 ~ 1）。
     *
     * <p>淡入 / 淡出各 10 秒（每秒 10%），中间保持 1.0。</p>
     */
    public static float alpha(double elapsedSeconds) {
        final double phase = elapsedSeconds % UPDATE_SECONDS;
        if (phase < FADE_SECONDS) {
            return clamp01(phase / FADE_SECONDS);
        }
        final double sinceFadeOut = UPDATE_SECONDS - FADE_SECONDS;
        if (phase >= sinceFadeOut) {
            return clamp01((UPDATE_SECONDS - phase) / FADE_SECONDS);
        }
        return 1.0F;
    }

    /** 每颗点自身的尺寸（屏幕像素的近似值）。 */
    public static float starSize(double elapsedSeconds, int index) {
        final double phase = elapsedSeconds % UPDATE_SECONDS;
        final double pulse = 0.6D + 0.4D * Math.abs(Math.sin(phase * 0.3D + index));
        return (float) (1.0D + pulse);
    }

    private static float clamp01(double value) {
        return (float) Math.max(0.0D, Math.min(1.0D, value));
    }
}
