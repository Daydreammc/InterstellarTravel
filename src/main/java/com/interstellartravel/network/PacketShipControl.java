package com.interstellartravel.network;

import io.netty.buffer.ByteBuf;

import net.minecraftforge.fml.common.network.simpleimpl.IMessage;
import net.minecraftforge.fml.common.network.simpleimpl.MessageContext;

/**
 * 客户端 -> 服务端：飞船控制器操作。
 *
 * <p>对应设定文档 11.1 飞船控制器 GUI 与「十四、按键绑定」的油门 / 转向输入：</p>
 * <ul>
 *   <li>前进 / 后退油门（W / S，渐变）</li>
 *   <li>向上 / 向下油门（↑ / ↓，渐变）</li>
 *   <li>左右平移（A / D，固定为 1）</li>
 *   <li>角速度（Q / E，渐变）</li>
 *   <li>空格停泊请求（文档 4.9 / 11.3：距星球中心 ≤ 2R 时按住空格自动停泊）</li>
 * </ul>
 *
 * <p>服务端是权威：这里只上传「玩家的意图」，真正的物理推进在
 * {@code ShipRegistry.tickAll()} 里做。</p>
 */
public class PacketShipControl extends PacketBase {

    /** 控制目标飞船；{@code null} 表示玩家当前所在的飞船。 */
    private String shipUuid;
    private float throttleForward;
    private float throttleVertical;
    private float angularVelocity;
    private float strafe;
    private boolean requestDock;

    public PacketShipControl() {}

    public PacketShipControl(String shipUuid, float throttleForward, float throttleVertical,
                             float angularVelocity, float strafe, boolean requestDock) {
        this.shipUuid = shipUuid;
        this.throttleForward = throttleForward;
        this.throttleVertical = throttleVertical;
        this.angularVelocity = angularVelocity;
        this.strafe = strafe;
        this.requestDock = requestDock;
    }

    /** 只请求停泊（空格键）。 */
    public static PacketShipControl dockRequest(String shipUuid) {
        return new PacketShipControl(shipUuid, 0.0F, 0.0F, 0.0F, 0.0F, true);
    }

    /* =====================================================================
     *  序列化
     * ===================================================================== */

    @Override
    public void fromBytes(ByteBuf buf) {
        this.shipUuid = safeReadString(buf);
        this.throttleForward = buf.readFloat();
        this.throttleVertical = buf.readFloat();
        this.angularVelocity = buf.readFloat();
        this.strafe = buf.readFloat();
        this.requestDock = buf.readBoolean();
    }

    @Override
    public void toBytes(ByteBuf buf) {
        safeWriteString(buf, shipUuid);
        buf.writeFloat(throttleForward);
        buf.writeFloat(throttleVertical);
        buf.writeFloat(angularVelocity);
        buf.writeFloat(strafe);
        buf.writeBoolean(requestDock);
    }

    /* =====================================================================
     *  处理
     * ===================================================================== */

    @Override
    protected void handleServer(MessageContext ctx) {
        if (ctx.getServerHandler() == null || ctx.getServerHandler().player == null) {
            return;
        }
        final net.minecraft.entity.player.EntityPlayerMP player = ctx.getServerHandler().player;
        runOnServerThread(ctx, new Runnable() {
            @Override
            public void run() {
                applyOnServer(player);
            }
        });
    }

    /** 服务端主线程：把玩家意图落到飞船对象上。 */
    private void applyOnServer(net.minecraft.entity.player.EntityPlayerMP player) {
        if (!(player.openContainer instanceof com.interstellartravel.inventory.ContainerController controller)
                || controller.isStarChartMode() || !controller.canInteractWith(player) || controller.getTile()==null) return;
        final com.interstellartravel.api.ship.IShip ship = controller.getTile().getShip();
        if (ship!=null && shipUuid!=null && !shipUuid.isEmpty() && !shipUuid.equals(ship.getUuid().toString())) return;
        if (ship == null || ship.getStatus()==com.interstellartravel.api.ship.ShipStatus.TRAVELING) {
            return;
        }
        // 只有主人 / 组员能操控（文档 1.4 可见性判定）
        if (!ship.isVisibleTo(player.getUniqueID())) {
            return;
        }
        controller.getTile().applyControlInput(throttleForward, throttleVertical, strafe, angularVelocity, 0, requestDock);
    }

    private com.interstellartravel.api.ship.IShip resolveShip(
            net.minecraft.entity.player.EntityPlayerMP player) {
        if (shipUuid != null && !shipUuid.isEmpty()) {
            try {
                final com.interstellartravel.api.ship.IShip ship =
                        com.interstellartravel.core.ship.ShipRegistry.INSTANCE
                                .get(java.util.UUID.fromString(shipUuid));
                if (ship != null) {
                    return ship;
                }
            } catch (IllegalArgumentException ignored) {
                // UUID 非法，回落到「玩家所在飞船」
            }
        }
        // TODO(星系): 玩家站在飞船里时应当通过飞船控制器方块的 capability 反查飞船，
        //             这里先按「该玩家拥有的第一艘成型飞船」兜底。
        return com.interstellartravel.core.ship.ShipRegistry.INSTANCE
                .getFirstFormedOf(player.getUniqueID());
    }

    /* =====================================================================
     *  读取
     * ===================================================================== */

    public String getShipUuid() { return shipUuid; }
    public float getThrottleForward() { return throttleForward; }
    public float getThrottleVertical() { return throttleVertical; }
    public float getAngularVelocity() { return angularVelocity; }
    public float getStrafe() { return strafe; }
    public boolean isDockRequest() { return requestDock; }
}
