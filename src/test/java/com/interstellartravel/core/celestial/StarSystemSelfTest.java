package com.interstellartravel.core.celestial;

import com.interstellartravel.api.celestial.CelestialType;
import java.nio.file.*;
import com.interstellartravel.compat.galacticraft.GalacticraftCompat;
import com.interstellartravel.compat.galacticraft.GalacticraftPlanetLoader;
import com.interstellartravel.network.PacketStarEditor;
import io.netty.buffer.Unpooled;
import com.interstellartravel.api.celestial.TerrainPreset;
import net.minecraft.nbt.NBTTagCompound;

/** Run outside a world. All files are written to a temporary configuration directory. */
public final class StarSystemSelfTest {
    private static void check(boolean ok, String label) {
        if (!ok) throw new AssertionError(label);
    }

    public record Solar(String key) {
        public String getTranslationKey() { return "solarsystem." + key; }
    }
    public record Planet(String bodyName, Solar system, int dimension) {
        public Solar getParentSolarSystem() { return system; }
        public int getDimensionID() { return dimension; }
        public String getName() { return bodyName; }
    }
    public record Moon(String bodyName, Planet planet) {
        public Planet getParentPlanet() { return planet; }
        public String getName() { return bodyName; }
        public int getDimensionID() { return -28; }
    }

    private static void solarImport(Path dir) throws Exception {
        var registry = CelestialRegistry.INSTANCE;
        int systemCount = registry.getStarSystems().size();
        var sol = new Solar("sol");
        var earth = new Planet("overworld",sol,0);
        var mars = new Planet("mars",sol,-29);
        var moon = new Moon("moon",earth);
        String system = GalacticraftCompat.resolveStarSystemId(earth);
        check(system.equals(CelestialRegistry.DEFAULT_STAR_SYSTEM_ID),"Sol mapped to solar system");
        check(GalacticraftCompat.resolveStarSystemId(new Planet("alien",new Solar("other"),25))
                .equals("galacticraft:other"),"independent addon system");
        var oldMars = registry.get("interstellar_travel:mars");
        var mappedMars = GalacticraftPlanetLoader.fromGalacticraft(mars,system);
        check(mappedMars.getId().equals(oldMars.getId()) && mappedMars.getMass()==oldMars.getMass()
                && mappedMars.getSemiMajorAxis()==oldMars.getSemiMajorAxis(),"Mars physics");
        check(GalacticraftPlanetLoader.dimensionIdOf(mappedMars.getId()) == -29,"Mars landing dimension");
        registry.registerOrReplace(mappedMars);
        registry.registerOrReplace(GalacticraftPlanetLoader.fromGalacticraft(earth,"galacticraft:sol"));
        var mappedMoon = GalacticraftPlanetLoader.fromGalacticraft(moon,null);
        check(mappedMoon.getParentId().equals(CelestialRegistry.EARTH_ID),"canonical lunar parent");
        registry.registerOrReplace(mappedMoon);
        check(registry.get("galacticraft:moon") == registry.get(CelestialRegistry.MOON_ID),"old destination alias");
        var extra = GalacticraftPlanetLoader.fromGalacticraft(new Planet("pluto",sol,-70),system);
        check(extra.getParentId().equals(CelestialRegistry.SUN_ID),"extra planet orbits existing Sun");
        registry.registerOrReplace(extra);
        var legacy = StarSystemDraft.create();
        legacy.id = "galacticraft:sol";
        legacy.name = "solarsystem.sol";
        legacy.find(legacy.primary).id = legacy.primary = "galacticraft:sol";
        var legacyEarth = legacy.add(legacy.primary,CelestialType.PLANET,"overworld");
        legacyEarth.id = "galacticraft:overworld";
        var legacyMoon = legacy.add(legacyEarth.id,CelestialType.SATELLITE,"moon");
        legacyMoon.id = "galacticraft:moon";
        legacyMoon.terrainPreset = TerrainPreset.ICE;
        Files.writeString(dir.resolve("old-sol.json"),legacy.json());
        StarSystemStore.load(dir);
        check(registry.getStarSystems().size()==systemCount && registry.getStarSystem("galacticraft:sol")==null,
                "old Sol file must not restore duplicate");
        var draft = StarSystemDraft.from(registry.getStarSystem(system));
        check(draft.children(draft.primary,CelestialType.PLANET).size()==9,"no duplicate planets");
        check(draft.find(CelestialRegistry.MOON_ID).terrainPreset == TerrainPreset.ICE,"manual override retained");
        check(draft.find(CelestialRegistry.EARTH_ID).pressure == 1,"Earth retained");
        draft.preview();
    }

    private static void deletion(Path dir,StarSystemDraft created) throws Exception {
        var registry = CelestialRegistry.INSTANCE;
        var system = registry.getStarSystem(created.id);
        check(StarSystemStore.canDelete(system),"editor-created system");
        var other = new StarSystem("galacticraft:other","Other","galacticraft:otherstar",0,0,0,1,"other");
        registry.registerStarSystem(other);
        var reply = new PacketStarEditor();
        reply.rows = PacketStarEditor.catalogue();
        var buf = Unpooled.buffer();
        try {
            reply.toBytes(buf);
            var received = new PacketStarEditor();
            received.fromBytes(buf);
            check(received.rows.equals(reply.rows) && received.rows.stream().filter(PacketStarEditor.Row::deletable)
                    .map(PacketStarEditor.Row::id).toList().equals(java.util.List.of(created.id)),"only editor row deletable");
        } finally { buf.release(); }
        for (String id : java.util.List.of(other.getId(),CelestialRegistry.DEFAULT_STAR_SYSTEM_ID,
                "galacticraft:sol","interstellar_travel:system_fake","../bad")) {
            try {
                StarSystemStore.delete(dir,id);
                throw new AssertionError("deleted protected system");
            } catch (IllegalArgumentException expected) {}
        }
        StarSystemStore.delete(dir,created.id);
        check(registry.getStarSystem(created.id)==null && registry.getByStarSystem(created.id).isEmpty(),
                "delete system and all children");
        check(!StarSystemStore.canDelete(system),"stale handle");
        StarSystemStore.load(dir);
        check(registry.getStarSystem(created.id)==null && registry.getStarSystem(other.getId())==other,
                "no restoration on reload, addon retained");
        check(registry.contains(CelestialRegistry.EARTH_ID),"solar system retained");
    }

    public static void main(String[] args) throws Exception {
        net.minecraft.init.Bootstrap.register();
        var registry = CelestialRegistry.INSTANCE;
        registry.init();
        Path dir = Files.createTempDirectory("star-editor-test");
        try {
            StarSystemStore.load(dir);
            long time = registry.getOrbitWorldTime();
            var d = StarSystemDraft.from(registry.getStarSystem(CelestialRegistry.DEFAULT_STAR_SYSTEM_ID));
            check(d.children(d.primary,CelestialType.PLANET).size() == 8,"all planets");
            var earth = d.find(CelestialRegistry.EARTH_ID);
            var moon = d.find(CelestialRegistry.MOON_ID);
            check(moon.parent.equals(earth.id),"moon parent");
            String texture = earth.texture;
            NBTTagCompound old = new NBTTagCompound();
            registry.saveToNBT(old);
            d.x = 100;
            d.name = "太阳系改";
            earth.name = "地球改";
            earth.radius = 2; earth.mass = 42; earth.orbit = 30;
            moon.name = "新月"; moon.orbit = .2;
            var newMoon = d.add(earth.id,CelestialType.SATELLITE,"卫星");
            newMoon.phase = Math.PI/2;
            newMoon.orbit = 0.5;
            var b = d.add(d.primary,CelestialType.PLANET,"行星");
            var c = d.add(b.id,CelestialType.SATELLITE,"卫星");
            d = StarSystemDraft.parse(d.json());
            check(registry.get(earth.id).getMass()==32,"no live change from preview");
            StarSystemStore.save(dir,d);
            registry.loadFromNBT(old);
            check(registry.getStarSystems().size()==1,"rename retains ID");
            check(registry.get(earth.id).getX()==130 && registry.get(earth.id).getMass()==42,"edited planet position");
            check(registry.get(earth.id).getTexture().equals(texture) && registry.get(earth.id).getRadius()==2,"metadata");
            check(Math.abs(registry.get(newMoon.id).getZ()-.5)<1e-9,"satellite position");
            check(registry.getSatellitesOf(earth.id).size()==2,"satellite added");
            d.remove(d.find(b.id));
            StarSystemStore.save(dir,d);
            check(!registry.contains(b.id) && !registry.contains(c.id),"remove subtree");
            registry.unregister(newMoon.id);
            StarSystemStore.load(dir);
            check(registry.contains(newMoon.id) && registry.get(earth.id).getDisplayName().equals("地球改"),"reload");
            d.find(moon.id).orbit = -2;
            try {
                StarSystemStore.save(dir,d);
                throw new AssertionError("invalid orbit saved");
            } catch (IllegalArgumentException expected) {}
            check(registry.get(moon.id).getSemiMajorAxis()==.2,"reject invalid edit");
            var created = StarSystemDraft.create();
            var child = created.add(created.primary,CelestialType.PLANET,"行星");
            var satellite = created.add(child.id,CelestialType.SATELLITE,"卫星");
            created.find(created.primary).terrainPreset = TerrainPreset.VOLCANIC;
            child.terrainPreset = TerrainPreset.PLAINS;
            satellite.terrainPreset = TerrainPreset.ICE;
            StarSystemStore.save(dir,created);
            check(registry.getSatellitesOf(child.id).size()==1,"new system");
            registry.unregister(satellite.id);
            StarSystemStore.load(dir);
            var roundtrip = StarSystemDraft.from(registry.getStarSystem(created.id));
            check(roundtrip.find(created.primary).terrainPreset == TerrainPreset.VOLCANIC &&
                    roundtrip.find(child.id).terrainPreset == TerrainPreset.PLAINS &&
                    roundtrip.find(satellite.id).terrainPreset == TerrainPreset.ICE,"terrain survives reload");
            check(StarSystemDraft.parse(created.json().replace("ICE","BAD_PRESET")).find(satellite.id)
                    .terrainPreset == null,"unknown preset distinct from default");
            check(registry.getOrbitWorldTime()==time,"preview must not advance time");
            deletion(dir,created);
            Path legacy = Files.createTempDirectory("star-editor-legacy");
            try {
                solarImport(legacy);
            } finally {
                Files.deleteIfExists(legacy.resolve("old-sol.json"));
                Files.delete(legacy);
            }
            System.out.println("Star systems: editing, protected deletion, network list, Sol merge and GC mapping passed");
        } finally {
            try (var files = Files.list(dir)) {
                for (var path : files.toList()) Files.delete(path);
            }
            Files.delete(dir);
        }
    }
}
