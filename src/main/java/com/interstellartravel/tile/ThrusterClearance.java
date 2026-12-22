package com.interstellartravel.tile;

import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

final class ThrusterClearance {
    private static final int FRONT_RANGE = 50;

    private ThrusterClearance() {}

    static boolean isClear(World world, BlockPos origin, EnumFacing front) {
        if (world == null) return false;
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos(origin);
        for (int distance = 1; distance <= FRONT_RANGE; distance++) {
            cursor.move(front);
            if (cursor.getY() < 0 || cursor.getY() >= world.getHeight()) return true;
            if (!world.isBlockLoaded(cursor) || !world.isAirBlock(cursor)) return false;
        }
        return true;
    }
}
