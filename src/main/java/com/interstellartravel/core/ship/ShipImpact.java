package com.interstellartravel.core.ship;

import com.interstellartravel.api.ship.IShip;
import com.interstellartravel.tile.TileSpaceStationCore;
import com.interstellartravel.world.ModDimensions;
import java.util.ArrayList;
import java.util.function.Consumer;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.DamageSource;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.ITextComponent;
import net.minecraft.util.text.TextComponentString;
import net.minecraft.util.text.TextComponentTranslation;
import net.minecraft.world.World;
import net.minecraftforge.common.DimensionManager;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.fml.common.FMLCommonHandler;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;

/** Effects at the instant of a collision, independent of the wreck cleanup queue. */
public final class ShipImpact {
    private static final int RANGE = 1000;
    private record Kill(EntityPlayer player, String body) {}
    private static final ThreadLocal<Kill> active = new ThreadLocal<>();

    private ShipImpact() {}

    static void killNearby(IShip ship, ShipHull hull, String body) {
        var server = FMLCommonHandler.instance().getMinecraftServerInstance();
        if (server == null) return;
        int dimension;
        try {
            dimension = hull != null ? hull.dimension : Integer.parseInt(ship.getDimensionId());
        } catch (NumberFormatException missing) {
            return;
        }
        var station = DimensionManager.getWorld(dimension);
        if (!ModDimensions.isStationWorld(station)) return;
        BlockPos core = hull == null ? findLoadedCore(station, ship) : hull.core;
        if (core == null) return;
        killNearby(station, core, body, command -> server.getCommandManager().executeCommand(server, command));
    }

    // A ship saved before its first hull snapshot can still have a loaded core.
    private static BlockPos findLoadedCore(World station, IShip ship) {
        for (var tile : station.loadedTileEntityList) {
            if (tile instanceof TileSpaceStationCore core && !core.isInvalid()
                    && ship.getUuid().equals(core.getShipUuid())) return core.getPos();
        }
        return null;
    }

    static void killNearby(World station, BlockPos core, String body, Consumer<String> execute) {
        // Ask each player in this dimension for its server-side position before any death changes the list.
        var targets = new ArrayList<EntityPlayer>();
        for (var player : station.playerEntities) {
            if (player.world != station || !player.isEntityAlive()) continue;
            var position = player.getPositionVector();
            if (Math.abs(position.x - core.getX()) < RANGE && Math.abs(position.z - core.getZ()) < RANGE)
                targets.add(player);
        }
        for (var player : targets) {
            if (player.world != station || !player.isEntityAlive()) continue;
            active.set(new Kill(player, body));
            try {
                execute.accept("kill " + player.getUniqueID());
            } finally {
                active.remove();
            }
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onDeath(LivingDeathEvent event) {
        Kill kill = active.get();
        if (kill == null || event.getEntityLiving() != kill.player() || event.getSource() != DamageSource.OUT_OF_WORLD)
            return;
        // Vanilla reads the combat tracker immediately after LivingDeathEvent for chat and the death screen.
        // This entry changes the text only, preserving /kill, team visibility and showDeathMessages.
        kill.player().getCombatTracker().trackDamage(new DamageSource("interstellar_travel.impact") {
            @Override public ITextComponent getDeathMessage(EntityLivingBase victim) {
                return new TextComponentString(victim.getName() + "化作一颗流星撞击了")
                        .appendSibling(new TextComponentTranslation(kill.body()));
            }
        }, 0, 0);
    }
}
