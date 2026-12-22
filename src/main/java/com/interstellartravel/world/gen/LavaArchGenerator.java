package com.interstellartravel.world.gen;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import com.interstellartravel.world.ModDimensions;

import net.minecraft.block.Block;
import net.minecraft.block.state.IBlockState;
import net.minecraft.init.Blocks;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.world.World;
import net.minecraft.world.chunk.IChunkProvider;
import net.minecraft.world.gen.IChunkGenerator;
import net.minecraftforge.fml.common.IWorldGenerator;
import net.minecraftforge.fml.common.registry.GameRegistry;

/**
 * 恒星维度熔岩拱门（设定文档 18.1）。
 *
 * <table border="1">
 *   <tr><td>生成方式</td><td>自然生成，仅限恒星的对应维度</td></tr>
 *   <tr><td>形状</td><td>圆心角 240° 优弧，半径 50~100 方块</td></tr>
 *   <tr><td>粗细</td><td>6~10 方块</td></tr>
 *   <tr><td>材质</td><td>外层岩浆块，内层熔岩</td></tr>
 *   <tr><td>生成概率</td><td>每区块 0.00012；已生成或参与组成的区块禁止再次判定</td></tr>
 * </table>
 *
 * <p>「已生成或参与组成的区块」记录在 {@link GeneratedChunkData}
 * （一个 {@code WorldSavedData}）里，这样跨维度、跨重启都不会重复生成，
 * 也不会出现「拱门被相邻区块切成两截」的破面。</p>
 */
public class LavaArchGenerator implements IWorldGenerator {

    /** 每个区块的生成概率（文档 18.1：0.00012）。 */
    public static final double CHANCE_PER_CHUNK = 0.00012D;

    /** 优弧的圆心角：240°。 */
    public static final double ARC_DEGREES = 240.0D;

    /** 半径范围（方块）。 */
    public static final int RADIUS_MIN = 50;
    public static final int RADIUS_MAX = 100;

    /** 管径范围（方块）。 */
    public static final int THICKNESS_MIN = 6;
    public static final int THICKNESS_MAX = 10;

    /** 拱门中心距地表的基准高度，保证拱顶落在可建造范围内。 */
    private static final int BASE_Y = 70;

    /** 只替换这些方块，避免把矿物、水等资源直接抹掉。 */
    private static boolean isReplaceable(Block block) {
        return block == Blocks.AIR || block == Blocks.STONE
                || block == Blocks.DIRT || block == Blocks.GRAVEL
                || block == Blocks.SAND || block == Blocks.NETHERRACK
                || block == Blocks.LAVA || block == Blocks.MAGMA;
    }

    /* =====================================================================
     *  注册
     * ===================================================================== */

    /** 注册到 Forge 的世界生成器列表（{@code ModDimensions.register()} 之后调用）。 */
    public static void register() {
        GameRegistry.registerWorldGenerator(new LavaArchGenerator(), 0);
    }

    /* =====================================================================
     *  IWorldGenerator
     * ===================================================================== */

    @Override
    public void generate(Random random, int chunkX, int chunkZ, World world,
                         IChunkGenerator chunkGenerator, IChunkProvider chunkProvider) {
        if (world == null || random == null) {
            return;
        }
        // 仅限恒星维度（文档 18.1）
        if (!ModDimensions.isStarDimension(world.provider.getDimension())) {
            return;
        }
        final ChunkPos pos = new ChunkPos(chunkX, chunkZ);
        final GeneratedChunkData data = GeneratedChunkData.get(world);

        // 「如果该区块已经生成或者参与组成则禁止其进行判定」
        if (data.isMarked(world, pos)) {
            return;
        }
        if (random.nextDouble() >= CHANCE_PER_CHUNK) {
            return;
        }
        generateArch(world, random, chunkX, chunkZ, data);
    }

    /* =====================================================================
     *  拱门生成
     * ===================================================================== */

    /**
     * 在区块 (chunkX, chunkZ) 附近生成一条 240° 优弧。
     *
     * <p>几何：圆弧位于 XZ 平面，圆心随机放在区块中心附近；
     * 圆心角不足 360°，因此得到的是「优弧」的一截。
     * 每一小段上再沿「切向 × 竖直」构成的圆盘填充，得到一根粗细均匀的管子。</p>
     */
    private void generateArch(World world, Random random, int chunkX, int chunkZ,
                             GeneratedChunkData data) {
        final double radius = RADIUS_MIN + random.nextDouble() * (RADIUS_MAX - RADIUS_MIN);
        final double thickness = THICKNESS_MIN + random.nextDouble() * (THICKNESS_MAX - THICKNESS_MIN);
        final double tubeRadius = thickness / 2.0D;

        // 圆心：放在本区块中心，让拱门横跨多个区块
        final double centerX = chunkX * 16 + 8 + (random.nextDouble() - 0.5D) * 16.0D;
        final double centerZ = chunkZ * 16 + 8 + (random.nextDouble() - 0.5D) * 16.0D;
        final double centerY = BASE_Y + (random.nextDouble() - 0.5D) * 20.0D;
        final double startAngle = random.nextDouble() * Math.PI * 2.0D;
        final double sweep = Math.toRadians(ARC_DEGREES);

        final Set<ChunkPos> affected = new java.util.LinkedHashSet<ChunkPos>();
        final int steps = (int) Math.max(64.0D, radius * Math.toRadians(ARC_DEGREES) * 0.5D);
        for (int step = 0; step <= steps; step++) {
            final double t = sweep * step / steps;
            final double angle = startAngle + t;
            final double cx = centerX + radius * Math.cos(angle);
            final double cz = centerZ + radius * Math.sin(angle);
            // 圆弧在 XZ 平面，竖直方向随角度缓慢起伏，形成「拱」而不是一个平放的圆环
            final double cy = centerY + Math.sin(t / sweep * Math.PI) * (radius * 0.35D);

            carveSphere(world, cx, cy, cz, tubeRadius, affected);
        }

        // 把「已生成 + 参与组成」的区块都记下来（文档 18.1）
        data.mark(world, affected);
        if (com.interstellartravel.InterstellarTravel.logger != null) {
            com.interstellartravel.InterstellarTravel.logger.debug(
                    "恒星维度生成熔岩拱门：半径={} 粗细={} 涉及 {} 个区块",
                    String.format("%.1f", radius), String.format("%.1f", thickness), affected.size());
        }
    }

    /** 在 (cx, cy, cz) 处挖一个半径 r 的球，外层岩浆块、内层熔岩。 */
    private void carveSphere(World world, double cx, double cy, double cz, double r,
                             Set<ChunkPos> affected) {
        final int minX = (int) Math.floor(cx - r);
        final int maxX = (int) Math.ceil(cx + r);
        final int minY = (int) Math.floor(cy - r);
        final int maxY = (int) Math.ceil(cy + r);
        final int minZ = (int) Math.floor(cz - r);
        final int maxZ = (int) Math.ceil(cz + r);

        final int worldMinY = 1; // 不动基岩层
        final int worldMaxY = world.getHeight() - 1;

        for (int x = minX; x <= maxX; x++) {
            for (int y = Math.max(minY, worldMinY); y <= Math.min(maxY, worldMaxY); y++) {
                for (int z = minZ; z <= maxZ; z++) {
                    final double dx = x + 0.5D - cx;
                    final double dy = y + 0.5D - cy;
                    final double dz = z + 0.5D - cz;
                    final double distanceSq = dx * dx + dy * dy + dz * dz;
                    if (distanceSq > r * r) {
                        continue;
                    }
                    // 内层熔岩：半径的 55% 以内
                    final boolean inner = distanceSq <= (r * 0.55D) * (r * 0.55D);
                    final BlockPos pos = new BlockPos(x, y, z);
                    final IBlockState existing = world.getBlockState(pos);
                    if (!isReplaceable(existing.getBlock())) {
                        continue;
                    }
                    final IBlockState target = inner
                            ? Blocks.LAVA.getDefaultState()
                            : Blocks.MAGMA.getDefaultState();
                    if (existing.getBlock() == target.getBlock()) {
                        continue;
                    }
                    world.setBlockState(pos, target, 2);
                    affected.add(new ChunkPos(x >> 4, z >> 4));
                }
            }
        }
    }

    /* =====================================================================
     *  已生成区块记录（WorldSavedData）
     * ===================================================================== */

    /**
     * 「已生成或参与组成」的区块集合。
     *
     * <p>按维度分开存放：{@code dimensionId -> ChunkPos 集合}。</p>
     */
    public static class GeneratedChunkData extends net.minecraft.world.storage.WorldSavedData {

        public static final String DATA_NAME = "interstellar_travel_lava_arches";

        private final java.util.Map<Integer, Set<Long>> byDimension =
                new java.util.concurrent.ConcurrentHashMap<Integer, Set<Long>>();

        public GeneratedChunkData() {
            this(DATA_NAME);
        }

        public GeneratedChunkData(String name) {
            super(name);
        }

        public static GeneratedChunkData get(World world) {
            final net.minecraft.world.storage.MapStorage storage = world.getMapStorage();
            net.minecraft.world.storage.WorldSavedData data =
                    storage.getOrLoadData(GeneratedChunkData.class, DATA_NAME);
            if (!(data instanceof GeneratedChunkData)) {
                data = new GeneratedChunkData(DATA_NAME);
                storage.setData(DATA_NAME, data);
            }
            return (GeneratedChunkData) data;
        }

        /** 区块坐标打包成 int（等价于原版 {@code ChunkPos.chunkXZ2Int}）。 */
        private static int encode(ChunkPos pos) {
            return (pos.x & 0xFFFF) << 16 | (pos.z & 0xFFFF);
        }

        public boolean isMarked(World world, ChunkPos pos) {
            final Set<Long> set = byDimension.get(Integer.valueOf(world.provider.getDimension()));
            return set != null && set.contains(Long.valueOf(encode(pos) & 0xFFFFFFFFL));
        }

        public void mark(World world, Iterable<ChunkPos> positions) {
            final Integer dimension = Integer.valueOf(world.provider.getDimension());
            Set<Long> set = byDimension.get(dimension);
            if (set == null) {
                set = ConcurrentHashMap.newKeySet();
                byDimension.put(dimension, set);
            }
            for (ChunkPos pos : positions) {
                set.add(Long.valueOf(encode(pos) & 0xFFFFFFFFL));
            }
            markDirty();
        }

        @Override
        public void readFromNBT(net.minecraft.nbt.NBTTagCompound nbt) {
            byDimension.clear();
            final net.minecraft.nbt.NBTTagList dimensions = nbt.getTagList("Dimensions", 10);
            for (int i = 0; i < dimensions.tagCount(); i++) {
                final net.minecraft.nbt.NBTTagCompound entry = dimensions.getCompoundTagAt(i);
                final int dimension = entry.getInteger("Dim");
                final Set<Long> set = ConcurrentHashMap.newKeySet();
                final int[] encoded = entry.getIntArray("Chunks");
                for (int value : encoded) {
                    set.add(Long.valueOf(value & 0xFFFFFFFFL));
                }
                byDimension.put(Integer.valueOf(dimension), set);
            }
        }

        @Override
        public net.minecraft.nbt.NBTTagCompound writeToNBT(net.minecraft.nbt.NBTTagCompound compound) {
            final net.minecraft.nbt.NBTTagList dimensions = new net.minecraft.nbt.NBTTagList();
            for (java.util.Map.Entry<Integer, Set<Long>> e : byDimension.entrySet()) {
                final net.minecraft.nbt.NBTTagCompound entry = new net.minecraft.nbt.NBTTagCompound();
                entry.setInteger("Dim", e.getKey().intValue());
                final List<Long> values = new ArrayList<Long>(e.getValue());
                final int[] encoded = new int[values.size()];
                for (int i = 0; i < values.size(); i++) {
                    encoded[i] = (int) (values.get(i).longValue() & 0xFFFFFFFFL);
                }
                entry.setIntArray("Chunks", encoded);
                dimensions.appendTag(entry);
            }
            compound.setTag("Dimensions", dimensions);
            return compound;
        }
    }
}
