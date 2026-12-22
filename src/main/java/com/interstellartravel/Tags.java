package com.interstellartravel;

/**
 * 模组常量。
 */
public final class Tags {

    private Tags() {}

    public static final String MODID = "interstellar_travel";
    public static final String MODNAME = "Interstellar Travel";
    public static final String VERSION = "0.3.4";
    public static final String GROUP = "com.interstellartravel";

    public static final String CLIENT_PROXY = "com.interstellartravel.proxy.ClientProxy";
    public static final String SERVER_PROXY = "com.interstellartravel.proxy.CommonProxy";

    /** 依赖：星系（必选）、Cleanroom 由启动器保证。 */
    public static final String DEPENDENCIES = "required-after:galacticraftcore;"
            + "required-after:galacticraftplanets;"
            + "required-after:modularui@[3.3.0,);"
            + "after:gamestages;after:mekanism;after:crafttweaker;after:thermalfoundation;"
            + "after:draconicevolution;after:extraplanets";
}
