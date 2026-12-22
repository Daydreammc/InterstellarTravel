package com.interstellartravel.item;

import com.interstellartravel.Tags;
import com.interstellartravel.compat.galacticraft.RocketPads;
import com.interstellartravel.entity.EntityRocket;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumActionResult;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

public class ItemPackedRocket extends Item {
    public static final String ROCKET_DATA = "RocketData";

    public ItemPackedRocket() {
        setTranslationKey(Tags.MODID + ".packed_rocket");
        setMaxStackSize(1);
    }

    public static boolean isPackedRocket(ItemStack stack) {
        return !stack.isEmpty() && stack.getItem() instanceof ItemPackedRocket && stack.hasTagCompound()
                && stack.getTagCompound().hasKey(ROCKET_DATA, 10);
    }

    private static EnumActionResult fail(EntityPlayer player, String key) {
        if (!player.world.isRemote) EntityRocket.launchMessage(player, key);
        return EnumActionResult.FAIL;
    }

    @Override
    public EnumActionResult onItemUseFirst(EntityPlayer player, World world, BlockPos pos, EnumFacing side,
                                            float x, float y, float z, EnumHand hand) {
        // Let the client send its normal use packet. Handle the server side before an addon opens a GUI.
        return world.isRemote ? EnumActionResult.PASS : onItemUse(player, world, pos, hand, side, x, y, z);
    }

    @Override
    public EnumActionResult onItemUse(EntityPlayer player, World world, BlockPos pos, EnumHand hand,
                                     EnumFacing side, float x, float y, float z) {
        return place(player, world, pos, side, player.getHeldItem(hand));
    }

    public static EnumActionResult place(EntityPlayer player, World world, BlockPos pos, EnumFacing side, ItemStack stack) {
        if (!isPackedRocket(stack)) return fail(player, "invalid");
        BlockPos pad = RocketPads.center(world, pos);
        if (pad == null) return fail(player, "pad");
        if (world.isRemote) return EnumActionResult.SUCCESS;
        if (!player.canPlayerEdit(pad.up(), side, stack) || !world.getWorldBorder().contains(pad)
                || !world.isBlockModifiable(player, pad)) return fail(player, "permission");
        if (RocketPads.occupied(world, pad, null)) return fail(player, "occupied");
        EntityRocket rocket = new EntityRocket(world);
        rocket.unpack(stack, pad, player.rotationYaw);
        if (rocket.getOwnerId() != null && !rocket.getOwnerId().equals(player.getUniqueID()))
            return fail(player, "owner");
        var bounds = rocket.getEntityBoundingBox();
        if (bounds.maxY > world.getHeight() || !world.getCollisionBoxes(rocket, bounds).isEmpty())
            return fail(player, "blocked");
        if (!world.checkNoEntityCollision(bounds)) return fail(player, "occupied");
        rocket.setOwnerId(player.getUniqueID());
        if (!world.spawnEntity(rocket)) return fail(player, "spawn");
        stack.shrink(1);
        return EnumActionResult.SUCCESS;
    }
}
