package com.interstellartravel.math;

/**
 * 火箭飞行状态（设定文档 6.5）。纯数据对象，不含任何 Minecraft 类型，
 * 便于在游戏外做数值验证。
 */
public final class RocketState {

    /* ---- 常量输入（构建后不变） ---- */
    /** 箭体 + 载荷 + 外壳的结构质量，t。 */
    public double bodyMass;
    /** 燃料密度，t/mB。 */
    public double fuelDensity;
    /** 星球质量（地球质量倍数）。 */
    public double planetMass;
    /** 星球半径，au。 */
    public double planetRadius;
    /** 发动机总推力。 */
    public double engineThrust;
    /** 助推器总推力。 */
    public double boosterThrust;
    /** 燃料效率 E（文档 6.5 第 7 步的分母）。 */
    public double fuelEfficiency = Constants.thrusterFuelEfficiency;

    /* ---- 每 tick 变化的状态 ---- */
    /** 当前燃料，mB。 */
    public double fuelMb;
    /** 当前速度（相对起飞星球），au/s，向上为正。 */
    public double velocity;
    /** 轨道模拟中距地表的径向高度，au。 */
    public double height;

    /* ---- 逐级分离 ---- */
    /** 尚未抛弃的级数。 */
    public int stagesRemaining = 1;
    /** 已抛弃的总质量，t。 */
    public double jettisonedMass;

    /* ---- 事件标记（由 step 写入，由调用方读取） ---- */
    public boolean outOfFuel;
    public boolean stageSeparated;
    public boolean reachedOrbit;
    public boolean crashed;

    public RocketState() {}

    public RocketState(double bodyMass, double fuelDensity, double planetMass,
                       double planetRadius, double engineThrust, double boosterThrust,
                       double fuelMb) {
        this.bodyMass = bodyMass;
        this.fuelDensity = fuelDensity;
        this.planetMass = planetMass;
        this.planetRadius = planetRadius;
        this.engineThrust = engineThrust;
        this.boosterThrust = boosterThrust;
        this.fuelMb = fuelMb;
    }

    /** 当前总质量 M = M_body + ρ × F。 */
    public double currentMass() {
        return MassMath.totalMass(bodyMass - jettisonedMass, (long) Math.max(0.0D, fuelMb), fuelDensity);
    }

    /** 当前总推力 T = Σ(发动机) + Σ(助推器)。 */
    public double currentThrust() {
        return outOfFuel ? 0.0D : engineThrust + boosterThrust;
    }

    /** 当前高度处的重力加速度 g = M_planet / (R + h)²。 */
    public double currentGravity() {
        return GravityMath.gravityAtRadius(planetMass, planetRadius + height);
    }

    public RocketState copy() {
        final RocketState s = new RocketState();
        s.bodyMass = bodyMass;
        s.fuelDensity = fuelDensity;
        s.planetMass = planetMass;
        s.planetRadius = planetRadius;
        s.engineThrust = engineThrust;
        s.boosterThrust = boosterThrust;
        s.fuelEfficiency = fuelEfficiency;
        s.fuelMb = fuelMb;
        s.velocity = velocity;
        s.height = height;
        s.stagesRemaining = stagesRemaining;
        s.jettisonedMass = jettisonedMass;
        s.outOfFuel = outOfFuel;
        s.stageSeparated = stageSeparated;
        s.reachedOrbit = reachedOrbit;
        s.crashed = crashed;
        return s;
    }
}
