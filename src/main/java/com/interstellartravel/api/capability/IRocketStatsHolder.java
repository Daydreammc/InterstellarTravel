package com.interstellartravel.api.capability;

/**
 * 「持有火箭强化属性」的能力接口。
 *
 * <p>挂载对象：火箭实体、火箭部件 TileEntity、飞船控制器等。
 * 其它模组获取方式：</p>
 * <pre>{@code
 * IRocketStatsHolder holder = stack.getCapability(ModCapabilities.ROCKET_STATS, null);
 * if (holder != null) holder.getRocketStats().upgrade(RocketStat.HEAT_INSULATION, 3);
 * }</pre>
 */
public interface IRocketStatsHolder {

    /** 永远不返回 null；没有数据的对象应返回一个空实例。 */
    com.interstellartravel.api.rocket.RocketStats getRocketStats();
}
