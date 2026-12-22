package com.interstellartravel.api.ship;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

/**
 * 飞船注册表（全局、服务端权威）。
 */
public interface IShipRegistry {

    void register(IShip ship);

    IShip unregister(UUID shipId);

    IShip get(UUID shipId);

    /** 按名称精确查找（名称可重复，返回第一个）。 */
    IShip getByName(String name);

    Collection<IShip> getAll();

    List<IShip> getByOwner(UUID ownerId);

    /** 某个玩家可见的飞船（文档 1.4 可见性判定）。 */
    List<IShip> getVisibleTo(UUID playerId);

    /** 停泊在某个天体轨道上的飞船（文档 6.11 着陆判定要用）。 */
    List<IShip> getAtCelestialBody(String celestialBodyId);

    List<IShip> getInDimension(String dimensionId);

    /** 玩家是否已经拥有（作为主人或组员）某艘飞船。 */
    boolean isMemberOf(UUID playerId, UUID shipId);
}
