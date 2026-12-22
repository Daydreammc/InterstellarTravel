package com.interstellartravel;

import org.apache.logging.log4j.Logger;

import com.interstellartravel.api.InterstellarTravelAPI;
import com.interstellartravel.api.rocket.RocketStatModifierRegistry;
import com.interstellartravel.compat.CompatManager;
import com.interstellartravel.config.Config;
import com.interstellartravel.core.celestial.CelestialRegistry;
import com.interstellartravel.core.registry.ModBlocks;
import com.interstellartravel.core.registry.ModCapabilities;
import com.interstellartravel.core.registry.ModItems;
import com.interstellartravel.core.registry.ModRecipes;
import com.interstellartravel.core.registry.ModTileEntities;
import com.interstellartravel.core.ship.ShipRegistry;
import com.interstellartravel.network.PacketHandler;
import com.interstellartravel.proxy.CommonProxy;
import com.interstellartravel.world.ModDimensions;

import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.SidedProxy;
import net.minecraftforge.fml.common.event.FMLInitializationEvent;
import net.minecraftforge.fml.common.event.FMLPostInitializationEvent;
import net.minecraftforge.fml.common.event.FMLPreInitializationEvent;
import net.minecraftforge.fml.common.event.FMLServerStartingEvent;
import net.minecraftforge.fml.common.event.FMLServerStoppingEvent;

/**
 * Interstellar Travel 主类。
 *
 * <p>加载顺序（很重要，其它模组注册 API 内容请放在 {@code FMLInitializationEvent} 之后）：</p>
 * <pre>
 * preInit : 配置 -> 方块 / 物品 / TileEntity -> 能力 -> 网络 -> 维度 -> 天体注册 -> 兼容层
 * init    : 兼容层 init -> 配方 -> 事件总线
 * postInit: 兼容层 postInit -> 冻结注册表
 * </pre>
 */
@Mod(
        modid = Tags.MODID,
        name = Tags.MODNAME,
        version = Tags.VERSION,
        acceptedMinecraftVersions = "[1.12.2]",
        dependencies = Tags.DEPENDENCIES,
        guiFactory = "com.interstellartravel.config.ConfigGuiFactory"
)
public class InterstellarTravel {

    @Mod.Instance(Tags.MODID)
    public static InterstellarTravel instance;

    @SidedProxy(clientSide = Tags.CLIENT_PROXY, serverSide = Tags.SERVER_PROXY)
    public static CommonProxy proxy;

    public static Logger logger;

    /* =====================================================================
     *  preInit
     * ===================================================================== */

    @Mod.EventHandler
    public void preInit(FMLPreInitializationEvent event) {
        logger = event.getModLog();
        logger.info("Interstellar Travel {} 正在启动……", Tags.VERSION);

        // 1. 配置（必须在任何物理常量被使用之前）
        Config.load(com.interstellartravel.config.ConfigFiles.file("interstellartravel.cfg", event.getSuggestedConfigurationFile().getName()));

        // 2. 注册表
        ModBlocks.register();
        com.interstellartravel.core.registry.BlockMassDefaults.register();
        ModItems.register();
        ModTileEntities.register();
        ModCapabilities.register();

        // 3. 网络
        PacketHandler.init();
        com.interstellartravel.network.ClientPackets.registerPackets();
        ShellMaterials.init();

        // 4. 维度（恒星维度等；太空 / 空间站维度来自星系）
        ModDimensions.register();
        // 文档 18.1：恒星维度的熔岩拱门
        com.interstellartravel.world.gen.LavaArchGenerator.register();
        net.minecraftforge.common.MinecraftForge.EVENT_BUS.register(com.interstellartravel.world.gen.PlanetTerrain.class);

        // 5. 天体数据：先加载内置的星系星球，再开放给其它模组注册
        CelestialRegistry.INSTANCE.init();
        InterstellarTravelAPI.setCelestialRegistry(CelestialRegistry.INSTANCE);
        InterstellarTravelAPI.setShipRegistry(ShipRegistry.INSTANCE);

        // 6. 兼容层（GameStages / Mekanism / CraftTweaker ...）
        net.minecraftforge.fml.common.registry.EntityRegistry.registerModEntity(
                new net.minecraft.util.ResourceLocation(Tags.MODID, "rocket"),
                com.interstellartravel.entity.EntityRocket.class, "rocket", 1, this, 256, 1, true);
        CompatManager.preInit();
        net.minecraftforge.common.MinecraftForge.EVENT_BUS.register(com.interstellartravel.world.GravityGeneratorHandler.class);
        net.minecraftforge.common.MinecraftForge.EVENT_BUS.register(new com.interstellartravel.compat.galacticraft.StationFlight());
        net.minecraftforge.common.MinecraftForge.EVENT_BUS.register(new com.interstellartravel.compat.galacticraft.OrbitalLanding());

        proxy.preInit(event);
    }

    /* =====================================================================
     *  init
     * ===================================================================== */

    @Mod.EventHandler
    public void init(FMLInitializationEvent event) {
        CompatManager.init();
        ModRecipes.register();
        RocketStatModifierRegistry.setEventsAvailable(true);
        proxy.init(event);
    }

    /* =====================================================================
     *  postInit
     * ===================================================================== */

    @Mod.EventHandler
    public void postInit(FMLPostInitializationEvent event) {
        CompatManager.postInit();
        com.interstellartravel.config.RecipeMass.rebuild();
        // 兼容层注册完天体之后，再通知一遍，便于第三方做二次加工
        com.interstellartravel.core.celestial.StarSystemStore.load();
        CelestialRegistry.INSTANCE.firePostRegistration();
        proxy.postInit(event);
        logger.info("Interstellar Travel 启动完成，已注册天体 {} 个",
                CelestialRegistry.INSTANCE.getAll().size());
    }

    /* =====================================================================
     *  服务端生命周期
     * ===================================================================== */

    @Mod.EventHandler
    public void onServerStarting(FMLServerStartingEvent event) {
        event.registerServerCommand(new FlightCommand());
        event.registerServerCommand(new ShellMaterials());
        ShipRegistry.INSTANCE.loadFromWorld(event.getServer());
    }

    @Mod.EventHandler
    public void onServerStopping(FMLServerStoppingEvent event) {
        ShipRegistry.INSTANCE.saveToWorld();
    }
}
