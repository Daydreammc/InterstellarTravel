package com.interstellartravel.config;

import java.io.File;

import com.interstellartravel.math.Constants;
import com.interstellartravel.math.HallThrustFormula;
import org.apache.logging.log4j.LogManager;
import com.interstellartravel.math.ThrusterMath;

import net.minecraftforge.common.config.Configuration;
import net.minecraftforge.common.config.Property;

/** config/interstellartravel/interstellartravel.cfg 的读取、校验和键名迁移。 */
public final class Config {

    private Config() {}

    public static Configuration configuration;

    public static boolean renderShipPosition = true;
    public static boolean customBlockEditorEnabled = false;
    public static boolean starSystemEditorEnabled = false;
    public static boolean galacticraftRocketsEnabled = false;
    public static boolean galacticraftStarMapEnabled = false;

    public static void load(File configFile) {
        configuration = new Configuration(configFile);
        reload();
    }

    public static void reload() {
        if (configuration == null) {
            return;
        }
        Constants.resetToDefaults();
        configuration.load();
        migrateKeys();
        configuration.setCategoryComment("features", "功能开关。true 表示启用，false 表示禁用。修改后重启游戏，联机时同步服务端配置。");
        customBlockEditorEnabled = getBoolean("features", "customBlockEditorEnabled", false, "允许打开自定义方块编辑器。关闭后保留已保存的方块定义。");
        starSystemEditorEnabled = getBoolean("features", "starSystemEditorEnabled", false, "允许打开恒星系编辑器，关闭后保留已创建的恒星系。");
        galacticraftRocketsEnabled = getBoolean("features", "galacticraftRocketsEnabled", false, "允许使用星系火箭，不控制本模组的组装火箭。");
        galacticraftStarMapEnabled = getBoolean("features", "galacticraftStarMapEnabled", false, "允许使用星系原有的星空地图，不控制本模组的三维地图。");

        if (configuration.hasCategory("units")) configuration.getCategory("units").remove("blocksPerAu");
        readPhysics();
        readThrusters();
        readFuel();
        readRocket();
        readExplosion();
        readNavigation();
        readNebula();
        readPlanetLock();
        readGravityGenerator();
        readShipDetection();
        readClient();

        // Forge 不一定把注释变动记作配置值变动。
        configuration.save();
    }

    private static void migrateKeys() {
        rename("thruster", "T5.unlimited", "tier5UnlimitedSpeed");
        rename("physics", "gravityCoefficientDefault", "gravityRangeCoefficient");
        rename("rocket.damage", "k5", "gravityLoadMultiplier");
        rename("rocket.damage", "k6", "pressureLoadMultiplier");
        rename("rocket", "heat", "fuelEnergyPerMb");
        rename("rocket.engine", "power", "thrust");
        rename("rocket.booster", "power", "thrust");
        rename("explosion", "k1", "powerScale");
        rename("explosion", "k2", "massGrowthPerTonne");
        rename("fuel", "defaultMax", "defaultStorageCapacityMb");
        rename("fuel", "density.default", "defaultDensityTonnesPerMb");
        rename("hallThruster", "K", "thrustCoefficient");
        rename("hallThruster", "defaultMaxRF", "defaultMaxRfPerTick");
        rename("ship.detection", "minRange", "minBlocksPerSecond");
        rename("ship.detection", "maxRange", "maxAdjustableBlocksPerSecond");
        // 旧版固定容量的燃料箱没有读取这三个系数。
        for (String key : new String[] {"k3", "k4", "k6"}) configuration.getCategory("fuel").remove(key);
        Property old = configuration.getCategory("hallThruster").remove("thrustFormula");
        if (old != null && "LOG10".equalsIgnoreCase(old.getString())
                && !configuration.hasKey("hallThruster", "useCustomThrustFormula")
                && !configuration.hasKey("hallThruster", "customThrustFormula")) {
            configuration.get("hallThruster", "useCustomThrustFormula", false).set(true);
            configuration.get("hallThruster", "customThrustFormula", HallThrustFormula.DEFAULT_EXPRESSION)
                    .set("thrustCoefficient * log10(RF)");
        }
    }

    private static void rename(String group, String oldName, String newName) {
        if (!configuration.hasKey(group, oldName)) return;
        Property value = configuration.getCategory(group).remove(oldName);
        if (!configuration.hasKey(group, newName)) {
            value.setName(newName);
            configuration.getCategory(group).put(newName, value);
        }
    }

    private static void readPhysics() {
        Constants.gravityCoefficient = getDouble("physics", "gravityRangeCoefficient",
                Constants.DEFAULT_GRAVITY_COEFFICIENT,
                "引力作用半径 = 此系数 × sqrt(天体质量)。该值只控制范围，不改变引力常数。", 0.0D, Double.MAX_VALUE);

        Constants.maxAcceleration = getDouble("physics", "maxAcceleration",
                Constants.DEFAULT_MAX_ACCELERATION, "限制合力除以质量得到的加速度绝对值，正反两个方向使用同一上限。", 0.0D, Double.MAX_VALUE);

        Constants.gravitationalConstant = getDouble("physics", "gravitationalConstant",
                Constants.DEFAULT_GRAVITATIONAL_CONSTANT,
                "引力计算中的常数 G。增大后同一质量和距离下的引力增强。", 0.0D, Double.MAX_VALUE);
    }

    private static void readThrusters() {
        Constants.thrusterDefaultMaxThrust = getDouble("thruster", "defaultMaxThrust",
                4000.0D, "单台普通推进器满油门基准推力。等级倍率和工作模式在此基础上计算。", 0.0D, Double.MAX_VALUE);

        Constants.thrusterFuelEfficiency = getDouble("thruster", "fuelEfficiency",
                10_000_000.0D, "普通推进器基础燃料效率，与各等级的效率倍率相乘。", 1.0E-9D, Double.MAX_VALUE);

        Constants.thrusterBaseVelocity = getDouble("thruster", "baseVelocity",
                2.56D, "计算普通推进器等级速度的基准（Au/s）。独立的 speedLimit 按该基准相对 2.56 的比例缩放。", 0.0D, Double.MAX_VALUE);

        Constants.thrusterT5Unlimited = getBoolean("thruster", "tier5UnlimitedSpeed", true,
                "启用时 T5 不受速度上限限制，关闭时使用 T5 的 speedLimit。");

        Constants.thrusterCountMassDivisor = getDouble("thruster", "countMassDivisorTonnes",
                legacyThrusterDivisorTonnes(), "按推力方向和等级分别计算可同时工作的推进器数量。用飞船总质量（t）除以此值并向下取整，每个方向的每个等级至少允许 1 台。", 1.0D, Double.MAX_VALUE);

        for (int i = 0; i < Constants.tierThrustMultipliers.length; i++) {
            String tier = "thruster.T" + (i + 1);
            double scale = Math.pow(4, i);
            Constants.tierThrustMultipliers[i] = getDouble(tier, "thrustMultiplier", scale,
                    "该等级满油门基准推力 = defaultMaxThrust × 此倍率，之后再应用正常或超频模式。", 0, Double.MAX_VALUE);
            Constants.tierEfficiencyMultipliers[i] = getDouble(tier, "efficiencyMultiplier", 1,
                    "该等级可提供的燃料效率参数 = fuelEfficiency × 此倍率。", 0, Double.MAX_VALUE);
            Constants.tierSpeedLimits[i] = getDouble(tier, "speedLimit", 2.56D * scale,
                    "该等级速度上限（Au/s）。T5 解除限速时忽略。", 0, Double.MAX_VALUE);
        }

        Constants.rotationalAngularEfficiency = getDouble("rotationalThruster", "angularEfficiency",
                0.001D, "角速度贡献 = 此系数 × 燃料用量 / 飞船质量（t）。同样的耗油量下，较重的飞船转向较慢。", 0.0D, Double.MAX_VALUE);
        Constants.rotationalFuelConsumptionRate = getDouble("rotationalThruster", "fuelConsumptionRate",
                1.0D, "达到相同角速度时的耗油倍率。1 为基准，2 为双倍耗油。", 0.0D, Double.MAX_VALUE);
        Constants.rotationalMaxAngularSpeed = getDouble("rotationalThruster", "maxAngularSpeed",
                0.01D, "旋转角速度绝对值上限（弧度/tick）。设为 0 将禁止旋转。", 0.0D, Double.MAX_VALUE);

        readHallThruster();
    }

    private static void readHallThruster() {
        String group = "hallThruster";
        configuration.setCategoryPropertyOrder(group, java.util.Arrays.asList(
                "useCustomThrustFormula", "customThrustFormula", "thrustCoefficient", "defaultMaxRfPerTick"));
        configuration.setCategoryComment(group,
                "霍尔推进器。RF 为本 tick 储能与单机限额中的较小值，未限额时取可用储能。\n"
              + "RF 不超过 1 时不产生推力。公式返回基准推力，之后按正常或超频模式折算推力和实际耗电。\n"
              + "修改后重启游戏。联机以服务端计算为准。");
        Constants.hallThrustCoefficient = getDouble(group, "thrustCoefficient", 1000,
                "默认公式的推力系数。自定义公式只有引用 thrustCoefficient 时才会使用此值。", 0, Double.MAX_VALUE);
        Constants.hallThrusterDefaultMaxRF = getLong(group, "defaultMaxRfPerTick", 0,
                "新放置的霍尔推进器每 tick 的 RF 预算上限。0 表示不限，单机界面设置优先。");
        boolean enabled = getBoolean(group, "useCustomThrustFormula", false,
                "true 使用下方自定义表达式。false 忽略表达式，固定使用 " + HallThrustFormula.DEFAULT_EXPRESSION + "。");
        String formula = configuration.get(group, "customThrustFormula", HallThrustFormula.DEFAULT_EXPRESSION,
                "仅填写等号右边的表达式，不加引号，最长 256 个字符，最多嵌套 32 层。\n"
              + "变量 RF、thrustCoefficient 不区分大小写。支持 + - * / ^、括号、sqrt、log10、ln、abs、min、max、pow。\n"
              + "默认 " + HallThrustFormula.DEFAULT_EXPRESSION + "。示例 min(50000, thrustCoefficient * log10(1 + RF))。\n"
              + "为保证能反推所需耗电，请让推力随 RF 单调不减。语法错误时记录警告并回退默认公式，负数或非有限结果按 0 处理。")
                .getString();
        try {
            ThrusterMath.configureHallFormula(enabled, formula);
        } catch (IllegalArgumentException ex) {
            LogManager.getLogger("interstellar_travel").warn(
                    "hallthruster.customThrustFormula 无效，已使用默认平方根公式。{}", ex.getMessage());
        }
    }

    private static void readFuel() {
        configuration.setCategoryComment("fuel", "燃料箱容量与其他燃料缓冲区分别设置。调低容量前请先取出超出新上限的燃料。");
        Constants.fuelBurnRate = getDouble("fuel", "burnRate", 0.01D,
                "基础耗油量（mB）= 推力 × 持续秒数 × 此系数。霍尔推进器使用 RF，不消耗燃油。", 0, Double.MAX_VALUE);
        Constants.fuelTankCapacityMb = getInt("tankCapacityMb", "fuel", 32000, 1, Integer.MAX_VALUE,
                "每个燃料箱的容量（mB）。飞船汇总各所属燃料箱，火箭按安装的燃料箱数量计算总容量。");
        Constants.fuelDefaultMax = getLong("fuel", "defaultStorageCapacityMb", 1000,
                "通用燃料缓冲区的默认容量（mB），也用于火箭未指定燃料时的初始值。独立燃料箱使用 tankCapacityMb。");
        Constants.fuelDefaultDensity = getDouble("fuel", "defaultDensityTonnesPerMb", 0.001D,
                "找不到专用密度时每 1 mB 的质量（t）。0.001 t/mB 等于 1 kg/mB。质量 JSON 中的指定值优先。", 0, Double.MAX_VALUE);
        Property fuels = configuration.get("fuel", "allowedFuels",
                new String[] { "galacticraft:fuel", "thermalfoundation:refined_fuel" },
                "每行一个燃料 ID 或流体注册名。内置燃料 ID 同时启用其别名。其他模组通过 API 注册的燃料仍可用。");
        com.interstellartravel.api.fuel.FuelRegistry.INSTANCE.configureFuels(fuels.getStringList());
    }

    private static void readRocket() {
        configuration.setCategoryComment("rocket.damage", "外壳强度低于任意一项载荷时损坏，等于阈值时通过该项判定。");
        Constants.rocketGravityLoadMultiplier = getDouble("rocket.damage", "gravityLoadMultiplier", 1,
                "重力载荷 = 火箭质量（t）× 天体表面重力 × 此倍率。调高后重型火箭需要更坚固的外壳。", 0, Double.MAX_VALUE);
        Constants.rocketPressureLoadMultiplier = getDouble("rocket.damage", "pressureLoadMultiplier", 1,
                "气压载荷 = 天体气压值 × 此倍率。真空中此项为 0，不影响重力判定。", 0, Double.MAX_VALUE);
        Constants.engineMass = getDouble("rocket.engine", "mass", 20, "单台发动机的质量（t），用于发射试算。", 0, 1e12);
        Constants.boosterMass = getDouble("rocket.booster", "mass", 10, "单个助推器的质量（t），按试算数量累加。", 0, 1e12);
        Constants.engineEnergyPerImpulse = getDouble("rocket.engine", "energyPerImpulse", 0.01,
                "发动机产生单位冲量所需的能量，越大越费油。与助推器消耗分别计算再相加。", 1e-12, 1e12);
        Constants.boosterEnergyPerImpulse = getDouble("rocket.booster", "energyPerImpulse", 0.01,
                "助推器产生单位冲量所需的能量。未安装助推器时不产生此项消耗。", 1e-12, 1e12);
        Constants.rocketFuelEnergyPerMb = getDouble("rocket", "fuelEnergyPerMb", 1,
                "火箭每消耗 1 mB 燃料获得的能量。值越大，相同能耗所需的燃料越少。", 1e-12, 1e12);
        Constants.rocketEnginePower = getDouble("rocket.engine", "thrust", 100000,
                "每台发动机的基础推力，组装时按发动机数量累加。", 0, Double.MAX_VALUE);
        Constants.rocketBoosterPower = getDouble("rocket.booster", "thrust", 50000,
                "每个助推器的基础推力，组装时按助推器数量累加。", 0, Double.MAX_VALUE);
        Constants.rocketAscendAcceleration = getDouble("rocket", "ascendAcceleration", 1.0D,
                "预留的上升加速度倍率。当前发射模拟按推力与质量计算加速度，此项尚未参与。", 0.0D, Double.MAX_VALUE);
        Constants.rocketDescendAcceleration = getDouble("rocket", "descendAcceleration", 1.0D,
                "火箭降落速度和制动距离试算的加速度（格/秒²）。", 0.0D, Double.MAX_VALUE);
        Constants.rocketOrbitHeight = getInt("orbitHeight", "rocket",
                Constants.rocketOrbitHeight, 0, Integer.MAX_VALUE,
                "火箭在世界内上升的高度（格），达到此高度后结算入轨模拟。");
    }

    private static void readExplosion() {
        configuration.setCategoryComment("explosion", "仅用于按质量换算威力的计算。爆炸威力 = powerScale × sqrt(质量) × (1 + massGrowthPerTonne × 质量)，质量单位为 t。");
        Constants.explosionPowerScale = getDouble("explosion", "powerScale", 0.001,
                "整体威力倍率。设为 0 时质量换算出的爆炸威力为 0。", 0, Double.MAX_VALUE);
        Constants.explosionMassGrowthPerTonne = getDouble("explosion", "massGrowthPerTonne", 0.0001,
                "每吨质量额外增加的威力比例。设为 0 时威力只随质量的平方根增长。", 0, Double.MAX_VALUE);
    }

    private static void readNavigation() {
        Constants.navigationMaxSecondsInSystem = getInt("maxSecondsInSystem",
                "navigation", 1000, 0, Integer.MAX_VALUE, "恒星系内路径预测时长上限（秒）。");
        Constants.navigationMaxSecondsDeepSpace = getInt("maxSecondsDeepSpace",
                "navigation", 3000, 0, Integer.MAX_VALUE, "深空路径预测时长上限（秒）。");
        Constants.starChartEnabled = getBoolean("starChart", "enabled", true, "启用后自动导航检查控制器中保存的目标星球航线图。");
        Constants.starChartRequired = getBoolean("starChart", "required", true, "控制航线界面是否检查航线图。服务端仍按 enabled 核查目的地。");
        Constants.starChartAllowNearestPlanet = getBoolean("starChart", "allowNearestPlanet", true,
                "预留最近星球快捷航行开关，当前未接入自动导航。");
    }

    private static void readNebula() {
        Constants.nebulaDetectionPointInterval = getDouble("nebula", "detectionPointInterval",
                20.0D, "预留的星云检测采样间隔（au），当前未启用。", 0.0D, Double.MAX_VALUE);
        Constants.nebulaArrivalRadius = getDouble("nebula", "arrivalRadius", 20.0D,
                "预留的星云抵达判定半径（au），当前未启用。", 0.0D, Double.MAX_VALUE);
        Constants.nebulaParkingOrbitExtra = getDouble("nebula", "parkingOrbitExtra", 5.0D,
                "小行星群和星云的停泊半径 = 本体范围半径 + 该距离（au）。", 0.0D, Double.MAX_VALUE);
        Constants.nebulaTransparency = getDouble("nebula", "transparency", 0.75D,
                "星云天空盒的 Alpha 值。0 完全透明，1 完全不透明。", 0.0D, 1.0D);
    }

    private static void readPlanetLock() {
        Constants.planetLockHiddenWhenLocked = getBoolean("planetLock", "hiddenWhenLocked", true,
                "控制未解锁天体的初始可见性。启用后隐藏未解锁天体。");
        Constants.planetLockAllowManualMark = getBoolean("planetLock", "allowManualMark", true,
                "预留的手动标记开关，当前未接入地图操作。");
        Constants.planetLockCrashOnLanding = getBoolean("planetLock", "crashOnLanding", true,
                "预留的未解锁星球着陆坠毁开关，当前未参与着陆判定。");
        Constants.planetLockCrashExplosionMultiplier = getDouble("planetLock", "crashExplosionMultiplier",
                1.0D, "坠毁威力计算在 explosion 基础威力上乘以此值。0 表示威力为 0。", 0.0D, Double.MAX_VALUE);
    }

    private static void readGravityGenerator() {
        Constants.gravityGeneratorDefaultGravity = getDouble("gravityGenerator", "defaultGravity",
                1.0D, "重力发生器产生的重力（1.0 = 主世界）。", 0.0D, Double.MAX_VALUE);
        Constants.gravityGeneratorRange = getInt("range", "gravityGenerator", 33,
                1, 1024, "以发生器为中心的立方体边长（格）。33 表示覆盖 33 × 33 × 33 格。");
        Constants.gravityGeneratorEnabled = getBoolean("gravityGenerator", "enabled", true,
                "关闭后重力发生器停止施加局部重力。");
    }

    private static void readShipDetection() {
        Constants.shipDetectionMaxBlocksPerSecond = getInt("maxBlocksPerSecond",
                "ship.detection", 10_000, 1, Integer.MAX_VALUE, "每秒分配给飞船结构扫描的方块预算，调高可缩短扫描时间，也会增加每 tick 的负担。");
        Constants.shipDetectionAdjustable = getBoolean("ship.detection", "adjustable", true,
                "允许在飞船控制器的设置中调整结构扫描速度。");
        Constants.shipDetectionMinRange = getInt("minBlocksPerSecond", "ship.detection",
                100, 1, Integer.MAX_VALUE, "设置界面允许的最低扫描速度（方块/秒）。");
        Constants.shipDetectionMaxRange = getInt("maxAdjustableBlocksPerSecond", "ship.detection",
                Math.max(100_000, Constants.shipDetectionMinRange), Constants.shipDetectionMinRange, Integer.MAX_VALUE, "设置界面允许的最高扫描速度（方块/秒），不得小于最低速度。");

        com.interstellartravel.api.mass.BlockMassRegistry.setDefaultBlockMass(
                getDouble("ship", "defaultBlockMass", 1.0D,
                        "质量配置和配方推算都没有提供数值时，单个方块采用的质量（t）。1 t 等于 1000 kg。",
                        0.0D, Double.MAX_VALUE));
    }

    private static void readClient() {
        configuration.setCategoryComment("client",
                "客户端三维地图显示选项，仅影响本机显示。");
        getBoolean("client", "renderOrbits", true, "预留轨道线开关，当前三维地图尚未绘制轨道线。");
        renderShipPosition = getBoolean("client", "renderShipPosition", true, "在三维地图的信息栏显示当前飞船的坐标。");
    }

    private static int getInt(String key, String group, int fallback, int min, int max, String comment) {
        Property property = configuration.get(group, key, fallback, comment, min, max);
        property.setComment(comment + " 默认值为 " + fallback + "，范围为 " + min + " 至 " + max + "。");
        int value = property.getInt(fallback);
        int valid = Math.max(min, Math.min(value, max));
        if (valid != value) property.set(valid);
        return valid;
    }

    private static double getDouble(String category, String key, double defaultValue,
                                    String comment, double min, double max) {
        final Property property = configuration.get(category, key, defaultValue, comment, min, max);
        property.setLanguageKey(category + "." + key);
        double value = property.getDouble(defaultValue);
        if (!Double.isFinite(value) || value < min || value > max) {
            value = defaultValue;
            property.set(value);
        }
        property.setComment(comment + " 默认值为 " + defaultValue
                + (max == Double.MAX_VALUE ? "，最小值为 " + min : "，范围为 " + min + " 至 " + max) + "。");
        return value;
    }

    private static boolean getBoolean(String category, String key, boolean defaultValue,
                                      String comment) {
        final Property property = configuration.get(category, key, defaultValue, comment);
        property.setLanguageKey(category + "." + key);
        property.setComment(comment + " 默认值为 " + defaultValue + "。");
        return property.getBoolean(defaultValue);
    }

    private static long getLong(String group, String key, long fallback, String comment) {
        // Forge 的整数属性仅支持 int。将旧 double 转为字符串，避免 GUI 丢失 long 的有效位。
        Property old = configuration.getCategory(group).get(key);
        if (old != null && old.getType() != Property.Type.STRING) configuration.getCategory(group).remove(key);
        Property property = configuration.get(group, key, Long.toString(fallback),
                comment + " 默认值为 " + fallback + "，非负整数，最大 " + Long.MAX_VALUE + "。");
        long value = fallback;
        try {
            long parsed = new java.math.BigDecimal((old == null ? property : old).getString().trim()).longValueExact();
            if (parsed >= 0) value = parsed;
        } catch (ArithmeticException | NumberFormatException ignored) {
            // 旧配置使用浮点类型，兼容 1000.0 等整数形式。
        }
        property.set(Long.toString(value));
        return value;
    }

    private static double legacyThrusterDivisorTonnes() {
        if (!configuration.hasKey("thruster", "countMassDivisor")) return 1000.0D;
        double legacyKg = configuration.getCategory("thruster").remove("countMassDivisor").getDouble(1_000_000.0D);
        return Math.max(1.0D, com.interstellartravel.math.UnitConverter.kgToTonnes(legacyKg));
    }

}
