package com.interstellartravel.mixin;

import com.interstellartravel.world.gen.PlanetTerrain;
import net.minecraft.world.World;
import net.minecraft.world.biome.Biome;
import net.minecraft.world.chunk.ChunkPrimer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** GC 4.0.6 uses its own surface passes instead of Forge's ReplaceBiomeBlocks.
 * Hook before cave and structure generation. Mars inherits the shared space provider. */
@Mixin(targets = {
        "micdoodle8.mods.galacticraft.core.world.gen.ChunkProviderMoon",
        "micdoodle8.mods.galacticraft.planets.venus.world.gen.ChunkProviderVenus",
        "micdoodle8.mods.galacticraft.api.prefab.world.gen.ChunkProviderSpace"
}, remap = false)
abstract class PlanetTerrainMixin {
    @Shadow(remap = false) private World world;

    @Inject(method = {"replaceBlocksForBiome", "replaceBiomeBlocks"}, at = @At("HEAD"),
            cancellable = true, remap = false, require = 0)
    private void interstellarTravel$surface(int x, int z, ChunkPrimer primer, Biome[] biomes, CallbackInfo ci) {
        if (PlanetTerrain.generate(world, primer, x, z)) ci.cancel();
    }
}
