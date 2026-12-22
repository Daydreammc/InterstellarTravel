package com.interstellartravel.math;

/** Pixel dimensions of the original nozzle, one repeatable hull and the nose cone. */
public final class RocketGeometry {
    private RocketGeometry() {}
    public static final int ENGINE = 16, SECTION = 16, HEAD = 59;
    public static int bottom(int section) { return ENGINE + section * SECTION; }
    public static float height(int sections) { return (bottom(sections) + HEAD) / 16f; }
    // The glazing spans pixels 13..23 above the first layer of the nose.
    public static double cockpitEyes(int sections) { return (bottom(sections) + 18) / 16.0; }
    public static int sectionAt(double y) { return (int)Math.floor((y * 16 - ENGINE) / SECTION); }
}
