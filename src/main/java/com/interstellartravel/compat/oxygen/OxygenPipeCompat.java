package com.interstellartravel.compat.oxygen;

import java.util.Locale;

import com.interstellartravel.InterstellarTravel;
import com.interstellartravel.Tags;
import com.interstellartravel.compat.ReflectHelper;
import com.interstellartravel.compat.galacticraft.GalacticraftCompat;
import com.interstellartravel.compat.mekanism.MekanismCompat;

import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fluids.FluidStack;

/**
 * 氧气机器的管道兼容（设定文档「判定逻辑 九、氧气机器」9.1 / 9.2；
 * 方块列表 9.9 氧气液化机 / 9.10 氧气汽化机）。
 *
 * <h2>9.1 管道判定</h2>
 * <pre>
 *   输入管道类型？
 *       ├── 星系管道   ──► 输出其他模组识别的气体/液体
 *       └── 其他管道   ──► 输出星系气体/液体
 *
 *   输入输出能否同种管道？
 *       ├── 是 ──► 禁止
 *       └── 否 ──► 允许
 * </pre>
 *
 * <h2>9.2 输出内容判定</h2>
 * <pre>
 *   输出管道类型？
 *       ├── 星系管道 ──► 星系气体/液体
 *       └── 其他管道
 *            └── 有 MEK？
 *                 ├── 是 ──► MEK 气体/液体
 *                 └── 否 ──► 自动注册为其他模组能识别的流体
 * </pre>
 *
 * <p>本类把上面两棵判定树完整落地成三个方法：
 * {@link #decideOutputKind(String)}、{@link #isSamePipeKindAllowed(String, String)}、
 * {@link #buildOutput(String, String, int)}。氧气液化机 / 汽化机的 TileEntity 只要按
 * 「读输入管道种类 → decideOutputKind → buildOutput → 输出」的顺序调用即可，
 * 不需要自己关心 MEK / 星系 / 原版流体的差异。</p>
 *
 * <p>所有跨模组访问都走反射，缺失时优雅降级并打 debug 日志。</p>
 */
public final class OxygenPipeCompat {

    private OxygenPipeCompat() {}

    /* =====================================================================
     *  管道种类
     * ===================================================================== */

    /** 星系管道（文档 9.1 的「星系管道」分支）。 */
    public static final String KIND_GALACTICRAFT = "galacticraft";

    /** 其它模组的管道（MEK 气体管道、热力流体管道、原版流体等，统一归到这一支）。 */
    public static final String KIND_OTHER = "other";

    /** 别名 → 归一化种类。用于让机器方块接收任意模组上报的管道类型字符串。 */
    private static final String[][] KIND_ALIASES = {
            { "galacticraft", KIND_GALACTICRAFT },
            { "galacticraftcore", KIND_GALACTICRAFT },
            { "galacticraftplanets", KIND_GALACTICRAFT },
            { "gc", KIND_GALACTICRAFT },
            { "gc_oxygen", KIND_GALACTICRAFT },
            { "galacticraft_oxygen", KIND_GALACTICRAFT },
            { "oxygen_pipe", KIND_GALACTICRAFT },
            { "mekanism", KIND_OTHER },
            { "mek", KIND_OTHER },
            { "gas", KIND_OTHER },
            { "thermal", KIND_OTHER },
            { "thermalfoundation", KIND_OTHER },
            { "thermalexpansion", KIND_OTHER },
            { "tf", KIND_OTHER },
            { "fluid", KIND_OTHER },
            { "forge", KIND_OTHER },
            { "other", KIND_OTHER }
    };

    /* =====================================================================
     *  星系侧流体的反射目标
     * ===================================================================== */

    private static final String CLASS_GC_FLUIDS = "micdoodle8.mods.galacticraft.core.fluids.GalacticraftFluids";
    private static final String CLASS_GC_CORE = "micdoodle8.mods.galacticraft.core.GalacticraftCore";
    private static final String CLASS_GC_PLANETS = "micdoodle8.mods.galacticraft.planets.asteroids.AsteroidsModule";
    private static final String CLASS_GC_GAS_REGISTRY = "micdoodle8.mods.galacticraft.api.gas.GasRegistry";
    private static final String CLASS_GC_GAS_STACK = "micdoodle8.mods.galacticraft.api.gas.GasStack";

    private static final String[] GC_FLUID_HOLDERS = {
            CLASS_GC_FLUIDS, CLASS_GC_CORE, CLASS_GC_PLANETS
    };

    private static boolean preInitDone;

    /* =====================================================================
     *  阶段方法
     * ===================================================================== */

    public static void preInit() {
        if (preInitDone) {
            return;
        }
        preInitDone = true;
        // 只有星系在场时才去定位星系流体，否则警告会变成噪音
        final boolean galacticraft = GalacticraftCompat.isGalacticraftLoaded();
        final Fluid oxygen = galacticraft ? galacticraftFluid("oxygen") : null;
        InterstellarTravel.logger.info("[兼容层/氧气管道] 星系={} 氧气流体={}，Mekanism={}（文档 9.1 / 9.2）",
                Boolean.valueOf(galacticraft),
                oxygen == null ? "未找到" : oxygen.getName(),
                Boolean.valueOf(MekanismCompat.isLoaded()));
        if (galacticraft && oxygen == null) {
            InterstellarTravel.logger.warn("[兼容层/氧气管道] 未能通过反射定位星系氧气流体；"
                    + "星系分支的输出将退化为「自动注册流体」。"
                    + "请用真实星系 jar 核对 GalacticraftFluids / GalacticraftCore 里的字段名");
        }
    }

    public static void init() {
        InterstellarTravel.logger.info("[兼容层/氧气管道] 规则：输入={} 则输出={}；同种管道一律禁止（文档 9.1）",
                KIND_GALACTICRAFT, KIND_OTHER);
    }

    /* =====================================================================
     *  9.1 管道判定
     * ===================================================================== */

    /**
     * 文档 9.1：由输入管道种类决定输出管道种类。
     *
     * @param inputPipeKind 输入管道种类（可为任意别名，见 {@link #normalize(String)}）
     * @return {@link #KIND_OTHER}（输入是星系管道）或 {@link #KIND_GALACTICRAFT}（输入是其它的）
     */
    public static String decideOutputKind(String inputPipeKind) {
        final String input = normalize(inputPipeKind);
        final String output = KIND_GALACTICRAFT.equals(input) ? KIND_OTHER : KIND_GALACTICRAFT;
        ReflectHelper.debug("氧气机器管道判定：输入 " + input + " -> 输出 " + output);
        return output;
    }

    /**
     * 文档 9.1：输入输出能否同种管道？——<b>同种一律禁止</b>。
     *
     * <p>原因（文档没有写，属于实现说明）：液化机/汽化机的输入与输出是同一种介质的两态，
     * 如果两端接同一种管道，星系管道会把氧气与液态氧混在同一张网里，
     * 机器会立刻把自己的输出当成输入重新吃回去，形成自循环。</p>
     */
    public static boolean isSamePipeKindAllowed(String inputKind, String outputKind) {
        return !normalize(inputKind).equals(normalize(outputKind));
    }

    /** 是否星系管道。 */
    public static boolean isGalacticraftPipe(String pipeKind) {
        return KIND_GALACTICRAFT.equals(normalize(pipeKind));
    }

    /** 把任意别名归一成 {@link #KIND_GALACTICRAFT} / {@link #KIND_OTHER}。 */
    public static String normalize(String pipeKind) {
        if (pipeKind == null || pipeKind.isEmpty()) {
            return KIND_OTHER;
        }
        final String key = pipeKind.trim().toLowerCase(Locale.ROOT);
        for (String[] alias : KIND_ALIASES) {
            if (alias[0].equals(key)) {
                return alias[1];
            }
        }
        // 未知种类：按「其它管道」处理（文档 9.1 只有两支）
        return KIND_OTHER;
    }

    /* =====================================================================
     *  9.2 输出内容判定
     * ===================================================================== */

    /**
     * 文档 9.2：按输出管道种类造出要输出的东西。
     *
     * @param outputPipeKind  由 {@link #decideOutputKind(String)} 得到的种类
     * @param fluidOrGasName  流体 / 气体注册名（例如 {@code oxygen}、{@code liquid_oxygen}）
     * @param amount          数量（mB / 气体单位）
     * @return 星系管道 → {@link FluidStack}（星系液体）或星系气体对象；
     *         其它管道 → Mekanism 的 {@code GasStack}（有 MEK 且认识该气体），
     *         否则 → 自动注册后的 {@link FluidStack}（其它模组能通过
     *         {@link FluidRegistry#getFluid(String)} 识别）。造不出来时返回 {@code null}
     */
    public static Object buildOutput(String outputPipeKind, String fluidOrGasName, int amount) {
        if (fluidOrGasName == null || fluidOrGasName.isEmpty() || amount <= 0) {
            return null;
        }

        /* ---------- 分支一：星系管道 → 星系气体/液体 ---------- */
        if ("liquid_oxygen".equals(fluidOrGasName) || "liquidoxygen".equals(fluidOrGasName)) {
            Fluid liquid = com.interstellartravel.tile.ModFluids.liquidOxygen();
            return liquid == null ? null : new FluidStack(liquid, amount);
        }
        if (isGalacticraftPipe(outputPipeKind)) {
            final Object galacticraftOutput = buildGalacticraftOutput(fluidOrGasName, amount);
            if (galacticraftOutput == null) {
                ReflectHelper.debug("星系侧没有 " + fluidOrGasName + " 对应的气体/液体，"
                        + "本次输出放弃（不做跨管道混用）");
            }
            return galacticraftOutput;
        }

        /* ---------- 分支二：其它管道 → 有 MEK 用 MEK 气体 ---------- */
        if (MekanismCompat.isLoaded()) {
            final Object gasStack = MekanismCompat.gasStack(fluidOrGasName, amount);
            if (gasStack != null) {
                return gasStack;
            }
            ReflectHelper.debug("Mekanism 未注册气体 " + fluidOrGasName + "，退化为自动注册流体");
        }

        /* ---------- 分支三：自动注册为其它模组能识别的流体 ---------- */
        return autoRegisterFluid(fluidOrGasName, amount);
    }

    /**
     * 星系分支：优先流体（星系 1.12.2 的氧气以 {@link Fluid} 形式存在，
     * 因此「氧气」与「液态氧」共用同一个 Fluid），其次尝试部分版本 / 附属模组提供的气体 API。
     */
    public static Object buildGalacticraftOutput(String fluidOrGasName, int amount) {
        final Fluid fluid = galacticraftFluid(fluidOrGasName);
        if (fluid != null) {
            return new FluidStack(fluid, amount);
        }
        return buildGalacticraftGas(fluidOrGasName, amount);
    }

    /** 反射定位星系侧的流体：先静态字段，再 {@link FluidRegistry}。 */
    public static Fluid galacticraftFluid(String fluidOrGasName) {
        if (fluidOrGasName == null || fluidOrGasName.isEmpty()) {
            return null;
        }
        final String key = fluidOrGasName.trim().toLowerCase(Locale.ROOT);
        final String bare = key.indexOf(':') >= 0 ? key.substring(key.indexOf(':') + 1) : key;

        // 1) 星系自己的静态字段
        for (String holderName : GC_FLUID_HOLDERS) {
            final Class<?> holder = ReflectHelper.findClass(holderName);
            if (holder == null) {
                continue;
            }
            for (String candidate : fieldCandidates(bare)) {
                final Object value = ReflectHelper.getStaticField(holder, candidate);
                if (value instanceof Fluid) {
                    return (Fluid) value;
                }
            }
        }
        // 2) 流体注册表
        for (String candidate : registryNameCandidates(bare)) {
            final Fluid fluid = FluidRegistry.getFluid(candidate);
            if (fluid != null) {
                return fluid;
            }
        }
        return null;
    }

    /** 星系侧的气体（部分版本 / 附属模组提供，例如 {@code micdoodle8.mods.galacticraft.api.gas}）。 */
    public static Object buildGalacticraftGas(String gasName, int amount) {
        final Class<?> registry = ReflectHelper.findClass(CLASS_GC_GAS_REGISTRY);
        final Class<?> stackClass = ReflectHelper.findClass(CLASS_GC_GAS_STACK);
        if (registry == null || stackClass == null) {
            return null;
        }
        Object gas = ReflectHelper.invokeStatic(registry, "getGas",
                new Class<?>[] { String.class }, new Object[] { gasName });
        if (gas == null) {
            gas = ReflectHelper.invokeStatic(registry, "getGas",
                    new Class<?>[] { String.class },
                    new Object[] { "galacticraftcore:" + gasName });
        }
        if (gas == null) {
            return null;
        }
        final Class<?> gasClass = gas.getClass();
        return ReflectHelper.newInstance(stackClass,
                new Class<?>[] { gasClass, int.class },
                new Object[] { gas, Integer.valueOf(amount) });
    }

    /**
     * 自动注册流体（文档 9.2 的最后一条分支）。
     *
     * <p>{@link FluidRegistry#registerFluid(Fluid)} 让<b>其它模组</b>可以通过
     * {@code FluidRegistry.getFluid(name)} 认出这个流体，也就能用 Forge 的
     * {@code IFluidHandler} / 流体管道搬运它。</p>
     *
     * <p><b>注意</b>：这里只注册 {@link Fluid}，<b>不</b>创建流体方块与桶。
     * 运行时往方块注册表里塞方块是非法操作（注册表已冻结）；如果确实需要可放置的流体方块，
     * 应该在 preInit 阶段先登记好名字，再在这里填充
     * {@code FluidRegistry.getFluid(name).setBlock(...)}。</p>
     */
    public static FluidStack autoRegisterFluid(String fluidOrGasName, int amount) {
        if (fluidOrGasName == null || fluidOrGasName.isEmpty() || amount <= 0) {
            return null;
        }
        String bare = fluidOrGasName.substring(fluidOrGasName.indexOf(':') + 1);
        if ("oxygen".equals(bare) || "liquid_oxygen".equals(bare) || "liquidoxygen".equals(bare)) {
            Fluid fluid = "oxygen".equals(bare) ? com.interstellartravel.tile.ModFluids.oxygen()
                    : com.interstellartravel.tile.ModFluids.liquidOxygen();
            return fluid == null ? null : new FluidStack(fluid, amount);
        }
        final String name = fluidOrGasName.indexOf(':') >= 0
                ? fluidOrGasName : Tags.MODID + ":" + fluidOrGasName;
        Fluid fluid = FluidRegistry.getFluid(name);
        if (fluid == null) {
            fluid = FluidRegistry.getFluid(fluidOrGasName);
        }
        if (fluid == null) {
            try {
                final Fluid created = new Fluid(name,
                        new ResourceLocation(Tags.MODID, "blocks/fluids/" + sanitize(fluidOrGasName) + "_still"),
                        new ResourceLocation(Tags.MODID, "blocks/fluids/" + sanitize(fluidOrGasName) + "_flowing"));
                if (FluidRegistry.registerFluid(created)) {
                    fluid = created;
                    InterstellarTravel.logger.info("[兼容层/氧气管道] 已自动注册流体 {} 供其它模组识别", name);
                } else {
                    fluid = FluidRegistry.getFluid(name);
                }
            } catch (Throwable t) {
                ReflectHelper.debug("自动注册流体失败 " + name + " : " + t);
                return null;
            }
        }
        return fluid == null ? null : new FluidStack(fluid, amount);
    }

    /* =====================================================================
     *  工具
     * ===================================================================== */

    /** 星系静态字段名候选：OXYGEN / fluidOxygen / FLUID_OXYGEN / oxygen ... */
    private static String[] fieldCandidates(String bare) {
        final String upper = bare.toUpperCase(Locale.ROOT);
        final String camel = toCamelCase(bare);
        return new String[] {
                upper, "fluid" + camel, "FLUID_" + upper, bare, "fluid_" + bare, camel
        };
    }

    /**
     * 流体注册名候选。
     *
     * <p>星系的氧气既是「氧气」也是「液态氧」，两种叫法指向同一个 Fluid，
     * 因此这里互相当作别名。</p>
     */
    private static String[] registryNameCandidates(String bare) {
        return new String[] {"galacticraftcore:" + bare, "galacticraft:" + bare,
                "galacticraftplanets:" + bare, bare, bare.replace("_", "")};
    }

    private static String toCamelCase(String snake) {
        final StringBuilder sb = new StringBuilder(snake.length());
        boolean upperNext = false;
        for (int i = 0; i < snake.length(); i++) {
            final char c = snake.charAt(i);
            if (c == '_' || c == ':' || c == '-') {
                upperNext = true;
                continue;
            }
            sb.append(upperNext ? Character.toUpperCase(c) : c);
            upperNext = false;
        }
        return sb.toString();
    }

    private static String sanitize(String raw) {
        final String lower = raw.toLowerCase(Locale.ROOT);
        final StringBuilder sb = new StringBuilder(lower.length());
        for (int i = 0; i < lower.length(); i++) {
            final char c = lower.charAt(i);
            sb.append((c >= 'a' && c <= 'z') || (c >= '0' && c <= '9') || c == '_' ? c : '_');
        }
        return sb.toString();
    }
}
