package com.interstellartravel.compat.thermal;

import java.util.Locale;

import com.interstellartravel.InterstellarTravel;
import com.interstellartravel.api.fuel.FuelRegistry;
import com.interstellartravel.compat.ReflectHelper;

import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.common.capabilities.ICapabilityProvider;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.CapabilityFluidHandler;
import net.minecraftforge.fluids.capability.IFluidHandler;
import net.minecraftforge.fluids.capability.IFluidHandlerItem;
import net.minecraftforge.fml.common.Loader;

/**
 * Thermal Foundation 兼容（设定文档十七：热力系列「大桶替代便携式燃料罐」）。
 *
 * <h2>需求</h2>
 * <p>文档十七条要求用热力系列的大桶（Portable Tank 及其方块形态）替代本模组的便携式燃料罐，
 * 并把桶里的流体计入飞船燃料。</p>
 *
 * <h2>与 3.1 的冲突说明</h2>
 * <p>文档「判定逻辑 3.1 燃料统计判定」写的是「统计范围：仅飞船燃料箱；
 * <b>不统计</b>箱子、便携式燃料罐、其他容器」。两者只能二选一：
 * 本类的立场是<b>「替代」而不是「并存」</b>——即由飞船燃料统计逻辑在
 * 「本模组便携式燃料罐」与「热力大桶」之间二选一调用，
 * 因此本类提供的是<b>显式入口</b> {@link #extractFuelFromTank(Object, long)}，
 * 不会自己偷偷改燃料总量。</p>
 *
 * <h2>实现取向</h2>
 * <p>优先使用 <b>Forge 原生</b> {@link IFluidHandler} + {@link CapabilityFluidHandler}，
 * 这样不需要硬依赖 CoFH；只有在遇到老式 CoFH 流体容器
 * （{@code cofh.api.fluid.IFluidHandler}）时才走反射回退。</p>
 */
public final class ThermalFoundationCompat {

    private ThermalFoundationCompat() {}

    public static final String MODID_FOUNDATION = "thermalfoundation";
    public static final String MODID_EXPANSION = "thermalexpansion";

    /** 文档 15.3 的燃料白名单之一。 */
    public static final String FLUID_REFINED_FUEL = "thermalfoundation:refined_fuel";

    /** 老式 CoFH 流体容器的反射目标。 */
    private static final String CLASS_COFH_FLUID_HANDLER = "cofh.api.fluid.IFluidHandler";

    /** 会尝试的接入面：大桶常常只在特定面暴露流体能力。 */
    private static final EnumFacing[] SIDES = { null, EnumFacing.UP, EnumFacing.DOWN, EnumFacing.NORTH };

    private static boolean loaded;

    /* =====================================================================
     *  阶段方法
     * ===================================================================== */

    public static void preInit() {
        loaded = isLoaded();
        if (!loaded) {
            InterstellarTravel.logger.info("[兼容层/热力] 未检测到 Thermal Foundation："
                    + "大桶燃料供应停用，燃料只统计飞船燃料箱（判定逻辑 3.1）");
            return;
        }
        InterstellarTravel.logger.info("[兼容层/热力] thermalexpansion={}；"
                + "将以 Forge IFluidHandler 读取大桶中的白名单燃料（文档十七）",
                Boolean.valueOf(isExpansionLoaded()));

        // 确保 refined_fuel 在燃料白名单里（整合包如果把这条配置删掉了，这里补回来）
        if (FuelRegistry.INSTANCE.get(FLUID_REFINED_FUEL) == null) {
            FuelRegistry.INSTANCE.register(new FuelRegistry.SimpleFuelType(
                    FLUID_REFINED_FUEL, "精炼燃油",
                    java.util.Arrays.asList(FLUID_REFINED_FUEL, "refined_fuel"),
                    0.0012D, 0xD07020));
            InterstellarTravel.logger.info("[兼容层/热力] 已把 {} 加入燃料白名单", FLUID_REFINED_FUEL);
        }
    }

    public static boolean isLoaded() {
        try {
            return Loader.isModLoaded(MODID_FOUNDATION);
        } catch (Throwable t) {
            return false;
        }
    }

    /** 热力膨胀（管道 / 机器侧）是否存在，仅用于日志。 */
    public static boolean isExpansionLoaded() {
        try {
            return Loader.isModLoaded(MODID_EXPANSION);
        } catch (Throwable t) {
            return false;
        }
    }

    /* =====================================================================
     *  抽取燃料
     * ===================================================================== */

    /**
     * 从大桶（或其方块形态）中抽取飞船燃料。
     *
     * <p>只有桶里装的是白名单燃料（文档 3.1 / 15.3）时才会抽取；
     * 装的是水 / 岩浆之类会返回 0，一滴都不动。</p>
     *
     * @param tileEntity 大桶方块实体（反射 / 泛型拿到，因此类型是 {@link Object}）
     * @param amount     期望抽取量（mB）
     * @return 实际抽出的燃料量（mB），0 表示没抽到
     */
    public static long extractFuelFromTank(Object tileEntity, long amount) {
        return extractFuelFromTankDetailed(tileEntity, amount).amount;
    }

    /** {@link #extractFuelFromTank} 的详细版本，同时给出流体名。 */
    public static TankExtraction extractFuelFromTankDetailed(Object tileEntity, long amount) {
        if (tileEntity == null || amount <= 0L) {
            return TankExtraction.NONE;
        }
        final int want = (int) Math.min(amount, Integer.MAX_VALUE);

        // 1) Forge 原生能力（首选，不需要 CoFH）
        for (EnumFacing side : SIDES) {
            final IFluidHandler handler = resolveFluidHandler(tileEntity, side);
            if (handler == null) {
                continue;
            }
            final TankExtraction result = drainAllowedFuel(handler, want);
            if (result.amount > 0L) {
                return result;
            }
        }

        // 2) 老式 CoFH 流体容器（反射）
        return drainCoFH(tileEntity, want);
    }

    /** 取得流体容器：优先 Forge {@link ICapabilityProvider} / {@link IFluidHandler}。 */
    public static IFluidHandler resolveFluidHandler(Object target, EnumFacing side) {
        if (target == null) {
            return null;
        }
        if (target instanceof IFluidHandler) {
            return (IFluidHandler) target;
        }
        if (target instanceof ICapabilityProvider) {
            final IFluidHandler handler = ((ICapabilityProvider) target)
                    .getCapability(CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY, side);
            if (handler != null) {
                return handler;
            }
        }
        return null;
    }

    /**
     * 探测 + 抽取：先以 {@code doDrain = false} 探测，确认是白名单燃料后才真正抽取。
     *
     * <p>这样即使桶里装的是水，也不会出现「抽出来才发现不是燃料，然后只能丢掉」的情况。</p>
     */
    private static TankExtraction drainAllowedFuel(IFluidHandler handler, int want) {
        final FluidStack probe = drainReflect(handler, want, false);
        if (probe == null || probe.getFluid() == null) {
            return TankExtraction.NONE;
        }
        final String fluidName = probe.getFluid().getName();
        if (!isFuel(fluidName)) {
            ReflectHelper.debug("大桶里是 " + fluidName + "，不在燃料白名单内，跳过");
            return TankExtraction.NONE;
        }
        final FluidStack drained = drainReflect(handler, want, true);
        if (drained == null || drained.getFluid() == null || drained.amount <= 0) {
            return TankExtraction.NONE;
        }
        return new TankExtraction(drained.amount, drained.getFluid().getName(), true);
    }

    /**
     * 反射调用 {@code drain}，兼容几种历史签名：
     * <ol>
     *   <li>{@code drain(int, boolean)} —— 1.12.2 的 Forge 能力接口；</li>
     *   <li>{@code drain(FluidStack, boolean)} —— 按白名单流体逐个试探（更精确）；</li>
     *   <li>{@code drain(EnumFacing, int, boolean)} / {@code drain(EnumFacing, FluidStack, boolean)}
     *       —— 老版本 Forge 与 CoFH。</li>
     * </ol>
     * 用反射而不是直接调用，是为了在「真实运行时接口签名与编译期假设不一致」时仍然能降级工作。
     */
    private static FluidStack drainReflect(Object handler, int amount, boolean doDrain) {
        // 1) drain(int, boolean)
        Object result = ReflectHelper.invoke(handler, "drain",
                new Class<?>[] { int.class, boolean.class },
                new Object[] { Integer.valueOf(amount), Boolean.valueOf(doDrain) });
        if (result instanceof FluidStack) {
            return (FluidStack) result;
        }

        // 2) drain(EnumFacing, int, boolean)
        result = ReflectHelper.invoke(handler, "drain",
                new Class<?>[] { EnumFacing.class, int.class, boolean.class },
                new Object[] { null, Integer.valueOf(amount), Boolean.valueOf(doDrain) });
        if (result instanceof FluidStack) {
            return (FluidStack) result;
        }

        // 3) drain(FluidStack, boolean)：按白名单逐个点名抽取
        for (String fuelName : FuelRegistry.INSTANCE.allowedFluidNames()) {
            final Fluid fluid = FluidRegistry.getFluid(fuelName);
            if (fluid == null) {
                continue;
            }
            final FluidStack request = new FluidStack(fluid, amount);
            result = ReflectHelper.invoke(handler, "drain",
                    new Class<?>[] { FluidStack.class, boolean.class },
                    new Object[] { request, Boolean.valueOf(doDrain) });
            if (result instanceof FluidStack && ((FluidStack) result).amount > 0) {
                return (FluidStack) result;
            }
            result = ReflectHelper.invoke(handler, "drain",
                    new Class<?>[] { EnumFacing.class, FluidStack.class, boolean.class },
                    new Object[] { null, request, Boolean.valueOf(doDrain) });
            if (result instanceof FluidStack && ((FluidStack) result).amount > 0) {
                return (FluidStack) result;
            }
        }
        return null;
    }

    /**
     * 老式 CoFH 流体容器（{@code cofh.api.fluid.IFluidHandler}）回退路径。
     *
     * <p>容器对象可能就是这个方块实体本身，也可能要通过
     * {@code getFluidHandler()} / {@code getTank()} 之类的 getter 取出来。</p>
     */
    private static TankExtraction drainCoFH(Object tileEntity, int want) {
        final Class<?> cofhHandler = ReflectHelper.findClass(CLASS_COFH_FLUID_HANDLER);
        if (cofhHandler == null) {
            return TankExtraction.NONE;
        }
        Object handler = cofhHandler.isInstance(tileEntity) ? tileEntity : null;
        if (handler == null) {
            for (String getter : new String[] { "getFluidHandler", "getFluidTank", "getTank", "getTankFluid" }) {
                final Object candidate = ReflectHelper.invokeFirst(tileEntity, getter);
                if (candidate != null && cofhHandler.isInstance(candidate)) {
                    handler = candidate;
                    break;
                }
            }
        }
        if (handler == null) {
            return TankExtraction.NONE;
        }

        // 先探测：drain(EnumFacing, int, boolean) 的 doTransfer 参数传 false
        Object probe = ReflectHelper.invoke(handler, "drain",
                new Class<?>[] { EnumFacing.class, int.class, boolean.class },
                new Object[] { EnumFacing.UP, Integer.valueOf(want), Boolean.FALSE });
        String fluidName = null;
        if (probe instanceof FluidStack && ((FluidStack) probe).getFluid() != null) {
            fluidName = ((FluidStack) probe).getFluid().getName();
        }
        if (fluidName == null || !isFuel(fluidName)) {
            return TankExtraction.NONE;
        }
        final Object drained = ReflectHelper.invoke(handler, "drain",
                new Class<?>[] { EnumFacing.class, int.class, boolean.class },
                new Object[] { EnumFacing.UP, Integer.valueOf(want), Boolean.TRUE });
        if (drained instanceof FluidStack && ((FluidStack) drained).amount > 0) {
            return new TankExtraction(((FluidStack) drained).amount, fluidName, true);
        }
        return TankExtraction.NONE;
    }

    /* =====================================================================
     *  大桶物品
     * ===================================================================== */

    /**
     * 这个物品是不是「大桶 / 便携式储罐」。
     *
     * <p>判断依据：带 Forge 流体容器能力（{@link CapabilityFluidHandler#FLUID_HANDLER_ITEM_CAPABILITY}），
     * 或者注册名里含 {@code tank} / {@code portable}。</p>
     */
    public static boolean isPortableTankItem(ItemStack stack) {
        if (!loaded || stack == null || stack.isEmpty()) {
            return false;
        }
        if (stack.hasCapability(CapabilityFluidHandler.FLUID_HANDLER_ITEM_CAPABILITY, null)) {
            return true;
        }
        final ResourceLocation name = stack.getItem().getRegistryName();
        if (name == null) {
            return false;
        }
        final String path = name.getPath().toLowerCase(Locale.ROOT);
        return path.contains("tank") || path.contains("portable");
    }

    /**
     * 只读地读取大桶物品里的燃料量（不改变物品）。
     *
     * <p>关键点：直接 drain 物品的能力会<b>真的把流体抽走</b>，
     * 因此这里在 {@link ItemStack#copy()} 的副本上探测。</p>
     */
    public static TankExtraction getPortableTankFuel(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return TankExtraction.NONE;
        }
        try {
            final ItemStack copy = stack.copy();
            copy.setCount(1);
            final IFluidHandlerItem handler = copy.getCapability(
                    CapabilityFluidHandler.FLUID_HANDLER_ITEM_CAPABILITY, null);
            if (handler == null) {
                return TankExtraction.NONE;
            }
            final FluidStack probe = drainReflect(handler, Integer.MAX_VALUE / 2, false);
            if (probe == null || probe.getFluid() == null) {
                return TankExtraction.NONE;
            }
            final String fluidName = probe.getFluid().getName();
            return new TankExtraction(probe.amount, fluidName, isFuel(fluidName));
        } catch (Throwable t) {
            ReflectHelper.debug("读取大桶物品燃料失败: " + t);
            return TankExtraction.NONE;
        }
    }

    /* =====================================================================
     *  工具
     * ===================================================================== */

    /** 该流体名是否在燃料白名单内（文档 3.1 / 15.3）。 */
    public static boolean isFuel(String fluidName) {
        if (fluidName == null || fluidName.isEmpty()) {
            return false;
        }
        if (FuelRegistry.INSTANCE.isAllowed(fluidName)) {
            return true;
        }
        // 去掉命名空间再比一次（部分模组的 Fluid.getName() 不带 modid）
        final int colon = fluidName.indexOf(':');
        return colon >= 0 && FuelRegistry.INSTANCE.isAllowed(fluidName.substring(colon + 1));
    }

    /* =====================================================================
     *  结果载体
     * ===================================================================== */

    /** 一次大桶抽取的结果。 */
    public static final class TankExtraction {

        public static final TankExtraction NONE = new TankExtraction(0L, null, false);

        /** 实际抽出的量（mB）。 */
        public final long amount;
        /** 流体注册名。 */
        public final String fluidName;
        /** 该流体是否在燃料白名单内。 */
        public final boolean fuel;

        public TankExtraction(long amount, String fluidName, boolean fuel) {
            this.amount = amount;
            this.fluidName = fluidName;
            this.fuel = fuel;
        }

        @Override
        public String toString() {
            return "TankExtraction{" + amount + " mB, " + fluidName + ", fuel=" + fuel + '}';
        }
    }
}
