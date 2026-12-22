package com.interstellartravel.compat.galacticraft;

import com.interstellartravel.api.ship.IShip;
import com.interstellartravel.api.ship.ShipStatus;
import java.util.*;
import java.util.function.ToIntFunction;

/** A ship can move away from the planet which originally hosted its GC station.
 * A station with no ship record is a separate recovery destination for its owner. */
record LandingRoster(List<Target> ships, Integer originalStation) {
    record Target(UUID ship, int station, String name, boolean shared) {}

    /** Absolute indices in the frozen, server-side ship list. A planet is an extra first row. */
    record Page(int index, int count, int first, int end, boolean planet) {
        int shipIndex(int row) {
            int i = first + row - (planet ? 1 : 0);
            return row >= 0 && i >= first && i < end ? i : -1;
        }
    }

    Page page(int requested, int size, boolean unlockedPlanet) {
        int extra = unlockedPlanet ? 1 : 0;
        int count = Math.max(1, (ships.size() + extra + size - 1) / size);
        int index = Math.max(0, Math.min(requested, count - 1));
        int start = index * size - extra;
        return new Page(index, count, Math.max(0, start), Math.min(start + size, ships.size()),
                index == 0 && unlockedPlanet);
    }

    Integer resolve(int index, LandingRoster current) {
        if (index < 0 || index >= ships.size()) return null;
        Target selected = ships.get(index);
        return current.ships.stream().anyMatch(t -> t.ship.equals(selected.ship) && t.station == selected.station)
                ? selected.station : null;
    }

    static LandingRoster collect(Collection<IShip> registry, UUID pilot, int home, String orbitId,
                                 Set<Integer> permittedStations, Integer ownStation,
                                 ToIntFunction<String> surface) {
        List<Target> ships = new ArrayList<>();
        Integer original = ownStation != null && permittedStations.contains(ownStation) ? ownStation : null;
        for (IShip ship : registry) {
            int station;
            try { station = Integer.parseInt(ship.getDimensionId()); }
            catch (NumberFormatException invalid) { continue; }
            // Even a hidden, destroyed or departing ship must suppress the bare-station shortcut.
            if (original != null && original == station) original = null;
            if (!permittedStations.contains(station) || ship.isDestroyed()
                    || ship.getStatus() != ShipStatus.DOCKED || !ship.isVisibleTo(pilot)
                    || ship.getCelestialBodyId() == null) continue;
            // An orbital rendezvous works even if this body has no landable dimension.
            // Never treat two unrelated unknown dimensions as the same planet.
            String body = ship.getCelestialBodyId();
            boolean sameOrbit = orbitId != null && !orbitId.isBlank() && orbitId.equals(body);
            if (!sameOrbit && (home == Integer.MIN_VALUE || surface.applyAsInt(body) != home)) continue;
            String name = ship.getName();
            if (name == null || name.isBlank()) name = "未命名飞船";
            ships.add(new Target(ship.getUuid(), station, name, ship.isPublic()));
        }
        ships.sort(Comparator.comparing(Target::name).thenComparing(Target::ship));
        return new LandingRoster(List.copyOf(ships), original);
    }
}
