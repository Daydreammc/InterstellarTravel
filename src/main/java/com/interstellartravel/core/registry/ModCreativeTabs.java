package com.interstellartravel.core.registry;

import com.interstellartravel.Tags;

import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;

/**
 * 本模组的创造模式标签页。
 *
 * <p>{@link ModBlocks#creativeTab()} 会反射查找本类的 {@code INSTANCE} 静态字段，
 * 因此<b>字段名必须是 {@code INSTANCE}</b>，且类型必须是 {@link CreativeTabs}。</p>
 *
 * <p>方块层在 {@code preInit} 里就会调用 {@code creativeTab()}，那时本类会被类加载并
 * 初始化 {@code INSTANCE}；而图标所需的物品此时可能还没注册，所以
 * {@link #createIcon()} 做了空值回落，永远不会返回 null。</p>
 */
public class ModCreativeTabs extends CreativeTabs {

    /** 唯一实例（ModBlocks / ModItems 通过反射取它）。 */
    public static final ModCreativeTabs INSTANCE = new ModCreativeTabs();

    private ModCreativeTabs() {
        super(Tags.MODID);
        // 不调用 setBackgroundImageName(...)：那需要额外提供
        // assets/interstellar_travel/textures/gui/container/creative_inventory/tab_item_search.png，
        // 缺失时创可贴页背景会变成紫黑格。用原版默认背景即可。
    }

    @Override
    public ItemStack createIcon() {
        // 优先用飞船控制器；物品层还没注册时回落到原版铁锭。
        if (ModBlocks.CONTROLLER_BLOCK != null) {
            return new ItemStack(ModBlocks.CONTROLLER_BLOCK);
        }
        if (ModBlocks.THRUSTER_BLOCK != null) {
            return new ItemStack(ModBlocks.THRUSTER_BLOCK);
        }
        return new ItemStack(Items.IRON_INGOT);
    }

    @Override
    public boolean hasSearchBar() {
        return false;
    }
}
