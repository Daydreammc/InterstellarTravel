package com.interstellartravel.compat.gamestages;

import com.interstellartravel.InterstellarTravel;
import com.interstellartravel.Tags;
import com.interstellartravel.api.celestial.ICelestialBody;
import com.interstellartravel.api.event.CelestialEvent;
import com.interstellartravel.compat.ReflectHelper;
import com.interstellartravel.core.celestial.CelestialRegistry;

import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.nbt.NBTBase;
import net.minecraft.nbt.NBTTagByte;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagInt;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.nbt.NBTTagString;
import net.minecraftforge.fml.common.Loader;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;

/**
 * GameStages 兼容（设定文档 5.1 / 7.1 / 6.8，判定逻辑 5.1）。
 *
 * <p>文档 5.1「星球解锁判定」：火箭主人是否拥有对应游戏阶段。
 * 未解锁星球不显示在三维地图、着陆时直接坠毁（文档 7.1、15.8）。</p>
 *
 * <h2>取值顺序</h2>
 * <ol>
 *   <li>反射 {@code net.darkhax.gamestages.GameStageHelper.hasStage(player, stage)}（GameStages 官方 API）；</li>
 *   <li>失败（或返回 null）时回退到玩家 NBT：{@code player.getEntityData().getCompoundTag("GameStages")}；</li>
 *   <li>再失败就按「没有该阶段」处理。</li>
 * </ol>
 *
 * <p>{@code @Mod.EventBusSubscriber} 会自动把本类注册到 {@code MinecraftForge.EVENT_BUS}，
 * 因此静态的 {@link #onPlanetUnlock(CelestialEvent.PlanetUnlock)} 不需要手动注册。</p>
 */
@Mod.EventBusSubscriber(modid = Tags.MODID)
public final class GameStagesCompat {

    private GameStagesCompat() {}

    public static final String MODID = "gamestages";

    /** GameStages 官方 helper（1.12.2）。 */
    private static final String CLASS_GAME_STAGE_HELPER = "net.darkhax.gamestages.GameStageHelper";
    /** 少数版本/分支的备用路径。 */
    private static final String CLASS_GAME_STAGE_HELPER_ALT = "net.darkhax.gamestages.data.GameStageHelper";

    private static final String[] HELPER_CLASSES = {
            CLASS_GAME_STAGE_HELPER, CLASS_GAME_STAGE_HELPER_ALT
    };

    /** NBT 里存放游戏阶段的根键。 */
    private static final String NBT_ROOT = "GameStages";

    private static boolean loaded;

    /* =====================================================================
     *  阶段方法
     * ===================================================================== */

    public static void preInit() {
        loaded = isLoaded();
        if (!loaded) {
            InterstellarTravel.logger.info("[兼容层/GameStages] 未检测到 GameStages："
                    + "所有星球一律视为已解锁（文档十七：缺失时优雅降级）");
            return;
        }
        boolean helperFound = false;
        for (String className : HELPER_CLASSES) {
            if (ReflectHelper.findClass(className) != null) {
                helperFound = true;
                InterstellarTravel.logger.info("[兼容层/GameStages] 已检测到 {}", className);
            }
        }
        if (!helperFound) {
            InterstellarTravel.logger.warn("[兼容层/GameStages] GameStages 存在但没有找到 GameStageHelper，"
                    + "将只使用玩家 NBT 回退路径");
        }
    }

    /** 统计有多少星球需要游戏阶段解锁，便于整合包排查配置。 */
    public static void init() {
        if (!isLoaded()) {
            return;
        }
        int staged = 0;
        int unreachable = 0;
        for (ICelestialBody body : CelestialRegistry.INSTANCE.getAll()) {
            final String stage = body.getGameStage();
            if (stage == null || stage.isEmpty()) {
                continue;
            }
            staged++;
            if (com.interstellartravel.compat.galacticraft.GalacticraftPlanetLoader.STAGE_UNREACHABLE
                    .equals(stage)) {
                unreachable++;
            }
        }
        InterstellarTravel.logger.info("[兼容层/GameStages] 共 {} 个星球需要游戏阶段解锁（其中 {} 个被标记为不可到达）",
                Integer.valueOf(staged), Integer.valueOf(unreachable));
    }

    /* =====================================================================
     *  查询
     * ===================================================================== */

    /** GameStages 是否安装。 */
    public static boolean isLoaded() {
        try {
            return Loader.isModLoaded(MODID);
        } catch (Throwable t) {
            return false;
        }
    }

    /**
     * 玩家是否拥有某个游戏阶段（文档 5.1）。
     *
     * <p>{@code stage} 为空时返回 {@code false}；未装 GameStages 时也返回 {@code false}
     * ——「未装 GameStages 时全部已解锁」这条规则由 {@link #onPlanetUnlock} 负责，
     * 而不是在这里返回 true，避免被别处误用。</p>
     */
    public static boolean hasStage(EntityPlayer player, String stage) {
        if (player == null || stage == null || stage.isEmpty()) {
            return false;
        }
        // 1) 官方 API
        for (String className : HELPER_CLASSES) {
            final Class<?> helper = ReflectHelper.findClass(className);
            if (helper == null) {
                continue;
            }
            Object result = ReflectHelper.invokeStatic(helper, "hasStage",
                    new Class<?>[] { EntityPlayer.class, String.class },
                    new Object[] { player, stage });
            if (!(result instanceof Boolean)) {
                // 有些版本签名接收 Entity
                result = ReflectHelper.invokeStatic(helper, "hasStage",
                        new Class<?>[] { Entity.class, String.class },
                        new Object[] { player, stage });
            }
            if (result instanceof Boolean) {
                return ((Boolean) result).booleanValue();
            }
        }
        // 2) NBT 回退
        return hasStageFromNbt(player, stage);
    }

    /** 是否拥有其中任意一个阶段（文档 6.8：只看火箭主人的游戏阶段）。 */
    public static boolean hasAnyStage(EntityPlayer player, String... stages) {
        if (player == null || stages == null) {
            return false;
        }
        for (String stage : stages) {
            if (hasStage(player, stage)) {
                return true;
            }
        }
        return false;
    }

    /**
     * NBT 回退路径。
     *
     * <p>GameStages 会把阶段写进玩家的持久化数据，键名就是 {@code GameStages}。
     * 不同版本存在两种常见结构：</p>
     * <pre>
     *   {GameStages: {stage_name: 1b}}          // 同名复合标签
     *   {GameStages: {stages: ["a", "b"]}}      // 字符串列表
     * </pre>
     */
    private static boolean hasStageFromNbt(EntityPlayer player, String stage) {
        try {
            final NBTTagCompound data = player.getEntityData();
            if (data == null) {
                return false;
            }
            if (tagContains(data.getCompoundTag(NBT_ROOT), stage)) {
                return true;
            }
            final NBTTagCompound persisted = data.getCompoundTag(EntityPlayer.PERSISTED_NBT_TAG);
            if (persisted != null && !persisted.isEmpty()) {
                if (tagContains(persisted.getCompoundTag(NBT_ROOT), stage)) {
                    return true;
                }
                // 少数版本直接把阶段平铺在 PlayerPersisted 下
                if (tagContains(persisted, stage)) {
                    return true;
                }
            }
        } catch (Throwable t) {
            ReflectHelper.debug("读取 GameStages NBT 失败: " + t);
        }
        return false;
    }

    private static boolean tagContains(NBTTagCompound tag, String stage) {
        if (tag == null || tag.isEmpty()) {
            return false;
        }
        if (tag.hasKey(stage)) {
            final NBTBase value = tag.getTag(stage);
            if (value instanceof NBTTagByte) {
                return ((NBTTagByte) value).getByte() != 0;
            }
            if (value instanceof NBTTagInt) {
                return ((NBTTagInt) value).getInt() != 0;
            }
            if (value instanceof NBTTagString) {
                return stage.equals(((NBTTagString) value).getString());
            }
            // 键存在即视为拥有
            return true;
        }
        for (String listKey : new String[] { "stages", "Stages", "stage", "list" }) {
            if (!tag.hasKey(listKey, 9)) {
                continue;
            }
            final NBTTagList list = tag.getTagList(listKey, 8);
            for (int i = 0; i < list.tagCount(); i++) {
                if (stage.equals(list.getStringTagAt(i))) {
                    return true;
                }
            }
        }
        return false;
    }

    /* =====================================================================
     *  星球解锁（文档 5.1 / 7.1）
     * ===================================================================== */

    /**
     * 星球解锁判定。
     *
     * <ul>
     *   <li><b>未装 GameStages</b> → 把所有星球设为已解锁；</li>
     *   <li>装了 → 按 {@link ICelestialBody#getGameStage()} 判定：阶段为 {@code null} / 空
     *       表示无需解锁，直接解锁；否则用火箭主人的阶段判定；</li>
     *   <li>没有玩家上下文（控制台查询）时不擅自改动调用方给的初值。</li>
     * </ul>
     */
    @SubscribeEvent
    public static void onPlanetUnlock(CelestialEvent.PlanetUnlock event) {
        try {
            if (event == null) {
                return;
            }
            final ICelestialBody body = event.getBody();

            if (!isLoaded()) {
                // 文档十七：没有 GameStages 就没有「未解锁星球」这个概念
                event.setUnlocked(true);
                return;
            }

            final String stage = body == null ? null : body.getGameStage();
            if (stage == null || stage.isEmpty()) {
                event.setUnlocked(true);
                return;
            }

            final EntityPlayer player = event.getPlayer();
            if (player == null) {
                ReflectHelper.debug("缺少玩家上下文，保持星球解锁初值: " + body.getId() + " stage=" + stage);
                return;
            }
            final boolean unlocked = hasStage(player, stage);
            event.setUnlocked(unlocked);
            ReflectHelper.debug("星球解锁判定 " + body.getId() + " stage=" + stage + " -> " + unlocked);
        } catch (Throwable t) {
            // 事件处理器绝不抛异常
            InterstellarTravel.logger.warn("[兼容层/GameStages] 星球解锁判定失败", t);
        }
    }
}
