package com.interstellartravel.proxy;

import com.interstellartravel.InterstellarTravel;

import net.minecraftforge.fml.common.event.FMLInitializationEvent;
import net.minecraftforge.fml.common.event.FMLPostInitializationEvent;
import net.minecraftforge.fml.common.event.FMLPreInitializationEvent;

/**
 * 服务端 / 通用代理。客户端独有逻辑见 {@link ClientProxy}。
 */
public class CommonProxy {

    public void preInit(FMLPreInitializationEvent event) {
        // 服务端不需要注册模型 / GUI
    }

    public void init(FMLInitializationEvent event) {
        // 事件监听器在这里注册（客户端会覆写并追加客户端专用监听器）
        com.interstellartravel.core.EventBusRegistrar.registerCommon();

        // GUI 分发（handler 本身是通用类，只有返回界面对象的方法在客户端执行）
        net.minecraftforge.fml.common.network.NetworkRegistry.INSTANCE.registerGuiHandler(
                com.interstellartravel.InterstellarTravel.instance,
                new com.interstellartravel.client.gui.ModGuiHandler());
    }

    public void postInit(FMLPostInitializationEvent event) {
        // 留空给子类
    }

    /* ------------------------------------------------------------------
     *  客户端专用（服务端为空实现，调用是安全的）
     * ------------------------------------------------------------------ */

    public void registerItemRenderer(net.minecraft.item.Item item, int meta, String id) {
        // 仅客户端
    }

    public void registerBlockRenderer(net.minecraft.block.Block block, int meta, String id) {
        // 仅客户端
    }

    /** 让客户端打开一个 GUI（服务端调用会被忽略）。 */
    public void openGui(int guiId, net.minecraft.entity.player.EntityPlayer player,
                        net.minecraft.util.math.BlockPos pos) {
        // 仅客户端
    }

    protected static void debug(String message) {
        if (InterstellarTravel.logger != null) {
            InterstellarTravel.logger.debug(message);
        }
    }
    public void shellSync(com.interstellartravel.ShellMaterials.Sync msg) {}
}