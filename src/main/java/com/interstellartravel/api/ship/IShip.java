package com.interstellartravel.api.ship;

import java.util.Set;
import java.util.UUID;

import com.interstellartravel.api.rocket.RocketStats;

/**
 * 一艘飞船 / 空间站（设定文档 4.10 ~ 4.12、五、6.13）。
 *
 * <p>位置与速度全部使用「恒星系坐标系」（Au），速度一律相对中心天体（文档 12.1）。</p>
 */
public interface IShip {

    /** 创建时生成，之后不可修改（文档 4.11）。 */
    UUID getUuid();

    /** 可修改的名称，仅控制器 + 空间站核心同步（文档 4.11）。 */
    String getName();

    void setName(String name);

    UUID getOwnerId();

    void setOwnerId(UUID ownerId);

    /** 公开 / 私有（文档 4.11）。 */
    boolean isPublic();

    void setPublic(boolean isPublic);

    /** 组员 / 白名单。 */
    Set<UUID> getMembers();

    void addMember(UUID playerId);

    void removeMember(UUID playerId);

    ShipStatus getStatus();

    void setStatus(ShipStatus status);

    /* ---------------- 运动状态 ---------------- */

    double getX();

    double getY();

    double getZ();

    void setPosition(double x, double y, double z);

    double getVelocityX();

    double getVelocityY();

    double getVelocityZ();

    void setVelocity(double vx, double vy, double vz);

    /** 相对中心天体的速率（Au/s）。 */
    double getSpeed();

    /* ---------------- 物理属性 ---------------- */

    /** 文档 4.7：Σ(方块质量) + 燃料质量。 */
    double getMass();

    long getFuel();

    void setFuel(long fuelMb);

    long getMaxFuel();

    /** 所在 / 停泊的天体 id。 */
    String getCelestialBodyId();

    void setCelestialBodyId(String celestialBodyId);

    /** 所在维度 id（太空维度或空间站维度）。 */
    String getDimensionId();

    void setDimensionId(String dimensionId);

    /** 是否已被破坏（文档 4.10）。 */
    boolean isDestroyed();

    /* ---------------- 强化 / 可见性 ---------------- */

    RocketStats getRocketStats();

    /** 文档 4.11 / 1.4：公开则人人可见；私有则仅主人和组员可见。 */
    default boolean isVisibleTo(UUID playerId) {
        if (isPublic()) {
            return true;
        }
        if (playerId == null) {
            return false;
        }
        return playerId.equals(getOwnerId()) || getMembers().contains(playerId);
    }

    default boolean isOwnedBy(UUID playerId) {
        return playerId != null && playerId.equals(getOwnerId());
    }
}
