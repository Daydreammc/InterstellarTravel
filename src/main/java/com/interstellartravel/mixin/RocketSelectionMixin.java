package com.interstellartravel.mixin;

import com.interstellartravel.compat.galacticraft.OrbitalLanding;
import net.minecraft.entity.player.EntityPlayerMP;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Queue the landing screen before GC sends C_UPDATE_DIMENSION_LIST. GC must still
 * dismount the rocket, retain inventory, and put the pilot on its selection entity. */
@Mixin(targets = "micdoodle8.mods.galacticraft.core.util.WorldUtil", remap = false)
abstract class RocketSelectionMixin {
    @Inject(method = "toCelestialSelection", at = @At("HEAD"), remap = false, require = 0)
    private static void interstellarTravel$launch(EntityPlayerMP player, @Coerce Object stats,
                                                   int tier, CallbackInfo callback) {
        OrbitalLanding.onSelection(player, stats, tier);
    }
}
