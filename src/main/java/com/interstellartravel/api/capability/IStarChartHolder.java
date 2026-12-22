package com.interstellartravel.api.capability;

import net.minecraftforge.items.IItemHandler;

/**
 * 「持有航线图」的能力接口（设定文档 7.3：航线图必须放入飞船控制器中）。
 */
public interface IStarChartHolder {

    /** 航线图存储，填入最后一格时自动解锁下一格。 */
    IItemHandler getStarChartInventory();

    /** 已放置的航线图数量。 */
    default int getPlacedStarChartCount() {
        final IItemHandler inv = getStarChartInventory();
        if (inv == null) {
            return 0;
        }
        int count = 0;
        for (int i = 0; i < inv.getSlots(); i++) {
            if (!inv.getStackInSlot(i).isEmpty()) {
                count++;
            }
        }
        return count;
    }
}
