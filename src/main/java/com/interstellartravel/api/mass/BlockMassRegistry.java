package com.interstellartravel.api.mass;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import com.interstellartravel.config.MassConfig;
import net.minecraft.block.Block;
import net.minecraft.block.state.IBlockState;
import net.minecraft.init.Blocks;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.oredict.OreDictionary;

/**
 * 方块质量表（设定文档 4.7 / 12.3：{@code 飞船质量 = Σ(方块质量) + 燃料质量}）。
 *
 * <p>设定文档没有给出「每种方块多少 kg」，因此这里做成一张<b>可注册表</b>：
 * <ul>
 *   <li>默认质量 {@code ship.defaultBlockMass}（默认 1.0 t）；</li>
 *   <li>其它模组可以按方块、按 {@code ResourceLocation}、按矿物词典注册；</li>
 *   <li>未注册的方块一律用默认质量，保证不会出现「质量为 0 的飞船」。</li>
 * </ul>
 *
 * <p>注册示例：</p>
 * <pre>{@code
 * BlockMassRegistry.register(Blocks.IRON_BLOCK, 0, 7.874D);
 * BlockMassRegistry.registerOreDictionary("blockSteel", 7850.0D);
 * }</pre>
 */
public final class BlockMassRegistry {

    private BlockMassRegistry() {}

    private static final Map<String, Double> BY_REGISTRY_NAME = new ConcurrentHashMap<String, Double>();
    private static final Map<String, Double> BY_ORE_DICT = new ConcurrentHashMap<String, Double>();

    private static volatile double defaultBlockMass = 1.0D;

    /* ------------------------------------------------------------------
     *  注册
     * ------------------------------------------------------------------ */

    public static void setDefaultBlockMass(double mass) {
        defaultBlockMass = Math.max(0.0D, mass);
    }

    public static double getDefaultBlockMass() {
        return defaultBlockMass;
    }

    /** 按方块注册（忽略 meta）。 */
    public static void register(Block block, double mass) {
        register(block, 0, mass);
    }

    /** 按方块 + meta 注册。meta 为 {@link OreDictionary#WILDCARD_VALUE} 时代表全部 meta。 */
    public static void register(Block block, int meta, double mass) {
        if (block == null) {
            return;
        }
        final ResourceLocation name = Block.REGISTRY.getNameForObject(block);
        if (name == null) {
            return;
        }
        BY_REGISTRY_NAME.put(key(name, meta), mass);
    }

    /** 按注册名（例如 {@code minecraft:iron_block}）注册。 */
    public static void register(String registryName, double mass) {
        BY_REGISTRY_NAME.put(key(registryName, 0), mass);
    }

    /** 按矿物词典注册。 */
    public static void registerOreDictionary(String oreDict, double mass) {
        if (oreDict != null) {
            BY_ORE_DICT.put(oreDict, mass);
        }
    }

    public static void clear() {
        BY_REGISTRY_NAME.clear();
        BY_ORE_DICT.clear();
        defaultBlockMass = 1.0D;
    }

    /* ------------------------------------------------------------------
     *  查询
     * ------------------------------------------------------------------ */

    public static double getMass(Block block, int meta) {
        if (block == null || block == Blocks.AIR) {
            return 0.0D;
        }
        final ResourceLocation name = Block.REGISTRY.getNameForObject(block);
        if (name != null) {
            Double configured = MassConfig.blockMass(block,name,meta);
            if (configured != null) return configured;
            if (block instanceof IMassAnchor machine && meta != OreDictionary.WILDCARD_VALUE
                    && !machine.carriesMachineMass(block.getStateFromMeta(meta))) {
                return 0.0D;
            }
            final Double wildcard = BY_REGISTRY_NAME.get(key(name, OreDictionary.WILDCARD_VALUE));
            if (wildcard != null) {
                return wildcard;
            }
            final Double exact = BY_REGISTRY_NAME.get(key(name, meta));
            if (exact != null) {
                return exact;
            }
            final Double metaZero = BY_REGISTRY_NAME.get(key(name, 0));
            if (metaZero != null) {
                return metaZero;
            }
        }
        final ItemStack stack = new ItemStack(block, 1, meta);
        final Double ore = findByOreDictionary(stack);
        if (ore != null) return ore;
        Double inferred = com.interstellartravel.config.RecipeMass.get(stack);
        return inferred != null ? inferred : defaultBlockMass;
    }

    public static double getMass(IBlockState state) {
        return state == null ? 0.0D : getMass(state.getBlock(), state.getBlock().getMetaFromState(state));
    }

    public static double getMass(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return 0.0D;
        }
        final Block block = Block.getBlockFromItem(stack.getItem());
        if (block != Blocks.AIR) {
            return getMass(block, stack.getMetadata());
        }
        final Double ore = findByOreDictionary(stack);
        return ore != null ? ore : defaultBlockMass;
    }

    private static Double findByOreDictionary(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return null;
        Double configured = MassConfig.oreMass(stack);
        if (configured != null) return configured;
        if (BY_ORE_DICT.isEmpty()) {
            return null;
        }
        final int[] ids = OreDictionary.getOreIDs(stack);
        for (int id : ids) {
            final Double mass = BY_ORE_DICT.get(OreDictionary.getOreName(id));
            if (mass != null) {
                return mass;
            }
        }
        return null;
    }

    private static String key(ResourceLocation name, int meta) {
        return name.toString() + "@" + meta;
    }

    private static String key(String registryName, int meta) {
        return registryName + "@" + meta;
    }
}
