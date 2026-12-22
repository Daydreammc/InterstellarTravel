package com.interstellartravel.tile;

import net.minecraft.init.Bootstrap;
import net.minecraftforge.fluids.FluidStack;

/** Standalone regression checks with the Minecraft and Forge runtime on the classpath. */
public final class OxygenMachineSelfTest {
    private static int checks;

    public static void main(String[] args) {
        Bootstrap.register();
        checkMachine(new TileOxygenLiquefier());
        checkMachine(new TileOxygenVaporizer());
        System.out.println("Oxygen machines: " + checks + " checks passed");
    }

    private static void checkMachine(TileOxygenMachine machine) {
        TileMachineFluid input = machine.getInputTank();
        TileMachineFluid output = machine.getOutputTank();
        FluidStack sample = new FluidStack(machine.inputFluid(), 100);
        FluidStack product = new FluidStack(machine.outputFluid(), 100);
        var inlet = machine.getInputHandler();
        var outlet = machine.getOutputHandler();

        check(inlet.fill(product, true) == 0 && outlet.fill(product, true) == 0, "reject wrong input");
        check(inlet.fill(sample, false) == 100 && input.isEmpty() && !input.isDirty(), "simulate input");
        check(inlet.fill(sample, true) == 100 && input.consumeDirty(), "commit input");
        check(inlet.drain(100, true) == null, "one-way input");
        check(input.drain(sample, false).amount == 100 && !input.isDirty(), "simulate return");
        machine.processOneTick();
        check(input.getFluidAmount() == 100 && output.isEmpty(), "unpowered");

        machine.receiveEnergy(100, false);
        machine.processOneTick();
        check(input.isEmpty() && output.getFluidAmount() == 100 && machine.getEnergyStored() == 0, "convert");
        check(input.consumeDirty() && output.consumeDirty(), "conversion changes both tanks");
        check(outlet.drain(100, false).isFluidEqual(product) && !output.isDirty(), "simulate output");
        check(outlet.drain(product, true).amount == 100 && output.consumeDirty(), "pipe output");
        check(output.fillInternal(product, false) == 100 && output.isEmpty() && !output.isDirty(), "simulate production");
        check(output.fillInternal(new FluidStack(machine.outputFluid(), 10000), true) == 10000
                && output.consumeDirty(), "fill to capacity");
        check(output.fillInternal(product, true) == 0 && !output.isDirty(), "full tank");
        check(input.fillInternal(sample, true) == 100, "container input");
        machine.receiveEnergy(100, false);
        machine.processOneTick();
        check(output.isFull() && input.getFluidAmount() == 100 && machine.getEnergyStored() == 100, "blocked output");
        check(output.drainInternal(100, true).amount == 100 && output.consumeDirty(), "container output");
        machine.processOneTick();
        check(output.isFull() && input.isEmpty() && machine.getEnergyStored() == 0, "resume");
    }

    private static void check(boolean result, String operation) {
        if (!result) throw new AssertionError(operation);
        checks++;
    }
}
