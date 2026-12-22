package com.interstellartravel.network;

import io.netty.buffer.ByteBuf;
import java.util.ArrayList;
import java.util.List;
import net.minecraftforge.fml.common.network.simpleimpl.MessageContext;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/** Only the display data goes to the client. The server retains the ordered destinations. */
public final class PacketLandingMenu extends PacketBase {
    public static final int MAX_ROWS = 6;
    public record Row(String name, boolean shared) {}
    public long token;
    public boolean closed, canCreate, original, fromShip, planetFirst;
    public int page, pages = 1;
    public String home = "", notice = "", createHint = "";
    public List<Row> rows = List.of();

    @Override public void toBytes(ByteBuf buf) {
        buf.writeLong(token).writeBoolean(closed);
        if (closed) return;
        buf.writeBoolean(canCreate).writeBoolean(original).writeBoolean(fromShip).writeBoolean(planetFirst);
        buf.writeInt(page).writeInt(pages);
        safeWriteString(buf, home);
        safeWriteString(buf, notice);
        safeWriteString(buf, createHint);
        buf.writeInt(rows.size());
        for (Row row : rows) {
            safeWriteString(buf, row.name());
            buf.writeBoolean(row.shared());
        }
    }

    @Override public void fromBytes(ByteBuf buf) {
        token = buf.readLong();
        closed = buf.readBoolean();
        if (closed) return;
        canCreate = buf.readBoolean();
        original = buf.readBoolean();
        fromShip = buf.readBoolean();
        planetFirst = buf.readBoolean();
        page = buf.readInt();
        pages = buf.readInt();
        if (page < 0 || page >= pages) throw new IllegalArgumentException("Invalid landing page");
        home = safeReadString(buf);
        notice = safeReadString(buf);
        createHint = safeReadString(buf);
        int count = buf.readInt();
        if (count < 0 || count > MAX_ROWS) throw new IllegalArgumentException("Invalid landing list size");
        var entries = new ArrayList<Row>(count);
        for (int i = 0; i < count; i++) entries.add(new Row(safeReadString(buf), buf.readBoolean()));
        rows = List.copyOf(entries);
    }

    @Override @SideOnly(Side.CLIENT)
    protected void handleClient(MessageContext ctx) {
        runOnClientThread(ctx, () -> com.interstellartravel.client.gui.GuiOrbitalLanding.receive(this));
    }
}
