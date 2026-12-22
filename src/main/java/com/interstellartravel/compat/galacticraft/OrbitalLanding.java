package com.interstellartravel.compat.galacticraft;

import com.interstellartravel.api.celestial.CelestialType;
import com.interstellartravel.api.ship.ShipStatus;
import com.interstellartravel.entity.EntityRocket;
import com.interstellartravel.compat.ReflectHelper;
import com.interstellartravel.core.celestial.CelestialRegistry;
import com.interstellartravel.core.ship.ShipRegistry;
import com.interstellartravel.network.PacketHandler;
import com.interstellartravel.network.PacketLandingAction;
import com.interstellartravel.network.PacketLandingMenu;
import com.interstellartravel.world.ModDimensions;
import java.util.*;
import java.util.concurrent.ThreadLocalRandom;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import net.minecraftforge.common.DimensionManager;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.PlayerEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.server.permission.PermissionAPI;

/** Shared landing selection. GC keeps its selection seat, our rockets keep their real pilot. */
public final class OrbitalLanding {
    private static final String CORE = "micdoodle8.mods.galacticraft.core.";
    private static final String WORLD = CORE + "util.WorldUtil";
    private static final Map<EntityPlayerMP, Session> SESSIONS = new WeakHashMap<>();

    private static final class Session {
        final int source, home, tier;
        long token;
        LandingRoster shown;
        final boolean fromShip;
        final String bodyId;
        final UUID rocketId;
        LandingRoster.Page page;
        Session(EntityPlayerMP pilot, int tier, EntityRocket rocket) {
            this.tier = tier;
            source = pilot.dimension;
            fromShip = ModDimensions.isStationWorld(pilot.world);
            rocketId = rocket == null ? null : rocket.getUniqueID();
            bodyId = rocket == null ? launchBody(pilot.world) : rocket.getOriginBodyId();
            home = !fromShip ? source : bodyId == null ? Integer.MIN_VALUE : surface(bodyId);
        }

        boolean valid(EntityPlayerMP pilot, Object stats) {
            if (!pilot.isEntityAlive() || pilot.dimension != source) return false;
            if (rocketId == null) return selecting(stats);
            return pilot.getRidingEntity() instanceof EntityRocket rocket
                    && rocketId.equals(rocket.getUniqueID()) && rocket.landingPilot() == pilot;
        }

        boolean canLandOnPlanet(EntityPlayerMP pilot) {
            if (!fromShip || !hasSurface(bodyId, home)) return false;
            var registry = CelestialRegistry.INSTANCE;
            return registry.isUnlockedFor(registry.get(bodyId), pilot);
        }
    }

    /** Prefer the ship's current orbit over the planet where its GC station was built. */
    public static String launchBody(World world) {
        int dimension = world.provider.getDimension();
        if (ModDimensions.isStationWorld(world)) {
            var ships = ShipRegistry.INSTANCE.getInDimension(Integer.toString(dimension));
            for (var ship : ships) {
                if (!ship.isDestroyed() && ship.getStatus() == ShipStatus.DOCKED)
                    return ship.getCelestialBodyId();
            }
            if (!ships.isEmpty()) return null;
            var body = StationFlight.orbitBody(world);
            return body == null ? null : body.getId();
        }
        if (dimension == 0) return CelestialRegistry.EARTH_ID;
        for (var body : CelestialRegistry.INSTANCE.getAll())
            if (surface(body.getId()) == dimension) return body.getId();
        return null;
    }

    private static int surface(String id) {
        if (CelestialRegistry.EARTH_ID.equals(id)) return 0;
        var body = CelestialRegistry.INSTANCE.get(id);
        if (body == null || (body.getType() != CelestialType.PLANET && body.getType() != CelestialType.SATELLITE))
            return Integer.MIN_VALUE;
        return StationFlight.surfaceDimension(body);
    }

    static boolean hasSurface(String bodyId, int home) {
        return bodyId != null && StationFlight.registeredSurface(home) && surface(bodyId) == home;
    }

    private static String planetName(int home) {
        if (home == 0) return "地球";
        for (var body : CelestialRegistry.INSTANCE.getAll())
            if (home != Integer.MIN_VALUE && surface(body.getId()) == home) return body.getDisplayName();
        return home == Integer.MIN_VALUE ? "未知天体" : "维度 " + home;
    }

    private static Object stats(EntityPlayerMP player) {
        return ReflectHelper.invokeStatic(CORE + "entities.player.GCPlayerStats", "get",
                new Class<?>[]{Entity.class}, new Object[]{player});
    }

    private static boolean selecting(Object stats) {
        return Boolean.TRUE.equals(ReflectHelper.invokeNoArg(stats, "isUsingPlanetSelectionGui"));
    }

    public static void onSelection(EntityPlayerMP pilot, Object stats, int tier) {
        if (pilot == null || pilot.world.isRemote || !StationFlight.galacticraftRocket(pilot.getRidingEntity())) return;
        open(pilot, stats, tier, null);
    }

    public static void openRocket(EntityPlayerMP pilot, EntityRocket rocket) {
        if (pilot != null && rocket.landingPilot() == pilot)
            open(pilot, stats(pilot), Integer.MAX_VALUE, rocket);
    }

    private static void open(EntityPlayerMP pilot, Object stats, int tier, EntityRocket rocket) {
        var session = new Session(pilot, tier, rocket);
        // GC reconciles its owner list with persisted stations, including unloaded dimensions.
        Class<?> statsType = ReflectHelper.findClass(CORE + "entities.player.GCPlayerStats");
        if (statsType != null && statsType.isInstance(stats)) {
            ReflectHelper.invokeStatic(CORE + "dimension.SpaceStationWorldData", "checkAllStations",
                    new Class<?>[]{EntityPlayerMP.class, statsType}, new Object[]{pilot, stats});
        }
        SESSIONS.put(pilot, session);
        refresh(pilot, stats, session, "");
    }

    @SubscribeEvent
    public void tick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof EntityPlayerMP pilot)) return;
        Session session = SESSIONS.get(pilot);
        Entity seat = pilot.getRidingEntity();
        // GC can reopen selection after a reconnect or an addon can dismount before calling WorldUtil.
        if (session == null) {
            if (seat instanceof EntityRocket rocket && rocket.landingPilot() == pilot) {
                openRocket(pilot, rocket);
            } else if (seat != null && seat.getClass().getName().equals(CORE + "entities.EntityCelestialFake")) {
                Object stats = stats(pilot);
                if (selecting(stats)) open(pilot, stats, ReflectHelper.asInt(ReflectHelper.invokeNoArg(stats, "getSpaceshipTier"), 1), null);
            }
        } else if (!session.valid(pilot, session.rocketId == null ? stats(pilot) : null)) {
            close(pilot);
        }
    }

    @SubscribeEvent public void logout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.player instanceof EntityPlayerMP pilot) SESSIONS.remove(pilot);
    }

    private static Integer stationFor(Object stats, int home) {
        Object map = ReflectHelper.invokeNoArg(stats, "getSpaceStationDimensionData");
        if (map instanceof Map<?, ?> stations && stations.get(home) instanceof Integer dim && dim != 0 && dim != -1)
            return dim;
        return null;
    }

    private static Set<Integer> permitted(EntityPlayerMP pilot, Session session) {
        var result = new HashSet<Integer>();
        Object stations = ReflectHelper.getStaticField(WORLD, "registeredSpaceStations");
        Object allowed = ReflectHelper.invokeStatic(WORLD, "getPossibleDimensionsForSpaceshipTier",
                new Class<?>[]{int.class, EntityPlayerMP.class}, new Object[]{session.tier, pilot});
        if (stations instanceof Map<?, ?> registered && allowed instanceof Collection<?> dims) {
            for (Object id : dims) if (id instanceof Integer dim && registered.containsKey(dim)
                    && DimensionManager.isDimensionRegistered(dim)) result.add(dim);
        }
        return result;
    }

    private static LandingRoster roster(EntityPlayerMP pilot, Object stats, Session session) {
        var cache = new HashMap<String, Integer>();
        return LandingRoster.collect(ShipRegistry.INSTANCE.getAll(), pilot.getUniqueID(), session.home, session.bodyId,
                permitted(pilot, session), stationFor(stats, session.home),
                id -> cache.computeIfAbsent(id, OrbitalLanding::surface));
    }

    // GC binds stations through a Satellite whose parent dimension matches the launch surface.
    // Its recipe and its dynamic/static provider types are registered separately.
    static boolean stationProviders(int home) {
        micdoodle8.mods.galacticraft.api.galaxies.Satellite match = null;
        for (var satellite : micdoodle8.mods.galacticraft.api.galaxies.GalaxyRegistry.getRegisteredSatellites().values()) {
            var parent = satellite.getParentPlanet();
            if (parent != null && parent.getDimensionID() == home) match = satellite;
        }
        if (match == null || match.getDimensionID() == -1 || match.getDimensionIdStatic() == -1) return false;
        boolean dynamic = false, persistent = false;
        for (var type : net.minecraft.world.DimensionType.values()) {
            if (type.getId() == match.getDimensionID()) dynamic = true;
            if (type.getId() == match.getDimensionIdStatic()) persistent = true;
        }
        return dynamic && persistent;
    }

    static Object recipe(int home) {
        return ReflectHelper.invokeStatic(WORLD, "getSpaceStationRecipe", new Class<?>[]{int.class}, new Object[]{home});
    }

    private static boolean materials(Object recipe, EntityPlayerMP pilot, boolean consume) {
        return pilot.isCreative() || Boolean.TRUE.equals(ReflectHelper.invoke(recipe, "matches",
                new Class<?>[]{EntityPlayer.class, boolean.class}, new Object[]{pilot, consume}));
    }

    private static String creationBlock(EntityPlayerMP pilot, Object stats, Session session, Object recipe) {
        if (!(ReflectHelper.invokeNoArg(stats, "getSpaceStationDimensionData") instanceof Map<?, ?>))
            return "未能读取空间站记录，请稍后刷新";
        if (stationFor(stats, session.home) != null) return "该星球已有你的空间站";
        if (recipe == null || !StationFlight.registeredSurface(session.home)) return "此天体不支持创建空间站";
        if (!stationProviders(session.home)) return "星系未为该星球注册完整的空间站维度类型";
        if (Boolean.TRUE.equals(ReflectHelper.getStaticField(CORE + "util.ConfigManagerCore", "disableSpaceStationCreation"))
                || !PermissionAPI.hasPermission(pilot, "galacticraft.station.create")) return "没有创建空间站的权限";
        if (!materials(recipe, pilot, false)) return "缺少星系空间站配方所需的材料";
        return "";
    }

    private static void refresh(EntityPlayerMP pilot, Object stats, Session session, String notice) {
        session.shown = roster(pilot, stats, session);
        showPage(pilot, stats, session, session.page == null ? 0 : session.page.index(), notice);
    }

    private static void showPage(EntityPlayerMP pilot, Object stats, Session session, int page, String notice) {
        var menu = new PacketLandingMenu();
        session.token = menu.token = ThreadLocalRandom.current().nextLong();
        menu.fromShip = session.fromShip;
        menu.original = !session.fromShip && session.shown.originalStation() != null;
        var body = CelestialRegistry.INSTANCE.get(session.bodyId);
        menu.home = body == null ? planetName(session.home) : body.getDisplayName();
        menu.notice = notice;
        if (session.fromShip && session.bodyId != null && notice.isEmpty() && !hasSurface(session.bodyId, session.home))
            menu.notice = "该天体没有可用的地表维度，无法着陆";
        if (!session.fromShip) {
            menu.createHint = creationBlock(pilot, stats, session, recipe(session.home));
            menu.canCreate = menu.createHint.isEmpty();
        }
        var view = session.shown.page(page, PacketLandingMenu.MAX_ROWS, session.canLandOnPlanet(pilot));
        session.page = view;
        menu.page = view.index();
        menu.pages = view.count();
        menu.planetFirst = view.planet();
        var rows = new ArrayList<PacketLandingMenu.Row>();
        if (view.planet()) rows.add(new PacketLandingMenu.Row(menu.home, false));
        for (var t : session.shown.ships().subList(view.first(), view.end()))
            rows.add(new PacketLandingMenu.Row(t.name().substring(0, Math.min(t.name().length(), 80)), t.shared()));
        menu.rows = rows;
        PacketHandler.sendToPlayer(menu, pilot);
    }

    private static void close(EntityPlayerMP pilot) {
        Session old = SESSIONS.remove(pilot);
        if (old == null) return;
        var menu = new PacketLandingMenu();
        menu.closed = true;
        menu.token = old.token;
        PacketHandler.sendToPlayer(menu, pilot);
    }

    public static void choose(EntityPlayerMP pilot, long token, int action) {
        Session session = SESSIONS.get(pilot);
        if (session == null || token != session.token) return;
        Object stats = stats(pilot);
        if (!session.valid(pilot, stats)) {
            close(pilot);
            return;
        }
        if (action == PacketLandingAction.REFRESH) {
            refresh(pilot, stats, session, "");
            return;
        }
        if (action == PacketLandingAction.PREVIOUS || action == PacketLandingAction.NEXT) {
            int delta = action == PacketLandingAction.NEXT ? 1 : -1;
            showPage(pilot, stats, session, session.page.index() + delta, "");
            return;
        }
        EntityRocket rocket = session.rocketId == null ? null : (EntityRocket) pilot.getRidingEntity();
        boolean planet = action == 0 && session.page.planet();
        Integer destination = null;
        Object stationRecipe = null;
        if (action == PacketLandingAction.CREATE && !session.fromShip) {
            Object recipe = recipe(session.home);
            String reason = creationBlock(pilot, stats, session, recipe);
            if (!reason.isEmpty()) {
                refresh(pilot, stats, session, reason);
                return;
            }
            // Bind first, so failed creation never consumes a recipe. All actions run on the server thread.
            Object created = ReflectHelper.invokeStatic(WORLD, "bindSpaceStationToNewDimension",
                    new Class<?>[]{World.class, EntityPlayerMP.class, int.class},
                    new Object[]{pilot.world, pilot, session.home});
            destination = stationFor(stats, session.home);
            if (created == null || destination == null) {
                refresh(pilot, stats, session, "空间站创建失败，请检查星系配置");
                return;
            }
            stationRecipe = recipe;
        } else if (action == PacketLandingAction.RETURN) {
            destination = session.source;
        } else if (planet) {
            if (session.canLandOnPlanet(pilot)) destination = session.home;
        } else {
            // Never trust a client-provided dimension or re-use a list index after reordering.
            var now = roster(pilot, stats, session);
            if (action == PacketLandingAction.ORIGINAL && !session.fromShip && Objects.equals(now.originalStation(), session.shown.originalStation()))
                destination = now.originalStation();
            if (action >= 0 && action < PacketLandingMenu.MAX_ROWS) destination = session.shown.resolve(session.page.shipIndex(action), now);
        }
        if (destination == null || !DimensionManager.isDimensionRegistered(destination)) {
            refresh(pilot, stats, session, "目标已不可用，已刷新列表");
            return;
        }
        if (rocket != null && destination == session.source) {
            rocket.returnToLaunch();
            close(pilot);
            return;
        }
        WorldServer target = pilot.getServer().getWorld(destination);
        if (target == null || target.provider.getDimension() != destination
                || (planet && !StationFlight.validSurface(target, destination))
                || (!planet && action != PacketLandingAction.RETURN && !ModDimensions.isStationWorld(target))) {
            refresh(pilot, stats, session, "目标维度不可用，请重新选择");
            return;
        }
        if (stationRecipe != null) {
            materials(stationRecipe, pilot, true);
            pilot.inventoryContainer.detectAndSendChanges();
        }
        if (rocket != null) {
            boolean moved = planet ? rocket.landOnPlanet(pilot, session.bodyId)
                    : StationFlight.transfer(pilot, rocket, destination);
            if (moved) close(pilot);
            else refresh(pilot, stats, session, "着陆失败，请刷新后重试");
            return;
        }
        // GC removes its own selection entity, restores rocket cargo, and runs its destination's teleport type.
        Object moved = ReflectHelper.invokeStatic(WORLD, "transferEntityToDimension",
                new Class<?>[]{Entity.class, int.class, WorldServer.class},
                new Object[]{pilot, destination, pilot.getServerWorld()});
        if (pilot.dimension == destination && (moved != null || !selecting(stats))) close(pilot);
        else refresh(pilot, stats, session, "着陆失败，请刷新后重试");
    }
}
