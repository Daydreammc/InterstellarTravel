package com.interstellartravel;

import com.interstellartravel.entity.EntityRocket;
import com.interstellartravel.math.Ascent;
import com.interstellartravel.math.Constants;
import net.minecraft.command.*;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.text.TextComponentString;

public final class FlightCommand extends CommandBase {
    public String getName() { return "itflight"; }
    public String getUsage(ICommandSender sender) { return "/itflight test | spawn [boosters] | launch | return | land [bodyId]"; }
    public int getRequiredPermissionLevel() { return 0; }

    public void execute(MinecraftServer server, ICommandSender sender, String[] args) throws CommandException {
        if (args.length == 0) throw new WrongUsageException(getUsage(sender));
        var player = getCommandSenderAsPlayer(sender);
        if (args[0].equals("launch") && player.getRidingEntity() instanceof EntityRocket rocket) {
            rocket.requestLaunch(player);
            return;
        }
        if (args[0].equals("land") && player.getRidingEntity() instanceof EntityRocket rocket) {
            if (!rocket.landOnPlanet(player,args.length>1 ? args[1] : null))
                throw new CommandException("无法着陆。请从飞船起飞后选择已解锁的当前环绕星球。");
            return;
        }
        if (args[0].equals("return") && player.getRidingEntity() instanceof EntityRocket rocket) {
            if (rocket.landingPilot() != player) throw new CommandException("请在发射成功后由驾驶员返航。");
            rocket.returnToLaunch();
            return;
        }
        int count = args[0].equals("spawn") && args.length > 1 ? parseInt(args[1], 0, 4) : 0;
        double dry = 4 + Constants.engineMass + count * Constants.boosterMass;
        double engine = Constants.rocketEnginePower;
        double booster = count * Constants.rocketBoosterPower;
        if (args[0].equals("test")) {
            var result = Ascent.simulate(32, 1, dry, Constants.fuelDefaultDensity, Constants.fuelTankCapacityMb,
                    Constants.rocketFuelEnergyPerMb, engine + booster, engine * Constants.engineEnergyPerImpulse + booster * Constants.boosterEnergyPerImpulse);
            player.sendMessage(new TextComponentString(result.toString()));
            return;
        }
        if (args[0].equals("spawn") && player.canUseCommand(2, "itflight")) {
            var eyes = player.getPositionEyes(1);
            var hit = player.world.rayTraceBlocks(eyes, eyes.add(player.getLookVec().scale(6)), false, true, false);
            if (hit == null || hit.typeOfHit != net.minecraft.util.math.RayTraceResult.Type.BLOCK)
                throw new CommandException("请瞄准完整的火箭发射平台。");
            var rocket = new EntityRocket(player.world);
            rocket.setPartCount("body", 1);
            rocket.setPartCount("tank", 1);
            rocket.setPartCount("engine", 1);
            rocket.setOwnerId(player.getUniqueID());
            rocket.setBodyMass(dry);
            rocket.setEngineThrust(engine);
            rocket.setBoosterThrust(booster);
            rocket.setBoosterCount(count);
            rocket.setFuel(Constants.fuelTankCapacityMb);
            rocket.setShellStrength(1e9);
            com.interstellartravel.item.ItemPackedRocket.place(player, player.world, hit.getBlockPos(),
                    hit.sideHit, rocket.packedStack());
            return;
        }
        throw new WrongUsageException(getUsage(sender));
    }
}
