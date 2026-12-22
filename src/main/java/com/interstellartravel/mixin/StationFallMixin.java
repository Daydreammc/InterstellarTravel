package com.interstellartravel.mixin;

import micdoodle8.mods.galacticraft.api.prefab.entity.EntityAutoRocket;
import net.minecraft.entity.Entity;
import net.minecraft.world.WorldServer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.Slice;

/** Suppress only GC's orbit altitude transfer, leaving rocket and scheduled transfers alone. */
@Mixin(targets = "micdoodle8.mods.galacticraft.core.tick.TickHandlerServer", remap = false)
abstract class StationFallMixin {
    @Redirect(method = "onWorldTick", remap = false, require = 1, allow = 1,
            slice = @Slice(from = @At(value = "INVOKE",
                    target = "Lmicdoodle8/mods/galacticraft/api/world/IOrbitDimension;getYCoordToTeleportToPlanet()I")),
            at = @At(value = "INVOKE", target = "Lmicdoodle8/mods/galacticraft/core/util/WorldUtil;"
                    + "transferEntityToDimension(Lnet/minecraft/entity/Entity;ILnet/minecraft/world/WorldServer;Z"
                    + "Lmicdoodle8/mods/galacticraft/api/prefab/entity/EntityAutoRocket;)Lnet/minecraft/entity/Entity;"))
    private Entity interstellarTravel$stayInOrbit(Entity entity, int destination, WorldServer source,
                                                  boolean transferInventory, EntityAutoRocket rocket) {
        return entity;
    }
}
