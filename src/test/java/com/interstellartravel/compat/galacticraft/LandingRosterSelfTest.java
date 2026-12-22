package com.interstellartravel.compat.galacticraft;

import com.interstellartravel.api.ship.IShip;
import com.interstellartravel.api.ship.ShipStatus;
import com.interstellartravel.core.ship.ShipImpl;
import com.interstellartravel.network.PacketLandingAction;
import com.interstellartravel.network.PacketLandingMenu;
import io.netty.buffer.Unpooled;
import java.util.*;

public final class LandingRosterSelfTest {
    private static final UUID PILOT = UUID.randomUUID();
    private static final Set<Integer> STATIONS = Set.of(11, 12, 13, 14, 15, 16, 17, 18, 19, 20);
    private static int checks;

    private static ShipImpl ship(int dim, String name, String body, ShipStatus status, boolean shared) {
        var ship = new ShipImpl();
        ship.setOwnerId(UUID.randomUUID());
        ship.setName(name);
        ship.setPublic(shared);
        ship.setDimensionId(Integer.toString(dim));
        ship.setCelestialBodyId(body);
        ship.setStatus(status);
        return ship;
    }

    private static LandingRoster list(Collection<IShip> ships, int home, Integer own) {
        return LandingRoster.collect(ships, PILOT, home, null, STATIONS, own,
                id -> switch(id) { case "earth" -> 0; case "moon" -> -28; default -> Integer.MIN_VALUE; });
    }

    private static void check(boolean condition) {
        if (!condition) throw new AssertionError("Landing check " + (checks + 1));
        checks++;
    }

    public static void main(String[] args) {
        var shared = ship(11, "Alpha", "earth", ShipStatus.DOCKED, true);
        var own = ship(12, "Beta", "earth", ShipStatus.DOCKED, false);
        own.setOwnerId(PILOT);
        var member = ship(13, "Gamma", "earth", ShipStatus.DOCKED, false);
        member.addMember(PILOT);
        var hidden = ship(14, "Private", "earth", ShipStatus.DOCKED, false);
        var moon = ship(15, "Moon", "moon", ShipStatus.DOCKED, true);
        var destroyed = ship(16, "Gone", "earth", ShipStatus.DOCKED, true);
        destroyed.setDestroyed(true);
        List<IShip> ships = List.of(shared, own, member, hidden, moon, destroyed,
                ship(17, "Moving", "earth", ShipStatus.TRAVELING, true),
                ship(18, "Coasting", "earth", ShipStatus.COASTING, true),
                ship(19, "Offline", "earth", ShipStatus.FORMING, true),
                ship(20, "Unknown", "unknown", ShipStatus.DOCKED, true),
                ship(21, "No GC access", "earth", ShipStatus.DOCKED, true));
        var shown = list(ships, 0, 12);
        check(shown.ships().stream().map(LandingRoster.Target::station).toList().equals(List.of(11, 12, 13)));
        check(shown.originalStation() == null);
        check(list(ships, -28, 11).ships().get(0).ship().equals(moon.getUuid()));
        check(list(ships, -28, 11).ships().size() == 1);
        check(list(ships, Integer.MIN_VALUE, null).ships().isEmpty());
        check(list(List.of(), 0, 11).originalStation() == 11);
        check(list(List.of(), 0, 21).originalStation() == null);
        for (int dim = 11; dim <= 20; dim++) check(list(ships, 0, dim).originalStation() == null);
        shared.setStatus(ShipStatus.TRAVELING);
        member.removeMember(PILOT);
        var current = list(ships, 0, 12);
        check(shown.resolve(0, current) == null);
        check(shown.resolve(1, current) == 12);
        check(shown.resolve(2, current) == null);
        check(shown.resolve(3, current) == null);
        check(shown.resolve(-1, current) == null);
        own.setDimensionId("11");
        check(shown.resolve(1, list(ships, 0, 12)) == null);
        own.setDimensionId("invalid");
        check(list(ships, 0, null).ships().isEmpty());

        var orbitalOnly = LandingRoster.collect(ships, PILOT, Integer.MIN_VALUE, "unknown",
                STATIONS, null, id -> Integer.MIN_VALUE);
        check(orbitalOnly.ships().size() == 1 && orbitalOnly.ships().get(0).station() == 20);
        var many = new ArrayList<LandingRoster.Target>();
        for (int i = 0; i < 4101; i++) many.add(new LandingRoster.Target(UUID.randomUUID(), i, "Ship"+i, true));
        for (int size : new int[]{0, 1, 5, 6, 7, 11, 12, 4101}) {
            var fleet = new LandingRoster(many.subList(0, size), null);
            for (boolean planet : new boolean[]{false, true}) {
                int index = 0;
                var last = fleet.page(Integer.MAX_VALUE, PacketLandingMenu.MAX_ROWS, planet);
                for (int page = 0; page <= last.index(); page++) {
                    var view = fleet.page(page, PacketLandingMenu.MAX_ROWS, planet);
                    check(view.planet() == (planet && page == 0));
                    if (view.planet()) check(view.shipIndex(0) == -1);
                    for (int row = view.planet() ? 1 : 0; row < PacketLandingMenu.MAX_ROWS; row++) {
                        check(view.shipIndex(row) == (index < size ? index++ : -1));
                    }
                    check(view.shipIndex(PacketLandingMenu.MAX_ROWS) == -1);
                }
                check(index == size);
            }
        }

        var menu = new PacketLandingMenu();
        menu.home = "地球";
        menu.fromShip = true;
        menu.planetFirst = true;
        menu.pages = 3;
        menu.token = 10000231117L;
        menu.rows = List.of(new PacketLandingMenu.Row("测试飞船", false), new PacketLandingMenu.Row("Star", true));
        var buf = Unpooled.buffer();
        try {
            menu.toBytes(buf);
            var copy = new PacketLandingMenu();
            copy.fromBytes(buf);
            check(copy.rows.equals(menu.rows) && copy.fromShip && copy.planetFirst && copy.pages == 3 && copy.home.equals(menu.home) && !copy.canCreate);
            check(copy.token == menu.token && !buf.isReadable());
            menu.closed = true;
            menu.toBytes(buf);
            copy.fromBytes(buf);
            check(copy.closed && !buf.isReadable());
            var action = new PacketLandingAction(menu.token, 2);
            action.toBytes(buf);
            var reply = new PacketLandingAction();
            reply.fromBytes(buf);
            reply.toBytes(buf);
            check(buf.readLong() == menu.token && buf.readInt() == 2 && !buf.isReadable());
        } finally { buf.release(); }
        System.out.println("Landing roster and packet roundtrip: " + checks + " checks passed");
    }
}
