package com.interstellartravel.network;

import io.netty.buffer.ByteBuf;

import net.minecraftforge.fml.common.network.simpleimpl.MessageContext;

/**
 * 服务端 -> 客户端：请求客户端打开某个 GUI。
 *
 * <p>GUI 编号见 {@code com.interstellartravel.core.GuiIds}（设定文档 11.1 ~ 11.9）。</p>
 *
 * <p>为什么要专门发一个包，而不是服务端直接 {@code player.openGui}：
 * 服务端 {@code openGui} 只能打开「方块 / 实体绑定」的容器；三维地图、恒星系编辑器、
 * 自定义方块编辑器这些<b>没有方块载体</b>的界面（文档 11.5 / 11.6 / 11.7）需要这个包。</p>
 */
public class PacketOpenGui extends PacketBase {

    private int guiId;
    private int x;
    private int y;
    private int z;

    public PacketOpenGui() {}

    public PacketOpenGui(int guiId) {
        this(guiId, 0, 0, 0);
    }

    public PacketOpenGui(int guiId, int x, int y, int z) {
        this.guiId = guiId;
        this.x = x;
        this.y = y;
        this.z = z;
    }

    /* =====================================================================
     *  序列化
     * ===================================================================== */

    @Override
    public void fromBytes(ByteBuf buf) {
        this.guiId = buf.readInt();
        this.x = buf.readInt();
        this.y = buf.readInt();
        this.z = buf.readInt();
    }

    @Override
    public void toBytes(ByteBuf buf) {
        buf.writeInt(guiId);
        buf.writeInt(x);
        buf.writeInt(y);
        buf.writeInt(z);
    }

    /* =====================================================================
     *  处理
     * ===================================================================== */

    @Override
    @net.minecraftforge.fml.relauncher.SideOnly(net.minecraftforge.fml.relauncher.Side.CLIENT)
    protected void handleClient(MessageContext ctx) {
        if (ctx.side != net.minecraftforge.fml.relauncher.Side.CLIENT) {
            return;
        }
        runOnClientThread(ctx, new Runnable() {
            @Override
            public void run() {
                final net.minecraft.client.Minecraft mc = net.minecraft.client.Minecraft.getMinecraft();
                if (mc.player == null || mc.world == null) {
                    return;
                }
                final net.minecraft.client.gui.GuiScreen screen =
                        createClientGui(mc, guiId, new net.minecraft.util.math.BlockPos(x, y, z));
                if (screen != null) {
                    mc.displayGuiScreen(screen);
                }
            }
        });
    }

    /**
     * 按 GUI 编号创建客户端界面。
     *
     * <p>所有直接引用客户端 GUI 类的代码都集中在这一个
     * {@code @SideOnly(Side.CLIENT)} 方法里，专用服务器加载本类时不会碰到它们。</p>
     *
     * @return 要显示的界面；编号无效或前置条件不满足时返回 {@code null}
     */
    @net.minecraftforge.fml.relauncher.SideOnly(net.minecraftforge.fml.relauncher.Side.CLIENT)
    private static net.minecraft.client.gui.GuiScreen createClientGui(
            net.minecraft.client.Minecraft mc, int guiId, net.minecraft.util.math.BlockPos pos) {
        final net.minecraft.entity.player.EntityPlayer player = mc.player;
        switch (guiId) {
            case com.interstellartravel.core.GuiIds.NAVIGATION:
                return new com.interstellartravel.client.gui.GuiNavigation(
                        com.interstellartravel.client.gui.GuiController.lastControllerPos());
            case com.interstellartravel.core.GuiIds.STAR_MAP:
                return new com.interstellartravel.client.gui.GuiStarMap(
                        null, com.interstellartravel.client.gui.GuiStarMap.MODE_OBSERVE);
            case com.interstellartravel.core.GuiIds.STAR_SYSTEM_EDITOR:
                return new com.interstellartravel.client.gui.GuiStarSystemEditor(null);
            case com.interstellartravel.core.GuiIds.CUSTOM_BLOCK_EDITOR:
                return new com.interstellartravel.client.gui.GuiCustomBlockEditor(null);
            case com.interstellartravel.core.GuiIds.SHIP_CALLER:
                return com.interstellartravel.client.gui.GuiShipCaller.forHeldItem();
            case com.interstellartravel.core.GuiIds.CONTROLLER:
            case com.interstellartravel.core.GuiIds.HALL_THRUSTER:
            case com.interstellartravel.core.GuiIds.ROCKET_PARTS_ASSEMBLER:
            case com.interstellartravel.core.GuiIds.ROCKET_ASSEMBLER:
            case com.interstellartravel.core.GuiIds.OXYGEN_MACHINE:
            case com.interstellartravel.core.GuiIds.ROCKET_UPGRADE_STATION:
            case com.interstellartravel.core.GuiIds.SPACE_STATION_CORE:
            case com.interstellartravel.core.GuiIds.CONTROLLER_SETTINGS:
                // 方块类容器：服务端用 player.openGui 打开即可，客户端这里只兜底。
                // TODO(客户端): 若确实需要由本包打开方块 GUI，请复用
                //               ModGuiHandler.getClientGuiElement(...) 的完整路由
                //               （它需要世界坐标处的 TileEntity 已经加载）。
                return null;
            default:
                return null;
        }
    }

    /* =====================================================================
     *  读取
     * ===================================================================== */

    public int getGuiId() { return guiId; }
    public int getX() { return x; }
    public int getY() { return y; }
    public int getZ() { return z; }
}
