package com.interstellartravel.world.gen;

import com.interstellartravel.api.celestial.TerrainPreset;
import com.interstellartravel.world.ModDimensions;
import com.interstellartravel.api.celestial.CelestialType;
import com.interstellartravel.api.celestial.ICelestialBody;
import com.interstellartravel.compat.galacticraft.GalacticraftPlanetLoader;
import com.interstellartravel.core.celestial.CelestialRegistry;
import java.util.*;
import net.minecraftforge.common.DimensionManager;
import net.minecraft.block.state.IBlockState;
import net.minecraft.init.Blocks;
import net.minecraft.world.World;
import net.minecraft.world.chunk.ChunkPrimer;
import net.minecraftforge.event.terraingen.ChunkGeneratorEvent;
import net.minecraftforge.fml.common.eventhandler.Event;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;

/** Only operates on the primer of newly generated terrain. No edits to loaded chunks. */
public final class PlanetTerrain {
    private PlanetTerrain() {}
    private static volatile Map<Integer,TerrainPreset> active = Map.of();

    // Resolve once at save/load time. Multiple catalogues can describe the same physical world.
    public static Map<Integer,TerrainPreset> resolve(Collection<ICelestialBody> current,
            List<ICelestialBody> edits, Set<String> removed) {
        Map<String,ICelestialBody> merged = new LinkedHashMap<>();
        for (var b : current) if (!removed.contains(b.getId())) merged.put(b.getId(),b);
        for (var b : edits) merged.put(b.getId(),b);
        Map<Integer,TerrainPreset> result = new HashMap<>();
        for (var b : merged.values()) {
            TerrainPreset preset = b.getTerrainPreset();
            if (preset == TerrainPreset.DEFAULT || !b.getType().hasSurface()) continue;
            Integer dim = dimension(b.getId(), b.getType(), b.getDimensionId());
            if (dim == null) continue;
            TerrainPreset previous = result.putIfAbsent(dim,preset);
            if (previous != null && previous != preset)
                throw new IllegalArgumentException("维度 " + dim + " 存在不同地形预设，请统一或恢复默认");
        }
        return Map.copyOf(result);
    }

    public static Integer dimension(String id, CelestialType type, String raw) {
        String key = raw == null ? "" : raw.trim();
        boolean star = type == CelestialType.STAR;
        // Galacticraft uses zero even for stars and unreachable placeholders.
        boolean placeholder = key.isEmpty() || key.equals("0") || key.equals("overworld")
                || key.equals("minecraft:overworld");
        if (star && (key.equals("interstellar_travel:star") || key.equals("interstellar_travel_star")
                || (placeholder && (id.equals("galacticraft:sol") || id.equals("galacticraft:sun")
                || id.equals(CelestialRegistry.SUN_ID)))))
            return ModDimensions.isRegistered() ? ModDimensions.STAR_DIMENSION_ID : null;
        Integer linked = GalacticraftPlanetLoader.dimensionIdOf(id);
        if (placeholder && linked != null && linked == 0 && !id.endsWith(":overworld") && !id.endsWith(":earth"))
            return null;
        if (key.isEmpty() && id.startsWith("interstellar_travel:")) {
            Integer alias = GalacticraftPlanetLoader.dimensionIdOf("galacticraft:" + id.substring(id.indexOf(':')+1));
            if (alias != null && alias != 0) return alias;
        }
        if (key.isEmpty()) return linked;
        if ("overworld".equals(key) || "minecraft:overworld".equals(key)) return 0;
        try { return Integer.valueOf(key); }
        catch (NumberFormatException named) {
            if (linked != null && key.equals(GalacticraftPlanetLoader.dimensionIdString(linked))) return linked;
            for (int dim : DimensionManager.getStaticDimensionIDs())
                if (key.equals(DimensionManager.getProviderType(dim).getName())) return dim;
            return null;
        }
    }

    public static void install(Map<Integer,TerrainPreset> presets) {
        active = Map.copyOf(presets);
    }

    @SubscribeEvent(priority = net.minecraftforge.fml.common.eventhandler.EventPriority.LOWEST)
    public static void replace(ChunkGeneratorEvent.ReplaceBiomeBlocks event) {
        if (generate(event.getWorld(), event.getPrimer(), event.getX(), event.getZ()))
            event.setResult(Event.Result.DENY);
    }

    public static boolean generate(World world, ChunkPrimer primer, int cx, int cz) {
        if (world == null || world.isRemote || primer == null || active.isEmpty()) return false;
        int dim = world.provider.getDimension();
        TerrainPreset preset = active.get(dim);
        if (preset == null || preset == TerrainPreset.DEFAULT || ModDimensions.isStationWorld(world))
            return false;
        fill(primer, cx, cz, world.getSeed() ^ (dim * 0x632be59bd9b4e019L), preset);
        return true;
    }

    // Sample in world coordinates, including across negative chunk boundaries.
    private static double random(long seed, int x, int z) {
        long v = seed + 0x9e3779b97f4a7c15L*x + 0x632be59bd9b4e019L*z;
        v = (v ^ (v >>> 30)) * 0xbf58476d1ce4e5b9L;
        v = (v ^ (v >>> 27)) * 0x94d049bb133111ebL;
        return ((v ^ (v >>> 31)) >>> 11) * 0x1.0p-53;
    }

    private static double smooth(double t) { return t*t*(3-2*t); }
    private static double mix(double a, double b, double t) { return a+(b-a)*t; }

    private static double noise(long seed, int x, int z, int size) {
        int i = Math.floorDiv(x,size), j = Math.floorDiv(z,size);
        double u = smooth(Math.floorMod(x,size)/(double)size);
        double v = smooth(Math.floorMod(z,size)/(double)size);
        return 2*mix(mix(random(seed,i,j),random(seed,i+1,j),u),
                mix(random(seed,i,j+1),random(seed,i+1,j+1),u),v)-1;
    }

    private static double crater(long seed, int x, int z) {
        int i = Math.floorDiv(x,64), j = Math.floorDiv(z,64);
        double dx = Math.floorMod(x,64) - 24 - 16*random(seed,i,j);
        double dz = Math.floorMod(z,64) - 24 - 16*random(seed+1,i,j);
        double r = Math.hypot(dx,dz)/(8+10*random(seed+2,i,j));
        return -11*Math.max(0,1-r*r) + 4*Math.max(0,1-Math.abs(1-r)*4);
    }

    static int height(long seed, int x, int z, TerrainPreset preset) {
        double a = noise(seed,x,z,96), b = noise(seed+1,x,z,32), c = noise(seed+2,x,z,9);
        return (int)Math.round(switch (preset) {
            case PLAINS -> 66 + 6*a + 2*b + c;
            case MOUNTAINS -> 68 + 18*a + 54*Math.pow(1-Math.abs(b),2) + 7*c;
            case DUNES -> 72 + 6*a + 7*Math.sin(x*.18 + z*.065 + 3*b) + c;
            case ICE -> 67 + 5*a + 10*Math.abs(b) + 2*c;
            case CRATERS -> 70 + 5*a + 2*b + c + crater(seed+3,x,z);
            case VOLCANIC -> 64 + 19*a + 12*b + 4*c;
            default -> throw new IllegalArgumentException("默认地形由原生成器负责");
        });
    }

    static void fill(ChunkPrimer primer, int cx, int cz, long seed, TerrainPreset preset) {
        if (preset == TerrainPreset.DEFAULT) return;
        IBlockState air = Blocks.AIR.getDefaultState(), rock = Blocks.STONE.getDefaultState();
        IBlockState floor = Blocks.BEDROCK.getDefaultState();
        for (int x=0;x<16;x++) for (int z=0;z<16;z++) {
            int h = height(seed,cx*16+x,cz*16+z,preset);
            IBlockState surface = switch (preset) {
                case PLAINS -> (h < 63 ? Blocks.SAND : Blocks.GRASS).getDefaultState();
                case MOUNTAINS -> h >= 107 ? Blocks.SNOW.getDefaultState() : rock;
                case DUNES -> Blocks.SAND.getDefaultState();
                case ICE -> Blocks.SNOW.getDefaultState();
                case CRATERS -> Blocks.GRAVEL.getDefaultState();
                case VOLCANIC -> Blocks.OBSIDIAN.getDefaultState();
                default -> throw new AssertionError();
            };
            IBlockState sub = switch (preset) {
                case PLAINS -> Blocks.DIRT.getDefaultState();
                case DUNES -> Blocks.SANDSTONE.getDefaultState();
                case ICE -> Blocks.PACKED_ICE.getDefaultState();
                case VOLCANIC -> Blocks.MAGMA.getDefaultState();
                default -> rock;
            };
            IBlockState fluid = switch (preset) {
                case VOLCANIC -> Blocks.LAVA.getDefaultState();
                case PLAINS -> Blocks.WATER.getDefaultState();
                default -> air;
            };
            primer.setBlockState(x,0,z,floor);
            for (int y=1;y<=255;y++) {
                IBlockState block = y > h ? (y <= 63 ? fluid : air) :
                        y == h ? surface : y >= h-4 ? sub : rock;
                if (primer.getBlockState(x,y,z) != block) primer.setBlockState(x,y,z,block);
            }
        }
    }
}
