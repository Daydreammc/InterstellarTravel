package com.interstellartravel.network;

import com.interstellartravel.InterstellarTravel;
import com.interstellartravel.Tags;

import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraftforge.fml.common.network.NetworkRegistry;
import net.minecraftforge.fml.common.network.simpleimpl.IMessage;
import net.minecraftforge.fml.common.network.simpleimpl.IMessageHandler;
import net.minecraftforge.fml.common.network.simpleimpl.MessageContext;
import net.minecraftforge.fml.common.network.simpleimpl.SimpleNetworkWrapper;
import net.minecraftforge.fml.relauncher.Side;

/**
 * 网络通道（设定文档 7.1 三维地图同步 / 11.1 控制器控制 / 6.5 火箭状态同步）。
 *
 * <p>使用一个 {@link SimpleNetworkWrapper}，所有包都继承 {@link PacketBase}，
 * 由 {@link PacketBase#handle(MessageContext)} 按 {@code ctx.side} 分派。</p>
 */
public final class PacketHandler {

    private PacketHandler() {}

    /** 通道名（1.12.2 协议版本在 {@link #init()} 里统一给出）。 */
    public static final String CHANNEL_NAME = Tags.MODID;

    /** 协议版本：包结构不兼容时 +1。 */
    public static final String PROTOCOL_VERSION = "1";

    private static SimpleNetworkWrapper network;
    private static boolean initialised;

    /* 判别号：从 0 开始，顺序必须与 registerMessage 的调用顺序一致。 */
    private static final int ID_SHIP_CONTROL = 0;
    private static final int ID_CELESTIAL_SYNC = 1;
    private static final int ID_OPEN_GUI = 2;
    private static final int ID_ROCKET_UPDATE = 3;

    /* =====================================================================
     *  初始化
     * ===================================================================== */

    /** 由 {@code InterstellarTravel.preInit} 调用。重复调用安全。 */
    public static void init() {
        if (initialised) {
            return;
        }
        initialised = true;
        network = NetworkRegistry.INSTANCE.newSimpleChannel(CHANNEL_NAME);

        // 客户端 -> 服务端
        register(ID_SHIP_CONTROL, PacketShipControl.class, Side.SERVER);
        // 服务端 -> 客户端
        register(ID_CELESTIAL_SYNC, PacketCelestialSync.class, Side.CLIENT);
        register(ID_OPEN_GUI, PacketOpenGui.class, Side.CLIENT);
        register(ID_ROCKET_UPDATE, PacketRocketUpdate.class, Side.CLIENT);
        register(4, PacketLandingMenu.class, Side.CLIENT);
        register(5, PacketLandingAction.class, Side.SERVER);
        register(6, PacketStarEditor.class, Side.CLIENT);
        register(7, PacketStarEditor.Request.class, Side.SERVER);

        if (InterstellarTravel.logger != null) {
            InterstellarTravel.logger.debug("网络通道 {} 已初始化，协议版本 {}",
                    CHANNEL_NAME, PROTOCOL_VERSION);
        }
    }

    private static void register(int discriminator, Class<? extends PacketBase> clazz, Side side) {
        network.registerMessage(new Dispatcher(clazz), clazz, discriminator, side);
    }

    /** 通用 handler：把包转交给 {@link PacketBase#handle(MessageContext)}。 */
    private static final class Dispatcher implements IMessageHandler<PacketBase, IMessage> {

        private final Class<? extends PacketBase> clazz;

        Dispatcher(Class<? extends PacketBase> clazz) {
            this.clazz = clazz;
        }

        @Override
        public IMessage onMessage(PacketBase message, MessageContext ctx) {
            if (message == null) {
                return null;
            }
            try {
                message.handle(ctx);
            } catch (Throwable t) {
                if (InterstellarTravel.logger != null) {
                    InterstellarTravel.logger.error("处理网络包 {} 失败", clazz.getSimpleName(), t);
                }
            }
            return null; // 不需要回包
        }
    }

    public static SimpleNetworkWrapper channel() {
        if (network == null) {
            throw new IllegalStateException("网络通道尚未初始化（PacketHandler.init 未执行）");
        }
        return network;
    }

    public static boolean isInitialised() {
        return initialised && network != null;
    }

    /* =====================================================================
     *  发送
     * ===================================================================== */

    /** 客户端 -> 服务端。 */
    public static void sendToServer(Object msg) {
        final IMessage message = cast(msg);
        if (message == null || network == null) {
            return;
        }
        network.sendToServer(message);
    }

    /** 服务端 -> 指定玩家。 */
    public static void sendToPlayer(Object msg, EntityPlayerMP player) {
        final IMessage message = cast(msg);
        if (message == null || network == null || player == null) {
            return;
        }
        network.sendTo(message, player);
    }

    /** 服务端 -> 全部玩家。 */
    public static void sendToAll(Object msg) {
        final IMessage message = cast(msg);
        if (message == null || network == null) {
            return;
        }
        network.sendToAll(message);
    }

    /** 服务端 -> 某个维度的全部玩家。 */
    public static void sendToDimension(Object msg, int dim) {
        final IMessage message = cast(msg);
        if (message == null || network == null) {
            return;
        }
        network.sendToDimension(message, dim);
    }

    /** 服务端 -> 某个坐标附近的全部玩家（文档 6.5：火箭状态只需发给看得到的人）。 */
    public static void sendToAllAround(Object msg, NetworkRegistry.TargetPoint point) {
        final IMessage message = cast(msg);
        if (message == null || network == null || point == null) {
            return;
        }
        network.sendToAllAround(message, point);
    }

    /**
     * 允许 API 使用者传入自己的 {@link IMessage}。
     *
     * <p>本模组自己的包都继承 {@link PacketBase}；其它模组若要用同一个通道发自定义包，
     * 只要自己注册过判别号即可。</p>
     */
    private static IMessage cast(Object msg) {
        if (msg instanceof IMessage) {
            return (IMessage) msg;
        }
        if (InterstellarTravel.logger != null) {
            InterstellarTravel.logger.error("尝试发送非 IMessage 对象：{}",
                    msg == null ? "null" : msg.getClass().getName());
        }
        return null;
    }

    /* =====================================================================
     *  便捷方法
     * ===================================================================== */

    /** 把一个 GUI 打开请求发给玩家（服务端 -> 客户端）。 */
    public static void openGui(EntityPlayerMP player, int guiId, int x, int y, int z) {
        sendToPlayer(new PacketOpenGui(guiId, x, y, z), player);
    }

    /** 把全部天体同步给某个玩家（文档 7.1：进服 / 打开三维地图时）。 */
    public static void syncCelestials(EntityPlayerMP player) {
        sendToPlayer(PacketCelestialSync.ofAll(), player);
    }
}
