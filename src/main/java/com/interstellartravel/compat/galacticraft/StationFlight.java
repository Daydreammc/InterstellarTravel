package com.interstellartravel.compat.galacticraft;

import com.interstellartravel.compat.ReflectHelper;
import com.interstellartravel.config.Config;
import com.interstellartravel.core.celestial.CelestialRegistry;
import com.interstellartravel.entity.EntityRocket;
import com.interstellartravel.world.ModDimensions;
import com.interstellartravel.world.StationManager;
import com.interstellartravel.item.ItemPackedRocket;
import com.interstellartravel.core.registry.ModItems;
import micdoodle8.mods.galacticraft.api.prefab.entity.EntitySpaceshipBase;
import net.minecraft.item.ItemStack;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.nbt.NBTTagCompound;

import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import net.minecraft.world.storage.WorldSavedData;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.PlayerEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;

public final class StationFlight {
    private static final String GC="micdoodle8.mods.galacticraft.";
    private static final String WORLD_UTIL=GC+"core.util.WorldUtil";

    static final String PENDING = "interstellar_travel:incoming_rocket";

    private static final String GC_REGISTRY=GC+"api.GalacticraftRegistry";

    /**
     * Let Galacticraft run its complete transfer and arrival sequence, including lander,
     * balloon or parachute creation. Add a fallback only when its registry resolves no handler.
     */
    private static Object surfaceLandingHandler(World world) {
        if (world==null || ModDimensions.isStationWorld(world)) return null;
        Class<?> provider=world.provider.getClass();
        Object existing=ReflectHelper.invokeStatic(GC_REGISTRY,"getTeleportTypeForDimension",
                new Class<?>[]{Class.class},new Object[]{provider});
        if (existing!=null) return existing;
        Class<?> type=ReflectHelper.findClass(GC+"api.world.ITeleportType");
        Class<?> moon=ReflectHelper.findClass(GC+"core.dimension.TeleportTypeMoon");
        Class<?> gcProvider=ReflectHelper.findClass(GC+"api.world.IGalacticraftWorldProvider");
        if(type==null || moon==null || gcProvider==null) return null;
        Object fallback=ReflectHelper.newInstance(moon,new Class<?>[0],new Object[0]);
        if(fallback==null) return null;
        Class<?> registryKey=gcProvider.isAssignableFrom(provider) ? provider : net.minecraft.world.WorldProviderSurface.class;
        ReflectHelper.invokeStatic(GC_REGISTRY,"registerTeleportType",new Class<?>[]{Class.class,type},
                new Object[]{registryKey,fallback});
        return ReflectHelper.invokeStatic(GC_REGISTRY,"getTeleportTypeForDimension",
                new Class<?>[]{Class.class},new Object[]{provider});
    }

    @SubscribeEvent
    public void installSurfaceFallback(net.minecraftforge.event.world.WorldEvent.Load event) {
        World world=event.getWorld();
        Class<?> provider=ReflectHelper.findClass(GC+"api.world.IGalacticraftWorldProvider");
        if (!world.isRemote && provider!=null && provider.isInstance(world.provider)
                && !ModDimensions.isStationWorld(world)) surfaceLandingHandler(world);
    }

    public static boolean landOnBody(EntityPlayerMP player,EntityRocket rocket,String id) {
        WorldServer source=player.getServerWorld();
        if(player.getRidingEntity()!=rocket || rocket.world!=source) return false;
        var registry=CelestialRegistry.INSTANCE;
        var body=id==null || id.isBlank() ? null : registry.get(id);
        int dimension=Integer.MIN_VALUE;
        if(body!=null) {
            var type=body.getType();
            if(!(type==com.interstellartravel.api.celestial.CelestialType.PLANET
                    || type==com.interstellartravel.api.celestial.CelestialType.SATELLITE)
                    || !registry.isUnlockedFor(body,player)) return false;
            dimension=surfaceDimension(body);
        }
        if (dimension == player.dimension || !registeredSurface(dimension)) return false;
        WorldServer destination=player.getServer().getWorld(dimension);
        if (!validSurface(destination, dimension)) return false;
        return transfer(player, rocket, dimension);
    }

    static boolean transfer(EntityPlayerMP player, EntityRocket rocket, int dimension) {
        WorldServer source = player.getServerWorld();
        if (rocket.world != source || rocket.landingPilot() != player || dimension == player.dimension) return false;
        NBTTagCompound data = player.getEntityData();
        NBTTagCompound persisted = data.getCompoundTag(EntityPlayer.PERSISTED_NBT_TAG);
        if (persisted.hasKey(PENDING)) return false;
        ItemStack packed = rocket.packedStack();
        if (!ItemPackedRocket.isPackedRocket(packed)) return false;
        // GC handles the pilot and the destination's normal lander. Never transfer
        // the live rocket as well, or leave an orbiting entity awaiting a chunk reload.
        player.dismountRidingEntity();
        ReflectHelper.invokeStatic(WORLD_UTIL,"transferEntityToDimension",
                new Class<?>[]{Entity.class,int.class,WorldServer.class},new Object[]{player,dimension,source});
        if (player.dimension != dimension) {
            player.startRiding(rocket,true);
            return false;
        }
        finishTransfer(rocket,player.getEntityData(),dimension,packed);
        return true;
    }

    static void finishTransfer(EntityRocket rocket, NBTTagCompound data, int dimension, ItemStack packed) {
        NBTTagCompound persisted = data.getCompoundTag(EntityPlayer.PERSISTED_NBT_TAG);
        NBTTagCompound pending = new NBTTagCompound();
        pending.setInteger("Destination",dimension);
        pending.setTag("Rocket",packed.getTagCompound().copy());
        pending.setFloat("Yaw",rocket.rotationYaw);
        pending.setUniqueId("Id",rocket.getUniqueID());
        persisted.setTag(PENDING,pending);
        data.setTag(EntityPlayer.PERSISTED_NBT_TAG,persisted);
        rocket.world.removeEntity(rocket);
    }

    static boolean registeredSurface(int dimension) {
        if (dimension == Integer.MIN_VALUE || dimension == -1
                || !net.minecraftforge.common.DimensionManager.isDimensionRegistered(dimension)) return false;
        var stations = micdoodle8.mods.galacticraft.core.util.WorldUtil.registeredSpaceStations;
        return stations == null || !stations.containsKey(dimension);
    }

    static boolean validSurface(World world, int dimension) {
        return world != null && world.provider.getDimension() == dimension && registeredSurface(dimension)
                && surfaceLandingHandler(world) != null;
    }

    static int surfaceDimension(com.interstellartravel.api.celestial.ICelestialBody body) {
        if (body == null) return Integer.MIN_VALUE;
        if (CelestialRegistry.EARTH_ID.equals(body.getId())) return 0;
        int dim = resolveDimension(body);
        // Stale GC entries can still contain the Nether or the default overworld placeholder.
        if (dim == -1 || (dim == 0 && !CelestialRegistry.EARTH_ID.equals(
                com.interstellartravel.core.celestial.SolarSystemIds.body(body.getId())))) return Integer.MIN_VALUE;
        return dim;
    }

    private static int resolveDimension(com.interstellartravel.api.celestial.ICelestialBody body) {
        Integer numeric = GalacticraftPlanetLoader.dimensionIdOf(body.getId());
        if (numeric != null) return numeric;
        String raw=body.getDimensionId();
        // Built-in solar-system entries often have no dimension even when GC loaded the same planet.
        if ((raw == null || raw.isBlank()) && body.getId().startsWith("interstellar_travel:")) {
            String alias = "galacticraft:" + body.getId().substring("interstellar_travel:".length());
            Integer linked = GalacticraftPlanetLoader.dimensionIdOf(alias);
            if (linked != null) return linked;
        }
        if ("overworld".equals(raw) || "minecraft:overworld".equals(raw)) return 0;
        if (raw != null && !raw.isBlank()) {
            try { return Integer.parseInt(raw); }
            catch (NumberFormatException namedDimension) {
                for (int dim : net.minecraftforge.common.DimensionManager.getStaticDimensionIDs()) {
                    var provider=net.minecraftforge.common.DimensionManager.getProviderType(dim);
                    if (raw.equals(provider.getName())) return dim;
                }
            }
        }
        // The built-in Moon entry can coexist with Galacticraft's entry under its own namespace.
        if (CelestialRegistry.MOON_ID.equals(body.getId())) {
            Object moon=ReflectHelper.getStaticField(GC+"core.GalacticraftCore","moonMoon");
            Integer dim = GalacticraftPlanetLoader.readDimensionId(moon);
            if (dim != null) return dim;
        }
        return Integer.MIN_VALUE;
    }

    static boolean galacticraftRocket(Entity entity) {
        // The modular rocket is a GC subclass but has its own launch policy and menu.
        return entity instanceof EntitySpaceshipBase && !(entity instanceof EntityRocket);
    }

    @SubscribeEvent
    public void mount(PlayerInteractEvent.EntityInteract event) {
        if(!Config.galacticraftRocketsEnabled && galacticraftRocket(event.getTarget())) event.setCanceled(true);
    }

    @SubscribeEvent
    public void enforceRocketSwitch(TickEvent.WorldTickEvent event) {
        if(Config.galacticraftRocketsEnabled || event.phase!=TickEvent.Phase.START || event.world.isRemote) return;
        for(Entity entity:event.world.loadedEntityList) {
            if(galacticraftRocket(entity) && ((EntitySpaceshipBase)entity).launchPhase == EntitySpaceshipBase.EnumLaunchPhase.IGNITED.ordinal())
                resetGalacticraftRocket(entity);
        }
    }

    @SubscribeEvent
    public void enforceDisabledRocketRiders(TickEvent.PlayerTickEvent event) {
        if (Config.galacticraftRocketsEnabled || event.phase != TickEvent.Phase.END
                || !(event.player instanceof EntityPlayerMP player)) return;
        Entity rocket = player.getRidingEntity();
        if (!galacticraftRocket(rocket)) return;
        player.dismountRidingEntity();
        resetGalacticraftRocket(rocket);
    }

    private static void resetGalacticraftRocket(Entity rocket) {
        ((EntitySpaceshipBase)rocket).setLaunchPhase(EntitySpaceshipBase.EnumLaunchPhase.UNIGNITED);
        rocket.motionX=rocket.motionY=rocket.motionZ=0;
    }

    @SubscribeEvent
    public void parkArrivedRocket(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof EntityPlayerMP player)) return;
        NBTTagCompound persisted = player.getEntityData().getCompoundTag(EntityPlayer.PERSISTED_NBT_TAG);
        if (!persisted.hasKey(PENDING,10)) return;
        NBTTagCompound pending = persisted.getCompoundTag(PENDING);
        WorldServer destination = player.getServerWorld();
        if (!player.isEntityAlive() || player.isRiding()
                || (!player.onGround && !ModDimensions.isStationWorld(destination))) return;

        ItemStack packed = new ItemStack(ModItems.PACKED_ROCKET);
        packed.setTagCompound(pending.getCompoundTag("Rocket").copy());
        if (!ItemPackedRocket.isPackedRocket(packed)) return;
        boolean delivered = player.dimension == pending.getInteger("Destination")
                && parkOnPad(player, destination, pending, packed);
        if (!delivered) {
            // No suitable pad: keep the complete assembly instead of spawning it in midair.
            delivered = player.inventory.addItemStackToInventory(packed);
            if (!delivered && !packed.isEmpty()) delivered = player.dropItem(packed, false) != null;
        }
        if (delivered) persisted.removeTag(PENDING);
    }

    private static boolean parkOnPad(EntityPlayerMP player, WorldServer world, NBTTagCompound pending, ItemStack packed) {
        var id = pending.getUniqueId("Id");
        if (world.getEntityFromUuid(id) instanceof EntityRocket) return true;
        BlockPos center = player.getPosition();
        BlockPos best = null;
        EntityRocket rocket = null;
        for (BlockPos pad : BlockPos.getAllInBox(center.add(-5,-4,-5),center.add(5,0,5))) {
            if (!RocketPads.isCenter(world,pad) || RocketPads.occupied(world,pad,null)) continue;
            if (best != null && pad.distanceSq(center) >= best.distanceSq(center)) continue;
            if (rocket == null) {
                rocket = new EntityRocket(world);
                rocket.unpack(packed,pad,pending.getFloat("Yaw"));
                rocket.setUniqueId(id);
            }
            var box=rocket.getEntityBoundingBox().offset(pad.getX()+.5-rocket.posX,
                    RocketPads.top(world,pad)-rocket.posY,pad.getZ()+.5-rocket.posZ);
            if (box.maxY > world.getHeight() || box.intersects(player.getEntityBoundingBox())
                    || !world.getCollisionBoxes(rocket,box).isEmpty() || !world.checkNoEntityCollision(box)) continue;
            best = pad.toImmutable();
        }
        if (best==null) return false;
        rocket.setLaunchPadPos(best);
        rocket.setPosition(best.getX()+.5,RocketPads.top(world,best),best.getZ()+.5);
        rocket.parkAfterTransfer();
        return world.spawnEntity(rocket);
    }

    @SubscribeEvent
    public void stationEntered(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.player instanceof EntityPlayerMP player) initializeCore(player.getServerWorld());
    }

    @SubscribeEvent
    public void stationLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.player instanceof EntityPlayerMP player) initializeCore(player.getServerWorld());
    }

    private static final String CORE_DATA = "interstellar_travel_station_core";
    private static final BlockPos PLATFORM_CENTER = new BlockPos(-7, 62, 0);

    private static void initializeCore(WorldServer station) {
        if (!ModDimensions.isStationWorld(station) || StationManager.stationCoreBlock() == null) return;
        var storage = station.getPerWorldStorage();
        var data = (StationCoreData) storage.getOrLoadData(StationCoreData.class, CORE_DATA);
        if (data != null && data.placed) return;

        // Galacticraft builds the starter platform when chunk (0,0) populates.
        // Providing just the tile's chunk (-1,0) does not populate that chunk.
        for (int x = 0; x <= 1; x++) {
            for (int z = 0; z <= 1; z++) station.getChunk(x, z);
        }
        BlockPos core = preparePlatform(station);
        if (core == null) return;
        if (data == null) {
            data = new StationCoreData(CORE_DATA);
            storage.setData(CORE_DATA, data);
        }
        data.placed = true;
        data.markDirty();
    }

    public static final class StationCoreData extends WorldSavedData {
        private boolean placed;

        public StationCoreData(String name) {
            super(name);
        }

        @Override
        public void readFromNBT(NBTTagCompound tag) {
            placed = tag.getBoolean("Placed");
        }

        @Override
        public NBTTagCompound writeToNBT(NBTTagCompound tag) {
            tag.setBoolean("Placed", placed);
            return tag;
        }
    }

    private static BlockPos preparePlatform(WorldServer station) {
        BlockPos center = PLATFORM_CENTER;
        for(BlockPos candidate:BlockPos.getAllInBox(center.add(-4,-1,-3),center.add(5,2,3))) {
            if(station.getBlockState(candidate).getBlock()==StationManager.stationCoreBlock()) return candidate.toImmutable();
        }
        BlockPos best=null;
        for(BlockPos candidate:BlockPos.getAllInBox(center.add(-3,0,-2),center.add(4,1,2))) {
            var state=station.getBlockState(candidate);
            var id=state.getBlock().getRegistryName();
            if(id==null || !id.getNamespace().equals("galacticraftcore") || !(id.getPath().equals("basic_block_core") || id.getPath().equals("basic_block"))
                    || state.getBlock().getMetaFromState(state)!=4 || !station.isAirBlock(candidate.up())) continue;
            if(best==null || candidate.distanceSq(center)<best.distanceSq(center)) best=candidate.toImmutable();
        }
        if(best==null) return null;
        var body = orbitBody(station);
        String bodyId = body == null ? CelestialRegistry.EARTH_ID : body.getId();
        if(!StationManager.placeSpaceStationCore(station,best,bodyId)) return null;
        if(station.getTileEntity(best) instanceof com.interstellartravel.tile.TileSpaceStationCore core) {
            core.setCelestialBodyId(bodyId);
            core.markDirty();
        }
        return station.getBlockState(best).getBlock() == StationManager.stationCoreBlock() ? best : null;
    }

    public static com.interstellartravel.api.celestial.ICelestialBody orbitBody(World station) {
        int home = ReflectHelper.asInt(ReflectHelper.invokeNoArg(station.provider, "getPlanetIdToOrbit"),
                Integer.MIN_VALUE);
        var registry = CelestialRegistry.INSTANCE;
        if (home == Integer.MIN_VALUE) return null;
        if (home == 0) return registry.get(CelestialRegistry.EARTH_ID);
        for (var body : registry.getAll()) {
            if (surfaceDimension(body) == home) return body;
        }
        return null;
    }
}
