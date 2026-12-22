package com.interstellartravel.compat.oxygen;

import com.interstellartravel.compat.ReflectHelper;
import com.interstellartravel.compat.mekanism.MekanismCompat;
import com.interstellartravel.tile.TileMachineFluid;
import net.minecraft.item.ItemStack;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidUtil;
import net.minecraftforge.fluids.capability.IFluidTankProperties;

public final class OxygenContainers {
    private OxygenContainers() {}

    private static boolean isMekTank(ItemStack stack) {
        Class<?> api = ReflectHelper.findClass("mekanism.api.gas.IGasItem");
        return api != null && api.isInstance(stack.getItem());
    }

    private static boolean isGalacticraftTank(ItemStack stack) {
        Class<?> tank = ReflectHelper.findClass(
                "micdoodle8.mods.galacticraft.core.items.ItemOxygenTank");
        return tank != null && tank.isInstance(stack.getItem());
    }

    public static boolean supports(ItemStack stack, boolean gas) {
        return !stack.isEmpty() && (FluidUtil.getFluidHandler(stack) != null
                || gas && (isMekTank(stack) || isGalacticraftTank(stack)));
    }

    public static boolean hasInput(ItemStack stack, Fluid fluid, boolean gas) {
        if (stack.isEmpty() || fluid == null) return false;
        if (gas && isMekTank(stack)) {
            Object oxygen = MekanismCompat.gas("oxygen");
            Object stored = storedGas(stack);
            return oxygen != null && MekanismCompat.gasAmountOf(stored) > 0
                    && ReflectHelper.invokeNoArg(stored, "getGas") == oxygen;
        }
        if (gas && isGalacticraftTank(stack)) return stack.getItemDamage() < stack.getMaxDamage();
        ItemStack single = stack.copy();
        single.setCount(1);
        var handler = FluidUtil.getFluidHandler(single);
        return handler != null && handler.drain(new FluidStack(fluid, Integer.MAX_VALUE), false) != null;
    }

    public static ItemStack transfer(ItemStack stack, TileMachineFluid tank, Fluid fluid,
                                     boolean gas, boolean intoMachine) {
        if (stack.isEmpty() || fluid == null || (intoMachine ? tank.isFull() : tank.isEmpty())) return stack;
        FluidStack stored = tank.getFluid();
        if (stored != null && stored.getFluid() != fluid) return stack;
        if (gas && isMekTank(stack)) return transferMek(stack, tank, fluid, intoMachine);
        if (gas && isGalacticraftTank(stack)) return transferGalacticraft(stack, tank, fluid, intoMachine);

        var result = intoMachine
                ? FluidUtil.tryEmptyContainer(stack, tank, tank.getSpace(), null, true)
                : FluidUtil.tryFillContainer(stack, tank, tank.getFluidAmount(), null, true);
        return result.isSuccess() ? result.getResult() : stack;
    }

    private static Object storedGas(ItemStack stack) {
        return ReflectHelper.invoke(stack.getItem(), "getGas", new Class<?>[]{ItemStack.class},
                new Object[]{stack});
    }

    private static int gasCapacity(ItemStack stack) {
        return ReflectHelper.asInt(ReflectHelper.invoke(stack.getItem(), "getMaxGas",
                new Class<?>[]{ItemStack.class}, new Object[]{stack}), 0);
    }

    private static ItemStack transferMek(ItemStack stack, TileMachineFluid tank, Fluid fluid, boolean intoMachine) {
        Object oxygen = MekanismCompat.gas("oxygen");
        if (oxygen == null) return stack;
        Object stored = storedGas(stack);
        int before = MekanismCompat.gasAmountOf(stored);
        if (before > 0 && ReflectHelper.invokeNoArg(stored, "getGas") != oxygen) return stack;

        ItemStack updated = stack.copy();
        if (intoMachine) {
            int requested = Math.min(before, tank.getSpace());
            if (requested <= 0) return stack;
            Object removed = ReflectHelper.invoke(updated.getItem(), "removeGas",
                    new Class<?>[]{ItemStack.class, int.class}, new Object[]{updated, requested});
            int transferred = MekanismCompat.gasAmountOf(removed);
            if (transferred <= 0 || transferred > requested || ReflectHelper.invokeNoArg(removed, "getGas") != oxygen
                    || before - MekanismCompat.gasAmountOf(storedGas(updated)) != transferred
                    || tank.fillInternal(new FluidStack(fluid, transferred), false) != transferred) return stack;
            tank.fillInternal(new FluidStack(fluid, transferred), true);
        } else {
            int requested = Math.min(gasCapacity(stack) - before, tank.getFluidAmount());
            Object gasStack = MekanismCompat.gasStack("oxygen", requested);
            Class<?> gasStackType = ReflectHelper.findClass(MekanismCompat.CLASS_GAS_STACK);
            if (gasStack == null || gasStackType == null) return stack;
            int added = ReflectHelper.asInt(ReflectHelper.invoke(updated.getItem(), "addGas",
                    new Class<?>[]{ItemStack.class, gasStackType}, new Object[]{updated, gasStack}), 0);
            Object after = storedGas(updated);
            if (added <= 0 || added > requested || ReflectHelper.invokeNoArg(after, "getGas") != oxygen
                    || MekanismCompat.gasAmountOf(after) - before != added) return stack;
            tank.drainInternal(added, true);
        }
        return updated;
    }

    private static ItemStack transferGalacticraft(ItemStack stack, TileMachineFluid tank, Fluid fluid,
                                                   boolean intoMachine) {
        int capacity = stack.getMaxDamage();
        int missing = Math.max(0, Math.min(capacity, stack.getItemDamage()));
        int moved = intoMachine
                ? tank.fillInternal(new FluidStack(fluid, capacity - missing), true)
                : Math.min(missing, tank.getFluidAmount());
        if (moved <= 0) return stack;
        ItemStack updated = stack.copy();
        if (!intoMachine) tank.drainInternal(moved, true);
        updated.setItemDamage(missing + (intoMachine ? moved : -moved));
        return updated;
    }

    public static boolean isFull(ItemStack stack, Fluid fluid, boolean gas) {
        if (fluid == null || stack.isEmpty()) return false;
        if (gas && isMekTank(stack)) {
            Object stored = storedGas(stack);
            Object oxygen = MekanismCompat.gas("oxygen");
            int capacity = gasCapacity(stack);
            return oxygen != null && capacity > 0 && ReflectHelper.invokeNoArg(stored, "getGas") == oxygen
                    && MekanismCompat.gasAmountOf(stored) >= capacity;
        }
        if (gas && isGalacticraftTank(stack)) return stack.getItemDamage() == 0;

        var handler = FluidUtil.getFluidHandler(stack);
        if (handler == null) return false;
        boolean containsProduct = false;
        for (IFluidTankProperties tank : handler.getTankProperties()) {
            FluidStack contents = tank.getContents();
            if (contents != null && contents.getFluid() == fluid) containsProduct = true;
        }
        return containsProduct && handler.fill(new FluidStack(fluid, Integer.MAX_VALUE), false) == 0;
    }
}
