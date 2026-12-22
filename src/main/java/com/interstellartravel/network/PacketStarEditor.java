package com.interstellartravel.network;

import com.interstellartravel.config.Config;
import com.interstellartravel.core.celestial.CelestialRegistry;
import com.interstellartravel.core.celestial.StarSystemDraft;
import com.interstellartravel.core.celestial.StarSystemStore;
import io.netty.buffer.ByteBuf;
import java.io.IOException;
import java.util.*;
import net.minecraftforge.fml.common.network.simpleimpl.MessageContext;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/** The server owns the catalogue in game. Never delete a multiplayer client's local configuration. */
public final class PacketStarEditor extends PacketBase {
    public record Row(String id, String name, boolean deletable) {}
    public long token;
    public String deleted = "", definition = "", error = "";
    public List<Row> rows = List.of();

    public static List<Row> catalogue() {
        return CelestialRegistry.INSTANCE.getStarSystems().stream()
                .map(s -> new Row(s.getId(),s.getDisplayName(),StarSystemStore.canDelete(s)))
                .sorted(Comparator.comparing(Row::id)).toList();
    }

    @Override public void toBytes(ByteBuf buf) {
        buf.writeLong(token);
        safeWriteString(buf, deleted);
        safeWriteString(buf, error);
        ClientPackets.writeString(buf, definition);
        buf.writeInt(rows.size());
        for (var row : rows) {
            safeWriteString(buf,row.id());
            safeWriteString(buf,row.name());
            buf.writeBoolean(row.deletable());
        }
    }

    @Override public void fromBytes(ByteBuf buf) {
        token = buf.readLong();
        deleted = safeReadString(buf);
        error = safeReadString(buf);
        definition = ClientPackets.readString(buf);
        int count = buf.readInt();
        if (count < 0 || count > 16384) throw new IllegalArgumentException("Invalid star system list size");
        var result = new ArrayList<Row>(count);
        for (int i=0;i<count;i++) result.add(new Row(safeReadString(buf),safeReadString(buf),buf.readBoolean()));
        rows = List.copyOf(result);
    }

    @Override @SideOnly(Side.CLIENT)
    protected void handleClient(MessageContext ctx) {
        runOnClientThread(ctx, () -> com.interstellartravel.client.gui.GuiStarSystemEditor.receive(this));
    }

    public static final class Request extends PacketBase {
        public static final int LIST = 0, OPEN = 1, DELETE = 2;
        private long token;
        private int action;
        private String id;
        public Request() {}
        public Request(long token, int action, String id) {
            this.token = token;
            this.action = action;
            this.id = id;
        }

        @Override public void toBytes(ByteBuf buf) {
            buf.writeLong(token).writeByte(action);
            safeWriteString(buf,id);
        }

        @Override public void fromBytes(ByteBuf buf) {
            token = buf.readLong();
            action = buf.readUnsignedByte();
            id = safeReadString(buf);
        }

        @Override protected void handleServer(MessageContext ctx) {
            var player = ctx.getServerHandler().player;
            runOnServerThread(ctx, () -> {
                var reply = new PacketStarEditor();
                reply.token = token;
                if (!Config.starSystemEditorEnabled || !player.canUseCommand(2,"interstellartravel")) {
                    reply.error = "恒星系编辑器已禁用或没有管理权限";
                } else try {
                    if (action == DELETE) {
                        StarSystemStore.delete(id);
                        reply.deleted = id;
                        for (var online : player.getServer().getPlayerList().getPlayers())
                            PacketHandler.sendToPlayer(PacketCelestialSync.ofVisible(online),online);
                    } else if (action == OPEN) {
                        var system = CelestialRegistry.INSTANCE.getStarSystem(id);
                        if (system == null) throw new IllegalArgumentException("恒星系已不存在");
                        String json = StarSystemDraft.from(system).json();
                        if (json.getBytes(java.nio.charset.StandardCharsets.UTF_8).length > 1000000)
                            throw new IllegalArgumentException("恒星系数据过大");
                        reply.definition = json;
                    } else if (action != LIST) return;
                } catch (IllegalArgumentException invalid) {
                    reply.error = invalid.getMessage();
                } catch (IOException | RuntimeException failure) {
                    reply.error = "操作失败，请检查恒星系配置";
                }
                if (reply.definition.isEmpty() && Config.starSystemEditorEnabled
                        && player.canUseCommand(2,"interstellartravel")) reply.rows = catalogue();
                PacketHandler.sendToPlayer(reply,player);
            });
        }
    }
}
