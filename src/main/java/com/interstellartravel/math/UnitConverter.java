package com.interstellartravel.math;

/**
 * 单位换算（设定文档 2. 单位体系）。
 *
 * <pre>
 *   Au    天文单位   恒星系间距离、飞船坐标、轨道半长轴     1 Au = 1024 au
 *   au    恒星系子单位  星球半径、轨道半径                   1 au = 1 地球半径
 *   block 方块        玩家、建筑、星球表面物理               与 Au/au 无换算
 * </pre>
 *
 */
public final class UnitConverter {

    private UnitConverter() {}

    /** Convert external mass data from kilograms to the simulation unit, metric tonnes. */
    public static double kgToTonnes(double kg) {
        return kg / 1000.0D;
    }

    /** 1 Au = 1024 au。 */
    public static final double SUB_UNITS_PER_AU = Constants.SUB_UNITS_PER_ASTRONOMICAL_UNIT;

    /** 天文单位 -> 子单位。 */
    public static double auToSub(double au) {
        return au * SUB_UNITS_PER_AU;
    }

    /** 子单位 -> 天文单位。 */
    public static double subToAu(double sub) {
        return sub / SUB_UNITS_PER_AU;
    }

}
