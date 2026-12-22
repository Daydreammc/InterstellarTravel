package com.interstellartravel.item;

import java.util.List;
import java.util.UUID;

import com.interstellartravel.InterstellarTravel;
import com.interstellartravel.Tags;
import com.interstellartravel.api.InterstellarTravelAPI;
import com.interstellartravel.api.ship.IShip;
import com.interstellartravel.core.GuiIds;

import net.minecraft.client.util.ITooltipFlag;
import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Items;
import net.minecraft.init.SoundEvents;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.ActionResult;
import net.minecraft.util.EnumActionResult;
import net.minecraft.util.EnumHand;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.TextComponentString;
import net.minecraft.util.text.TextFormatting;
import net.minecraft.util.text.translation.I18n;
import net.minecraft.world.World;

/**
 * 飞船呼叫器（设定文档 10.6，注册名 {@code interstellar_travel:ship_caller}）。
 *
 * <p>功能：</p>
 * <ul>
 *   <li>呼叫飞船自动航行至玩家所在星球（目标：玩家在星球 → 该星球停泊轨道；玩家在太空 → 最近星球）；</li>
 *   <li>GUI 见文档 11.8 / 7.5 / {@link GuiIds#SHIP_CALLER}：列出可用飞船、距离、状态；</li>
 *   <li>末影燃料：1 末影珍珠 = 1 点末影燃料，1 点末影燃料 = 传送到飞船控制器前。</li>
 * </ul>
 *
 * <h2>NBT 结构</h2>
 * <pre>
 * ship_caller
 *   ├── EnderFuel   3                                    // 末影燃料点数
 *   └── SelectedShip "6c1a...-..."                       // 选中的飞船 UUID
 * </pre>
 *
 * <h2>操作方式</h2>
 * <ul>
 *   <li><b>右键</b>：打开飞船呼叫器 GUI；</li>
 *   <li><b>潜行 + 右键</b>：把手上的末影珍珠直接兑换成末影燃料（GUI 里的「➕ 添加燃料」按钮等价）。</li>
 * </ul>
 */
public class ItemShipCaller extends Item {

    /** 末影燃料点数。 */
    public static final String NBT_ENDER_FUEL = "EnderFuel";
    /** 选中的飞船 UUID。 */
    public static final String NBT_SELECTED_SHIP = "SelectedShip";

    /** 文档 7.4：1 末影珍珠 = 1 末影燃料。 */
    public static final int ENDER_FUEL_PER_PEARL = 1;
    /** 判定逻辑 5.4：传送到飞船控制器前需要 1 点末影燃料。 */
    public static final int ENDER_FUEL_PER_TELEPORT = 1;
    /** 末影燃料上限【推导参数：文档未给出，取一组珍珠的量】。 */
    public static final int MAX_ENDER_FUEL = 64;

    public ItemShipCaller() {
        setTranslationKey(Tags.MODID + ".ship_caller");
        setMaxStackSize(1);
        setCreativeTab(CreativeTabs.TRANSPORTATION);
    }

    /* =====================================================================
     *  使用
     * ===================================================================== */

    @Override
    public ActionResult<ItemStack> onItemRightClick(World world, EntityPlayer player, EnumHand hand) {
        final ItemStack stack = player.getHeldItem(hand);

        if (player.isSneaking()) {
            // 潜行：末影珍珠 -> 末影燃料
            if (!world.isRemote) {
                final int added = takeEnderPearlsFromInventory(player);
                if (added > 0) {
                    final int accepted = addEnderFuel(stack, added);
                    if (accepted <= 0) {
                        // 燃料已满：把珍珠还回去，避免白白吃掉
                        giveBack(player, new ItemStack(Items.ENDER_PEARL, added));
                        message(player, "tooltip.interstellar_travel.ship_caller.full",
                                "末影燃料已满（" + MAX_ENDER_FUEL + " 点）");
                    } else {
                        if (accepted < added) {
                            giveBack(player, new ItemStack(Items.ENDER_PEARL, added - accepted));
                        }
                        world.playSound(null, player.posX, player.posY, player.posZ,
                                SoundEvents.ENTITY_ITEM_PICKUP, SoundCategory.PLAYERS, 0.8F, 1.2F);
                        message(player, "tooltip.interstellar_travel.ship_caller.added",
                                "末影燃料 +" + accepted + "（当前 " + getEnderFuel(stack) + " 点）");
                    }
                } else {
                    message(player, "tooltip.interstellar_travel.ship_caller.no_pearl",
                            "背包里没有末影珍珠（1 末影珍珠 = 1 末影燃料）");
                }
            }
            return new ActionResult<ItemStack>(EnumActionResult.SUCCESS, stack);
        }

        // 右键打开飞船呼叫器 GUI
        final BlockPos pos = player.getPosition();
        InterstellarTravel.proxy.openGui(GuiIds.SHIP_CALLER, player, pos);
        return new ActionResult<ItemStack>(EnumActionResult.SUCCESS, stack);
    }

    /* =====================================================================
     *  末影燃料
     * ===================================================================== */

    public static int getEnderFuel(ItemStack stack) {
        final NBTTagCompound tag = tagOf(stack);
        return tag == null ? 0 : Math.max(0, tag.getInteger(NBT_ENDER_FUEL));
    }

    public static void setEnderFuel(ItemStack stack, int amount) {
        final NBTTagCompound tag = tagOfOrCreate(stack);
        if (tag == null) {
            return;
        }
        tag.setInteger(NBT_ENDER_FUEL, Math.max(0, Math.min(amount, MAX_ENDER_FUEL)));
    }

    /** 增加末影燃料，返回实际接受的点数。 */
    public static int addEnderFuel(ItemStack stack, int amount) {
        if (amount <= 0) {
            return 0;
        }
        final int current = getEnderFuel(stack);
        final int accepted = Math.min(amount, MAX_ENDER_FUEL - current);
        if (accepted > 0) {
            setEnderFuel(stack, current + accepted);
        }
        return accepted;
    }

    /**
     * 消耗末影燃料。
     *
     * @return 是否消耗成功
     */
    public static boolean consumeEnderFuel(ItemStack stack, int amount) {
        if (amount <= 0) {
            return true;
        }
        final int current = getEnderFuel(stack);
        if (current < amount) {
            return false;
        }
        setEnderFuel(stack, current - amount);
        return true;
    }

    /** 判定逻辑 5.4：末影燃料 ≥ 1 才可以传送到飞船控制器前。 */
    public static boolean isTeleportReady(ItemStack stack) {
        return getEnderFuel(stack) >= ENDER_FUEL_PER_TELEPORT;
    }

    /**
     * 判定逻辑 5.4 的「消耗 1 点末影燃料」这一半：校验飞船可用后扣掉燃料。
     *
     * <p>真正的传送（落点 = 飞船控制器前方）由方块 / 飞船层执行，见下方 TODO(集成)；
     * GUI 的「📡 传送到飞船」按钮应当先调用本方法，成功后再让方块层把玩家送过去。</p>
     *
     * @return 实际消耗的点数，0 表示条件不满足（燃料不足 / 未选飞船 / 飞船不可见）
     */
    public static int tryConsumeForTeleport(ItemStack stack, EntityPlayer player) {
        if (!isTeleportReady(stack)) {
            return 0;
        }
        final UUID shipId = getSelectedShip(stack);
        if (shipId == null) {
            return 0;
        }
        try {
            final IShip ship = InterstellarTravelAPI.ships().get(shipId);
            if (ship == null || ship.isDestroyed() || !ship.isVisibleTo(player.getUniqueID())) {
                return 0;
            }
        } catch (Throwable t) {
            // 注册表尚未初始化（例如在没有服务的环境下调用）
            return 0;
        }
        if (!consumeEnderFuel(stack, ENDER_FUEL_PER_TELEPORT)) {
            return 0;
        }
        return ENDER_FUEL_PER_TELEPORT;
        /*
         * TODO(集成): 传送落点（飞船控制器前方的安全方块位置）由飞船 / 控制器方块层给出，
         *             本层只负责末影燃料的扣减与飞船可见性校验。
         */
    }

    /* =====================================================================
     *  选中的飞船
     * ===================================================================== */

    public static UUID getSelectedShip(ItemStack stack) {
        final NBTTagCompound tag = tagOf(stack);
        if (tag == null || !tag.hasKey(NBT_SELECTED_SHIP)) {
            return null;
        }
        try {
            return UUID.fromString(tag.getString(NBT_SELECTED_SHIP));
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    public static void setSelectedShip(ItemStack stack, UUID shipId) {
        final NBTTagCompound tag = tagOfOrCreate(stack);
        if (tag == null) {
            return;
        }
        if (shipId == null) {
            tag.removeTag(NBT_SELECTED_SHIP);
        } else {
            tag.setString(NBT_SELECTED_SHIP, shipId.toString());
        }
    }

    /* =====================================================================
     *  显示
     * ===================================================================== */

    @Override
    public void addInformation(ItemStack stack, World worldIn, List<String> tooltip,
                               ITooltipFlag flagIn) {
        tooltip.add(TextFormatting.GOLD + tr("tooltip.interstellar_travel.ship_caller.title",
                "呼叫飞船自动航行至你所在的星球"));
        tooltip.add(TextFormatting.AQUA + tr("tooltip.interstellar_travel.ship_caller.ender_fuel",
                "末影燃料") + ": " + TextFormatting.WHITE + getEnderFuel(stack)
                + " / " + MAX_ENDER_FUEL + " " + tr("tooltip.interstellar_travel.ship_caller.points", "点"));

        final UUID shipId = getSelectedShip(stack);
        tooltip.add(TextFormatting.AQUA + tr("tooltip.interstellar_travel.ship_caller.selected",
                "选中飞船") + ": " + TextFormatting.WHITE
                + (shipId == null ? tr("tooltip.interstellar_travel.ship_caller.none", "未选择") : shipId.toString()));

        tooltip.add(TextFormatting.DARK_GRAY + tr("tooltip.interstellar_travel.ship_caller.hint",
                "右键打开界面；潜行 + 右键用末影珍珠补充燃料"));
        tooltip.add(TextFormatting.DARK_GRAY + tr("tooltip.interstellar_travel.ship_caller.rate",
                "1 末影珍珠 = 1 末影燃料 = 传送到飞船控制器前（判定 5.4）"));

        /*
         * TODO(星系): 「玩家在星球 → 该星球停泊轨道；玩家在太空 → 最近星球」需要知道玩家当前所处的
         *             星系星球 / 空间站维度，这部分要读星系 API（GCPlayerStats / CelestialBody），
         *             由 compat/galacticraft 兼容层提供；本层只保存末影燃料与选中的飞船。
         */
    }

    /* =====================================================================
     *  工具
     * ===================================================================== */

    /** 从背包里取走全部末影珍珠，返回取走的数量。 */
    private static int takeEnderPearlsFromInventory(EntityPlayer player) {
        int taken = 0;
        for (int i = 0; i < player.inventory.mainInventory.size(); i++) {
            final ItemStack slot = player.inventory.mainInventory.get(i);
            if (!slot.isEmpty() && slot.getItem() == Items.ENDER_PEARL) {
                taken += slot.getCount();
                slot.setCount(0);
            }
        }
        // 副手也一起算上，避免玩家举着珍珠却提示「没有末影珍珠」
        final ItemStack offHand = player.getHeldItemOffhand();
        if (!offHand.isEmpty() && offHand.getItem() == Items.ENDER_PEARL) {
            taken += offHand.getCount();
            offHand.setCount(0);
        }
        return taken;
    }

    /** 燃料溢出时把多取的珍珠还给玩家。 */
    private static void giveBack(EntityPlayer player, ItemStack stack) {
        if (stack.isEmpty()) {
            return;
        }
        if (!player.inventory.addItemStackToInventory(stack)) {
            player.dropItem(stack, false);
        }
    }

    private static void message(EntityPlayer player, String key, String fallback) {
        player.sendStatusMessage(new TextComponentString(tr(key, fallback)), true);
    }

    private static NBTTagCompound tagOf(ItemStack stack) {
        if (stack == null || stack.isEmpty() || !stack.hasTagCompound()) {
            return null;
        }
        return stack.getTagCompound();
    }

    private static NBTTagCompound tagOfOrCreate(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return null;
        }
        NBTTagCompound tag = stack.getTagCompound();
        if (tag == null) {
            tag = new NBTTagCompound();
            stack.setTagCompound(tag);
        }
        return tag;
    }

    private static String tr(String key, String fallback) {
        return I18n.canTranslate(key) ? I18n.translateToLocal(key) : fallback;
    }
}
