package com.interstellartravel.network;

import io.netty.buffer.ByteBuf;

import net.minecraftforge.fml.common.network.simpleimpl.IMessage;
import net.minecraftforge.fml.common.network.simpleimpl.MessageContext;
import net.minecraftforge.fml.relauncher.Side;

/**
 * 网络包基类。
 *
 * <p>约定（整个 {@code network} 包都遵守）：</p>
 * <ol>
 *   <li>包本身只做<b>序列化</b>与<b>分发</b>；</li>
 *   <li>真正的副作用由 {@link #handleServer(MessageContext)} /
 *       {@link #handleClient(MessageContext)} 实现，二者在包自己的类里；</li>
 *   <li><b>只在客户端存在的类</b>（GUI、渲染器）必须在 {@code @SideOnly(Side.CLIENT)}
 *       的方法里引用，否则专用服务器加载时会 {@code NoClassDefFoundError}。</li>
 * </ol>
 *
 * <p>{@link #runOnClientThread} 负责把客户端逻辑切回主线程执行——Forge 的网络
 * 回调运行在 Netty 线程上，直接操作世界 / GUI 会引发并发问题。</p>
 */
public abstract class PacketBase implements IMessage {

    @Override
    public abstract void fromBytes(ByteBuf buf);

    @Override
    public abstract void toBytes(ByteBuf buf);

    /**
     * 按 {@code ctx.side} 分派（约定：{@code PacketHandler} 里注册的 handler 直接
     * 调用本方法，不需要各自判断方向）。
     */
    public void handle(MessageContext ctx) {
        if (ctx == null || ctx.side == null) {
            return;
        }
        if (ctx.side == Side.SERVER) {
            handleServer(ctx);
        } else {
            handleClient(ctx);
        }
    }

    /** 服务端处理（客户端 -> 服务端）。默认什么都不做。 */
    protected void handleServer(MessageContext ctx) {
        // 由子类覆写
    }

    /**
     * 客户端处理（服务端 -> 客户端）。默认什么都不做。
     *
     * <p>实现时请用 {@link #runOnClientThread(MessageContext, Runnable)} 包一层。</p>
     */
    protected void handleClient(MessageContext ctx) {
        // 由子类覆写
    }

    /* =====================================================================
     *  线程切换
     * ===================================================================== */

    /**
     * 在客户端主线程执行一段逻辑。
     *
     * <p>{@code Minecraft} 是纯客户端类，因此本方法整体标了
     * {@code @SideOnly(Side.CLIENT)}，只能从同样是 {@code @SideOnly(Side.CLIENT)}
     * 的方法里调用。</p>
     */
    @net.minecraftforge.fml.relauncher.SideOnly(Side.CLIENT)
    protected static void runOnClientThread(MessageContext ctx, Runnable task) {
        if (ctx == null || ctx.side != Side.CLIENT) {
            return;
        }
        net.minecraft.client.Minecraft.getMinecraft().addScheduledTask(task);
    }

    /**
     * 在服务端主线程执行一段逻辑（服务端回调本身已经在主线程，这里只是为了显式表达意图）。
     */
    protected static void runOnServerThread(MessageContext ctx, Runnable task) {
        if (ctx == null || ctx.side != Side.SERVER) {
            return;
        }
        final net.minecraft.server.MinecraftServer server =
                ctx.getServerHandler().player.getServer();
        if (server == null) {
            task.run();
            return;
        }
        server.addScheduledTask(task);
    }

    /* =====================================================================
     *  工具
     * ===================================================================== */

    /** 写字符串（长度前缀由 writeString 自己带）。 */
    protected static void safeWriteString(ByteBuf buf, String value) {
        net.minecraftforge.fml.common.network.ByteBufUtils.writeUTF8String(buf,
                value == null ? "" : value);
    }

    protected static String safeReadString(ByteBuf buf) {
        return net.minecraftforge.fml.common.network.ByteBufUtils.readUTF8String(buf);
    }
}
