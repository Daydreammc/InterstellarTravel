package com.interstellartravel.config;

import com.interstellartravel.Tags;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.GuiScreen;
import net.minecraftforge.common.config.ConfigElement;
import net.minecraftforge.fml.client.config.GuiConfig;
import net.minecraftforge.fml.client.config.IConfigElement;
import net.minecraftforge.fml.client.event.ConfigChangedEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.relauncher.Side;

/** Forge 的配置页展示与文件一致的分组。物理参数在下次启动时统一生效。 */
@Mod.EventBusSubscriber(modid = Tags.MODID, value = Side.CLIENT)
public class GuiConfigScreen extends GuiConfig {
    public GuiConfigScreen(GuiScreen parent) {
        super(parent, categories(), Tags.MODID, false, true, Tags.MODNAME + " 配置");
    }

    private static List<IConfigElement> categories() {
        List<IConfigElement> result = new ArrayList<>();
        if (Config.configuration != null) {
            for (String name : Config.configuration.getCategoryNames()) {
                var group = Config.configuration.getCategory(name);
                if (!group.isChild() && !name.equals("general")) result.add(new ConfigElement(group));
            }
        }
        return result;
    }

    @SubscribeEvent
    public static void saveChanges(ConfigChangedEvent.OnConfigChangedEvent event) {
        if (Tags.MODID.equals(event.getModID()) && Config.configuration != null) {
            Config.configuration.save();
        }
    }
}
