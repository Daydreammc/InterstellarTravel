package com.interstellartravel.tile;

import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidRegistry;

/**
 * 本模组的流体（设定文档 9.9 / 9.10 与判定逻辑「九、9.2」）。
 *
 * <p>氧气的输入输出涉及两种流体：氧气（气体）与液态氧。
 * 两者都注册进 {@link FluidRegistry}，这样星系管道与其它模组（MEK 等）
 * 都能通过标准流体接口识别（判定逻辑 9.2：「自动注册为其他模组能识别的流体」）。</p>
 *
 * <p>注册是<b>惰性</b>的：只有第一次真正用到时才注册，避免类初始化时机早于
 * Forge 流体注册表初始化（或单元测试环境无 Forge）时抛异常。</p>
 */
public final class ModFluids {

    private ModFluids() {}

    private static Fluid oxygen;
    private static Fluid liquidOxygen;
    private static boolean oxygenAttempted;
    private static boolean liquidOxygenAttempted;

    /* =====================================================================
     *  氧气（气体）
     * ===================================================================== */

    /** 氧气（气体）。注册失败时返回 null。 */
    public static synchronized Fluid oxygen() {
        if (!oxygenAttempted) {
            oxygenAttempted = true;
            oxygen = obtain("oxygen", "Oxygen", 0xEAF6FF, 0);
        }
        return oxygen;
    }

    /* =====================================================================
     *  液态氧
     * ===================================================================== */

    /** 液态氧。注册失败时返回 null。 */
    public static synchronized Fluid liquidOxygen() {
        if (com.interstellartravel.compat.mekanism.MekanismCompat.isLoaded()) {
            Object gas = com.interstellartravel.compat.mekanism.MekanismCompat.gas("oxygen");
            Object associated = com.interstellartravel.compat.ReflectHelper.invokeNoArg(gas, "getFluid");
            if (associated instanceof Fluid fluid) {
                String name = fluid.getName();
                String bare = name.substring(name.indexOf(':') + 1);
                if ("liquidoxygen".equals(bare) || "liquid_oxygen".equals(bare)) return fluid;
            }
            Fluid liquid = FluidRegistry.getFluid("liquidoxygen");
            if (liquid == null) liquid = FluidRegistry.getFluid("mekanism:liquidoxygen");
            if (liquid == null) liquid = FluidRegistry.getFluid("mekanism:liquid_oxygen");
            return liquid != null ? liquid : FluidRegistry.getFluid("liquid_oxygen");
        }
        if (!liquidOxygenAttempted) {
            liquidOxygenAttempted = true;
            liquidOxygen = obtain("liquid_oxygen", "Liquid Oxygen", 0x9FD8FF, 1000);
        }
        return liquidOxygen;
    }

    /* =====================================================================
     *  便捷
     * ===================================================================== */

    /** 两种流体是否都可用（不可用时氧气机器会停机并提示）。 */
    public static boolean isAvailable() {
        return oxygen() != null && liquidOxygen() != null;
    }

    /** 在模组初始化阶段主动触发一次注册，让流体尽早出现在注册表里。 */
    public static void initialize() {
        oxygen();
        liquidOxygen();
    }

    /** 流体注册名（用于 NBT / 提示）。 */
    public static String oxygenName() {
        final Fluid fluid = oxygen();
        return fluid == null ? "interstellar_travel:oxygen" : fluid.getName();
    }

    public static String liquidOxygenName() {
        final Fluid fluid = liquidOxygen();
        return fluid == null ? "interstellar_travel:liquid_oxygen" : fluid.getName();
    }

    /* ------------------------------------------------------------------ */

    private static Fluid obtain(String name, String displayName, int color, int density) {
        try {
            final Fluid existing = FluidRegistry.getFluid(name);
            if (existing != null) {
                return existing;
            }
            Fluid external = density == 0 && com.interstellartravel.compat.mekanism.MekanismCompat.isLoaded()
                    ? FluidRegistry.getFluid("liquidoxygen") : null;
            final Fluid fluid = new Fluid(name,
                    external != null ? external.getStill() : density == 0 ? new ResourceLocation("minecraft:blocks/water_still") : new ResourceLocation("interstellar_travel:blocks/" + name + "_still"),
                    external != null ? external.getFlowing() : density == 0 ? new ResourceLocation("minecraft:blocks/water_flow") : new ResourceLocation("interstellar_travel:blocks/" + name + "_flow"));
            fluid.setTranslationKey("interstellar_travel.fluid." + name);
            fluid.setDensity(density);
            fluid.setColor(color);
            // 气体：氧气为气态；液态氧按液体处理
            if (density == 0) {
                fluid.setGaseous(true);
            }
            if (!FluidRegistry.registerFluid(fluid)) {
                return FluidRegistry.getFluid(name);
            }
            return FluidRegistry.getFluid(name) == null ? fluid : FluidRegistry.getFluid(name);
        } catch (Throwable ignored) {
            // 流体注册表尚未就绪（例如单元测试环境）：退化到 null，由调用方处理
            return null;
        }
    }
}
