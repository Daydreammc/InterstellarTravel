package com.interstellartravel.core;

import com.interstellartravel.InterstellarTravel;
import com.interstellartravel.core.celestial.CelestialRegistry;
import com.interstellartravel.core.ship.ShipRegistry;
import com.interstellartravel.network.PacketCelestialSync;
import com.interstellartravel.network.PacketHandler;
import com.interstellartravel.world.ModDimensions;
import com.interstellartravel.world.StationManager;

import net.minecraft.world.WorldServer;

import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;

/**
 * 通用事件监听（服务端权威逻辑）。
 *
 * <p>扩展方式：想加自己的监听器，直接在本类里加一个 {@code @SubscribeEvent} 方法，
 * 或者用 {@code MinecraftForge.EVENT_BUS.register(...)} 注册自己的对象。
 * 其它模组请勿直接改本类，改为注册自己的监听器即可。</p>
 */
public class CommonEventHandler {

    /** 世界 tick 计数，用于节流昂贵的天体计算。 */
    private int tickCounter;

    @SubscribeEvent
    public void onLogin(net.minecraftforge.fml.common.gameevent.PlayerEvent.PlayerLoggedInEvent event) {
        if (event.player instanceof net.minecraft.entity.player.EntityPlayerMP player) {
            PacketHandler.sendToPlayer(PacketCelestialSync.ofVisible(player), player);
        }
    }

    @SubscribeEvent
    public void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        tickCounter++;

        // 天体轨道：文档 12.2「更新频率：每 tick」
        CelestialRegistry.INSTANCE.tickOrbits();

        // 飞船物理：文档 11.1「每 tick」
        ShipRegistry.INSTANCE.tickAll();
    }

    @SubscribeEvent
    public void onPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        if (event.player.world.isRemote) {
            return;
        }
        if (tickCounter % 2 != 0) {
            return;
        }
        try {
            com.interstellartravel.world.StarDimensionHandler.tickPlayer(event.player);
        } catch (Throwable t) {
            InterstellarTravel.logger.error("恒星维度伤害处理失败", t);
        }
    }

    @SubscribeEvent
    public void onWorldTick(TickEvent.WorldTickEvent event) {
        if (event.phase != TickEvent.Phase.END || event.world.isRemote) {
            return;
        }
        StationManager.tickWorld(event.world);
        if (event.world instanceof WorldServer station && !station.playerEntities.isEmpty()
                && station.getTotalWorldTime()
                        % PacketCelestialSync.STATION_SYNC_INTERVAL == 0
                && ModDimensions.isStationWorld(station)) {
            var packet = PacketCelestialSync.forStation(station);
            if (packet != null) {
                PacketHandler.sendToDimension(packet, station.provider.getDimension());
            }
        }
    }
}
