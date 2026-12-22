package com.interstellartravel.core.celestial;

import com.interstellartravel.api.celestial.IStarSystem;

/**
 * {@link IStarSystem} 的默认实现（设定文档 3. 天体系统 / 7.2 时间限制 / 11.6 恒星系编辑器）。
 *
 * <p>恒星系决定了两件事：</p>
 * <ol>
 *   <li>「恒星系内 / 系外」的航行时间限制（600 秒 / 2000 秒），见
 *       {@code RocketMath.navigationTimeLimit}；</li>
 *   <li>小行星群 / 星云的分类边界：轨道半径 &lt; 中心天体引力范围 是
 *       {@code ASTEROID_FIELD}，≥ 则是 {@code NEBULA}（文档 3.1）。</li>
 * </ol>
 *
 * <p>本类是纯数据对象，不依赖 Minecraft，便于被配置文件 / 恒星系编辑器
 * （文档 11.6）反序列化出来。</p>
 */
public class StarSystem implements IStarSystem {

    private final String id;
    private final String displayName;
    private final String centralBodyId;
    private final double centerX;
    private final double centerY;
    private final double centerZ;
    private final double boundaryRadius;
    private final String dimensionPrefix;

    /** 建议用 {@link #builder(String, String, String)} 构造。 */
    public StarSystem(String id, String displayName, String centralBodyId,
                      double centerX, double centerY, double centerZ,
                      double boundaryRadius, String dimensionPrefix) {
        if (id == null || id.isEmpty()) {
            throw new IllegalArgumentException("恒星系 id 不能为空");
        }
        this.id = id;
        this.displayName = displayName == null ? id : displayName;
        this.centralBodyId = centralBodyId;
        this.centerX = centerX;
        this.centerY = centerY;
        this.centerZ = centerZ;
        this.boundaryRadius = boundaryRadius;
        this.dimensionPrefix = dimensionPrefix;
    }

    public static Builder builder(String id, String displayName, String centralBodyId) {
        return new Builder(id, displayName, centralBodyId);
    }

    /* ==================================================================
     *  IStarSystem
     * ================================================================== */

    @Override public String getId() { return id; }
    @Override public String getDisplayName() { return displayName; }
    @Override public String getCentralBodyId() { return centralBodyId; }
    @Override public double getCenterX() { return centerX; }
    @Override public double getCenterY() { return centerY; }
    @Override public double getCenterZ() { return centerZ; }
    @Override public double getBoundaryRadius() { return boundaryRadius; }
    @Override public String getDimensionPrefix() { return dimensionPrefix; }

    @Override
    public String toString() {
        return "StarSystem{" + id + ", 中心=" + centralBodyId
                + ", 边界半径=" + boundaryRadius + " Au}";
    }

    /* ==================================================================
     *  构建器
     * ================================================================== */

    public static final class Builder {
        private final String id;
        private final String displayName;
        private final String centralBodyId;
        private double centerX;
        private double centerY;
        private double centerZ;
        private double boundaryRadius = 1000.0D;
        private String dimensionPrefix;

        Builder(String id, String displayName, String centralBodyId) {
            this.id = id;
            this.displayName = displayName;
            this.centralBodyId = centralBodyId;
        }

        /** 恒星系中心坐标（Au）。 */
        public Builder center(double x, double y, double z) {
            this.centerX = x;
            this.centerY = y;
            this.centerZ = z;
            return this;
        }

        /** 恒星系边界半径（Au）。文档未直接给出，默认取中心恒星引力范围。 */
        public Builder boundaryRadius(double radius) {
            this.boundaryRadius = radius;
            return this;
        }

        /** 该恒星系使用的维度 id 前缀，例如 {@code space:system_100}（文档 11.6）。 */
        public Builder dimensionPrefix(String prefix) {
            this.dimensionPrefix = prefix;
            return this;
        }

        public StarSystem build() {
            return new StarSystem(id, displayName, centralBodyId,
                    centerX, centerY, centerZ, boundaryRadius, dimensionPrefix);
        }
    }
}
