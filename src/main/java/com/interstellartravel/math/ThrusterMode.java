package com.interstellartravel.math;

/** Relative to the original full output and fuel cost per unit impulse. */
public enum ThrusterMode {
    NORMAL(0.1, 0.5), OVERCLOCK(0.5, 1.0);

    public final double output;
    public final double costPerImpulse;

    ThrusterMode(double output, double costPerImpulse) {
        this.output = output;
        this.costPerImpulse = costPerImpulse;
    }

    public double fuelEquivalent(double thrust) { return thrust * costPerImpulse; }
    public double demand(double original) { return original * output * costPerImpulse; }
}
