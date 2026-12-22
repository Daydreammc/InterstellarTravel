package com.interstellartravel.block.custom;

import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

import com.interstellartravel.Tags;

import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.block.state.IBlockState;
import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.util.EnumBlockRenderType;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.IBlockAccess;

/**
 * 玩家自定义方块（设定文档 9.12 / 11.5 方块编辑器 GUI）。
 *
 * <p>注册名形如 {@code interstellar_travel:custom_<名称>}。</p>
 *
 * <p>字段与文档 11.5 的编辑器界面一一对应：</p>
 * <ul>
 *   <li>硬度（0.1 ~ 50）</li>
 *   <li>亮度（0 ~ 15）</li>
 *   <li>材质（{@link MaterialKind} 下拉框）</li>
 *   <li>是否透明</li>
 * </ul>
 *
 * <p>创建流程（由方块编辑器 GUI / 网络包驱动）：</p>
 * <pre>{@code
 * BlockCustomBlock block = BlockCustomBlock.create("alien_rock");
 * block.setCustomProperties(2.0F, 0, MaterialKind.STONE, false);
 * BlockCustomBlock.registerCustom(block);   // GameRegistry 注册 + 记录到本表
 * }</pre>
 */
public class BlockCustomBlock extends Block {

    /** 硬度取值范围（文档 11.5：0.1 - 50）。 */
    public static final float MIN_HARDNESS = 0.1F;
    public static final float MAX_HARDNESS = 50.0F;

    /** 亮度取值范围（文档 11.5：0 - 15）。 */
    public static final int MIN_LIGHT = 0;
    public static final int MAX_LIGHT = 15;

    /** 全部已创建的自定义方块（注册名 -> 方块）。 */
    private static final Map<String, BlockCustomBlock> REGISTRY =
            new LinkedHashMap<String, BlockCustomBlock>();

    /* =====================================================================
     *  材质枚举（对应编辑器 GUI 的「材质」下拉框）
     * ===================================================================== */

    /**
     * 编辑器可选的方块材质。
     *
     * <p>文档 11.5 只给出「STONE」一项作为示例，这里补齐一组常见材质。</p>
     */
    public enum MaterialKind {
        STONE(Material.ROCK, "stone"),
        DIRT(Material.GROUND, "dirt"),
        WOOD(Material.WOOD, "wood"),
        GLASS(Material.GLASS, "glass"),
        METAL(Material.IRON, "metal"),
        CLOTH(Material.CLOTH, "cloth"),
        SAND(Material.SAND, "sand"),
        PLANT(Material.PLANTS, "plant"),
        ICE(Material.ICE, "ice"),
        /** 【推导参数】文档未定义「空气」材质，供编辑器做「可穿透」方块用。 */
        AIR(Material.AIR, "air");

        private final Material material;
        private final String id;

        MaterialKind(Material material, String id) {
            this.material = material;
            this.id = id;
        }

        public Material getMaterial() {
            return material;
        }

        public String getId() {
            return id;
        }

        /** 由 id 反查；找不到返回 {@link #STONE}。 */
        public static MaterialKind byId(String id) {
            if (id != null) {
                for (MaterialKind kind : values()) {
                    if (kind.id.equalsIgnoreCase(id)) {
                        return kind;
                    }
                }
            }
            return STONE;
        }
    }

    /* =====================================================================
     *  字段
     * ===================================================================== */

    /** 编辑器中填写的显示名。 */
    private String displayName = "";

    /** 编辑器中的注册名（不含 {@code custom_} 前缀与命名空间）。 */
    private String customName = "";

    private float customHardness = 2.0F;
    private int customLight = 0;
    private MaterialKind materialKind = MaterialKind.STONE;
    private boolean transparent = false;
    /** 自定义纹理路径（只做记录，见 {@link #setTexture(String)}）。 */
    private String texture = "";

    /**
     * 用给定材质构造；注册名请调用 {@link #setRegistryName(ResourceLocation)} 或
     * 使用 {@link #create(String)}。
     */
    public BlockCustomBlock(Material material) {
        super(material == null ? Material.ROCK : material);
        setHardness(customHardness);
        setCreativeTab(CreativeTabs.BUILDING_BLOCKS);
    }

    /* =====================================================================
     *  工厂 / 注册
     * ===================================================================== */

    /** 按名称构造一个尚未注册的自定义方块（默认 STONE 材质）。 */
    public static BlockCustomBlock create(String name) {
        final BlockCustomBlock block = new BlockCustomBlock(Material.ROCK);
        block.customName = sanitize(name);
        block.displayName = name == null ? "" : name;
        block.setRegistryName(Tags.MODID, "custom_" + block.customName);
        block.setTranslationKey(Tags.MODID + ".custom." + block.customName);
        return block;
    }

    /**
     * 把方块登记进静态表（真正的 {@code GameRegistry} 注册由
     * {@link com.interstellartravel.core.registry.ModBlocks#registerCustomBlock(BlockCustomBlock)}
     * 完成，因为运行期注册必须经过统一入口）。
     */
    public static void registerCustom(BlockCustomBlock block) {
        if (block == null || block.getRegistryName() == null) {
            return;
        }
        REGISTRY.put(block.getRegistryName().toString(), block);
    }

    public static BlockCustomBlock get(String registryName) {
        return REGISTRY.get(registryName);
    }

    public static Collection<BlockCustomBlock> getAll() {
        return Collections.unmodifiableCollection(REGISTRY.values());
    }

    public static void clear() {
        REGISTRY.clear();
    }

    /* =====================================================================
     *  自定义属性（文档 11.5）
     * ===================================================================== */

    /**
     * 一次性设置全部自定义属性。
     *
     * @param hardness    硬度，夹到 [{@link #MIN_HARDNESS}, {@link #MAX_HARDNESS}]
     * @param light       亮度，夹到 [{@link #MIN_LIGHT}, {@link #MAX_LIGHT}]
     * @param material    材质枚举
     * @param transparent 是否透明
     */
    public void setCustomProperties(float hardness, int light, MaterialKind material,
                                    boolean transparent) {
        this.customHardness = clampHardness(hardness);
        this.customLight = clampLight(light);
        this.materialKind = material == null ? MaterialKind.STONE : material;

        // 亮度 / 硬度 / 材质落地到原版 Block 的对应 setter
        setHardness(this.customHardness);
        setResistance(Math.max(0.0F, this.customHardness * 3.0F));
        setLightLevel(this.customLight / 15.0F);
        setSoundType(soundTypeOf(this.materialKind));

        // 透明只在「真 -> 假」或「假 -> 真」切换时需要重设渲染相关开关；
        // 这里统一按当前值设置，避免编辑器反复编辑时状态漂移。
        this.transparent = transparent;
        setLightOpacity(transparent ? 0 : 255);
    }

    /** 只改硬度（编辑器实时预览用）。 */
    public void setCustomHardness(float hardness) {
        setCustomProperties(hardness, customLight, materialKind, transparent);
    }

    /** 只改亮度（编辑器实时预览用）。 */
    public void setCustomLight(int light) {
        setCustomProperties(customHardness, light, materialKind, transparent);
    }

    /** 只改材质（编辑器实时预览用）。 */
    public void setMaterial(MaterialKind material) {
        setCustomProperties(customHardness, customLight, material, transparent);
    }

    /** 只改透明度（编辑器实时预览用）。 */
    public void setTransparent(boolean transparent) {
        setCustomProperties(customHardness, customLight, materialKind, transparent);
    }

    /* =====================================================================
     *  访问器
     * ===================================================================== */

    public float getCustomHardness() {
        return customHardness;
    }

    public int getCustomLight() {
        return customLight;
    }

    public MaterialKind getMaterialKind() {
        return materialKind;
    }

    public boolean isTransparent() {
        return transparent;
    }

    public String getDisplayName() {
        return displayName;
    }

    public void setDisplayName(String displayName) {
        this.displayName = displayName == null ? "" : displayName;
    }

    public String getCustomName() {
        return customName;
    }

    /**
     * 自定义纹理（文档 11.5「材质」/ 11.6「星球材质：输入版本文件夹下的图片路径」）。
     *
     * <p>纹理不能热加载：本字段只做记录，供资源生成脚本 / 玩家在
     * {@code assets/interstellar_travel/models/block/custom_<name>.json} 里引用。
     * 留空则回落到材质枚举自带的纹理。</p>
     */
    public String getTexture() {
        return texture;
    }

    public void setTexture(String texture) {
        this.texture = texture == null ? "" : texture;
    }

    /* =====================================================================
     *  渲染行为
     * ===================================================================== */

    @Override
    public boolean isOpaqueCube(IBlockState state) {
        return !transparent && materialKind != MaterialKind.GLASS
                && materialKind != MaterialKind.AIR;
    }

    @Override
    public boolean isFullCube(IBlockState state) {
        return isOpaqueCube(state);
    }

    @Override
    public boolean isNormalCube(IBlockState state, IBlockAccess world, BlockPos pos) {
        return isOpaqueCube(state);
    }

    @Override
    public EnumBlockRenderType getRenderType(IBlockState state) {
        return EnumBlockRenderType.MODEL;
    }

    @Override
    public int getLightValue(IBlockState state, IBlockAccess world, BlockPos pos) {
        return customLight;
    }

    /* =====================================================================
     *  工具
     * ===================================================================== */

    private static float clampHardness(float hardness) {
        if (hardness < MIN_HARDNESS) {
            return MIN_HARDNESS;
        }
        return hardness > MAX_HARDNESS ? MAX_HARDNESS : hardness;
    }

    private static int clampLight(int light) {
        if (light < MIN_LIGHT) {
            return MIN_LIGHT;
        }
        return light > MAX_LIGHT ? MAX_LIGHT : light;
    }

    private static net.minecraft.block.SoundType soundTypeOf(MaterialKind kind) {
        switch (kind) {
            case WOOD:   return net.minecraft.block.SoundType.WOOD;
            case GLASS:  return net.minecraft.block.SoundType.GLASS;
            case METAL:  return net.minecraft.block.SoundType.METAL;
            case CLOTH:  return net.minecraft.block.SoundType.CLOTH;
            case SAND:   return net.minecraft.block.SoundType.SAND;
            case PLANT:  return net.minecraft.block.SoundType.PLANT;
            case ICE:    return net.minecraft.block.SoundType.GLASS;
            case DIRT:   return net.minecraft.block.SoundType.GROUND;
            case AIR:    return net.minecraft.block.SoundType.STONE;
            case STONE:
            default:     return net.minecraft.block.SoundType.STONE;
        }
    }

    /** 把玩家填写的名称规范化为合法注册名片段。 */
    public static String sanitize(String name) {
        if (name == null || name.trim().isEmpty()) {
            return "unnamed";
        }
        final StringBuilder sb = new StringBuilder();
        for (int i = 0; i < name.length(); i++) {
            final char c = Character.toLowerCase(name.charAt(i));
            if ((c >= 'a' && c <= 'z') || (c >= '0' && c <= '9') || c == '_') {
                sb.append(c);
            } else if (c == ' ' || c == '-') {
                sb.append('_');
            }
        }
        if (sb.length() == 0) {
            return "unnamed";
        }
        // 首字符不能是数字（ResourceLocation 允许，但保持可读性）
        if (sb.charAt(0) >= '0' && sb.charAt(0) <= '9') {
            sb.insert(0, 'b');
        }
        return sb.toString();
    }

    @Override
    public String toString() {
        return "BlockCustomBlock{" + getRegistryName() + ", hardness=" + customHardness
                + ", light=" + customLight + ", material=" + materialKind
                + ", transparent=" + transparent + "}";
    }
}
