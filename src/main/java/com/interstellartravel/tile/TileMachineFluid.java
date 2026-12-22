package com.interstellartravel.tile;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidTank;
import net.minecraftforge.fluids.capability.IFluidHandler;
import net.minecraftforge.fluids.capability.IFluidTankProperties;

/**
 * 氧气机器用的流体罐（设定文档 9.9 / 9.10 与判定逻辑「九、氧气机器判定逻辑」）。
 *
 * <h2>管道类型</h2>
 * <p>判定逻辑 9.1 / 9.2 把管道分成两类：</p>
 * <ul>
 *   <li>{@link PipeKind#GALACTICRAFT}：星系管道 —— 读取 / 输出星系自己的气体 / 液体；</li>
 *   <li>{@link PipeKind#OTHER}：其它模组的管道 —— 有 MEK 时输出 MEK 气体 / 液体，
 *       否则自动注册为其它模组能识别的流体。</li>
 * </ul>
 *
 * <p><b>核心规则</b>：同一台机器的「输入管道类型」与「输出管道类型」不能相同
 * （{@link #canPair(PipeKind, PipeKind)} 返回 false 时禁止接管道）。</p>
 */
public class TileMachineFluid extends FluidTank {

    /** 管道种类（文档判定逻辑 9.1 / 9.2）。 */
    public enum PipeKind {
        /** 星系（Galacticraft）管道。 */
        GALACTICRAFT("galacticraft"),
        /** 其它模组管道：有 MEK 走 MEK 气体 / 液体，否则自动注册的通用流体。 */
        OTHER("other");

        private final String id;

        PipeKind(String id) {
            this.id = id;
        }

        public String getId() {
            return id;
        }

        public static PipeKind byId(String id) {
            if (id != null) {
                for (PipeKind kind : values()) {
                    if (kind.id.equalsIgnoreCase(id)) {
                        return kind;
                    }
                }
            }
            return OTHER;
        }
    }

    private final String tankName;
    private PipeKind pipeKind = PipeKind.OTHER;
    private boolean output;
    private boolean dirty;

    public TileMachineFluid(String tankName, int capacity) {
        super(capacity);
        this.tankName = tankName;
    }

    /* =====================================================================
     *  管道规则
     * ===================================================================== */

    /**
     * 判定逻辑 9.1：输入输出能否同种管道？
     *
     * @return true 表示<b>允许</b>（两种管道类型不同）
     */
    public static boolean canPair(PipeKind input, PipeKind output) {
        return input != output;
    }

    public String getTankName() {
        return tankName;
    }

    public PipeKind getPipeKind() {
        return pipeKind;
    }

    public void setPipeKind(PipeKind pipeKind) {
        this.pipeKind = pipeKind == null ? PipeKind.OTHER : pipeKind;
    }

    /** 本罐是输入罐还是输出罐。 */
    public boolean isOutput() {
        return output;
    }

    public void setOutput(boolean output) {
        this.output = output;
    }

    /* =====================================================================
     *  便捷读写
     * ===================================================================== */

    // Forge 的公开 fill/drain 会转调内部方法，这里只调用父类内部实现。
    @Override
    public int fillInternal(FluidStack resource, boolean doFill) {
        int added = super.fillInternal(resource, doFill);
        if (doFill && added > 0) dirty = true;
        return added;
    }

    @Override
    public FluidStack drainInternal(int maxDrain, boolean doDrain) {
        FluidStack removed = super.drainInternal(maxDrain, doDrain);
        if (doDrain && removed != null && removed.amount > 0) dirty = true;
        return removed;
    }

    /** 是否有未同步的变更。 */
    public boolean isDirty() {
        return dirty;
    }

    /** 读取并清除脏标记（供 TileEntity 决定是否 markDirty）。 */
    public boolean consumeDirty() {
        final boolean was = dirty;
        dirty = false;
        return was;
    }

    public int getSpace() {
        return Math.max(0, capacity - getFluidAmount());
    }

    public boolean isEmpty() {
        return getFluidAmount() <= 0;
    }

    public boolean isFull() {
        return getFluidAmount() >= capacity;
    }

    /** 只接受指定流体名的输入（其它一律拒绝，保证「氧气 -> 液态氧」不串味）。 */
    public boolean acceptsFluidName(String fluidName) {
        if (fluidName == null) {
            return true;
        }
        final FluidStack current = getFluid();
        if (current == null) {
            return true;
        }
        return current.getFluid() != null && fluidName.equals(current.getFluid().getName());
    }

    /* =====================================================================
     *  NBT
     * ===================================================================== */

    /**
     * 写入本罐的 NBT。
     *
     * <p>覆盖 {@link FluidTank#writeToNBT(NBTTagCompound)}，在标准流体数据之外
     * 追加管道类型与输入 / 输出标记。</p>
     */
    @Override
    public NBTTagCompound writeToNBT(NBTTagCompound tag) {
        super.writeToNBT(tag);
        tag.setString(tankName + "PipeKind", pipeKind.getId());
        tag.setBoolean(tankName + "Output", output);
        return tag;
    }

    /**
     * 读取本罐的 NBT。
     *
     * <p>覆盖 {@link FluidTank#readFromNBT(NBTTagCompound)}；管道类型与输入 / 输出标记
     * 用带罐名前缀的键保存，因此同一个机器里两个罐不会互相覆盖。</p>
     */
    @Override
    public FluidTank readFromNBT(NBTTagCompound tag) {
        super.readFromNBT(tag);
        setPipeKind(PipeKind.byId(tag.getString(tankName + "PipeKind")));
        setOutput(tag.getBoolean(tankName + "Output"));
        return this;
    }

    /* =====================================================================
     *  外部包装
     * ===================================================================== */

    /**
     * 生成一个「只做输入」或「只做输出」的 {@link IFluidHandler}。
     *
     * <p>管道接入时用这个包装，避免其它模组的管道反向抽走输入罐的液体。</p>
     */
    public IFluidHandler asInputOnly() {
        return new InputOnlyHandler(this);
    }

    public IFluidHandler asOutputOnly() {
        return new OutputOnlyHandler(this);
    }

    @Override
    public IFluidTankProperties[] getTankProperties() {
        return super.getTankProperties();
    }

    /* ------------------------------------------------------------------ */

    private static final class InputOnlyHandler implements IFluidHandler {
        private final TileMachineFluid tank;

        InputOnlyHandler(TileMachineFluid tank) {
            this.tank = tank;
        }

        @Override
        public IFluidTankProperties[] getTankProperties() {
            return tank.getTankProperties();
        }

        @Override
        public int fill(FluidStack resource, boolean doFill) {
            return tank.fill(resource, doFill);
        }

        @Override
        public FluidStack drain(FluidStack resource, boolean doDrain) {
            return null;
        }

        @Override
        public FluidStack drain(int maxDrain, boolean doDrain) {
            return null;
        }
    }

    private static final class OutputOnlyHandler implements IFluidHandler {
        private final TileMachineFluid tank;

        OutputOnlyHandler(TileMachineFluid tank) {
            this.tank = tank;
        }

        @Override
        public IFluidTankProperties[] getTankProperties() {
            return tank.getTankProperties();
        }

        @Override
        public int fill(FluidStack resource, boolean doFill) {
            return 0;
        }

        @Override
        public FluidStack drain(FluidStack resource, boolean doDrain) {
            return tank.drain(resource, doDrain);
        }

        @Override
        public FluidStack drain(int maxDrain, boolean doDrain) {
            return tank.drain(maxDrain, doDrain);
        }
    }
}
