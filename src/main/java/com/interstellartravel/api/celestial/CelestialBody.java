package com.interstellartravel.api.celestial;

import com.interstellartravel.math.GravityMath;
import com.interstellartravel.math.OrbitMath;

/**
 * {@link ICelestialBody} 的默认实现，同时也是一个可链式配置的构建器。
 *
 * <p>用法：</p>
 * <pre>{@code
 * CelestialBody earth = CelestialBody.builder("interstellar_travel:earth", "地球", CelestialType.PLANET)
 *         .mass(32.0D)
 *         .radius(1.0D)
 *         .parent("interstellar_travel:sun")
 *         .orbit(1.0D, 0.0D, 1)
 *         .dimension("overworld")
 *         .gameStage("stage_earth")
 *         .texture("interstellar_travel:textures/environment/earth.png")
 *         .pressure(1.0D)
 *         .build();
 * }</pre>
 */
public class CelestialBody implements ICelestialBody {

    /* ---------------- 身份 ---------------- */
    private final String id;
    private String displayName;
    private CelestialType type = CelestialType.PLANET;

    /* ---------------- 物理 ---------------- */
    private double mass = 1.0D;
    private double radius = 1.0D;
    private double cachedSurfaceGravity = Double.NaN;
    private double cachedGravityRange = Double.NaN;

    /* ---------------- 位置 / 轨道 ---------------- */
    private double x;
    private double y;
    private double z;
    private String parentId;
    private double semiMajorAxis;
    private double focalDistance;
    private int orbitDirection = 1;
    private double orbitPhase;
    private double radialExtent;

    /* ---------------- 环境 ---------------- */
    private String dimensionId;
    private TerrainPreset terrainPreset = TerrainPreset.DEFAULT;
    private String gameStage;
    private String texture;
    private double pressure;
    private boolean corrosive;
    private String starSystemId = "interstellar_travel:default";

    public CelestialBody(String id, String displayName, CelestialType type) {
        if (id == null || id.isEmpty()) {
            throw new IllegalArgumentException("天体 id 不能为空");
        }
        this.id = id;
        this.displayName = displayName == null ? id : displayName;
        if (type != null) {
            this.type = type;
        }
    }

    public static Builder builder(String id, String displayName, CelestialType type) {
        return new Builder(new CelestialBody(id, displayName, type));
    }

    /* ==================================================================
     *  ICelestialBody
     * ================================================================== */

    @Override public String getId() { return id; }
    @Override public String getDisplayName() { return displayName; }
    @Override public CelestialType getType() { return type; }

    @Override
    public double getMass() {
        return mass;
    }

    @Override
    public double getRadius() {
        return radius;
    }

    @Override
    public double getSurfaceGravity() {
        if (Double.isNaN(cachedSurfaceGravity)) {
            cachedSurfaceGravity = type.isMassive()
                    ? GravityMath.surfaceGravity(mass, radius) : 0.0D;
        }
        return cachedSurfaceGravity;
    }

    @Override
    public double getGravityRange() {
        if (Double.isNaN(cachedGravityRange)) {
            cachedGravityRange = GravityMath.gravityRange(mass);
        }
        return cachedGravityRange;
    }

    @Override public double getX() { return x; }
    @Override public double getY() { return y; }
    @Override public double getZ() { return z; }

    @Override
    public void setPosition(double x, double y, double z) {
        this.x = x;
        this.y = y;
        this.z = z;
    }

    @Override public String getParentId() { return parentId; }
    @Override public double getSemiMajorAxis() { return semiMajorAxis; }
    @Override public double getFocalDistance() { return focalDistance; }
    @Override public int getOrbitDirection() { return orbitDirection; }
    @Override public double getOrbitPhase() { return orbitPhase; }
    @Override public double getRadialExtent() { return radialExtent; }
    @Override public TerrainPreset getTerrainPreset() { return terrainPreset; }
    @Override public String getDimensionId() { return dimensionId; }
    @Override public String getGameStage() { return gameStage; }
    @Override public String getTexture() { return texture; }
    @Override public double getPressure() { return pressure; }
    @Override public boolean isCorrosive() { return corrosive; }
    @Override public String getStarSystemId() { return starSystemId; }

    /* ==================================================================
     *  派生量（便捷方法）
     * ================================================================== */

    /** 由 a、c 得到的离心率。 */
    public double getEccentricity() {
        return OrbitMath.eccentricity(semiMajorAxis, focalDistance);
    }

    /** 停泊轨道半径（Au，相对中心天体）。 */
    public double getParkingOrbitRadius() {
        return type.usesRadialParkingOrbit()
                ? radialExtent + com.interstellartravel.math.Constants.nebulaParkingOrbitExtra
                : OrbitMath.parkingOrbitRadiusForBody(radius);
    }

    /** 自动停泊触发距离（Au）。 */
    public double getAutoDockTriggerDistance() {
        return OrbitMath.autoDockTriggerDistance(radius);
    }

    @Override
    public String toString() {
        return "CelestialBody{" + id + ", " + type + ", M=" + mass + ", R=" + radius + "}";
    }

    /* ==================================================================
     *  构建器
     * ================================================================== */

    public static final class Builder {
        private final CelestialBody body;

        Builder(CelestialBody body) {
            this.body = body;
        }

        public Builder mass(double mass) {
            body.mass = mass;
            body.cachedSurfaceGravity = Double.NaN;
            body.cachedGravityRange = Double.NaN;
            return this;
        }

        public Builder radius(double radius) {
            body.radius = radius;
            body.cachedSurfaceGravity = Double.NaN;
            return this;
        }

        public Builder displayName(String name) {
            body.displayName = name;
            return this;
        }

        public Builder type(CelestialType type) {
            body.type = type;
            return this;
        }

        public Builder parent(String parentId) {
            body.parentId = parentId;
            return this;
        }

        /** 轨道：半长轴 a、焦距 c、方向（+1 / -1）。 */
        public Builder orbit(double semiMajorAxis, double focalDistance, int direction) {
            body.semiMajorAxis = semiMajorAxis;
            body.focalDistance = focalDistance;
            body.orbitDirection = direction >= 0 ? 1 : -1;
            return this;
        }

        public Builder orbitPhase(double radians) {
            body.orbitPhase = radians;
            return this;
        }

        /** 小行星群 / 星云的距离半径。 */
        public Builder radialExtent(double extent) {
            body.radialExtent = extent;
            return this;
        }

        /** 恒星等固定天体的坐标（Au）。 */
        public Builder position(double x, double y, double z) {
            body.setPosition(x, y, z);
            return this;
        }

        public Builder terrainPreset(TerrainPreset preset) {
            body.terrainPreset = java.util.Objects.requireNonNull(preset);
            return this;
        }

        public Builder dimension(String dimensionId) {
            body.dimensionId = dimensionId;
            return this;
        }

        public Builder gameStage(String stage) {
            body.gameStage = stage;
            return this;
        }

        public Builder texture(String texture) {
            body.texture = texture;
            return this;
        }

        public Builder pressure(double pressure) {
            body.pressure = pressure;
            return this;
        }

        public Builder corrosive(boolean corrosive) {
            body.corrosive = corrosive;
            return this;
        }

        public Builder starSystem(String starSystemId) {
            body.starSystemId = starSystemId;
            return this;
        }

        public CelestialBody build() {
            return body;
        }
    }
}
