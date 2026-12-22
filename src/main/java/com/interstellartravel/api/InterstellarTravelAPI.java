package com.interstellartravel.api;

import com.interstellartravel.api.celestial.ICelestialBodyRegistry;
import com.interstellartravel.api.fuel.FuelRegistry;
import com.interstellartravel.api.rocket.RocketStatModifierRegistry;
import com.interstellartravel.api.rocket.RocketStat;
import com.interstellartravel.api.ship.IShipRegistry;
import com.interstellartravel.api.thruster.ThrusterTierRegistry;

/**
 * Interstellar Travel 的公开 API 入口。
 *
 * <h2>给其它模组开发者</h2>
 * <ul>
 *   <li>所有注册都必须在 {@code FMLPreInitializationEvent} 或更晚进行；</li>
 *   <li>当心：注册表在 {@code InterstellarTravel} 主类构造完成后才可用，请用
 *       {@code @Mod.EventHandler init(FMLInitializationEvent)} 之后的时机；</li>
 *   <li>如果只是「改数值」，优先用 {@link RocketStatModifierRegistry} 与
 *       {@code api.event} 下的事件，而不是直接改配置字段。</li>
 * </ul>
 *
 * <h2>典型扩展</h2>
 * <pre>{@code
 * // 1) 新增一种火箭强化属性（例如「防辐射涂层」）
 * RocketStat RADIATION_SHIELD = RocketStat.register("radiation_shield", 3,
 *         new double[] {0.0D, 0.25D, 0.5D, 0.8D}, "火箭防辐射");
 *
 * // 2) 新增推进器等级 T6
 * ThrusterTierRegistry.register(new SimpleThrusterTier("T6", 5, 32.0D, 8.0D, 0.0D, true));
 *
 * // 3) 给所有火箭额外增加 10% 推力
 * MinecraftForge.EVENT_BUS.register(MyThrustHandler.class);
 * }</pre>
 */
public final class InterstellarTravelAPI {

    private InterstellarTravelAPI() {}

    public static final String MODID = "interstellar_travel";
    public static final String VERSION = "0.2.0-alpha";

    /** API 兼容版本。破坏性改动时 +1。 */
    public static final int API_VERSION = 1;

    private static ICelestialBodyRegistry celestialRegistry;
    private static IShipRegistry shipRegistry;

    /* ------------------------------------------------------------------
     *  由模组本体在初始化时注入（其它模组请勿调用）
     * ------------------------------------------------------------------ */

    public static void setCelestialRegistry(ICelestialBodyRegistry registry) {
        celestialRegistry = registry;
    }

    public static void setShipRegistry(IShipRegistry registry) {
        shipRegistry = registry;
    }

    /* ------------------------------------------------------------------
     *  只读访问器
     * ------------------------------------------------------------------ */

    /** 天体注册表。 */
    public static ICelestialBodyRegistry celestial() {
        if (celestialRegistry == null) {
            throw new IllegalStateException(
                    "Interstellar Travel 尚未初始化完成，天体注册表不可用");
        }
        return celestialRegistry;
    }

    /** 飞船注册表。 */
    public static IShipRegistry ships() {
        if (shipRegistry == null) {
            throw new IllegalStateException(
                    "Interstellar Travel 尚未初始化完成，飞船注册表不可用");
        }
        return shipRegistry;
    }

    /** 推进器等级注册表。 */
    public static ThrusterTierRegistry thrusterTiers() {
        return ThrusterTierRegistry.INSTANCE;
    }

    /** 燃料注册表。 */
    public static FuelRegistry fuels() {
        return FuelRegistry.INSTANCE;
    }

    /** 火箭强化属性注册表。 */
    public static RocketStatModifierRegistry rocketStatModifiers() {
        return RocketStatModifierRegistry.INSTANCE;
    }

    /** 是否已经初始化完成。 */
    public static boolean isReady() {
        return celestialRegistry != null && shipRegistry != null;
    }
}
