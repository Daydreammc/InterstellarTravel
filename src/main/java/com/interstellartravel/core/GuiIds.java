package com.interstellartravel.core;

/**
 * GUI 编号（设定文档 11.1 ~ 11.9）。
 *
 * <p>集中在一处的目的：方块 / 物品在服务端只需要 {@code player.openGui(instance, id, ...)}，
 * 而不需要引用任何客户端类，天然避免「服务端加载 GUI 类」的崩溃。</p>
 */
public final class GuiIds {

    private GuiIds() {}

    /** 11.1 飞船控制器。 */
    public static final int CONTROLLER = 0;
    /** 11.4 霍尔推进器。 */
    public static final int HALL_THRUSTER = 1;
    /** 9.7 火箭配件制作台（头部 7×7 / 箭体 3×3）。 */
    public static final int ROCKET_PARTS_ASSEMBLER = 2;
    /** 9.8 火箭组装器。 */
    public static final int ROCKET_ASSEMBLER = 3;
    /** 9.9 / 9.10 氧气液化机 / 汽化机。 */
    public static final int OXYGEN_MACHINE = 4;
    /** 9.13 火箭强化台。 */
    public static final int ROCKET_UPGRADE_STATION = 5;
    /** 9.11 空间站核心。 */
    public static final int SPACE_STATION_CORE = 6;
    /** 11.2 星际导航（由控制器 GUI 打开）。 */
    public static final int NAVIGATION = 7;
    /** 11.3 航行路线（由控制器 GUI 打开）。 */
    public static final int STAR_CHART_ROUTE = 8;
    /** 11.5 自定义方块编辑器（标题界面进入）。 */
    public static final int CUSTOM_BLOCK_EDITOR = 9;
    /** 11.6 恒星系编辑器（标题界面进入）。 */
    public static final int STAR_SYSTEM_EDITOR = 10;
    /** 11.7 三维星空地图。 */
    public static final int STAR_MAP = 11;
    /** 11.8 飞船呼叫器。 */
    public static final int SHIP_CALLER = 12;
    /** 控制器设置页（按键 P）。 */
    public static final int CONTROLLER_SETTINGS = 13;
}
