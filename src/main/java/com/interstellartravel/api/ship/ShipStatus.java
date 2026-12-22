package com.interstellartravel.api.ship;

/**
 * 飞船状态（对应 GUI 中的「停泊中 / 航行中」等显示，文档 7.5 / 11.7）。
 */
public enum ShipStatus {

    /** 未成型：只有空间站核心 + 控制器，气密检测未通过。 */
    FORMING("formingship"),
    /** 停泊中：停在某个天体的停泊轨道上。 */
    DOCKED("docked"),
    /** 航行中：正在星际航行。 */
    TRAVELING("traveling"),
    /** 已破坏：气密空间无法形成，已从虚拟地图上去掉（文档 4.10）。 */
    DESTROYED("destroyed"),

    /** Autopilot is disengaged and the ship is still moving under gravity. */
    COASTING("coasting");

    private final String key;

    ShipStatus(String key) {
        this.key = key;
    }

    public String getTranslationKey() {
        return "ship.status." + key;
    }
}
