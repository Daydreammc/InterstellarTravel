package com.interstellartravel.api.event;

import com.interstellartravel.api.rocket.RocketStat;
import com.interstellartravel.api.rocket.RocketStats;
import com.interstellartravel.api.rocket.RocketStatsContext;

import net.minecraftforge.fml.common.eventhandler.Event;

/**
 * 火箭强化属性相关事件。
 *
 * <p>与 {@link com.interstellartravel.api.rocket.IRocketStatModifier} 相比，
 * 事件方式不需要注册对象，适合做「临时 / 条件性」的改动。
 * 事件总是在全部 modifier 执行完之后触发。</p>
 */
public class RocketStatsEvent extends Event {

    private final RocketStat stat;
    private final RocketStats stats;
    private final RocketStatsContext context;

    protected RocketStatsEvent(RocketStat stat, RocketStats stats, RocketStatsContext context) {
        this.stat = stat;
        this.stats = stats;
        this.context = context == null ? RocketStatsContext.unknown() : context;
    }

    public RocketStat getStat() {
        return stat;
    }

    public RocketStats getStats() {
        return stats;
    }

    public RocketStatsContext getContext() {
        return context;
    }

    /* ================================================================== */

    /** 修改某个强化属性被读取时的等级。 */
    public static class ModifyLevel extends RocketStatsEvent {

        private int level;

        public ModifyLevel(RocketStat stat, int level, RocketStats stats, RocketStatsContext ctx) {
            super(stat, stats, ctx);
            this.level = level;
        }

        public int getLevel() {
            return level;
        }

        public void setLevel(int level) {
            this.level = level;
        }

        public void addLevel(int delta) {
            this.level += delta;
        }
    }

    /* ================================================================== */

    /** 修改某个强化属性被读取时的数值。 */
    public static class ModifyValue extends RocketStatsEvent {

        private final int level;
        private double value;

        public ModifyValue(RocketStat stat, int level, double value,
                           RocketStats stats, RocketStatsContext ctx) {
            super(stat, stats, ctx);
            this.level = level;
            this.value = value;
        }

        public int getLevel() {
            return level;
        }

        public double getValue() {
            return value;
        }

        public void setValue(double value) {
            this.value = value;
        }

        public void multiply(double factor) {
            this.value *= factor;
        }
    }

    /* ================================================================== */

    /** 是否允许把某个强化属性升到目标等级（例如「科技未解锁」）。 */
    public static class CanUpgrade extends RocketStatsEvent {

        private final int targetLevel;
        private boolean allowed = true;

        public CanUpgrade(RocketStat stat, int targetLevel, RocketStats stats, RocketStatsContext ctx) {
            super(stat, stats, ctx);
            this.targetLevel = targetLevel;
        }

        public int getTargetLevel() {
            return targetLevel;
        }

        public boolean isAllowed() {
            return allowed;
        }

        public void setAllowed(boolean allowed) {
            this.allowed = allowed;
        }
    }

    /* ================================================================== */

    /** 在火箭强化台上成功应用一次强化之后触发（用于播放音效 / 消耗经验等）。 */
    public static class Applied extends RocketStatsEvent {

        private final int fromLevel;
        private final int toLevel;

        public Applied(RocketStat stat, int fromLevel, int toLevel,
                       RocketStats stats, RocketStatsContext ctx) {
            super(stat, stats, ctx);
            this.fromLevel = fromLevel;
            this.toLevel = toLevel;
        }

        public int getFromLevel() {
            return fromLevel;
        }

        public int getToLevel() {
            return toLevel;
        }
    }
}
