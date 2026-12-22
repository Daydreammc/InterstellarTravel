package com.interstellartravel.api.celestial;

/**
 * 天体分类（设定文档 3.1）。
 */
public enum CelestialType {

    /** 恒星：引力中心，固定位置，无中心天体。 */
    STAR(true, false, 0.0D),
    /** 行星：绕恒星运动。 */
    PLANET(true, true, 0.5D),
    /** 卫星：绕行星运动。 */
    SATELLITE(true, true, 0.3D),
    /** 小行星群：质量 0，无引力，轨道半径 &lt; 中心天体引力范围。 */
    ASTEROID_FIELD(false, false, 1.0D),
    /** 星云：质量 0，无引力，轨道半径 ≥ 中心天体引力范围。 */
    NEBULA(false, false, 1.0D);

    private final boolean massive;
    private final boolean needsParent;
    private final double defaultBlockMass;

    CelestialType(boolean massive, boolean needsParent, double defaultBlockMass) {
        this.massive = massive;
        this.needsParent = needsParent;
        this.defaultBlockMass = defaultBlockMass;
    }

    /** 是否有质量（因此有引力）。 */
    public boolean isMassive() {
        return massive;
    }

    /** 是否有中心天体（即是否沿轨道运动）。 */
    public boolean hasParent() {
        return needsParent;
    }

    /** 该天体上默认的方块质量（t/方块）。 */
    public double getDefaultBlockMass() {
        return defaultBlockMass;
    }

    /** 是否有表面（可以站人、可以放建筑、可以降落）。 */
    public boolean hasSurface() {
        return this == STAR || this == PLANET || this == SATELLITE;
    }

    /** 是否使用「距离环 / 距离球面 + 5」形式的停泊轨道（文档 4.8）。 */
    public boolean usesRadialParkingOrbit() {
        return this == ASTEROID_FIELD || this == NEBULA;
    }

    /** 中心天体允许的类型。 */
    public boolean canOrbit(CelestialType parent) {
        switch (this) {
            case PLANET:
                return parent == STAR;
            case SATELLITE:
                return parent == PLANET;
            case ASTEROID_FIELD:
            case NEBULA:
                return parent == STAR;
            default:
                return false;
        }
    }
}
