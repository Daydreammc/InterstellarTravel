package com.interstellartravel.world;

import com.interstellartravel.InterstellarTravel;
import com.interstellartravel.api.event.CelestialEvent;
import com.interstellartravel.math.RenderMath;

import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.DamageSource;
import net.minecraft.util.EntityDamageSource;
import net.minecraftforge.common.MinecraftForge;

/**
 * 恒星维度伤害（设定文档 8.3 与判定逻辑 7.1 / 7.2）。
 *
 * <pre>
 * Y ≤ 10 ?
 *   ├── 否 ──► 安全
 *   └── 是
 *       伤害 = 50 - 5y（int 类型，由 RenderMath.starDamage 给出）
 *       每 0.5 秒造成一次
 *       直接修改玩家血量，跳过一切伤害检测
 * </pre>
 *
 * <p>调用入口是 {@code CommonEventHandler.onPlayerTick}（每 2 tick 触发一次），
 * 频率控制仍然用 {@link RenderMath#shouldDamageThisTick(long)} 判定，
 * 因此实际间隔严格是 10 tick = 0.5 秒。</p>
 */
public final class StarDimensionHandler {

    private StarDimensionHandler() {}

    /** 自定义伤害类型的注册名（文档要求 DamageSource 名为 interstellar_travel.fusion）。 */
    public static final String FUSION_DAMAGE_TYPE = "interstellar_travel.fusion";

    /**
     * 聚变反应伤害源。
     *
     * <p>死亡消息「玩家名 成为了聚变反应的燃料」由 {@link #getDeathMessage} 直接给出，
     * 这样即使别人还没补语言文件也不会显示成裸键名；同时我们仍然设置了
     * {@code damageType}，语言文件里补上
     * {@code death.attack.interstellar_travel.fusion} 之后也可以改由原版本地化路径接管。</p>
     */
    public static class SourceFusion extends EntityDamageSource {

        public static final SourceFusion INSTANCE = new SourceFusion();

        public SourceFusion() {
            super(FUSION_DAMAGE_TYPE, null);
            // 恒星是环境伤害：不吃护甲 / 附魔减伤
            setDamageBypassesArmor();
        }

        @Override
        public net.minecraft.util.text.ITextComponent getDeathMessage(EntityLivingBase victim) {
            final String name = victim == null ? "" : victim.getName();
            return new net.minecraft.util.text.TextComponentString(name + " 成为了聚变反应的燃料");
        }
    }

    /**
     * 处理一个玩家的恒星维度伤害。
     *
     * <p>签名由 {@code CommonEventHandler} 固定，不要改。</p>
     */
    public static void tickPlayer(EntityPlayer player) {
        if (player == null || player.world == null) {
            return;
        }
        if (player.world.isRemote || player.isDead) {
            return;
        }
        // 只在恒星维度生效（太空 / 空间站维度由星系负责）
        if (!ModDimensions.isStarDimension(player.world.provider.getDimension())) {
            return;
        }
        // 创造 / 旁观模式免疫，避免把调试中的玩家烧死
        if (player.isCreative() || player.isSpectator()) {
            return;
        }

        final int y = (int) Math.floor(player.posY);

        // ---- 判定逻辑 7.1 第一步：Y ≤ 10 才受伤 ----
        if (!RenderMath.inStarDamageZone(y)) {
            return;
        }
        // ---- 判定逻辑 7.1 第三步：每 0.5 秒（10 tick）一次 ----
        if (!RenderMath.shouldDamageThisTick(player.world.getTotalWorldTime())) {
            return;
        }

        final int baseDamage = RenderMath.starDamage(y);
        if (baseDamage <= 0) {
            return;
        }

        // ---- 先发事件：被取消则免伤（例如龙之研究的护盾，文档 17）----
        final CelestialEvent.StarDamage event =
                new CelestialEvent.StarDamage(player, y, baseDamage);
        if (MinecraftForge.EVENT_BUS.post(event)) {
            return;
        }
        final int damage = event.getDamage();
        if (damage <= 0) {
            return;
        }

        // ---- 判定逻辑 7.1 第四步：直接修改生命值，跳过一切受伤检测 ----
        try {
            final float next = player.getHealth() - damage;
            if (next > 0.0F) {
                player.setHealth(next);
            } else {
                // 先把血量压到 1，再用一个必死伤害走完原版死亡流程
                // （死亡消息 / 死亡事件 / 掉落处理），伤害数值完全由本模组决定
                player.setHealth(1.0F);
                killByFusion(player);
            }
        } catch (Throwable t) {
            if (InterstellarTravel.logger != null) {
                InterstellarTravel.logger.error("恒星维度伤害应用失败", t);
            }
        }
    }

    /**
     * 判定逻辑 7.2：生命值 ≤ 0 -> 死亡。
     *
     * <p>用 {@code attackEntityFrom} 只是为了触发原版的死亡流程；
     * 「跳过一切受伤检测」体现在：伤害数值不是算出来的，
     * 而是我们直接把生命值推到死亡线。</p>
     */
    private static void killByFusion(EntityPlayer player) {
        if (player.isDead) {
            return;
        }
        try {
            player.attackEntityFrom(SourceFusion.INSTANCE, Float.MAX_VALUE);
        } catch (Throwable t) {
            if (InterstellarTravel.logger != null) {
                InterstellarTravel.logger.error("恒星维度死亡处理失败", t);
            }
        }
        if (!player.isDead) {
            // 兜底：极端情况下（例如被别的模组取消了死亡事件）直接置死
            player.setHealth(0.0F);
            player.onDeath(SourceFusion.INSTANCE);
        }
    }

    /** 供外部（例如兼容层）取得聚变伤害源。 */
    public static DamageSource fusionSource() {
        return SourceFusion.INSTANCE;
    }
}
