package com.interstellartravel.api.rocket;

/**
 * 火箭强化属性的修改器。
 *
 * <p>其它模组可以实现本接口并注册到 {@link RocketStatModifierRegistry}，
 * 从而：
 * <ul>
 *   <li>改变某个属性在读取时的<b>等级</b>（例如「装了某台机器，耐高温 +1」）；</li>
 *   <li>改变某个属性在读取时的<b>数值</b>（例如「本维度内隔热减伤减半」）；</li>
 *   <li>阻止某次强化（例如「未解锁科技时不能装终极涂料」）。</li>
 * </ul>
 *
 * <p>全部方法都有默认实现，按需覆写即可。</p>
 */
public interface IRocketStatModifier {

    /** 唯一 id，用于去重与调试。 */
    String getId();

    /**
     * 优先级，数值大的先执行。默认 0。
     * 建议：数据修正用 100，兼容补丁用 50，玩法逻辑用 0。
     */
    default int getPriority() {
        return 0;
    }

    /**
     * 修改等级。
     *
     * @param stat  被读取的属性
     * @param level 当前等级（已经过更高优先级的 modifier）
     * @return 新等级；返回原值表示不修改
     */
    default int modifyLevel(RocketStat stat, int level, RocketStats stats, RocketStatsContext ctx) {
        return level;
    }

    /**
     * 修改数值。
     *
     * @param stat  被读取的属性
     * @param level 最终等级
     * @param value 当前数值
     */
    default double modifyValue(RocketStat stat, int level, double value,
                               RocketStats stats, RocketStatsContext ctx) {
        return value;
    }

    /**
     * 是否允许提升到目标等级。
     *
     * @return false 表示拒绝这次强化
     */
    default boolean canUpgrade(RocketStat stat, int targetLevel,
                               RocketStats stats, RocketStatsContext ctx) {
        return true;
    }
}
