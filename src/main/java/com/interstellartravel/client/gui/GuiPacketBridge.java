package com.interstellartravel.client.gui;

import net.minecraft.util.math.BlockPos;

/**
 * GUI → 网络包的转发口。
 *
 * <p>GUI 层不应该关心包长什么样，因此凡是「点按钮要把状态发给服务端」的地方都走这里；
 * 真正的包定义与发送在 {@code client.handler.KeyInputHandler} 里。</p>
 *
 * <p>本层与对端的约定：网络发送统一使用
 * {@code com.interstellartravel.network.PacketHandler.sendToServer(Object)}，
 * 本类把 {@code Object} 换成更可读的参数列表，方便 GUI 层调用。</p>
 */
public final class GuiPacketBridge {

    private GuiPacketBridge() {}

    /**
     * 11.1：飞船名称 + 可见性（文档 4.11，仅控制器 + 空间站核心同步）。
     *
     * @param pos      控制器坐标，服务端据此找到方块
     * @param name     新名称
     * @param isPublic true = 公开，false = 私有
     */
    public static void sendControllerSettings(BlockPos pos, String name, boolean isPublic) {
        com.interstellartravel.client.handler.KeyInputHandler.sendControllerSettings(
                pos, name, isPublic);
    }

    /**
     * 11.4：霍尔推进器的最大 RF 消耗（文档 4.4）。
     *
     * @param pos        霍尔推进器坐标
     * @param maxRfPerTick 每 tick 最大 RF 消耗；{@code <= 0} 表示无上限
     */
    public static void sendHallThrusterLimit(BlockPos pos, long maxRfPerTick) {
        com.interstellartravel.client.handler.KeyInputHandler.sendHallThrusterLimit(
                pos, maxRfPerTick);
    }

    /** 11.1：单次油门 / 停泊请求（文档 14）。 */
    public static void sendThrottle(BlockPos pos, int axis, double value) {
        com.interstellartravel.client.handler.KeyInputHandler.sendThrottle(pos, axis, value);
    }

    /** 11.8：飞船呼叫器按钮（传送到飞船 / 添加燃料 / 刷新）。 */
    public static void sendShipCallerAction(int action, String shipUuid) {
        com.interstellartravel.client.handler.KeyInputHandler.sendShipCallerAction(action, shipUuid);
    }

    /** 11.5：把自定义方块定义发给服务端创建（文档 9.12）。 */
    public static void sendCreateCustomBlock(String name, String registryName, double hardness,
                                             int luminance, String material, boolean transparent,
                                             String texture) {
        com.interstellartravel.client.handler.KeyInputHandler.sendCreateCustomBlock(
                name, registryName, hardness, luminance, material, transparent, texture);
    }

    public static void sendNavigate(String celestialBodyId) {
        com.interstellartravel.client.handler.KeyInputHandler.sendNavigate(celestialBodyId);
    }
    public static void openControllerPage(net.minecraft.util.math.BlockPos pos,boolean route) {
        com.interstellartravel.client.handler.KeyInputHandler.sendToServer(
                new com.interstellartravel.network.ClientPackets.ControllerPage(pos,route));
    }
}
