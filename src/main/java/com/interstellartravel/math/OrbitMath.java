package com.interstellartravel.math;

import com.interstellartravel.math.Constants;

/**
 * 天体轨道与停泊轨道计算（设定文档 4.8 / 4.9 / 6.6 / 11.2 / 12.2 / 12.5）。
 *
 * <p>轨道一律为椭圆，中心天体位于椭圆焦点。</p>
 */
public final class OrbitMath {

    private OrbitMath() {}

    /* ------------------------------------------------------------------
     *  引力参数 μ = G * M
     * ------------------------------------------------------------------ */

    /** 引力参数 {@code μ = G * M}。 */
    public static double mu(double centralMass) {
        return Constants.gravitationalConstant * centralMass;
    }

    /* ------------------------------------------------------------------
     *  12.2 活力公式 v² = μ * (2/r - 1/a)
     * ------------------------------------------------------------------ */

    /** 活力公式：轨道上距中心 r、半长轴 a 处的瞬时速度。 */
    public static double visVivaSpeed(double mu, double r, double semiMajorAxis) {
        final double v2 = visVivaSpeedSquared(mu, r, semiMajorAxis);
        return v2 <= 0.0D ? 0.0D : Math.sqrt(v2);
    }

    /** 活力公式的平方形式。 */
    public static double visVivaSpeedSquared(double mu, double r, double semiMajorAxis) {
        if (r <= 0.0D || semiMajorAxis <= 0.0D) {
            return 0.0D;
        }
        return mu * (2.0D / r - 1.0D / semiMajorAxis);
    }

    /** 圆轨道速度 {@code v = sqrt(μ / r)}。 */
    public static double circularSpeed(double mu, double r) {
        if (r <= 0.0D) {
            return 0.0D;
        }
        return Math.sqrt(mu / r);
    }

    /** 逃逸速度 {@code v = sqrt(2μ / r)}。 */
    public static double escapeSpeed(double mu, double r) {
        return r <= 0.0D ? 0.0D : Math.sqrt(2.0D * mu / r);
    }

    /* ------------------------------------------------------------------
     *  椭圆几何
     * ------------------------------------------------------------------ */

    /** 半短轴 b = sqrt(a² - c²)。 */
    public static double semiMinorAxis(double semiMajorAxis, double focalDistance) {
        final double b2 = semiMajorAxis * semiMajorAxis - focalDistance * focalDistance;
        return b2 <= 0.0D ? 0.0D : Math.sqrt(b2);
    }

    /** 离心率 e = c / a。 */
    public static double eccentricity(double semiMajorAxis, double focalDistance) {
        return semiMajorAxis <= 0.0D ? 0.0D : focalDistance / semiMajorAxis;
    }

    /** 近心点距离 r_p = a - c。 */
    public static double periapsis(double semiMajorAxis, double focalDistance) {
        return semiMajorAxis - focalDistance;
    }

    /** 远心点距离 r_a = a + c。 */
    public static double apoapsis(double semiMajorAxis, double focalDistance) {
        return semiMajorAxis + focalDistance;
    }

    /** 平近点角速度 n = sqrt(μ / a³)。 */
    public static double meanMotion(double mu, double semiMajorAxis) {
        if (semiMajorAxis <= 0.0D) {
            return 0.0D;
        }
        return Math.sqrt(mu / (semiMajorAxis * semiMajorAxis * semiMajorAxis));
    }

    /** 轨道周期 {@code T = 2π * sqrt(a³ / μ)}。 */
    public static double orbitalPeriod(double mu, double semiMajorAxis) {
        if (mu <= 0.0D || semiMajorAxis <= 0.0D) {
            return Double.POSITIVE_INFINITY;
        }
        return 2.0D * Math.PI * Math.sqrt(Math.pow(semiMajorAxis, 3) / mu);
    }

    /**
     * 开普勒方程 {@code M = E - e * sin(E)} 的牛顿迭代解。
     *
     * @param meanAnomaly 平近点角（弧度）
     * @param eccentricity 离心率，0 &lt;= e &lt; 1
     */
    public static double solveKepler(double meanAnomaly, double eccentricity) {
        return solveKepler(meanAnomaly, eccentricity, 1.0E-10D, 64);
    }

    public static double solveKepler(double meanAnomaly, double eccentricity,
                                     double tolerance, int maxIterations) {
        double e = Math.max(0.0D, Math.min(eccentricity, 0.999D));
        double m = meanAnomaly;
        // 归一化到 [-π, π]
        m = m - 2.0D * Math.PI * Math.floor((m + Math.PI) / (2.0D * Math.PI));
        double eccentricAnomaly = e < 0.8D ? m : Math.PI;
        for (int i = 0; i < maxIterations; i++) {
            final double f = eccentricAnomaly - e * Math.sin(eccentricAnomaly) - m;
            final double fp = 1.0D - e * Math.cos(eccentricAnomaly);
            if (Math.abs(fp) < 1.0E-14D) {
                break;
            }
            final double delta = f / fp;
            eccentricAnomaly -= delta;
            if (Math.abs(delta) < tolerance) {
                break;
            }
        }
        return eccentricAnomaly;
    }

    /** 由偏近点角求真近点角 ν。 */
    public static double trueAnomaly(double eccentricAnomaly, double eccentricity) {
        final double cosE = Math.cos(eccentricAnomaly);
        final double sinE = Math.sin(eccentricAnomaly);
        final double v = Math.atan2(Math.sqrt(1.0D - eccentricity * eccentricity) * sinE,
                                    cosE - eccentricity);
        return v;
    }

    /** 由真近点角求轨道半径 {@code r = a(1 - e²) / (1 + e cos ν)}。 */
    public static double radiusAtTrueAnomaly(double semiMajorAxis, double eccentricity,
                                             double trueAnomaly) {
        final double p = semiMajorAxis * (1.0D - eccentricity * eccentricity);
        return p / (1.0D + eccentricity * Math.cos(trueAnomaly));
    }

    /* ------------------------------------------------------------------
     *  4.8 停泊轨道
     * ------------------------------------------------------------------ */

    /** 行星 / 卫星：停泊轨道 = 15 × 星球半径（au）。 */
    public static double parkingOrbitRadiusForBody(double radius) {
        return Constants.PARKING_ORBIT_RADIUS_FACTOR * radius;
    }

    /** 小行星群：停泊轨道 = 距离环 + 5（Au）。 */
    public static double parkingOrbitRadiusForAsteroidField(double beltRadius) {
        return beltRadius + Constants.nebulaParkingOrbitExtra;
    }

    /** 星云：停泊轨道 = 距离球面 + 5（Au）。 */
    public static double parkingOrbitRadiusForNebula(double nebulaRadius) {
        return nebulaRadius + Constants.nebulaParkingOrbitExtra;
    }

    /* ------------------------------------------------------------------
     *  4.9 / 11.3 自动停泊
     * ------------------------------------------------------------------ */

    /** 自动停泊触发距离 = 2 × 星球半径（au）。 */
    public static double autoDockTriggerDistance(double radius) {
        return Constants.AUTO_DOCK_TRIGGER_RADIUS_FACTOR * radius;
    }

    /** 11.3 停泊判定：距离 &lt;= 2R 且按住停泊键。 */
    public static boolean canAutoDock(double distanceToCenter, double radius, boolean dockKeyHeld) {
        return dockKeyHeld && distanceToCenter <= autoDockTriggerDistance(radius);
    }

    /* ------------------------------------------------------------------
     *  6.6 / 12.5 火箭入轨速度（相对起飞星球，au/s）
     * ------------------------------------------------------------------ */

    public static double requiredOrbitSpeed(double planetMass, double planetRadius) {
        return circularSpeed(planetMass, parkingOrbitRadiusForBody(planetRadius));
    }

    /** 直接比较速度，避免临界值开方后再平方产生舍入误差。 */
    public static boolean reachedParkingOrbit(double relativeSpeed, double planetMass, double planetRadius) {
        if (!(planetMass > 0 && planetRadius > 0) || !Double.isFinite(planetMass)
                || !Double.isFinite(planetRadius) || !Double.isFinite(relativeSpeed)) return false;
        double required = requiredOrbitSpeed(planetMass, planetRadius);
        return required > 0 && relativeSpeed >= required;
    }

    /* ------------------------------------------------------------------
     *  12.4 空间分区：只计算飞船附近天体
     * ------------------------------------------------------------------ */

    /** 两点距离。 */
    public static double distance(double x1, double y1, double z1,
                                  double x2, double y2, double z2) {
        final double dx = x1 - x2;
        final double dy = y1 - y2;
        final double dz = z1 - z2;
        return Math.sqrt(dx * dx + dy * dy + dz * dz);
    }
}
