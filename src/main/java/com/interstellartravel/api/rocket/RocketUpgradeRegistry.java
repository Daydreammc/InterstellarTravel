package com.interstellartravel.api.rocket;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import com.interstellartravel.api.event.RocketStatsEvent;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraftforge.common.MinecraftForge;

/**
 * 「火箭强化道具」注册表（设定文档 9.13 火箭强化台 + 10.8 ~ 10.17 涂料）。
 *
 * <p>强化台（9.13）本身只做三件事：找到火箭、找出玩家放进来的道具、让道具
 * 对火箭的 {@link RocketStats} 做一次修改。最后这一步的规则就放在本注册表里，
 * 因此：</p>
 *
 * <ul>
 *   <li><b>本模组的 10 种涂料</b>全部由 {@code ItemRocketPaint} 在本注册表登记；</li>
 *   <li><b>其它模组</b>可以注册自己的涂料 / 强化道具：
 *       <pre>{@code
 *       // 1) 现成的两种（推荐）：分级属性 / 计数属性
 *       RocketUpgradeRegistry.registerStatPaint(MyItems.RADIATION_PAINT,
 *               RocketStat.get("radiation_shield"), 3);
 *       RocketUpgradeRegistry.registerCounterPaint(MyItems.HULL_PATCH,
 *               RocketStat.SHELL_STRENGTH, 5000.0D);
 *
 *       // 2) 完全自定义：可以做任意判定（消耗经验、要求维度、随机成功……）
 *       RocketUpgradeRegistry.register(MyItems.SMART_PAINT,
 *               new RocketUpgradeRegistry.IRocketUpgrade() {
 *                   @Override
 *                   public boolean apply(RocketStats stats, RocketStatsContext ctx,
 *                                        ItemStack stack) {
 *                       if (ctx.getDimensionId() == null) return false;
 *                       return stats.upgrade(RocketStat.THRUST_BONUS, 2, ctx);
 *                   }
 *               });
 *       }</pre></li>
 * </ul>
 *
 * <h2>返回值语义</h2>
 * <p>{@code apply(...)} 返回 {@code true} 表示「这次强化生效了」，强化台据此决定是否
 * 消耗该道具；返回 {@code false} 表示不消耗（例如等级已满、耐久已满、条件不满足）。
 * 这样一来，玩家在强化台上反复放同一个涂料不会白白浪费。</p>
 *
 * <h2>与 {@link IRocketStatModifier} 的分工</h2>
 * <ul>
 *   <li>本注册表：<b>一次性写入</b>，改变火箭身上保存的数据（属性的原始值）；</li>
 *   <li>{@link IRocketStatModifier}：<b>读取时改写</b>，不改变保存的数据。</li>
 * </ul>
 */
public final class RocketUpgradeRegistry {

    private RocketUpgradeRegistry() {}

    /* =====================================================================
     *  扩展接口
     * ===================================================================== */

    /**
     * 一个强化道具（涂料 / 补丁 / 任何能在火箭强化台上使用的东西）。
     *
     * <p>实现必须是<b>无副作用可重复调用</b>的：强化台可能因为等级已满而调用多次。</p>
     */
    public interface IRocketUpgrade {

        /**
         * 对目标火箭应用一次强化。
         *
         * @param stats 目标火箭的强化属性（可以直接读写）
         * @param ctx   上下文：维度 id、天体 id、坐标、主人 UUID（可能为 {@link RocketStatsContext#unknown()}）
         * @param stack 被使用的道具本身（一般数量为 1），实现可以读它的 NBT
         * @return {@code true} = 生效（强化台会消耗该道具）；{@code false} = 不生效
         */
        boolean apply(RocketStats stats, RocketStatsContext ctx, ItemStack stack);

        /**
         * 【可选的扩展方法】本道具针对的属性；返回 {@code null} 表示「不关心」。
         *
         * <p>只用于在强化成功后触发 {@link RocketStatsEvent.Applied} 事件（附带的等级信息），
         * 不影响强化本身的逻辑。</p>
         */
        default RocketStat getTargetStat() {
            return null;
        }

        /**
         * 【可选的扩展方法】本道具针对的目标等级（分级属性用；计数属性返回 0）。
         */
        default int getTargetLevel() {
            return 0;
        }
    }

    /* =====================================================================
     *  注册表本体
     * ===================================================================== */

    private static final Map<Item, IRocketUpgrade> UPGRADES =
            new ConcurrentHashMap<Item, IRocketUpgrade>();

    /**
     * 注册一个强化道具（设定文档 9.13 / 10.8 ~ 10.17）。
     *
     * <p>同一个 {@link Item} 重复注册会覆盖旧的实现；子类型（meta）共用同一个实现，
     * 需要按 meta 区分时请在 {@code apply(...)} 里读 {@code stack.getMetadata()}。</p>
     *
     * @param item    强化道具物品
     * @param upgrade 行为；为 {@code null} 时等价于注销
     */
    public static void register(Item item, IRocketUpgrade upgrade) {
        if (item == null) {
            return;
        }
        if (upgrade == null) {
            UPGRADES.remove(item);
            return;
        }
        UPGRADES.put(item, upgrade);
    }

    /** 注销；返回被移除的实现（没有则返回 {@code null}）。 */
    public static IRocketUpgrade unregister(Item item) {
        return item == null ? null : UPGRADES.remove(item);
    }

    /** 查询某个物品的强化实现；未注册返回 {@code null}。 */
    public static IRocketUpgrade get(Item item) {
        return item == null ? null : UPGRADES.get(item);
    }

    /** 查询某个物品堆的强化实现；未注册返回 {@code null}。 */
    public static IRocketUpgrade get(ItemStack stack) {
        return (stack == null || stack.isEmpty()) ? null : get(stack.getItem());
    }

    /** 是否已经注册过。 */
    public static boolean isRegistered(Item item) {
        return get(item) != null;
    }

    /** 已注册的道具数量（调试用）。 */
    public static int size() {
        return UPGRADES.size();
    }

    /* =====================================================================
     *  两种现成的实现（涂料最常用）
     * ===================================================================== */

    /**
     * 注册一个「分级属性涂料」。
     *
     * <p>语义对应文档 10.11 ~ 10.16：使用一个涂料就让火箭的该属性<b>达到</b>指定等级
     * （只升不降，已经达到或超过时不消耗道具）。</p>
     *
     * @param item  涂料物品
     * @param stat  目标属性，建议 {@link RocketStat.Kind#LEVELED}
     * @param level 目标等级（1 ~ {@link RocketStat#getMaxLevel()}）
     */
    public static void registerStatPaint(Item item, final RocketStat stat, final int level) {
        register(item, new IRocketUpgrade() {
            @Override
            public boolean apply(RocketStats stats, RocketStatsContext ctx, ItemStack stack) {
                if (stats == null || stat == null) {
                    return false;
                }
                // 文档 10.11：使用一个来使火箭隔热属性「达到」基础(I)等级 -> 用 upgrade 保证只升不降
                return stats.upgrade(stat, level,
                        ctx == null ? RocketStatsContext.unknown() : ctx);
            }

            @Override
            public RocketStat getTargetStat() {
                return stat;
            }

            @Override
            public int getTargetLevel() {
                return level;
            }

            @Override
            public String toString() {
                return "StatPaint{" + stat.getId() + " -> " + level + "}";
            }
        });
    }

    /**
     * 注册一个「计数属性涂料 / 补丁」。
     *
     * <p>语义对应文档 10.17（碳—碳复合烧蚀层恢复烧蚀层耐久）：把计数属性
     * <b>恢复到</b> {@code value}；当前值已经不低于 {@code value} 时不再消耗道具。</p>
     *
     * @param item  物品
     * @param stat  目标属性，建议 {@link RocketStat.Kind#COUNTER}
     * @param value 恢复到的数值
     */
    public static void registerCounterPaint(Item item, final RocketStat stat, final double value) {
        register(item, new IRocketUpgrade() {
            @Override
            public boolean apply(RocketStats stats, RocketStatsContext ctx, ItemStack stack) {
                if (stats == null || stat == null || value <= 0.0D) {
                    return false;
                }
                // 已经不低于目标值：不需要消耗道具
                if (stats.getRawCounter(stat) >= value) {
                    return false;
                }
                stats.setRawCounter(stat, value);
                return true;
            }

            @Override
            public RocketStat getTargetStat() {
                return stat;
            }

            @Override
            public String toString() {
                return "CounterPaint{" + stat.getId() + " -> " + value + "}";
            }
        });
    }

    /* =====================================================================
     *  使用
     * ===================================================================== */

    /**
     * 让一个道具堆对目标火箭生效（<b>火箭强化台 9.13 请优先调用本方法</b>）。
     *
     * <p>与直接 {@code get(item).apply(...)} 的区别：本方法在成功后额外触发
     * {@link RocketStatsEvent.Applied}，方便其它模组播报 / 记录 / 消耗经验。</p>
     *
     * @return {@code true} = 强化生效（调用方应消耗 1 个 {@code stack}）
     */
    public static boolean apply(ItemStack stack, RocketStats stats, RocketStatsContext ctx) {
        if (stats == null) {
            return false;
        }
        final IRocketUpgrade upgrade = get(stack);
        if (upgrade == null) {
            return false;
        }
        final RocketStatsContext context =
                ctx == null ? RocketStatsContext.unknown() : ctx;
        final RocketStat target = upgrade.getTargetStat();
        final int fromLevel = target == null ? 0 : stats.getRawLevel(target);

        final boolean applied;
        try {
            applied = upgrade.apply(stats, context, stack);
        } catch (Throwable t) {
            org.apache.logging.log4j.LogManager.getLogger("InterstellarTravel")
                    .error("[API] 火箭强化道具 {} 执行失败", upgrade, t);
            return false;
        }
        if (!applied) {
            return false;
        }
        if (target != null && target.getKind() == RocketStat.Kind.LEVELED) {
            postEvent(new RocketStatsEvent.Applied(target, fromLevel,
                    stats.getRawLevel(target), stats, context));
        }
        return true;
    }

    /** 该物品堆是否是一个已注册的强化道具。 */
    public static boolean hasUpgrade(ItemStack stack) {
        return get(stack) != null;
    }

    /* =====================================================================
     *  工具
     * ===================================================================== */

    /**
     * 读取「属性在某一等级下的数值」，并对 {@link RocketStat.Kind#COUNTER} 做兜底。
     *
     * <p>文档 10.17 要求碳—碳复合烧蚀层把烧蚀层耐久恢复到
     * {@code RocketStat.ABLATION_LAYER.getValueForLevel(3)}；但
     * {@link RocketStat#getValueForLevel(int)} 对 COUNTER 属性固定返回
     * {@code levelValues[0]}（也就是 0.0），因此这里统一处理：当按等级取到的值
     * 不合理（&lt;= 0）时退回调用方给出的 {@code counterFallback}。</p>
     *
     * @param stat            属性
     * @param level           目标等级
     * @param counterFallback COUNTER 属性取不到时的兜底值
     */
    public static double valueForLevel(RocketStat stat, int level, double counterFallback) {
        if (stat == null) {
            return 0.0D;
        }
        final double value = stat.getValueForLevel(level);
        if (value > 0.0D) {
            return value;
        }
        return Math.max(0.0D, counterFallback);
    }

    private static void postEvent(net.minecraftforge.fml.common.eventhandler.Event event) {
        try {
            MinecraftForge.EVENT_BUS.post(event);
        } catch (Throwable t) {
            // 游戏外（单元测试）调用时事件总线不可用，忽略即可
            org.apache.logging.log4j.LogManager.getLogger("InterstellarTravel")
                    .debug("[API] RocketStatsEvent 发布失败（可能是非游戏环境），已忽略", t);
        }
    }
}
