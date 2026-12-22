package com.interstellartravel.core.celestial;

import com.interstellartravel.InterstellarTravel;
import com.interstellartravel.api.celestial.ICelestialBody;
import com.interstellartravel.config.ConfigFiles;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import com.interstellartravel.api.celestial.TerrainPreset;
import com.interstellartravel.world.gen.PlanetTerrain;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.HashMap;
import java.util.Set;
import java.util.stream.Collectors;
import com.interstellartravel.api.celestial.IStarSystem;

/** The title screen and server use the same per-installation definitions. */
public final class StarSystemStore {
    private StarSystemStore() {}

    private static final Map<String,IStarSystem> owned = new HashMap<>();

    private static Path fileFor(Path dir, String id) {
        return dir.resolve(UUID.nameUUIDFromBytes(id.getBytes(StandardCharsets.UTF_8)) + ".json");
    }

    private static boolean editorDefinition(StarSystemDraft draft) {
        if (draft.id == null || !draft.id.startsWith(StarSystemDraft.PREFIX)
                || !(draft.id + "_star").equals(draft.primary)) return false;
        String key = draft.id.substring(StarSystemDraft.PREFIX.length());
        try { return UUID.fromString(key).toString().equals(key); }
        catch (IllegalArgumentException badId) { return false; }
    }

    public static boolean canDelete(IStarSystem system) {
        return system != null && owned.get(system.getId()) == system
                && CelestialRegistry.INSTANCE.getStarSystem(system.getId()) == system;
    }

    public static void delete(String id) throws IOException {
        delete(directory(), id);
    }

    static void delete(Path dir, String id) throws IOException {
        var registry = CelestialRegistry.INSTANCE;
        if (!canDelete(registry.getStarSystem(id)))
            throw new IllegalArgumentException("只能删除本模组编辑器创建的恒星系");
        Path file = fileFor(dir,id);
        if (!Files.isRegularFile(file,LinkOption.NOFOLLOW_LINKS))
            throw new IllegalArgumentException("未找到该恒星系的配置");
        var saved = StarSystemDraft.parse(Files.readString(file));
        if (!id.equals(saved.id) || !editorDefinition(saved))
            throw new IllegalArgumentException("恒星系配置与选中项不符");
        Set<String> ids = registry.getByStarSystem(id).stream().map(ICelestialBody::getId)
                .collect(Collectors.toSet());
        if (!ids.equals(saved.bodies.stream().map(b -> b.id).collect(Collectors.toSet())))
            throw new IllegalArgumentException("恒星系的天体列表已改变，请重新加载");
        var terrain = PlanetTerrain.resolve(registry.getAll(), List.of(), ids);
        // Keep a recoverable copy, outside the *.json loader. Never touch world directories.
        Files.move(file, file.resolveSibling(file.getFileName() + "." + UUID.randomUUID() + ".deleted"));
        registry.unregisterEditorSystem(id);
        owned.remove(id);
        PlanetTerrain.install(terrain);
    }

    // Retain added bodies and manual terrain choices from previously saved GC Sol definitions.
    // Never replace the Sun's physics or the name and centre of the built-in solar system.
    private static StarSystemDraft mergeSol(StarSystemDraft source) {
        var registry = CelestialRegistry.INSTANCE;
        var merged = StarSystemDraft.from(registry.getStarSystem(CelestialRegistry.DEFAULT_STAR_SYSTEM_ID));
        for (var body : source.bodies) {
            body.id = body.id.equals(source.primary) ? merged.primary : SolarSystemIds.body(body.id);
            body.parent = source.primary.equals(body.parent) ? merged.primary : SolarSystemIds.body(body.parent);
            var existing = merged.find(body.id);
            if (existing == null) merged.bodies.add(body);
            else if (body.terrainPreset != TerrainPreset.DEFAULT) existing.terrainPreset = body.terrainPreset;
        }
        return merged;
    }

    private static Path directory() {
        return ConfigFiles.file("star_systems", null).toPath();
    }

    public static void load() {
        try {
            load(directory());
        } catch (IOException e) {
            InterstellarTravel.logger.error("无法读取恒星系目录", e);
        }
    }

    static void load(Path dir) throws IOException {
        if (Files.isDirectory(dir)) {
            try (var files = Files.list(dir)) {
                Path solar = fileFor(dir,CelestialRegistry.DEFAULT_STAR_SYSTEM_ID);
                var ordered = files.filter(f -> f.getFileName().toString().endsWith(".json"))
                        .sorted(java.util.Comparator.comparing((Path f) -> f.equals(solar)).thenComparing(Path::toString))
                        .toList();
                for (Path file : ordered) {
                    try {
                        var draft = StarSystemDraft.parse(Files.readString(file));
                        if (SolarSystemIds.isSol(draft.id)) draft = mergeSol(draft);
                        apply(draft, validate(draft), file.equals(fileFor(dir,draft.id)));
                    } catch (RuntimeException | IOException e) {
                        InterstellarTravel.logger.error("无法加载恒星系 " + file.getFileName(), e);
                    }
                }
            }
        }
        CelestialRegistry.INSTANCE.refreshPositions();
    }

    public static void save(StarSystemDraft draft) throws IOException {
        save(directory(), draft);
    }

    static void save(Path dir, StarSystemDraft draft) throws IOException {
        if (draft.id == null || draft.removed == null)
            throw new IllegalArgumentException("恒星系定义不完整");
        Files.createDirectories(dir);
        Path target = fileFor(dir,draft.id);
        if (Files.exists(target)) {
            var old = StarSystemDraft.parse(Files.readString(target));
            if (!draft.id.equals(old.id)) throw new IllegalArgumentException("恒星系编号冲突");
            for (String id : old.removed) if (draft.find(id) == null) draft.removed.add(id);
        }
        var definition = validate(draft);
        Path temp = Files.createTempFile(dir, "system-", ".tmp");
        try {
            Files.writeString(temp, draft.json());
            try {
                Files.move(temp, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } catch (AtomicMoveNotSupportedException unavailable) {
                Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING);
            }
        } finally {
            Files.deleteIfExists(temp);
        }
        apply(draft, definition, true);
        CelestialRegistry.INSTANCE.refreshPositions();
    }

    private record Definition(List<ICelestialBody> bodies, Map<Integer,TerrainPreset> terrain) {}

    private static Definition validate(StarSystemDraft draft) {
        if (SolarSystemIds.isSol(draft.id)) throw new IllegalArgumentException("请在太阳系中编辑星系天体");
        var bodies = draft.preview();
        var registry = CelestialRegistry.INSTANCE;
        for (var body : bodies) {
            var existing = registry.get(body.getId());
            if (existing != null && (!draft.id.equals(existing.getStarSystemId()) || existing.getType() != body.getType()))
                throw new IllegalArgumentException("天体编号或类型冲突");
        }
        for (String id : draft.removed) {
            var existing = registry.get(id);
            if (existing != null && !draft.id.equals(existing.getStarSystemId()))
                throw new IllegalArgumentException("不能删除其他恒星系的天体");
        }
        return new Definition(bodies, PlanetTerrain.resolve(registry.getAll(), bodies, draft.removed));
    }

    private static void apply(StarSystemDraft draft, Definition definition, boolean canonicalFile) {
        var registry = CelestialRegistry.INSTANCE;
        for (String id : draft.removed) registry.unregister(id);
        var previous = registry.getStarSystem(draft.id);
        boolean editor = canonicalFile && editorDefinition(draft) && (previous == null || canDelete(previous));
        var system = draft.system();
        registry.registerStarSystem(system);
        if (editor) owned.put(draft.id,system);
        else owned.remove(draft.id);
        for (var body : definition.bodies()) {
            var old = registry.get(body.getId());
            if (old == null || old.getOrbitPhase() != body.getOrbitPhase())
                registry.setMeanAnomaly(body.getId(), body.getOrbitPhase());
            registry.registerOrReplace(body);
        }
        PlanetTerrain.install(definition.terrain());
    }
}
