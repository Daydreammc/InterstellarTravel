package com.interstellartravel.math;

/**
 * 渲染与伤害数值（设定文档 13.1 / 8.3 / 15.5 / 7.1）。
 */
public final class RenderMath {

    private RenderMath() {}

    /**
     * 文档 13.1：显示大小 = (星球基础大小 / 距离) × SIZE_CONSTANT，
     * 并限制在 [MIN_DISPLAY_SIZE, MAX_DISPLAY_SIZE]。
     */
    public static float displaySize(double baseSize, double distance) {
        if (distance <= 0.0D) {
            return Constants.MAX_DISPLAY_SIZE;
        }
        final float raw = (float) (baseSize / distance) * Constants.SIZE_CONSTANT;
        return clampDisplaySize(raw);
    }

    public static float clampDisplaySize(float size) {
        if (size < Constants.MIN_DISPLAY_SIZE) {
            return Constants.MIN_DISPLAY_SIZE;
        }
        if (size > Constants.MAX_DISPLAY_SIZE) {
            return Constants.MAX_DISPLAY_SIZE;
        }
        return size;
    }

    /**
     * 把 3D 坐标投影到天空盒角度（文档 13.1：直接在天空盒对应角度显示）。
     *
     * @return 长度 2 的数组：{yaw, pitch}，单位度
     */
    public static float[] projectToSkyAngle(double dx, double dy, double dz) {
        final double horiz = Math.sqrt(dx * dx + dz * dz);
        final float yaw = (float) Math.toDegrees(Math.atan2(dz, dx));
        final float pitch = (float) Math.toDegrees(Math.atan2(dy, horiz));
        return new float[] { yaw, pitch };
    }

    /* ------------------------------------------------------------------
     *  8.3 / 7.1 恒星维度伤害：Y <= 10 时，伤害 = 50 - 5y，每 0.5 秒一次
     * ------------------------------------------------------------------ */

    /** 返回 int 伤害值；Y &gt; 10 返回 0。 */
    public static int starDamage(int y) {
        if (y > Constants.STAR_DAMAGE_MAX_Y) {
            return 0;
        }
        return 50 - 5 * y;
    }

    /** 该 Y 是否处于恒星伤害区。 */
    public static boolean inStarDamageZone(int y) {
        return starDamage(y) > 0;
    }

    /** 是否到了下一次伤害的时间（文档 8.3：每 0.5 秒）。 */
    public static boolean shouldDamageThisTick(long worldTime) {
        return worldTime % Constants.STAR_DAMAGE_INTERVAL_TICKS == 0L;
    }
}
