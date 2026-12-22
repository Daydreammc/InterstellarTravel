package com.interstellartravel.tile;

import com.cleanroommc.modularui.api.IGuiHolder;
import com.cleanroommc.modularui.api.drawable.IKey;
import com.cleanroommc.modularui.factory.PosGuiData;
import com.cleanroommc.modularui.screen.ModularPanel;
import com.cleanroommc.modularui.screen.UISettings;
import com.cleanroommc.modularui.value.sync.PanelSyncManager;
import com.interstellartravel.inventory.MachineWidgets;


import com.interstellartravel.config.Config;
import com.interstellartravel.compat.mekanism.OxygenGasPort;
import com.interstellartravel.compat.oxygen.OxygenContainers;
import net.minecraft.inventory.InventoryHelper;
import net.minecraft.item.ItemStack;
import net.minecraftforge.energy.CapabilityEnergy;
import net.minecraftforge.energy.IEnergyStorage;
import net.minecraftforge.items.IItemHandler;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ITickable;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.CapabilityFluidHandler;
import net.minecraftforge.fluids.capability.IFluidHandler;

/**
 * 氧气机器基类（设定文档 9.9 / 9.10 与判定逻辑「九、氧气机器判定逻辑」）。
 *
 * <h2>流体</h2>
 * <ul>
 *   <li>氧气（气体）：{@link ModFluids#oxygen()}；</li>
 *   <li>液态氧：{@link ModFluids#liquidOxygen()}。</li>
 * </ul>
 * <p>两者都通过 {@code FluidRegistry} 注册，其它模组（以及星系管道）都能识别。</p>
 *
 * <h2>转换比例</h2>
 * <p>比例取自配置 {@code oxygen.liquefier.ratio} / {@code oxygen.vaporizer.ratio}
 * （文档 15.12，默认 1:1），形如 {@code "1:1"}；未配置或解析失败时退化为 1:1。</p>
 *
 * <h2>管道规则（判定逻辑 9.1 / 9.2）</h2>
 * <p>输入管道类型与输出管道类型不能相同（{@link #canPipesPair()}）；
 * 同种管道时机器停机，并且 {@link #setInputPipe} / {@link #setOutputPipe} 会直接拒绝。</p>
 */
public abstract class TileOxygenMachine extends TileEntity implements IGuiHolder<PosGuiData>, ITickable, IEnergyStorage, DropsContents {

    /** 输入罐容量（mB）【推导参数：文档未定义，取 16000】。 */
    public static final int TANK_CAPACITY = 10_000;

    /** 每 tick 处理量上限（mB）【推导参数：文档未定义，取 20 mB/t ≈ 1 桶/秒】。 */
    public static final int PROCESS_RATE = 100;

    public static final int ENERGY_PER_TICK = 100;
    public static final int ENERGY_CAPACITY = 10_000;

    public static final int INPUT_CONTAINER = 0;
    public static final int RETURN_CONTAINER = 1;
    public static final int PRODUCT_CONTAINER = 2;
    public static final int FINISHED_CONTAINER = 3;
    public static final int CONTAINER_SLOTS = 4;

    private final TileMachineFluid inputTank = new TileMachineFluid("Input", TANK_CAPACITY) {
        @Override public boolean canFillFluidType(FluidStack stack) {
            return stack != null && stack.getFluid() == inputFluid() && super.canFillFluidType(stack);
        }
    };
    private final TileMachineFluid outputTank = new TileMachineFluid("Output", TANK_CAPACITY) {
        @Override public boolean canFillFluidType(FluidStack stack) {
            return stack != null && stack.getFluid() == outputFluid() && super.canFillFluidType(stack);
        }
    };
    private final TileEnergyStorage energy = new TileEnergyStorage(ENERGY_CAPACITY, ENERGY_CAPACITY, ENERGY_PER_TICK);
    private final TileItemHandler containers = new TileItemHandler(this, CONTAINER_SLOTS, "OxygenContainers") {
        @Override public int getSlotLimit(int slot) { return 1; }
        @Override public boolean isItemValid(int slot, ItemStack stack) {
            return slot != FINISHED_CONTAINER && OxygenContainers.supports(stack, isGasContainerSlot(slot));
        }
    };

    private TileMachineFluid.PipeKind inputPipe = TileMachineFluid.PipeKind.GALACTICRAFT;
    private TileMachineFluid.PipeKind outputPipe = TileMachineFluid.PipeKind.OTHER;

    /** 转换比例（输入 : 输出），默认 1:1。 */
    private double inputRatio = 1.0D;
    private double outputRatio = 1.0D;

    /** 上一次转换的进度 0~1（文档 9.9 / 9.10 GUI 的进度箭头）。 */
    private double progress;

    /** 无面访问时暴露「输入 + 输出两个罐」的聚合处理器。 */
    private final IFluidHandler combinedHandler = new CombinedHandler(inputTank, outputTank);

    protected TileOxygenMachine() {
        inputTank.setOutput(false);
        outputTank.setOutput(true);
        inputTank.setPipeKind(inputPipe);
        outputTank.setPipeKind(outputPipe);
        refreshRatios();
    }

    /* =====================================================================
     *  子类实现
     * ===================================================================== */

    /** 本机器输入的流体（可能为 null，表示流体注册表不可用）。 */
    protected abstract Fluid inputFluid();

    /** 本机器输出的流体（可能为 null）。 */
    protected abstract Fluid outputFluid();

    /** 配置里比例项的名称（{@code oxygen.liquefier.ratio} / {@code oxygen.vaporizer.ratio}）。 */
    public abstract String ratioConfigKey();

    /** 机器名，用于 NBT 持久化与提示。 */
    public abstract String machineName();

    /* =====================================================================
     *  比例解析（文档 15.12）
     * ===================================================================== */

    /** 从配置重新读取比例；配置不可用时保持 1:1。 */
    public final void refreshRatios() {
        String raw = "1:1";
        try {
            if (Config.configuration != null) {
                raw = Config.configuration.getString(ratioConfigKey(), "oxygen", "1:1",
                        "输入 : 输出 的转换比例（文档 15.12 oxygen.*.ratio）");
            }
        } catch (Throwable ignored) {
            raw = "1:1";
        }
        parseRatio(raw);
    }

    private void parseRatio(String raw) {
        double in = 1.0D;
        double out = 1.0D;
        if (raw != null) {
            final String[] parts = raw.split(":");
            if (parts.length == 2) {
                try {
                    in = Double.parseDouble(parts[0].trim());
                    out = Double.parseDouble(parts[1].trim());
                } catch (NumberFormatException ignored) {
                    in = 1.0D;
                    out = 1.0D;
                }
            }
        }
        if (!Double.isFinite(in) || in <= 0.0D) {
            in = 1.0D;
        }
        if (!Double.isFinite(out) || out <= 0.0D) {
            out = 1.0D;
        }
        this.inputRatio = in;
        this.outputRatio = out;
    }

    public double getInputRatio() {
        return inputRatio;
    }

    public double getOutputRatio() {
        return outputRatio;
    }

    /** 比例的文字形式（例如 {@code 1:1}）。 */
    public String getRatioText() {
        return formatRatio(inputRatio) + ":" + formatRatio(outputRatio);
    }

    private static String formatRatio(double v) {
        return v == Math.floor(v) ? String.valueOf((long) v) : String.valueOf(v);
    }

    /* =====================================================================
     *  管道规则（判定逻辑 9.1 / 9.2）
     * ===================================================================== */

    public TileMachineFluid.PipeKind getInputPipe() {
        return inputPipe;
    }

    public TileMachineFluid.PipeKind getOutputPipe() {
        return outputPipe;
    }

    /**
     * 设置输入管道类型。
     *
     * @return 是否被接受（与当前输出管道同种时拒绝，判定逻辑 9.1）
     */
    public boolean setInputPipe(TileMachineFluid.PipeKind kind) {
        if (!TileMachineFluid.canPair(kind, outputPipe)) {
            return false;
        }
        this.inputPipe = kind == null ? TileMachineFluid.PipeKind.OTHER : kind;
        inputTank.setPipeKind(this.inputPipe);
        markDirty();
        return true;
    }

    /**
     * 设置输出管道类型。
     *
     * @return 是否被接受（与当前输入管道同种时拒绝）
     */
    public boolean setOutputPipe(TileMachineFluid.PipeKind kind) {
        if (!TileMachineFluid.canPair(inputPipe, kind)) {
            return false;
        }
        this.outputPipe = kind == null ? TileMachineFluid.PipeKind.GALACTICRAFT : kind;
        outputTank.setPipeKind(this.outputPipe);
        markDirty();
        return true;
    }

    /** 判定逻辑 9.1：输入输出能否同种管道？false = 禁止（机器不工作）。 */
    public boolean canPipesPair() {
        return TileMachineFluid.canPair(inputPipe, outputPipe);
    }

    /**
     * 输出内容判定（判定逻辑 9.2）。
     *
     * <p>输出管道为星系管道时给星系流体；其它管道在有 MEK 时给 MEK 的气体 / 液体，
     * 否则用本模组注册的通用流体（{@link ModFluids}）。</p>
     */
    public Fluid getOutputFluidForPipe() {
        // TODO(兼容): 当 outputPipe == OTHER 且安装了 Mekanism 时，改为返回 MEK 的氧气 / 液态氧
        // TODO(星系): 当 outputPipe == GALACTICRAFT 时，可改为返回星系自己的氧气 / 液态氧流体
        return outputFluid();
    }

    /* =====================================================================
     *  ITickable：转换
     * ===================================================================== */

    @Override
    public ModularPanel buildUI(PosGuiData data, PanelSyncManager sync, UISettings settings) {
        var in = MachineWidgets.number(sync, "input", inputTank::getFluidAmount);
        var out = MachineWidgets.number(sync, "output", outputTank::getFluidAmount);
        var charge = MachineWidgets.number(sync, "energy", this::getEnergyStored);
        var panel = MachineWidgets.panel(machineName(), 176, 177,
                "tile.interstellar_travel." + machineName() + ".name");
        panel.child(MachineWidgets.slot(sync, containers, "inputItem", INPUT_CONTAINER, 8, 23, true));
        panel.child(MachineWidgets.slot(sync, containers, "returnItem", RETURN_CONTAINER, 8, 54, true));
        panel.child(MachineWidgets.slot(sync, containers, "productItem", PRODUCT_CONTAINER, 150, 23, true));
        panel.child(MachineWidgets.slot(sync, containers, "finishedItem", FINISHED_CONTAINER, 150, 54, false));
        panel.child(MachineWidgets.label(IKey.str("+"), 30, 26, 14));
        panel.child(MachineWidgets.label(IKey.str("-"), 30, 57, 14));
        panel.child(MachineWidgets.gauge(in, TANK_CAPACITY, 43, 21, 14, 53, 0xff6eadd2, true)
                .tooltip(t -> t.add(IKey.lang("gui.interstellar_travel.oxygen.raw"))
                        .add(IKey.dynamic(() -> in.getIntValue() + " / " + TANK_CAPACITY + " mB"))));
        panel.child(MachineWidgets.gauge(out, TANK_CAPACITY, 122, 21, 14, 53, 0xff59a9b0, true)
                .tooltip(t -> t.add(IKey.lang("gui.interstellar_travel.oxygen.product"))
                        .add(IKey.dynamic(() -> out.getIntValue() + " / " + TANK_CAPACITY + " mB"))));
        panel.child(MachineWidgets.gauge(charge, ENERGY_CAPACITY, 103, 79, 64, 6, 0xff55ad67, false)
                .tooltip(t -> t.add(IKey.dynamic(() -> charge.getIntValue() + " / " + ENERGY_CAPACITY + " RF"))));
        panel.child(MachineWidgets.arrow(65, 42, 48, 10));
        return panel;
    }

    public IItemHandler getContainers() {
        return containers;
    }

    public boolean hasContainerInput(ItemStack stack) {
        return OxygenContainers.hasInput(stack, inputFluid(), isGasContainerSlot(INPUT_CONTAINER));
    }

    private boolean isGasContainerSlot(int slot) {
        return (slot != PRODUCT_CONTAINER) == (this instanceof TileOxygenLiquefier);
    }

    private void transferContainer(int slot, TileMachineFluid tank, Fluid fluid, boolean intoMachine) {
        ItemStack current = containers.getStackInSlot(slot);
        ItemStack updated = OxygenContainers.transfer(current, tank, fluid, isGasContainerSlot(slot), intoMachine);
        if (updated != current) containers.setStackInSlot(slot, updated);
    }

    @Override
    public void update() {
        if (world == null || world.isRemote) return;

        transferContainer(INPUT_CONTAINER, inputTank, inputFluid(), true);
        transferContainer(RETURN_CONTAINER, inputTank, inputFluid(), false);
        processOneTick();
        transferContainer(PRODUCT_CONTAINER, outputTank, outputFluid(), false);

        ItemStack productContainer = containers.getStackInSlot(PRODUCT_CONTAINER);
        if (!productContainer.isEmpty() && containers.getStackInSlot(FINISHED_CONTAINER).isEmpty()
                && (OxygenContainers.isFull(productContainer, outputFluid(), isGasContainerSlot(PRODUCT_CONTAINER))
                        || progress == 0.0D && outputTank.isEmpty())) {
            containers.setStackInSlot(FINISHED_CONTAINER, productContainer);
            containers.setStackInSlot(PRODUCT_CONTAINER, ItemStack.EMPTY);
        }
        if (inputTank.consumeDirty() | outputTank.consumeDirty()) markDirty();
    }

    protected void processOneTick() {
        progress = 0.0D;
        if (!canPipesPair() || getEnergyStored() < ENERGY_PER_TICK) return;
        FluidStack input = inputTank.getFluid();
        Fluid output = getOutputFluidForPipe();
        if (input == null || input.getFluid() != inputFluid() || output == null) return;

        double ratio = outputRatio / inputRatio;
        int available = Math.min(PROCESS_RATE, input.amount);
        int produced = Math.min(outputTank.getSpace(), (int) Math.floor(available * ratio));
        if (produced <= 0 || outputTank.fillInternal(new FluidStack(output, produced), false) != produced) return;

        int consumed = Math.min(available, (int) Math.ceil(produced / ratio));
        inputTank.drainInternal(consumed, true);
        outputTank.fillInternal(new FluidStack(output, produced), true);
        energy.extractEnergyInternal(ENERGY_PER_TICK, false);
        progress = (double) consumed / PROCESS_RATE;
        markDirty();
    }

    @Override
    public int receiveEnergy(int amount, boolean simulate) {
        int accepted = energy.receiveEnergy(amount, simulate);
        if (!simulate && accepted > 0) markDirty();
        return accepted;
    }

    @Override public int extractEnergy(int amount, boolean simulate) { return 0; }
    @Override public int getEnergyStored() { return energy.getEnergyStored(); }
    @Override public int getMaxEnergyStored() { return energy.getMaxEnergyStored(); }
    @Override public boolean canExtract() { return false; }
    @Override public boolean canReceive() { return true; }

    @Override
    public void dropContents() {
        if (world == null || world.isRemote) return;
        for (ItemStack stack : containers.nonEmptyStacks()) {
            InventoryHelper.spawnItemStack(world, pos.getX(), pos.getY(), pos.getZ(), stack);
        }
        containers.clearAll();
    }

    public double getProgress() {
        return progress;
    }

    /** 处理进度别名。 */
    public double getCraftProgress() {
        return progress;
    }

    /* =====================================================================
     *  罐体访问
     * ===================================================================== */

    public TileMachineFluid getInputTank() {
        return inputTank;
    }

    public TileMachineFluid getOutputTank() {
        return outputTank;
    }

    /** 外部管道看到的输入口（只进不出）。 */
    public IFluidHandler getInputHandler() {
        return inputTank.asInputOnly();
    }

    /** 外部管道看到的输出口（只出不进）。 */
    public IFluidHandler getOutputHandler() {
        return outputTank.asOutputOnly();
    }

    /** 判定逻辑 9.1：能否接受某种管道做输入。 */
    public boolean canAcceptInput(TileMachineFluid.PipeKind kind) {
        return TileMachineFluid.canPair(kind, outputPipe);
    }

    /** 判定逻辑 9.1：能否把输出接到某种管道上。 */
    public boolean canOutputTo(TileMachineFluid.PipeKind kind) {
        return TileMachineFluid.canPair(inputPipe, kind);
    }

    /* =====================================================================
     *  能力：Forge 流体
     * ===================================================================== */

    private Object gasPort;

    public boolean isGasSide(EnumFacing side) {
        return side == null || (this instanceof TileOxygenLiquefier) == isInputSide(side);
    }

    @Override
    public boolean hasCapability(Capability<?> capability, EnumFacing facing) {
        if (capability == CapabilityEnergy.ENERGY) return true;
        if (isGasSide(facing) && OxygenGasPort.matches(capability)) return true;
        if (capability == CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY) {
            return true;
        }
        return super.hasCapability(capability, facing);
    }

    @Override
    public <T> T getCapability(Capability<T> capability, EnumFacing facing) {
        if (capability == CapabilityEnergy.ENERGY) return CapabilityEnergy.ENERGY.cast(this);
        if (isGasSide(facing) && OxygenGasPort.matches(capability)) {
            if (gasPort == null) gasPort = OxygenGasPort.create(this);
            @SuppressWarnings("unchecked") T port = (T) gasPort;
            return port;
        }
        if (capability == CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY) {
            // 无面（GUI / 容器）时给出「输入 + 输出」聚合视图；有面时按方向区分出入口
            final IFluidHandler handler = facing == null
                    ? combinedHandler
                    : (isInputSide(facing) ? getInputHandler() : getOutputHandler());
            return CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY.cast(handler);
        }
        return super.getCapability(capability, facing);
    }

    /** 哪些面作为输入口。 */
    protected boolean isInputSide(EnumFacing facing) {
        return facing == EnumFacing.UP;
    }

    /**
     * 「输入罐 + 输出罐」聚合视图。
     *
     * <p>只用于 GUI 展示总量 / 总容量；管道仍然通过
     * {@link #getInputHandler()} / {@link #getOutputHandler()} 按方向接入，
     * 以保证文档判定逻辑 9.1 的「输入输出不能同种管道」。</p>
     */
    private static final class CombinedHandler implements IFluidHandler {
        private final TileMachineFluid input;
        private final TileMachineFluid output;

        CombinedHandler(TileMachineFluid input, TileMachineFluid output) {
            this.input = input;
            this.output = output;
        }

        @Override
        public net.minecraftforge.fluids.capability.IFluidTankProperties[] getTankProperties() {
            final net.minecraftforge.fluids.capability.IFluidTankProperties[] a = input.getTankProperties();
            final net.minecraftforge.fluids.capability.IFluidTankProperties[] b = output.getTankProperties();
            final net.minecraftforge.fluids.capability.IFluidTankProperties[] merged =
                    new net.minecraftforge.fluids.capability.IFluidTankProperties[a.length + b.length];
            System.arraycopy(a, 0, merged, 0, a.length);
            System.arraycopy(b, 0, merged, a.length, b.length);
            return merged;
        }

        @Override
        public int fill(FluidStack resource, boolean doFill) {
            return input.fill(resource, doFill);
        }

        @Override
        public FluidStack drain(FluidStack resource, boolean doDrain) {
            return output.drain(resource, doDrain);
        }

        @Override
        public FluidStack drain(int maxDrain, boolean doDrain) {
            return output.drain(maxDrain, doDrain);
        }
    }

    /* =====================================================================
     *  NBT
     * ===================================================================== */

    @Override
    public NBTTagCompound writeToNBT(NBTTagCompound compound) {
        super.writeToNBT(compound);
        energy.writeToNBT(compound);
        containers.writeToNBT(compound);
        compound.setTag("OxygenInputTank", inputTank.writeToNBT(new NBTTagCompound()));
        compound.setTag("OxygenOutputTank", outputTank.writeToNBT(new NBTTagCompound()));
        compound.setString("InputPipe", inputPipe.getId());
        compound.setString("OutputPipe", outputPipe.getId());
        compound.setDouble("InputRatio", inputRatio);
        compound.setDouble("OutputRatio", outputRatio);
        compound.setString("Machine", machineName());
        compound.setDouble("Progress", progress);
        return compound;
    }

    private static boolean isLiquidName(String name) {
        String bare = name.substring(name.indexOf(':') + 1);
        return "liquidoxygen".equals(bare) || "liquid_oxygen".equals(bare);
    }

    private void readTank(TileMachineFluid tank, NBTTagCompound saved, Fluid expected) {
        NBTTagCompound tag = saved.copy();
        if (expected != null && isLiquidName(tag.getString("FluidName")) && isLiquidName(expected.getName())) {
            tag.setString("FluidName", expected.getName());
        }
        tank.readFromNBT(tag);
        FluidStack fluid = tank.getFluid();
        if (fluid != null && fluid.amount > TANK_CAPACITY) fluid.amount = TANK_CAPACITY;
    }

    @Override
    public void readFromNBT(NBTTagCompound compound) {
        super.readFromNBT(compound);
        energy.readFromNBT(compound);
        containers.readFromNBT(compound);
        if (compound.hasKey("OxygenInputTank", 10)) {
            readTank(inputTank, compound.getCompoundTag("OxygenInputTank"), inputFluid());
            readTank(outputTank, compound.getCompoundTag("OxygenOutputTank"), outputFluid());
        } else {
            // The old layout could retain only one stack. Route it to the corresponding phase.
            boolean input = isLiquidName(compound.getString("FluidName")) == (this instanceof TileOxygenVaporizer);
            readTank(input ? inputTank : outputTank, compound, input ? inputFluid() : outputFluid());
        }
        inputPipe = TileMachineFluid.PipeKind.byId(compound.getString("InputPipe"));
        outputPipe = TileMachineFluid.PipeKind.byId(compound.getString("OutputPipe"));
        if (compound.hasKey("InputRatio")) {
            inputRatio = compound.getDouble("InputRatio");
        }
        if (compound.hasKey("OutputRatio")) {
            outputRatio = compound.getDouble("OutputRatio");
        }
        if (inputRatio <= 0.0D || outputRatio <= 0.0D) {
            refreshRatios();
        }
        // 存档里的管道组合若非法（同种），回退到「星系进 / 其他出」
        if (!TileMachineFluid.canPair(inputPipe, outputPipe)) {
            inputPipe = TileMachineFluid.PipeKind.GALACTICRAFT;
            outputPipe = TileMachineFluid.PipeKind.OTHER;
        }
        inputTank.setPipeKind(inputPipe);
        outputTank.setPipeKind(outputPipe);
        inputTank.setOutput(false);
        outputTank.setOutput(true);
        progress = compound.getDouble("Progress");
    }
}
