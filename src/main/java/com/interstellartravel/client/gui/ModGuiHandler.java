package com.interstellartravel.client.gui;

import com.interstellartravel.client.ModGuiUtil;
import com.interstellartravel.core.GuiIds;
import com.interstellartravel.inventory.ContainerController;
import com.interstellartravel.inventory.ContainerHallThruster;
import com.interstellartravel.inventory.ContainerOxygenMachine;
import com.interstellartravel.inventory.ContainerRocketPartsAssembler;
import com.interstellartravel.inventory.ContainerRocketUpgradeStation;

import net.minecraft.client.Minecraft;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraftforge.fml.common.network.IGuiHandler;

/**
 * GUI 分发器（文档 11.1 ~ 11.9）。
 *
 * <p><b>本类刻意不加 {@code @SideOnly}</b>：服务端在
 * {@code CommonProxy.init} 里就要注册它，如果带上注解会在服务端触发
 * {@code NoClassDefFoundError}。类里所有直接引用客户端 GUI 类的代码都只出现在
 * {@link #getClientGuiElement} 内部，而该方法只会在客户端被调用。</p>
 *
 * <p>分派依据是 {@link GuiIds} 里的常量。</p>
 */
public class ModGuiHandler implements IGuiHandler {

    /* =====================================================================
     *  服务端元素
     * ===================================================================== */

    @Override
    public Object getServerGuiElement(int id, EntityPlayer player, World world, int x, int y, int z) {
        final BlockPos pos = new BlockPos(x, y, z);
        final TileEntity tile = world.getTileEntity(pos);
        switch (id) {
            case GuiIds.CONTROLLER:
                return new ContainerController(player.inventory,
                        (com.interstellartravel.tile.TileController) tile);
            case GuiIds.HALL_THRUSTER:
                return new ContainerHallThruster(player.inventory,
                        (com.interstellartravel.tile.TileHallThruster) tile);
            case GuiIds.ROCKET_PARTS_ASSEMBLER:
                return new ContainerRocketPartsAssembler(player.inventory,
                        (com.interstellartravel.tile.TileRocketPartsAssembler) tile);

            case GuiIds.OXYGEN_MACHINE:
                return tile instanceof com.interstellartravel.tile.TileOxygenMachine machine
                        ? new ContainerOxygenMachine(player.inventory, machine, ModGuiUtil.oxygenKindOf(tile)) : null;
            case GuiIds.ROCKET_UPGRADE_STATION:
                return new ContainerRocketUpgradeStation(player.inventory,
                        (com.interstellartravel.tile.TileRocketUpgradeStation) tile);

            case GuiIds.STAR_CHART_ROUTE:
                // 航线图槽位来自控制器持有的 IStarChartHolder 能力
                return new ContainerController(player.inventory,
                        (com.interstellartravel.tile.TileController) tile, true);
            default:
                // 11.2 / 11.5 / 11.6 / 11.7 / 11.8 没有物品栏，纯客户端界面
                return null;
        }
    }

    /* =====================================================================
     *  客户端元素
     * ===================================================================== */

    @Override
    public Object getClientGuiElement(int id, EntityPlayer player, World world, int x, int y, int z) {
        final BlockPos pos = new BlockPos(x, y, z);
        final TileEntity tile = world.getTileEntity(pos);
        switch (id) {
            case GuiIds.CONTROLLER:
                return new GuiController(new ContainerController(player.inventory,
                        (com.interstellartravel.tile.TileController) tile), pos);
            case GuiIds.NAVIGATION:
                return new GuiNavigation(GuiController.lastControllerPos());
            case GuiIds.STAR_CHART_ROUTE:
                return new GuiStarChartRoute(new ContainerController(player.inventory, (com.interstellartravel.tile.TileController) tile, true), pos);
            case GuiIds.HALL_THRUSTER:
                return new GuiHallThruster(new ContainerHallThruster(player.inventory,
                        (com.interstellartravel.tile.TileHallThruster) tile));
            case GuiIds.ROCKET_PARTS_ASSEMBLER:
                return new GuiRocketPartsAssembler(new ContainerRocketPartsAssembler(
                        player.inventory,
                        (com.interstellartravel.tile.TileRocketPartsAssembler) tile));

            case GuiIds.OXYGEN_MACHINE:
                return tile instanceof com.interstellartravel.tile.TileOxygenMachine machine
                        ? new GuiOxygenMachine(new ContainerOxygenMachine(player.inventory, machine,
                                ModGuiUtil.oxygenKindOf(tile))) : null;
            case GuiIds.ROCKET_UPGRADE_STATION:
                return new GuiRocketUpgradeStation(new ContainerRocketUpgradeStation(
                        player.inventory,
                        (com.interstellartravel.tile.TileRocketUpgradeStation) tile));

            case GuiIds.CUSTOM_BLOCK_EDITOR:
                return new GuiCustomBlockEditor(null);
            case GuiIds.STAR_SYSTEM_EDITOR:
                return new GuiStarSystemEditor(null);
            case GuiIds.STAR_MAP:
                return new GuiStarMap(null, GuiStarMap.MODE_OBSERVE);
            case GuiIds.SHIP_CALLER:
                return GuiShipCaller.forHeldItem();
            case GuiIds.CONTROLLER_SETTINGS:
                return new GuiControllerSettings(clientController(),
                        GuiController.lastControllerPos());
            default:
                return null;
        }
    }

    /* =====================================================================
     *  客户端辅助
     * ===================================================================== */

    /**
     * 客户端找回「最近打开过的控制器方块」。
     *
     * <p>11.2 / 11.3 / 设置页都是从控制器界面点进去的，此时
     * {@link GuiController#lastControllerPos()} 记着坐标；找不到就返回 null，
     * GUI 会退化成「无数据」的只读界面而不是崩溃。</p>
     */
    private static com.interstellartravel.tile.TileController clientController() {
        final BlockPos pos = GuiController.lastControllerPos();
        final World world = Minecraft.getMinecraft().world;
        if (pos == null || world == null) {
            return null;
        }
        final TileEntity tile = world.getTileEntity(pos);
        return tile instanceof com.interstellartravel.tile.TileController
                ? (com.interstellartravel.tile.TileController) tile : null;
    }
}
