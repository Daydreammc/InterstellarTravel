package com.interstellartravel.api.thruster;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.interstellartravel.math.ThrusterMath;
import com.interstellartravel.math.Constants;

/**
 * 推进器等级注册表（设定文档 4.2 / 4.3）。
 *
 * <p>内置 T1~T5 与一个独立的「霍尔」等级（文档 4.3：霍尔推进器独立等级，
 * 与普通推进器分开计算）。</p>
 */
public final class ThrusterTierRegistry {

    public static final ThrusterTierRegistry INSTANCE = new ThrusterTierRegistry();

    /** 霍尔推进器在注册表里的保留 id。 */
    public static final String HALL_ID = "HALL";

    private final Map<String, IThrusterTier> byId = new LinkedHashMap<String, IThrusterTier>();
    private final Map<Integer, IThrusterTier> byIndex = new LinkedHashMap<Integer, IThrusterTier>();

    private ThrusterTierRegistry() {
        registerDefaults();
    }

    /* =====================================================================
     *  内置等级
     * ===================================================================== */

    private void registerDefaults() {
        for (int i = 0; i < Constants.tierThrustMultipliers.length; i++) {
            final int tier = i;
            register(new SimpleThrusterTier("T" + (i + 1), i, Constants.tierThrustMultipliers[i],
                    Constants.tierEfficiencyMultipliers[i], Constants.tierSpeedLimits[i], i == 4) {
                @Override public double getThrustMultiplier() { return Constants.tierThrustMultipliers[tier]; }
                @Override public double getEfficiencyMultiplier() { return Constants.tierEfficiencyMultipliers[tier]; }
                @Override public double getSpeedLimit() { return ThrusterMath.tierSpeedLimit(tier, false); }
            });
        }
        // 霍尔推进器：独立等级，与普通推进器分开计数
        register(new SimpleThrusterTier(HALL_ID, 100, 1.0D, 1.0D, 0.0D, true,
                "item.interstellar_travel.thruster.hall"));
    }

    /* =====================================================================
     *  注册
     * ===================================================================== */

    /** 注册新等级；id 或 index 冲突会抛异常。 */
    public synchronized void register(IThrusterTier tier) {
        if (tier == null || tier.getId() == null) {
            throw new IllegalArgumentException("tier 与 id 都不能为 null");
        }
        if (byId.containsKey(tier.getId())) {
            throw new IllegalArgumentException("推进器等级 id 重复: " + tier.getId());
        }
        if (byIndex.containsKey(tier.getIndex())) {
            throw new IllegalArgumentException("推进器等级 index 重复: " + tier.getIndex()
                    + "（已被 " + byIndex.get(tier.getIndex()).getId() + " 占用）");
        }
        byId.put(tier.getId(), tier);
        byIndex.put(tier.getIndex(), tier);
    }

    /** 注册或覆写（用于配置文件改写内置等级数值）。 */
    public synchronized void registerOrReplace(IThrusterTier tier) {
        final IThrusterTier old = byId.remove(tier.getId());
        if (old != null) {
            byIndex.remove(old.getIndex());
        }
        // index 被别的等级占用了就先清掉
        final IThrusterTier occupant = byIndex.get(tier.getIndex());
        if (occupant != null && !occupant.getId().equals(tier.getId())) {
            byId.remove(occupant.getId());
            byIndex.remove(tier.getIndex());
        }
        byId.put(tier.getId(), tier);
        byIndex.put(tier.getIndex(), tier);
    }

    public synchronized IThrusterTier unregister(String id) {
        final IThrusterTier removed = byId.remove(id);
        if (removed != null) {
            byIndex.remove(removed.getIndex());
        }
        return removed;
    }

    /* =====================================================================
     *  查询
     * ===================================================================== */

    public IThrusterTier get(String id) {
        return byId.get(id);
    }

    public IThrusterTier getByIndex(int index) {
        return byIndex.get(index);
    }

    public boolean contains(String id) {
        return byId.containsKey(id);
    }

    /** 普通推进器等级（不含霍尔），按 index 升序。 */
    public List<IThrusterTier> getNormalTiers() {
        final List<IThrusterTier> list = new ArrayList<IThrusterTier>();
        for (IThrusterTier t : byId.values()) {
            if (!HALL_ID.equals(t.getId())) {
                list.add(t);
            }
        }
        sort(list);
        return Collections.unmodifiableList(list);
    }

    /** 全部等级（含霍尔），按 index 升序。 */
    public Collection<IThrusterTier> getAll() {
        final List<IThrusterTier> list = new ArrayList<IThrusterTier>(byId.values());
        sort(list);
        return Collections.unmodifiableList(list);
    }

    /** 该等级是否代表霍尔推进器。 */
    public boolean isHall(IThrusterTier tier) {
        return tier != null && HALL_ID.equals(tier.getId());
    }

    /** 该等级的速度上限（Au/s），已考虑 T5 配置开关。 */
    public double speedLimit(String tierId) {
        final IThrusterTier tier = get(tierId);
        return tier == null ? 0.0D : tier.effectiveSpeedLimit();
    }

    /**
     * 某等级在当前飞船质量下的推进器数量上限
     * （文档 4.3：{@code max(1, M / 1000000)}，每个等级独立计算）。
     */
    public int countLimit(String tierId, double shipMass) {
        return ThrusterMath.thrusterCountLimit(shipMass);
    }

    private static void sort(List<IThrusterTier> list) {
        Collections.sort(list, new Comparator<IThrusterTier>() {
            @Override
            public int compare(IThrusterTier a, IThrusterTier b) {
                return Integer.compare(a.getIndex(), b.getIndex());
            }
        });
    }
}
