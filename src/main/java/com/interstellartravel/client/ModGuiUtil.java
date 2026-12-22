package com.interstellartravel.client;

import com.interstellartravel.Tags;

import net.minecraft.util.ResourceLocation;

/**
 * 客户端小工具：方块类型识别 + 注册名比较。
 *
 * <p>GUI 分发器需要知道「这个方块到底是氧气液化机还是汽化机」（文档 9.9 / 9.10），
 * 但本层不导入具体的 {@code BlockXxx} 类（那些类由其它人并行编写），
 * 因此统一用<b>注册名</b>判断。</p>
 */
public final class ModGuiUtil {

    private ModGuiUtil() {}

    /** 9.9 氧气液化机：氧气 → 液态氧。 */
    public static final int OXYGEN_LIQUEFIER = 0;
    /** 9.10 氧气汽化机：液态氧 → 氧气。 */
    public static final int OXYGEN_VAPORIZER = 1;

    /** 完整注册名。 */
    public static String fullName(String path) {
        return Tags.MODID + ":" + path;
    }

    /**
     * 注册名是否为该路径（容忍带 / 不带命名空间两种写法）。
     *
     * <p>这里只用 {@link ResourceLocation#toString()} 解析，不调用
     * {@code getNamespace()} / {@code getPath()}——在部分
     * Cleanroom / RFG 的 SRG 命名环境下这两个方法名并不存在。</p>
     */
    public static boolean isBlock(net.minecraft.block.Block block, String path) {
        if (block == null) {
            return false;
        }
        final ResourceLocation name = block.getRegistryName();
        return name != null && matches(name, path);
    }

    /** 判断一个注册名是否等于 {@code MODID:path}。 */
    public static boolean matches(ResourceLocation name, String path) {
        if (name == null || path == null) {
            return false;
        }
        final String full = name.toString();
        return full.equals(fullName(path))
                || full.equals(path)
                || full.endsWith(":" + path);
    }

    /**
     * 判断这台氧气机器是液化机还是汽化机。
     *
     * @return {@link #OXYGEN_LIQUEFIER} 或 {@link #OXYGEN_VAPORIZER}
     */
    public static int oxygenKindOf(net.minecraft.tileentity.TileEntity tile) {
        if (tile != null && tile.getBlockType() != null) {
            if (isBlock(tile.getBlockType(), "oxygen_vaporizer")) {
                return OXYGEN_VAPORIZER;
            }
        }
        return OXYGEN_LIQUEFIER;
    }

    /** 附魔光效式的 RGBA 打包。 */
    public static int rgba(int r, int g, int b, int a) {
        return ((a & 0xFF) << 24) | ((r & 0xFF) << 16) | ((g & 0xFF) << 8) | (b & 0xFF);
    }
}
