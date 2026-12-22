package com.interstellartravel.compat.mekanism;

import com.interstellartravel.InterstellarTravel;
import com.interstellartravel.compat.ReflectHelper;

import net.minecraft.util.EnumFacing;
import net.minecraftforge.fml.common.Loader;

/**
 * Mekanism 兼容（设定文档十七：氧气液化机 / 汽化机兼容 MEK 气体 / 液体；
 * 判定逻辑 9.1 / 9.2）。
 *
 * <h2>文档 9.1「管道判定」</h2>
 * <pre>
 *   输入星系管道 ──► 输出其他模组识别的气体/液体
 *   输入其他管道 ──► 输出星系气体/液体
 *   输入输出能否同种管道？同种 -> 禁止，不同种 -> 允许
 * </pre>
 * <p>因此「Mekanism 气体」在本模组里被归类为 <b>其它管道</b>：当氧气机器接的是星系管道时，
 * 输出必须是 MEK 气体；当输入就是 MEK 管道时，输出必须回到星系气体/液体。
 * 这条互斥规则的统一落点在 {@code com.interstellartravel.compat.oxygen.OxygenPipeCompat}
 * （{@code decideOutputKind} / {@code isSamePipeKindAllowed} / {@code buildOutput}），
 * 本类只负责「把气体制成 MEK 的 GasStack 并塞进 MEK 的容器」。</p>
 *
 * <p>全部通过反射访问，因此本模组在没有 Mekanism 的环境里依然可以编译与加载。</p>
 */
public final class MekanismCompat {

    private MekanismCompat() {}

    public static final String MODID = "mekanism";

    public static final String CLASS_GAS = "mekanism.api.gas.Gas";
    public static final String CLASS_GAS_STACK = "mekanism.api.gas.GasStack";
    public static final String CLASS_GAS_REGISTRY = "mekanism.api.gas.GasRegistry";
    public static final String CLASS_GAS_HANDLER = "mekanism.api.gas.IGasHandler";
    public static final String CLASS_MEKANISM_API = "mekanism.api.MekanismAPI";

    /** MEK 气体的默认命名空间。 */
    public static final String MEKANISM_NAMESPACE = "mekanism";

    private static boolean loaded;
    /** 缓存的「MEK 是否认识这些气体」查询结果。 */
    private static final java.util.Map<String, Boolean> GAS_AVAILABLE =
            new java.util.concurrent.ConcurrentHashMap<String, Boolean>();

    /* =====================================================================
     *  阶段方法
     * ===================================================================== */

    public static void preInit() {
        loaded = isLoaded();
        if (!loaded) {
            InterstellarTravel.logger.info("[兼容层/Mekanism] 未检测到 Mekanism："
                    + "氧气机器将只使用星系气体/液体与自动注册的流体（文档 9.2 的否分支）");
            return;
        }
        final boolean gasRegistry = ReflectHelper.findClass(CLASS_GAS_REGISTRY) != null;
        final boolean gasStack = ReflectHelper.findClass(CLASS_GAS_STACK) != null;
        final boolean gasHandler = ReflectHelper.findClass(CLASS_GAS_HANDLER) != null;
        InterstellarTravel.logger.info("[兼容层/Mekanism] GasRegistry={} GasStack={} IGasHandler={}",
                Boolean.valueOf(gasRegistry), Boolean.valueOf(gasStack), Boolean.valueOf(gasHandler));
        if (!gasRegistry || !gasStack) {
            InterstellarTravel.logger.warn("[兼容层/Mekanism] Mekanism 气体 API 不完整，"
                    + "氧气机器将退化为自动注册流体");
        }
    }

    /** 统计 MEK 已注册的气体数量（仅用于日志）。 */
    public static void init() {
        if (!loaded) {
            return;
        }
        final int count = gasCount();
        InterstellarTravel.logger.info("[兼容层/Mekanism] 已注册气体 {} 种", Integer.valueOf(count));
    }

    /** Mekanism 的气体在 postInit 时才全部就绪，这里统一确认氧气 / 氢气是否可用。 */
    public static void postInit() {
        if (!loaded) {
            return;
        }
        for (String gas : new String[] { "oxygen", "hydrogen", "liquid_oxygen" }) {
            final boolean available = resolveGas(gas) != null;
            GAS_AVAILABLE.put(gas, Boolean.valueOf(available));
            ReflectHelper.debug("MEK 气体 " + gas + " 可用=" + available);
        }
        InterstellarTravel.logger.info("[兼容层/Mekanism] 氧气可用={}，氢可用={}",
                GAS_AVAILABLE.get("oxygen"), GAS_AVAILABLE.get("hydrogen"));
    }

    /* =====================================================================
     *  查询
     * ===================================================================== */

    public static boolean isLoaded() {
        try {
            return Loader.isModLoaded(MODID);
        } catch (Throwable t) {
            return false;
        }
    }

    /** 该名字的气体是否已经被 MEK 注册。 */
    public static boolean canProvideGas(String gasName) {
        if (!isLoaded() || gasName == null || gasName.isEmpty()) {
            return false;
        }
        final Boolean cached = GAS_AVAILABLE.get(gasName);
        if (cached != null) {
            return cached.booleanValue();
        }
        final boolean available = resolveGas(gasName) != null;
        GAS_AVAILABLE.put(gasName, Boolean.valueOf(available));
        return available;
    }

    /* =====================================================================
     *  Gas / GasStack
     * ===================================================================== */

    /**
     * 反射 Mekanism 的 {@code GasRegistry.getGas(String)}。
     *
     * <p>依次尝试 {@code mekanism:oxygen}、{@code oxygen} 两种写法，并覆盖
     * {@code GasRegistry} 同时提供「静态 getGas」与「实例 getGas + INSTANCE」两种形态。</p>
     */
    public static Object gas(String gasName) {
        return resolveGas(gasName);
    }

    private static Object resolveGas(String gasName) {
        if (!isLoaded() || gasName == null || gasName.isEmpty()) {
            return null;
        }
        final Class<?> registry = ReflectHelper.findClass(CLASS_GAS_REGISTRY);
        if (registry == null) {
            return null;
        }
        for (String candidate : nameCandidates(gasName)) {
            final Object gas = getGasFrom(registry, candidate);
            if (gas != null) {
                return gas;
            }
        }
        return null;
    }

    private static Object getGasFrom(Class<?> registry, String name) {
        Object gas = ReflectHelper.invokeStatic(registry, "getGas",
                new Class<?>[] { String.class }, new Object[] { name });
        if (gas != null) {
            return gas;
        }
        final Object instance = ReflectHelper.getStaticField(registry, "INSTANCE");
        if (instance != null) {
            gas = ReflectHelper.invoke(instance, "getGas",
                    new Class<?>[] { String.class }, new Object[] { name });
        }
        return gas;
    }

    private static String[] nameCandidates(String gasName) {
        if (gasName.indexOf(':') >= 0) {
            return new String[] { gasName, gasName.substring(gasName.indexOf(':') + 1) };
        }
        return new String[] { gasName, MEKANISM_NAMESPACE + ":" + gasName };
    }

    /**
     * 构造 Mekanism 的 {@code GasStack}（反射）。
     *
     * @return {@code GasStack} 实例；没有 Mekanism、气体不存在或数量 ≤ 0 时返回 {@code null}
     */
    public static Object gasStack(String gasName, int amount) {
        if (!isLoaded() || amount <= 0) {
            return null;
        }
        final Object gas = resolveGas(gasName);
        if (gas == null) {
            return null;
        }
        final Class<?> gasClass = ReflectHelper.findClass(CLASS_GAS);
        final Class<?> gasStackClass = ReflectHelper.findClass(CLASS_GAS_STACK);
        if (gasClass == null || gasStackClass == null) {
            return null;
        }
        return ReflectHelper.newInstance(gasStackClass,
                new Class<?>[] { gasClass, int.class },
                new Object[] { gas, Integer.valueOf(amount) });
    }

    /** 读取一个 GasStack 的气体注册名，例如 {@code mekanism:oxygen}。 */
    public static String gasNameOf(Object gasStack) {
        if (gasStack == null) {
            return null;
        }
        final Object gas = ReflectHelper.invokeNoArg(gasStack, "getGas");
        if (gas == null) {
            return null;
        }
        final Object name = ReflectHelper.invokeFirst(gas, "getName", "getTranslationKey");
        return name instanceof String ? (String) name : null;
    }

    /** GasStack 里的气体数量。 */
    public static int gasAmountOf(Object gasStack) {
        return ReflectHelper.asInt(ReflectHelper.getField(gasStack, "amount"), 0);
    }

    /* =====================================================================
     *  输出到 MEK 容器
     * ===================================================================== */

    /**
     * 可行性检查：MEK 是否能把该气体制成 GasStack（文档 9.2 的「有 MEK？」分支）。
     */
    public static boolean outputAsMekanismGas(String gasName, int amount) {
        return gasStack(gasName, amount) != null;
    }

    /**
     * 把一个气体输出到 MEK 的气体容器（{@code IGasHandler}）。
     *
     * <p>优先调用 {@code receiveGas(EnumFacing, GasStack, boolean)}；
     * 先以 {@code doTransfer = false} 试探，只有容器「全部接收」时才真正传输。</p>
     *
     * @param gasHandler MEK 的 {@code IGasHandler} 实例（反射拿到，因此类型是 {@link Object}）
     * @return 是否成功输出
     */
    public static boolean outputAsMekanismGas(Object gasHandler, String gasName, int amount) {
        if (gasHandler == null) {
            return false;
        }
        final Object stack = gasStack(gasName, amount);
        if (stack == null) {
            return false;
        }
        final Class<?> gasStackClass = ReflectHelper.findClass(CLASS_GAS_STACK);
        if (gasStackClass == null) {
            return false;
        }

        // 主签名：receiveGas(EnumFacing, GasStack, boolean)
        final Class<?>[] withSide = { EnumFacing.class, gasStackClass, boolean.class };
        if (ReflectHelper.hasMethod(gasHandler.getClass(), "receiveGas", withSide)) {
            // 侧面候选：null（无侧面概念）与 UP（MEK 管道默认从上方接入）
            for (EnumFacing side : new EnumFacing[] {null, EnumFacing.UP, EnumFacing.NORTH}) {
                Object accepted = ReflectHelper.invoke(gasHandler, "receiveGas", withSide,
                        new Object[] {side, stack, Boolean.FALSE});
                if (ReflectHelper.asInt(accepted, 0) >= amount) {
                    Object sent = ReflectHelper.invoke(gasHandler, "receiveGas", withSide,
                            new Object[] {side, stack, Boolean.TRUE});
                    return ReflectHelper.asInt(sent, 0) >= amount;
                }
            }
        }
        return false;
    }

    /**
     * 从 MEK 容器抽取气体（氧气液化机的输入端会用得上）。
     *
     * <p>反射 {@code drawGas(EnumFacing, int, boolean)}，失败返回 {@code null}。</p>
     */
    public static Object drawGas(Object gasHandler, int amount, boolean doTransfer) {
        if (gasHandler == null || amount <= 0) {
            return null;
        }
        final Class<?>[] sig = { EnumFacing.class, int.class, boolean.class };
        if (!ReflectHelper.hasMethod(gasHandler.getClass(), "drawGas", sig)) {
            return null;
        }
        final Object result = ReflectHelper.invoke(gasHandler, "drawGas", sig,
                new Object[] { null, Integer.valueOf(amount), Boolean.valueOf(doTransfer) });
        return result;
    }

    /* =====================================================================
     *  工具
     * ===================================================================== */

    private static int gasCount() {
        final Class<?> registry = ReflectHelper.findClass(CLASS_GAS_REGISTRY);
        if (registry == null) {
            return 0;
        }
        Object gases = ReflectHelper.invokeStatic(registry, "getGases", null, null);
        if (gases == null) {
            gases = ReflectHelper.getStaticField(registry, "GASES");
        }
        if (gases == null) {
            gases = ReflectHelper.getStaticField(registry, "gasRegistry");
        }
        return ReflectHelper.asList(gases).size();
    }
}
