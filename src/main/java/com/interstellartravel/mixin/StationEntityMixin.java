package com.interstellartravel.mixin;

import com.interstellartravel.world.GravityGeneratorHandler;
import net.minecraft.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(targets = "micdoodle8.mods.galacticraft.core.dimension.WorldProviderOverworldOrbit", remap = false)
abstract class StationEntityMixin {
    @Inject(method = "inFreefall", at = @At("HEAD"), cancellable = true, remap = false)
    private void interstellarTravel$inField(Entity entity, CallbackInfoReturnable<Boolean> result) {
        if (GravityGeneratorHandler.strength(entity) > 0) result.setReturnValue(false);
    }

    @Inject(method = "setInFreefall", at = @At("HEAD"), cancellable = true, remap = false)
    private void interstellarTravel$skipFreefall(Entity entity, CallbackInfo callback) {
        if (GravityGeneratorHandler.strength(entity) > 0) callback.cancel();
    }
}
