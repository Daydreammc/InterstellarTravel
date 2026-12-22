package com.interstellartravel.world;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.interstellartravel.InterstellarTravel;
import com.interstellartravel.api.celestial.CelestialType;
import com.interstellartravel.api.celestial.ICelestialBody;
import com.interstellartravel.core.celestial.CelestialRegistry;
import com.interstellartravel.core.ship.ShipRegistry;
import com.interstellartravel.math.RocketMath;

import net.minecraft.block.Block;
import net.minecraft.block.state.IBlockState;
import net.minecraft.init.Blocks;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.world.World;
import net.minecraft.world.chunk.Chunk;

/**
 * 空间站管理（设定文档「五、空间站核心」、6.11 ~ 6.13 与判定逻辑十）。
 *
 * <h2>坐标约定（文档 6.12 / 判定逻辑 10.3）</h2>
 * <pre>
 *   坐标 = (100000n, 128, 0)
 *   n    = 从该星球起飞创建空间站的序号
 *   每个星球独立一个空间站维度
 * </pre>
 * <p>空间站维度本身由星系（Galacticraft）提供，本模组只负责「第 n 个空间站放在
 * {@code RocketMath.stationX(n)}} 这一点上。真实维度注册点见 {@link #stationDimensionFor}。</p>
 *
 * <h2>着陆决策（文档 6.11）</h2>
 * <pre>
 * 停泊轨道上是否有飞船？
 *   ├── 有 ──► 选择飞船的发射平台着陆
 *   └── 无 ──► 该星球是否有未形成飞船的空间站（只看空间站核心）？
 *                ├── 有 ──► 降落到该空间站，只放发射平台
 *                └── 无 ──► 创建新空间站
 * </pre>
 */
public final class StationManager {

    private StationManager() {}

    /** 空间站核心的注册名（文档 9.11）。 */
    public static final String STATION_CORE_REGISTRY_NAME = "interstellar_travel:space_station_core";

    /** 一个星球最多允许创建多少个空间站（防止 {@code 100000n} 越界）。 */
    public static final int MAX_STATIONS_PER_BODY = 100;

    /** 方块未注册时给出一句日志提示，避免刷屏。 */
    private static boolean missingCoreLogged;

    /**
     * 天体 id -> 空间站序号（n）。
     *
     * <p>序号是「该星球第几个空间站」，必须稳定：一旦定好就不能因为查询顺序变化而改变，
     * 否则世界里的空间站会「找不到自己」。因此这里用天体 id 的稳定哈希来派生，
     * 保证同一存档 / 同一 id 永远得到同一个序号。</p>
     */
    private static final Map<String, Integer> STATION_INDEX = new HashMap<String, Integer>();

    /* =====================================================================
     *  每 tick
     * ===================================================================== */

    /**
     * 每个世界每 tick 调用一次（由 {@code CommonEventHandler.onWorldTick} 调用）。
     *
     * <p>签名由 {@code CommonEventHandler} 固定。当前只做「空间站槽位一致性」检查，
     * 真正的空间站建筑由 {@link #placeSpaceStationCore} 与玩家建造产生，
     * 因此这里刻意不做任何破坏性操作。若某个已登记的空间站核心被外力移除
     * （理论上不可能，文档「五」规定它无法被破坏 / 移动），则清掉它的序号缓存。</p>
     */
    public static void tickWorld(World world) {
        if (world == null || world.isRemote) {
            return;
        }
        // 只在主世界做一次轻量的一致性检查，避免每个维度每 tick 都扫方块
        if (world.provider.getDimension() != 0) {
            return;
        }
        if (world.getTotalWorldTime() % 600L != 0L) {
            return; // 每 30 秒检查一次足够
        }
        // TODO(星系): 空间站建在星系提供的太空维度里，这里应当遍历那些维度，
        //             用核心方块的 NBT（飞船 UUID）做一次反查，重建 STATION_INDEX。
        //             目前序号由天体 id 稳定派生，无需扫描，故留空。
    }

    /* =====================================================================
     *  判定逻辑 10.1：空间站存在判定
     * ===================================================================== */

    /**
     * 某个天体是否已经有空间站（只看空间站核心是否存在，文档 5. / 10.1）。
     *
     * <p>空间站在星系提供的太空 / 空间站维度里，玩家不一定加载了对应区块，
     * 因此这里会尝试从区块读出方块；区块未加载时返回 {@code false}（保守判定）。</p>
     */
    public static boolean hasStation(World world, String celestialBodyId) {
        if (celestialBodyId == null) {
            return false;
        }
        final int index = stationIndexFor(celestialBodyId);
        final BlockPos pos = stationCorePos(index);
        if (world == null) {
            return true;
        }
        return isStationCore(world, pos);
    }

    /** 不传世界时的重载：只要有序号就算「存在」。 */
    public static boolean hasStation(String celestialBodyId) {
        return hasStation(null, celestialBodyId);
    }

    /** 明确按序号查询（同一个天体可能有多个空间站）。 */
    public static boolean hasStation(World world, String celestialBodyId, int index) {
        return world != null && isStationCore(world, stationCorePos(index));
    }

    /* =====================================================================
     *  判定逻辑 10.2 / 6.11：着陆决策
     * ===================================================================== */

    /**
     * 返回「下一个需要创建空间站的天体 id」：停泊轨道上没有空间站的天体里，
     * 按注册顺序的第一个。
     *
     * <p>配合 {@link #placeSpaceStationCore} 使用：火箭着陆时若返回非 null，
     * 就该在该天体创建新空间站。</p>
     */
    public static String nextStationCelestialBody(World world) {
        for (ICelestialBody body : CelestialRegistry.INSTANCE.getAll()) {
            if (!body.getType().hasSurface()) {
                continue; // 小行星群 / 星云不能建空间站
            }
            if (!hasStation(world, body.getId())) {
                return body.getId();
            }
        }
        return null;
    }

    /** 按天体查询：该天体是否已经有空间站；没有则返回自己，有则返回 null。 */
    public static String nextStationCelestialBody(World world, String celestialBodyId) {
        return hasStation(world, celestialBodyId) ? null : celestialBodyId;
    }

    /** 「该星球是否有未形成飞船的空间站」——只看核心，因此与 {@link #hasStation} 等价。 */
    public static boolean hasFormingStation(World world, String celestialBodyId) {
        return hasStation(world, celestialBodyId);
    }

    /**
     * 文档 6.11 的着陆判定，直接对应 {@link RocketMath#decideLanding(boolean, boolean)}。
     *
     * @return {@code SHIP_PLATFORM} / {@code STATION_PLATFORM_ONLY} / {@code CREATE_NEW_STATION}
     */
    public static RocketMath.LandingTarget decideLanding(World world, String celestialBodyId) {
        final boolean shipPresent = !ShipRegistry.INSTANCE.getFormedShipsAt(celestialBodyId).isEmpty();
        final boolean stationPresent = hasStation(world, celestialBodyId);
        return RocketMath.decideLanding(shipPresent, stationPresent);
    }

    /* =====================================================================
     *  判定逻辑 10.3 / 6.12：坐标
     * ===================================================================== */

    /**
     * 天体 id -> 空间站序号 n。
     *
     * <p>序号必须稳定（见 {@link #STATION_INDEX} 的说明），所以用 id 的哈希派生。</p>
     */
    public static int stationIndexFor(String celestialBodyId) {
        if (celestialBodyId == null) {
            return 1;
        }
        final Integer cached = STATION_INDEX.get(celestialBodyId);
        if (cached != null) {
            return cached.intValue();
        }
        final int hash = celestialBodyId.hashCode();
        final int index = Math.floorMod(hash, MAX_STATIONS_PER_BODY) + 1;
        STATION_INDEX.put(celestialBodyId, Integer.valueOf(index));
        return index;
    }

    /** 空间站核心应该放的方块坐标 {@code (100000n, 128, 0)}。 */
    public static BlockPos stationCorePos(int stationIndex) {
        return new BlockPos(RocketMath.stationX(stationIndex), RocketMath.STATION_Y,
                RocketMath.STATION_Z);
    }

    /** 某个天体的空间站核心坐标。 */
    public static BlockPos stationCorePosFor(String celestialBodyId) {
        return stationCorePos(stationIndexFor(celestialBodyId));
    }

    /**
     * 空间站所在维度 id。
     *
     * <p>文档 6.12 / 8.1：每个星球独立一个空间站维度，由星系提供。</p>
     */
    public static String stationDimensionFor(String celestialBodyId) {
        // TODO(星系): 真实维度注册点。星系为每个星球提供了独立的太空 / 空间站维度，
        //             兼容层（别人写）需要把「天体 id -> 星系维度 id」的映射注册进来；
        //             这里先按天体 id 生成一个可用于存储 / 显示的字符串。
        return "space:" + (celestialBodyId == null ? "unknown" : celestialBodyId);
    }

    /* =====================================================================
     *  文档「五」：生成空间站核心
     * ===================================================================== */

    /**
     * 放置空间站核心：替换「着陆平台正下方」的中心方块（文档 9.11 / 「五、空间站核心」）。
     *
     * @param world   空间站所在的太空 / 空间站维度
     * @param pos     着陆平台正下方的中心方块坐标
     * @param bodyId  该空间站所属天体 id（用于稳定派生序号并写入方块 NBT）
     * @return 是否成功放置
     */
    public static boolean placeSpaceStationCore(World world, BlockPos pos, String bodyId) {
        if (world == null || pos == null || bodyId == null || world.isRemote) {
            return false;
        }
        final Block core = stationCoreBlock();
        if (core == null || core == Blocks.AIR) {
            if (!missingCoreLogged && InterstellarTravel.logger != null) {
                missingCoreLogged = true;
                InterstellarTravel.logger.error(
                        "找不到空间站核心方块 {}，无法生成空间站（请确认方块注册已执行）",
                        STATION_CORE_REGISTRY_NAME);
            }
            return false;
        }
        final IBlockState state = core.getDefaultState();
        world.setBlockState(pos, state, 3);
        // 记录序号，保证之后 hasStation 能命中同一个位置
        STATION_INDEX.put(bodyId, Integer.valueOf(stationIndexFor(bodyId)));
        if (InterstellarTravel.logger != null) {
            InterstellarTravel.logger.info("已在 {} 为天体 {} 生成空间站核心，坐标 {}",
                    world.provider.getDimension(), bodyId, pos);
        }
        return true;
    }

    /** 在「下一个还没有空间站的天体」上创建空间站（文档 6.11 的最后一个分支）。 */
    public static boolean createNewStation(World world, String celestialBodyId) {
        if (celestialBodyId == null) {
            return false;
        }
        final BlockPos pos = stationCorePosFor(celestialBodyId);
        return placeSpaceStationCore(world, pos, celestialBodyId);
    }

    /* =====================================================================
     *  方块查询
     * ===================================================================== */

    /** 取出空间站核心方块；未注册时返回 null。 */
    public static Block stationCoreBlock() {
        final Block block = Block.REGISTRY.getObject(new ResourceLocation(STATION_CORE_REGISTRY_NAME));
        return block == Blocks.AIR ? null : block;
    }

    private static boolean isStationCore(World world, BlockPos pos) {
        final Block core = stationCoreBlock();
        if (core == null) {
            return false;
        }
        final ChunkPos chunkPos = new ChunkPos(pos.getX() >> 4, pos.getZ() >> 4);
        if (!world.isBlockLoaded(pos)) {
            return false;
        }
        final Chunk chunk = world.getChunk(chunkPos.x, chunkPos.z);
        if (chunk == null || chunk.isEmpty()) {
            return false;
        }
        return world.getBlockState(pos).getBlock() == core;
    }

    /** 列出某个天体上所有已经存在的空间站核心坐标（用于 GUI 列表与着陆点选择）。 */
    public static List<BlockPos> listStations(World world, String celestialBodyId) {
        final List<BlockPos> out = new ArrayList<BlockPos>();
        if (world == null || celestialBodyId == null) {
            return out;
        }
        final int base = stationIndexFor(celestialBodyId);
        // 只查「本天体派生出的序号」这一个槽位；如需支持同一天体多空间站，
        // 应改为从方块 NBT 反查（见 tickWorld 里的 TODO(星系)）。
        final BlockPos pos = stationCorePos(base);
        if (isStationCore(world, pos)) {
            out.add(pos);
        }
        return out;
    }

    /** 清空序号缓存（读档 / 换存档时调用）。 */
    public static void resetCache() {
        STATION_INDEX.clear();
    }
}
