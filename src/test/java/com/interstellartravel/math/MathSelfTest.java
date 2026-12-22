package com.interstellartravel.math;

import java.util.ArrayList;
import java.util.List;

/**
 * math 包的自检程序（不依赖 JUnit / Forge，可直接 java 运行）。
 *
 * <pre>
 * 编译并运行：
 *   javac -d out src/main/java/com/interstellartravel/math/*.java src/test/java/com/interstellartravel/math/MathSelfTest.java
 *   java -cp out com.interstellartravel.math.MathSelfTest
 * </pre>
 */
public final class MathSelfTest {

    private static final List<String> FAILURES = new ArrayList<>();
    private static int checks = 0;

    public static void main(String[] args) {
        Constants.resetToDefaults();
        UnitConverterTests();
        gravityTests();
        orbitTests();
        thrusterTests();
        massAndFuelTests();
        rocketTests();
        renderAndDamageTests();

        System.out.println("----------------------------------------");
        System.out.println("检查项: " + checks + "，失败: " + FAILURES.size());
        if (!FAILURES.isEmpty()) {
            FAILURES.forEach(f -> System.out.println("  [FAIL] " + f));
            System.exit(1);
        }
        System.out.println("全部通过。");
    }

    /* ------------------------------------------------------------------ */

    private static void UnitConverterTests() {
        eq("1 Au = 1024 au", 1024.0D, UnitConverter.auToSub(1.0D), 1.0E-9D);
        eq("1024 au = 1 Au", 1.0D, UnitConverter.subToAu(1024.0D), 1.0E-9D);
    }

    private static void gravityTests() {
        // 3.3 g = M / R²；地球 M=32 R=1 -> 32
        eq("地球表面重力 32", 32.0D, GravityMath.surfaceGravity(32.0D, 1.0D), 1.0E-9D);
        // R 翻倍 -> g = 1/4
        eq("R=2 时 g=8", 8.0D, GravityMath.surfaceGravity(32.0D, 2.0D), 1.0E-9D);
        // 3.4 引力范围 = 1000*sqrt(M)
        eq("M=32 引力范围", 1000.0D * Math.sqrt(32.0D), GravityMath.gravityRange(32.0D), 1.0E-9D);
        eq("M=0 引力范围 0", 0.0D, GravityMath.gravityRange(0.0D), 1.0E-9D);
        // 12.4 F = m1*m2/r²
        eq("引力 F", (10.0D * 20.0D) / (5.0D * 5.0D),
           GravityMath.gravitationalForce(10.0D, 20.0D, 5.0D, 1.0D, 1.0D), 1.0E-9D);
        // 碰撞 -> 0
        eq("碰撞不算引力", 0.0D,
           GravityMath.gravitationalForce(10.0D, 20.0D, 1.5D, 1.0D, 1.0D), 1.0E-9D);
        // 11.2 判定（M=32 时引力范围 = 1000*sqrt(32) ≈ 5656.85）
        isTrue("距离>引力范围 不计算", !GravityMath.shouldApplyGravity(6000.0D, 32.0D, 1.0D, 1.0D));
        isTrue("距离<半径和 不计算", !GravityMath.shouldApplyGravity(1.5D, 32.0D, 1.0D, 1.0D));
        isTrue("正常区间 计算", GravityMath.shouldApplyGravity(5.0D, 32.0D, 1.0D, 1.0D));
        // 6.5 第 3 步：高度 0 时与表面重力一致
        isTrue("轨道半径增大时引力减小", GravityMath.gravityAtRadius(32.0D, 2.0D) < 32.0D);
    }

    private static void orbitTests() {
        final double mu = OrbitMath.mu(32.0D); // G = 1
        eq("mu = M", 32.0D, mu, 1.0E-9D);
        // 4.8 停泊轨道 = 15R
        eq("停泊轨道 15R", 15.0D, OrbitMath.parkingOrbitRadiusForBody(1.0D), 1.0E-9D);
        eq("小行星群停泊 = 环+5", 105.0D, OrbitMath.parkingOrbitRadiusForAsteroidField(100.0D), 1.0E-9D);
        eq("星云停泊 = 球面+5", 25.0D, OrbitMath.parkingOrbitRadiusForNebula(20.0D), 1.0E-9D);
        // 4.9 自动停泊触发 2R
        eq("自动停泊触发 2R", 2.0D, OrbitMath.autoDockTriggerDistance(1.0D), 1.0E-9D);
        // 6.6 相对速度 >= sqrt(M/(15R))
        final double need = OrbitMath.requiredOrbitSpeed(32.0D, 1.0D);
        eq("所需速度 sqrt(32/15)", Math.sqrt(32.0D / 15.0D), need, 1.0E-9D);
        isTrue("刚好达标", OrbitMath.reachedParkingOrbit(need, 32.0D, 1.0D));
        isTrue("差一点不达标", !OrbitMath.reachedParkingOrbit(need - 0.01D, 32.0D, 1.0D));
        isTrue("低于临界速度的相邻浮点数不能入轨", !OrbitMath.reachedParkingOrbit(Math.nextDown(need), 32, 1));
        isTrue("高于临界速度的相邻浮点数可以入轨", OrbitMath.reachedParkingOrbit(Math.nextUp(need), 32, 1));
        isTrue("下降速度不能入轨", !OrbitMath.reachedParkingOrbit(-2 * need, 32, 1));
        isTrue("无穷速度不能入轨", !OrbitMath.reachedParkingOrbit(Double.POSITIVE_INFINITY, 32, 1));
        isTrue("无效半径不能入轨", !OrbitMath.reachedParkingOrbit(need, 32, 0));
        // 圆轨道速度 = 活力公式 v(r=a)
        eq("圆轨道 = 活力公式(a=r)",
           OrbitMath.circularSpeed(mu, 3.0D),
           OrbitMath.visVivaSpeed(mu, 3.0D, 3.0D), 1.0E-9D);
        // 开普勒方程：圆轨道 e=0 -> E=M
        eq("开普勒 e=0", 0.5D, OrbitMath.solveKepler(0.5D, 0.0D), 1.0E-9D);
        // 椭圆：a=5,c=3 -> b=4, e=0.6, rp=2, ra=8
        eq("b=4", 4.0D, OrbitMath.semiMinorAxis(5.0D, 3.0D), 1.0E-9D);
        eq("e=0.6", 0.6D, OrbitMath.eccentricity(5.0D, 3.0D), 1.0E-9D);
        eq("近日点 2", 2.0D, OrbitMath.periapsis(5.0D, 3.0D), 1.0E-9D);
        eq("远日点 8", 8.0D, OrbitMath.apoapsis(5.0D, 3.0D), 1.0E-9D);
        // 开普勒方程数值校验：E - e sinE 应等于 M
        final double e = 0.6D, m = 1.1D;
        final double ecc = OrbitMath.solveKepler(m, e);
        eq("开普勒残差", m, ecc - e * Math.sin(ecc), 1.0E-8D);
        // 距离
        eq("3-4-5 距离", 5.0D, OrbitMath.distance(0, 0, 0, 3, 4, 0), 1.0E-9D);
    }

    private static void thrusterTests() {
        // 4.2 速度上限 = 2.56 * 4^n
        eq("T1 上限", 2.56D, ThrusterMath.tierSpeedLimit(0, false), 1.0E-12D);
        eq("T2 上限", 10.24D, ThrusterMath.tierSpeedLimit(1, false), 1.0E-12D);
        eq("T3 上限", 40.96D, ThrusterMath.tierSpeedLimit(2, false), 1.0E-12D);
        eq("T4 上限", 163.84D, ThrusterMath.tierSpeedLimit(3, false), 1.0E-12D);
        isTrue("T5 无限制", Double.isInfinite(ThrusterMath.tierSpeedLimit(4, true)));
        eq("关闭 T5 无限制后为 655.36",
           655.36D, ThrusterMath.tierSpeedLimit(4, false), 1.0E-12D);
        // 4.3 max(1, floor(M/1000))，质量单位 t
        eq("M=0 -> 1", 1, ThrusterMath.thrusterCountLimit(0.0D));
        eq("M=5000 t -> 5", 5, ThrusterMath.thrusterCountLimit(5_000.0D));
        eq("M=1900 t -> 1", 1, ThrusterMath.thrusterCountLimit(1_900.0D));
        eq("M=1000 t -> 1", 1, ThrusterMath.thrusterCountLimit(1_000.0D));
        isTrue("第 5 个超出上限不工作", !ThrusterMath.isThrusterActive(5, 5));
        isTrue("第 4 个工作", ThrusterMath.isThrusterActive(4, 5));
        // 4.4 霍尔
        eq("RF 消耗取 min", 100L, ThrusterMath.hallRfConsumption(100L, 5000L));
        eq("RF 不足取当前", 40L, ThrusterMath.hallRfConsumption(100L, 40L));
        eq("无上限取当前", 777L, ThrusterMath.hallRfConsumption(0L, 777L));
        eq("根号公式", 1000.0D * Math.sqrt(10000.0D),
           ThrusterMath.hallThrust(1000.0D, 10000.0D), 1.0E-6D);
        ThrusterMath.configureHallFormula(true, "thrustCoefficient * log10(RF)");
        eq("lg 公式", 1000.0D * 4.0D,
           ThrusterMath.hallThrust(1000.0D, 10000.0D), 1.0E-6D);
        eq("lg 反推", 10000.0D,
           ThrusterMath.hallRfForThrust(1000.0D, 4000.0D), 1.0E-6D);
        ThrusterMath.configureHallFormula(false, "");
        eq("根号反推", 16.0D,
           ThrusterMath.hallRfForThrust(1000.0D, 4000.0D), 1.0E-6D);
        // 4.5 旋转推进器
        isTrue("同轴且沿轴 -> 禁用",
               ThrusterMath.isRotationalThrusterDisabled(true, true));
        isTrue("同轴不沿轴 -> 允许",
               !ThrusterMath.isRotationalThrusterDisabled(true, false));
        isTrue("不同轴 -> 允许",
               !ThrusterMath.isRotationalThrusterDisabled(false, true));
        isTrue("角速度限幅", ThrusterMath.clampAngularSpeed(1.0D) == 0.01D);
        // 12.3 omega = E * fuel / mass
        eq("ω 公式", 0.001D * 1000.0D / 500.0D,
           ThrusterMath.rotationalAngularSpeed(1000.0D, 500.0D), 1.0E-12D);
    }

    private static void massAndFuelTests() {
        eq("燃料质量", 2000.0D * 0.001D, MassMath.fuelMass(2000L, 0.001D), 1.0E-12D);
        eq("总质量", 100.0D + 2.0D, MassMath.totalMass(100.0D, 2000L, 0.001D), 1.0E-12D);
        eq("增量质量", 100.0D - 5.0D + 0.5D,
           MassMath.applyMassDelta(100.0D, -5.0D, 500L, 0.001D), 1.0E-12D);
        // 4.6 燃料箱总容量 = 个数 × 32000 mB
        eq("10 个燃料箱容量 320000 mB", 320_000L, MassMath.tankCapacity(10));
        // 12.3 燃料消耗 = 推力 × 时间 × 0.01
        eq("燃料消耗", 500000.0D * 1.0D * 0.01D, MassMath.fuelConsumption(500000.0D, 1.0D), 1.0E-6D);
        eq("每 tick 消耗", 500000.0D * 0.05D * 0.01D,
           MassMath.fuelConsumptionPerTick(500000.0D), 1.0E-6D);
        // a = F/m 限幅
        eq("加速度限幅", Constants.maxAcceleration,
           MassMath.acceleration(1.0E12D, 1.0D), 1.0E-6D);
        eq("合加速度", (1000.0D - 500.0D) / 100.0D,
           MassMath.netAcceleration(1000.0D, 500.0D, 100.0D), 1.0E-9D);
    }

    private static void rocketTests() {
        // 6.4 起飞条件 M*g < F
        isTrue("推力大于重力可起飞", RocketMath.canLiftOff(100.0D, 32.0D, 4000.0D));
        isTrue("推力不足不可起飞", !RocketMath.canLiftOff(100.0D, 32.0D, 3000.0D));
        isTrue("损坏不可起飞",
               !RocketMath.canLiftOff(true, true, 100.0D, 32.0D, 4000.0D));
        isTrue("不在表面/轨道不可起飞",
               !RocketMath.canLiftOff(false, false, 100.0D, 32.0D, 4000.0D));
        // 4.5 损坏判定
        isTrue("外壳强度不足 -> 损坏",
               RocketMath.isDamaged(1000.0D, 100.0D, 32.0D, 0.0D, 1.0D, 1.0D));
        isTrue("气压不足 -> 损坏",
               RocketMath.isDamaged(1000.0D, 1.0D, 1.0D, 5000.0D, 1.0D, 1.0D));
        isTrue("都够 -> 正常",
               !RocketMath.isDamaged(100000.0D, 100.0D, 32.0D, 1.0D, 1.0D, 1.0D));
        // 6.3 装配规则：箭体 = 燃料箱 + 发动机
        isTrue("合法装配", RocketMath.isValidAssembly(4, 3, 1, 2));
        isTrue("非法装配(数量不等)", !RocketMath.isValidAssembly(4, 2, 1, 2));
        isTrue("助推器超过 4 非法", !RocketMath.isValidAssembly(2, 1, 1, 5));
        isTrue("无发动机非法", !RocketMath.isValidAssembly(2, 2, 0, 0));
        // 6.7 降落：匀加速 1 block/s²
        eq("降落 100 格耗时", Math.sqrt(200.0D), RocketMath.descentTime(100.0D, 0.0D), 1.0E-9D);
        eq("降落末速", Math.sqrt(200.0D), RocketMath.descentImpactSpeed(100.0D, 0.0D), 1.0E-9D);
        // 6.11 着陆判定
        isTrue("有飞船优先飞船平台",
               RocketMath.decideLanding(true, true) == RocketMath.LandingTarget.SHIP_PLATFORM);
        isTrue("无飞船有空间站",
               RocketMath.decideLanding(false, true) == RocketMath.LandingTarget.STATION_PLATFORM_ONLY);
        isTrue("都没有则新建",
               RocketMath.decideLanding(false, false) == RocketMath.LandingTarget.CREATE_NEW_STATION);
        // 6.12 空间站坐标
        eq("n=1 -> x=100000", 100000, RocketMath.stationX(1));
        eq("n=3 -> x=300000", 300000, RocketMath.stationX(3));
        // 5.3 时间限制
        eq("系内 1000 秒", 1000, RocketMath.navigationTimeLimit(true));
        eq("系外 3000 秒", 3000, RocketMath.navigationTimeLimit(false));

        // 6.5 数值积分：给足推力应当上升
        // 质量 = 100 + 100000*0.001 = 200 t，表面重力 32 -> 需要推力 > 6400
        final RocketState s = new RocketState(100.0D, 0.001D, 32.0D, 1.0D, 100000.0D, 0.0D, 100000.0D);
        RocketMath.step(s, 200);
        isTrue("上升积分后高度增加", s.height > 0.0D);
        isTrue("上升积分后速度增加", s.velocity > 0.0D);
        isTrue("上升积分消耗燃料", s.fuelMb < 100000.0D);
        isTrue("质量随燃料减少", s.currentMass() < 100.0D + 100.0D);

        // 燃料耗尽后不再加速：推力 1e9 -> 每 tick 消耗 1e9*0.05/1e7 = 5 mB
        final RocketState t = new RocketState(100.0D, 0.001D, 32.0D, 1.0D, 1.0E9D, 0.0D, 0.5D);
        RocketMath.step(t, 5);
        isTrue("燃料耗尽标记", t.outOfFuel);
        eq("燃料不为负", 0.0D, t.fuelMb, 1.0E-12D);

        // 地球表面距 15R 停泊轨道 14 au。逐刻状态以格和格/秒保存。
        RocketState edge = new RocketState(24, 0, 32, 1, 0, 0, 0);
        edge.height = 14;
        edge.velocity = 1;
        RocketMath.step(edge, 0.0D);
        isTrue("相对速度低于入轨阈值", !edge.reachedOrbit);
        edge.velocity = Math.sqrt(32.0D / 15.0D);
        RocketMath.step(edge, 0.0D);
        isTrue("达到 15R 且相对速度刚好达标", edge.reachedOrbit);
        edge.height -= 1;
        RocketMath.step(edge, 0.0D);
        isTrue("仍差 1 au 到达 15R", !edge.reachedOrbit);

        // 6.6 到达判定
        final double need = OrbitMath.requiredOrbitSpeed(32.0D, 1.0D);
        isTrue("达标进入太空",
               RocketMath.evaluateOrbitArrival(need, 32.0D, 1.0D)
                       == RocketMath.OrbitOutcome.REACHED_SPACE);
        isTrue("不达标爆炸",
               RocketMath.evaluateOrbitArrival(need * 0.5D, 32.0D, 1.0D)
                       == RocketMath.OrbitOutcome.EXPLODE_AT_LAUNCH);
    }

    private static void renderAndDamageTests() {
        // 13.1 显示大小
        eq("显示大小 = base/dist*150", (float) ((10.0D / 100.0D) * 150.0D),
           RenderMath.displaySize(10.0D, 100.0D), 1.0E-4D);
        eq("最小显示 0.5", 0.5F, RenderMath.displaySize(0.000001D, 1.0E9D), 1.0E-6D);
        eq("最大显示 200", 200.0F, RenderMath.displaySize(1.0E9D, 1.0D), 1.0E-6D);
        // 8.3 恒星伤害 = 50 - 5y，Y <= 10
        eq("y=0 伤害 50", 50, RenderMath.starDamage(0));
        eq("y=10 伤害 0", 0, RenderMath.starDamage(10));
        eq("y=11 无伤害", 0, RenderMath.starDamage(11));
        isTrue("y=9 在伤害区", RenderMath.inStarDamageZone(9));
        isTrue("y=10 不在伤害区", !RenderMath.inStarDamageZone(10));
        // 每 0.5 秒 = 10 tick
        isTrue("tick 10 造成伤害", RenderMath.shouldDamageThisTick(10L));
        isTrue("tick 11 不造成伤害", !RenderMath.shouldDamageThisTick(11L));
        // 15.5 爆炸
        isTrue("爆炸威力随质量增长",
               ExplosionMath.explosionPower(1000.0D) > ExplosionMath.explosionPower(10.0D));
    }

    /* ------------------------------------------------------------------ */

    private static void eq(String name, double expected, double actual, double eps) {
        checks++;
        if (!Double.isFinite(actual) || Math.abs(expected - actual) > eps) {
            FAILURES.add(name + ": 期望 " + expected + "，实际 " + actual);
        }
    }

    private static void eq(String name, long expected, long actual) {
        checks++;
        if (expected != actual) {
            FAILURES.add(name + ": 期望 " + expected + "，实际 " + actual);
        }
    }

    private static void isTrue(String name, boolean cond) {
        checks++;
        if (!cond) {
            FAILURES.add(name);
        }
    }
}
