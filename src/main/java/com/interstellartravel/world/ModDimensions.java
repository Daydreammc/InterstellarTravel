package com.interstellartravel.world;

import com.interstellartravel.InterstellarTravel;
import com.interstellartravel.math.Constants;

import net.minecraft.world.DimensionType;
import net.minecraft.world.WorldProviderSurface;
import net.minecraft.world.gen.IChunkGenerator;
import net.minecraft.world.gen.ChunkGeneratorOverworld;
import net.minecraftforge.common.DimensionManager;

/**
 * 本模组的维度注册（设定文档 8. 维度系统）。
 *
 * <h2>维度分工</h2>
 * <ul>
 *   <li><b>恒星维度</b>（{@link #STAR_DIMENSION_ID} = 1000）——<b>本模组自己的</b>维度。
 *       熔岩拱门（文档 18.1）只在这里生成，Y ≤ 10 会有 50-5y 的恒星伤害（文档 8.3）。</li>
 *   <li><b>太空维度 / 空间站维度</b>——<b>由星系（Galacticraft）提供</b>，
 *       本模组只读取，不注册。详见 {@link #isSpaceDimension(int)}。</li>
 * </ul>
 *
 * <h2>为什么恒星维度 id 取 1000</h2>
 * <p>星系自身使用负数 id（-28 / -29 …），主世界 / 下界 / 末地为 0 / -1 / 1，
 * 因此 1000 落在安全区。真正上线前仍然要做一次冲突检查——
 * {@link #register()} 里已经做了，冲突时只记日志、不崩溃。</p>
 */
public final class ModDimensions {

    private ModDimensions() {}

    /** 本模组的恒星维度 id。 */
    public static final int STAR_DIMENSION_ID = 1000;

    private static boolean registered;
    private static DimensionType starDimensionType;

    /* =====================================================================
     *  注册
     * ===================================================================== */

    /**
     * 注册本模组自己的「恒星维度」。
     *
     * <p>{@code InterstellarTravel.preInit} 调用；重复调用安全。</p>
     */
    public static void register() {
        if (registered) {
            return;
        }
        registered = true;

        if (DimensionManager.isDimensionRegistered(STAR_DIMENSION_ID)) {
            // 被别的模组占用了：不抢占，只记日志，恒星维度功能降级为不可用
            if (InterstellarTravel.logger != null) {
                InterstellarTravel.logger.error(
                        "维度 id {} 已被占用，恒星维度无法注册（熔岩拱门与恒星伤害将失效）",
                        STAR_DIMENSION_ID);
            }
            return;
        }

        // Forge 1.12 registers the provider type and its dimension separately.
        starDimensionType = DimensionType.register("interstellar_travel_star", "_star",
                STAR_DIMENSION_ID, StarWorldProvider.class, false);
        if (starDimensionType == null) {
            if (InterstellarTravel.logger != null) {
                InterstellarTravel.logger.error("DimensionType.register 失败，恒星维度不可用");
            }
            return;
        }
        if (!DimensionManager.isDimensionRegistered(STAR_DIMENSION_ID))
            DimensionManager.registerDimension(STAR_DIMENSION_ID, starDimensionType);
        if (InterstellarTravel.logger != null) {
            InterstellarTravel.logger.info("已注册恒星维度，id = {}", STAR_DIMENSION_ID);
        }
    }

    /* =====================================================================
     *  判定
     * ===================================================================== */

    /** 该维度是不是本模组的恒星维度（文档 18.1 熔岩拱门的生成条件）。 */
    public static boolean isStarDimension(int dim) {
        return dim == STAR_DIMENSION_ID;
    }

    /**
     * 该维度是不是「太空 / 空间站维度」。
     *
     * <p>这些维度由星系提供，本模组不能硬编码它们的 id：
     * 星系本体用 {@code -28}（环地空间站）等负数 id，附属模组各不相同。</p>
     */
    public static boolean isStationWorld(net.minecraft.world.World world) {
        if (world==null) return false;
        Class<?> orbit = com.interstellartravel.compat.ReflectHelper.findClass(
                "micdoodle8.mods.galacticraft.api.world.IOrbitDimension");
        return orbit!=null && orbit.isInstance(world.provider);
    }

    public static boolean isSpaceDimension(int dim) {
        // TODO(星系): 接上 Galacticraft 的维度查询。应当由兼容层（别人写）通过
        //             GalacticraftCore.spaceStationDimensionID / GalacticraftUtil 等
        //             反射读取，再注册进来；这里先只认本模组的恒星维度。
        return dim == STAR_DIMENSION_ID;
    }

    /** 该维度是否允许 0 ~ 576 的建筑高度（文档 8.1 与判定逻辑 6.1）。 */
    public static boolean allowsBuildHeight(int y) {
        return y >= Constants.SPACE_BUILD_MIN_Y && y <= Constants.SPACE_BUILD_MAX_Y;
    }

    public static DimensionType getStarDimensionType() {
        return starDimensionType;
    }

    public static boolean isRegistered() {
        return registered && starDimensionType != null;
    }

    /* =====================================================================
     *  恒星维度 WorldProvider
     * ===================================================================== */

    /**
     * 恒星维度：一颗恒星的「表面」。
     *
     * <p>文档 8.3 要求：海平面 Y = 63、Y ≤ 10 会造成 50-5y 的伤害、虚空伤害与主世界一致。
     * 伤害逻辑不在这里，而在 {@link StarDimensionHandler}——每 tick 直接改生命值，
     * 跳过一切受伤检测。</p>
     */
    public static class StarWorldProvider extends WorldProviderSurface {

        /** 生成地形用的种子。恒星维度是装饰性维度，固定种子即可复现。 */
        private static final long GENERATOR_SEED = 0x57454C43_4F4DL;

        @Override
        public DimensionType getDimensionType() {
            return starDimensionType;
        }

        @Override
        public IChunkGenerator createChunkGenerator() {
            // 复用原版主世界的地形生成器：文档没有为恒星维度规定地形，
            // 而熔岩拱门是自然生成结构（文档 18.1），需要一块可以放置的实体地面。
            // TODO(星系): 若星系提供了自己的星空地形生成器，应在这里换成它的实例。
            return new ChunkGeneratorOverworld(this.world, GENERATOR_SEED, true, "");
        }

        @Override
        public boolean canRespawnHere() {
            // 恒星表面会持续掉血，禁止作为重生点（文档「八、玩家复活判定逻辑」）
            return false;
        }

        @Override
        public boolean isSurfaceWorld() {
            return true;
        }

        @Override
        public float getCloudHeight() {
            return 128.0F;
        }

        @Override
        public int getAverageGroundLevel() {
            // 文档 8.3：海平面 Y = 63
            return Constants.STAR_SEA_LEVEL;
        }

        @Override
        public double getHorizon() {
            return Constants.STAR_SEA_LEVEL;
        }

        @Override
        public String getSaveFolder() {
            return "INTERSTELLAR_TRAVEL_STAR";
        }
    }
}
