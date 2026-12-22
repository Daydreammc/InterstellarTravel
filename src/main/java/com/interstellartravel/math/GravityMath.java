package com.interstellartravel.math;

/**
 * 重力与引力计算（设定文档 3.3 / 3.4 / 12.4 / 11.2）。
 */
public final class GravityMath {

    private GravityMath() {}

    /* ------------------------------------------------------------------
     *  3.3 星球表面重力：g = M / R²，不乘任何常数
     * ------------------------------------------------------------------ */

    /**
     * 星球表面重力加速度。
     *
     * @param mass   星球质量（地球质量倍数）
     * @param radius 星球半径（au，1 au = 1 地球半径）
     * @return 表面重力加速度
     */
    public static double surfaceGravity(double mass, double radius) {
        if (radius <= 0.0D) {
            throw new IllegalArgumentException("radius must be > 0, got " + radius);
        }
        return mass / (radius * radius);
    }

    /** 距离星球中心 r（au）处的重力加速度：g = M / r²。 */
    public static double gravityAtRadius(double mass, double radiusFromCenter) {
        if (radiusFromCenter <= 0.0D) {
            return 0.0D;
        }
        return mass / (radiusFromCenter * radiusFromCenter);
    }


    /* ------------------------------------------------------------------
     *  3.4 引力范围：R = gravityCoefficient * sqrt(M)
     * ------------------------------------------------------------------ */

    /** 引力范围半径（au）。M &lt;= 0（小行星群 / 星云）时返回 0。 */
    public static double gravityRange(double mass) {
        if (mass <= 0.0D) {
            return 0.0D;
        }
        return Constants.gravityCoefficient * Math.sqrt(mass);
    }

    /** 目标是否落在该天体的引力范围内。 */
    public static boolean inGravityRange(double distance, double mass) {
        return distance <= gravityRange(mass);
    }

    /* ------------------------------------------------------------------
     *  12.4 引力公式：F = (m1 * m2) / r²，约束 r >= radius1 + radius2
     * ------------------------------------------------------------------ */

    /** 万有引力大小。距离过近（碰撞）时返回 0。 */
    public static double gravitationalForce(double m1, double m2, double r,
                                            double radius1, double radius2) {
        if (r < radius1 + radius2 || r <= 0.0D) {
            return 0.0D;
        }
        return Constants.gravitationalConstant * (m1 * m2) / (r * r);
    }

    /** 引力加速度（天体对单位质量物体的作用），a = M / r²。 */
    public static double gravitationalAcceleration(double centralMass, double r) {
        if (r <= 0.0D) {
            return 0.0D;
        }
        return Constants.gravitationalConstant * centralMass / (r * r);
    }

    /* ------------------------------------------------------------------
     *  11.2 / 12.4 引力判定
     * ------------------------------------------------------------------ */

    /**
     * 文档 11.2 的引力判定：
     * 距离 &gt; 引力范围 -> 不算；距离 &lt; r1 + r2 -> 不算（碰撞）；否则计算。
     */
    public static boolean shouldApplyGravity(double distance, double centralMass,
                                             double radius1, double radius2) {
        if (distance > gravityRange(centralMass)) {
            return false;
        }
        return distance >= radius1 + radius2;
    }

    /** 是否发生碰撞（距离小于两者半径和）。 */
    public static boolean isColliding(double distance, double radius1, double radius2) {
        return distance < radius1 + radius2;
    }
}
