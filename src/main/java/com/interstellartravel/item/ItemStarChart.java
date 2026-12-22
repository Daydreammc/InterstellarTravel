package com.interstellartravel.item;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import com.interstellartravel.Tags;
import com.interstellartravel.math.Constants;

import net.minecraft.client.util.ITooltipFlag;
import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.nbt.NBTTagString;
import net.minecraft.util.text.TextFormatting;
import net.minecraft.util.text.translation.I18n;
import net.minecraft.world.World;

/** Destination chart. Legacy route stacks are authorized by their final destination only. */
public class ItemStarChart extends Item {

    /** 起始星球 id。 */
    public static final String NBT_START = "StartBody";
    /** 终点星球 id。 */
    public static final String NBT_END = "EndBody";
    /** 航线（有序的天体 id 列表）。 */
    public static final String NBT_ROUTE = "Route";
    /** 可选显示名。 */
    public static final String NBT_NAME = "ChartName";

    public ItemStarChart() {
        setTranslationKey(Tags.MODID + ".star_chart");
        setMaxStackSize(1);
        setCreativeTab(CreativeTabs.TRANSPORTATION);
    }

    /* =====================================================================
     *  写入 / 读取
     * ===================================================================== */

    /**
     * 写入一条航线。
     *
     * <p>天体 id 一律使用本模组天体注册表 {@code api.celestial.ICelestialBody#getId()}
     * 的字符串形式（例如 {@code interstellar_travel:earth}）。</p>
     *
     * @param start 起始星球 id
     * @param end   终点星球 id
     * @param route 航线上的全部天体 id（有序；为 {@code null} 时退化为 [start, end]）
     */
    public static void writeTarget(ItemStack stack, String target, String name) {
        if (stack == null || stack.isEmpty()) return;
        NBTTagCompound tag = stack.getTagCompound();
        if (tag == null) { tag = new NBTTagCompound(); stack.setTagCompound(tag); }
        tag.removeTag(NBT_START);
        tag.removeTag(NBT_ROUTE);
        tag.removeTag(NBT_END);
        tag.setString("TargetBody", target == null ? "" : target);
        tag.setString(NBT_NAME, name == null || name.isEmpty() ? shortName(target) : name);
    }

    public static void writeRoute(ItemStack stack, String start, String end, List<String> route) {
        writeTarget(stack, end, shortName(end));
    }

    public static ItemStack create(String target, String name) {
        ItemStack chart = new ItemStack(com.interstellartravel.core.registry.ModItems.STAR_CHART);
        writeTarget(chart, target, name);
        return chart;
    }

    public static void migrateLegacy(ItemStack stack) {
        NBTTagCompound tag = tagOf(stack);
        if (tag == null || !tag.hasKey(NBT_END)) return;
        String target = getEndBody(stack);
        String name = readString(stack, NBT_NAME);
        if (name.equals(buildName(readString(stack, NBT_START), target))) name = shortName(target);
        writeTarget(stack, target, name);
    }

    public static ItemStack create(String start, String end, List<String> route) {
        ItemStack stack = new ItemStack(com.interstellartravel.core.registry.ModItems.STAR_CHART);
        writeRoute(stack, start, end, route);
        return stack;
    }

    public static String getStartBody(ItemStack stack) { return ""; }
    public static String getEndBody(ItemStack stack) {
        String target = readString(stack, "TargetBody");
        return target.isEmpty() ? readString(stack, NBT_END) : target;
    }
    public static List<String> getRoute(ItemStack stack) {
        return hasRoute(stack) ? Collections.singletonList(getEndBody(stack)) : Collections.emptyList();
    }
    public static boolean hasRoute(ItemStack stack) { return !getEndBody(stack).isEmpty(); }
    public static boolean isRouteFrom(ItemStack stack, String ignored) { return hasRoute(stack); }
    public static boolean isRouteTo(ItemStack stack, String id) { return hasRoute(stack) && getEndBody(stack).equals(id); }
    public static boolean routeContains(ItemStack stack, String id) { return isRouteTo(stack,id); }
    public static int routeLegs(ItemStack stack) { return 0; }
    public static String displayRoute(ItemStack stack) { return shortName(getEndBody(stack)); }

    @Override
    public String getItemStackDisplayName(ItemStack stack) {
        String name = readString(stack, NBT_NAME);
        return name.isEmpty() ? super.getItemStackDisplayName(stack) : name;
    }

    @Override
    public void addInformation(ItemStack stack, World worldIn, List<String> tooltip,
                               ITooltipFlag flagIn) {
        if (!Constants.starChartEnabled) {
            // 文档 7.3：starChart.enabled 控制是否启用航线图系统
            tooltip.add(TextFormatting.RED + tr("tooltip.interstellar_travel.star_chart.disabled",
                    "航线图系统已在配置中禁用（starChart.enabled = false）"));
            return;
        }
        if (!hasRoute(stack)) {
            tooltip.add(TextFormatting.GRAY + "空航线图：尚未记录目标星球");
            return;
        }
        tooltip.add(TextFormatting.GOLD + "目标星球: " + TextFormatting.WHITE + getEndBody(stack));
        tooltip.add(TextFormatting.DARK_GRAY + tr("tooltip.interstellar_travel.star_chart.slots",
                "必须放入飞船控制器的航行路线格中"));
        if (Constants.starChartRequired) {
            tooltip.add(TextFormatting.DARK_GRAY + tr("tooltip.interstellar_travel.star_chart.required",
                    "当前配置下星际航行必须持有航线图"));
        }
    }

    @Override
    public boolean hasEffect(ItemStack stack) {
        return hasRoute(stack);
    }

    /* ------------------------------------------------------------------ */

    /** 把 {@code interstellar_travel:earth} 收缩成 {@code earth}，便于提示行显示。 */
    private static String shortName(String bodyId) {
        if (bodyId == null || bodyId.isEmpty()) {
            return "?";
        }
        final int idx = bodyId.indexOf(':');
        return idx < 0 ? bodyId : bodyId.substring(idx + 1);
    }

    private static String buildName(String start, String end) {
        return shortName(start) + " → " + shortName(end);
    }

    private static NBTTagCompound tagOf(ItemStack stack) {
        if (stack == null || stack.isEmpty() || !stack.hasTagCompound()) {
            return null;
        }
        return stack.getTagCompound();
    }

    private static String readString(ItemStack stack, String key) {
        final NBTTagCompound tag = tagOf(stack);
        return tag == null ? "" : tag.getString(key);
    }

    private static String tr(String key, String fallback) {
        return I18n.canTranslate(key) ? I18n.translateToLocal(key) : fallback;
    }

    /*
     * TODO(星系): 航线图里的星球 id 取自本模组天体注册表（api.celestial.ICelestialBody#getId()），
     *             星系 / 星系附属的星球由 compat/galacticraft 兼容层在初始化时同步进来，
     *             本层（物品）只负责存取 id，不直接读取星系 API。
     */
}
