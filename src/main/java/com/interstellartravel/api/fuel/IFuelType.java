package com.interstellartravel.api.fuel;

import java.util.List;

/**
 * 一种被本模组接受的燃料（设定文档 4.6 / 3.1 燃料白名单）。
 *
 * <p>白名单由配置文件 {@code fuel.allowedFuels} 给出默认值，
 * 其它模组可以注册额外的 {@link IFuelType}，
 * 或监听 {@code FuelWhitelistEvent} 动态放行。</p>
 */
public interface IFuelType {

    /** 唯一 id，例如 {@code galacticraft:fuel}。 */
    String getId();

    /** 显示名（语言 key 或原文）。 */
    String getDisplayName();

    /** 匹配用的流体 / 液体名列表（大小写不敏感）。 */
    List<String> getFluidNames();

    /** 燃料密度 t/mB（文档 4.6）。 */
    double getDensity();

    /** GUI 进度条颜色，0xRRGGBB。 */
    default int getColor() {
        return 0x3F76E4;
    }

    /** 该流体名是否属于本燃料。 */
    default boolean matches(String fluidName) {
        if (fluidName == null) {
            return false;
        }
        for (String name : getFluidNames()) {
            if (name.equalsIgnoreCase(fluidName)) {
                return true;
            }
        }
        return false;
    }
}
