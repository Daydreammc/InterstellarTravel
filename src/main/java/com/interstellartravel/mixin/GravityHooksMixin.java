package com.interstellartravel.mixin;

import com.interstellartravel.world.GravityGeneratorHandler;
import net.minecraft.entity.Entity;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.projectile.EntityArrow;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(targets = "micdoodle8.mods.galacticraft.core.TransformerHooks", remap = false)
abstract class GravityHooksMixin {
    @Inject(method = "getGravityForEntity", at = @At("HEAD"), cancellable = true, remap = false)
    private static void interstellarTravel$living(Entity entity, CallbackInfoReturnable<Double> result) {
        double gravity = GravityGeneratorHandler.strength(entity);
        if (gravity >= 0) result.setReturnValue(0.08D * gravity);
    }

    @Inject(method = "getItemGravity", at = @At("HEAD"), cancellable = true, remap = false, require = 0)
    private static void interstellarTravel$item(EntityItem entity, CallbackInfoReturnable<Double> result) {
        double gravity = GravityGeneratorHandler.strength(entity);
        if (gravity >= 0) result.setReturnValue((double) 0.04F * gravity);
    }

    @Inject(method = "getArrowGravity", at = @At("HEAD"), cancellable = true, remap = false, require = 0)
    private static void interstellarTravel$arrow(EntityArrow entity, CallbackInfoReturnable<Float> result) {
        double gravity = GravityGeneratorHandler.strength(entity);
        if (gravity >= 0) result.setReturnValue(0.05F * (float) gravity);
    }
}
