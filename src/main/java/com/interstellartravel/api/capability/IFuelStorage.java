package com.interstellartravel.api.capability;

/**
 * 燃料存储能力（设定文档 4.6）。
 *
 * <p>单位一律为 mB，容量用 long（霍尔推进器的 RF 存储上限同样是 Long.MAX_VALUE）。</p>
 */
public interface IFuelStorage {

    long getFuel();

    void setFuel(long fuelMb);

    long getMaxFuel();

    /** 增加燃料，返回实际接受的数量。 */
    long receiveFuel(long amount);

    /** 抽取燃料，返回实际抽出的数量。 */
    long extractFuel(long amount);

    /** 该容器接受的燃料流体名（例如 {@code galacticraft:fuel}）。 */
    String getFuelType();

    /** 燃料密度 t/mB。 */
    double getFuelDensity();

    default double getFuelFraction() {
        final long max = getMaxFuel();
        return max <= 0L ? 0.0D : (double) getFuel() / (double) max;
    }
}
