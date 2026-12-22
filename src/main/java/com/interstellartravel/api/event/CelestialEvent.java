package com.interstellartravel.api.event;

import com.interstellartravel.api.celestial.ICelestialBody;
import com.interstellartravel.api.celestial.ICelestialBodyRegistry;
import com.interstellartravel.api.celestial.IStarSystem;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraftforge.fml.common.eventhandler.Cancelable;
import net.minecraftforge.fml.common.eventhandler.Event;

/**
 * 天体 / 恒星系 / 星球解锁 / 恒星维度伤害相关事件
 * （设定文档 5.1 / 7.1 / 8.3 与判定逻辑 5.1、7.x）。
 */
public final class CelestialEvent {

    private CelestialEvent() {}

    /* ================================================================== */

    /** 天体注册完成之后触发（用于给新天体补数据）。 */
    public static class Register extends Event {

        private final ICelestialBody body;
        private final ICelestialBodyRegistry registry;

        public Register(ICelestialBody body, ICelestialBodyRegistry registry) {
            this.body = body;
            this.registry = registry;
        }

        public ICelestialBody getBody() {
            return body;
        }

        public ICelestialBodyRegistry getRegistry() {
            return registry;
        }
    }

    /** 天体被移除时触发。 */
    public static class Unregister extends Event {

        private final ICelestialBody body;

        public Unregister(ICelestialBody body) {
            this.body = body;
        }

        public ICelestialBody getBody() {
            return body;
        }
    }

    /** 恒星系注册之后触发。 */
    public static class StarSystemRegister extends Event {

        private final IStarSystem starSystem;

        public StarSystemRegister(IStarSystem starSystem) {
            this.starSystem = starSystem;
        }

        public IStarSystem getStarSystem() {
            return starSystem;
        }
    }

    /* ================================================================== */

    /**
     * 星球解锁判定（设定文档 5.1 / 7.1）。
     *
     * <p>默认实现读取 GameStages 的游戏阶段；没有装 GameStages 时永远返回已解锁。
     * 其它模组可以改写结果做自己的进度系统。</p>
     */
    public static class PlanetUnlock extends Event {

        private final ICelestialBody body;
        private final EntityPlayer player;
        private boolean unlocked;

        public PlanetUnlock(ICelestialBody body, EntityPlayer player, boolean unlocked) {
            this.body = body;
            this.player = player;
            this.unlocked = unlocked;
        }

        public ICelestialBody getBody() {
            return body;
        }

        /** 用于判定游戏阶段的主人（可能是 null，例如控制台查询）。 */
        public EntityPlayer getPlayer() {
            return player;
        }

        public boolean isUnlocked() {
            return unlocked;
        }

        public void setUnlocked(boolean unlocked) {
            this.unlocked = unlocked;
        }
    }

    /* ================================================================== */

    /**
     * 星球是否显示在三维地图 / 导航列表上（文档 7.1：
     * {@code planetLock.hiddenWhenLocked}）。
     */
    public static class PlanetVisibility extends Event {

        private final ICelestialBody body;
        private final EntityPlayer player;
        private boolean visible;

        public PlanetVisibility(ICelestialBody body, EntityPlayer player, boolean visible) {
            this.body = body;
            this.player = player;
            this.visible = visible;
        }

        public ICelestialBody getBody() {
            return body;
        }

        public EntityPlayer getPlayer() {
            return player;
        }

        public boolean isVisible() {
            return visible;
        }

        public void setVisible(boolean visible) {
            this.visible = visible;
        }
    }

    /* ================================================================== */

    /**
     * 恒星维度伤害（设定文档 8.3 / 7.1）。
     *
     * <p>默认：{@code 伤害 = 50 - 5y}，直接修改玩家生命值，跳过一切受伤检测。
     * 取消事件即可免伤（例如龙之研究的护盾）。</p>
     */
    @Cancelable
    public static class StarDamage extends Event {

        private final EntityPlayer player;
        private final int y;
        private int damage;

        public StarDamage(EntityPlayer player, int y, int damage) {
            this.player = player;
            this.y = y;
            this.damage = damage;
        }

        public EntityPlayer getPlayer() {
            return player;
        }

        public int getY() {
            return y;
        }

        public int getDamage() {
            return damage;
        }

        public void setDamage(int damage) {
            this.damage = damage;
        }
    }
}
