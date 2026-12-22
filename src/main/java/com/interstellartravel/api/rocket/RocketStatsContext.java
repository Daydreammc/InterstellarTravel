package com.interstellartravel.api.rocket;

import java.util.UUID;

/**
 * 强化属性被读取时的上下文，用于让 modifier / 事件知道「是谁在什么地方读这个属性」。
 *
 * <p>例如：某个 modifier 只在「恒星维度」额外加成耐高温。</p>
 */
public final class RocketStatsContext {

    private static final RocketStatsContext UNKNOWN = new RocketStatsContext(null, null, 0.0D, 0.0D, 0.0D);

    private final Object owner;
    private final UUID ownerId;
    private final double x;
    private final double y;
    private final double z;
    private String dimensionId;
    private String celestialBodyId;

    public RocketStatsContext(Object owner, UUID ownerId, double x, double y, double z) {
        this.owner = owner;
        this.ownerId = ownerId;
        this.x = x;
        this.y = y;
        this.z = z;
    }

    /** 未知上下文（纯数据查询时使用）。 */
    public static RocketStatsContext unknown() {
        return UNKNOWN;
    }

    public static Builder builder() {
        return new Builder();
    }

    /** 拥有者对象：可能是 Entity、ItemStack、TileEntity，也可能为 null。 */
    public Object getOwner() {
        return owner;
    }

    public UUID getOwnerId() {
        return ownerId;
    }

    public double getX() {
        return x;
    }

    public double getY() {
        return y;
    }

    public double getZ() {
        return z;
    }

    /** 所在维度 id（可为 null）。 */
    public String getDimensionId() {
        return dimensionId;
    }

    /** 所在天体 id（可为 null）。 */
    public String getCelestialBodyId() {
        return celestialBodyId;
    }

    public RocketStatsContext withDimension(String dimensionId) {
        this.dimensionId = dimensionId;
        return this;
    }

    public RocketStatsContext withCelestialBody(String celestialBodyId) {
        this.celestialBodyId = celestialBodyId;
        return this;
    }

    public static final class Builder {
        private Object owner;
        private UUID ownerId;
        private double x;
        private double y;
        private double z;
        private String dimensionId;
        private String celestialBodyId;

        public Builder owner(Object owner) {
            this.owner = owner;
            return this;
        }

        public Builder ownerId(UUID ownerId) {
            this.ownerId = ownerId;
            return this;
        }

        public Builder pos(double x, double y, double z) {
            this.x = x;
            this.y = y;
            this.z = z;
            return this;
        }

        public Builder dimension(String dimensionId) {
            this.dimensionId = dimensionId;
            return this;
        }

        public Builder celestialBody(String celestialBodyId) {
            this.celestialBodyId = celestialBodyId;
            return this;
        }

        public RocketStatsContext build() {
            final RocketStatsContext ctx = new RocketStatsContext(owner, ownerId, x, y, z);
            ctx.dimensionId = dimensionId;
            ctx.celestialBodyId = celestialBodyId;
            return ctx;
        }
    }
}
