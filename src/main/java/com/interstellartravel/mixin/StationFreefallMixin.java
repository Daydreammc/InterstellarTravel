package com.interstellartravel.mixin;

import com.interstellartravel.world.GravityGeneratorHandler;
import net.minecraft.client.entity.EntityPlayerSP;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.MobEffects;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** GC also tests free fall privately and can rewrite the local player's velocity after travel. */
@Mixin(targets = "micdoodle8.mods.galacticraft.core.entities.player.FreefallHandler", remap = false)
abstract class StationFreefallMixin {
    @Shadow public double pPrevMotionY;

    @Inject(method = "testFreefall(Lnet/minecraft/entity/player/EntityPlayer;)Z",
            at = @At("HEAD"), cancellable = true, remap = false)
    private void interstellarTravel$grounded(EntityPlayer player, CallbackInfoReturnable<Boolean> result) {
        if (GravityGeneratorHandler.strength(player) > 0) result.setReturnValue(false);
    }

    @Inject(method = "testFreefall(Lnet/minecraft/client/entity/EntityPlayerSP;Z)Z",
            at = @At("HEAD"), cancellable = true, remap = false)
    private void interstellarTravel$insideField(EntityPlayerSP player, boolean wasFreefall,
                                                CallbackInfoReturnable<Boolean> result) {
        if (GravityGeneratorHandler.strength(player) > 0) result.setReturnValue(false);
    }

    @Inject(method = "postVanillaMotion", at = @At("HEAD"), cancellable = true, remap = false)
    private void interstellarTravel$localGravity(EntityPlayerSP player, CallbackInfo callback) {
        double gravity = GravityGeneratorHandler.strength(player);
        if (!(gravity > 0)) return;
        callback.cancel();
        if (player.onGround || player.isRiding() || player.capabilities.isFlying || player.isSpectator()
                || player.isElytraFlying() || player.hasNoGravity() || player.isInWater() || player.isInLava()
                || player.isOnLadder() || player.isPotionActive(MobEffects.LEVITATION)) return;
        // Some installations still use GC's 0.005 acceleration. Do not apply a second
        // impulse if TransformerHooks has already supplied the requested gravity.
        double applied = pPrevMotionY - player.motionY / (double)0.98F;
        if (Math.abs(applied - .005) < 1e-5 || Math.abs(applied) < 1e-6)
            player.motionY = (pPrevMotionY - .08 * gravity) * .98F;
    }
}
