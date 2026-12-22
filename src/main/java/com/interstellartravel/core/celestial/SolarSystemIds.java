package com.interstellartravel.core.celestial;

/** Names exported by Galacticraft for the built-in solar system. */
public final class SolarSystemIds {
    private SolarSystemIds() {}

    public static boolean isSol(String id) {
        return "galacticraft:sol".equals(id) || "galacticraft:solar_system".equals(id);
    }

    public static String system(String id) {
        return id == null || isSol(id) ? CelestialRegistry.DEFAULT_STAR_SYSTEM_ID : id;
    }

    public static String body(String id) {
        if (id == null) return null;
        return switch (id) {
            case "galacticraft:sol", "galacticraft:sun" -> CelestialRegistry.SUN_ID;
            case "galacticraft:overworld", "galacticraft:earth" -> CelestialRegistry.EARTH_ID;
            case "galacticraft:moon" -> CelestialRegistry.MOON_ID;
            case "galacticraft:mercury", "galacticraft:venus", "galacticraft:mars",
                 "galacticraft:jupiter", "galacticraft:saturn", "galacticraft:uranus",
                 "galacticraft:neptune" -> "interstellar_travel:" + id.substring(id.indexOf(':') + 1);
            default -> id;
        };
    }
}
