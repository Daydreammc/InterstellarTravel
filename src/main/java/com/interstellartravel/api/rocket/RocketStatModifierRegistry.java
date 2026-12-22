package com.interstellartravel.api.rocket;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import com.interstellartravel.api.event.RocketStatsEvent;

import net.minecraftforge.common.MinecraftForge;

/**
 * {@link IRocketStatModifier} 的注册表。
 *
 * <p>两类扩展方式并存：
 * <ol>
 *   <li><b>注册 modifier</b>：适合需要长期生效、有优先级的改动；</li>
 *   <li><b>监听 {@link RocketStatsEvent}</b>：适合一次性 / 临时改动，
 *       不需要注册，也不会在表里留下对象。</li>
 * </ol>
 * 两者都会被 {@link RocketStats} 的读取路径调用，事件后执行。</p>
 */
public final class RocketStatModifierRegistry {

    public static final RocketStatModifierRegistry INSTANCE = new RocketStatModifierRegistry();

    private final Map<String, IRocketStatModifier> modifiers =
            new ConcurrentHashMap<String, IRocketStatModifier>();

    /** 事件总线是否可用（在游戏外做单元测试时为 false）。 */
    private static boolean eventsAvailable = true;

    private RocketStatModifierRegistry() {}

    /** 由模组本体调用；单元测试环境下会置为 false。 */
    public static void setEventsAvailable(boolean available) {
        eventsAvailable = available;
    }

    /* ------------------------------------------------------------------ */

    public void register(IRocketStatModifier modifier) {
        if (modifier == null || modifier.getId() == null) {
            throw new IllegalArgumentException("modifier 与 id 都不能为 null");
        }
        modifiers.put(modifier.getId(), modifier);
    }

    public IRocketStatModifier unregister(String id) {
        return modifiers.remove(id);
    }

    public IRocketStatModifier get(String id) {
        return modifiers.get(id);
    }

    public Collection<IRocketStatModifier> getModifiers() {
        final List<IRocketStatModifier> list = new ArrayList<IRocketStatModifier>(modifiers.values());
        Collections.sort(list, new Comparator<IRocketStatModifier>() {
            @Override
            public int compare(IRocketStatModifier a, IRocketStatModifier b) {
                return Integer.compare(b.getPriority(), a.getPriority());
            }
        });
        return Collections.unmodifiableList(list);
    }

    /* ------------------------------------------------------------------
     *  应用
     * ------------------------------------------------------------------ */

    public int applyLevel(RocketStat stat, int level, RocketStats stats, RocketStatsContext ctx) {
        if (stat == null) {
            return level;
        }
        int result = level;
        for (IRocketStatModifier m : getModifiers()) {
            try {
                result = m.modifyLevel(stat, result, stats, ctx);
            } catch (Throwable t) {
                logFailure(m.getId(), "modifyLevel", t);
            }
        }
        final RocketStatsEvent.ModifyLevel event =
                new RocketStatsEvent.ModifyLevel(stat, result, stats, ctx);
        if (postEvent(event)) {
            result = event.getLevel();
        }
        return Math.max(0, result);
    }

    public double applyValue(RocketStat stat, int level, double value,
                             RocketStats stats, RocketStatsContext ctx) {
        if (stat == null) {
            return value;
        }
        double result = value;
        for (IRocketStatModifier m : getModifiers()) {
            try {
                result = m.modifyValue(stat, level, result, stats, ctx);
            } catch (Throwable t) {
                logFailure(m.getId(), "modifyValue", t);
            }
        }
        final RocketStatsEvent.ModifyValue event =
                new RocketStatsEvent.ModifyValue(stat, level, result, stats, ctx);
        if (postEvent(event)) {
            result = event.getValue();
        }
        return result;
    }

    public boolean canUpgrade(RocketStat stat, int targetLevel, RocketStats stats,
                              RocketStatsContext ctx) {
        if (stat == null) {
            return false;
        }
        for (IRocketStatModifier m : getModifiers()) {
            try {
                if (!m.canUpgrade(stat, targetLevel, stats, ctx)) {
                    return false;
                }
            } catch (Throwable t) {
                logFailure(m.getId(), "canUpgrade", t);
            }
        }
        final RocketStatsEvent.CanUpgrade event =
                new RocketStatsEvent.CanUpgrade(stat, targetLevel, stats, ctx);
        postEvent(event);
        return event.isAllowed();
    }

    /* ------------------------------------------------------------------ */

    private static boolean postEvent(net.minecraftforge.fml.common.eventhandler.Event event) {
        if (!eventsAvailable) {
            return false;
        }
        try {
            MinecraftForge.EVENT_BUS.post(event);
            return true;
        } catch (Throwable t) {
            eventsAvailable = false;
            return false;
        }
    }

    private static void logFailure(String modifierId, String method, Throwable t) {
        org.apache.logging.log4j.LogManager.getLogger("InterstellarTravel")
                .error("[API] modifier {} 的 {} 抛出异常，已忽略", modifierId, method, t);
    }
}
