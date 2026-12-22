package com.interstellartravel.core.registry;

import com.interstellartravel.Tags;
import com.interstellartravel.item.ItemRocketPart;

import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.IRecipe;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fml.common.registry.ForgeRegistries;
import net.minecraftforge.oredict.OreDictionary;
import net.minecraftforge.oredict.ShapedOreRecipe;
import net.minecraftforge.oredict.ShapelessOreRecipe;

/**
 * 配方注册（设定文档 6.1 / 6.2 / 10.8 ~ 10.17）。
 *
 * <p>本类只注册<b>工作台</b>配方：</p>
 * <ul>
 *   <li>燃料箱（文档 6.2：3×3 工作台，中间一列 3 个外壳材料）；</li>
 *   <li>火箭发动机、助推器（文档 6.1：工作台；头部与箭体由火箭配件制作台
 *       {@code GuiIds.ROCKET_PARTS_ASSEMBLER}（文档 9.7）制作，<b>不在这里</b>）；</li>
 *   <li>10.8 ~ 10.17 的涂料：基础涂料 + 相应材料 -> 高级 / 终极；</li>
 *   <li>碳—碳复合烧蚀层（文档 10.17）。</li>
 * </ul>
 *
 * <h2>材料兜底策略（按要求）</h2>
 * <p>「外壳材料」优先用矿物词典 {@code blockSteel}，拿不到退 {@code ingotSteel}，
 * 再拿不到退原版铁块；判断一律用 {@link OreDictionary#doesOreNameExist(String)}。
 * 其它材料同理（{@code ingotIron} / {@code ingotGold} / {@code gemDiamond} /
 * {@code blockGlass} / {@code coal}）。</p>
 *
 * <h2>可覆盖性</h2>
 * <p>所有配方集中在本类的 {@link #register()} 里，并统一带注册名
 * {@code interstellar_travel:<名称>}：
 * <b>CraftTweaker / JSON 可覆盖</b>（删掉同名配方再添加自己的即可）。</p>
 *
 * <p>注意：推进器、控制器、航线图、呼叫器、火箭部件的「制作台」配方不在本类，
 * 它们分别属于方块层（火箭配件制作台 9.7 / 火箭组装器 9.8）与整合包作者的自由发挥，
 * 由对应层或 CraftTweaker 注册。</p>
 */
public final class ModRecipes {

    private ModRecipes() {}

    /** 只注册一次。 */
    private static boolean registered;

    /** 矿物词典：钢块。 */
    public static final String ORE_BLOCK_STEEL = "blockSteel";
    /** 矿物词典：钢锭。 */
    public static final String ORE_INGOT_STEEL = "ingotSteel";

    /** 配方分组（1.12.2 的配方书分组，也方便 CraftTweaker 识别）。 */
    private static final String GROUP_ROCKET = "rocket";
    private static final String GROUP_PAINT = "rocket_paint";

    /* =====================================================================
     *  注册入口
     * ===================================================================== */

    public static void register() {
        if (registered) {
            return;
        }
        registered = true;
        if (ModItems.ROCKET_PART == null) {
            // 物品层未注册（理论上不会发生），静默跳过
            return;
        }

        /* ------------------------------------------------------------------
         *  // CraftTweaker / JSON 可覆盖
         *  以下全部配方都可以被 CraftTweaker（recipes.remove / addShaped / addShapeless）
         *  或数据包（1.12.2 为 CraftTweaker / ModTweaker 路线）整体替换。
         *  名称规则：interstellar_travel:<配方名>，与下面的字符串一一对应。
         * ------------------------------------------------------------------ */

        final Object shell = shellMaterial();

        /* ---------------- 文档 6.2 燃料箱：中间一列 3 个外壳材料 ---------------- */
        add(new ShapedOreRecipe(group(GROUP_ROCKET),
                        ItemRocketPart.create(ItemRocketPart.PartType.FUEL_TANK, 1),
                        "S",
                        "S",
                        "S",
                        'S', shell),
                "fuel_tank");
        add(new ShapelessOreRecipe(group(GROUP_ROCKET), new ItemStack(ModBlocks.FUEL_TANK),
                ItemRocketPart.create(ItemRocketPart.PartType.FUEL_TANK, 1)), "fuel_tank_block");

        /* ---------------- 文档 6.1 火箭发动机（长度 1） ---------------- */
        add(new ShapedOreRecipe(group(GROUP_ROCKET),
                        ItemRocketPart.create(ItemRocketPart.PartType.ENGINE, 1),
                        "ISI",
                        "IFI",
                        "ISI",
                        'S', shell,
                        'I', ingotIron(),
                        'F', new ItemStack(Blocks.FURNACE)),
                "rocket_engine");

        /* ---------------- 文档 6.1 助推器（最多装 4 个） ---------------- */
        add(new ShapedOreRecipe(group(GROUP_ROCKET),
                        ItemRocketPart.create(ItemRocketPart.PartType.BOOSTER, 1),
                        " S ",
                        "SIS",
                        " S ",
                        'S', shell,
                        'I', ingotIron()),
                "rocket_booster");

        /* ==================================================================
         *  文档 10.8 ~ 10.10 普通涂料：基础 -> 高级 -> 终极
         *  它们不提供强化属性，只是更高档的外壳涂料（也是下面专用涂料的底料）
         * ================================================================== */
        add(shapeless(GROUP_PAINT, new ItemStack(ModItems.ADVANCED_ROCKET_PAINT),
                        new ItemStack(ModItems.BASIC_ROCKET_PAINT),
                        ingotIron(), ingotIron(), ingotIron(), ingotIron()),
                "advanced_rocket_paint");

        add(shapeless(GROUP_PAINT, new ItemStack(ModItems.ULTIMATE_ROCKET_PAINT),
                        new ItemStack(ModItems.ADVANCED_ROCKET_PAINT),
                        gemDiamond(), gemDiamond(), gemDiamond(), gemDiamond()),
                "utimate_rocket_paint");

        /* ==================================================================
         *  文档 10.11 ~ 10.13 耐高温（隔热）涂料：I 玻璃 / II 钢 / III 钻石
         * ================================================================== */
        add(shapeless(GROUP_PAINT, new ItemStack(ModItems.BASIC_HEAT_INSULATING_PAINT),
                        new ItemStack(ModItems.BASIC_ROCKET_PAINT),
                        blockGlass(), blockGlass(), blockGlass(), blockGlass()),
                "basic_rocket_heat_insulating_paint");

        add(shapeless(GROUP_PAINT, new ItemStack(ModItems.ADVANCED_HEAT_INSULATING_PAINT),
                        new ItemStack(ModItems.BASIC_HEAT_INSULATING_PAINT),
                        ingotSteel(), ingotSteel(), ingotSteel(), ingotSteel()),
                "advanced_rocket_heat_insulating_paint");

        add(shapeless(GROUP_PAINT, new ItemStack(ModItems.ULTIMATE_HEAT_INSULATING_PAINT),
                        new ItemStack(ModItems.ADVANCED_HEAT_INSULATING_PAINT),
                        gemDiamond(), gemDiamond(), gemDiamond(), gemDiamond()),
                "ultimate_rocket_heat_insulating_paint");

        /* ==================================================================
         *  文档 10.14 ~ 10.16 耐腐蚀涂料：I 钢 / II 金 / III 钻石
         * ================================================================== */
        add(shapeless(GROUP_PAINT, new ItemStack(ModItems.BASIC_CORROSION_RESISTANT_PAINT),
                        new ItemStack(ModItems.BASIC_ROCKET_PAINT),
                        ingotSteel(), ingotSteel(), ingotSteel(), ingotSteel()),
                "basic_rocket_corrosion_resistant_paint");

        add(shapeless(GROUP_PAINT, new ItemStack(ModItems.ADVANCED_CORROSION_RESISTANT_PAINT),
                        new ItemStack(ModItems.BASIC_CORROSION_RESISTANT_PAINT),
                        ingotGold(), ingotGold(), ingotGold(), ingotGold()),
                "advanced_rocket_corrosion_resistant_paint");

        add(shapeless(GROUP_PAINT, new ItemStack(ModItems.ULTIMATE_CORROSION_RESISTANT_PAINT),
                        new ItemStack(ModItems.ADVANCED_CORROSION_RESISTANT_PAINT),
                        gemDiamond(), gemDiamond(), gemDiamond(), gemDiamond()),
                "ultimate_rocket_corrosion_resistant_paint");

        /* ==================================================================
         *  文档 10.17 碳—碳复合烧蚀层：终极涂料 + 8 份碳（煤 / 木炭都行）
         * ================================================================== */
        add(new ShapedOreRecipe(group(GROUP_PAINT),
                        new ItemStack(ModItems.CARBON_CARBON_ABLATION_LAYER),
                        "CCC",
                        "CUC",
                        "CCC",
                        'C', coalMaterial(),
                        'U', new ItemStack(ModItems.ULTIMATE_ROCKET_PAINT)),
                "carbon_carbon_composite_ablation_layer");
    }

    /* =====================================================================
     *  材料（矿物词典优先，全部走 doesOreNameExist 判断）
     * ===================================================================== */

    /**
     * 「外壳材料」（文档 6.1 / 6.2）：{@code blockSteel} -> {@code ingotSteel} -> 原版铁块。
     *
     * @return 矿物词典名（String）或退回的具体物品（ItemStack），可直接作为配方参数
     */
    public static Object shellMaterial() {
        return material(ORE_BLOCK_STEEL,
                material(ORE_INGOT_STEEL, new ItemStack(Blocks.IRON_BLOCK)));
    }

    /** 有该矿物词典就用词典名，否则退回具体物品。 */
    public static Object material(String oreName, Object fallback) {
        return OreDictionary.doesOreNameExist(oreName) ? oreName : fallback;
    }

    private static Object ingotSteel() {
        return material(ORE_INGOT_STEEL, new ItemStack(Items.IRON_INGOT));
    }

    private static Object ingotIron() {
        return material("ingotIron", new ItemStack(Items.IRON_INGOT));
    }

    private static Object ingotGold() {
        return material("ingotGold", new ItemStack(Items.GOLD_INGOT));
    }

    private static Object gemDiamond() {
        return material("gemDiamond", new ItemStack(Items.DIAMOND));
    }

    private static Object blockGlass() {
        return material("blockGlass", new ItemStack(Blocks.GLASS));
    }

    /** 碳：煤 / 木炭（矿物词典 {@code coal} 同时覆盖两者）。 */
    private static Object coalMaterial() {
        return material("coal", new ItemStack(Items.COAL, 1, 0));
    }

    /* =====================================================================
     *  工具
     * ===================================================================== */

    private static ResourceLocation group(String name) {
        return new ResourceLocation(Tags.MODID, name);
    }

    private static ShapelessOreRecipe shapeless(String groupName, ItemStack result, Object... inputs) {
        return new ShapelessOreRecipe(new ResourceLocation(Tags.MODID, groupName), result, inputs);
    }

    /** 注册一条配方，注册名为 {@code interstellar_travel:<name>}。 */
    private static void add(IRecipe recipe, String name) {
        recipe.setRegistryName(new ResourceLocation(Tags.MODID, name));
        ForgeRegistries.RECIPES.register(recipe);
    }
}
