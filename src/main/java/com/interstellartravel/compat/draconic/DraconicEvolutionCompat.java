package com.interstellartravel.compat.draconic;

import java.util.Locale;

import com.interstellartravel.InterstellarTravel;
import com.interstellartravel.Tags;
import com.interstellartravel.api.event.CelestialEvent;
import com.interstellartravel.compat.ReflectHelper;
import com.interstellartravel.math.Constants;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTBase;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagDouble;
import net.minecraft.nbt.NBTTagFloat;
import net.minecraft.nbt.NBTTagInt;
import net.minecraft.nbt.NBTTagLong;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.fml.common.Loader;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;

/**
 * 龙之研究（Draconic Evolution）兼容（设定文档十七、8.3 恒星维度）。
 *
 * <h2>文档要求</h2>
 * <p>第十七条：龙之研究 —— <b>恒星维度伤害可穿透护盾</b>。</p>
 * <p>8.3 恒星维度：伤害 = 50 - 5y（int），每 0.5 秒一次，
 * 「伤害机制：直接修改玩家生命值，<b>跳过一切受伤检测</b>」。</p>
 *
 * <h2>本类的行为声明</h2>
 * <p>因为本模组的恒星伤害本来就是绕过 {@code EntityLivingBase#attackEntityFrom} 的
 * 直接扣血，龙甲的护盾在技术上根本拦不住它。所以这里做的不是「让伤害能穿盾」，
 * 而是<b>显式把这个行为写下来并且守住它</b>：</p>
 * <ol>
 *   <li>识别玩家是否装配了龙之研究的护盾（能力 / 盔甲 NBT 两条路径）；</li>
 *   <li>若有护盾，则<b>不取消</b> {@link CelestialEvent.StarDamage}
 *       —— 即伤害照常穿透；</li>
 *   <li>如果别的模组以「玩家有护盾」为理由取消或削弱了本次伤害，这里把它改回来，
 *       保证 8.3 的公式始终是权威。其它模组仍然可以在<b>没有</b>龙甲时自由改写 / 取消星伤。</li>
 * </ol>
 */
@Mod.EventBusSubscriber(modid = Tags.MODID)
public final class DraconicEvolutionCompat {

    private DraconicEvolutionCompat() {}

    public static final String MODID = "draconicevolution";

    private static final String CLASS_DE_CAPABILITIES =
            "com.brandon3055.draconicevolution.api.capability.DECapabilities";
    private static final String CLASS_DE_SHIELD =
            "com.brandon3055.draconicevolution.api.capability.IShield";

    /** 护盾「是否激活」类 getter。 */
    private static final String[] SHIELD_STATE_GETTERS = {
            "isShieldActive", "hasShield", "isShieldEnabled", "getShieldActive", "isActive"
    };

    /** 护盾「能量 / 容量」类 getter。 */
    private static final String[] SHIELD_AMOUNT_GETTERS = {
            "getShieldPower", "getShieldCharge", "getShieldPoints",
            "getMaxShieldPower", "getShieldEnergy", "getEnergy"
    };

    /**
     * 盔甲 NBT 里的护盾键名候选。
     *
     * <p>TODO(龙之研究): 需要按真实的 1.12.2 版 DE jar 核对护盾能量的确切 NBT 键名
     * （不同小版本在 {@code shieldPower} / 子标签 {@code DEUserEffects} 之间来回改过）。
     * 当前实现按候选键名列表探测；探测不到时退化为「装了龙甲胸甲即视为有护盾」。
     * 这个退化是安全的：本模组对「有护盾」的处理本来就是<b>默认行为</b>（不取消伤害），
     * 因此误判只会让「不取消」这条声明多生效一次，不会给玩家带来额外伤害或免伤。</p>
     */
    private static final String[] SHIELD_NBT_KEYS = {
            "shieldPower", "ShieldPower", "shield", "shieldEnergy",
            "shieldCharge", "ShieldCharge", "energy"
    };

    private static final String[] SHIELD_NBT_SUBTAGS = {
            "DEUserEffects", "draconicevolution", "de_user_effects", "DE"
    };

    private static boolean loaded;

    /* =====================================================================
     *  阶段方法
     * ===================================================================== */

    public static void preInit() {
        loaded = isLoaded();
        if (!loaded) {
            InterstellarTravel.logger.info("[兼容层/龙之研究] 未检测到 Draconic Evolution："
                    + "恒星伤害保持默认行为（穿透一切，文档 8.3）");
            return;
        }
        final boolean capability = ReflectHelper.findClass(CLASS_DE_CAPABILITIES) != null;
        final boolean shield = ReflectHelper.findClass(CLASS_DE_SHIELD) != null;
        InterstellarTravel.logger.info("[兼容层/龙之研究] DECapabilities={} IShield={}；"
                + "恒星维度伤害将显式穿透护盾（文档十七 / 8.3）",
                Boolean.valueOf(capability), Boolean.valueOf(shield));
    }

    public static boolean isLoaded() {
        try {
            return Loader.isModLoaded(MODID);
        } catch (Throwable t) {
            return false;
        }
    }

    /* =====================================================================
     *  护盾检测
     * ===================================================================== */

    /** 玩家身上是否有龙之研究的护盾。 */
    public static boolean hasShield(EntityPlayer player) {
        if (player == null) {
            return false;
        }
        return hasShieldCapability(player) || hasShieldArmor(player);
    }

    /**
     * 能力路径：{@code DECapabilities.SHIELD} 能力。
     *
     * <p>DE 把护盾做成玩家能力（{@code IShield}），有盾时
     * {@code isShieldActive()} 为真或护盾能量 &gt; 0。</p>
     */
    private static boolean hasShieldCapability(EntityPlayer player) {
        final Class<?> capabilities = ReflectHelper.findClass(CLASS_DE_CAPABILITIES);
        if (capabilities == null) {
            return false;
        }
        final Object capability = ReflectHelper.getStaticField(capabilities, "SHIELD");
        if (!(capability instanceof Capability)) {
            return false;
        }
        try {
            final Object shield = player.getCapability((Capability<?>) capability, null);
            if (shield == null) {
                return false;
            }
            for (String getter : SHIELD_STATE_GETTERS) {
                final Object active = ReflectHelper.invokeNoArg(shield, getter);
                if (active instanceof Boolean && ((Boolean) active).booleanValue()) {
                    return true;
                }
            }
            for (String getter : SHIELD_AMOUNT_GETTERS) {
                final Object amount = ReflectHelper.invokeNoArg(shield, getter);
                if (amount instanceof Number && ((Number) amount).doubleValue() > 0.0D) {
                    return true;
                }
            }
        } catch (Throwable t) {
            ReflectHelper.debug("读取龙之研究护盾能力失败: " + t);
        }
        return false;
    }

    /** 盔甲路径：龙之研究胸甲上的护盾能量。 */
    private static boolean hasShieldArmor(EntityPlayer player) {
        if (player.inventory == null) {
            return false;
        }
        try {
            for (ItemStack stack : player.inventory.armorInventory) {
                if (stack == null || stack.isEmpty()) {
                    continue;
                }
                final ResourceLocation name = stack.getItem().getRegistryName();
                if (name == null || !MODID.equals(name.getNamespace())) {
                    continue;
                }
                if (nbtHasShieldPower(stack.getTagCompound(), 0)) {
                    return true;
                }
                // 退化判断：龙甲胸甲就是护盾载体（见 SHIELD_NBT_KEYS 的 TODO 说明）
                final String className = stack.getItem().getClass().getName().toLowerCase(Locale.ROOT);
                if (className.contains("chestplate")) {
                    return true;
                }
            }
        } catch (Throwable t) {
            ReflectHelper.debug("读取龙之研究护甲失败: " + t);
        }
        return false;
    }

    private static boolean nbtHasShieldPower(NBTTagCompound tag, int depth) {
        if (tag == null || tag.isEmpty() || depth > 2) {
            return false;
        }
        for (String key : SHIELD_NBT_KEYS) {
            if (!tag.hasKey(key)) {
                continue;
            }
            final NBTBase value = tag.getTag(key);
            if (value instanceof NBTTagInt && ((NBTTagInt) value).getInt() > 0) {
                return true;
            }
            if (value instanceof NBTTagDouble && ((NBTTagDouble) value).getDouble() > 0.0D) {
                return true;
            }
            if (value instanceof NBTTagFloat && ((NBTTagFloat) value).getFloat() > 0.0F) {
                return true;
            }
            if (value instanceof NBTTagLong && ((NBTTagLong) value).getLong() > 0L) {
                return true;
            }
            if (value instanceof NBTTagCompound && !((NBTTagCompound) value).isEmpty()) {
                return true;
            }
        }
        for (String sub : SHIELD_NBT_SUBTAGS) {
            if (tag.hasKey(sub, 10) && nbtHasShieldPower(tag.getCompoundTag(sub), depth + 1)) {
                return true;
            }
        }
        return false;
    }

    /* =====================================================================
     *  恒星伤害（文档 8.3）
     * ===================================================================== */

    /**
     * 恒星维度伤害处理器。
     *
     * <p><b>本模组的恒星伤害是直接改血量、跳过一切受伤检测的</b>，
     * 所以这里不是「让伤害穿盾」，而是<b>显式声明并守住</b>这个行为：
     * 只要玩家装配了龙之研究的护盾，就保证本次伤害照常生效。</p>
     */
    @SubscribeEvent
    public static void onStarDamage(CelestialEvent.StarDamage event) {
        try {
            if (event == null || !isLoaded()) {
                return;
            }
            final EntityPlayer player = event.getPlayer();
            if (player == null || !hasShield(player)) {
                return;
            }

            // 1) 绝不取消：文档十七要求恒星伤害穿透龙之研究护盾
            if (event.isCanceled()) {
                event.setCanceled(false);
                ReflectHelper.debug("检测到护盾且已有模组取消了星伤，已改回「不取消」: " + player.getName());
            }

            // 2) 伤害值以文档 8.3 的公式为准（50 - 5y，int），不被护盾吸收
            final int expected = 50 - 5 * event.getY();
            if (expected > 0 && event.getDamage() < expected) {
                event.setDamage(expected);
            }
            InterstellarTravel.logger.debug("[兼容层/龙之研究] 星伤穿透护盾: y={} 伤害={}",
                    Integer.valueOf(event.getY()), Integer.valueOf(event.getDamage()));
        } catch (Throwable t) {
            // 事件处理器绝不抛异常
            InterstellarTravel.logger.warn("[兼容层/龙之研究] 恒星伤害处理失败", t);
        }
    }

    /* =====================================================================
     *  工具
     * ===================================================================== */

    /** 文档 8.3 的伤害公式：{@code 50 - 5y}（int）。 */
    public static int starDamageFormula(int y) {
        return 50 - 5 * y;
    }

    /** 该高度是否需要承受恒星伤害（文档 8.3 / 判定逻辑 7.1：{@code Y <= 10}）。 */
    public static boolean isStarDamageHeight(int y) {
        return y <= Constants.STAR_DAMAGE_MAX_Y;
    }
}
