package com.interstellartravel.compat.crafttweaker;

import java.util.Iterator;

import com.interstellartravel.InterstellarTravel;
import com.interstellartravel.compat.ReflectHelper;

import net.minecraft.item.crafting.CraftingManager;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fml.common.Loader;

/**
 * CraftTweaker 兼容（设定文档十七：CraftTweaker —— 支持配方修改）。
 *
 * <h2>为什么不做 {@code @ZenRegister}</h2>
 * <p>要让 ZenScript 直接看到本模组的类，需要 {@code @ZenRegister} + {@code @ZenClass}，
 * 而那要求编译期存在 CraftTweaker 的注解类 —— 也就是<b>硬依赖</b>。
 * 本模组坚持「没有任何第三方依赖也能编译与启动」，因此改为
 * <b>集中式配方注册器</b>方案：</p>
 * <ul>
 *   <li>本模组所有配方都先登记进内部注册表（{@code com.interstellartravel.core.registry.ModRecipes}）；</li>
 *   <li>对外只暴露两个静态入口：{@link #removeRecipe(String)} 与
 *       {@link CrTOxygenRecipeBridge}，前者删除、后者新增氧气配方；</li>
 *   <li>整合包可以用最小的一个「胶水模组」或 CraftTweaker 的 {@code mods.} 加载器包一层，
 *       把这两个入口接进 ZenScript。</li>
 * </ul>
 *
 * <p>删除配方分两步：先试 CraftTweaker 自己的配方管理器（反射），
 * 失败则直接操作 Forge 的配方注册表（1.12.2 的标准做法）。</p>
 */
public final class CraftTweakerCompat {

    private CraftTweakerCompat() {}

    public static final String MODID = "crafttweaker";
    /** 更早的 CraftTweaker 分支用的 modid。 */
    public static final String MODID_LEGACY = "MineTweaker3";

    public static final String CLASS_CRAFTTWEAKER_API = "crafttweaker.CraftTweakerAPI";
    public static final String CLASS_RECIPE_MANAGER = "crafttweaker.api.recipes.IRecipeManager";

    private static boolean loaded;

    /** 本模组默认的氧气配方桥（内存实现）。 */
    private static final CrTOxygenRecipeBridge.Default OXYGEN_BRIDGE =
            new CrTOxygenRecipeBridge.Default();

    private static boolean bridgeRegistered;

    /* =====================================================================
     *  阶段方法
     * ===================================================================== */

    public static void preInit() {
        loaded = isLoaded();
        if (!loaded) {
            InterstellarTravel.logger.info("[兼容层/CraftTweaker] 未检测到 CraftTweaker："
                    + "配方仍可通过整合包直接调用 ModRecipes / CrTOxygenRecipeBridge 修改");
            return;
        }
        InterstellarTravel.logger.info("[兼容层/CraftTweaker] CraftTweakerAPI={} IRecipeManager={}",
                Boolean.valueOf(ReflectHelper.findClass(CLASS_CRAFTTWEAKER_API) != null),
                Boolean.valueOf(ReflectHelper.findClass(CLASS_RECIPE_MANAGER) != null));
    }

    public static void init() {
        // 把默认桥挂上去，让氧气机器从 init 起就能读到脚本 / 整合包写入的配方
        if (!bridgeRegistered) {
            CrTOxygenRecipeBridge.register(OXYGEN_BRIDGE);
            bridgeRegistered = true;
        }
    }

    public static void postInit() {
        registerZenScriptHooks();
    }

    /**
     * 注册 ZenScript 钩子。
     *
     * <pre>
     * TODO(CraftTweaker):
     *   1) {@code @ZenRegister} 需要编译期依赖 CraftTweaker API（见类注释），
     *      本模组改用「集中式配方注册器」（core/registry/ModRecipes）+ 本类的静态入口，
     *      因此这里不写任何 @Zen* 注解；
     *   2) 待办：随模组发一个 .zs 脚本（resources/assets/interstellar_travel/scripts/），
     *      用 CraftTweaker 的 {@code mods.} 加载器把以下调用暴露给脚本作者：
     *        - interstellar_travel.removeRecipe("minecraft:xxx")   -> 删除配方
     *        - interstellar_travel.oxygenLiquefier(gas, fluid, in, out)
     *        - interstellar_travel.oxygenVaporizer(fluid, gas, in, out)
     *      这需要 CraftTweaker 4.x 的 {@code IRecipeManager} / {@code IAction} 类型，
     *      也就是要把 CT 加进 compileOnly 依赖（build.gradle 里已留注释位置）。
     * </pre>
     */
    public static void registerZenScriptHooks() {
        if (!loaded) {
            ReflectHelper.debug("未装 CraftTweaker，跳过 ZenScript 钩子注册");
            return;
        }
        if (!bridgeRegistered) {
            CrTOxygenRecipeBridge.register(OXYGEN_BRIDGE);
            bridgeRegistered = true;
        }
        InterstellarTravel.logger.info("[兼容层/CraftTweaker] ZenScript 钩子就绪："
                + "removeRecipe(String) 与氧气配方桥（当前液化 {} 条 / 汽化 {} 条）",
                Integer.valueOf(CrTOxygenRecipeBridge.allLiquefierRecipes().size()),
                Integer.valueOf(CrTOxygenRecipeBridge.allVaporizerRecipes().size()));
    }

    /** CraftTweaker 是否安装。 */
    public static boolean isLoaded() {
        try {
            return Loader.isModLoaded(MODID) || Loader.isModLoaded(MODID_LEGACY);
        } catch (Throwable t) {
            return false;
        }
    }

    /* =====================================================================
     *  删除配方
     * ===================================================================== */

    /**
     * 按配方注册名删除一个配方（文档十七：支持配方修改）。
     *
     * <p>顺序：</p>
     * <ol>
     *   <li>反射 CraftTweaker 的配方管理器（{@code CraftTweakerAPI.recipes} 的
     *       {@code removeByRecipeName(String)}）；</li>
     *   <li>失败则直接操作 Forge 的 {@code CraftingManager.REGISTRY}
     *       —— 1.12.2 里移除工作台配方的标准做法是遍历并 {@code iterator.remove()}。</li>
     * </ol>
     *
     * @param recipeId 形如 {@code minecraft:cake}；省略命名空间时按 {@code minecraft:} 处理
     * @return 是否真的删掉了至少一条
     */
    public static boolean removeRecipe(String recipeId) {
        if (recipeId == null || recipeId.isEmpty()) {
            return false;
        }
        final boolean viaCraftTweaker = removeViaCraftTweaker(recipeId);
        final boolean viaForge = removeVanillaCraftingRecipe(toResourceLocation(recipeId));
        if (!viaCraftTweaker && !viaForge) {
            ReflectHelper.debug("没有找到要删除的配方: " + recipeId);
        }
        return viaCraftTweaker || viaForge;
    }

    private static boolean removeViaCraftTweaker(String recipeId) {
        final Class<?> api = ReflectHelper.findClass(CLASS_CRAFTTWEAKER_API);
        if (api == null) {
            return false;
        }
        Object recipeManager = ReflectHelper.getStaticField(api, "recipes");
        if (recipeManager == null) {
            recipeManager = ReflectHelper.invokeStatic(api, "getRecipeManager", null, null);
        }
        if (recipeManager == null) {
            recipeManager = ReflectHelper.invokeStatic(api, "getRecipes", null, null);
        }
        if (recipeManager == null) {
            return false;
        }
        for (String method : new String[] { "removeByRecipeName", "removeByName", "removeRecipe" }) {
            if (!ReflectHelper.hasMethod(recipeManager.getClass(), method, new Class<?>[] { String.class })) {
                continue;
            }
            ReflectHelper.invoke(recipeManager, method,
                    new Class<?>[] { String.class }, new Object[] { recipeId });
            InterstellarTravel.logger.info("[兼容层/CraftTweaker] 已通过 CraftTweaker {} 删除配方 {}",
                    method, recipeId);
            return true;
        }
        return false;
    }

    /**
     * 直接操作 Forge 的配方注册表。
     *
     * <p>全程反射 + {@link Iterable}，避免绑定 {@code CraftingManager.REGISTRY} 的具体泛型类型
     * （不同 Forge 版本它可能是 {@code RegistryNamespaced} 的包装器）。</p>
     */
    private static boolean removeVanillaCraftingRecipe(ResourceLocation id) {
        if (id == null) {
            return false;
        }
        try {
            final Object registry = ReflectHelper.getStaticField(CraftingManager.class, "REGISTRY");
            if (!(registry instanceof Iterable)) {
                return false;
            }
            boolean removed = false;
            final Iterator<?> iterator = ((Iterable<?>) registry).iterator();
            while (iterator.hasNext()) {
                final Object recipe = iterator.next();
                Object key = ReflectHelper.invokeNoArg(recipe, "getRegistryName");
                if (!(key instanceof ResourceLocation)) {
                    key = ReflectHelper.invoke(registry, "getNameForObject",
                            new Class<?>[] { Object.class }, new Object[] { recipe });
                }
                if (id.equals(key)) {
                    // 1.12.2 移除工作台配方的标准做法
                    iterator.remove();
                    removed = true;
                }
            }
            if (removed) {
                InterstellarTravel.logger.info("[兼容层/CraftTweaker] 已从配方注册表删除 {}", id);
            }
            return removed;
        } catch (Throwable t) {
            ReflectHelper.debug("删除配方失败 " + id + " : " + t);
            return false;
        }
    }

    private static ResourceLocation toResourceLocation(String recipeId) {
        try {
            return recipeId.indexOf(':') >= 0
                    ? new ResourceLocation(recipeId)
                    : new ResourceLocation("minecraft", recipeId);
        } catch (Throwable t) {
            ReflectHelper.debug("非法配方 id: " + recipeId);
            return null;
        }
    }

    /* =====================================================================
     *  氧气配方桥
     * ===================================================================== */

    /** 本模组默认的氧气配方桥（CraftTweaker 脚本 / 整合包往这里写配方）。 */
    public static CrTOxygenRecipeBridge.Default oxygenBridge() {
        if (!bridgeRegistered) {
            CrTOxygenRecipeBridge.register(OXYGEN_BRIDGE);
            bridgeRegistered = true;
        }
        return OXYGEN_BRIDGE;
    }
}
