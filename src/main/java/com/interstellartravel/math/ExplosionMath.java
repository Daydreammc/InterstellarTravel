package com.interstellartravel.math;

/** 按质量（t）换算爆炸威力。 */
public final class ExplosionMath {

    private ExplosionMath() {}

    /** powerScale 调整整体威力，massGrowthPerTonne 控制大质量下的额外增幅。 */
    public static double explosionPower(double mass, double powerScale, double massGrowthPerTonne) {
        if (mass <= 0.0D) {
            return 0.0D;
        }
        return powerScale * Math.sqrt(mass) * (1.0D + massGrowthPerTonne * mass);
    }

    /** 使用配置中的威力倍率和每吨增长系数。 */
    public static double explosionPower(double mass) {
        return explosionPower(mass, Constants.explosionPowerScale, Constants.explosionMassGrowthPerTonne);
    }

    /** 未解锁星球着陆坠毁时的爆炸威力（planetLock.crashExplosionMultiplier）。 */
    public static double crashExplosionPower(double mass) {
        return explosionPower(mass) * Constants.planetLockCrashExplosionMultiplier;
    }
}
