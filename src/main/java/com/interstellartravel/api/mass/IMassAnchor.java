package com.interstellartravel.api.mass;

import net.minecraft.block.state.IBlockState;

/** For a machine made of several placed blocks, exactly one part carries its registered mass. */
public interface IMassAnchor {
    boolean carriesMachineMass(IBlockState state);
}
