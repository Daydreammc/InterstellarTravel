package com.interstellartravel.api.fuel;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 燃料白名单注册表（设定文档 3.1 / 15.3）。
 */
public final class FuelRegistry {

    public static final FuelRegistry INSTANCE = new FuelRegistry();

    private final Map<String, IFuelType> byId = new LinkedHashMap<String, IFuelType>();

    private FuelRegistry() {
        registerDefaults();
    }

    /* ------------------------------------------------------------------
     *  默认白名单（对应 fuel.allowedFuels）
     * ------------------------------------------------------------------ */

    private void registerDefaults() {
        register(new SimpleFuelType("galacticraft:fuel", "星系燃油",
                Arrays.asList("galacticraft:fuel", "fuel", "fuelgc"), 0.001D, 0xE0A030));
        register(new SimpleFuelType("thermalfoundation:refined_fuel", "精炼燃油",
                Arrays.asList("thermalfoundation:refined_fuel", "refined_fuel"), 0.0012D, 0xD07020));
    }

    /* ------------------------------------------------------------------
     *  注册
     * ------------------------------------------------------------------ */

    public synchronized void register(IFuelType fuel) {
        if (fuel == null || fuel.getId() == null) {
            throw new IllegalArgumentException("fuel 与 id 都不能为 null");
        }
        byId.put(fuel.getId(), fuel);
    }

    public synchronized IFuelType unregister(String id) {
        return byId.remove(id);
    }

    public IFuelType get(String id) {
        return byId.get(id);
    }

    public Collection<IFuelType> getAll() {
        return Collections.unmodifiableCollection(byId.values());
    }

    /* ------------------------------------------------------------------
     *  查询
     * ------------------------------------------------------------------ */

    /** 按流体名查找燃料；找不到返回 null。 */
    public IFuelType find(String fluidName) {
        for (IFuelType fuel : byId.values()) {
            if (fuel.matches(fluidName)) {
                return fuel;
            }
        }
        return null;
    }

    private final java.util.Set<String> configured = new java.util.LinkedHashSet<>(
            Arrays.asList("galacticraft:fuel", "thermalfoundation:refined_fuel"));

    public void configureFuels(String[] names) {
        configured.clear();
        for (String name : names) {
            if (!name.trim().isEmpty()) configured.add(name.trim());
        }
    }

    /** 内置燃料可按 ID 或具体流体名启用，保留其他模组 API 的独立注册。 */
    public boolean isAllowed(String fluidName) {
        if (configured.contains(fluidName)) return true;
        IFuelType fuel = find(fluidName);
        if (fuel == null) return false;
        String id = fuel.getId();
        return configured.contains(id) || (!"galacticraft:fuel".equals(id) && !"thermalfoundation:refined_fuel".equals(id));
    }

    /** 查询质量配置中的密度，没有专用值时回退至调用方提供的密度。 */
    public double configuredDensity(String fluidName, double fallback) {
        IFuelType fuel = find(fluidName);
        double base = fuel == null ? fallback : com.interstellartravel.config.MassConfig.fuelDensity(fuel.getId(), fallback);
        return com.interstellartravel.config.MassConfig.fuelDensity(fluidName, base);
    }

    public double densityOf(String fluidName, double fallback) {
        final IFuelType fuel = find(fluidName);
        double base = fuel == null ? fallback : com.interstellartravel.config.MassConfig.fuelDensity(fuel.getId(), fuel.getDensity());
        return com.interstellartravel.config.MassConfig.fuelDensity(fluidName, base);
    }

    /** 全部允许的流体名（用于提示玩家）。 */
    public List<String> allowedFluidNames() {
        final java.util.Set<String> names = new java.util.LinkedHashSet<>(configured);
        for (IFuelType fuel : byId.values()) {
            for (String name : fuel.getFluidNames()) if (isAllowed(name)) names.add(name);
        }
        return Collections.unmodifiableList(new ArrayList<>(names));
    }

    /* ------------------------------------------------------------------ */

    /** {@link IFuelType} 的简单实现。 */
    public static final class SimpleFuelType implements IFuelType {
        private final String id;
        private final String displayName;
        private final List<String> fluidNames;
        private final double density;
        private final int color;

        public SimpleFuelType(String id, String displayName, List<String> fluidNames,
                              double density, int color) {
            this.id = id;
            this.displayName = displayName;
            this.fluidNames = Collections.unmodifiableList(new ArrayList<String>(fluidNames));
            this.density = density;
            this.color = color;
        }

        @Override public String getId() { return id; }
        @Override public String getDisplayName() { return displayName; }
        @Override public List<String> getFluidNames() { return fluidNames; }
        @Override public double getDensity() { return density; }
        @Override public int getColor() { return color; }
    }
}
