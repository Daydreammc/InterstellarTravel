package com.interstellartravel.api.capability;

import com.interstellartravel.api.ship.IShip;

/**
 * 「这个方块 / 实体属于哪艘飞船」的能力接口。
 */
public interface IShipCore {

    /** 关联的飞船；未成型时返回 null。 */
    IShip getShip();

    void setShip(IShip ship);

    /** 是否已完成气密检测（文档 1.2）。 */
    boolean isSealed();

    void setSealed(boolean sealed);
}
