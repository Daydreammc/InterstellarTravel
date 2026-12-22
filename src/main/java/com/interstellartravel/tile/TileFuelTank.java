package com.interstellartravel.tile;

import com.interstellartravel.api.fuel.FuelRegistry;
import com.interstellartravel.math.Constants;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ITickable;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidTank;
import net.minecraftforge.fluids.capability.CapabilityFluidHandler;

public class TileFuelTank extends TileEntity implements ITickable {
    public static int capacityMb() { return Constants.fuelTankCapacityMb; }

    private long lastReportTick;
    private TileController reportingTo;

    @Override
    public void update() {
        if (world == null || world.isRemote) return;
        reportingTo = TileController.structuralFuelController(world, pos);
        if (reportingTo != null) {
            lastReportTick = world.getTotalWorldTime();
            reportingTo.acceptFuelTankReport(this);
        }
    }

    boolean hasCurrentReport(TileController controller, long tick) {
        // The controller can run before the tank in the current tick.
        return !isInvalid() && reportingTo == controller && world == controller.getWorld()
                && lastReportTick >= tick - 1 && world.isBlockLoaded(pos);
    }

    private final FluidTank tank = new FluidTank(capacityMb()) {
        @Override public boolean canFillFluidType(FluidStack stack) {
            return stack != null && isFuel(stack) && super.canFillFluidType(stack);
        }
        @Override protected void onContentsChanged() { markDirty(); }
    };

    public static boolean isFuel(FluidStack stack) {
        return stack != null && FuelRegistry.INSTANCE.isAllowed(stack.getFluid().getName());
    }

    public int fuelAmount() { return tank.getFluidAmount(); }

    public double fuelMass() {
        FluidStack fuel = tank.getFluid();
        return fuel == null ? 0 : fuel.amount * FuelRegistry.INSTANCE.densityOf(fuel.getFluid().getName(),
                Constants.fuelDefaultDensity);
    }

    public int addFuel(int amount) {
        FluidStack stored=tank.getFluid();
        net.minecraftforge.fluids.Fluid fluid=stored==null
                ? net.minecraftforge.fluids.FluidRegistry.getFluid("fuel") : stored.getFluid();
        if (fluid==null && stored==null) fluid=net.minecraftforge.fluids.FluidRegistry.getFluid("galacticraft:fuel");
        return fluid==null || amount<=0 ? 0 : tank.fill(new FluidStack(fluid,amount),true);
    }

    public int consumeFuel(int amount) {
        if (amount <= 0) return 0;
        FluidStack drawn = tank.drain(amount, true);
        return drawn == null ? 0 : drawn.amount;
    }

    @Override public boolean hasCapability(Capability<?> capability, EnumFacing side) {
        return capability == CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY || super.hasCapability(capability, side);
    }

    @Override public <T> T getCapability(Capability<T> capability, EnumFacing side) {
        if (capability == CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY)
            return CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY.cast(tank);
        return super.getCapability(capability, side);
    }

    @Override public NBTTagCompound writeToNBT(NBTTagCompound tag) {
        super.writeToNBT(tag);
        tag.setTag("Tank", tank.writeToNBT(new NBTTagCompound()));
        return tag;
    }

    @Override public void readFromNBT(NBTTagCompound tag) {
        super.readFromNBT(tag);
        tank.readFromNBT(tag.getCompoundTag("Tank"));
        FluidStack stored = tank.getFluid();
        if (stored != null) stored.amount = Math.min(capacityMb(), stored.amount);
    }
}
