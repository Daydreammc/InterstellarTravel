package com.interstellartravel.core.ship;

import com.interstellartravel.entity.EntityRocket;
import com.interstellartravel.core.ship.Guidance.V;
import com.interstellartravel.math.UnitConverter;
import com.interstellartravel.api.celestial.CelestialBody;
import com.interstellartravel.api.celestial.CelestialType;
import com.interstellartravel.api.ship.ShipStatus;
import com.interstellartravel.core.celestial.CelestialRegistry;
import com.interstellartravel.tile.TileHallThruster;
import com.interstellartravel.math.MassMath;
import com.interstellartravel.math.RocketGeometry;
import com.interstellartravel.math.ThrusterMode;
import com.interstellartravel.tile.TileController;
import com.interstellartravel.tile.TileThruster;
import com.interstellartravel.tile.TileRotationalThruster;
import net.minecraft.init.Bootstrap;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.nbt.NBTTagCompound;

/** Headless tests for mode accounting and synchronization of an assembled rocket. */
public final class PropulsionSelfTest {
    private static final class TestShip extends ShipImpl {
        private long amount = 100;
        private int fuelRequests;
        private final TileController controller = new TileController() {
            @Override public long consumeTankFuel(long request) {
                fuelRequests++;
                long paid = Math.min(request, amount);
                amount -= paid;
                return paid;
            }
        };
        @Override TileController navigationController() { return controller; }
        @Override public long getFuel() { return amount; }
        @Override public double getMass() { return 100; }
    }

    private static final class Rocket extends EntityRocket {
        Rocket() { super(null); }
        net.minecraft.entity.Entity rider;
        @Override public boolean isPassenger(net.minecraft.entity.Entity entity) { return entity == rider; }
        NBTTagCompound save() {
            var tag = new NBTTagCompound();
            writeEntityToNBT(tag);
            return tag;
        }
        void load(NBTTagCompound tag) { readEntityFromNBT(tag); }
    }

    private static void close(double actual, double expected) {
        if (!(Math.abs(actual - expected) < 1e-8)) throw new AssertionError(actual + " != " + expected);
    }

    private static void reverseThroughZero() {
        // Exact stop, overshoot in one tick, and a reverse start from rest.
        for (double initial : new double[]{2, 2.25, 0}) {
            var ship = new ShipImpl();
            ship.setStatus(ShipStatus.DOCKED);
            ship.setVelocity(initial, 0, 0);
            ship.setControlState(-1, 0, 0, 0);
            var axis = ManualFlight.forward(ship);
            ship.setStatus(ShipStatus.COASTING);
            for (int tick = 0; tick < 100; tick++) {
                var force = ManualFlight.worldForce(ship, new Guidance.V(ship.getThrottleForward(), 0, 0));
                close(force.dot(axis), -1);
                var next = new Guidance.V(ship.getVelocityX(), ship.getVelocityY(), ship.getVelocityZ()).add(force);
                ship.setVelocity(next.x(), next.y(), next.z());
                close(next.dot(axis), initial - tick - 1);
                close(ManualFlight.forward(ship).dot(axis), 1);
                if (tick == 1 || tick == 10) {
                    var restored = new ShipImpl();
                    restored.readFromNBT(ship.writeToNBT(new NBTTagCompound()));
                    ship = restored;
                    close(ManualFlight.forward(ship).dot(axis), 1);
                }
            }
            ship.setControlState(0, 0, 0, 0);
            ship.setVelocity(0, 3, 0);
            close(ManualFlight.forward(ship).dot(axis), 1);
            ship.rotateManual(Math.PI / 2);
            var turned = ManualFlight.forward(ship);
            close(turned.dot(axis), 0);
            var saved = ship.writeToNBT(new NBTTagCompound());
            ship.readFromNBT(saved);
            close(ManualFlight.forward(ship).dot(turned), 1);
            ship.setStatus(ShipStatus.TRAVELING);
            close(ManualFlight.forward(ship).dot(turned), 1);
            ship.setVelocity(-1, 0, 0);
            ship.setStatus(ShipStatus.COASTING);
            ship.setVelocity(1, 0, 0);
            close(ManualFlight.forward(ship).dot(turned), 1);
            ship.setStatus(ShipStatus.DOCKED);
            close(ManualFlight.forward(ship).dot(turned), 1);
        }
        System.out.println("Reverse flight: zero crossing, overshoot, rest, steering, reload and handover passed");
    }

    private static void orbitalHeading() {
        double u=UnitConverter.SUB_UNITS_PER_AU;
        var body=CelestialBody.builder("test:heading","Heading",CelestialType.PLANET)
                .mass(32).radius(1).position(0,0,0).build();
        double mu=Guidance.mu(body), r=ShipRegistry.parkingOrbitRadiusOf(body);
        double speed=Math.sqrt(mu/r), dt=.05, step=speed/r*dt;
        var registry=new ShipRegistry();
        // At the endpoints of an ellipse the curvature is a/b^2 at both ends.
        double a=20/u, e=.4;
        for (double d : new double[]{a*(1-e),a*(1+e)}) {
            double v=Math.sqrt(mu*(2/d-1/a));
            var rate=Guidance.orbitalAngularVelocity(new V(d,0,0),new V(0,0,v),mu);
            close(rate.y(),-v/(a*(1-e*e)));
        }
        // Away from an apsis the radial speed cannot be treated as tangential.
        var radial=new V(r,0,0);
        close(Guidance.orbitalAngularVelocity(radial,new V(speed,-speed,0),mu).z(),-speed/(2*r));
        close(Guidance.orbitalAngularVelocity(radial,V.ZERO,mu).len(),0);
        close(Guidance.orbitalAngularVelocity(radial,radial,mu).len(),0);
        var free=new TestShip();
        free.setVelocity(1/u,0,0);
        free.setStatus(ShipStatus.TRAVELING);
        registry.advanceFlight(free,1,new V(0,0,5),0);
        close(free.viewDirection()[0],1);

        CelestialRegistry.INSTANCE.register(body);
        try {
            // The moving body's translation must not tilt the turn axis or change its rate.
            double drift=3*speed;
            registry.tickAll(0);
            body.setPosition(0,drift*dt,0);
            registry.tickAll(1);
            for (var status : new ShipStatus[]{ShipStatus.COASTING,ShipStatus.TRAVELING,ShipStatus.DOCKED}) {
                for (int sign : new int[]{-1,1}) {
                    var ship=new TestShip();
                    ship.setCelestialBodyId(body.getId());
                    ship.setPosition(r,body.getY(),0);
                    ship.setVelocity(speed,0,0); // nose is radial, not tangent
                    ship.setVelocity(0,drift,sign*speed);
                    ship.setStatus(status);
                    if (status==ShipStatus.DOCKED) {
                        registry.enterParkingOrbit(ship);
                        registry.tickManual(ship);
                    } else {
                        registry.advanceFlight(ship,100,V.ZERO,0);
                    }
                    close(ship.viewDirection()[0],Math.cos(step));
                    close(ship.viewDirection()[1],0);
                    close(ship.viewDirection()[2],sign*Math.sin(step));
                    var copy=new TestShip();
                    copy.readFromNBT(ship.writeToNBT(new NBTTagCompound()));
                    close(copy.headingReference().dot(ship.headingReference()),1);
                    if (status==ShipStatus.DOCKED) {
                        registry.tickManual(copy);
                        close(copy.getZ()/r,sign*Math.sin(2*step));
                        close(copy.viewDirection()[2],sign*Math.sin(2*step));
                    }
                }
            }
            // Drive the live automatic flight loop in overlapping gravity fields.
            // Both influence velocity, only the primary sets the osculating plane.
            var secondary=CelestialBody.builder("test:secondary","Secondary",CelestialType.PLANET)
                    .mass(16).radius(1).position(r,body.getY()+r,0).build();
            CelestialRegistry.INSTANCE.register(secondary);
            var auto=new TestShip();
            try {
                auto.setStatus(ShipStatus.TRAVELING);
                auto.setTravelTargetBodyId(body.getId());
                auto.setPosition(r,body.getY(),0);
                auto.setVelocity(0,0,1.2*speed);
                registry.register(auto);
                registry.tickAll(2);
                close(auto.viewDirection()[0],-Math.sin(step/1.2));
                close(auto.viewDirection()[1],0);
                close(auto.viewDirection()[2],Math.cos(step/1.2));
                close(auto.getVelocityX(),-mu*dt/(r*r));
                close(auto.getVelocityY(),Guidance.mu(secondary)*dt/(r*r));
                if (auto.getStatus()!=ShipStatus.TRAVELING) throw new AssertionError("unexpected docking");
            } finally {
                registry.unregister(auto.getUuid());
                CelestialRegistry.INSTANCE.unregister(secondary.getId());
            }
            var tilted=new TestShip();
            tilted.setStatus(ShipStatus.DOCKED);
            tilted.setCelestialBodyId(body.getId());
            tilted.setPosition(r,body.getY(),0);
            tilted.setVelocity(0,drift+speed,0);
            registry.enterParkingOrbit(tilted);
            for (int i=0;i<1000;i++) registry.tickManual(tilted);
            close(tilted.viewDirection()[0],-Math.sin(1000*step));
            close(tilted.viewDirection()[1],Math.cos(1000*step));
            close((tilted.getY()-body.getY())/r,Math.sin(1000*step));
            close(tilted.getZ(),0);
        } finally {
            CelestialRegistry.INSTANCE.unregister(body.getId());
        }
        System.out.println("Inertial heading: ellipse, drift, both senses, parking plane and reload passed");
    }

    private static void idleOrbit() {
        var registry = CelestialRegistry.INSTANCE;
        var planet = CelestialBody.builder("test:idle_orbit", "Idle orbit", CelestialType.PLANET)
                .mass(32).radius(1).position(0, 0, 0).build();
        registry.register(planet);
        var ship = new TestShip();
        ship.setStatus(ShipStatus.COASTING);
        ship.setCelestialBodyId(planet.getId());
        double radius = ShipRegistry.parkingOrbitRadiusOf(planet);
        ship.setPosition(radius, 0, 0);
        ship.setVelocity(0, 0, Math.sqrt(Guidance.mu(planet) / radius));
        ship.consumeFuel(.25);
        double fuelBefore = ship.availableFuel();
        int requestsBefore = ship.fuelRequests;
        // Values that the GUI shows as 0% must become exactly zero on the server.
        ship.setControlState(.004, -.004, .0001, -.0001, .004);
        if (ship.hasManualControl()) throw new AssertionError("hidden idle throttle");
        for (int i = 0; i < 2000; i++) ShipRegistry.INSTANCE.tickManual(ship);
        close(ship.availableFuel(), fuelBefore);
        close(ship.getFuel(), 99);
        if (ship.fuelRequests != requestsBefore) throw new AssertionError("idle fuel drain");
        if (ship.isDestroyed() || ship.getX() == radius || ship.getVelocityX() == 0)
            throw new AssertionError("gravity and inertia must continue with zero throttle");

        ship.setControlState(0, .3, 0, 0, -.3);
        if (ship.hasManualControl()) throw new AssertionError("opposite vertical controls");
        ShipRegistry.INSTANCE.tickManual(ship);
        close(ship.availableFuel(), fuelBefore);

        ship.setControlState(.2, .3, .4, -.5, -.1);
        var copy = new TestShip();
        copy.readFromNBT(ship.writeToNBT(new NBTTagCompound()));
        close(copy.getThrottleForward(), .2);
        close(copy.getVerticalThrottle(), .3);
        close(copy.getThrottleVertical(), .2);
        close(copy.getAdjustThrottle(), -.1);
        close(copy.getAngularThrottle(), .4);
        close(copy.getStrafe(), -.5);
        copy.setStatus(ShipStatus.DOCKED);
        if (copy.hasManualControl()) throw new AssertionError("docking retains thrust");
        copy.setControlState(1, 1, 1, 1);
        copy.setStatus(ShipStatus.TRAVELING);
        if (!ShipRegistry.INSTANCE.cancelAutopilot(copy) || copy.hasManualControl())
            throw new AssertionError("cancellation retains thrust");
        registry.unregister(planet.getId());
    }

    private static void directionalLimits() {
        for (EnumFacing front : EnumFacing.HORIZONTALS) {
            EnumFacing[] thrust = {front, front.getOpposite(), front.rotateYCCW(), front.rotateY(),
                    EnumFacing.UP, EnumFacing.DOWN};
            for (int i = 0; i < thrust.length; ++i)
                close(ThrustDirection.relativeTo(front, thrust[i]).ordinal(), i);
        }

        var ship = new TestShip();
        var mounts = new java.util.LinkedHashMap<BlockPos, TileEntity>();
        var controller = new TileController() {
            @Override public boolean isOperational() { return true; }
            @Override public ShipImpl getShip() { return ship; }
            @Override public java.util.Set<BlockPos> navigationMounts() { return mounts.keySet(); }
            @Override public TileEntity loadedMotor(BlockPos pos) { return mounts.get(pos); }
            TileThruster install(EnumFacing thrust, int tier, boolean clear) {
                var motor = new TileThruster() {
                    @Override public boolean hasFrontClearance() { return clear; }
                };
                motor.setTier(tier);
                motor.setFacing(thrust.getOpposite());
                mounts.put(new BlockPos(mounts.size(), 0, 0), motor);
                return motor;
            }
            TileHallThruster hall(EnumFacing thrust) {
                var motor = new TileHallThruster() {
                    @Override public boolean hasFrontClearance() { return true; }
                };
                motor.setFacing(thrust.getOpposite());
                motor.getEnergyStorage().setEnergyStored(10000);
                motor.setMaxRfPerTick(2000);
                mounts.put(new BlockPos(mounts.size(), 0, 0), motor);
                return motor;
            }
        };
        // Check both the launch preflight and the live power calculation for every controller facing.
        for (EnumFacing front : EnumFacing.HORIZONTALS) {
            controller.setLastKnownFacing(front);
            for (var offAxis : new EnumFacing[]{front.rotateY(), front.rotateYCCW(), EnumFacing.UP, EnumFacing.DOWN}) {
                controller.install(offAxis, 0, true);
                controller.install(offAxis, 1, true);
                controller.hall(offAxis);
            }
            controller.install(front, 0, false);
            controller.install(front.getOpposite(), 0, true).setSuppressed(true);
            if (controller.navigationPower(1, 100) != TileController.NavigationPower.NONE
                    || controller.navigationPower(1, 100, 100, 1) != TileController.NavigationPower.NONE)
                throw new AssertionError("off-axis navigation thrust facing " + front);

            double forward = controller.install(front, 0, true).getThrustAt(1);
            var axial = controller.navigationPower(1, 100, 100, 1);
            close(axial.chemical(), forward);
            close(axial.electric(), 0);
            var rear = controller.hall(front.getOpposite());
            var electricOnly = controller.navigationPower(1, 100, 0, 1);
            if (!electricOnly.hallThrusters().equals(java.util.List.of(rear)))
                throw new AssertionError("wrong Hall thruster facing " + front);
            double expected = rear.getAvailableThrust();
            close(electricOnly.fireElectric(1), expected);
            if (rear.getLastConsumedRf() <= 0) throw new AssertionError("no axial Hall burn");
            for (var tile : mounts.values())
                if (tile instanceof TileHallThruster hall && hall != rear) close(hall.getLastConsumedRf(), 0);
            mounts.clear();
        }
        controller.setLastKnownFacing(EnumFacing.EAST);
        controller.install(EnumFacing.EAST, 0, false);
        controller.install(EnumFacing.EAST, 0, true).setSuppressed(true);
        double t1 = controller.install(EnumFacing.EAST, 0, true).getThrustAt(1);
        controller.install(EnumFacing.EAST, 0, true);
        double t2 = controller.install(EnumFacing.EAST, 1, true).getThrustAt(1);
        controller.install(EnumFacing.WEST, 0, true);
        controller.install(EnumFacing.UP, 0, true);
        controller.install(EnumFacing.SOUTH, 0, true);
        int[] counts = controller.availableThrusterCounts();
        close(counts[ThrustDirection.FORWARD.group(0)], 2);
        close(counts[ThrustDirection.FORWARD.group(1)], 1);
        close(counts[ThrustDirection.BACKWARD.group(0)], 1);
        close(counts[ThrustDirection.RIGHT.group(0)], 1);
        close(counts[ThrustDirection.LEFT.group(0)], 0);
        close(counts[ThrustDirection.UP.group(0)], 1);
        ship.setControlState(1, 1, 0, 1);
        var burn = ManualFlight.compute(ship, controller, 100);
        close(burn.force().z(), t1 + t2);
        close(burn.force().x(), -t1);
        close(burn.force().y(), t1);
        close(burn.thrust(), 3 * t1 + t2);
        close(ManualFlight.compute(ship, controller, 2000).thrust(), 4 * t1 + t2);
        close(controller.navigationPower(1, 100).chemical(), t1 + t2);
        close(controller.navigationPower(1, 2000).chemical(), 2 * t1 + t2);

        var back = controller.hall(EnumFacing.WEST);
        var extra = controller.hall(EnumFacing.WEST);
        var up = controller.hall(EnumFacing.UP);
        counts = controller.availableThrusterCounts();
        close(counts[ThrustDirection.BACKWARD.group(ThrustDirection.HALL)], 2);
        close(counts[ThrustDirection.UP.group(ThrustDirection.HALL)], 1);
        ship.amount = 0;
        double hallPower = back.getAvailableThrust();
        var power = controller.navigationPower(1, 100);
        close(power.electric(), hallPower);
        close(power.hallThrusters().size(), 1);
        close(back.getLastConsumedRf() + extra.getLastConsumedRf() + up.getLastConsumedRf(), 0);
        ship.setControlState(-1, 1, 0, 0);
        var electric = ManualFlight.compute(ship, controller, 100);
        close(electric.force().z(), -hallPower);
        close(electric.force().y(), hallPower);
        close(extra.getLastConsumedRf(), 0);
        System.out.println("Directional thrust: axes, clearance, caps, navigation and Hall power passed");
    }

    private static void idleHall() {
        var hall = new TileHallThruster() {
            @Override public boolean hasFrontClearance() { return true; }
        };
        hall.getEnergyStorage().setEnergyStored(10000);
        hall.setMaxRfPerTick(2000);
        double full = hall.getAvailableThrust();
        if (!(full > 0)) throw new AssertionError("Hall capacity");
        var preview = new TileController.NavigationPower(0, full, 0, java.util.List.of(hall), 1);
        for (int i = 0; i < 2000; i++) {
            close(hall.getAvailableThrust(), full);
            close(hall.fire(0), 0);
            close(preview.fireElectric(0), 0);
        }
        close(hall.getEnergyStorage().getEnergyStoredLong(), 10000);
        close(hall.getLastConsumedRf(), 0);
        close(hall.getCurrentThrust(), 0);
        close(preview.fireElectric(.5), full * .5);
        close(hall.getEnergyStorage().getEnergyStoredLong(), 9950);
        close(hall.getLastConsumedRf(), 50);
        close(hall.getCurrentThrust(), full * .5);
        hall.setSuppressed(true);
        close(hall.fire(1), 0);
        close(hall.getEnergyStorage().getEnergyStoredLong(), 9950);
    }

    public static void main(String[] args) {
        Bootstrap.register();
        reverseThroughZero();
        idleOrbit();
        orbitalHeading();
        idleHall();
        directionalLimits();
        for (var mode : ThrusterMode.values()) {
            int ticks = mode == ThrusterMode.NORMAL ? 100 : 20;
            double thrust = 1000 * mode.output;
            double cost = MassMath.fuelConsumptionPerTick(mode.fuelEquivalent(thrust));
            close(thrust * ticks, 10000);
            close(mode.demand(1000) * ticks, mode == ThrusterMode.NORMAL ? 5000 : 10000);
            var ship = new TestShip();
            for (int i = 0; i < ticks; i++) {
                ship.consumeFuel(cost);
                if (i == 3) {
                    var next = new TestShip();
                    next.amount = ship.amount;
                    next.readFromNBT(ship.writeToNBT(new NBTTagCompound()));
                    ship = next;
                }
            }
            close(ship.availableFuel(), mode == ThrusterMode.NORMAL ? 97.5 : 95);
            close(ship.getFuel(), mode == ThrusterMode.NORMAL ? 97 : 95);
        }
        for (int tier = 0; tier < 5; tier++) {
            var motor = new TileThruster() {
                @Override public boolean hasFrontClearance() { return true; }
            };
            motor.setTier(tier);
            double old = motor.getTierDefinition().thrustAt(1);
            if (old <= 0) throw new AssertionError("tier " + tier);
            close(motor.getThrustAt(1), old / 10);
            motor.toggleMode();
            close(motor.getThrustAt(1), old / 2);
            motor.setSuppressed(true);
            close(motor.getCurrentThrust(), 0);
        }
        var rotor = new TileRotationalThruster() {
            @Override public boolean hasFrontClearance() { return true; }
        };
        rotor.setFuelConsumedPerTick(10000);
        close(rotor.getAngularContribution(100), .001);
        rotor.toggleMode();
        close(rotor.getAngularContribution(100), .005);
        close(RocketGeometry.height(5), 155.0 / 16);
        var passenger = new EntityRocket(null) {
            { setSize(.6f, 1.8f); }
            @Override public float getEyeHeight() { return 1.62f; }
        };
        for (int sections = 1; sections <= 63; sections++) {
            Rocket rocket = new Rocket();
            rocket.setPartCount("body", sections);
            rocket.setPartCount("tank", 2);
            rocket.setFuel(64000);
            rocket.setSegmentMaterial(sections - 1, "blue");
            var copy = new Rocket();
            copy.load(rocket.save());
            close(copy.getBodyCount(), sections);
            close(copy.height, sections + 75.0 / 16);
            close(copy.getEntityBoundingBox().maxY - copy.getEntityBoundingBox().minY, copy.height);
            close(copy.getFuel(), 64000);
            copy.rider = passenger;
            copy.setPosition(4.5, 62.25, -3.5);
            copy.updatePassenger(passenger);
            var box = passenger.getEntityBoundingBox();
            close(box.minY + passenger.getEyeHeight(), copy.posY + sections + 1 + 18.0 / 16);
            close((box.minX + box.maxX) / 2, copy.posX);
            close((box.minZ + box.maxZ) / 2, copy.posZ);
            if (box.maxY >= copy.getEntityBoundingBox().maxY) throw new AssertionError("head outside nose");
            close(copy.getMountedYOffset() + 1.62, sections + 1 + 18.0 / 16);
            if (copy.getMountedYOffset() < 0 || copy.getMountedYOffset() + 1.8 >= copy.height)
                throw new AssertionError("rider outside cockpit");
            close(RocketGeometry.sectionAt(sections + .999), sections - 1);
            if (!"blue".equals(copy.segmentMaterial(sections - 1))) throw new AssertionError("paint");
        }
        System.out.println("Propulsion: idle orbit, Hall preview/partial burn, equal impulse, partial mB, save/load and 63 rocket lengths passed");
    }
}
