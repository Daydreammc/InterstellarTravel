package com.interstellartravel.world.gen;

import com.interstellartravel.api.celestial.*;
import com.interstellartravel.core.celestial.StarSystemDraft;
import java.util.*;
import net.minecraft.init.Bootstrap;
import net.minecraft.init.Blocks;
import net.minecraft.world.chunk.ChunkPrimer;

public final class PlanetTerrainSelfTest {
    private static final class Surface extends net.minecraft.world.World {
        Surface(int dim) {
            super(null, new net.minecraft.world.storage.WorldInfo(new net.minecraft.nbt.NBTTagCompound()),
                    new net.minecraft.world.WorldProviderSurface(), new net.minecraft.profiler.Profiler(), false);
            provider.setDimension(dim);
        }
        @Override public long getSeed() { return 43L; }
        @Override protected net.minecraft.world.chunk.IChunkProvider createChunkProvider() { return null; }
        @Override protected boolean isChunkLoaded(int x, int z, boolean allowEmpty) { return false; }
    }

    private static void checkPriority() {
        var world = new Surface(-28);
        var primer = new ChunkPrimer();
        primer.setBlockState(1,180,3,Blocks.DIAMOND_BLOCK.getDefaultState());
        var original = new net.minecraftforge.event.terraingen.ChunkGeneratorEvent.ReplaceBiomeBlocks(
                null,0,0,primer,world);
        PlanetTerrain.replace(original);
        assert original.getResult() == net.minecraftforge.fml.common.eventhandler.Event.Result.DEFAULT;
        assert primer.getBlockState(1,180,3).getBlock() == Blocks.DIAMOND_BLOCK;
        PlanetTerrain.install(Map.of(-28,TerrainPreset.ICE));
        assert !PlanetTerrain.generate(new Surface(-29),primer,0,0);
        PlanetTerrain.replace(original);
        assert original.getResult() == net.minecraftforge.fml.common.eventhandler.Event.Result.DENY;
        assert primer.getBlockState(1,180,3).getBlock() == Blocks.AIR;
        PlanetTerrain.install(Map.of());
        assert !PlanetTerrain.generate(world,primer,0,0);
    }

    public static void main(String[] args) {
        Bootstrap.register();
        checkPriority();
        StarSystemDraft draft = StarSystemDraft.create();
        var star = draft.find(draft.primary);
        var planet = draft.add(star.id,CelestialType.PLANET,"行星");
        var moon = draft.add(planet.id,CelestialType.SATELLITE,"卫星");
        moon.dimension = "-28";
        var defaults = StarSystemDraft.parse(draft.json().replaceAll(
                "\"terrainPreset\": \"DEFAULT\",", ""));
        assert defaults.find(moon.id).terrainPreset == TerrainPreset.DEFAULT;
        assert PlanetTerrain.resolve(List.of(),defaults.preview(),Set.of()).isEmpty();
        star.terrainPreset = TerrainPreset.VOLCANIC;
        planet.terrainPreset = TerrainPreset.DUNES;
        moon.terrainPreset = TerrainPreset.CRATERS;
        star.dimension = "1020";
        planet.dimension = "1021";
        moon.dimension = "1022";
        var bodies = StarSystemDraft.parse(draft.json()).preview();
        assert PlanetTerrain.resolve(List.of(),bodies,Set.of()).equals(Map.of(
                1020,TerrainPreset.VOLCANIC,1021,TerrainPreset.DUNES,1022,TerrainPreset.CRATERS));
        moon.dimension = "1021";
        try {
            PlanetTerrain.resolve(List.of(),draft.preview(),Set.of());
            throw new AssertionError("conflicting presets");
        } catch (IllegalArgumentException ok) {}
        moon.dimension = null;
        assert PlanetTerrain.resolve(bodies,draft.preview(),Set.of()).size() == 2;
        assert PlanetTerrain.resolve(bodies,List.of(),Set.of(planet.id)).size() == 2;
        assert PlanetTerrain.resolve(bodies,List.of(),Set.of(star.id,planet.id,moon.id)).isEmpty();
        var primer = new ChunkPrimer();
        primer.setBlockState(2,200,3,Blocks.DIAMOND_BLOCK.getDefaultState());
        PlanetTerrain.fill(primer,-1,1,43,TerrainPreset.DEFAULT);
        assert primer.getBlockState(2,200,3).getBlock() == Blocks.DIAMOND_BLOCK;
        Set<Integer> signatures = new HashSet<>();
        for (var preset : TerrainPreset.values()) {
            if (preset == TerrainPreset.DEFAULT) continue;
            int signature = 1;
            boolean vary = false;
            for (int cx=-1;cx<=0;cx++) {
                PlanetTerrain.fill(primer,cx,1,43,preset);
                for (int x=0;x<16;x++) for (int z=0;z<16;z++) {
                    int wx = cx*16+x, wz = 16+z;
                    int h = PlanetTerrain.height(43,wx,wz,preset);
                    vary |= PlanetTerrain.height(44,wx,wz,preset) != h;
                    assert h > 5 && h < 255;
                    assert primer.getBlockState(x,0,z).getBlock() == Blocks.BEDROCK;
                    assert primer.getBlockState(x,h,z).getBlock() != Blocks.AIR;
                    assert primer.getBlockState(x,Math.max(h,63)+1,z).getBlock() == Blocks.AIR;
                    assert primer.getBlockState(x,200,z).getBlock() == Blocks.AIR;
                    if (x == 0 && cx == 0) assert Math.abs(h-PlanetTerrain.height(43,-1,wz,preset)) < 12;
                    signature = 31*signature+h;
                }
            }
            assert vary && signatures.add(signature) : preset;
        }
        System.out.println("Planet terrain: all presets, dimension isolation, borders, and seeds passed");
    }
}
