package com.interstellartravel.compat;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import com.interstellartravel.InterstellarTravel;
import com.interstellartravel.compat.crafttweaker.CraftTweakerCompat;
import com.interstellartravel.compat.draconic.DraconicEvolutionCompat;
import com.interstellartravel.compat.extraplanets.ExtraPlanetsCompat;
import com.interstellartravel.compat.galacticraft.GalacticraftCompat;
import com.interstellartravel.compat.gamestages.GameStagesCompat;
import com.interstellartravel.compat.mekanism.MekanismCompat;
import com.interstellartravel.compat.oxygen.OxygenPipeCompat;
import com.interstellartravel.compat.thermal.ThermalFoundationCompat;

import net.minecraftforge.fml.common.Loader;

/**
 * 兼容层总入口（设定文档十七、模组兼容性）。
 *
 * <p>{@code InterstellarTravel} 主类在三个生命周期阶段分别调用
 * {@link #preInit()} / {@link #init()} / {@link #postInit()}。
 * 本类只做三件事：</p>
 * <ol>
 *   <li>用 {@link Loader#isModLoaded(String)} 判断各兼容模组是否存在，并<b>统一打日志</b>；</li>
 *   <li>按依赖顺序调用各兼容类的阶段方法（星系必须先于其附属模组）；</li>
 *   <li>把每个兼容类的调用包在 try/catch 里：<b>任何一个兼容模组出问题都不会中断本模组加载</b>。</li>
 * </ol>
 *
 * <h2>阶段划分</h2>
 * <pre>
 * preInit : 存在性探测 + 各兼容层的静态初始化（不碰注册表）
 * init    : 读取星系 / 附属模组的星球数据 -> CelestialRegistry
 * postInit: 计算并固化星球表面重力（文档 12.1）+ ZenScript 钩子
 * </pre>
 */
public final class CompatManager {

    private CompatManager() {}

    /** 文档十七列出的全部兼容模组 id。 */
    public static final String[] COMPAT_MODIDS = {
            "galacticraftcore", "galacticraftplanets", "extraplanets",
            "gamestages", "mekanism", "crafttweaker",
            "thermalfoundation", "thermalexpansion", "draconicevolution"
    };

    private static final List<String> LOADED = new ArrayList<String>();

    /** 星系：不同整合包可能用 core / planets / 合并包三种 id，任一存在即视为「星系在场」。 */
    private static final String[] GALACTICRAFT_IDS = {
            "galacticraftcore", "galacticraftplanets", "galacticraft"
    };
    /** CraftTweaker 与其早期分支。 */
    private static final String[] CRAFTTWEAKER_IDS = { "crafttweaker", "MineTweaker3" };
    /** 热力系列（大桶可能在 Foundation 或 Expansion 里）。 */
    private static final String[] THERMAL_IDS = { "thermalfoundation", "thermalexpansion" };

    private static boolean preInitDone;
    private static boolean initDone;
    private static boolean postInitDone;

    /* =====================================================================
     *  preInit
     * ===================================================================== */

    /**
     * 文档十七 / 12.1：只做「探测 + 准备」。
     *
     * <p>此时 Forge 的注册表还<b>不允许</b>再注册方块 / 物品（星系在 preInit 里注册，
     * 顺序取决于 mod 加载顺序），因此本阶段不读取星球数据、不改任何注册表。</p>
     */
    public static void preInit() {
        if (preInitDone) {
            return;
        }
        preInitDone = true;

        logHeader("preInit（兼容层探测）");
        logModPresence();

        safeIfAnyLoaded(GALACTICRAFT_IDS, "星系 GalacticraftCompat.preInit", new Runnable() {
            @Override public void run() { GalacticraftCompat.preInit(); }
        });
        safeIfLoaded("gamestages", "GameStages GameStagesCompat.preInit", new Runnable() {
            @Override public void run() { GameStagesCompat.preInit(); }
        });
        safeIfLoaded("mekanism", "Mekanism MekanismCompat.preInit", new Runnable() {
            @Override public void run() { MekanismCompat.preInit(); }
        });
        safeIfAnyLoaded(THERMAL_IDS, "Thermal Foundation ThermalFoundationCompat.preInit", new Runnable() {
            @Override public void run() { ThermalFoundationCompat.preInit(); }
        });
        safeIfLoaded("draconicevolution", "Draconic Evolution DraconicEvolutionCompat.preInit", new Runnable() {
            @Override public void run() { DraconicEvolutionCompat.preInit(); }
        });
        // 氧气管道规则本身不依赖任何单一模组（星系 / MEK 都可能是可选的），因此不做 modid 门控
        safe("氧气管道 OxygenPipeCompat.preInit", new Runnable() {
            @Override public void run() { OxygenPipeCompat.preInit(); }
        });
        safeIfAnyLoaded(CRAFTTWEAKER_IDS, "CraftTweaker CraftTweakerCompat.preInit", new Runnable() {
            @Override public void run() { CraftTweakerCompat.preInit(); }
        });

        InterstellarTravel.logger.info("[兼容层] preInit 完成，已加载的兼容模组: {}", LOADED.isEmpty() ? "无" : LOADED);
    }

    /* =====================================================================
     *  init
     * ===================================================================== */

    /**
     * 文档十七 / 12.1：读取第三方模组的星球数据并登记进天体注册表。
     *
     * <p>顺序很重要：先读星系本身，再读它的附属模组（附属模组把自己的星球注册进
     * 星系的 {@code GalaxyRegistry}，并且需要引用星系已登记的行星作为中心天体）。</p>
     */
    public static void init() {
        if (initDone) {
            return;
        }
        initDone = true;

        logHeader("init（读取第三方星球数据）");

        safeIfAnyLoaded(GALACTICRAFT_IDS, "星系 GalacticraftCompat.init", new Runnable() {
            @Override public void run() { GalacticraftCompat.init(); }
        });
        safeIfLoaded("extraplanets", "Extra Planets ExtraPlanetsCompat.init", new Runnable() {
            @Override public void run() { ExtraPlanetsCompat.init(); }
        });
        safeIfLoaded("gamestages", "GameStages GameStagesCompat.init", new Runnable() {
            @Override public void run() { GameStagesCompat.init(); }
        });
        safeIfLoaded("mekanism", "Mekanism MekanismCompat.init", new Runnable() {
            @Override public void run() { MekanismCompat.init(); }
        });
        safe("氧气管道 OxygenPipeCompat.init", new Runnable() {
            @Override public void run() { OxygenPipeCompat.init(); }
        });
        safeIfAnyLoaded(CRAFTTWEAKER_IDS, "CraftTweaker CraftTweakerCompat.init", new Runnable() {
            @Override public void run() { CraftTweakerCompat.init(); }
        });

        InterstellarTravel.logger.info("[兼容层] init 完成");
    }

    /* =====================================================================
     *  postInit
     * ===================================================================== */

    /**
     * 文档 12.1：星球表面重力在<b>此阶段计算一次并保存</b>，之后不再重复计算；
     * 同时注册 CraftTweaker 的集中式配方钩子。
     */
    public static void postInit() {
        if (postInitDone) {
            return;
        }
        postInitDone = true;

        logHeader("postInit（固化物理数据 / 配方钩子）");

        safeIfAnyLoaded(GALACTICRAFT_IDS, "星系 GalacticraftCompat.postInit（表面重力）", new Runnable() {
            @Override public void run() { GalacticraftCompat.postInit(); }
        });
        safeIfLoaded("extraplanets", "Extra Planets ExtraPlanetsCompat.postInit", new Runnable() {
            @Override public void run() { ExtraPlanetsCompat.postInit(); }
        });
        safeIfAnyLoaded(CRAFTTWEAKER_IDS, "CraftTweaker CraftTweakerCompat.postInit", new Runnable() {
            @Override public void run() { CraftTweakerCompat.postInit(); }
        });
        safeIfLoaded("mekanism", "Mekanism MekanismCompat.postInit", new Runnable() {
            @Override public void run() { MekanismCompat.postInit(); }
        });

        InterstellarTravel.logger.info("[兼容层] postInit 完成");
    }

    /* =====================================================================
     *  查询 / 日志
     * ===================================================================== */

    /** 兼容模组是否存在（带缓存，避免反复扫描 mod 列表）。 */
    public static boolean isModLoaded(String modid) {
        if (modid == null || modid.isEmpty()) {
            return false;
        }
        for (String loaded : LOADED) {
            if (loaded.equals(modid)) {
                return true;
            }
        }
        final boolean present;
        try {
            present = Loader.isModLoaded(modid);
        } catch (Throwable t) {
            // Loader 尚未初始化（例如单元测试）时静默按「未安装」处理
            return false;
        }
        if (present) {
            LOADED.add(modid);
        }
        return present;
    }

    /** 已确认存在的兼容模组（只读）。 */
    public static List<String> loadedCompatMods() {
        return Collections.unmodifiableList(LOADED);
    }

    /** 一次性说明每个兼容模组的存在性。 */
    private static void logModPresence() {
        for (String modid : COMPAT_MODIDS) {
            final boolean present = isModLoaded(modid);
            InterstellarTravel.logger.info("[兼容层] {} {}", present ? "已检测到" : "未检测到", modid);
        }
    }

    private static void logHeader(String stage) {
        InterstellarTravel.logger.info("==== Interstellar Travel 兼容层 {} ====", stage);
    }

    /**
     * 只在对应模组存在时执行该兼容阶段（文档十七：所有兼容入口都要用
     * {@link Loader#isModLoaded(String)} 做存在性判断）。
     *
     * <p>各兼容类内部还会再查一次，这是「双保险」：既保证这里不会对缺失的模组
     * 调用任何东西，也保证即使有人从别处直接调用兼容类也不会崩。</p>
     */
    private static void safeIfLoaded(String modid, String label, Runnable action) {
        if (!isModLoaded(modid)) {
            InterstellarTravel.logger.debug("[兼容层] 跳过 {}（未安装 {}）", label, modid);
            return;
        }
        safe(label, action);
    }

    /** 多个候选 modid 任一存在即执行（例如星系有三种可能的 id）。 */
    private static void safeIfAnyLoaded(String[] modids, String label, Runnable action) {
        boolean present = false;
        for (String modid : modids) {
            if (isModLoaded(modid)) {
                present = true;
                break;
            }
        }
        if (!present) {
            InterstellarTravel.logger.debug("[兼容层] 跳过 {}（未安装 {}）", label, java.util.Arrays.toString(modids));
            return;
        }
        safe(label, action);
    }

    /**
     * 执行一个兼容阶段，任何异常都被吞掉并记日志。
     * 这是「缺失时优雅降级、绝不抛异常中断加载」这条硬性约束的落地点。
     */
    private static void safe(String label, Runnable action) {
        try {
            action.run();
        } catch (Throwable t) {
            InterstellarTravel.logger.error("[兼容层] {} 执行失败（已降级，不影响加载）", label, t);
        }
    }
}
