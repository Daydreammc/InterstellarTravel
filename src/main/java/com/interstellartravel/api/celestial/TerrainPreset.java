package com.interstellartravel.api.celestial;

/** Stable JSON names, independent of display labels. */
public enum TerrainPreset {
    DEFAULT("默认", "沿用该维度原有的地形生成器"),
    PLAINS("平原", "缓坡草地，低处有浅水"),
    MOUNTAINS("山脉", "裸岩山脊与高海拔积雪"),
    DUNES("沙丘", "连绵沙丘与砂岩地层"),
    ICE("冰原", "积雪覆盖的冰层和冰脊"),
    CRATERS("陨石坑", "灰色岩原，散布环形坑"),
    VOLCANIC("熔岩", "黑色岩脊与低洼熔岩池");

    public final String label, description;

    TerrainPreset(String label, String description) {
        this.label = label;
        this.description = description;
    }
}
