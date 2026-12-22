package com.interstellartravel.core.ship;

import com.interstellartravel.api.celestial.CelestialBody;
import com.interstellartravel.api.celestial.CelestialType;
import com.interstellartravel.api.ship.ShipStatus;
import com.interstellartravel.core.celestial.CelestialRegistry;
import com.interstellartravel.core.data.ShipWorldData;
import com.interstellartravel.tile.TileController;
import com.interstellartravel.tile.TileSpaceStationCore;
import com.interstellartravel.world.ModDimensions;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.lang.reflect.Proxy;
import java.net.URL;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import micdoodle8.mods.galacticraft.core.GCBlocks;
import micdoodle8.mods.galacticraft.core.dimension.WorldProviderOverworldOrbit;
import net.minecraft.block.state.IBlockState;
import net.minecraft.init.Blocks;
import net.minecraft.init.Bootstrap;
import net.minecraft.launchwrapper.Launch;
import net.minecraft.launchwrapper.LaunchClassLoader;
import net.minecraft.nbt.CompressedStreamTools;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraftforge.fml.common.FMLCommonHandler;

/** Standalone (-ea) with GC's orbit provider, in-memory blocks and no running server. */
public final class ShipCrashSelfTest {
    private static final ShipRegistry registry = ShipRegistry.INSTANCE;
    private static final BlockPos ORIGIN = new BlockPos(15, 62, -5);
    private static final String PLANET = "test:crash";
    private enum Case { COAST, AUTOPILOT, MISS, REPLACEMENT, NO_SNAPSHOT, OTHER_CORE, LARGE }

    private static final class Level extends World {
        final Map<BlockPos, IBlockState> states = new HashMap<>();
        final Map<BlockPos, TileEntity> tiles = new HashMap<>();
        int writes;
        boolean eastLoaded = true;

        Level() {
            super(null, new net.minecraft.world.storage.WorldInfo(new NBTTagCompound()),
                    new WorldProviderOverworldOrbit(), new net.minecraft.profiler.Profiler(), false);
            provider.setDimension(72);
        }

        @Override protected net.minecraft.world.chunk.IChunkProvider createChunkProvider() { return null; }
        @Override protected boolean isChunkLoaded(int x, int z, boolean empty) { return x != 1 || eastLoaded; }
        @Override public BlockPos getSpawnPoint() { return ORIGIN; }
        @Override public int getHeight() { return 256; }
        @Override public TileEntity getTileEntity(BlockPos pos) { return tiles.get(pos); }
        @Override public IBlockState getBlockState(BlockPos pos) {
            assert isBlockLoaded(pos);
            return states.getOrDefault(pos, Blocks.AIR.getDefaultState());
        }

        @Override public boolean setBlockState(BlockPos pos, IBlockState state, int flags) {
            assert isBlockLoaded(pos) && state.getBlock() == Blocks.AIR;
            writes++;
            states.put(pos, state);
            tiles.remove(pos);
            return true;
        }

        void install(BlockPos pos, TileEntity tile) {
            states.put(pos, Blocks.FURNACE.getDefaultState());
            tiles.put(pos, tile);
            tile.setWorld(this);
            tile.setPos(pos);
        }
    }

    private static void scan(TileSpaceStationCore core) {
        assert ModDimensions.isStationWorld(core.getWorld());
        for (int i = 0; i < 100 && core.isScanning(); i++) core.update();
    }

    public static void main(String[] args) throws Exception {
        if (!ShipCrashSelfTest.class.desiredAssertionStatus()) throw new AssertionError("Run with -ea");
        Bootstrap.register();
        // Let GC detect MCP names and let Forge broadcast to an empty server.
        if (Launch.classLoader == null) Launch.classLoader = new LaunchClassLoader(
                new URL[]{ World.class.getProtectionDomain().getCodeSource().getLocation() });
        var field = FMLCommonHandler.class.getDeclaredField("sidedDelegate");
        field.setAccessible(true);
        field.set(FMLCommonHandler.instance(), Proxy.newProxyInstance(field.getType().getClassLoader(),
                new Class<?>[]{field.getType()}, (obj, method, params) -> {
                    if (method.getName().equals("getServer")) return null;
                    throw new UnsupportedOperationException(method.toString());
                }));
        GCBlocks.breatheableAir = Blocks.SPONGE;
        CelestialRegistry.INSTANCE.register(CelestialBody.builder(PLANET, "Crash", CelestialType.PLANET)
                .mass(32).radius(1).position(0, 0, 0).build());
        for (Case test : Case.values()) check(test);
        checkImpact();
        System.out.println("Ship crash checks passed: " + java.util.Arrays.toString(Case.values()));
    }

    private static void check(Case test) throws Exception {
        Level world = new Level();
        var core = new TileSpaceStationCore() { @Override public void markDirty() {} };
        var ctrl = new TileController() { @Override public void markDirty() {} };
        world.install(ORIGIN, core);
        world.install(ORIGIN.east(), ctrl);
        world.states.put(ORIGIN.east(2), Blocks.STONE.getDefaultState());
        world.states.put(ORIGIN.east(3), Blocks.GLASS_PANE.getDefaultState());
        world.states.put(ORIGIN.up(), GCBlocks.breatheableAir.getDefaultState());
        world.states.put(ORIGIN.up(2), Blocks.IRON_BLOCK.getDefaultState());
        world.states.put(ORIGIN.east(9), Blocks.GLASS.getDefaultState());
        int parts = 5;
        if (test == Case.LARGE) {
            for (int i = 1; i <= 1100; i++)
                world.states.put(ORIGIN.west(i), Blocks.STONE.getDefaultState());
            parts += 1100;
        }

        ShipImpl ship = new ShipImpl();
        ship.setDimensionId("72");
        ship.setCelestialBodyId(PLANET);
        ship.setStatus(ShipStatus.COASTING);
        UUID id = ship.getUuid();
        registry.register(ship);
        core.setShipUuid(id);
        scan(core);
        assert core.getStructureBlocks().size() == parts : test;
        if (test == Case.MISS) {
            ship.setVelocity(5./1024, 0, 0);
            ship.setPosition(2./1024, 0, 0);
            registry.tickAll(100);
            registry.clearWrecks(d -> world);
            assert registry.get(id) == ship && world.writes == 0 && !ship.isDestroyed();
            registry.destroyShip(ship);
            core.onChunkUnload();
            scan(core);
            assert registry.get(id) == ship && !ship.isDestroyed() && world.writes == 0;
            registry.unregister(id);
            return;
        }

        var other = new ShipImpl();
        other.setDimensionId("72");
        other.setStatus(ShipStatus.FORMING);
        registry.register(other);
        if (test == Case.AUTOPILOT) {
            world.eastLoaded = false;
            reload();
            ship = (ShipImpl) registry.get(id);
        }
        if (test == Case.REPLACEMENT) world.states.put(ORIGIN.east(2), Blocks.GOLD_BLOCK.getDefaultState());
        if (test == Case.NO_SNAPSHOT) ship.hull = null;
        if (test == Case.OTHER_CORE) world.tiles.put(ORIGIN, new TileSpaceStationCore());
        ship.setStatus(test == Case.AUTOPILOT ? ShipStatus.TRAVELING : ShipStatus.COASTING);
        ship.setPosition((test == Case.COAST ? 1.1 : 2.) / 1024, 0, 0);
        ship.setVelocity((test == Case.COAST ? -5. : -100.) / 1024, 0, 0);
        registry.tickAll(101);
        assert ship.isDestroyed() && registry.get(id) == null && registry.getAll().size() == 1;
        assert registry.restoreShip(id) == null;
        registry.clearWrecks(d -> null);
        assert world.writes == 0;
        if (test == Case.NO_SNAPSHOT) {
            reload();
            assert !registry.crashLocked(id);
            core.onChunkUnload();
            scan(core);
        }
        assert registry.crashLocked(id) && registry.get(id) == null;
        registry.clearWrecks(d -> world);
        if (test == Case.LARGE) assert world.writes == 1105 && !world.tiles.containsKey(ORIGIN);
        if (test == Case.AUTOPILOT) {
            assert world.writes == 1 && world.tiles.get(ORIGIN) == core;
            reload();
            assert registry.crashLocked(id) && registry.get(id) == null;
            world.eastLoaded = true;
            core.onChunkUnload();
            scan(core);
            assert registry.get(id) == null;
            registry.clearWrecks(d -> world);
        }
        int expected = parts - (test == Case.REPLACEMENT || test == Case.OTHER_CORE ? 1 : 0);
        assert world.writes == expected : test + " removed " + world.writes;
        assert world.states.get(ORIGIN.east(9)).getBlock() == Blocks.GLASS;
        assert world.states.get(ORIGIN.up()).getBlock() == GCBlocks.breatheableAir;
        if (test == Case.REPLACEMENT) assert world.states.get(ORIGIN.east(2)).getBlock() == Blocks.GOLD_BLOCK;
        if (test == Case.OTHER_CORE) assert world.tiles.get(ORIGIN) instanceof TileSpaceStationCore;
        reload();
        registry.register(ship);
        assert registry.get(id) == null && registry.get(other.getUuid()) != null;
        registry.unregister(other.getUuid());
        registry.clearWrecks(d -> world);
        assert world.writes == expected;
    }

    // Run vanilla CommandKill with an isolated player list and no sockets or game save.
    private static final class CommandServer extends net.minecraft.server.MinecraftServer {
        private final Level level;
        CommandServer(Level level) {
            super(new java.io.File("."), java.net.Proxy.NO_PROXY, null, null, null, null, null);
            this.level = level;
            setPlayerList(new net.minecraft.server.management.PlayerList(this) {});
            net.minecraft.command.CommandBase.setCommandListener(null);
        }

        @Override public net.minecraft.entity.Entity getEntityFromUuid(UUID id) {
            return level.playerEntities.stream().filter(p -> p.getUniqueID().equals(id)).findFirst().orElse(null);
        }
        @Override public World getEntityWorld() { return level; }
        @Override public boolean init() { return false; }
        @Override public boolean canStructuresSpawn() { return false; }
        @Override public net.minecraft.world.GameType getGameType() { return net.minecraft.world.GameType.SURVIVAL; }
        @Override public net.minecraft.world.EnumDifficulty getDifficulty() { return net.minecraft.world.EnumDifficulty.NORMAL; }
        @Override public boolean isHardcore() { return false; }
        @Override public int getOpPermissionLevel() { return 4; }
        @Override public boolean shouldBroadcastRconToOps() { return false; }
        @Override public boolean shouldBroadcastConsoleToOps() { return false; }
        @Override public boolean isDedicatedServer() { return true; }
        @Override public boolean shouldUseNativeTransport() { return false; }
        @Override public boolean isCommandBlockEnabled() { return true; }
        @Override public String shareToLAN(net.minecraft.world.GameType gameType, boolean cheats) { return null; }
    }

    private static final class Pilot extends net.minecraft.entity.player.EntityPlayer {
        String death;
        int reports;

        Pilot(Level level, String name, double dx, double y, double dz) {
            super(level, new com.mojang.authlib.GameProfile(UUID.randomUUID(), name));
            level.playerEntities.add(this);
            setPosition(ORIGIN.getX() + dx, y, ORIGIN.getZ() + dz);
            reports = 0;
        }
        @Override public boolean isSpectator() { return false; }
        @Override public boolean isCreative() { return false; }
        @Override public net.minecraft.util.math.Vec3d getPositionVector() {
            reports++;
            return super.getPositionVector();
        }
        @Override public boolean attackEntityFrom(net.minecraft.util.DamageSource source, float amount) {
            assert source == net.minecraft.util.DamageSource.OUT_OF_WORLD && amount == Float.MAX_VALUE;
            getCombatTracker().trackDamage(source, getHealth(), amount);
            setHealth(0);
            ShipImpact.onDeath(new net.minecraftforge.event.entity.living.LivingDeathEvent(this, source));
            death = getCombatTracker().getDeathMessage().getUnformattedText();
            return true;
        }
    }

    private static void checkImpact() {
        Level level = new Level();
        var server = new CommandServer(level);
        var center = new Pilot(level, "Steve", 0, 62, 0);
        var corner = new Pilot(level, "Alex", -999.99, 5000, 999.99);
        var edgeX = new Pilot(level, "East", 1000, 62, 0);
        var edgeZ = new Pilot(level, "North", 0, 62, -1000);
        var far = new Pilot(level, "Far", -1001, 60, 0);
        var other = new Pilot(new Level(), "Other", 0, 62, 0);
        level.playerEntities.add(other);
        var commands = new java.util.ArrayList<String>();
        ShipImpact.killNearby(level, ORIGIN, "地球", command -> {
            commands.add(command);
            int count = server.getCommandManager().executeCommand(server, command);
            assert count == 1 : command;
        });
        assert commands.equals(java.util.List.of("kill " + center.getUniqueID(), "kill " + corner.getUniqueID()));
        assert "Steve化作一颗流星撞击了地球".equals(center.death) : center.death;
        assert "Alex化作一颗流星撞击了地球".equals(corner.death) : corner.death;
        assert edgeX.death == null && edgeZ.death == null && far.death == null && other.death == null;
        assert edgeX.reports == 1 && edgeZ.reports == 1 && far.reports == 1 && other.reports == 0;
        server.getCommandManager().executeCommand(server, "kill " + far.getUniqueID());
        assert far.death != null && !far.death.contains("流星") : far.death;
        System.out.println("Player reports, /kill, death text, strict X/Z bounds and other worlds passed");
    }

    private static void reload() throws Exception {
        var data = new ShipWorldData();
        data.bindShipWriter(registry::writeShips);
        var bytes = new ByteArrayOutputStream();
        CompressedStreamTools.writeCompressed(data.writeToNBT(new NBTTagCompound()), bytes);
        var copy = new ShipWorldData();
        copy.readFromNBT(CompressedStreamTools.readCompressed(new ByteArrayInputStream(bytes.toByteArray())));
        registry.readShips(copy.getShipData());
    }
}
