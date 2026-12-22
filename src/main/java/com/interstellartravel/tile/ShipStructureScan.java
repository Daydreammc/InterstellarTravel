package com.interstellartravel.tile;

import com.interstellartravel.api.mass.BlockMassRegistry;
import com.interstellartravel.core.ship.ShipHull;
import com.interstellartravel.compat.ReflectHelper;
import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import net.minecraft.block.Block;
import net.minecraft.block.BlockAir;
import net.minecraft.block.state.IBlockState;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

/** One incremental, server-side traversal rooted at the station core. */
final class ShipStructureScan {
    private static final EnumFacing[] FACES = EnumFacing.values();
    private final ArrayDeque<BlockPos> queue = new ArrayDeque<>();
    private final Set<BlockPos> visited = new HashSet<>();
    private final Map<IBlockState, Double> masses = new HashMap<>();
    final Set<BlockPos> blocks = new HashSet<>();
    final Set<BlockPos> air = new HashSet<>();
    final Set<BlockPos> motors = new LinkedHashSet<>();
    final Set<BlockPos> tanks = new HashSet<>();
    final Set<BlockPos> controllers = new TreeSet<>();
    private final Map<Long, Boolean> chunks = new HashMap<>();
    final Set<Long> occupiedChunks = new HashSet<>();
    double mass;

    final ShipHull hull;

    ShipStructureScan(BlockPos origin, int dimension) {
        hull = new ShipHull(dimension, origin);
        enqueue(origin);
    }

    // Galacticraft alone determines pressure and replaces air. Its bright variant
    // is a separate class. Never start a sealer thread or write atmospheric blocks.
    static boolean breathable(Block block) {
        return block != null && (block == Atmosphere.normal || block == Atmosphere.bright);
    }

    private static class Atmosphere {
        private static final String GC = "micdoodle8.mods.galacticraft.core.GCBlocks";
        static final Object normal = ReflectHelper.getStaticField(GC, "breatheableAir");
        static final Object bright = ReflectHelper.getStaticField(GC, "brightBreatheableAir");
    }

    private void enqueue(BlockPos pos) {
        if (visited.add(pos)) queue.addLast(pos);
    }

    private void expand(BlockPos pos) {
        for (EnumFacing face : FACES) enqueue(pos.offset(face));
    }

    boolean touches(BlockPos pos) {
        if (visited.contains(pos) || blocks.contains(pos) || air.contains(pos)) return true;
        for (EnumFacing face : FACES) {
            BlockPos neighbor = pos.offset(face);
            if (blocks.contains(neighbor) || air.contains(neighbor)) return true;
        }
        return false;
    }

    boolean step(World world, int budget) {
        while (budget-- > 0 && !queue.isEmpty()) {
            BlockPos pos = queue.removeFirst();
            if (pos.getY() < 0 || pos.getY() >= world.getHeight()) continue;
            boolean loaded = world.isBlockLoaded(pos);
            chunks.putIfAbsent(chunkKey(pos), loaded);
            if (!loaded) continue;

            IBlockState state = world.getBlockState(pos);
            Block block = state.getBlock();
            if (breathable(block)) {
                air.add(pos);
            } else {
                if (block instanceof BlockAir) continue;
                blocks.add(pos);
                hull.add(pos, block);
                mass += masses.computeIfAbsent(state, BlockMassRegistry::getMass);
                if (block.hasTileEntity(state)) {
                    var tile = world.getTileEntity(pos);
                    if (tile instanceof TileController) controllers.add(pos);
                    if (tile instanceof TileFuelTank) tanks.add(pos);
                    if (tile instanceof TileThruster || tile instanceof TileHallThruster || tile instanceof TileRotationalThruster) motors.add(pos);
                }
            }
            occupiedChunks.add(chunkKey(pos));
            expand(pos);
        }
        return queue.isEmpty();
    }

    private static long chunkKey(BlockPos pos) {
        return new BlockPos(pos.getX() & ~15, 0, pos.getZ() & ~15).toLong();
    }

    boolean missingKnownParts(Set<Long> previous) {
        for (long chunk : previous) {
            if (Boolean.FALSE.equals(chunks.get(chunk))) return true;
        }
        return false;
    }

    boolean chunksChanged(World world) {
        for (var entry : chunks.entrySet()) {
            if (world.isBlockLoaded(BlockPos.fromLong(entry.getKey())) != entry.getValue()) return true;
        }
        return false;
    }

    void finish() {
        visited.clear();
        masses.clear();
    }
}
