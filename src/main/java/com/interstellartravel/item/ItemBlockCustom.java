package com.interstellartravel.item;

import java.util.List;

import com.interstellartravel.Tags;
import com.interstellartravel.block.custom.BlockCustomBlock;

import net.minecraft.block.Block;
import net.minecraft.client.util.ITooltipFlag;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.text.TextFormatting;
import net.minecraft.util.text.translation.I18n;
import net.minecraft.world.World;

/**
 * 自定义方块的 ItemBlock（设定文档 9.12 / 11.5）。
 *
 * <p>自定义方块由玩家在「自定义方块编辑器」里创建，注册名形如
 * {@code interstellar_travel:custom_*}；它的显示名不可能写死在语言文件里，
 * 因此按以下优先级取名：</p>
 * <ol>
 *   <li>ItemStack NBT 的 {@value #NBT_CUSTOM_NAME}（编辑器把方块变成物品时写入）；</li>
 *   <li>{@link BlockCustomBlock#getDisplayName()}（方块自身记录的名字，文档 11.5 的「名称」栏）；</li>
 *   <li>{@link BlockCustomBlock#getCustomName()}；</li>
 *   <li>原版兜底（方块的本地化名）。</li>
 * </ol>
 *
 * <p>提示行给出文档 11.5 编辑器里的全部字段：硬度 / 亮度 / 材质 / 透明，
 * 以及编辑器另外写入的说明文字（NBT {@value #NBT_CUSTOM_HINT}）。</p>
 */
public class ItemBlockCustom extends ItemBlock {

    /** NBT 键：显示名（覆盖方块自身的名字）。 */
    public static final String NBT_CUSTOM_NAME = "CustomName";
    /** NBT 键：额外提示行。 */
    public static final String NBT_CUSTOM_HINT = "CustomHint";

    public ItemBlockCustom(Block block) {
        super(block);
        setHasSubtypes(false);
        setMaxDamage(0);
        // 创造模式标签页由方块自身决定（ItemBlock#getCreativeTab 会转发给方块）
    }

    /* =====================================================================
     *  NBT 存取（供方块编辑器 11.5 使用）
     * ===================================================================== */

    public static void setCustomName(ItemStack stack, String name) {
        setString(stack, NBT_CUSTOM_NAME, name);
    }

    public static String getCustomName(ItemStack stack) {
        return getString(stack, NBT_CUSTOM_NAME);
    }

    public static void setCustomHint(ItemStack stack, String hint) {
        setString(stack, NBT_CUSTOM_HINT, hint);
    }

    public static String getCustomHint(ItemStack stack) {
        return getString(stack, NBT_CUSTOM_HINT);
    }

    /* =====================================================================
     *  显示
     * ===================================================================== */

    @Override
    public String getItemStackDisplayName(ItemStack stack) {
        final String name = resolveName(stack);
        return (name == null || name.isEmpty()) ? super.getItemStackDisplayName(stack) : name;
    }

    @Override
    public void addInformation(ItemStack stack, World worldIn, List<String> tooltip,
                               ITooltipFlag flagIn) {
        if (getBlock() instanceof BlockCustomBlock) {
            final BlockCustomBlock custom = (BlockCustomBlock) getBlock();
            // 文档 11.5 编辑器字段：硬度 / 亮度 / 材质 / 透明
            tooltip.add(TextFormatting.AQUA + tr("tooltip.interstellar_travel.custom_block.hardness",
                    "硬度") + ": " + TextFormatting.WHITE + format(custom.getCustomHardness()));
            tooltip.add(TextFormatting.AQUA + tr("tooltip.interstellar_travel.custom_block.light",
                    "亮度") + ": " + TextFormatting.WHITE + custom.getCustomLight());
            tooltip.add(TextFormatting.AQUA + tr("tooltip.interstellar_travel.custom_block.material",
                    "材质") + ": " + TextFormatting.WHITE
                    + (custom.getMaterialKind() == null ? "STONE" : custom.getMaterialKind().getId()));
            tooltip.add(TextFormatting.AQUA + tr("tooltip.interstellar_travel.custom_block.transparent",
                    "透明") + ": " + TextFormatting.WHITE
                    + (custom.isTransparent()
                            ? tr("tooltip.interstellar_travel.custom_block.yes", "是")
                            : tr("tooltip.interstellar_travel.custom_block.no", "否")));
        }

        final String hint = getCustomHint(stack);
        if (hint != null && !hint.isEmpty()) {
            tooltip.add(TextFormatting.GRAY + hint);
        }
        tooltip.add(TextFormatting.DARK_GRAY + tr("tooltip.interstellar_travel.custom_block",
                "自定义方块：由方块编辑器创建，注册名 " + Tags.MODID + ":custom_*"));
    }

    /* =====================================================================
     *  工具
     * ===================================================================== */

    /** 按 NBT -> 方块显示名 -> 方块自定义名 的顺序取名。 */
    private String resolveName(ItemStack stack) {
        final String fromNbt = getCustomName(stack);
        if (fromNbt != null && !fromNbt.isEmpty()) {
            return fromNbt;
        }
        if (getBlock() instanceof BlockCustomBlock) {
            final BlockCustomBlock custom = (BlockCustomBlock) getBlock();
            if (custom.getDisplayName() != null && !custom.getDisplayName().isEmpty()) {
                return custom.getDisplayName();
            }
            if (custom.getCustomName() != null && !custom.getCustomName().isEmpty()) {
                return custom.getCustomName();
            }
        }
        return null;
    }

    private static void setString(ItemStack stack, String key, String value) {
        if (stack == null || stack.isEmpty()) {
            return;
        }
        NBTTagCompound tag = stack.getTagCompound();
        if (tag == null) {
            tag = new NBTTagCompound();
            stack.setTagCompound(tag);
        }
        if (value == null) {
            tag.removeTag(key);
        } else {
            tag.setString(key, value);
        }
    }

    private static String getString(ItemStack stack, String key) {
        if (stack == null || stack.isEmpty() || !stack.hasTagCompound()) {
            return "";
        }
        return stack.getTagCompound().getString(key);
    }

    private static String format(float value) {
        if (value == Math.floor(value)) {
            return String.valueOf((long) value);
        }
        return String.format(java.util.Locale.ROOT, "%.2f", value);
    }

    private static String tr(String key, String fallback) {
        return I18n.canTranslate(key) ? I18n.translateToLocal(key) : fallback;
    }
}
