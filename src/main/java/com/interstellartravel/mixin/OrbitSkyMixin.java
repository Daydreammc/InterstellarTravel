package com.interstellartravel.mixin;

import com.interstellartravel.world.ModDimensions;
import net.minecraft.client.Minecraft;
import net.minecraft.util.ResourceLocation;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Redirect;

/** Keep GC's stars, matrix cleanup and spin bookkeeping, omit its three fixed sprites. */
@Mixin(targets = "micdoodle8.mods.galacticraft.core.client.SkyProviderOrbit", remap = false)
abstract class OrbitSkyMixin {
    @Shadow @Final private boolean renderSun;
    @Shadow @Final private boolean renderMoon;
    @Shadow @Final private ResourceLocation planetToRender;

    @Redirect(method = "render", at = @At(value = "FIELD",
            target = "Lmicdoodle8/mods/galacticraft/core/client/SkyProviderOrbit;renderSun:Z"), remap = false)
    private boolean interstellarTravel$sun(@Coerce Object sky) {
        return renderSun && !ModDimensions.isStationWorld(Minecraft.getMinecraft().world);
    }

    @Redirect(method = "render", at = @At(value = "FIELD",
            target = "Lmicdoodle8/mods/galacticraft/core/client/SkyProviderOrbit;renderMoon:Z"), remap = false)
    private boolean interstellarTravel$moon(@Coerce Object sky) {
        return renderMoon && !ModDimensions.isStationWorld(Minecraft.getMinecraft().world);
    }

    @Redirect(method = "render", at = @At(value = "FIELD",
            target = "Lmicdoodle8/mods/galacticraft/core/client/SkyProviderOrbit;planetToRender:Lnet/minecraft/util/ResourceLocation;"), remap = false)
    private ResourceLocation interstellarTravel$planet(@Coerce Object sky) {
        return ModDimensions.isStationWorld(Minecraft.getMinecraft().world) ? null : planetToRender;
    }
}
