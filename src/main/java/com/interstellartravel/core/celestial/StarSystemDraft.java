package com.interstellartravel.core.celestial;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.interstellartravel.api.celestial.*;
import java.util.*;

/** Detached, editable definition. IDs, including those supplied by other mods, survive renames. */
public final class StarSystemDraft {
    private static final Gson JSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
    public String id, name, primary, prefix;
    public double x, y, z, boundary;
    public List<Body> bodies = new ArrayList<>();
    public Set<String> removed = new LinkedHashSet<>();

    public static final class Body {
        public String id, name, parent, texture, dimension, stage;
        public CelestialType type;
        public TerrainPreset terrainPreset = TerrainPreset.DEFAULT;
        public double mass, radius, orbit, focus, phase, extent, pressure;
        public double offsetX, offsetY, offsetZ;
        public int direction = 1;
        public boolean corrosive;

        private static Body copy(ICelestialBody source, StarSystemDraft system) {
            Body b = new Body();
            b.id = source.getId();
            b.name = source.getDisplayName();
            b.type = source.getType();
            b.parent = source.getParentId();
            if (b.type == CelestialType.PLANET && (b.parent == null || b.parent.isEmpty())) b.parent = system.primary;
            b.mass = source.getMass();
            b.radius = source.getRadius();
            b.orbit = source.getSemiMajorAxis();
            b.focus = source.getFocalDistance();
            b.phase = source.getOrbitPhase();
            b.direction = source.getOrbitDirection();
            b.extent = source.getRadialExtent();
            b.texture = source.getTexture();
            b.dimension = source.getDimensionId();
            b.terrainPreset = source.getTerrainPreset();
            b.stage = source.getGameStage();
            b.pressure = source.getPressure();
            b.corrosive = source.isCorrosive();
            if (!b.type.hasParent() && !b.id.equals(system.primary)) {
                b.offsetX = source.getX() - system.x;
                b.offsetY = source.getY() - system.y;
                b.offsetZ = source.getZ() - system.z;
            }
            return b;
        }

        private ICelestialBody build(StarSystemDraft system) {
            return CelestialBody.builder(id, name, type).starSystem(system.id).parent(parent)
                    .position(system.x + offsetX, system.y + offsetY, system.z + offsetZ)
                    .mass(mass).radius(radius).orbit(orbit, focus, direction).orbitPhase(phase)
                    .radialExtent(extent).texture(texture).dimension(dimension).terrainPreset(terrainPreset).gameStage(stage)
                    .pressure(pressure).corrosive(corrosive).build();
        }
    }

    static final String PREFIX = "interstellar_travel:system_";

    public static StarSystemDraft create() {
        StarSystemDraft d = new StarSystemDraft();
        d.id = PREFIX + UUID.randomUUID();
        d.name = "自定义星系";
        d.prefix = "space:system_100";
        d.x = 120.5; d.y = 35; d.z = -80;
        d.primary = d.id + "_star";
        d.addStar();
        return d;
    }

    private void addStar() {
        Body star = new Body();
        star.id = primary;
        star.type = CelestialType.STAR;
        star.name = "中心恒星";
        star.mass = 10000;
        star.radius = 10;
        star.texture = "galacticraftcore:textures/gui/celestialbodies/sun.png";
        bodies.add(star);
    }

    public static StarSystemDraft from(IStarSystem system) {
        StarSystemDraft d = new StarSystemDraft();
        d.id = system.getId();
        d.name = system.getDisplayName();
        d.prefix = system.getDimensionPrefix();
        d.x = system.getCenterX(); d.y = system.getCenterY(); d.z = system.getCenterZ();
        d.boundary = system.getBoundaryRadius();
        var sources = CelestialRegistry.INSTANCE.getByStarSystem(d.id);
        d.primary = sources.stream().filter(b -> b.getType() == CelestialType.STAR)
                .map(ICelestialBody::getId).min(Comparator.comparing(i -> !i.equals(system.getCentralBodyId())))
                .orElse(d.id + "_star");
        for (var source : sources) d.bodies.add(Body.copy(source, d));
        if (d.find(d.primary) == null) d.addStar();
        return d;
    }

    public Body find(String key) {
        for (Body b : bodies) if (Objects.equals(b.id, key)) return b;
        return null;
    }

    public List<Body> children(String parent, CelestialType type) {
        return bodies.stream().filter(b -> b.type == type && (Objects.equals(b.parent, parent)
                || (type.usesRadialParkingOrbit() && b.parent == null && primary.equals(parent)))).toList();
    }

    public Body add(String parent, CelestialType type, String label) {
        var siblings = children(parent, type);
        Body b = new Body();
        b.id = "interstellar_travel:body_" + UUID.randomUUID();
        b.name = label + (siblings.size() + 1);
        b.type = type;
        b.parent = parent;
        double step = type == CelestialType.SATELLITE ? 0.05 : 0.5;
        double next = siblings.stream().mapToDouble(a -> Math.max(a.orbit, a.extent)).max().orElse(0) + step;
        if (type.usesRadialParkingOrbit()) b.extent = next;
        else {
            b.mass = b.radius = type == CelestialType.SATELLITE ? 0.25 : 1.0;
            b.orbit = next;
            b.phase = siblings.size() * 2.399963229728653;
        }
        bodies.add(b);
        return b;
    }

    public void remove(Body target) {
        if (target.id.equals(primary)) throw new IllegalArgumentException("不能删除中心恒星");
        removed.add(target.id);
        boolean changed;
        do {
            changed = false;
            for (Body b : bodies) if (removed.contains(b.parent)) changed |= removed.add(b.id);
        } while (changed);
        bodies.removeIf(b -> removed.contains(b.id));
    }

    public String json() { return JSON.toJson(this); }
    public static StarSystemDraft parse(String data) {
        StarSystemDraft draft = JSON.fromJson(data, StarSystemDraft.class);
        if (draft == null) throw new IllegalArgumentException("空的恒星系定义");
        return draft;
    }

    private static boolean finite(double... numbers) {
        for (double v : numbers) if (!Double.isFinite(v)) return false;
        return true;
    }

    public List<ICelestialBody> preview() {
        if (id == null || id.isBlank() || name == null || name.isBlank() || primary == null
                || !finite(x,y,z,boundary) || boundary < 0 || bodies == null || removed == null
                || bodies.size() > 512) throw new IllegalArgumentException("请检查恒星系名称、中心、边界和天体数量");
        Map<String, ICelestialBody> index = new LinkedHashMap<>();
        for (Body b : bodies) {
            if (b == null || b.type == null || b.id == null || b.id.isBlank() || index.containsKey(b.id)
                    || removed.contains(b.id) || b.name == null || b.name.isBlank())
                throw new IllegalArgumentException("天体名称为空或编号重复");
            if (b.terrainPreset == null || (!b.type.hasSurface() && b.terrainPreset != TerrainPreset.DEFAULT))
                throw new IllegalArgumentException(b.name + " 的地形预设无效");
            if (!finite(b.mass,b.radius,b.orbit,b.focus,b.phase,b.extent,b.pressure,b.offsetX,b.offsetY,b.offsetZ)
                    || (b.type.isMassive() && (b.mass <= 0 || b.radius <= 0))
                    || (b.type.hasParent() && (b.orbit <= 0 || b.focus < 0 || b.focus >= b.orbit))
                    || b.extent < 0 || Math.abs(b.direction) != 1)
                throw new IllegalArgumentException(b.name + " 的质量、半径或轨道参数无效");
            index.put(b.id, b.build(this));
        }
        if (!index.containsKey(primary) || index.get(primary).getType() != CelestialType.STAR)
            throw new IllegalArgumentException("缺少中心恒星");
        for (var type : List.of(CelestialType.PLANET, CelestialType.SATELLITE)) {
            for (var b : index.values()) if (b.getType() == type) {
                var parent = index.get(b.getParentId());
                if (parent == null || !type.canOrbit(parent.getType()))
                    throw new IllegalArgumentException(b.getDisplayName() + " 缺少所属天体");
                CelestialRegistry.placeOnOrbit(b, parent, b.getOrbitPhase());
            }
        }
        return List.copyOf(index.values());
    }

    public IStarSystem system() {
        double edge = boundary;
        if (edge == 0) {
            edge = 1;
            for (Body b : bodies) edge = Math.max(edge, 1.25 * Math.max(b.orbit + b.focus, b.extent));
        }
        return new StarSystem(id, name, primary, x,y,z,edge,prefix);
    }
}
