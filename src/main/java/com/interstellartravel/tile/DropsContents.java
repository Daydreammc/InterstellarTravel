package com.interstellartravel.tile;

/**
 * 「方块被破坏时掉落内部物品」的约定接口。
 *
 * <p>带物品栏的机器 TileEntity（组装台、强化台、控制器等）实现本接口，
 * 方块基类 {@code BlockMachineBase#breakBlock} 会统一调用
 * {@link #dropContents()}，避免每个方块各写一遍掉落逻辑。</p>
 */
public interface DropsContents {

    /** 把内部物品栏内容掉落到世界中。实现必须自行判断 {@code world.isRemote}。 */
    void dropContents();
}
