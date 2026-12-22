package com.interstellartravel.core.registry;

import com.interstellartravel.Tags;
import com.interstellartravel.block.BlockBaseController;
import com.interstellartravel.block.BlockController;
import com.interstellartravel.block.BlockGravityGenerator;
import com.interstellartravel.block.BlockHallThruster;
import com.interstellartravel.block.BlockOxygenLiquefier;
import com.interstellartravel.block.BlockOxygenVaporizer;
import com.interstellartravel.block.BlockRocketAssembler;
import com.interstellartravel.block.BlockRocketPartsAssembler;
import com.interstellartravel.block.BlockRocketUpgradeStation;
import com.interstellartravel.block.BlockRotationalThruster;
import com.interstellartravel.block.BlockSpaceStationCore;
import com.interstellartravel.block.BlockThruster;
import com.interstellartravel.block.custom.BlockCustomBlock;

import com.interstellartravel.item.ItemController;
import com.interstellartravel.item.ItemHallThruster;
import com.interstellartravel.item.ItemRotationalThruster;
import com.interstellartravel.item.ItemThruster;
import net.minecraft.block.Block;
import net.minecraft.item.Item;
import net.minecraftforge.event.RegistryEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fml.common.registry.ForgeRegistries;
import net.minecraftforge.fml.common.registry.GameRegistry;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * 方块注册表（设定文档 9.1 ~ 9.13）。
 *
 * <p>所有方块都注册为 {@code interstellar_travel:<注册名>}，并各自配套一个
 * {@link ItemBlock}。字段名是<b>对外契约</b>，其它模块（GUI / 配方 / 世界生成）
 * 会直接引用，因此不可重命名。</p>
 */
@Mod.EventBusSubscriber(modid = Tags.MODID)
public final class ModBlocks {

    private ModBlocks() {}

    /* =====================================================================
     *  方块实例
     * ===================================================================== */

    public static Block FUEL_TANK;
    public static Block CONTROLLER_BLOCK;
    public static Block THRUSTER_BLOCK;
    public static Block ROTATIONAL_THRUSTER_BLOCK;
    public static Block HALL_THRUSTER_BLOCK;
    public static Block GRAVITY_GENERATOR;
    public static Block BASE_CONTROLLER;
    public static Block ROCKET_PARTS_ASSEMBLER;
    public static Block ROCKET_ASSEMBLER;
    public static Block OXYGEN_LIQUEFIER;
    public static Block OXYGEN_VAPORIZER;
    public static Block SPACE_STATION_CORE;
    public static Block ROCKET_UPGRADE_STATION;

    /* =====================================================================
     *  注册
     * ===================================================================== */

    /** 在 {@code FMLPreInitializationEvent} 中调用一次。 */
    public static void register() {
        FUEL_TANK = registerBlock(new com.interstellartravel.block.BlockFuelTank());
        CONTROLLER_BLOCK = registerBlock(new BlockController());
        THRUSTER_BLOCK = registerBlock(new BlockThruster());
        ROTATIONAL_THRUSTER_BLOCK = registerBlock(new BlockRotationalThruster());
        HALL_THRUSTER_BLOCK = registerBlock(new BlockHallThruster());
        GRAVITY_GENERATOR = registerBlock(new BlockGravityGenerator());
        BASE_CONTROLLER = registerBlock(new BlockBaseController());
        ROCKET_PARTS_ASSEMBLER = registerBlock(new BlockRocketPartsAssembler());
        ROCKET_ASSEMBLER = registerBlock(new BlockRocketAssembler());
        OXYGEN_LIQUEFIER = registerBlock(new BlockOxygenLiquefier());
        OXYGEN_VAPORIZER = registerBlock(new BlockOxygenVaporizer());
        SPACE_STATION_CORE = registerBlock(new BlockSpaceStationCore());
        ROCKET_UPGRADE_STATION = registerBlock(new BlockRocketUpgradeStation());

        // 文档 9.12 / 11.5：把玩家在编辑器里创建过的自定义方块重新注册回来。
        // Minecraft 的方块注册表在 preInit 之后冻结，所以运行期「创建」只能落盘、
        // 下次启动时在这里生效。
        loadCustomBlocksFromDisk();
    }

    /**
     * 注册一个方块及其 {@link ItemBlock}。
     *
     * <p>方块自身已经在构造函数里 {@code setRegistryName}，因此这里不再重复设置；
     * 若没有设置则按方块类的名字回退。</p>
     *
     * <p><b>必须在注册表冻结之前调用</b>（即 {@code FMLPreInitializationEvent} 阶段）。</p>
     */
    public static Block registerBlock(Block block) {
        if (block == null) {
            return null;
        }
        if (block.getRegistryName() == null) {
            block.setRegistryName(Tags.MODID, block.getTranslationKey()
                    .replace("tile." + Tags.MODID + ".", ""));
        }
        if (block.getRegistryName() == null) {
            return null;
        }
        try {
            ForgeRegistries.BLOCKS.register(block);
        } catch (RuntimeException e) {
            logRegistrationFailure(block.getRegistryName(), e);
            return null;
        }
        registerItemBlock(block);
        return block;
    }

    /** 注册配套的 {@link ItemBlock}。 */
    static ItemBlock createItemBlock(Block block) {
        if (block instanceof BlockController) return new ItemController(block);
        if (block instanceof BlockThruster) return new ItemThruster(block);
        if (block instanceof BlockRotationalThruster) return new ItemRotationalThruster(block);
        if (block instanceof BlockHallThruster) return new ItemHallThruster(block);
        if (block instanceof BlockRocketAssembler) return new RocketAssemblerItemBlock(block);
        return new ModItemBlock(block);
    }

    // Old stacks keep their damage (T1–T5) and NBT without a second registered item.
    @SubscribeEvent
    public static void remapMachineItems(RegistryEvent.MissingMappings<Item> event) {
        for (var mapping : event.getMappings()) {
            if (!Tags.MODID.equals(mapping.key.getNamespace())) continue;
            Block block = switch (mapping.key.getPath()) {
                case "controller_item" -> CONTROLLER_BLOCK;
                case "thruster_item" -> THRUSTER_BLOCK;
                case "rotational_thruster_item" -> ROTATIONAL_THRUSTER_BLOCK;
                case "hall_thruster_item" -> HALL_THRUSTER_BLOCK;
                default -> null;
            };
            if (block != null && Item.getItemFromBlock(block) instanceof ItemBlock replacement)
                mapping.remap(replacement);
        }
    }

    public static void registerItemBlock(Block block) {
        if (block == null || block.getRegistryName() == null) {
            return;
        }
        final ItemBlock itemBlock = createItemBlock(block);
        itemBlock.setRegistryName(block.getRegistryName());
        itemBlock.setTranslationKey(block.getTranslationKey());
        itemBlock.setCreativeTab(creativeTab());
        try {
            ForgeRegistries.ITEMS.register(itemBlock);
        } catch (RuntimeException e) {
            logRegistrationFailure(block.getRegistryName(), e);
        }
    }

    /**
     * 运行期注册玩家自定义方块（设定文档 9.12 / 11.5）。
     *
     * <p>由方块编辑器 / 网络包调用。由于 Minecraft 的方块注册表在 preInit 之后就会冻结，
     * 运行期注册新方块需要服务端重启生效；注册表已冻结时本方法会记录日志并返回 null，
     * 而不是让游戏崩溃。</p>
     */
    public static BlockCustomBlock registerCustomBlock(BlockCustomBlock block) {
        if (block == null) {
            return null;
        }
        final Block registered = registerBlock(block);
        if (registered == null) {
            return null;
        }
        BlockCustomBlock.registerCustom(block);
        return block;
    }

    /**
     * 供方块编辑器 GUI（文档 11.5）经网络包调用的入口。
     *
     * <p>签名刻意保持「全是基本类型 + String」，因为 GUI 层的
     * {@code CreateCustomBlockPacket} 用反射调用它，这样双方都不会因为
     * 引用对方的类而产生编译期耦合。</p>
     *
     * <p><b>关于运行期注册</b>：1.12.2 的方块注册表在 {@code preInit} 之后就冻结了，
     * 玩家在游戏里「创建」的方块不可能立刻变成真正的 {@code Block}（会被原版拒绝）。
     * 因此这里的策略是：</p>
     * <ol>
     *   <li>把定义追加写入 {@code config/interstellar_travel_custom_blocks.json}；</li>
     *   <li>若当前仍在预注册阶段（preInit），立刻注册并返回方块；</li>
     *   <li>否则返回 {@code null}，由 GUI 提示「已保存，重启后生效」。</li>
     * </ol>
     *
     * @return 注册成功时返回方块，需要重启时返回 null
     */
    public static Block registerCustomBlock(String registryName, String displayName,
                                            double hardness, int luminance, String material,
                                            boolean transparent, String texture) {
        final String shortName = BlockCustomBlock.sanitize(
                registryName == null ? displayName : registryName);
        if (shortName.isEmpty()) {
            return null;
        }
        if (BlockCustomBlock.get(Tags.MODID + ":custom_" + shortName) != null) {
            return null; // 已存在
        }

        // 1) 落盘，保证重启后仍然在
        saveCustomBlockDefinition(shortName, displayName, hardness, luminance,
                material, transparent, texture);

        // 2) 尝试立刻注册
        final BlockCustomBlock block = BlockCustomBlock.create(shortName);
        block.setDisplayName(displayName == null ? shortName : displayName);
        block.setTexture(texture);
        block.setCustomProperties((float) hardness, luminance,
                BlockCustomBlock.MaterialKind.byId(material), transparent);
        return registerCustomBlock(block);
    }

    /* =====================================================================
     *  自定义方块定义的持久化（文档 9.12 / 11.5）
     * ===================================================================== */

    private static final String CUSTOM_BLOCK_FILE = "interstellar_travel_custom_blocks.json";

    private static java.io.File customBlockFile() {
        return com.interstellartravel.config.ConfigFiles.file("custom_blocks.json", CUSTOM_BLOCK_FILE);
    }

    public static synchronized void saveCustomBlockDefinition(String shortName, String displayName,
                                                               double hardness, int luminance,
                                                               String material, boolean transparent,
                                                               String texture) {
        final java.io.File file = customBlockFile();
        if (file == null) {
            return;
        }
        try {
            final com.google.gson.JsonArray array = readCustomBlockArray(file);
            final com.google.gson.JsonObject obj = new com.google.gson.JsonObject();
            obj.addProperty("name", shortName);
            obj.addProperty("displayName", displayName == null ? shortName : displayName);
            obj.addProperty("hardness", hardness);
            obj.addProperty("luminance", luminance);
            obj.addProperty("material", material == null ? "STONE" : material);
            obj.addProperty("transparent", transparent);
            obj.addProperty("texture", texture == null ? "" : texture);
            array.add(obj);

            if (!file.getParentFile().exists() && !file.getParentFile().mkdirs()) {
                return;
            }
            try (java.io.Writer writer = new java.io.OutputStreamWriter(
                    new java.io.FileOutputStream(file), java.nio.charset.StandardCharsets.UTF_8)) {
                new com.google.gson.GsonBuilder().setPrettyPrinting().create().toJson(array, writer);
            }
        } catch (Throwable t) {
            org.apache.logging.log4j.LogManager.getLogger(Tags.MODNAME)
                    .warn("保存自定义方块定义失败: {}", shortName, t);
        }
    }

    private static com.google.gson.JsonArray readCustomBlockArray(java.io.File file) {
        if (!file.exists()) {
            return new com.google.gson.JsonArray();
        }
        try (java.io.Reader reader = new java.io.InputStreamReader(
                new java.io.FileInputStream(file), java.nio.charset.StandardCharsets.UTF_8)) {
            final com.google.gson.JsonElement element =
                    new com.google.gson.JsonParser().parse(reader);
            if (element != null && element.isJsonArray()) {
                return element.getAsJsonArray();
            }
        } catch (Throwable ignored) {
            // 文件损坏时直接重建
        }
        return new com.google.gson.JsonArray();
    }

    /** 在 {@link #register()} 里调用：把磁盘上的自定义方块定义注册回来。 */
    public static void loadCustomBlocksFromDisk() {
        final java.io.File file = customBlockFile();
        if (file == null || !file.exists()) {
            return;
        }
        final com.google.gson.JsonArray array = readCustomBlockArray(file);
        for (com.google.gson.JsonElement element : array) {
            if (!element.isJsonObject()) {
                continue;
            }
            final com.google.gson.JsonObject obj = element.getAsJsonObject();
            try {
                final String shortName = obj.get("name").getAsString();
                final BlockCustomBlock block = BlockCustomBlock.create(shortName);
                block.setDisplayName(obj.has("displayName")
                        ? obj.get("displayName").getAsString() : shortName);
                block.setTexture(obj.has("texture") ? obj.get("texture").getAsString() : "");
                block.setCustomProperties(
                        (float) obj.get("hardness").getAsDouble(),
                        obj.get("luminance").getAsInt(),
                        BlockCustomBlock.MaterialKind.byId(
                                obj.has("material") ? obj.get("material").getAsString() : "STONE"),
                        obj.has("transparent") && obj.get("transparent").getAsBoolean());
                registerCustomBlock(block);
            } catch (Throwable t) {
                org.apache.logging.log4j.LogManager.getLogger(Tags.MODNAME)
                        .warn("读取自定义方块定义失败，已跳过一条", t);
            }
        }
    }

    private static void logRegistrationFailure(ResourceLocation name, RuntimeException e) {
        org.apache.logging.log4j.LogManager.getLogger(Tags.MODNAME).error(
                "方块 / 物品 {} 注册失败（注册表可能已冻结，运行期新建的自定义方块需重启生效）",
                name, e);
    }

    /** 按注册名查找一个已注册方块（含自定义方块）。 */
    public static Block getBlock(String registryName) {
        final Block block = Block.REGISTRY.getObject(new ResourceLocation(
                registryName.contains(":") ? registryName : Tags.MODID + ":" + registryName));
        return block;
    }

    /* =====================================================================
     *  创造模式标签
     * ===================================================================== */

    /**
     * 方块使用的创造模式标签。
     *
     * <p>优先使用物品组提供的 {@code ModCreativeTabs.INSTANCE}（如果已经写好）；
     * 否则回落到原版「杂项」，保证 preInit 阶段永远不为 null。</p>
     */
    public static CreativeTabs creativeTab() {
        final CreativeTabs fromItems = ModCreativeTabsLookup.find();
        return fromItems == null ? CreativeTabs.MISC : fromItems;
    }

    /** 别名，便于 {@code BlockMachineBase} 等早期代码调用。 */
    public static CreativeTabs machineTab() {
        return creativeTab();
    }

    /* =====================================================================
     *  模型（仅客户端）
     * ===================================================================== */

    /**
     * 注册全部方块物品模型。
     *
     * <p><b>只能在客户端调用</b>（由 {@code ClientProxy} 在
     * {@code FMLInitializationEvent} 或更晚的时机调用）。服务端调用会抛异常。</p>
     */
    @SideOnly(Side.CLIENT)
    public static void registerModels() {
        registerModel(FUEL_TANK, 0, "fuel_tank");
        registerModel(CONTROLLER_BLOCK, 0, "controller_block");
        // 普通推进器：T1~T5 共 5 个变体（文档 9.2）
        for (int tier = 0; tier < BlockThruster.TIER_COUNT; tier++) {
            registerModel(THRUSTER_BLOCK, tier, "thruster_" + (tier + 1));
        }
        registerModel(ROTATIONAL_THRUSTER_BLOCK, 0, "rotational_thruster_block");
        registerModel(HALL_THRUSTER_BLOCK, 0, "hall_thruster_block");
        registerModel(GRAVITY_GENERATOR, 0, "gravity_generator");
        registerModel(BASE_CONTROLLER, 0, "base_controller");
        registerModel(ROCKET_PARTS_ASSEMBLER, 0, "rocket_parts_assembler");
        registerModel(ROCKET_ASSEMBLER, 0, "rocket_assembler");
        registerModel(OXYGEN_LIQUEFIER, 0, "oxygen_liquefier");
        registerModel(OXYGEN_VAPORIZER, 0, "oxygen_vaporizer");
        registerModel(SPACE_STATION_CORE, 0, "space_station_core");
        registerModel(ROCKET_UPGRADE_STATION, 0, "rocket_upgrade_station");

        // 运行期创建的自定义方块
        for (BlockCustomBlock custom : BlockCustomBlock.getAll()) {
            if (custom.getRegistryName() != null) {
                String texture=custom.getTexture();
                if (!java.util.Set.of("controller_block","thruster_block","space_station_core").contains(texture))
                    texture="custom_default";
                final var variant=new net.minecraft.client.renderer.block.model.ModelResourceLocation(
                        Tags.MODID+":custom_block",texture);
                net.minecraftforge.client.model.ModelLoader.setCustomStateMapper(custom,
                        new net.minecraft.client.renderer.block.statemap.StateMapperBase() {
                            @Override protected net.minecraft.client.renderer.block.model.ModelResourceLocation
                            getModelResourceLocation(net.minecraft.block.state.IBlockState state) { return variant; }
                        });
                net.minecraftforge.client.model.ModelLoader.setCustomModelResourceLocation(
                        net.minecraft.item.Item.getItemFromBlock(custom),0,variant);
            }
        }
    }

    @SideOnly(Side.CLIENT)
    private static void registerModel(Block block, int meta, String id) {
        if (block == null) {
            return;
        }
        com.interstellartravel.InterstellarTravel.proxy.registerBlockRenderer(block, meta, id);
    }

    /* =====================================================================
     *  ItemBlock
     * ===================================================================== */

    /**
     * 方块对应的物品。
     *
     * <p>基类沿用 {@link ItemBlock} 的默认行为即可（mete 变体由各自方块的
     * {@code getSubBlocks} 输出）；这里显式子类化是为了以后需要覆写
     * {@code getTranslationKey} / tooltip 时有单一落点。</p>
     */
    private static final class RocketAssemblerItemBlock extends ModItemBlock {
        RocketAssemblerItemBlock(Block block) { super(block); }

        @Override
        public boolean placeBlockAt(ItemStack stack, net.minecraft.entity.player.EntityPlayer player,
                net.minecraft.world.World world, net.minecraft.util.math.BlockPos pos,
                net.minecraft.util.EnumFacing side, float x, float y, float z,
                net.minecraft.block.state.IBlockState state) {
            if (!getBlock().canPlaceBlockAt(world, pos)) return false;
            for (int i = 1; i <= 2; i++) {
                net.minecraft.util.math.BlockPos part = pos.up(i);
                if (!world.isBlockModifiable(player, part) || !player.canPlayerEdit(part, side, stack)) return false;
            }
            return super.placeBlockAt(stack, player, world, pos, side, x, y, z, state);
        }
    }

    public static class ModItemBlock extends ItemBlock {

        public ModItemBlock(Block block) {
            super(block);
            setHasSubtypes(true);
            setMaxDamage(0);
        }

        @Override
        public int getMetadata(int damage) {
            return damage;
        }

        @Override
        public String getTranslationKey(ItemStack stack) {
            final Block block = getBlock();
            if (block instanceof BlockThruster) {
                return "tile." + Tags.MODID + ".thruster_block." + (stack.getMetadata() + 1);
            }
            return "tile." + Tags.MODID + "." + stripNamespace(block.getRegistryName());
        }

        private static String stripNamespace(ResourceLocation name) {
            return name == null ? "unknown" : name.getPath();
        }
    }

    /* =====================================================================
     *  物品组的可选桥接
     * ===================================================================== */

    /**
     * 反射查找物品组可能提供的创造模式标签。
     *
     * <p>用反射而不是直接 import，是因为物品组由并行开发，preInit 阶段
     * 该类可能还不存在；找不到时安静回落到原版标签。</p>
     */
    private static final class ModCreativeTabsLookup {

        private static boolean attempted;
        private static CreativeTabs cached;

        static CreativeTabs find() {
            if (!attempted) {
                attempted = true;
                cached = resolve();
            }
            return cached;
        }

        private static CreativeTabs resolve() {
            final String[] candidates = {
                    "com.interstellartravel.item.ModCreativeTabs",
                    "com.interstellartravel.core.registry.ModCreativeTabs"
            };
            for (String candidate : candidates) {
                try {
                    final Class<?> clazz = Class.forName(candidate);
                    final java.lang.reflect.Field field = clazz.getField("INSTANCE");
                    final Object value = field.get(null);
                    if (value instanceof CreativeTabs) {
                        return (CreativeTabs) value;
                    }
                } catch (Throwable ignored) {
                    // 物品组尚未提供，继续尝试下一个候选
                }
            }
            return null;
        }
    }
}
