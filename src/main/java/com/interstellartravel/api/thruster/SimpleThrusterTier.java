package com.interstellartravel.api.thruster;

/**
 * {@link IThrusterTier} 的简单实现。
 */
public class SimpleThrusterTier implements IThrusterTier {

    private final String id;
    private final int index;
    private final double thrustMultiplier;
    private final double efficiencyMultiplier;
    private final double speedLimit;
    private final boolean unlimitedSpeed;
    private final String unlocalizedName;

    public SimpleThrusterTier(String id, int index, double thrustMultiplier,
                              double efficiencyMultiplier, double speedLimit,
                              boolean unlimitedSpeed) {
        this(id, index, thrustMultiplier, efficiencyMultiplier, speedLimit, unlimitedSpeed,
             "item.interstellar_travel.thruster." + id.toLowerCase(java.util.Locale.ROOT));
    }

    public SimpleThrusterTier(String id, int index, double thrustMultiplier,
                              double efficiencyMultiplier, double speedLimit,
                              boolean unlimitedSpeed, String unlocalizedName) {
        this.id = id;
        this.index = index;
        this.thrustMultiplier = thrustMultiplier;
        this.efficiencyMultiplier = efficiencyMultiplier;
        this.speedLimit = speedLimit;
        this.unlimitedSpeed = unlimitedSpeed;
        this.unlocalizedName = unlocalizedName;
    }

    @Override public String getId() { return id; }
    @Override public int getIndex() { return index; }
    @Override public double getThrustMultiplier() { return thrustMultiplier; }
    @Override public double getEfficiencyMultiplier() { return efficiencyMultiplier; }
    @Override public double getSpeedLimit() { return speedLimit; }
    @Override public boolean isUnlimitedSpeed() { return unlimitedSpeed; }
    @Override public String getTranslationKey() { return unlocalizedName; }

    @Override
    public String toString() {
        return "ThrusterTier{" + id + ", thrust=" + thrustMultiplier + "x, speed="
                + (unlimitedSpeed ? "∞" : speedLimit + " Au/s") + "}";
    }
}
