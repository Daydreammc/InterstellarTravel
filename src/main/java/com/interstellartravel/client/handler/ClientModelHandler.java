package com.interstellartravel.client.handler;

import com.interstellartravel.Tags;
import com.interstellartravel.client.ModGuiUtil;
import com.interstellartravel.client.render.SkyBoxRenderer;

import net.minecraftforge.client.event.ModelRegistryEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.relauncher.Side;

/**
 * 客户端模型注册（{@code ModelRegistryEvent}）。
 *
 * <p><b>必须</b>带 {@code @Mod.EventBusSubscriber(modid = Tags.MODID, value = Side.CLIENT)}：
 * FML 会在客户端自动把它挂到 {@code MinecraftForge.EVENT_BUS} 上，
 * 因此 {@code ClientProxy} 里不需要再手动注册。</p>
 *
 * <p>事件里只做转发：真正把 {@code ModelResourceLocation} 塞进
 * {@code ModelLoader} 的活儿由对端的
 * {@code ModBlocks.registerModels()} 与 {@code ModItems.registerModels()} 完成
 * （它们的内部实现调用 {@code proxy.registerBlockRenderer/registerItemRenderer}）。</p>
 *
 * <p>天体渲染表（文档 13.1）由 {@code ClientProxy.preInit} 里的
 * {@code RenderCelestialBodies.register()} 采集，这里不重复采集。</p>
 */
@Mod.EventBusSubscriber(modid = Tags.MODID, value = Side.CLIENT)
public final class ClientModelHandler {

    private ClientModelHandler() {}

    @SubscribeEvent
    public static void onModelRegistry(ModelRegistryEvent event) {
        // 方块模型
        com.interstellartravel.core.registry.ModBlocks.registerModels();
        // 物品模型
        com.interstellartravel.core.registry.ModItems.registerModels();
    }

    /* ------------------------------------------------------------------ */

    /** 当前是否处于「有天空盒的维度」（文档 8.4 / 8.5）。 */
    public static boolean inSkyBoxDimension() {
        return SkyBoxRenderer.hasSkyBox();
    }

    /** 判断一个方块是不是本模组的某个方块（按注册名）。 */
    public static boolean isModBlock(net.minecraft.block.Block block, String path) {
        return ModGuiUtil.isBlock(block, path);
    }
}
