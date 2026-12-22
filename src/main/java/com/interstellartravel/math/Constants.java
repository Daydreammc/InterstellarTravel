package com.interstellartravel.math;

/** 游戏物理参数。加载配置前先恢复默认值，数学模块不依赖 Forge。 */
public final class Constants {

    private Constants() {}

    // 单位体系
    /** 1 Au = 1024 au。 */
    public static final double SUB_UNITS_PER_ASTRONOMICAL_UNIT = 1024.0D;

    // 物理常量
    /** 引力范围系数：R = k * sqrt(M)。 */
    public static double gravityCoefficient = 1000.0D;
    public static final double DEFAULT_GRAVITY_COEFFICIENT = 1000.0D;

    public static double maxAcceleration = 1000.0D;
    public static final double DEFAULT_MAX_ACCELERATION = 1000.0D;

    /** 引力计算的比例系数。 */
    public static double gravitationalConstant = 1.0D;
    public static final double DEFAULT_GRAVITATIONAL_CONSTANT = 1.0D;

    // 地球常量
    public static final double EARTH_MASS = 32.0D;
    public static final double EARTH_RADIUS = 1.0D;
    /** 地球表面重力，block/s²。等于 M / R² = 32 / 1 = 32。 */
    public static final double EARTH_SURFACE_GRAVITY = 32.0D;

    // 推进器常量
    public static double thrusterDefaultMaxThrust = 4000.0D;
    public static double thrusterFuelEfficiency = 10_000_000.0D;
    public static double thrusterBaseVelocity = 2.56D;
    public static final double[] tierThrustMultipliers = {1, 4, 16, 64, 256};
    public static final double[] tierEfficiencyMultipliers = {1, 1, 1, 1, 1};
    public static final double[] tierSpeedLimits = {2.56, 10.24, 40.96, 163.84, 655.36};
    public static boolean thrusterT5Unlimited = true;

    public static double rotationalAngularEfficiency = 0.001D;
    public static double rotationalFuelConsumptionRate = 1.0D;
    public static double rotationalMaxAngularSpeed = 0.01D;

    public static double hallThrustCoefficient = 1000.0D;
    /** 0 或负值表示无上限。 */
    public static long hallThrusterDefaultMaxRF = 0L;

    /** 推进器数量上限的除数：max(1, M / 1000)。 */
    public static double thrusterCountMassDivisor = 1_000.0D;

    // 燃料常量
    public static double fuelBurnRate = 0.01D;
    public static int fuelTankCapacityMb = 32_000;
    public static long fuelDefaultMax = 1000L;
    public static double fuelDefaultDensity = 0.001D;

    // 火箭常量
    public static double rocketGravityLoadMultiplier = 1.0D;
    public static double rocketPressureLoadMultiplier = 1.0D;
    public static double engineMass = 20.0D, boosterMass = 10.0D;
    public static double engineEnergyPerImpulse = 0.01D, boosterEnergyPerImpulse = 0.01D;
    public static double rocketFuelEnergyPerMb = 1.0D;
    public static double rocketEnginePower = 100000.0D;
    public static double rocketBoosterPower = 50000.0D;
    public static double rocketAscendAcceleration = 1.0D;
    public static double rocketDescendAcceleration = 1.0D;
    public static int rocketOrbitHeight = 256;

    // 爆炸常量
    public static double explosionPowerScale = 0.001D;
    public static double explosionMassGrowthPerTonne = 0.0001D;

    // 导航常量
    public static int navigationMaxSecondsInSystem = 1000;
    public static int navigationMaxSecondsDeepSpace = 3000;
    public static boolean starChartEnabled = true;
    public static boolean starChartRequired = true;
    public static boolean starChartAllowNearestPlanet = true;

    // 小行星群 / 星云常量
    public static double nebulaDetectionPointInterval = 20.0D;
    public static double nebulaArrivalRadius = 20.0D;
    public static double nebulaParkingOrbitExtra = 5.0D;
    public static double nebulaTransparency = 0.75D;

    // 星球解锁常量
    public static boolean planetLockHiddenWhenLocked = true;
    public static boolean planetLockAllowManualMark = true;
    public static boolean planetLockCrashOnLanding = true;
    public static double planetLockCrashExplosionMultiplier = 1.0D;

    // 重力发生器常量
    public static double gravityGeneratorDefaultGravity = 1.0D;
    public static int gravityGeneratorRange = 33;
    public static boolean gravityGeneratorEnabled = true;

    // 飞船判定常量
    public static int shipDetectionMaxBlocksPerSecond = 10_000;
    public static boolean shipDetectionAdjustable = true;
    public static int shipDetectionMinRange = 100;
    public static int shipDetectionMaxRange = 100_000;

    // 渲染常量
    public static final float SIZE_CONSTANT = 150.0F;
    public static final float MIN_DISPLAY_SIZE = 0.5F;
    public static final float MAX_DISPLAY_SIZE = 200.0F;

    // 恒星维度
    /** 海平面 Y。 */
    public static final int STAR_SEA_LEVEL = 63;
    /** 伤害上限高度：Y <= 10 才受伤。 */
    public static final int STAR_DAMAGE_MAX_Y = 10;
    /** 伤害间隔（tick）。0.5 秒 = 10 tick。 */
    public static final int STAR_DAMAGE_INTERVAL_TICKS = 10;

    // 空间站维度
    public static final int SPACE_BUILD_MIN_Y = 0;
    public static final int SPACE_BUILD_MAX_Y = 576;

    // 自动停泊
    /** 自动停泊触发距离 = 2 倍星球半径。 */
    public static final double AUTO_DOCK_TRIGGER_RADIUS_FACTOR = 2.0D;
    /** 停泊轨道半径 = 15 倍星球半径。 */
    public static final double PARKING_ORBIT_RADIUS_FACTOR = 15.0D;

    /** 把全部常量恢复为出厂值（配置重载时调用）。 */
    public static void resetToDefaults() {
        gravityCoefficient = DEFAULT_GRAVITY_COEFFICIENT;
        maxAcceleration = DEFAULT_MAX_ACCELERATION;
        gravitationalConstant = DEFAULT_GRAVITATIONAL_CONSTANT;
        thrusterDefaultMaxThrust = 4000.0D;
        thrusterFuelEfficiency = 10_000_000.0D;
        thrusterBaseVelocity = 2.56D;
        for (int i = 0; i < tierThrustMultipliers.length; i++) {
            tierThrustMultipliers[i] = Math.pow(4, i);
            tierEfficiencyMultipliers[i] = 1;
            tierSpeedLimits[i] = thrusterBaseVelocity * tierThrustMultipliers[i];
        }
        thrusterT5Unlimited = true;
        rotationalAngularEfficiency = 0.001D;
        rotationalFuelConsumptionRate = 1.0D;
        rotationalMaxAngularSpeed = 0.01D;
        hallThrustCoefficient = 1000.0D;
        hallThrusterDefaultMaxRF = 0L;
        thrusterCountMassDivisor = 1_000.0D;
        fuelBurnRate = 0.01D;
        fuelTankCapacityMb = 32_000;
        fuelDefaultMax = 1000L;
        fuelDefaultDensity = 0.001D;
        rocketGravityLoadMultiplier = 1.0D;
        rocketPressureLoadMultiplier = 1.0D;
        engineMass = 20.0D;
        boosterMass = 10.0D;
        engineEnergyPerImpulse = boosterEnergyPerImpulse = 0.01D;
        rocketFuelEnergyPerMb = 1.0D;
        rocketEnginePower = 100000.0D;
        rocketBoosterPower = 50000.0D;
        rocketAscendAcceleration = 1.0D;
        rocketDescendAcceleration = 1.0D;
        rocketOrbitHeight = 256;
        explosionPowerScale = 0.001D;
        explosionMassGrowthPerTonne = 0.0001D;
        navigationMaxSecondsInSystem = 1000;
        navigationMaxSecondsDeepSpace = 3000;
        starChartEnabled = true;
        starChartRequired = true;
        starChartAllowNearestPlanet = true;
        nebulaDetectionPointInterval = 20.0D;
        nebulaArrivalRadius = 20.0D;
        nebulaParkingOrbitExtra = 5.0D;
        nebulaTransparency = 0.75D;
        planetLockHiddenWhenLocked = true;
        planetLockAllowManualMark = true;
        planetLockCrashOnLanding = true;
        planetLockCrashExplosionMultiplier = 1.0D;
        gravityGeneratorDefaultGravity = 1.0D;
        gravityGeneratorRange = 33;
        gravityGeneratorEnabled = true;
        shipDetectionMaxBlocksPerSecond = 10_000;
        shipDetectionAdjustable = true;
        shipDetectionMinRange = 100;
        shipDetectionMaxRange = 100_000;
    }
}
