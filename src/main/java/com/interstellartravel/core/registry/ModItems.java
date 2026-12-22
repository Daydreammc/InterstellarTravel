package com.interstellartravel.core.registry;

import com.interstellartravel.InterstellarTravel;
import com.interstellartravel.Tags;
import com.interstellartravel.api.rocket.RocketStat;
import com.interstellartravel.api.rocket.RocketUpgradeRegistry;
import com.interstellartravel.item.ItemRocketPaint;
import com.interstellartravel.item.ItemRocketPart;
import com.interstellartravel.item.ItemShipCaller;
import com.interstellartravel.item.ItemStarChart;

import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.item.Item;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fml.common.registry.ForgeRegistries;

/** 独立物品的注册和模型。所有可放置的机器均随方块在 ModBlocks 中注册。 */
public final class ModItems {

    private ModItems() {}

    /** 注册只允许执行一次（重复设置注册名会抛异常）。 */
    private static boolean registered;

    /* =====================================================================
     *  文档 10.10 的拼写说明
     * ===================================================================== */

    /**
     * 文档 10.10 把「终极火箭涂料」的注册名写成了 {@code interstellar_travel:utimate_rocket_paint}
     * （utimate，少了字母 l）。为了与文档、配置文件以及已有存档保持一致，
     * <b>这里保留原拼写</b>，不做纠正；字段名仍然按语义写作 ULTIMATE_ROCKET_PAINT。
     */
    public static final String ULTIMATE_PAINT_REGISTRY_NAME = "utimate_rocket_paint";

    /**
     * 烧蚀层满耐久（III 级）【对应 {@link RocketStat#ABLATION_LAYER} 注册时给出的第 3 级值】。
     *
     * <p>用于文档 10.17 的碳—碳复合烧蚀层。之所以要写这个常量，是因为
     * {@link RocketStat#getValueForLevel(int)} 对 {@link RocketStat.Kind#COUNTER}
     * 属性固定返回 {@code levelValues[0]}（0.0），取不到 8000；
     * 取值统一走 {@link RocketUpgradeRegistry#valueForLevel(RocketStat, int, double)} 兜底。</p>
     */
    public static final double ABLATION_LAYER_FULL_DURABILITY = 8000.0D;

    /* =====================================================================
     *  物品实例
     * ===================================================================== */

    /** 10.5 航线图（NBT：起始星球 / 终点星球 / 航线，文档 7.3）。 */
    public static final Item STAR_CHART = new ItemStarChart();

    /** 10.6 飞船呼叫器（NBT：末影燃料点数，文档 7.4）。 */
    public static final Item SHIP_CALLER = new ItemShipCaller();

    /** 10.7 火箭部件（meta 0~4 = 头部/箭体/燃料箱/发动机/助推器，文档 6.1）。 */
    public static final Item ROCKET_PART = new ItemRocketPart();
    public static final Item PACKED_ROCKET = new com.interstellartravel.item.ItemPackedRocket();

    /* ---------------- 10.8 ~ 10.10 普通涂料（无强化属性，仅修复外壳外观） ---------------- */

    /** 10.8 基础火箭涂料。 */
    public static final Item BASIC_ROCKET_PAINT =
            new ItemRocketPaint("basic_rocket_paint", (RocketStat) null, 0);

    /** 10.9 高级火箭涂料。 */
    public static final Item ADVANCED_ROCKET_PAINT =
            new ItemRocketPaint("advanced_rocket_paint", (RocketStat) null, 0);

    /** 10.10 终极火箭涂料（注册名按文档原拼写 {@code utimate_rocket_paint}）。 */
    public static final Item ULTIMATE_ROCKET_PAINT =
            new ItemRocketPaint(ULTIMATE_PAINT_REGISTRY_NAME, (RocketStat) null, 0);

    /* ---------------- 10.11 ~ 10.13 耐高温涂料（RocketStat.HEAT_INSULATION I/II/III） ---------------- */

    /** 10.11 基础火箭隔热涂料 -> 耐高温 I。 */
    public static final Item BASIC_HEAT_INSULATING_PAINT =
            new ItemRocketPaint("basic_rocket_heat_insulating_paint",
                    RocketStat.HEAT_INSULATION, 1);

    /** 10.12 高级火箭隔热涂料 -> 耐高温 II。 */
    public static final Item ADVANCED_HEAT_INSULATING_PAINT =
            new ItemRocketPaint("advanced_rocket_heat_insulating_paint",
                    RocketStat.HEAT_INSULATION, 2);

    /** 10.13 终极火箭隔热涂料 -> 耐高温 III。 */
    public static final Item ULTIMATE_HEAT_INSULATING_PAINT =
            new ItemRocketPaint("ultimate_rocket_heat_insulating_paint",
                    RocketStat.HEAT_INSULATION, 3);

    /* ---------------- 10.14 ~ 10.16 耐腐蚀涂料（RocketStat.CORROSION_RESISTANCE I/II/III） ---------------- */

    /** 10.14 基础火箭耐腐蚀涂料 -> 耐腐蚀 I。 */
    public static final Item BASIC_CORROSION_RESISTANT_PAINT =
            new ItemRocketPaint("basic_rocket_corrosion_resistant_paint",
                    RocketStat.CORROSION_RESISTANCE, 1);

    /** 10.15 高级火箭耐腐蚀涂料 -> 耐腐蚀 II。 */
    public static final Item ADVANCED_CORROSION_RESISTANT_PAINT =
            new ItemRocketPaint("advanced_rocket_corrosion_resistant_paint",
                    RocketStat.CORROSION_RESISTANCE, 2);

    /** 10.16 终极火箭耐腐蚀涂料 -> 耐腐蚀 III。 */
    public static final Item ULTIMATE_CORROSION_RESISTANT_PAINT =
            new ItemRocketPaint("ultimate_rocket_corrosion_resistant_paint",
                    RocketStat.CORROSION_RESISTANCE, 3);

    /* ---------------- 10.17 碳—碳复合烧蚀层（计数属性：恢复烧蚀层耐久） ---------------- */

    /** 10.17 碳—碳复合烧蚀层：把 {@link RocketStat#ABLATION_LAYER} 恢复到 III 级耐久。 */
    public static final Item CARBON_CARBON_ABLATION_LAYER =
            new ItemRocketPaint("carbon_carbon_composite_ablation_layer",
                    RocketStat.ABLATION_LAYER, ablationRestoreValue());

    /* =====================================================================
     *  注册
     * ===================================================================== */

    /** 注册全部物品（由 {@code InterstellarTravel#preInit} 调用）。 */
    public static void register() {
        if (registered) {
            return;
        }
        registered = true;

        register(STAR_CHART, "star_chart");
        register(SHIP_CALLER, "ship_caller");
        register(ROCKET_PART, "rocket_part");
        register(PACKED_ROCKET, "packed_rocket");

        register(BASIC_ROCKET_PAINT, "basic_rocket_paint");
        register(ADVANCED_ROCKET_PAINT, "advanced_rocket_paint");
        // 文档 10.10 的拼写就是 utimate（保留原拼写）
        register(ULTIMATE_ROCKET_PAINT, ULTIMATE_PAINT_REGISTRY_NAME);

        register(BASIC_HEAT_INSULATING_PAINT, "basic_rocket_heat_insulating_paint");
        register(ADVANCED_HEAT_INSULATING_PAINT, "advanced_rocket_heat_insulating_paint");
        register(ULTIMATE_HEAT_INSULATING_PAINT, "ultimate_rocket_heat_insulating_paint");

        register(BASIC_CORROSION_RESISTANT_PAINT, "basic_rocket_corrosion_resistant_paint");
        register(ADVANCED_CORROSION_RESISTANT_PAINT, "advanced_rocket_corrosion_resistant_paint");
        register(ULTIMATE_CORROSION_RESISTANT_PAINT, "ultimate_rocket_corrosion_resistant_paint");

        register(CARBON_CARBON_ABLATION_LAYER, "carbon_carbon_composite_ablation_layer");

        // 与方块层共用同一个创造模式标签页（ModBlocks.machineTab()，此时方块层已注册完毕）
        applyCreativeTab();

        // 模型注册统一由 client/handler/ClientModelHandler 在 ModelRegistryEvent 里做。
        // 这里刻意不调用 registerModels()：1.12 的模型系统在 ModelRegistryEvent 之前
        // 尚未就绪，提前调用会污染模型表；而且服务端上 ModelLoader 本身是客户端类。
    }

    /** 独立物品，不包含已注册的方块物品。 */
    public static Item[] all() {
        return new Item[] {
                STAR_CHART,
                SHIP_CALLER,
                ROCKET_PART,
                BASIC_ROCKET_PAINT,
                ADVANCED_ROCKET_PAINT,
                ULTIMATE_ROCKET_PAINT,
                BASIC_HEAT_INSULATING_PAINT,
                ADVANCED_HEAT_INSULATING_PAINT,
                ULTIMATE_HEAT_INSULATING_PAINT,
                BASIC_CORROSION_RESISTANT_PAINT,
                ADVANCED_CORROSION_RESISTANT_PAINT,
                ULTIMATE_CORROSION_RESISTANT_PAINT,
                CARBON_CARBON_ABLATION_LAYER
        };
    }

    /** 把全部物品放进本模组的创造模式标签页（拿不到就保留物品各自的默认标签页）。 */
    private static void applyCreativeTab() {
        final CreativeTabs tab = ModBlocks.machineTab();
        if (tab == null) {
            return;
        }
        for (Item item : all()) {
            item.setCreativeTab(tab);
        }
    }

    /** 当前是否是物理客户端（服务端不能碰任何模型代码）。 */
    private static boolean isPhysicalClient() {
        try {
            return net.minecraftforge.fml.common.FMLCommonHandler.instance().getSide().isClient();
        } catch (Throwable t) {
            return false;
        }
    }

    /** 注册独立物品模型。 */
    public static void registerModels() {
        if (InterstellarTravel.proxy == null) {
            return;
        }
        InterstellarTravel.proxy.registerItemRenderer(PACKED_ROCKET, 0, "packed_rocket");
        InterstellarTravel.proxy.registerItemRenderer(STAR_CHART, 0, "star_chart");
        InterstellarTravel.proxy.registerItemRenderer(SHIP_CALLER, 0, "ship_caller");

        // 火箭部件：每个 meta 一个模型（文档 6.1 / 10.7）
        for (ItemRocketPart.PartType type : ItemRocketPart.PartType.values()) {
            InterstellarTravel.proxy.registerItemRenderer(ROCKET_PART, type.getMeta(),
                    "rocket_part_" + type.getKey());
        }

        // 涂料：与注册名同名的模型
        InterstellarTravel.proxy.registerItemRenderer(BASIC_ROCKET_PAINT, 0, "basic_rocket_paint");
        InterstellarTravel.proxy.registerItemRenderer(ADVANCED_ROCKET_PAINT, 0,
                "advanced_rocket_paint");
        InterstellarTravel.proxy.registerItemRenderer(ULTIMATE_ROCKET_PAINT, 0,
                ULTIMATE_PAINT_REGISTRY_NAME);
        InterstellarTravel.proxy.registerItemRenderer(BASIC_HEAT_INSULATING_PAINT, 0,
                "basic_rocket_heat_insulating_paint");
        InterstellarTravel.proxy.registerItemRenderer(ADVANCED_HEAT_INSULATING_PAINT, 0,
                "advanced_rocket_heat_insulating_paint");
        InterstellarTravel.proxy.registerItemRenderer(ULTIMATE_HEAT_INSULATING_PAINT, 0,
                "ultimate_rocket_heat_insulating_paint");
        InterstellarTravel.proxy.registerItemRenderer(BASIC_CORROSION_RESISTANT_PAINT, 0,
                "basic_rocket_corrosion_resistant_paint");
        InterstellarTravel.proxy.registerItemRenderer(ADVANCED_CORROSION_RESISTANT_PAINT, 0,
                "advanced_rocket_corrosion_resistant_paint");
        InterstellarTravel.proxy.registerItemRenderer(ULTIMATE_CORROSION_RESISTANT_PAINT, 0,
                "ultimate_rocket_corrosion_resistant_paint");
        InterstellarTravel.proxy.registerItemRenderer(CARBON_CARBON_ABLATION_LAYER, 0,
                "carbon_carbon_composite_ablation_layer");
    }

    /* =====================================================================
     *  工具
     * ===================================================================== */

    /**
     * 文档 10.17：碳—碳复合烧蚀层把烧蚀层耐久恢复到 III 级数值。
     *
     * <p>按文档取 {@link RocketStat#getValueForLevel(int)}，并按 COUNTER 属性的已知行为兜底。</p>
     */
    private static double ablationRestoreValue() {
        return RocketUpgradeRegistry.valueForLevel(RocketStat.ABLATION_LAYER, 3,
                ABLATION_LAYER_FULL_DURABILITY);
    }

    private static <T extends Item> T register(T item, String name) {
        item.setRegistryName(new ResourceLocation(Tags.MODID, name));
        ForgeRegistries.ITEMS.register(item);
        return item;
    }
}
