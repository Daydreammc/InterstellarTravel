package com.interstellartravel.item;

import java.util.List;
import java.util.Locale;

import com.interstellartravel.Tags;
import com.interstellartravel.api.mass.BlockMassRegistry;
import com.interstellartravel.math.Constants;
import com.interstellartravel.math.MassMath;

import net.minecraft.client.util.ITooltipFlag;
import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.NonNullList;
import net.minecraft.util.text.TextFormatting;
import net.minecraft.util.text.translation.I18n;
import net.minecraft.world.World;

/**
 * 火箭部件物品（设定文档 10.7，注册名 {@code interstellar_travel:rocket_part}）。
 *
 * <table border="1">
 *   <caption>meta 与部件类型</caption>
 *   <tr><th>meta</th><th>部件</th><th>制作方式</th></tr>
 *   <tr><td>0</td><td>火箭头部 HEAD</td><td>7×7 火箭配件制作台（外壳材料铺满）</td></tr>
 *   <tr><td>1</td><td>火箭箭体 BODY</td><td>3×3 火箭配件制作台（长度固定为 1）</td></tr>
 *   <tr><td>2</td><td>燃料箱 FUEL_TANK</td><td>工作台（中间一列 3 个外壳材料，长度固定为 1）</td></tr>
 *   <tr><td>3</td><td>火箭发动机 ENGINE</td><td>工作台（长度 1）</td></tr>
 *   <tr><td>4</td><td>助推器 BOOSTER</td><td>工作台（最多 4 个）</td></tr>
 * </table>
 *
 * <h2>数值来源（不在这里另写公式）</h2>
 * <ul>
 *   <li>推力：发动机取配置 {@code rocket.engine.power}、助推器取 {@code rocket.booster.power}
 *       （运行时字段 {@link Constants#rocketEnginePower} / {@link Constants#rocketBoosterPower}）；</li>
 *   <li>燃料箱容量：{@link MassMath#tankCapacity(int)}；</li>
 *   <li>质量：{@link BlockMassRegistry#getDefaultBlockMass()}（配置 {@code ship.defaultBlockMass}）
 *       × 本部件的等效方块数。等效方块数文档未给出，属于【推导参数】，集中在
 *       {@link PartType#getMassFactor()} 便于调整。</li>
 * </ul>
 */
public class ItemRocketPart extends Item {

    /* ---------------- meta ---------------- */

    /** 火箭头部。 */
    public static final int META_HEAD = 0;
    /** 火箭箭体。 */
    public static final int META_BODY = 1;
    /** 燃料箱。 */
    public static final int META_FUEL_TANK = 2;
    /** 火箭发动机。 */
    public static final int META_ENGINE = 3;
    /** 助推器。 */
    public static final int META_BOOSTER = 4;
    /** 部件种类数量。 */
    public static final int PART_COUNT = 5;

    /** 文档 6.1：助推器最多 4 个。 */
    public static final int MAX_BOOSTERS = 4;
    /** 文档 6.1：箭体 / 燃料箱 / 发动机的长度固定为 1。 */
    public static final int PART_LENGTH = 1;

    /** 部件类型。 */
    public enum PartType {
        /** 0 火箭头部（7×7 制作，外壳材料铺满）。 */
        HEAD(META_HEAD, "head", 8.0D),
        /** 1 火箭箭体（3×3 制作，长度固定为 1）。 */
        BODY(META_BODY, "body", 4.0D),
        /** 2 燃料箱（工作台，中间一列外壳材料）。 */
        FUEL_TANK(META_FUEL_TANK, "fuel_tank", 6.0D),
        /** 3 火箭发动机（工作台，长度 1）。 */
        ENGINE(META_ENGINE, "engine", 10.0D),
        /** 4 助推器（工作台，最多 4 个）。 */
        BOOSTER(META_BOOSTER, "booster", 3.0D);

        private final int meta;
        private final String key;
        private final double massFactor;

        PartType(int meta, String key, double massFactor) {
            this.meta = meta;
            this.key = key;
            this.massFactor = massFactor;
        }

        public int getMeta() {
            return meta;
        }

        /** 语言文件 key 的后缀，例如 {@code head}。 */
        public String getKey() {
            return key;
        }

        /**
         * 等效方块数【推导参数：文档只给出「Σ(方块质量)」，未定义单个部件的质量】。
         */
        public double getMassFactor() {
            return massFactor;
        }

        /** 质量（t）= 配置的单块默认质量 × 等效方块数。 */
        public double getMass() {
            return BlockMassRegistry.getDefaultBlockMass() * massFactor;
        }

        /**
         * 推力。文档 6.4 / 6.5：推力 = Σ(发动机) + Σ(助推器)；
         * 发动机取 {@code rocket.engine.power}，助推器取 {@code rocket.booster.power}。
         */
        public double getThrust() {
            switch (this) {
                case ENGINE:
                    return Constants.rocketEnginePower;
                case BOOSTER:
                    return Constants.rocketBoosterPower;
                default:
                    return 0.0D;
            }
        }

        /**
         * 燃料箱容量（mB）。单个燃料箱的容量由 fuel.tankCapacityMb 控制。
         */
        public long getFuelCapacity() {
            return this == FUEL_TANK ? MassMath.tankCapacity(PART_LENGTH) : 0L;
        }

        /** 是否是产生推力的部件。 */
        public boolean isPropulsion() {
            return this == ENGINE || this == BOOSTER;
        }

        /** 是否是外壳类部件（头部 / 箭体 / 燃料箱）。 */
        public boolean isHull() {
            return this == HEAD || this == BODY || this == FUEL_TANK;
        }

        /** meta -> 类型；越界返回 {@code null}。 */
        public static PartType byMeta(int meta) {
            for (PartType type : values()) {
                if (type.meta == meta) {
                    return type;
                }
            }
            return null;
        }
    }

    public ItemRocketPart() {
        setTranslationKey(Tags.MODID + ".rocket_part");
        setMaxDamage(0);
        setHasSubtypes(true);
        setMaxStackSize(64);
        setCreativeTab(CreativeTabs.TRANSPORTATION);
    }

    /* =====================================================================
     *  meta <-> 类型
     * ===================================================================== */

    public static PartType typeOf(int meta) {
        return PartType.byMeta(meta);
    }

    public static PartType typeOf(ItemStack stack) {
        return (stack == null || stack.isEmpty()) ? null : PartType.byMeta(stack.getMetadata());
    }

    /** 造一个指定类型的部件物品。 */
    public static ItemStack create(PartType type, int count) {
        if (type == null) {
            return ItemStack.EMPTY;
        }
        return new ItemStack(com.interstellartravel.core.registry.ModItems.ROCKET_PART,
                Math.max(1, count), type.getMeta());
    }

    /** 火箭头部的等效方块数（7×7 铺满外壳的粗估），供制作台计算材料量。 */
    public static int headShellCount() {
        return 49;
    }

    /* =====================================================================
     *  显示
     * ===================================================================== */

    @Override
    public String getTranslationKey(ItemStack stack) {
        final PartType type = typeOf(stack);
        return type == null ? getTranslationKey() : getTranslationKey() + "." + type.getKey();
    }

    @Override
    public void getSubItems(CreativeTabs tab, NonNullList<ItemStack> items) {
        if (!isInCreativeTab(tab)) {
            return;
        }
        // 文档 10.7：头部 / 箭体 / 燃料箱 / 发动机 / 助推器共 5 种
        for (PartType type : PartType.values()) {
            items.add(new ItemStack(this, 1, type.getMeta()));
        }
    }

    @Override
    public void addInformation(ItemStack stack, World worldIn, List<String> tooltip,
                               ITooltipFlag flagIn) {
        String material=com.interstellartravel.ShellMaterials.shell(stack);
        if(!material.isEmpty())tooltip.add(material+String.format("  #%06X",com.interstellartravel.ShellMaterials.color(material)));
        final PartType type = typeOf(stack);
        if (type == null) {
            tooltip.add(TextFormatting.RED + tr("tooltip.interstellar_travel.rocket_part.unknown",
                    "未知火箭部件"));
            return;
        }
        tooltip.add(TextFormatting.GOLD + typeName(type));

        if (type.isPropulsion()) {
            tooltip.add(TextFormatting.AQUA + tr("tooltip.interstellar_travel.rocket_part.thrust",
                    "推力") + ": " + TextFormatting.WHITE + format(type.getThrust()));
        }
        if (type == PartType.FUEL_TANK) {
            tooltip.add(TextFormatting.AQUA + tr("tooltip.interstellar_travel.rocket_part.capacity",
                    "燃料容量") + ": " + TextFormatting.WHITE + type.getFuelCapacity() + " mB");
        }
        tooltip.add(TextFormatting.AQUA + tr("tooltip.interstellar_travel.rocket_part.mass",
                "质量") + ": " + TextFormatting.WHITE + format(type.getMass()) + " t");

        tooltip.add(TextFormatting.DARK_GRAY + craftHint(type));

        switch (type) {
            case HEAD:
                // 文档 6.7：火箭头部在降落时挂载星系的降落伞模型
                tooltip.add(TextFormatting.DARK_GRAY + tr(
                        "tooltip.interstellar_travel.rocket_part.head_rule",
                        "外壳材料铺满 7×7 火箭配件制作台；降落时挂载降落伞"));
                break;
            case BODY:
                tooltip.add(TextFormatting.DARK_GRAY + tr(
                        "tooltip.interstellar_travel.rocket_part.body_rule",
                        "3×3 火箭配件制作台；长度固定为 1；箭体数量 = 燃料箱数量 + 发动机数量"));
                break;
            case BOOSTER:
                tooltip.add(TextFormatting.DARK_GRAY + tr(
                        "tooltip.interstellar_travel.rocket_part.booster_rule",
                        "仅可装在最下面一节箭体，最多 4 个"));
                break;
            default:
                break;
        }
    }

    private static String craftHint(PartType type) {
        switch (type) {
            case HEAD:
            case BODY:
                return tr("tooltip.interstellar_travel.rocket_part.tool_assembler",
                        "在火箭配件制作台制作");
            default:
                return tr("tooltip.interstellar_travel.rocket_part.tool_workbench",
                        "在工作台制作");
        }
    }

    private static String typeName(PartType type) {
        final String key = "item." + Tags.MODID + ".rocket_part." + type.getKey();
        if (I18n.canTranslate(key)) {
            return I18n.translateToLocal(key);
        }
        switch (type) {
            case HEAD: return "火箭头部";
            case BODY: return "火箭箭体";
            case FUEL_TANK: return "燃料箱";
            case ENGINE: return "火箭发动机";
            case BOOSTER: return "助推器";
            default: return type.getKey();
        }
    }

    private static String format(double value) {
        if (value == Math.floor(value) && !Double.isInfinite(value)) {
            return String.valueOf((long) value);
        }
        return String.format(Locale.ROOT, "%.3f", value);
    }

    private static String tr(String key, String fallback) {
        return I18n.canTranslate(key) ? I18n.translateToLocal(key) : fallback;
    }

    /*
     * TODO(星系): 文档 6.7 / 13.4 要求火箭头部在降落阶段挂载星系的降落伞模型，
     *             该模型与渲染属于 entity/render 层，需要星系 API（micdoodle8.mods.galacticraft.*），
     *             本物品层只提供 HEAD 部件本身。
     */
}
