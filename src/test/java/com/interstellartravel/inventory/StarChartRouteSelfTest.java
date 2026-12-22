package com.interstellartravel.inventory;

import com.interstellartravel.client.gui.GuiStarChartRoute;
import com.interstellartravel.item.ItemStarChart;
import com.interstellartravel.core.ship.ThrustDirection;
import net.minecraft.util.math.BlockPos;
import com.interstellartravel.tile.StarChartInventory;
import com.interstellartravel.tile.TileController;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.init.Bootstrap;
import net.minecraft.init.Items;
import net.minecraft.inventory.Container;
import net.minecraft.inventory.IContainerListener;
import net.minecraft.inventory.IInventory;
import net.minecraft.inventory.Slot;
import net.minecraft.item.ItemStack;
import net.minecraft.util.NonNullList;

/** Exercise the real inventory and vanilla container sync without opening a game window. */
public final class StarChartRouteSelfTest {
    public static void main(String[] args) throws java.io.IOException {
        Bootstrap.register();
        checkControllerTelemetry();
        var chart = new ItemStarChart();
        var player = new InventoryPlayer(null);
        var tile = new TileController();
        var server = new ContainerController(player, tile, true);
        var charts = (StarChartInventory) server.getItemHandler();
        check(server.unlockedChartSlots() == 1 && server.maxChartRow() == 0, "initial slot");
        player.setInventorySlotContents(0, new ItemStack(Items.PAPER));
        check(server.transferStackInSlot(null, 27).isEmpty() && charts.getStackInSlot(0).isEmpty(),
                "reject unrelated items");
        for (int i = 0; i < 35; i++) {
            player.setInventorySlotContents(0, new ItemStack(chart).setStackDisplayName("route" + i));
            check(!server.transferStackInSlot(null, 27).isEmpty(), "insert " + i);
            server.detectAndSendChanges();
        }
        check(server.unlockedChartSlots() == 36 && server.maxChartRow() == 0, "exactly four rows");
        var client = new ContainerController(new InventoryPlayer(null), null, true);
        server.addListener(new IContainerListener() {
            @Override public void sendWindowProperty(Container c, int key, int value) {
                client.updateProgressBar(key, value);
            }
            @Override public void sendAllContents(Container c, NonNullList<ItemStack> items) {
                check(client.inventorySlots.size() == items.size(), "size before initial sync");
                client.setAll(items.stream().map(ItemStack::copy).toList());
            }
            @Override public void sendSlotContents(Container c, int id, ItemStack stack) {
                client.getSlot(id).putStack(stack.copy());
            }
            @Override public void sendAllWindowProperties(Container c, IInventory inv) {}
        });
        check(client.getPlacedChartCount() == 35, "initial contents");
        charts.insertItem(35, new ItemStack(chart), true);
        check(charts.getSlots() == 36, "simulation does not unlock");
        charts.insertItem(35, new ItemStack(chart), false);
        server.detectAndSendChanges();
        check(client.unlockedChartSlots() == 37 && client.maxChartRow() == 1, "new row");
        check(!client.getSlot(72).isEnabled(), "row five initially hidden");
        client.setFirstChartRow(1);
        check(!client.getSlot(36).isEnabled() && client.getSlot(72).isEnabled(), "swap visible rows");
        check(client.getSlot(45).getStack().getDisplayName().equals("route9"), "stable item identity");
        for (int i = 36; i < 89; i++) {
            charts.insertItem(i, new ItemStack(chart).setStackDisplayName("route" + i), false);
        }
        server.detectAndSendChanges();
        var screen = new GuiStarChartRoute(client, BlockPos.ORIGIN) {
            void exerciseDrag() throws java.io.IOException {
                guiLeft = 40;
                guiTop = 20;
                client.setFirstChartRow(0);
                mouseClicked(guiLeft + 180, guiTop + 26, 0);
                mouseClickMove(guiLeft + 180, guiTop + 48, 0, 20);
                check(client.firstChartRow() == 3, "drag halfway");
                mouseReleased(guiLeft + 30, guiTop + 150, 0);
                check(client.firstChartRow() == 6, "release over backpack");
                mouseClicked(guiLeft + 180, guiTop + 90, 0);
                mouseClickMove(guiLeft + 180, guiTop - 1, 0, 30);
                mouseReleased(guiLeft + 180, guiTop - 1, 0);
                check(client.firstChartRow() == 0, "drag above track");
                mouseClicked(guiLeft + 180, guiTop + 95, 0);
                mouseReleased(guiLeft + 180, guiTop + 95, 0);
                check(client.firstChartRow() == 6, "click track");
            }
        };
        screen.exerciseDrag();
        client.setFirstChartRow(999);
        check(client.firstChartRow() == 6 && client.getPlacedChartCount() == 89, "last page");
        for (int i = 0; i < client.inventorySlots.size(); i++) {
            Slot slot = client.getSlot(i);
            if (i < 36) {
                check(slot.isEnabled() && slot.yPos == (i < 27 ? 116 + i / 9 * 18 : 174), "fixed player slot");
            } else {
                check(slot.isEnabled() == (i >= 90), "visibility " + i);
                if (slot.isEnabled()) check(slot.yPos == 25 + (i - 90) / 9 * 18, "chart position");
            }
        }
        check(server.transferStackInSlot(null, 124).getDisplayName().equals("route88"), "take from scrolled row");
        server.detectAndSendChanges();
        check(client.getSlot(124).getStack().isEmpty() && client.unlockedChartSlots() == 89, "retain vacated slot");
        check(charts.getSlots() == 89 && !charts.insertItem(89, new ItemStack(chart), false).isEmpty(),
                "reject locked slot");
        charts.insertItem(88, new ItemStack(chart), false);
        server.detectAndSendChanges();
        check(client.unlockedChartSlots() == 90 && client.getSlot(125).isEnabled(), "unlock again");
        charts.extractItem(87, 1, false);
        server.detectAndSendChanges();
        check(client.unlockedChartSlots() == 90 && client.getSlot(124).getHasStack(), "middle removal");
        charts.extractItem(88, 1, true);
        check(charts.getSlots() == 90, "simulated extraction");
        charts.extractItem(88, 1, false);
        server.detectAndSendChanges();
        check(client.unlockedChartSlots() == 89 && !client.getSlot(124).getHasStack(), "keep slot after gap");

        var second = new ContainerController(new InventoryPlayer(null), tile, true);
        for (int i = 86; i >= 35; --i) charts.extractItem(i, 1, false);
        check(second.transferStackInSlot(null, 124).isEmpty(), "stale window cannot access locked slot");
        server.detectAndSendChanges();
        second.detectAndSendChanges();
        check(client.unlockedChartSlots() == 36 && second.unlockedChartSlots() == 36, "multiple windows");
        check(client.maxChartRow() == 0 && client.firstChartRow() == 0
                && client.getSlot(36).isEnabled() && client.getSlot(71).isEnabled(), "scrollbar disappears");
        for (int i = 34; i >= 0; --i) charts.extractItem(i, 1, false);
        server.detectAndSendChanges();
        check(client.unlockedChartSlots() == 1 && client.getPlacedChartCount() == 0, "first slot stays open");
        charts.insertItem(0, new ItemStack(chart), false);
        server.detectAndSendChanges();
        check(client.unlockedChartSlots() == 2 && client.getSlot(36).getHasStack(), "reuse first slot");

        // Use a registered item to exercise Forge NBT in a standalone JVM without a mod registry.
        var saved = new StarChartInventory();
        saved.syncUnlockedSlots(90);
        saved.setStackInSlot(81, new ItemStack(Items.PAPER).setStackDisplayName("saved"));
        var loaded = new StarChartInventory();
        loaded.deserializeNBT(saved.serializeNBT());
        check(loaded.getSlots() == 90 && loaded.getStackInSlot(81).getDisplayName().equals("saved"), "reload");
        loaded.extractItem(81, 1, false);
        check(loaded.getSlots() == 82, "lock slots after last restored item");
        loaded.deserializeNBT(loaded.serializeNBT());
        check(loaded.getSlots() == 82 && loaded.isUnlocked(81), "retain vacated slot on reload");
        loaded.deserializeNBT(saved.serializeNBT());
        loaded.insertItem(89, new ItemStack(chart), false);
        check(loaded.getSlots() == 91, "growth after reload");
        System.out.println("Star chart routes: storage, shift-click, viewport, sync and reload passed");
    }

    private static void checkControllerTelemetry() {
        var window = new ContainerController(new InventoryPlayer(null), null, false);
        int[] counts = new int[ThrustDirection.GROUPS];
        for (int i = 0; i < counts.length; i++) counts[i] = 65530 + i;
        int[] fields = new int[256];
        ContainerController.writeStructureData(fields, 1234567, 5000, counts);
        for (int i = 0; i < fields.length; ++i) window.updateProgressBar(i, (short)fields[i]);
        for (var direction : ThrustDirection.values()) {
            for (int tier = 0; tier < ThrustDirection.TIERS; ++tier) {
                check(window.thrusterCount(direction, tier) == counts[direction.group(tier)], "counter sync");
            }
        }
        check(window.thrusterLimit() == 5 && window.structureSize() == 1234567, "mass limit and block count");
        check(!window.scanning() && window.throttle(0) == 0 && window.shipName().isEmpty(), "adjacent fields");
        System.out.println("Controller: 36 direction/tier counts and server limit passed");
    }

    private static void check(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
    }
}
