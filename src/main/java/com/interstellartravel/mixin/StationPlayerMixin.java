package com.interstellartravel.mixin;

import com.interstellartravel.world.GravityGeneratorHandler;
import net.minecraft.entity.Entity;
import net.minecraft.world.World;
import net.minecraft.world.WorldProvider;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Group;
import org.spongepowered.asm.mixin.injection.Redirect;

/** GC skips vanilla jump processing in its zero-G copy of onLivingUpdate.
 * Only the first provider check selects that branch. Keep GC pre/post hooks intact. */
@Mixin(targets = "micdoodle8.mods.galacticraft.core.entities.player.GCEntityClientPlayerMP", remap = false)
abstract class StationPlayerMixin {
    @Group(name = "itPlayerGravity", min = 1, max = 1)
    @Redirect(method = "func_70636_d()V", require = 0, remap = false,
            at = @At(value = "FIELD", ordinal = 0, remap = false,
                    target = "Lnet/minecraft/world/World;field_73011_w:Lnet/minecraft/world/WorldProvider;"))
    private WorldProvider interstellarTravel$playerGravity(World world) {
        // null instanceof IZeroGDimension is false. The real provider is never modified.
        return GravityGeneratorHandler.strength((Entity)(Object)this) > 0 ? null : world.provider;
    }

    @Group(name = "itPlayerGravity", min = 1, max = 1)
    @Redirect(method = "onLivingUpdate()V", require = 0, remap = false,
            at = @At(value = "FIELD", ordinal = 0, remap = false,
                    target = "Lnet/minecraft/world/World;provider:Lnet/minecraft/world/WorldProvider;"))
    private WorldProvider interstellarTravel$playerGravityDev(World world) {
        return interstellarTravel$playerGravity(world);
    }
}
