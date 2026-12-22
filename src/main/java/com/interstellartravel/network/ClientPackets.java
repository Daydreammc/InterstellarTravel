package com.interstellartravel.network;

import io.netty.buffer.ByteBuf;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.fml.common.network.NetworkRegistry;
import net.minecraftforge.fml.common.network.simpleimpl.IMessage;
import net.minecraftforge.fml.common.network.simpleimpl.IMessageHandler;
import net.minecraftforge.fml.common.network.simpleimpl.MessageContext;
import net.minecraftforge.fml.common.network.simpleimpl.SimpleNetworkWrapper;

/**
 * GUI / 按键层的网络包集合（文档 11.x / 14）。
 *
 * <p>这些包由客户端 GUI 与按键产生，服务端执行；因为要在两侧都被加载，
 * 本类<b>不带 {@code @SideOnly}</b>，也不引用任何客户端类。</p>
 *
 * <h2>为什么自带一个通道</h2>
 * <p>{@link PacketHandler} 的判别号是<b>固定</b>的四条
 * （{@code ID_SHIP_CONTROL / ID_CELESTIAL_SYNC / ID_OPEN_GUI / ID_ROCKET_UPDATE}），
 * 且它的 {@code register(int, Class<? extends PacketBase>, Side)} 是私有的，
 * 因此这里不再往它里面塞包，而是用一个独立通道
 * {@value #CHANNEL_NAME}（协议版本 {@value #PROTOCOL_VERSION}）承载 GUI 层的包。
 * 这样两个通道互不影响，也不会与对端的判别号冲突。</p>
 *
 * <p>包内容：</p>
 * <ul>
 *   <li>{@link ControlPacket} —— 十四、油门 / 停泊请求（与
 *       {@code PacketShipControl} 互补：多了「方向上下调整」这一轴）；</li>
 *   <li>{@link ControllerSettingsPacket} —— 11.1 飞船名称 + 可见性（文档 4.11）；</li>
 *   <li>{@link HallThrusterLimitPacket} —— 11.4 最大 RF 消耗（文档 4.4）；</li>
 *   <li>{@link ShipCallerActionPacket} —— 11.8 呼叫器按钮（文档 7.4）；</li>
 *   <li>{@link CreateCustomBlockPacket} —— 11.5 自定义方块创建（文档 9.12）；</li>
 *   <li>{@link CreateStarSystemPacket} —— 11.6 恒星系创建和修改；</li>
 *   <li>{@link NavigatePacket} —— 11.2 导航目标。</li>
 * </ul>
 *
 * <p>注册入口 {@link #registerPackets()} 由 {@code KeyBindings.register()}
 * 在客户端 preInit 调用一次（在 {@code PacketHandler.init()} 之后）。</p>
 */
public final class ClientPackets {

    private ClientPackets() {}

    /** GUI / 按键包共用的通道名（与 {@link PacketHandler} 同一条通道）。 */
    public static final String CHANNEL_NAME = PacketHandler.CHANNEL_NAME;
    /** 协议版本：包结构不兼容时 +1。 */
    public static final String PROTOCOL_VERSION = "1";

    /*
     * 判别号：必须与 PacketHandler 里的 0~3 错开，因此从 16 起。
     * 全部包共用一条 SimpleNetworkWrapper，避免开第二条通道带来的额外握手与调试困难。
     */
    private static final int ID_BASE = 16;
    private static final int ID_CONTROL = ID_BASE;
    private static final int ID_CONTROLLER_SETTINGS = ID_BASE + 1;
    private static final int ID_HALL_LIMIT = ID_BASE + 2;
    private static final int ID_SHIP_CALLER = ID_BASE + 4;
    private static final int ID_CREATE_CUSTOM_BLOCK = ID_BASE + 5;
    private static final int ID_CREATE_STAR_SYSTEM = ID_BASE + 6;
    private static final int ID_NAVIGATE = ID_BASE + 7;

    private static SimpleNetworkWrapper channel;
    private static boolean registered;

    /** 注册全部包（复用 {@link PacketHandler} 的通道）。 */
    public static void registerPackets() {
        if (registered) {
            return;
        }
        try {
            channel = PacketHandler.channel();
            if (channel == null) {
                com.interstellartravel.InterstellarTravel.logger.warn(
                        "PacketHandler 尚未初始化，GUI / 按键包注册延后到下次调用");
                return;
            }
            channel.registerMessage(ControlPacket.Handler.class, ControlPacket.class,
                    ID_CONTROL, net.minecraftforge.fml.relauncher.Side.SERVER);
            channel.registerMessage(ControllerSettingsPacket.Handler.class,
                    ControllerSettingsPacket.class, ID_CONTROLLER_SETTINGS,
                    net.minecraftforge.fml.relauncher.Side.SERVER);
            channel.registerMessage(HallThrusterLimitPacket.Handler.class,
                    HallThrusterLimitPacket.class, ID_HALL_LIMIT,
                    net.minecraftforge.fml.relauncher.Side.SERVER);
            channel.registerMessage(ShipCallerActionPacket.Handler.class,
                    ShipCallerActionPacket.class, ID_SHIP_CALLER,
                    net.minecraftforge.fml.relauncher.Side.SERVER);
            channel.registerMessage(CreateCustomBlockPacket.Handler.class,
                    CreateCustomBlockPacket.class, ID_CREATE_CUSTOM_BLOCK,
                    net.minecraftforge.fml.relauncher.Side.SERVER);
            channel.registerMessage(CreateStarSystemPacket.Handler.class,
                    CreateStarSystemPacket.class, ID_CREATE_STAR_SYSTEM,
                    net.minecraftforge.fml.relauncher.Side.SERVER);
            channel.registerMessage(DetectionSettings.Handler.class, DetectionSettings.class,
                    ID_BASE+9,net.minecraftforge.fml.relauncher.Side.SERVER);
            channel.registerMessage(CancelAutopilot.Handler.class,CancelAutopilot.class,
                    ID_BASE+10,net.minecraftforge.fml.relauncher.Side.SERVER);
            channel.registerMessage(ControllerPage.Handler.class, ControllerPage.class,
                    ID_BASE + 8, net.minecraftforge.fml.relauncher.Side.SERVER);
            channel.registerMessage(LaunchRocket.Handler.class, LaunchRocket.class,
                    ID_BASE + 11, net.minecraftforge.fml.relauncher.Side.SERVER);
            channel.registerMessage(NavigatePacket.Handler.class, NavigatePacket.class,
                    ID_NAVIGATE, net.minecraftforge.fml.relauncher.Side.SERVER);
            registered = true;
        } catch (Throwable t) {
            com.interstellartravel.InterstellarTravel.logger.warn(
                    "注册 GUI / 按键网络通道 {} 失败", CHANNEL_NAME, t);
        }
    }

    /** 客户端 -> 服务端（通道未就绪时静默丢弃，保证不因网络问题崩游戏）。 */
    public static void sendToServer(IMessage message) {
        if (message == null || !registered) {
            return;
        }
        PacketHandler.sendToServer(message);
    }

    /** 通道是否已经建立。 */
    public static boolean isReady() {
        return registered && channel != null;
    }

    /* =====================================================================
     *  ByteBuf 工具
     * ===================================================================== */

    static void writeString(ByteBuf buf, String value) {
        final byte[] bytes = (value == null ? ""
                : value).getBytes(java.nio.charset.StandardCharsets.UTF_8);
        buf.writeInt(bytes.length);
        buf.writeBytes(bytes);
    }

    static String readString(ByteBuf buf) {
        final int length = Math.max(0, Math.min(1 << 20, buf.readInt()));
        final byte[] bytes = new byte[length];
        buf.readBytes(bytes);
        return new String(bytes, java.nio.charset.StandardCharsets.UTF_8);
    }

    static void writePos(ByteBuf buf, BlockPos pos) {
        buf.writeBoolean(pos != null);
        if (pos != null) {
            buf.writeInt(pos.getX());
            buf.writeInt(pos.getY());
            buf.writeInt(pos.getZ());
        }
    }

    static BlockPos readPos(ByteBuf buf) {
        return buf.readBoolean() ? new BlockPos(buf.readInt(), buf.readInt(), buf.readInt()) : null;
    }

    /* =====================================================================
     *  服务端反射工具
     * ===================================================================== */

    /**
     * 在服务端找到方块并调用候选方法名里第一个能匹配的方法。
     *
     * <p>本层不导入具体的 tile 类，字段 / 方法名由对端决定，因此这里按候选名反射；
     * 一个都匹配不上时静默忽略（不会让包处理抛异常）。</p>
     */
    static void applyToTile(EntityPlayer player, BlockPos pos, String[] methodNames,
                            Object... args) {
        if (player == null || pos == null) {
            return;
        }
        final TileEntity tile = player.world.getTileEntity(pos);
        if (tile == null) {
            return;
        }
        for (String name : methodNames) {
            if (invoke(tile, name, args)) {
                tile.markDirty();
                return;
            }
        }
    }

    /** 在 target（含父类）上找同名同参数个数的方法并调用。 */
    static boolean invoke(Object target, String name, Object[] args) {
        if (target == null || name == null) {
            return false;
        }
        Class<?> type = target.getClass();
        while (type != null && type != Object.class) {
            for (java.lang.reflect.Method method : type.getDeclaredMethods()) {
                if (!method.getName().equals(name)
                        || method.getParameterTypes().length != args.length) {
                    continue;
                }
                try {
                    method.setAccessible(true);
                    method.invoke(target, args);
                    return true;
                } catch (Throwable ignored) {
                    // 参数类型不匹配，试下一个重载
                }
            }
            type = type.getSuperclass();
        }
        return false;
    }

    /* =====================================================================
     *  十四、油门 / 停泊
     * ===================================================================== */

    public static class ControlPacket implements IMessage {

        public BlockPos pos;
        public float forward;
        public float vertical;
        public float strafe;
        public float angular;
        public float adjust;
        public boolean docking;

        public ControlPacket() {}

        public ControlPacket(BlockPos pos, double forward, double vertical, double strafe,
                             double angular, double adjust, boolean docking) {
            this.pos = pos;
            this.forward = (float) forward;
            this.vertical = (float) vertical;
            this.strafe = (float) strafe;
            this.angular = (float) angular;
            this.adjust = (float) adjust;
            this.docking = docking;
        }

        @Override
        public void fromBytes(ByteBuf buf) {
            this.pos = readPos(buf);
            this.forward = buf.readFloat();
            this.vertical = buf.readFloat();
            this.strafe = buf.readFloat();
            this.angular = buf.readFloat();
            this.adjust = buf.readFloat();
            this.docking = buf.readBoolean();
        }

        @Override
        public void toBytes(ByteBuf buf) {
            writePos(buf, this.pos);
            buf.writeFloat(this.forward);
            buf.writeFloat(this.vertical);
            buf.writeFloat(this.strafe);
            buf.writeFloat(this.angular);
            buf.writeFloat(this.adjust);
            buf.writeBoolean(this.docking);
        }

        public static class Handler implements IMessageHandler<ControlPacket, IMessage> {
            @Override
            public IMessage onMessage(final ControlPacket message, MessageContext ctx) {
                final EntityPlayerMP player = ctx.getServerHandler().player;
                player.getServerWorld().addScheduledTask(new Runnable() {
                    @Override
                    public void run() {
                        // 文档十四：按键快照 -> 服务端唯一入口
                        var tile=controllerAt(player,message.pos);
                        if (tile==null) return;
                        boolean open=player.openContainer instanceof com.interstellartravel.inventory.ContainerController controller
                                && controller.getTile()==tile && !controller.isStarChartMode();
                        if (open && tile.isOperational()) tile.applyControlInput(message.forward,message.vertical,message.strafe,
                                message.angular,message.adjust,message.docking);
                    }
                });
                return null;
            }
        }
    }

    /* =====================================================================
     *  11.1 控制器名称 / 可见性（文档 4.11）
     * ===================================================================== */

    public static class ControllerSettingsPacket implements IMessage {

        public BlockPos pos;
        public String name = "";
        public boolean isPublic;

        public ControllerSettingsPacket() {}

        public ControllerSettingsPacket(BlockPos pos, String name, boolean isPublic) {
            this.pos = pos;
            this.name = name == null ? "" : name;
            this.isPublic = isPublic;
        }

        @Override
        public void fromBytes(ByteBuf buf) {
            this.pos = readPos(buf);
            this.name = readString(buf);
            this.isPublic = buf.readBoolean();
        }

        @Override
        public void toBytes(ByteBuf buf) {
            writePos(buf, this.pos);
            writeString(buf, this.name);
            buf.writeBoolean(this.isPublic);
        }

        public static class Handler implements IMessageHandler<ControllerSettingsPacket, IMessage> {
            @Override
            public IMessage onMessage(final ControllerSettingsPacket message,
                                      MessageContext ctx) {
                final EntityPlayerMP player = ctx.getServerHandler().player;
                player.getServerWorld().addScheduledTask(new Runnable() {
                    @Override
                    public void run() {
                        var tile=controllerAt(player,message.pos);
                        if (tile!=null) {
                            if (message.name.length() > 32) return;
                        tile.setShipName(message.name);
                            tile.setShipPublic(message.isPublic);
                            var ship = tile.getShip();
                            if (ship != null) {
                                ship.setName(message.name);
                                ship.setPublic(message.isPublic);
                            }
                        }
                    }
                });
                return null;
            }
        }
    }

    /* =====================================================================
     *  11.4 霍尔推进器最大 RF 消耗（文档 4.4）
     * ===================================================================== */

    public static class HallThrusterLimitPacket implements IMessage {

        public BlockPos pos;
        public long maxRfPerTick;

        public HallThrusterLimitPacket() {}

        public HallThrusterLimitPacket(BlockPos pos, long maxRfPerTick) {
            this.pos = pos;
            this.maxRfPerTick = maxRfPerTick;
        }

        @Override
        public void fromBytes(ByteBuf buf) {
            this.pos = readPos(buf);
            this.maxRfPerTick = buf.readLong();
        }

        @Override
        public void toBytes(ByteBuf buf) {
            writePos(buf, this.pos);
            buf.writeLong(this.maxRfPerTick);
        }

        public static class Handler implements IMessageHandler<HallThrusterLimitPacket, IMessage> {
            @Override
            public IMessage onMessage(final HallThrusterLimitPacket message,
                                      MessageContext ctx) {
                final EntityPlayerMP player = ctx.getServerHandler().player;
                player.getServerWorld().addScheduledTask(new Runnable() {
                    @Override
                    public void run() {
                        // 文档 4.4：0 或空 = 无上限
                        applyToTile(player, message.pos,
                                new String[] { "setMaxRfPerTick", "setMaxRfConsumption",
                                        "setMaxRf" },
                                Long.valueOf(Math.max(0L, message.maxRfPerTick)));
                    }
                });
                return null;
            }
        }
    }

    /* =====================================================================
     *  11.8 飞船呼叫器（文档 7.4）
     * ===================================================================== */

    public static class ShipCallerActionPacket implements IMessage {

        public static final int ACTION_TELEPORT = 0;
        public static final int ACTION_ADD_FUEL = 1;
        public static final int ACTION_REFRESH = 2;

        public int action;
        public String shipUuid = "";

        public ShipCallerActionPacket() {}

        public ShipCallerActionPacket(int action, String shipUuid) {
            this.action = action;
            this.shipUuid = shipUuid == null ? "" : shipUuid;
        }

        @Override
        public void fromBytes(ByteBuf buf) {
            this.action = buf.readInt();
            this.shipUuid = readString(buf);
        }

        @Override
        public void toBytes(ByteBuf buf) {
            buf.writeInt(this.action);
            writeString(buf, this.shipUuid);
        }

        public static class Handler implements IMessageHandler<ShipCallerActionPacket, IMessage> {
            @Override
            public IMessage onMessage(final ShipCallerActionPacket message, MessageContext ctx) {
                final EntityPlayerMP player = ctx.getServerHandler().player;
                player.getServerWorld().addScheduledTask(new Runnable() {
                    @Override
                    public void run() {
                        // 权威实现由对端的呼叫器物品完成（文档 7.4）：
                        // 这里把请求交给玩家手持物品上名为 onCallerAction 的方法。
                        try {
                            final net.minecraft.item.ItemStack held = player.getHeldItemMainhand();
                            if (!held.isEmpty() && held.getItem() != null) {
                                invoke(held.getItem(), "onCallerAction",
                                        new Object[] { player, Integer.valueOf(message.action),
                                                message.shipUuid });
                            }
                        } catch (Throwable ignored) {
                            // 物品没有实现该接口时静默忽略
                        }
                    }
                });
                return null;
            }
        }
    }

    /* =====================================================================
     *  11.5 自定义方块创建（文档 9.12）
     * ===================================================================== */

    public static class CreateCustomBlockPacket implements IMessage {

        public String name = "";
        public String registryName = "";
        public double hardness = 2.0D;
        public int luminance;
        public String material = "STONE";
        public boolean transparent;
        public String texture = "";

        public CreateCustomBlockPacket() {}

        public CreateCustomBlockPacket(String name, String registryName, double hardness,
                                       int luminance, String material, boolean transparent,
                                       String texture) {
            this.name = name == null ? "" : name;
            this.registryName = registryName == null ? "" : registryName;
            this.hardness = hardness;
            this.luminance = luminance;
            this.material = material == null ? "STONE" : material;
            this.transparent = transparent;
            this.texture = texture == null ? "" : texture;
        }

        @Override
        public void fromBytes(ByteBuf buf) {
            this.name = readString(buf);
            this.registryName = readString(buf);
            this.hardness = buf.readDouble();
            this.luminance = buf.readInt();
            this.material = readString(buf);
            this.transparent = buf.readBoolean();
            this.texture = readString(buf);
        }

        @Override
        public void toBytes(ByteBuf buf) {
            writeString(buf, this.name);
            writeString(buf, this.registryName);
            buf.writeDouble(this.hardness);
            buf.writeInt(this.luminance);
            writeString(buf, this.material);
            buf.writeBoolean(this.transparent);
            writeString(buf, this.texture);
        }

        public static class Handler implements IMessageHandler<CreateCustomBlockPacket, IMessage> {
            @Override
            public IMessage onMessage(final CreateCustomBlockPacket message,
                                      MessageContext ctx) {
                final EntityPlayerMP player = ctx.getServerHandler().player;
                player.getServerWorld().addScheduledTask(new Runnable() {
                    @Override
                    public void run() {
                        if (!com.interstellartravel.config.Config.customBlockEditorEnabled) return;
                        // 文档 9.12：注册名 interstellar_travel:custom_*
                        if (!player.canUseCommand(2,"interstellartravel")) return;
                        com.interstellartravel.core.registry.ModBlocks.saveCustomBlockDefinition(
                                message.registryName,message.name,message.hardness,message.luminance,
                                message.material,message.transparent,message.texture);
                        player.sendMessage(new net.minecraft.util.text.TextComponentString("方块定义已保存，重启后加载。"));
                    }
                });
                return null;
            }
        }
    }

    /* =====================================================================
     *  11.6 恒星系创建和修改
     * ===================================================================== */

    public static class CreateStarSystemPacket implements IMessage {
        private String definition;

        public CreateStarSystemPacket() {}
        public CreateStarSystemPacket(String definition) { this.definition = definition; }
        @Override public void fromBytes(ByteBuf buf) { definition = readString(buf); }
        @Override public void toBytes(ByteBuf buf) { writeString(buf, definition); }

        public static class Handler implements IMessageHandler<CreateStarSystemPacket, IMessage> {
            @Override public IMessage onMessage(CreateStarSystemPacket message, MessageContext ctx) {
                EntityPlayerMP player = ctx.getServerHandler().player;
                player.getServerWorld().addScheduledTask(() -> {
                    if (!com.interstellartravel.config.Config.starSystemEditorEnabled
                            || !player.canUseCommand(2, "interstellartravel")) {
                        player.sendMessage(new net.minecraft.util.text.TextComponentString("恒星系编辑器已禁用或没有管理权限"));
                        return;
                    }
                    try {
                        var draft = com.interstellartravel.core.celestial.StarSystemDraft.parse(message.definition);
                        com.interstellartravel.core.celestial.StarSystemStore.save(draft);
                        for (EntityPlayerMP online : player.getServer().getPlayerList().getPlayers())
                            PacketHandler.sendToPlayer(PacketCelestialSync.ofVisible(online), online);
                        player.sendMessage(new net.minecraft.util.text.TextComponentString("恒星系已保存：" + draft.name));
                    } catch (IllegalArgumentException invalid) {
                        player.sendMessage(new net.minecraft.util.text.TextComponentString("保存失败：" + invalid.getMessage()));
                    } catch (RuntimeException | java.io.IOException invalid) {
                        player.sendMessage(new net.minecraft.util.text.TextComponentString("保存失败，请检查天体参数与配置目录"));
                    }
                });
                return null;
            }
        }
    }

    public static class DetectionSettings implements IMessage {
        private BlockPos pos;
        private int speed;
        public DetectionSettings() {}
        public DetectionSettings(BlockPos pos,int speed) { this.pos=pos; this.speed=speed; }
        public void fromBytes(ByteBuf buf) { pos=readPos(buf); speed=buf.readInt(); }
        public void toBytes(ByteBuf buf) { writePos(buf,pos); buf.writeInt(speed); }
        public static class Handler implements IMessageHandler<DetectionSettings,IMessage> {
            public IMessage onMessage(DetectionSettings message,MessageContext ctx) {
                EntityPlayerMP player=ctx.getServerHandler().player;
                player.getServerWorld().addScheduledTask(() -> {
                    if(controllerAt(player,message.pos)==null || !player.canUseCommand(2,"interstellartravel")
                            || !com.interstellartravel.math.Constants.shipDetectionAdjustable) {
                        player.sendMessage(new net.minecraft.util.text.TextComponentString("扫描速度设置需要管理员权限。"));
                        return;
                    }
                    int speed=Math.max(1,message.speed);
                    var config=com.interstellartravel.config.Config.configuration;
                    config.get("ship.detection","maxBlocksPerSecond",10000).set(speed);
                    config.save();
                    com.interstellartravel.math.Constants.shipDetectionMaxBlocksPerSecond=speed;
                    player.sendMessage(new net.minecraft.util.text.TextComponentString("扫描速度已保存："+speed+" 方块/秒"));
                });
                return null;
            }
        }
    }

    public static class CancelAutopilot implements IMessage {
        private BlockPos pos;
        public CancelAutopilot() {}
        public CancelAutopilot(BlockPos pos) { this.pos=pos; }
        public void fromBytes(ByteBuf buf) { pos=readPos(buf); }
        public void toBytes(ByteBuf buf) { writePos(buf,pos); }
        public static class Handler implements IMessageHandler<CancelAutopilot,IMessage> {
            public IMessage onMessage(CancelAutopilot message,MessageContext ctx) {
                EntityPlayerMP player=ctx.getServerHandler().player;
                player.getServerWorld().addScheduledTask(() -> {
                    var tile=controllerAt(player,message.pos);
                    if(tile==null || !(player.openContainer instanceof com.interstellartravel.inventory.ContainerController c)
                            || c.getTile()!=tile || c.isStarChartMode()) return;
                    var ship=tile.getShip();
                    if(com.interstellartravel.core.ship.ShipRegistry.INSTANCE.cancelAutopilot(ship)) {
                        tile.setDestinationId("");
                        tile.applyControlInput(0,0,0,0,0,false);
                    }
                });
                return null;
            }
        }
    }

    public static class ControllerPage implements IMessage {
        private BlockPos pos;
        private boolean route;
        public ControllerPage() {}
        public ControllerPage(BlockPos pos, boolean route) { this.pos=pos; this.route=route; }
        public void fromBytes(ByteBuf buf) { pos=readPos(buf); route=buf.readBoolean(); }
        public void toBytes(ByteBuf buf) { writePos(buf,pos); buf.writeBoolean(route); }

        public static class Handler implements IMessageHandler<ControllerPage,IMessage> {
            public IMessage onMessage(ControllerPage message, MessageContext ctx) {
                EntityPlayerMP player=ctx.getServerHandler().player;
                player.getServerWorld().addScheduledTask(() -> {
                    if (controllerAt(player,message.pos)==null) return;
                    BlockPos p=message.pos;
                    player.openGui(com.interstellartravel.InterstellarTravel.instance, message.route
                            ? com.interstellartravel.core.GuiIds.STAR_CHART_ROUTE : com.interstellartravel.core.GuiIds.CONTROLLER,
                            player.world,p.getX(),p.getY(),p.getZ());
                });
                return null;
            }
        }
    }

    private static com.interstellartravel.tile.TileController controllerAt(EntityPlayerMP player,BlockPos pos) {
        if (pos==null || !player.world.isBlockLoaded(pos) || player.getDistanceSq(pos)>64) return null;
        if (!(player.world.getTileEntity(pos) instanceof com.interstellartravel.tile.TileController tile)) return null;
        var ship=tile.getShip();
        return ship==null || ship.isVisibleTo(player.getUniqueID()) ? tile : null;
    }

    /** Only the ID of the ridden rocket comes from the client. */
    public static final class LaunchRocket implements IMessage {
        private int entityId;

        public LaunchRocket() {}
        public LaunchRocket(int entityId) { this.entityId = entityId; }
        @Override public void toBytes(ByteBuf buf) { buf.writeInt(entityId); }
        @Override public void fromBytes(ByteBuf buf) { entityId = buf.readInt(); }

        public static final class Handler implements IMessageHandler<LaunchRocket, IMessage> {
            @Override public IMessage onMessage(LaunchRocket message, MessageContext ctx) {
                EntityPlayerMP player = ctx.getServerHandler().player;
                player.getServerWorld().addScheduledTask(() -> {
                    if (player.getRidingEntity() instanceof com.interstellartravel.entity.EntityRocket rocket
                            && rocket.getEntityId() == message.entityId) {
                        rocket.requestLaunch(player);
                    } else com.interstellartravel.entity.EntityRocket.launchMessage(player, "pilot");
                });
                return null;
            }
        }
    }

    public static class NavigatePacket implements IMessage {

        public String celestialBodyId = "";
        public BlockPos pos;

        public NavigatePacket() {}

        public NavigatePacket(String celestialBodyId) {
            this.celestialBodyId = celestialBodyId == null ? "" : celestialBodyId;
        }

        public NavigatePacket(String celestialBodyId, BlockPos pos) {
            this(celestialBodyId);
            this.pos = pos;
        }

        @Override
        public void fromBytes(ByteBuf buf) {
            this.celestialBodyId = readString(buf);
            this.pos = readPos(buf);
        }

        @Override
        public void toBytes(ByteBuf buf) {
            writeString(buf, this.celestialBodyId);
            writePos(buf, this.pos);
        }

        public static class Handler implements IMessageHandler<NavigatePacket, IMessage> {
            @Override
            public IMessage onMessage(final NavigatePacket message, MessageContext ctx) {
                final EntityPlayerMP player = ctx.getServerHandler().player;
                player.getServerWorld().addScheduledTask(new Runnable() {
                    @Override
                    public void run() {
                        BlockPos pos = message.pos;
                        if (pos == null || !player.world.isBlockLoaded(pos) || player.getDistanceSq(pos) > 64) return;
                        TileEntity tile = player.world.getTileEntity(pos);
                        if (!(tile instanceof com.interstellartravel.tile.TileController controller)) return;
                        com.interstellartravel.api.ship.IShip ship = controller.getShip();
                        if (!controller.isOperational() || !ship.isVisibleTo(player.getUniqueID())) return;
                        if (com.interstellartravel.core.ship.ShipRegistry.INSTANCE.startTravel(ship, message.celestialBodyId, controller)) {
                            controller.setDestinationId(((com.interstellartravel.core.ship.ShipImpl)ship).getTravelTargetBodyId());
                        } else {
                            player.sendMessage(new net.minecraft.util.text.TextComponentString("无法启动导航，请检查目的地、航线图及控制器前后方向的推进器和供能。"));
                        }
                    }
                });
                return null;
            }
        }
    }
}
