package com.interstellartravel.world;

import com.interstellartravel.tile.TileGravityGenerator;
import java.util.Collections;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;

/** Client and logical server have separate World objects, even in single player. */
public final class GravityGeneratorHandler {
    private GravityGeneratorHandler() {}

    // Tiles also hold their world, so neither level of the index may retain unloaded worlds.
    private static final Map<World, Set<TileGravityGenerator>> FIELDS = new WeakHashMap<>();

    public static void load(TileGravityGenerator generator) {
        World world = generator.getWorld();
        if (!ModDimensions.isStationWorld(world)) return;
        synchronized (FIELDS) {
            FIELDS.computeIfAbsent(world, ignored -> Collections.newSetFromMap(new WeakHashMap<>()))
                    .add(generator);
        }
    }

    public static void unload(TileGravityGenerator generator) {
        synchronized (FIELDS) {
            var generators = FIELDS.get(generator.getWorld());
            if (generators != null) generators.remove(generator);
        }
    }

    public static TileGravityGenerator find(World world, BlockPos target) {
        if (world == null || target == null) return null;
        synchronized (FIELDS) {
            var generators = FIELDS.get(world);
            if (generators == null) return null;
            TileGravityGenerator closest = null;
            double best = Double.POSITIVE_INFINITY;
            for (var generator : generators) {
                if (generator.isInvalid() || !generator.appliesTo(target)) continue;
                BlockPos pos = generator.getPos();
                double distance = pos.distanceSq(target);
                if (distance < best || (distance == best && pos.compareTo(closest.getPos()) < 0)) {
                    closest = generator;
                    best = distance;
                }
            }
            return closest;
        }
    }

    /** Negative means leave Galacticraft physics untouched. Zero is a valid configured field. */
    public static double strength(Entity entity) {
        if (entity == null || entity.world == null) return -1;
        var field = find(entity.world, new BlockPos(entity.posX, entity.posY, entity.posZ));
        return field == null ? -1 : field.getGravityFor(field.getDimensionId());
    }

    public static boolean isInGravityField(EntityPlayer player) {
        return strength(player) >= 0;
    }

    public static boolean isInGravityField(World world, double x, double y, double z) {
        return find(world, new BlockPos(x, y, z)) != null;
    }

    // GC applies its own freefall controls after vanilla travel. Cancel only its zero-G
    // events in an active field so that the normal travel integrator keeps its result.
    @SubscribeEvent
    public static void onZeroGravity(LivingEvent event) {
        if (!event.isCancelable()) return;
        switch (event.getClass().getName()) {
            case "micdoodle8.mods.galacticraft.api.event.ZeroGravityEvent$InFreefall",
                 "micdoodle8.mods.galacticraft.api.event.ZeroGravityEvent$Motion",
                 "micdoodle8.mods.galacticraft.api.event.ZeroGravityEvent$SneakOverride" -> {
                if (strength(event.getEntityLiving()) > 0) event.setCanceled(true);
            }
        }
    }
}
