package com.interstellartravel.api.celestial;

import java.util.Collection;
import java.util.List;

/**
 * 天体注册表。用于登记恒星系、天体，并查询它们。
 *
 * <p>获取实例：{@code InterstellarTravelAPI.celestial()}。</p>
 */
public interface ICelestialBodyRegistry {

    /** 登记一个天体。id 重复会抛出异常。 */
    void register(ICelestialBody body);

    /** 注销一个天体（返回被移除的对象，不存在时返回 null）。 */
    ICelestialBody unregister(String id);

    ICelestialBody get(String id);

    boolean contains(String id);

    Collection<ICelestialBody> getAll();

    List<ICelestialBody> getByType(CelestialType type);

    /** 某个天体的所有卫星。 */
    List<ICelestialBody> getSatellitesOf(String planetId);

    /** 某个恒星系内的全部天体。 */
    List<ICelestialBody> getByStarSystem(String starSystemId);

    /* ---------------- 恒星系 ---------------- */

    void registerStarSystem(IStarSystem starSystem);

    IStarSystem getStarSystem(String id);

    Collection<IStarSystem> getStarSystems();

    /** 天体当前所属的恒星系（可能是 null）。 */
    IStarSystem getStarSystemOf(String bodyId);
}
