package com.interstellartravel.config;

import com.interstellartravel.api.fuel.FuelRegistry;
import com.interstellartravel.api.thruster.ThrusterTierRegistry;
import com.interstellartravel.math.*;
import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import net.minecraftforge.fml.relauncher.FMLInjectionData;

/** 在独立临时目录运行，使用 Forge 实际的 cfg 序列化和重载逻辑。 */
public final class ConfigSelfTest {
    public static void main(String[] args) throws Exception {
        var home = FMLInjectionData.class.getDeclaredField("minecraftHome");
        home.setAccessible(true);
        Path folder = Files.createTempDirectory("it-config");
        home.set(null, folder.toFile());
        File file = folder.resolve("interstellartravel.cfg").toFile();
        Config.load(file);
        String sample = Files.readString(file.toPath());
        Files.writeString(Path.of("sample.cfg"), sample);
        assert sample.contains("推力系数") && !sample.contains("文档");
        assert sample.contains("B:useCustomThrustFormula=false");
        String previous = "";
        for (String line : sample.lines().toList()) {
            if (line.trim().matches("[SBID]:.*")) assert previous.startsWith("#") : line;
            previous = line.trim();
        }
        assert sample.contains("S:customThrustFormula=" + HallThrustFormula.DEFAULT_EXPRESSION);
        assert ThrusterMath.hallThrust(Constants.hallThrustCoefficient, 100) == 10000;
        assert ThrusterMath.hallThrust(1000, 1) == 0;
        assert MassMath.tankCapacity(3) == 96000;
        var tier = ThrusterTierRegistry.INSTANCE.get("T2");
        assert tier.getEfficiencyMultiplier() == 1;
        assert tier.getThrustMultiplier() == 4;
        assert tier.getSpeedLimit() == 10.24;
        assert FuelRegistry.INSTANCE.isAllowed("fuelgc");
        assert !FuelRegistry.INSTANCE.isAllowed("testFuel");
        String legacy = """
                rocket {
                    damage {
                        D:k5=3.0
                        D:k6=4.0
                    }
                }
                explosion {
                    D:k1=2
                    D:k2=0.5
                }
                hallthruster {
                    D:K=25
                    D:defaultMaxRF=120.0
                    S:thrustFormula=LOG10
                }
                fuel {
                    D:k3=1
                    D:k4=1
                    D:k6=100
                    I:tankCapacityMb=42000
                    S:allowedFuels <
                        testFuel
                     >
                }
                thruster {
                    t2 {
                        D:thrustMultiplier=8
                        D:speedLimit=9
                        D:efficiencyMultiplier=1.5
                    }
                }
                """;
        Files.writeString(file.toPath(), legacy);
        Config.load(file);
        String migrated = Files.readString(file.toPath());
        assert !java.util.regex.Pattern.compile("(?im)^\\s*\\w:(k\\d*|thrustFormula)=").matcher(migrated).find();
        assert RocketMath.isDamaged(5, 2, 1, 0);
        assert !RocketMath.isDamaged(6, 2, 1, 0);
        assert RocketMath.isDamaged(7, 0, 0, 2);
        assert !RocketMath.isDamaged(8, 0, 0, 2);
        assert ExplosionMath.explosionPower(4) == 12;
        assert Constants.hallThrusterDefaultMaxRF == 120;
        assert migrated.contains("S:defaultMaxRfPerTick=120");
        assert ThrusterMath.hallThrust(Constants.hallThrustCoefficient, 100) == 50;
        assert MassMath.tankCapacity(2) == 84000;
        assert tier.getEfficiencyMultiplier() == 1.5 && tier.getThrustMultiplier() == 8 && tier.getSpeedLimit() == 9;
        assert FuelRegistry.INSTANCE.isAllowed("testFuel") && !FuelRegistry.INSTANCE.isAllowed("fuelgc");
        assert ThrusterMath.tierSpeedLimit(1, false) == 9;
        Files.writeString(file.toPath(), migrated.replace("D:gravityLoadMultiplier=3.0",
                "D:gravityLoadMultiplier=3.0\n        D:k5=7.0"));
        Config.load(file);
        assert Constants.rocketGravityLoadMultiplier == 3;
        assert !Files.readString(file.toPath()).contains("D:k5=");
        String custom = sample.replace("useCustomThrustFormula=false", "useCustomThrustFormula=true")
                .replace("customThrustFormula=" + HallThrustFormula.DEFAULT_EXPRESSION,
                        "customThrustFormula=min(50000, thrustCoefficient * (RF ^ 0.5 + 2))")
                .replace("defaultMaxRfPerTick=0", "defaultMaxRfPerTick=9223372036854775807");
        Files.writeString(file.toPath(), custom);
        Config.reload();
        assert Constants.hallThrusterDefaultMaxRF == Long.MAX_VALUE;
        assert ThrusterMath.hallThrust(1000, 100) == 12000;
        assert ThrusterMath.hallRfForThrust(1000, 12000) == 100;
        assert Double.isInfinite(ThrusterMath.hallRfForThrust(1000, 51000));
        Config.reload();
        assert ThrusterMath.hallThrust(1000, 100) == 12000;
        Files.writeString(file.toPath(), custom.replace("useCustomThrustFormula=true","useCustomThrustFormula=false"));
        Config.reload();
        assert ThrusterMath.hallThrust(1000, 100) == 10000;
        Files.writeString(file.toPath(), custom.replace("min(50000,", "unknown(50000,"));
        Config.reload();
        assert ThrusterMath.hallFormula() == HallThrustFormula.DEFAULT;
        assert Files.readString(file.toPath()).contains("unknown(50000,");
        for (String bad : new String[]{"", "RF +", "abc", "pow(2)", "RF;exit()", "1e999", "-".repeat(40)+"RF", "1".repeat(257)}) {
            try {
                HallThrustFormula.compile(bad);
                throw new AssertionError(bad);
            } catch (IllegalArgumentException expected) { }
        }
        for (String bad : new String[]{"-1", "sqrt(-RF)", "1/0", "RF^9999"}) {
            assert HallThrustFormula.compile(bad).thrust(1, 10) == 0;
        }
        assert HallThrustFormula.compile("max(1e-3, abs(-2^2) + pow(2,3) + ln(1))").thrust(1, 10) == 12;
        System.out.println("ConfigSelfTest OK");
    }
}
