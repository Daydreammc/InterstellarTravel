package com.interstellartravel.core.ship;

import com.interstellartravel.tile.TileController;
import com.interstellartravel.tile.TileSpaceStationCore;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.block.Block;
import net.minecraft.init.Blocks;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

/** Last complete, core-owned structure. Contains no world, tile or ship references. */
public final class ShipHull {
    final int dimension;
    final BlockPos core;
    private final Map<BlockPos, Map<Block, ArrayList<BlockPos>>> chunks = new HashMap<>();
    private boolean finished;

    public ShipHull(int dimension, BlockPos core) {
        this.dimension = dimension;
        this.core = core;
    }

    public void add(BlockPos pos, Block block) {
        if (pos.equals(core)) return;
        BlockPos chunk = new BlockPos(pos.getX() & ~15, 0, pos.getZ() & ~15);
        chunks.computeIfAbsent(chunk, k -> new HashMap<>())
                .computeIfAbsent(block, k -> new ArrayList<>()).add(pos);
    }

    boolean finished() { return finished; }

    /** Never generate chunks, remove a replacement core, or expand into neighboring builds. */
    boolean clearLoaded(World world, UUID id) {
        if (world.isRemote || world.provider.getDimension() != dimension || finished) return false;
        boolean changed = false;
        var chunkIt = chunks.entrySet().iterator();
        while (chunkIt.hasNext()) {
            var chunk = chunkIt.next();
            if (!world.isBlockLoaded(chunk.getKey())) continue;
            var groups = chunk.getValue().entrySet().iterator();
            while (groups.hasNext()) {
                var group = groups.next();
                var positions = group.getValue();
                // A failed write stays pending without delaying the rest of this block type.
                changed |= positions.removeIf(pos -> {
                    var state = world.getBlockState(pos);
                    if (state.getBlock() != group.getKey()) return true;
                    var tile = state.getBlock().hasTileEntity(state) ? world.getTileEntity(pos) : null;
                    if (tile instanceof TileSpaceStationCore) return true;
                    if (tile instanceof TileController c && c.getShipUuid() != null && !id.equals(c.getShipUuid()))
                        return true;
                    return erase(world, pos);
                });
                if (positions.isEmpty()) groups.remove();
            }
            if (chunk.getValue().isEmpty()) chunkIt.remove();
        }
        // The core stays locked until every other chunk has been processed.
        if (chunks.isEmpty() && world.isBlockLoaded(core)) {
            var tile = world.getTileEntity(core);
            if (tile instanceof TileSpaceStationCore station && id.equals(station.getShipUuid())) {
                if (!erase(world, core)) return changed;
            }
            finished = true;
            changed = true;
        }
        return changed;
    }

    private static boolean erase(World world, BlockPos pos) {
        // Sync to clients without neighbor cascades (e.g. falling blocks) during the batch.
        return world.setBlockState(pos, Blocks.AIR.getDefaultState(), 2 | 16);
    }

    NBTTagCompound write() {
        var tag = new NBTTagCompound();
        tag.setInteger("Dimension", dimension);
        tag.setLong("Core", core.toLong());
        var groups = new NBTTagList();
        chunks.forEach((chunk, blocks) -> blocks.forEach((block, positions) -> {
            var group = new NBTTagCompound();
            group.setLong("Chunk", chunk.toLong());
            group.setString("Block", Block.REGISTRY.getNameForObject(block).toString());
            int[] offsets = new int[positions.size()];
            for (int i = 0; i < offsets.length; i++) {
                BlockPos p = positions.get(i);
                offsets[i] = (p.getY() << 8) | ((p.getZ() & 15) << 4) | (p.getX() & 15);
            }
            group.setIntArray("Offsets", offsets);
            groups.appendTag(group);
        }));
        tag.setTag("Groups", groups);
        return tag;
    }

    static ShipHull read(NBTTagCompound tag) {
        var hull = new ShipHull(tag.getInteger("Dimension"), BlockPos.fromLong(tag.getLong("Core")));
        var groups = tag.getTagList("Groups", 10);
        for (int i = 0; i < groups.tagCount(); i++) {
            var group = groups.getCompoundTagAt(i);
            Block block = Block.REGISTRY.getObject(new ResourceLocation(group.getString("Block")));
            if (block == null || block == Blocks.AIR) continue;
            BlockPos chunk = BlockPos.fromLong(group.getLong("Chunk"));
            for (int offset : group.getIntArray("Offsets"))
                hull.add(chunk.add(offset & 15, offset >> 8, (offset >> 4) & 15), block);
        }
        return hull;
    }
}
