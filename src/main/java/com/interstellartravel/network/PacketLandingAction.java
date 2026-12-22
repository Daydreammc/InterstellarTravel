package com.interstellartravel.network;

import com.interstellartravel.compat.galacticraft.OrbitalLanding;
import io.netty.buffer.ByteBuf;
import net.minecraftforge.fml.common.network.simpleimpl.MessageContext;

public final class PacketLandingAction extends PacketBase {
    public static final int REFRESH = -1, CREATE = -2, RETURN = -3, ORIGINAL = -4, PREVIOUS = -5, NEXT = -6;
    private long token;
    private int action;

    public PacketLandingAction() {}
    public PacketLandingAction(long token, int action) { this.token = token; this.action = action; }
    @Override public void toBytes(ByteBuf buf) { buf.writeLong(token).writeInt(action); }
    @Override public void fromBytes(ByteBuf buf) { token = buf.readLong(); action = buf.readInt(); }
    @Override protected void handleServer(MessageContext ctx) {
        runOnServerThread(ctx, () -> OrbitalLanding.choose(ctx.getServerHandler().player, token, action));
    }
}
