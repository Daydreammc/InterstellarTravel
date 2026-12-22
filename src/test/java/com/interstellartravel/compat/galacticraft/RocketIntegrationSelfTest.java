package com.interstellartravel.compat.galacticraft;

import com.interstellartravel.config.Config;
import com.interstellartravel.entity.EntityRocket;
import micdoodle8.mods.galacticraft.api.prefab.entity.EntitySpaceshipBase.EnumLaunchPhase;
import micdoodle8.mods.galacticraft.api.prefab.entity.EntityTieredRocket;
import micdoodle8.mods.galacticraft.core.entities.EntityTier1Rocket;
import net.minecraft.init.Bootstrap;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.world.World;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.fml.relauncher.Side;

public final class RocketIntegrationSelfTest {
    private static final class Surface extends World {
        Surface() {
            super(null, new net.minecraft.world.storage.WorldInfo(new NBTTagCompound()),
                    new net.minecraft.world.WorldProviderSurface(), new net.minecraft.profiler.Profiler(), false);
            provider.setDimension(0);
        }
        @Override protected net.minecraft.world.chunk.IChunkProvider createChunkProvider() { return null; }
        @Override protected boolean isChunkLoaded(int x, int z, boolean allowEmpty) { return false; }
    }
    private static final class Modular extends EntityRocket {
        Modular(World world) { super(world); }
        NBTTagCompound save() { var n=new NBTTagCompound(); writeEntityToNBT(n); return n; }
        void load(NBTTagCompound n) { readEntityFromNBT(n); }
    }
    private static void require(boolean ok, String reason) {
        if (!ok) throw new AssertionError(reason);
    }
    public static void main(String[] args) {
        Bootstrap.register();
        var world=new Surface();
        var ours=new Modular(world);
        var stock=new EntityTier1Rocket(world);
        require(ours instanceof EntityTieredRocket && !StationFlight.galacticraftRocket(ours)
                && StationFlight.galacticraftRocket(stock),"rocket classification");
        var handler=new StationFlight();
        world.loadedEntityList.add(ours);
        world.loadedEntityList.add(stock);
        boolean old=Config.galacticraftRocketsEnabled;
        try {
            for (boolean enabled:new boolean[]{true,false}) {
                Config.galacticraftRocketsEnabled=enabled;
                ours.setLaunchPhase(EnumLaunchPhase.IGNITED);
                stock.setLaunchPhase(EnumLaunchPhase.IGNITED);
                handler.enforceRocketSwitch(new TickEvent.WorldTickEvent(Side.SERVER,TickEvent.Phase.START,world));
                require(ours.launchPhase==EnumLaunchPhase.IGNITED.ordinal(),"modular launch blocked");
                require(stock.launchPhase==(enabled ? EnumLaunchPhase.IGNITED : EnumLaunchPhase.UNIGNITED).ordinal(),
                        "stock rocket switch");
            }
        } finally { Config.galacticraftRocketsEnabled=old; }
        ours.setLaunchPhase(EnumLaunchPhase.UNIGNITED);
        ours.setPartCount("body",7);
        ours.setPartCount("tank",2);
        ours.setFuel(32000);
        ours.setBoosterCount(3);
        ours.setSegmentMaterial(6,"blue");
        require(ours.getMaxFuel()==64000 && ours.getScaledFuelLevel(100)==50,"GC fuel gauge");
        require(ours.getPreLaunchWait()==400 && !ours.igniteWithResult(),"unattended ignition");
        ours.igniteCheckingCooldown();
        ours.ignite();
        require(ours.getPhase()==EntityRocket.FlightPhase.READY && !ours.tryLiftOff(),"bypassed validation");
        var data=ours.save();
        var restored=new Modular(world);
        restored.load(data);
        require(restored.getFuel()==32000 && restored.getMaxFuel()==64000 && restored.getBodyCount()==7
                && restored.getBoosterCount()==3 && "blue".equals(restored.segmentMaterial(6)),"assembly lost");
        data.setInteger("Phase",EntityRocket.FlightPhase.ORBIT.ordinal());
        restored.load(data);
        require(restored.getLaunched() && restored.inFlight(),"GC in-flight docking guard");
        var pilotData=new NBTTagCompound();
        var packed=restored.packedStack();
        StationFlight.finishTransfer(restored,pilotData,71,packed);
        var pending=pilotData.copy().getCompoundTag(net.minecraft.entity.player.EntityPlayer.PERSISTED_NBT_TAG)
                .getCompoundTag(StationFlight.PENDING);
        require(restored.isDead && pending.getInteger("Destination")==71
                && restored.getUniqueID().equals(pending.getUniqueId("Id")),"source rocket left in orbit");
        var arrival=new Modular(world);
        arrival.load(pending.getCompoundTag("Rocket").getCompoundTag(com.interstellartravel.item.ItemPackedRocket.ROCKET_DATA));
        require(arrival.getBodyCount()==7 && arrival.getFuel()==32000 && arrival.getBoosterCount()==3,
                "assembly lost during transfer");
        restored=new Modular(world);
        data.setInteger("Phase",EntityRocket.FlightPhase.COUNTDOWN.ordinal());
        restored.load(data);
        require(restored.getPhase()==EntityRocket.FlightPhase.READY && !restored.inFlight(),"orphan countdown");
        System.out.println("GC integration: launch switch, guard, fuel, phase and assembly roundtrip passed");
    }
}
