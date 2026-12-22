package com.interstellartravel.api.celestial;

/**
 * 一个天体（恒星 / 行星 / 卫星 / 小行星群 / 星云）。
 *
 * <p>字段对应设定文档「十三、星球预设内容列表」：
 * 质量 M、半径 R、位置或轨道（中心天体、半长轴 a、焦距 c、轨道方向 / 半径）、
 * 游戏阶段 gamestage、外观材质、气压 press、腐蚀性 corrosive。
 * 重力加速度 g 由 M 与 R 计算后缓存，不单独设置。</p>
 */
public interface ICelestialBody {

    /** 全局唯一 id，例如 {@code interstellar_travel:earth}。 */
    String getId();

    /** 玩家可见名称（语言文件 key 或原文）。 */
    String getDisplayName();

    CelestialType getType();

    /* ---------------- 物理量 ---------------- */

    /** 质量 M（地球质量倍数）。小行星群 / 星云为 0。 */
    double getMass();

    /** 半径 R（au，1 au = 1 地球半径）。 */
    double getRadius();

    /** 表面重力加速度 g = M / R²（由 M、R 推导并缓存）。 */
    double getSurfaceGravity();

    /** 引力范围 = 10 × √M（au）。 */
    double getGravityRange();

    /* ---------------- 位置 / 轨道（Au） ---------------- */

    /** 当前世界坐标 X，Au。 */
    double getX();

    double getY();

    double getZ();

    void setPosition(double x, double y, double z);

    /** 中心天体 id；恒星返回 {@code null}。 */
    String getParentId();

    /** 椭圆轨道半长轴 a（Au）。 */
    double getSemiMajorAxis();

    /** 椭圆焦距 c（Au）。中心天体位于焦点。 */
    double getFocalDistance();

    /** 轨道方向：+1 / -1，控制公转旋向。 */
    int getOrbitDirection();

    /** 初始相位（弧度）。 */
    double getOrbitPhase();

    /** 小行星群 / 星云的距离环 / 球面半径（Au）。 */
    double getRadialExtent();

    /* ---------------- 环境 ---------------- */

    /** 对应维度 id（可为 {@code null} 表示仅存在于虚拟地图）。 */
    String getDimensionId();

    default TerrainPreset getTerrainPreset() { return TerrainPreset.DEFAULT; }

    /** 解锁所需的 GameStages 阶段名；{@code null} 表示无需解锁。 */
    String getGameStage();

    /** 外观材质：版本文件夹下的图片路径，或其它模组的纹理名。 */
    String getTexture();

    /** 大气压值 press，用于火箭损坏判定（外壳强度 &lt; 气压 × 气压载荷倍率）。 */
    double getPressure();

    /** 是否有腐蚀性（配合「耐腐蚀」强化属性）。 */
    boolean isCorrosive();

    /** 所属恒星系 id。 */
    String getStarSystemId();
}
