package com.interstellartravel.core.ship;

import net.minecraft.util.EnumFacing;

/** Thrust relative to the controller, not the exhaust face or the camera. */
public enum ThrustDirection {
    FORWARD(1, 0, 0), BACKWARD(-1, 0, 0),
    LEFT(0, 0, -1), RIGHT(0, 0, 1),
    UP(0, 1, 0), DOWN(0, -1, 0);

    public static final int HALL = 5;
    public static final int TIERS = HALL + 1;
    public static final int GROUPS = values().length * TIERS;
    final int forward, vertical, lateral;

    ThrustDirection(int forward, int vertical, int lateral) {
        this.forward = forward;
        this.vertical = vertical;
        this.lateral = lateral;
    }

    public int group(int tier) {
        return ordinal() * TIERS + tier;
    }

    public boolean isLongitudinal() {
        return forward != 0;
    }

    public static ThrustDirection relativeTo(EnumFacing front, EnumFacing thrust) {
        if (thrust == EnumFacing.UP) return UP;
        if (thrust == EnumFacing.DOWN) return DOWN;
        if (thrust == front) return FORWARD;
        if (thrust == front.getOpposite()) return BACKWARD;
        return thrust == front.rotateY() ? RIGHT : LEFT;
    }
}
