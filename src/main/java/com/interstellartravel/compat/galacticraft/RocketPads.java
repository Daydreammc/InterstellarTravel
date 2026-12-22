package com.interstellartravel.compat.galacticraft;

import com.interstellartravel.compat.ReflectHelper;
import com.interstellartravel.entity.EntityRocket;
import net.minecraft.entity.Entity;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

/** Galacticraft's EntityAutoRocket.isDockValid uses instanceof TileEntityLandingPad.
 * Accept equivalent addon rocket multiblocks, but never a generic rover/cargo fuel dock. */
public final class RocketPads {
    private RocketPads() {}
    private static final String GC = "micdoodle8.mods.galacticraft.";
    private static final Class<?> PAD = ReflectHelper.findClass(GC + "core.tile.TileEntityLandingPad");
    private static final Class<?> DOCK = ReflectHelper.findClass(GC + "api.tile.IFuelDock");
    private static final Class<?> DOCKABLE = ReflectHelper.findClass(GC + "api.entity.IDockable");

    public static boolean isCenter(World world, BlockPos pos) {
        if (pos == null || !world.isBlockLoaded(pos)) return false;
        var tile = world.getTileEntity(pos);
        if (tile == null || tile.isInvalid()) return false;
        if (PAD != null && PAD.isInstance(tile)) return true;
        if (DOCK == null || !DOCK.isInstance(tile)) return false;
        return isRocketDock(tile);
    }

    public static boolean isRocketDock(Object tile) {
        Object kind = ReflectHelper.invokeNoArg(tile, "getMultiType");
        return kind instanceof Enum<?> type && type.name().equals("ROCKET_PAD");
    }

    public static BlockPos center(World world, BlockPos clicked) {
        if (!world.isBlockLoaded(clicked)) return null;
        if (isCenter(world, clicked)) return clicked.toImmutable();
        var part = world.getTileEntity(clicked);
        if (part == null) return null;
        Object main = ReflectHelper.getField(part, "mainBlockPosition");
        if (!(main instanceof BlockPos)) main = ReflectHelper.invokeNoArg(part, "getMainBlockPosition");
        return main instanceof BlockPos pos && isCenter(world, pos) ? pos.toImmutable() : null;
    }

    public static double top(World world, BlockPos pad) {
        var state = world.getBlockState(pad);
        var box = state.getCollisionBoundingBox(world, pad);
        if (box == null) box = state.getBoundingBox(world, pad);
        return pad.getY() + box.maxY;
    }

    public static boolean aligned(EntityRocket rocket, BlockPos pad) {
        return isCenter(rocket.world, pad)
                && Math.abs(rocket.posX - pad.getX() - .5) < .001
                && Math.abs(rocket.posZ - pad.getZ() - .5) < .001
                && Math.abs(rocket.posY - top(rocket.world, pad)) < .001;
    }

    public static boolean occupied(World world, BlockPos pad, Entity except) {
        Object docked = ReflectHelper.invokeNoArg(world.getTileEntity(pad), "getDockedEntity");
        if (docked != null && docked != except && (!(docked instanceof Entity e) || !e.isDead)) return true;
        // Also check new arrivals before GC's next docking tick.
        var site = new AxisAlignedBB(pad).expand(0, 2, 0);
        return !world.getEntitiesInAABBexcluding(except, site, e -> e != null && !e.isDead
                && (e instanceof EntityRocket || (DOCKABLE != null && DOCKABLE.isInstance(e)))).isEmpty();
    }
}
