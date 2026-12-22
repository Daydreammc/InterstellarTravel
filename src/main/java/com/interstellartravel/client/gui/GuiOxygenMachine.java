package com.interstellartravel.client.gui;

import com.interstellartravel.client.ModGuiUtil;
import com.interstellartravel.inventory.ContainerOxygenMachine;
import com.interstellartravel.tile.TileOxygenMachine;
import net.minecraft.client.resources.I18n;
import net.minecraft.inventory.Slot;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

@SideOnly(Side.CLIENT)
public class GuiOxygenMachine extends ModGuiBase {
    private static final int INPUT_X = 33;
    private static final int OUTPUT_X = 122;
    private static final int TANK_Y = 20;
    private static final int TANK_W = 18;
    private static final int TANK_H = 54;

    private final ContainerOxygenMachine container;

    public GuiOxygenMachine(ContainerOxygenMachine container) {
        super(container, null);
        this.container = container;
        xSize = 176;
        ySize = 178;
    }

    @Override
    protected void drawGuiContainerBackgroundLayer(float ticks, int mouseX, int mouseY) {
        panel(0, 0, xSize, ySize, 0xffb8c3c8);
        rect(1, 1, xSize - 1, 2, 0xffedf3f5);
        rect(1, ySize - 2, xSize - 1, ySize - 1, 0xff566775);
        rect(4, 17, 172, 86, 0xffa3b1b8);

        for (int i = 0; i < ContainerOxygenMachine.PLAYER_SLOTS; i++) {
            slotFrame(container.getSlot(i), 0xff657680);
        }
        slotFrame(machineSlot(TileOxygenMachine.INPUT_CONTAINER), 0xff43617e);
        slotFrame(machineSlot(TileOxygenMachine.RETURN_CONTAINER), 0xff43617e);
        slotFrame(machineSlot(TileOxygenMachine.PRODUCT_CONTAINER), 0xff963f4f);
        slotFrame(machineSlot(TileOxygenMachine.FINISHED_CONTAINER), 0xff365e9d);

        boolean liquefier = container.getMachineKind() == ModGuiUtil.OXYGEN_LIQUEFIER;
        drawTank(INPUT_X, container.getInputAmount(), liquefier ? 0xff82a6f0 : 0xff45b2c1);
        drawTank(OUTPUT_X, container.getOutputAmount(), liquefier ? 0xff45b2c1 : 0xff82a6f0);

        int arrow = container.getProcessedAmount() > 0 ? 0xff245d66 : 0xff596b75;
        rect(63, 44, 103, 48, arrow);
        for (int step = 0; step < 7; step++) {
            rect(103 + step, 39 + step, 104 + step, 53 - step, arrow);
        }
        rect(157, 45, 161, 48, 0xff688095);
        rect(158, 48, 160, 51, 0xff688095);

        panel(115, 78, 168, 84, 0xff28383d);
        int charge = container.getEnergy() * 51 / TileOxygenMachine.ENERGY_CAPACITY;
        rect(116, 79, 116 + charge, 83, 0xff52bf80);
    }

    private void rect(int left, int top, int right, int bottom, int color) {
        drawRect(guiLeft + left, guiTop + top, guiLeft + right, guiTop + bottom, color);
    }

    private void panel(int left, int top, int right, int bottom, int fill) {
        rect(left, top, right, bottom, 0xff4b5f6a);
        rect(left + 1, top + 1, right - 1, bottom - 1, fill);
    }

    private void drawTank(int x, int amount, int color) {
        panel(x, TANK_Y, x + TANK_W, TANK_Y + TANK_H, 0xff253946);
        int fill = amount * (TANK_H - 2) / TileOxygenMachine.TANK_CAPACITY;
        if (fill > 0) rect(x + 1, TANK_Y + TANK_H - 1 - fill, x + TANK_W - 1, TANK_Y + TANK_H - 1, color);
        for (int step = 1; step < 10; step++) {
            int y = TANK_Y + step * TANK_H / 10;
            rect(x + 1, y, x + (step == 5 ? 8 : 5), y + 1, 0xffd9e3e7);
        }
    }

    private void slotFrame(Slot slot, int color) {
        rect(slot.xPos - 1, slot.yPos - 1, slot.xPos + 17, slot.yPos + 17, color);
        rect(slot.xPos, slot.yPos, slot.xPos + 16, slot.yPos + 16, 0xffd5dee2);
    }

    private Slot machineSlot(int index) {
        return container.getSlot(ContainerOxygenMachine.PLAYER_SLOTS + index);
    }

    @Override
    protected void drawGuiContainerForegroundLayer(int mouseX, int mouseY) {
        String key = container.getMachineKind() == ModGuiUtil.OXYGEN_LIQUEFIER
                ? "oxygen.liquefier" : "oxygen.vaporizer";
        String title = I18n.format("gui.interstellar_travel." + key);
        GuiTypography.draw(fontRenderer, title, (xSize - GuiTypography.width(fontRenderer, title)) / 2, 5, 0x21343f);
        GuiTypography.draw(fontRenderer, I18n.format("container.inventory"), 7, 87, 0x21343f);
        drawSlotSign(TileOxygenMachine.INPUT_CONTAINER, "+");
        drawSlotSign(TileOxygenMachine.RETURN_CONTAINER, "\u2212");
    }

    private void drawSlotSign(int index, String sign) {
        Slot slot = machineSlot(index);
        if (!slot.getHasStack()) {
            GuiTypography.draw(fontRenderer, sign, slot.xPos + (16 - GuiTypography.width(fontRenderer, sign)) / 2,
                    slot.yPos + 4, 0x355573);
        }
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float ticks) {
        super.drawScreen(mouseX, mouseY, ticks);
        if (isPointInRegion(INPUT_X, TANK_Y, TANK_W, TANK_H, mouseX, mouseY)) {
            amountTooltip("raw", container.getInputAmount(), mouseX, mouseY);
        } else if (isPointInRegion(OUTPUT_X, TANK_Y, TANK_W, TANK_H, mouseX, mouseY)) {
            amountTooltip("product", container.getOutputAmount(), mouseX, mouseY);
        } else if (isPointInRegion(115, 78, 53, 6, mouseX, mouseY)) {
            drawHoveringText(container.getEnergy() + " / " + TileOxygenMachine.ENERGY_CAPACITY + " RF",
                    mouseX, mouseY);
        } else {
            String[] labels = {"input_container", "return_container", "product_container", "finished_container"};
            for (int i = 0; i < labels.length; i++) {
                Slot slot = machineSlot(i);
                if (!slot.getHasStack() && isPointInRegion(slot.xPos, slot.yPos, 16, 16, mouseX, mouseY)) {
                    drawHoveringText(I18n.format("gui.interstellar_travel.oxygen." + labels[i]), mouseX, mouseY);
                    break;
                }
            }
        }
    }

    private void amountTooltip(String label, int amount, int x, int y) {
        drawHoveringText(I18n.format("gui.interstellar_travel.oxygen." + label) + "  "
                + amount + " / " + TileOxygenMachine.TANK_CAPACITY + " mB", x, y);
    }
}
