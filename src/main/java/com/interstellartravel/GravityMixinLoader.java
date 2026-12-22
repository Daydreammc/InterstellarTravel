package com.interstellartravel;

import java.util.List;
import zone.rong.mixinbooter.ILateMixinLoader;

/** Galacticraft is a mod target, so load its mixin after discovery. */
public final class GravityMixinLoader implements ILateMixinLoader {
    @Override
    public List<String> getMixinConfigs() {
        return List.of("mixins.interstellar_travel.gravity.json");
    }
}
