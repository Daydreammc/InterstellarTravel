package com.interstellartravel.core.registry;

import com.interstellartravel.block.BlockController;
import com.interstellartravel.block.BlockHallThruster;
import com.interstellartravel.block.BlockRotationalThruster;
import com.interstellartravel.block.BlockThruster;
import com.interstellartravel.item.ItemController;
import com.interstellartravel.item.ItemHallThruster;
import com.interstellartravel.item.ItemRotationalThruster;
import com.interstellartravel.item.ItemThruster;
import java.util.HashSet;
import java.util.List;
import net.minecraft.init.Bootstrap;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;

/** Each machine is represented by its own placeable ItemBlock and no standalone copy. */
public final class MachineItemsSelfTest {
    public static void main(String[] args) {
        Bootstrap.register();
        var names = new HashSet<String>();
        var machines = List.of(new BlockController(), new BlockThruster(),
                new BlockRotationalThruster(), new BlockHallThruster());
        var types = List.of(ItemController.class, ItemThruster.class,
                ItemRotationalThruster.class, ItemHallThruster.class);
        for (int i = 0; i < machines.size(); i++) {
            net.minecraft.block.Block block = machines.get(i);
            ItemBlock item = ModBlocks.createItemBlock(block);
            if (item.getBlock() != block || item.getClass() != types.get(i)) throw new AssertionError(block);
            int count = block instanceof BlockThruster ? BlockThruster.TIER_COUNT : 1;
            for (int tier = 0; tier < count; tier++) {
                ItemStack stack = new ItemStack(item, 1, tier);
                if (!names.add(item.getTranslationKey(stack)) || item.getMetadata(tier) != tier)
                    throw new AssertionError("duplicate or wrong tier: " + tier);
                if (item instanceof ItemThruster && ItemThruster.tierOf(stack).getIndex() != tier)
                    throw new AssertionError("mismatched tier");
            }
        }
        for (var item : ModItems.all())
            if (item instanceof ItemBlock) throw new AssertionError("machine registered twice");
        if (names.size() != 8) throw new AssertionError(names);
        System.out.println("Machine items: 8 distinct controller and thruster variants passed");
    }
}
