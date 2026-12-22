package com.interstellartravel.core;

import com.interstellartravel.api.rocket.RocketStatModifierRegistry;

import net.minecraftforge.common.MinecraftForge;

/**
 * 事件总线的统一注册入口。
 *
 * <p>所有 {@code @SubscribeEvent} 监听器都从这里注册，避免出现
 * 「某个 handler 忘了注册」这类问题。</p>
 */
public final class EventBusRegistrar {

    private EventBusRegistrar() {}

    private static boolean registered;

    /** 通用（客户端 + 服务端）。 */
    public static void registerCommon() {
        if (registered) {
            return;
        }
        registered = true;

        MinecraftForge.EVENT_BUS.register(new CommonEventHandler());
        MinecraftForge.EVENT_BUS.register(com.interstellartravel.core.ship.ShipImpact.class);
        // 事件总线可用之后，强化属性的 modifier / 事件链才会真正生效
        RocketStatModifierRegistry.setEventsAvailable(true);
    }
}
