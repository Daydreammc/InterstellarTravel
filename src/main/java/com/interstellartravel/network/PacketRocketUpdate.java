package com.interstellartravel.network;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

import io.netty.buffer.ByteBuf;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraftforge.fml.common.network.ByteBufUtils;
import net.minecraftforge.fml.common.network.simpleimpl.MessageContext;

/**
 * 服务端 -> 客户端：火箭飞行状态同步（设定文档 6.5 / 6.7 / 13.4）。
 *
 * <p>同步内容：当前高度、速度、燃料、是否损坏、剩余级数、油门、目标天体，
 * 以及各级推进器数量——渲染器（{@code RenderRocket}）要靠推进器数量拼出
 * 「头部 + N×箭体 + M×燃料箱 + 发动机 + 助推器」的模型（文档 13.4）。</p>
 */
public class PacketRocketUpdate extends PacketBase {

    private UUID rocketId;
    private double height;
    private double velocity;
    private double fuel;
    private boolean damaged;
    private int stagesRemaining;
    private float throttle;
    private String targetBodyId = "";
    /** 推进器等级 id -> 数量，例如 {@code T1 -> 3}。 */
    private Map<String, Integer> thrusterCounts = new LinkedHashMap<String, Integer>();

    public PacketRocketUpdate() {}

    public PacketRocketUpdate(UUID rocketId, double height, double velocity, double fuel,
                              boolean damaged, int stagesRemaining, float throttle,
                              String targetBodyId, Map<String, Integer> thrusterCounts) {
        this.rocketId = rocketId;
        this.height = height;
        this.velocity = velocity;
        this.fuel = fuel;
        this.damaged = damaged;
        this.stagesRemaining = stagesRemaining;
        this.throttle = throttle;
        this.targetBodyId = targetBodyId == null ? "" : targetBodyId;
        if (thrusterCounts != null) {
            this.thrusterCounts = new LinkedHashMap<String, Integer>(thrusterCounts);
        }
    }

    /* =====================================================================
     *  序列化：用 NBT 保证字段可向前兼容地增删
     * ===================================================================== */

    @Override
    public void fromBytes(ByteBuf buf) {
        final NBTTagCompound tag = ByteBufUtils.readTag(buf);
        if (tag == null) {
            return;
        }
        if (tag.hasKey("RocketId")) {
            try {
                rocketId = UUID.fromString(tag.getString("RocketId"));
            } catch (IllegalArgumentException ignored) {
                rocketId = null;
            }
        }
        height = tag.getDouble("Height");
        velocity = tag.getDouble("Velocity");
        fuel = tag.getDouble("Fuel");
        damaged = tag.getBoolean("Damaged");
        stagesRemaining = tag.getInteger("Stages");
        throttle = tag.getFloat("Throttle");
        targetBodyId = tag.getString("Target");
        thrusterCounts = new LinkedHashMap<String, Integer>();
        final NBTTagCompound counts = tag.getCompoundTag("Thrusters");
        for (String tier : counts.getKeySet()) {
            thrusterCounts.put(tier, Integer.valueOf(counts.getInteger(tier)));
        }
    }

    @Override
    public void toBytes(ByteBuf buf) {
        final NBTTagCompound tag = new NBTTagCompound();
        if (rocketId != null) {
            tag.setString("RocketId", rocketId.toString());
        }
        tag.setDouble("Height", height);
        tag.setDouble("Velocity", velocity);
        tag.setDouble("Fuel", fuel);
        tag.setBoolean("Damaged", damaged);
        tag.setInteger("Stages", stagesRemaining);
        tag.setFloat("Throttle", throttle);
        tag.setString("Target", targetBodyId == null ? "" : targetBodyId);
        final NBTTagCompound counts = new NBTTagCompound();
        for (Map.Entry<String, Integer> e : thrusterCounts.entrySet()) {
            if (e.getKey() != null && e.getValue() != null) {
                counts.setInteger(e.getKey(), e.getValue().intValue());
            }
        }
        tag.setTag("Thrusters", counts);
        ByteBufUtils.writeTag(buf, tag);
    }

    /* =====================================================================
     *  处理
     * ===================================================================== */

    @Override
    @net.minecraftforge.fml.relauncher.SideOnly(net.minecraftforge.fml.relauncher.Side.CLIENT)
    protected void handleClient(final MessageContext ctx) {
        if (ctx.side != net.minecraftforge.fml.relauncher.Side.CLIENT) {
            return;
        }
        runOnClientThread(ctx, new Runnable() {
            @Override
            public void run() {
                if (rocketId == null) {
                    return;
                }
                final com.interstellartravel.entity.EntityRocket rocket =
                        com.interstellartravel.entity.EntityRocket.getByUuid(rocketId);
                if (rocket != null) {
                    rocket.applyClientUpdate(height, velocity, fuel, damaged, stagesRemaining,
                            throttle, targetBodyId, thrusterCounts);
                }
            }
        });
    }

    /* =====================================================================
     *  读取
     * ===================================================================== */

    public UUID getRocketId() { return rocketId; }
    public double getHeight() { return height; }
    public double getVelocity() { return velocity; }
    public double getFuel() { return fuel; }
    public boolean isDamaged() { return damaged; }
    public int getStagesRemaining() { return stagesRemaining; }
    public float getThrottle() { return throttle; }
    public String getTargetBodyId() { return targetBodyId; }
    public Map<String, Integer> getThrusterCounts() { return thrusterCounts; }
}
