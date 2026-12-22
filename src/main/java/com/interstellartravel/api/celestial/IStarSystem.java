package com.interstellartravel.api.celestial;

/**
 * 一个恒星系（设定文档 11.6 / 18）。
 *
 * <p>「恒星系内 / 系外」决定航行时间限制（600 秒 / 2000 秒）与
 * 小行星群 / 星云的判定边界（轨道半径是否 ≥ 中心天体引力范围）。</p>
 */
public interface IStarSystem {

    String getId();

    String getDisplayName();

    /** 中心恒星的 id。 */
    String getCentralBodyId();

    /** 恒星系中心坐标（Au）。 */
    double getCenterX();

    double getCenterY();

    double getCenterZ();

    /** 该恒星系的边界半径（Au）。超出即视为深空。 */
    double getBoundaryRadius();

    /** 该恒星系使用的维度 id 前缀，例如 {@code space:system_100}。 */
    String getDimensionPrefix();

    /** 判断某个坐标是否位于本恒星系内。 */
    default boolean contains(double x, double y, double z) {
        final double dx = x - getCenterX();
        final double dy = y - getCenterY();
        final double dz = z - getCenterZ();
        final double r = getBoundaryRadius();
        return dx * dx + dy * dy + dz * dz <= r * r;
    }
}
