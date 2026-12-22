package com.interstellartravel.proxy;

import com.interstellartravel.InterstellarTravel;
import com.interstellartravel.Tags;
import com.interstellartravel.client.handler.ClientEventHandler;
import com.interstellartravel.client.handler.KeyBindings;
import com.interstellartravel.client.render.RenderRocket;

import net.minecraft.block.Block;
import net.minecraft.client.renderer.block.model.ModelResourceLocation;
import net.minecraft.item.Item;
import net.minecraftforge.client.model.ModelLoader;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.client.registry.RenderingRegistry;
import net.minecraftforge.fml.common.event.FMLInitializationEvent;
import net.minecraftforge.fml.common.event.FMLPostInitializationEvent;
import net.minecraftforge.fml.common.event.FMLPreInitializationEvent;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * 客户端代理：模型、按键、实体渲染、天空盒、标题界面按钮。
 */
@SideOnly(Side.CLIENT)
public class ClientProxy extends CommonProxy {

    @Override
    public void preInit(FMLPreInitializationEvent event) {
        super.preInit(event);
        KeyBindings.register();
        RenderingRegistry.registerEntityRenderingHandler(
                com.interstellartravel.entity.EntityRocket.class, RenderRocket::new);
    }

    @Override
    public void init(FMLInitializationEvent event) {
        super.init(event);
        net.minecraft.client.Minecraft.getMinecraft().getItemColors().registerItemColorHandler(
            (stack,layer)->stack.getMetadata()==1 && layer==0
                ? com.interstellartravel.ShellMaterials.color(com.interstellartravel.ShellMaterials.shell(stack)) : -1,
            com.interstellartravel.core.registry.ModItems.ROCKET_PART);
        MinecraftForge.EVENT_BUS.register(new ClientEventHandler());
        MinecraftForge.EVENT_BUS.register(new com.interstellartravel.client.handler.TitleScreenHandler());
    }

    @Override
    public void postInit(FMLPostInitializationEvent event) {
        super.postInit(event);
        InterstellarTravel.logger.debug("客户端初始化完成");
    }

    @Override
    public void registerItemRenderer(Item item, int meta, String id) {
        ModelLoader.setCustomModelResourceLocation(
                item, meta, new ModelResourceLocation(Tags.MODID + ":" + id, "inventory"));
    }

    @Override
    public void registerBlockRenderer(Block block, int meta, String id) {
        ModelLoader.setCustomModelResourceLocation(
                Item.getItemFromBlock(block), meta,
                new ModelResourceLocation(Tags.MODID + ":" + id, "inventory"));
    }

    @Override
    public void openGui(int guiId, net.minecraft.entity.player.EntityPlayer player,
                        net.minecraft.util.math.BlockPos pos) {
        player.openGui(InterstellarTravel.instance, guiId,
                player.world, pos.getX(), pos.getY(), pos.getZ());
    }
    @Override
    public void shellSync(com.interstellartravel.ShellMaterials.Sync msg) {
        net.minecraft.client.Minecraft game=net.minecraft.client.Minecraft.getMinecraft();
        game.addScheduledTask(()->{
            var colors=com.interstellartravel.ShellMaterials.colors;
            colors.clear();
            for(String key:msg.entries.getKeySet())colors.put(key,msg.entries.getInteger(key));
            if(!msg.editor.isEmpty())game.displayGuiScreen(new com.interstellartravel.client.gui.ShellPalette(msg.editor));
        });
    }
}