package com.interstellartravel.network;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

import com.interstellartravel.compat.galacticraft.StationFlight;
import com.interstellartravel.core.ship.ShipRegistry;
import com.interstellartravel.math.OrbitMath;
import com.interstellartravel.math.UnitConverter;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.WorldServer;

import com.interstellartravel.api.celestial.ICelestialBody;
import com.interstellartravel.core.celestial.CelestialRegistry;
import com.interstellartravel.core.data.CelestialDataIO;

import io.netty.buffer.ByteBuf;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraftforge.fml.common.network.ByteBufUtils;
import net.minecraftforge.fml.common.network.simpleimpl.MessageContext;

/**
 * 服务端 -> 客户端：同步全部天体（设定文档 7.1 三维地图 / 11.2 星际导航 / 11.7 三维星空地图）。
 *
 * <p>同步内容：id / 名称 / 类型 / 质量 / 半径 / 位置 / 材质 / 是否解锁，
 * 以及轨道根数（三维地图要画红色轨道线，文档 13.3）。</p>
 *
 * <p>客户端只读：收到后写进 {@code ClientCelestialCache}，供渲染器与 GUI 查询。</p>
 */
public class PacketCelestialSync extends PacketBase {

    /** 一个天体的全部同步字段。 */
    public static final class Entry {
        public String id;
        public String displayName;
        public String type;
        public double mass;
        public double radius;
        public double x;
        public double y;
        public double z;
        public String texture;
        public String parentId;
        public double semiMajorAxis;
        public double focalDistance;
        public boolean unlocked;
        public String dimensionId;
    }

    private List<Entry> entries = new ArrayList<Entry>();
    private Integer stationDimension;
    private Vec3d observer;
    private java.util.UUID observerShip;

    public static final int STATION_SYNC_INTERVAL = 5;

    public static PacketCelestialSync forStation(WorldServer station) {
        ICelestialBody body = StationFlight.orbitBody(station);
        var ship = ShipRegistry.INSTANCE.flyingShipInStation(station);
        if (body == null && ship == null) return null;
        PacketCelestialSync packet = ofAll();
        packet.stationDimension = station.provider.getDimension();
        if (ship != null) {
            packet.observerShip = ship.getUuid();
            packet.observer = new Vec3d(ship.getX(), ship.getY(), ship.getZ());
        } else {
            double radius = OrbitMath.parkingOrbitRadiusForBody(body.getRadius());
            if (!(radius > 0.0D)) return null;
            double angularSpeed = OrbitMath.circularSpeed(OrbitMath.mu(body.getMass()), radius) / radius;
            double phase = (station.getTotalWorldTime() / 20.0D) * angularSpeed;
            double orbitAu = UnitConverter.subToAu(radius);
            packet.observer = new Vec3d(body.getX() + orbitAu * Math.cos(phase), body.getY(),
                    body.getZ() + orbitAu * Math.sin(phase));
        }
        return packet;
    }

    public PacketCelestialSync() {}

    public PacketCelestialSync(List<Entry> entries) {
        this.entries = entries == null ? new ArrayList<Entry>() : entries;
    }

    /* =====================================================================
     *  构造
     * ===================================================================== */

    /** 构造一份「全部天体」的同步包。 */
    public static PacketCelestialSync ofAll() {
        final List<Entry> list = new ArrayList<Entry>();
        for (ICelestialBody body : CelestialRegistry.INSTANCE.getAll()) {
            list.add(toEntry(body, true));
        }
        return new PacketCelestialSync(list);
    }

    /** 构造一份「某个玩家看得到的」同步包（文档 5.1：未解锁星球不发）。 */
    public static PacketCelestialSync ofVisible(net.minecraft.entity.player.EntityPlayer player) {
        final List<Entry> list = new ArrayList<Entry>();
        for (ICelestialBody body : CelestialRegistry.INSTANCE.getVisibleTo(player)) {
            list.add(toEntry(body, true));
        }
        return new PacketCelestialSync(list);
    }

    private static Entry toEntry(ICelestialBody body, boolean unlocked) {
        final Entry e = new Entry();
        e.id = body.getId();
        e.displayName = body.getDisplayName();
        e.type = body.getType() == null ? "PLANET" : body.getType().name();
        e.mass = body.getMass();
        e.radius = body.getRadius();
        e.x = body.getX();
        e.y = body.getY();
        e.z = body.getZ();
        e.texture = body.getTexture();
        e.parentId = body.getParentId();
        e.semiMajorAxis = body.getSemiMajorAxis();
        e.focalDistance = body.getFocalDistance();
        e.unlocked = unlocked;
        e.dimensionId = body.getDimensionId();
        return e;
    }

    /* =====================================================================
     *  序列化：整体走一个 NBTTagList，字段增删不需要改协议版本
     * ===================================================================== */

    @Override
    public void fromBytes(ByteBuf buf) {
        final NBTTagCompound root = ByteBufUtils.readTag(buf);
        entries = new ArrayList<Entry>();
        if (root == null) {
            return;
        }
        stationDimension = root.hasKey("StationDimension") ? root.getInteger("StationDimension") : null;
        observerShip = root.hasUniqueId("ObserverShip") ? root.getUniqueId("ObserverShip") : null;
        observer = stationDimension == null ? null : new Vec3d(root.getDouble("ObserverX"),
                root.getDouble("ObserverY"), root.getDouble("ObserverZ"));
        final NBTTagList list = root.getTagList("Bodies", 10);
        for (int i = 0; i < list.tagCount(); i++) {
            entries.add(readEntry(list.getCompoundTagAt(i)));
        }
    }

    @Override
    public void toBytes(ByteBuf buf) {
        final NBTTagList list = new NBTTagList();
        for (Entry e : entries) {
            list.appendTag(writeEntry(e));
        }
        final NBTTagCompound root = new NBTTagCompound();
        root.setTag("Bodies", list);
        if (stationDimension != null && observer != null) {
            root.setInteger("StationDimension", stationDimension);
            if (observerShip != null) root.setUniqueId("ObserverShip", observerShip);
            root.setDouble("ObserverX", observer.x);
            root.setDouble("ObserverY", observer.y);
            root.setDouble("ObserverZ", observer.z);
        }
        ByteBufUtils.writeTag(buf, root);
    }

    private static NBTTagCompound writeEntry(Entry e) {
        final NBTTagCompound tag = new NBTTagCompound();
        tag.setString(CelestialDataIO.KEY_ID, e.id == null ? "" : e.id);
        tag.setString(CelestialDataIO.KEY_NAME, e.displayName == null ? "" : e.displayName);
        tag.setString(CelestialDataIO.KEY_TYPE, e.type == null ? "PLANET" : e.type);
        tag.setDouble(CelestialDataIO.KEY_MASS, e.mass);
        tag.setDouble(CelestialDataIO.KEY_RADIUS, e.radius);
        tag.setDouble(CelestialDataIO.KEY_X, e.x);
        tag.setDouble(CelestialDataIO.KEY_Y, e.y);
        tag.setDouble(CelestialDataIO.KEY_Z, e.z);
        tag.setString(CelestialDataIO.KEY_TEXTURE, e.texture == null ? "" : e.texture);
        tag.setString(CelestialDataIO.KEY_PARENT, e.parentId == null ? "" : e.parentId);
        tag.setDouble(CelestialDataIO.KEY_SEMI_MAJOR_AXIS, e.semiMajorAxis);
        tag.setDouble(CelestialDataIO.KEY_FOCAL_DISTANCE, e.focalDistance);
        tag.setBoolean("Unlocked", e.unlocked);
        tag.setString(CelestialDataIO.KEY_DIMENSION, e.dimensionId == null ? "" : e.dimensionId);
        return tag;
    }

    private static Entry readEntry(NBTTagCompound tag) {
        final Entry e = new Entry();
        e.id = tag.getString(CelestialDataIO.KEY_ID);
        e.displayName = tag.getString(CelestialDataIO.KEY_NAME);
        e.type = tag.getString(CelestialDataIO.KEY_TYPE);
        e.mass = tag.getDouble(CelestialDataIO.KEY_MASS);
        e.radius = tag.getDouble(CelestialDataIO.KEY_RADIUS);
        e.x = tag.getDouble(CelestialDataIO.KEY_X);
        e.y = tag.getDouble(CelestialDataIO.KEY_Y);
        e.z = tag.getDouble(CelestialDataIO.KEY_Z);
        e.texture = tag.getString(CelestialDataIO.KEY_TEXTURE);
        e.parentId = tag.getString(CelestialDataIO.KEY_PARENT);
        e.semiMajorAxis = tag.getDouble(CelestialDataIO.KEY_SEMI_MAJOR_AXIS);
        e.focalDistance = tag.getDouble(CelestialDataIO.KEY_FOCAL_DISTANCE);
        e.unlocked = tag.getBoolean("Unlocked");
        e.dimensionId = tag.getString(CelestialDataIO.KEY_DIMENSION);
        return e;
    }

    /* =====================================================================
     *  处理
     * ===================================================================== */

    @Override
    @net.minecraftforge.fml.relauncher.SideOnly(net.minecraftforge.fml.relauncher.Side.CLIENT)
    protected void handleClient(final MessageContext ctx) {
        if (ctx.side != net.minecraftforge.fml.relauncher.Side.CLIENT) {
            return;
        }
        runOnClientThread(ctx, new Runnable() {
            @Override
            public void run() {
                var cache = ClientCelestialCache.INSTANCE;
                if (stationDimension == null || observer == null) {
                    cache.replaceAll(entries);
                } else {
                    var world = net.minecraft.client.Minecraft.getMinecraft().world;
                    if (world != null && world.provider.getDimension() == stationDimension) {
                        cache.updateStation(world, entries, observer, observerShip);
                    }
                }
            }
        });
    }

    /* =====================================================================
     *  读取
     * ===================================================================== */

    public List<Entry> getEntries() {
        return Collections.unmodifiableList(entries);
    }

    public int size() {
        return entries.size();
    }

    /* =====================================================================
     *  客户端缓存
     * ===================================================================== */

    /**
     * 客户端天体缓存（文档 7.1 / 13.1 / 13.3 用）。
     *
     * <p>注意：这里缓存的是<b>服务端权威数据</b>的只读副本。客户端渲染器
     * （{@code RenderCelestialBodies}）与三维地图应当只读这里，不要试图在客户端
     * 计算轨道——每 tick 的轨道推进只有服务端在做。</p>
     */
    public static final class ClientCelestialCache {

        public static final ClientCelestialCache INSTANCE = new ClientCelestialCache();

        private volatile List<Entry> entries = new ArrayList<Entry>();

        private net.minecraft.world.World stationWorld;
        private StationFrame previousStationFrame;
        private StationFrame stationFrame;
        private long receivedTick;

        public record StationFrame(Map<String, Entry> bodies, Vec3d observer, java.util.UUID shipId) {}

        private ClientCelestialCache() {}

        public void updateStation(net.minecraft.world.World world, List<Entry> bodies, Vec3d observer, java.util.UUID shipId) {
            previousStationFrame = stationWorld == world && stationFrame != null
                    && java.util.Objects.equals(shipId, stationFrame.shipId()) ? stationFrame : null;
            stationWorld = world;
            stationFrame = new StationFrame(bodies.stream().collect(Collectors.toMap(
                    body -> body.id, Function.identity(), (first, next) -> next)), observer, shipId);
            receivedTick = world.getTotalWorldTime();
        }

        public StationFrame stationFrame(net.minecraft.world.World world) {
            return stationWorld == world ? stationFrame : null;
        }

        public StationFrame previousStationFrame() {
            return previousStationFrame;
        }

        public double stationProgress(net.minecraft.world.World world, float partialTicks) {
            return Math.max(0.0D, Math.min(1.0D,
                    (world.getTotalWorldTime() - receivedTick + partialTicks) / STATION_SYNC_INTERVAL));
        }

        public void replaceAll(List<Entry> newEntries) {
            this.entries = newEntries == null
                    ? new ArrayList<Entry>()
                    : Collections.unmodifiableList(new ArrayList<Entry>(newEntries));
        }

        public List<Entry> getAll() {
            return entries;
        }

        public Entry get(String id) {
            if (id == null) {
                return null;
            }
            for (Entry e : entries) {
                if (id.equals(e.id)) {
                    return e;
                }
            }
            return null;
        }

        /** 服务端权威数据里「已解锁」的天体数量（三维地图底部的统计文字）。 */
        public int unlockedCount() {
            int count = 0;
            for (Entry e : entries) {
                if (e.unlocked) {
                    count++;
                }
            }
            return count;
        }

        public void clear() {
            this.entries = new ArrayList<Entry>();
            stationWorld = null;
            stationFrame = previousStationFrame = null;
        }
    }
}
