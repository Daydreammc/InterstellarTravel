package com.interstellartravel.compat.mekanism;

import java.lang.reflect.Array;
import java.lang.reflect.Proxy;
import java.lang.reflect.InvocationHandler;
import com.interstellartravel.tile.TileMachineFluid;
import com.interstellartravel.compat.ReflectHelper;
import com.interstellartravel.tile.ModFluids;
import com.interstellartravel.tile.TileOxygenLiquefier;
import com.interstellartravel.tile.TileOxygenMachine;
import net.minecraft.util.EnumFacing;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidStack;

public final class OxygenGasPort {
    private OxygenGasPort() {}

    public static boolean matches(Object capability) {
        return capability != null && MekanismCompat.isLoaded() && capability == ReflectHelper.getStaticField(
                "mekanism.common.capabilities.Capabilities", "GAS_HANDLER_CAPABILITY");
    }

    public static Object create(TileOxygenMachine tile) {
        Class<?> api = ReflectHelper.findClass(MekanismCompat.CLASS_GAS_HANDLER);
        boolean input = tile instanceof TileOxygenLiquefier;
        TileMachineFluid tank = input ? tile.getInputTank() : tile.getOutputTank();
        return Proxy.newProxyInstance(api.getClassLoader(), new Class<?>[] {api}, (proxy, method, args) -> {
            String name = method.getName();
            switch (name) {
                case "toString": return "OxygenGasPort[" + tile.getPos() + "]";
                case "hashCode": return System.identityHashCode(proxy);
                case "equals": return proxy == args[0];
                case "getTankInfo":
                    Class<?> info = method.getReturnType().getComponentType();
                    Object tanks = Array.newInstance(info, 1);
                    Object view = Proxy.newProxyInstance(info.getClassLoader(), new Class<?>[] {info}, (self, m, a) -> {
                        switch (m.getName()) {
                            case "getStored": return tank.getFluidAmount();
                            case "getMaxGas": return tank.getCapacity();
                            case "getGas": return MekanismCompat.gasStack("oxygen", tank.getFluidAmount());
                            case "toString": return "OxygenTankInfo";
                            case "hashCode": return System.identityHashCode(self);
                            case "equals": return self == a[0];
                            default: return InvocationHandler.invokeDefault(self, m, a);
                        }
                    });
                    Array.set(tanks, 0, view);
                    return tanks;
            }
            if (method.isDefault()) return InvocationHandler.invokeDefault(proxy, method, args == null ? new Object[0] : args);
            boolean side = tile.isGasSide((EnumFacing) args[0]);
            Object oxygen = MekanismCompat.gas("oxygen");
            Fluid buffer = ModFluids.oxygen();
            boolean available = side && oxygen != null && buffer != null;
            switch (name) {
                case "canReceiveGas":
                    return available && input && (args[1] == null || args[1] == oxygen);
                case "canDrawGas":
                    return available && !input && (args[1] == null || args[1] == oxygen);
                case "receiveGas":
                    int amount = MekanismCompat.gasAmountOf(args[1]);
                    if (!available || !input || amount <= 0 || ReflectHelper.invokeNoArg(args[1], "getGas") != oxygen) return 0;
                    return tile.getInputTank().fillInternal(new FluidStack(buffer, amount), (Boolean) args[2]);
                case "drawGas":
                    if (!available || input || (Integer) args[1] <= 0) return null;
                    FluidStack stored = tile.getOutputTank().getFluid();
                    if (stored == null || stored.getFluid() != buffer) return null;
                    int draw = Math.min(stored.amount, (Integer) args[1]);
                    Object gas = MekanismCompat.gasStack("oxygen", draw);
                    if (gas != null && (Boolean) args[2]) tile.getOutputTank().drainInternal(draw, true);
                    return gas;
                default: throw new UnsupportedOperationException(name);
            }
        });
    }
}
