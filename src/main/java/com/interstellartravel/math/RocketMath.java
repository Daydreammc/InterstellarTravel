package com.interstellartravel.math;

/**
 * 火箭物理（设定文档 6.4 ~ 6.11、12.5 与判定逻辑 4.x）。
 *
 * <p>所有速度都是<b>相对起飞星球</b>的速度（文档 12.1 / 12.5）。</p>
 */
public final class RocketMath {

    private RocketMath() {}

    /** 1 tick = 1/20 秒。 */
    public static final double TICK_SECONDS = 1.0D / 20.0D;

    /* ------------------------------------------------------------------
     *  6.4 / 4.1 起飞判定
     * ------------------------------------------------------------------ */

    /**
     * 文档 4.1 / 12.5：{@code M × 星球重力加速度 < 火箭发动机推力}。
     *
     * <p>注意这里只用<b>发动机</b>推力，不含助推器（与文档 6.4 一致）。</p>
     */
    public static boolean canLiftOff(double mass, double surfaceGravity, double engineThrust) {
        return mass * surfaceGravity < engineThrust;
    }

    /**
     * 文档「十二、判定逻辑总结表」：起飞还需要「不损坏 + 处于星球表面或停泊在停泊轨道」。
     */
    public static boolean canLiftOff(boolean damaged, boolean onSurfaceOrParked,
                                     double mass, double surfaceGravity, double engineThrust) {
        return !damaged && onSurfaceOrParked && canLiftOff(mass, surfaceGravity, engineThrust);
    }

    /* ------------------------------------------------------------------
     *  6.5 上升数值积分（每 1 tick）
     * ------------------------------------------------------------------ */

    /**
     * 执行一个 tick 的数值积分，直接修改传入的 {@link RocketState}。
     *
     * <pre>
     * 1. M = M_body + ρ × F
     * 2. T = Σ(发动机) + Σ(助推器)
     * 3. g = M_planet / (R + h)²
     * 4. a = (T - M × g) / M
     * 5. v += a × dt
     * 6. h += v × dt
     * 7. F -= T × dt / E
     * 8. 逐级分离检查
     * 9. 到达停泊轨道检查
     * </pre>
     */
    public static void step(RocketState s, double dt) {
        s.stageSeparated = false;
        s.reachedOrbit = false;

        // 1. 当前质量
        final double mass = s.currentMass();
        // 2. 当前推力
        final double thrust = s.currentThrust();
        // 3. 当前重力加速度
        final double gravity = s.currentGravity();
        // 4. 加速度 a = (T - M × g) / M
        final double acceleration = MassMath.netAcceleration(thrust, mass * gravity, mass);
        // 5. 速度
        s.velocity += acceleration * dt;
        // 6. 高度
        s.height += s.velocity * dt;
        // 7. 燃料消耗 F -= T × dt / E
        if (s.fuelEfficiency > 0.0D && thrust > 0.0D) {
            s.fuelMb -= thrust * dt / s.fuelEfficiency;
            if (s.fuelMb <= 0.0D) {
                s.fuelMb = 0.0D;
                s.outOfFuel = true;
            }
        }
        // 8. 逐级分离检查
        if (shouldSeparate(s)) {
            separateStage(s);
        }
        // 9. 轨道模拟的位置和速度使用 au 与 au/s。
        double orbitHeight = OrbitMath.parkingOrbitRadiusForBody(s.planetRadius) - s.planetRadius;
        s.reachedOrbit = s.height >= orbitHeight
                && OrbitMath.reachedParkingOrbit(s.velocity,
                        s.planetMass, s.planetRadius);
    }

    /** 连续模拟 n 个 tick。 */
    public static void step(RocketState s, int ticks) {
        for (int i = 0; i < ticks; i++) {
            step(s, TICK_SECONDS);
        }
    }

    /**
     * 文档 4.4 / 6.10 逐级分离判定：任意一层推进器下方的燃料全部消耗。
     *
     * <p>本实现把「该层燃料」简化为「当前级燃料池」：燃料池见底即抛弃一级。</p>
     */
    public static boolean shouldSeparate(RocketState s) {
        return s.outOfFuel && s.stagesRemaining > 1;
    }

    /** 执行逐级分离：清除该层箭体（质量），保留发动机（推力不变）。 */
    public static void separateStage(RocketState s) {
        if (s.stagesRemaining <= 1) {
            return;
        }
        final double stageMass = s.bodyMass * 0.5D; // 每级结构质量的粗估，可在配置中细分
        s.bodyMass = Math.max(0.0D, s.bodyMass - stageMass);
        s.stagesRemaining--;
        s.jettisonedMass = 0.0D;
        s.stageSeparated = true;
        s.outOfFuel = false; // 下一级燃料由调用方在切换部件时回填
    }

    /* ------------------------------------------------------------------
     *  4.5 / 4.4 火箭损坏判定
     *      外壳强度 < 质量 × 星球重力 × gravityLoadMultiplier  或  外壳强度 < 气压值 × pressureLoadMultiplier
     * ------------------------------------------------------------------ */

    public static boolean isDamaged(double shellStrength, double mass, double gravity,
                                    double pressure) {
        return isDamaged(shellStrength, mass, gravity, pressure,
                         Constants.rocketGravityLoadMultiplier, Constants.rocketPressureLoadMultiplier);
    }

    public static boolean isDamaged(double shellStrength, double mass, double gravity,
                                    double pressure, double gravityLoadMultiplier, double pressureLoadMultiplier) {
        final double mechanical = mass * gravity * gravityLoadMultiplier;
        final double atmospheric = pressure * pressureLoadMultiplier;
        return shellStrength < mechanical || shellStrength < atmospheric;
    }

    /* ------------------------------------------------------------------
     *  6.6 到达停泊轨道 / 失败爆炸
     * ------------------------------------------------------------------ */

    /** 6.6：成功则传送至太空维度，失败则在起飞位置爆炸。 */
    public enum OrbitOutcome { REACHED_SPACE, EXPLODE_AT_LAUNCH }

    public static OrbitOutcome evaluateOrbitArrival(double relativeSpeed, double planetMass,
                                                    double planetRadius) {
        return OrbitMath.reachedParkingOrbit(relativeSpeed, planetMass, planetRadius)
                ? OrbitOutcome.REACHED_SPACE
                : OrbitOutcome.EXPLODE_AT_LAUNCH;
    }

    /* ------------------------------------------------------------------
     *  6.7 降落：匀加速直线运动（1 block/s²）
     * ------------------------------------------------------------------ */

    /** 降落耗时（秒）：d = ½at² -> t = sqrt(2d/a)。 */
    public static double descentTime(double startHeight, double targetHeight) {
        final double distance = Math.max(0.0D, startHeight - targetHeight);
        final double a = Constants.rocketDescendAcceleration;
        return a <= 0.0D ? 0.0D : Math.sqrt(2.0D * distance / a);
    }

    /** 落地速度（block/s）：v = sqrt(2ad)。 */
    public static double descentImpactSpeed(double startHeight, double targetHeight) {
        final double distance = Math.max(0.0D, startHeight - targetHeight);
        return Math.sqrt(2.0D * Constants.rocketDescendAcceleration * distance);
    }

    /** 降落过程中某时刻的高度：h(t) = h0 - ½at²。 */
    public static double descentHeightAt(double startHeight, double seconds) {
        final double a = Constants.rocketDescendAcceleration;
        return startHeight - 0.5D * a * seconds * seconds;
    }

    /* ------------------------------------------------------------------
     *  6.3 装配规则
     *      总长度：箭体数量 = 燃料箱数量 + 发动机数量
     * ------------------------------------------------------------------ */

    /** 装配是否合法。 */
    public static boolean isValidAssembly(int bodyCount, int tankCount, int engineCount,
                                          int boosterCount) {
        if (bodyCount <= 0 || engineCount <= 0) {
            return false;
        }
        if (boosterCount < 0 || boosterCount > 4) {
            return false;
        }
        return bodyCount == tankCount + engineCount;
    }

    /* ------------------------------------------------------------------
     *  6.9 坠毁位置
     * ------------------------------------------------------------------ */

    /** 未解锁星球着陆的坠毁坐标：X=0, Z=0, Y=地表。 */
    public static final int CRASH_X = 0;
    public static final int CRASH_Z = 0;

    /* ------------------------------------------------------------------
     *  6.11 着陆判定
     * ------------------------------------------------------------------ */

    public enum LandingTarget { SHIP_PLATFORM, STATION_PLATFORM_ONLY, CREATE_NEW_STATION }

    /**
     * 文档 6.11：停泊轨道上有飞船 -> 用飞船的发射平台；
     * 否则有未成形的空间站 -> 降落到该空间站，只放发射平台；否则创建新空间站。
     */
    public static LandingTarget decideLanding(boolean shipPresent, boolean stationPresent) {
        if (shipPresent) {
            return LandingTarget.SHIP_PLATFORM;
        }
        return stationPresent ? LandingTarget.STATION_PLATFORM_ONLY : LandingTarget.CREATE_NEW_STATION;
    }

    /* ------------------------------------------------------------------
     *  6.12 空间站坐标 (100000n, 128, 0)
     * ------------------------------------------------------------------ */

    public static final int STATION_Y = 128;
    public static final int STATION_Z = 0;
    public static final int STATION_X_STEP = 100_000;

    public static int stationX(int index) {
        return STATION_X_STEP * index;
    }

    /* ------------------------------------------------------------------
     *  7.2 / 5.3 航行时间限制
     * ------------------------------------------------------------------ */

    /** 秒 -> 允许的航行时间上限。 */
    public static int navigationTimeLimit(boolean insideStarSystem) {
        return insideStarSystem
                ? Constants.navigationMaxSecondsInSystem
                : Constants.navigationMaxSecondsDeepSpace;
    }

    /** 给定距离与巡航速度，航行需要多少秒。 */
    public static double navigationSeconds(double distance, double speed) {
        return speed <= 0.0D ? Double.POSITIVE_INFINITY : distance / speed;
    }

    /** 是否超时。 */
    public static boolean isNavigationTimedOut(double distance, double speed, boolean insideStarSystem) {
        return navigationSeconds(distance, speed) > navigationTimeLimit(insideStarSystem);
    }
}
