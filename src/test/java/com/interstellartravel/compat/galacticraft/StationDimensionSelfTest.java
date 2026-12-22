package com.interstellartravel.compat.galacticraft;

import com.interstellartravel.api.celestial.CelestialBody;
import com.interstellartravel.api.celestial.CelestialType;
import com.interstellartravel.core.celestial.CelestialRegistry;
import micdoodle8.mods.galacticraft.api.GalacticraftRegistry;
import micdoodle8.mods.galacticraft.api.galaxies.GalaxyRegistry;
import micdoodle8.mods.galacticraft.api.galaxies.Planet;
import micdoodle8.mods.galacticraft.api.galaxies.Satellite;
import micdoodle8.mods.galacticraft.api.recipe.SpaceStationRecipe;
import micdoodle8.mods.galacticraft.api.world.SpaceStationType;
import micdoodle8.mods.galacticraft.core.dimension.WorldProviderOverworldOrbit;
import micdoodle8.mods.galacticraft.core.util.WorldUtil;
import net.minecraft.init.Bootstrap;
import net.minecraft.launchwrapper.Launch;
import net.minecraft.launchwrapper.LaunchClassLoader;
import net.minecraft.world.DimensionType;
import net.minecraft.world.World;
import net.minecraftforge.common.DimensionManager;
import java.net.URL;
import java.util.HashMap;

public final class StationDimensionSelfTest {
    private static final class Surface extends World {
        private final net.minecraft.server.MinecraftServer server;
        Surface() {
            super(null, new net.minecraft.world.storage.WorldInfo(new net.minecraft.nbt.NBTTagCompound()),
                    new net.minecraft.world.WorldProviderSurface(), new net.minecraft.profiler.Profiler(), false);
            mapStorage = new net.minecraft.world.storage.MapStorage(null);
            server = new net.minecraft.server.dedicated.DedicatedServer(new java.io.File("."), null, null, null, null, null);
            server.worlds = new net.minecraft.world.WorldServer[0];
        }
        @Override public net.minecraft.server.MinecraftServer getMinecraftServer() { return server; }
        @Override protected net.minecraft.world.chunk.IChunkProvider createChunkProvider() { return null; }
        @Override protected boolean isChunkLoaded(int x, int z, boolean allowEmpty) { return false; }
    }

    public static void main(String[] args) throws Exception {
        if (!StationDimensionSelfTest.class.desiredAssertionStatus()) throw new AssertionError("Run with -ea");
        Bootstrap.register();
        if (Launch.classLoader == null) Launch.classLoader = new LaunchClassLoader(
                new URL[]{World.class.getProtectionDomain().getCodeSource().getLocation()});
        var missing = new Planet("missing");
        assert missing.getDimensionID() == -1 && GalacticraftPlanetLoader.readDimensionId(missing) == null;
        var earth = new Planet("overworld");
        earth.setDimensionInfo(0, net.minecraft.world.WorldProviderSurface.class, false);
        assert GalacticraftPlanetLoader.readDimensionId(earth) == 0;
        var planet = new Planet("test");
        planet.setDimensionInfo(-28, net.minecraft.world.WorldProviderSurface.class, false);
        assert GalacticraftPlanetLoader.readDimensionId(planet) == -28;
        planet.setUnreachable();
        assert GalacticraftPlanetLoader.readDimensionId(planet) == null;
        int count = 0;
        for (String key : new String[]{null, "", "-1", "0", "unmapped", "923456"}) {
            var body = CelestialBody.builder("test:absent" + count++,"Absent",CelestialType.PLANET)
                    .mass(1).radius(1).dimension(key).build();
            CelestialRegistry.INSTANCE.register(body);
            int dim = StationFlight.surfaceDimension(body);
            assert !OrbitalLanding.hasSurface(body.getId(), dim) : key;
            assert !OrbitalLanding.hasSurface(body.getId(), 0);
            assert !OrbitalLanding.hasSurface(body.getId(), -1);
        }
        System.out.println("Unreachable GC body, absent surface, Nether, overworld and unregistered dimensions rejected");
        assert OrbitalLanding.hasSurface(CelestialRegistry.EARTH_ID, 0);
        var station = new Satellite("test_station").setParentBody(earth);
        station.setDimensionInfo(77, 78, WorldProviderOverworldOrbit.class);
        // Standalone tests do not have an active FML mod container for the registration event.
        var field = GalaxyRegistry.class.getDeclaredField("satellites");
        field.setAccessible(true);
        @SuppressWarnings("unchecked") var satellites = (java.util.List<Satellite>) field.get(null);
        satellites.add(station);
        var recipe = new SpaceStationRecipe(new HashMap<>());
        GalacticraftRegistry.registerSpaceStation(new SpaceStationType(77, 0, recipe));
        assert OrbitalLanding.recipe(0) == recipe;
        assert OrbitalLanding.recipe(-28) == null;
        assert !OrbitalLanding.stationProviders(0);
        DimensionType.register("Orbit", "_orbit", 77, WorldProviderOverworldOrbit.class, false);
        DimensionType.register("StaticOrbit", "_orbit", 78, WorldProviderOverworldOrbit.class, true);
        assert OrbitalLanding.stationProviders(0);
        System.out.println("Earth station recipe, satellite and both orbit providers matched");
        var surface = new Surface();
        WorldUtil.registeredSpaceStations = new HashMap<>();
        GalacticraftRegistry.registerTeleportType(net.minecraft.world.WorldProviderSurface.class,
                new micdoodle8.mods.galacticraft.core.dimension.TeleportTypeOverworld());
        assert StationFlight.validSurface(surface, 0);
        assert !StationFlight.validSurface(null, 0);
        var moon = CelestialBody.builder("test:moon", "Moon", CelestialType.SATELLITE)
                .mass(1).radius(1).dimension("-28").build();
        CelestialRegistry.INSTANCE.register(moon);
        DimensionManager.registerDimension(-28, DimensionType.OVERWORLD);
        assert OrbitalLanding.hasSurface(moon.getId(), -28);
        assert !StationFlight.validSurface(surface, -28);
        DimensionManager.unregisterDimension(-28);
        assert !OrbitalLanding.hasSurface(moon.getId(), -28);
        System.out.println("Valid landing, mismatched world and removal after opening selection checked");
        micdoodle8.mods.galacticraft.core.util.ConfigManagerCore.staticLoadDimensions = new int[0];
        int destination = DimensionManager.getNextFreeDimId();
        var data = WorldUtil.createSpaceStation(surface, destination, 0, 77, 78, null);
        assert data != null && data.getHomePlanet() == 0;
        assert DimensionManager.isDimensionRegistered(destination);
        assert DimensionManager.getProviderType(destination).createDimension() instanceof WorldProviderOverworldOrbit;
        assert !StationFlight.registeredSurface(destination);
        System.out.println("GC created an orbit dimension " + destination + " and linked it to Earth");
    }
}
