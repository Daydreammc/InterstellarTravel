package com.interstellartravel.entity;

import java.util.UUID;

import net.minecraft.entity.Entity;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

/**
 * 发射平台实体（设定文档 6.4）。
 *
 * <pre>
 * 发射平台：自动收起，存入火箭自带存储空间
 * </pre>
 *
 * <p>生命周期：</p>
 * <ol>
 *   <li>火箭放置时随之生成，记录在火箭的 {@code launchPadPos} 上；</li>
 *   <li>火箭起飞那一 tick（{@code EntityRocket.collectLaunchPad}）把它从世界移除，
 *       同时以 {@link ItemStack} 的形式存进火箭自带存储空间；</li>
 *   <li>着陆后可由火箭重新放出（文档 6.11：降落到飞船 / 空间站时「只放发射平台」）。</li>
 * </ol>
 */
public class EntityLaunchPad extends Entity {

    /** 关联的火箭 UUID。 */
    private UUID rocketId;
    /** 本方块的物品形式（收起后交还给火箭）。 */
    private ItemStack padStack;
    /** 是否已被火箭收起。 */
    private boolean collected;

    public EntityLaunchPad(World world) {
        super(world);
        // 发射平台是一个平铺的方块：3 × 1 × 3
        setSize(3.0F, 1.0F);
        this.noClip = true;
    }

    @Override
    protected void entityInit() {
        // 没有需要自动同步的状态；位置同步由实体追踪负责
    }

    /* =====================================================================
     *  getter / setter
     * ===================================================================== */

    public UUID getRocketId() {
        return rocketId;
    }

    public void setRocketId(UUID rocketId) {
        this.rocketId = rocketId;
    }

    public ItemStack getPadStack() {
        return padStack == null ? ItemStack.EMPTY : padStack;
    }

    public void setPadStack(ItemStack padStack) {
        this.padStack = padStack;
    }

    public boolean isCollected() {
        return collected;
    }

    /** 火箭起飞时调用：把自己标记为「已收起」并交给火箭。 */
    public ItemStack collect() {
        this.collected = true;
        this.setDead();
        return getPadStack();
    }

    /* =====================================================================
     *  每 tick
     * ===================================================================== */

    @Override
    public void onUpdate() {
        super.onUpdate();
        if (world == null || world.isRemote) {
            return;
        }
        // 关联火箭没了 -> 平台自己也没必要留着
        if (rocketId != null && EntityRocket.getByUuid(rocketId) == null) {
            this.setDead();
        }
    }

    /** 放置到指定方块坐标。 */
    public void placeAt(BlockPos pos) {
        this.setPosition(pos.getX() + 0.5D, pos.getY(), pos.getZ() + 0.5D);
    }

    /* =====================================================================
     *  NBT
     * ===================================================================== */

    @Override
    protected void readEntityFromNBT(NBTTagCompound compound) {
        if (compound.hasKey("RocketId")) {
            try {
                rocketId = UUID.fromString(compound.getString("RocketId"));
            } catch (IllegalArgumentException ignored) {
                rocketId = null;
            }
        }
        padStack = compound.hasKey("PadStack")
                ? new ItemStack(compound.getCompoundTag("PadStack")) : null;
        collected = compound.getBoolean("Collected");
    }

    @Override
    protected void writeEntityToNBT(NBTTagCompound compound) {
        if (rocketId != null) {
            compound.setString("RocketId", rocketId.toString());
        }
        if (padStack != null && !padStack.isEmpty()) {
            compound.setTag("PadStack", padStack.serializeNBT());
        }
        compound.setBoolean("Collected", collected);
    }

    @Override
    public boolean canBeCollidedWith() {
        return !isDead;
    }

    @Override
    public boolean hasNoGravity() {
        return true;
    }

    @Override
    public String toString() {
        return "EntityLaunchPad{" + getUniqueID() + ", 火箭=" + rocketId
                + ", 已收起=" + collected + "}";
    }
}
