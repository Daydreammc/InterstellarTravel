package com.interstellartravel.core.registry;

import com.interstellartravel.Tags;
import com.interstellartravel.tile.TileBaseController;
import com.interstellartravel.tile.TileController;
import com.interstellartravel.tile.TileGravityGenerator;
import com.interstellartravel.tile.TileHallThruster;
import com.interstellartravel.tile.TileOxygenLiquefier;
import com.interstellartravel.tile.TileOxygenVaporizer;
import com.interstellartravel.tile.TileRocketAssembler;
import com.interstellartravel.tile.TileRocketPartsAssembler;
import com.interstellartravel.tile.TileRocketUpgradeStation;
import com.interstellartravel.tile.TileRotationalThruster;
import com.interstellartravel.tile.TileSpaceStationCore;
import com.interstellartravel.tile.TileThruster;

import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fml.common.registry.GameRegistry;

/**
 * TileEntity 注册表（设定文档 9.1 ~ 9.13）。
 *
 * <p>每个 TileEntity 的注册名与对应方块的注册名一一对应，便于用注册名反查：
 * 例如方块 {@code interstellar_travel:controller_block} 对应
 * TileEntity {@code interstellar_travel:controller_block}。</p>
 *
 * <p>在 {@code FMLPreInitializationEvent} 中、方块注册之后调用。</p>
 */
public final class ModTileEntities {

    private ModTileEntities() {}

    /** 与 {@link ModBlocks#CONTROLLER_BLOCK} 对应，文档 9.1。 */
    public static final ResourceLocation CONTROLLER = id("controller_block");
    /** 文档 9.2。 */
    public static final ResourceLocation THRUSTER = id("thruster_block");
    /** 文档 9.3。 */
    public static final ResourceLocation ROTATIONAL_THRUSTER = id("rotational_thruster_block");
    /** 文档 9.4。 */
    public static final ResourceLocation HALL_THRUSTER = id("hall_thruster_block");
    /** 文档 9.5。 */
    public static final ResourceLocation GRAVITY_GENERATOR = id("gravity_generator");
    /** 文档 9.6。 */
    public static final ResourceLocation BASE_CONTROLLER = id("base_controller");
    /** 文档 9.7。 */
    public static final ResourceLocation ROCKET_PARTS_ASSEMBLER = id("rocket_parts_assembler");
    /** 文档 9.8。 */
    public static final ResourceLocation ROCKET_ASSEMBLER = id("rocket_assembler");
    /** 文档 9.9。 */
    public static final ResourceLocation OXYGEN_LIQUEFIER = id("oxygen_liquefier");
    /** 文档 9.10。 */
    public static final ResourceLocation OXYGEN_VAPORIZER = id("oxygen_vaporizer");
    /** 文档 9.11 / 五。 */
    public static final ResourceLocation SPACE_STATION_CORE = id("space_station_core");
    /** 文档 9.13。 */
    public static final ResourceLocation ROCKET_UPGRADE_STATION = id("rocket_upgrade_station");

    private static boolean registered;

    /** 在 preInit 中调用一次。 */
    public static void register() {
        if (registered) {
            return;
        }
        registered = true;

        GameRegistry.registerTileEntity(com.interstellartravel.tile.TileFuelTank.class, id("fuel_tank"));
        GameRegistry.registerTileEntity(TileController.class, CONTROLLER);
        GameRegistry.registerTileEntity(TileThruster.class, THRUSTER);
        GameRegistry.registerTileEntity(TileRotationalThruster.class, ROTATIONAL_THRUSTER);
        GameRegistry.registerTileEntity(TileHallThruster.class, HALL_THRUSTER);
        GameRegistry.registerTileEntity(TileGravityGenerator.class, GRAVITY_GENERATOR);
        GameRegistry.registerTileEntity(TileBaseController.class, BASE_CONTROLLER);
        GameRegistry.registerTileEntity(TileRocketPartsAssembler.class, ROCKET_PARTS_ASSEMBLER);
        GameRegistry.registerTileEntity(TileRocketAssembler.class, ROCKET_ASSEMBLER);
        GameRegistry.registerTileEntity(TileOxygenLiquefier.class, OXYGEN_LIQUEFIER);
        GameRegistry.registerTileEntity(TileOxygenVaporizer.class, OXYGEN_VAPORIZER);
        GameRegistry.registerTileEntity(TileSpaceStationCore.class, SPACE_STATION_CORE);
        GameRegistry.registerTileEntity(TileRocketUpgradeStation.class, ROCKET_UPGRADE_STATION);
    }

    /* ------------------------------------------------------------------ */

    private static ResourceLocation id(String path) {
        return new ResourceLocation(Tags.MODID, path);
    }
}
