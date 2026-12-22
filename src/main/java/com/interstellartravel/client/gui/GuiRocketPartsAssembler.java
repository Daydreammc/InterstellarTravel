package com.interstellartravel.client.gui;

import com.interstellartravel.inventory.ContainerRocketPartsAssembler;
import net.minecraft.client.resources.I18n;
import net.minecraft.inventory.Slot;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

@SideOnly(Side.CLIENT)
public class GuiRocketPartsAssembler extends ModGuiBase {
    private final ContainerRocketPartsAssembler container;

    public GuiRocketPartsAssembler(ContainerRocketPartsAssembler container) {
        super(container, null);
        this.container = container;
        xSize = 176;
        ySize = 166;
    }

    @Override
    protected void drawGuiContainerBackgroundLayer(float partialTicks, int mouseX, int mouseY) {
        rect(0, 0, xSize, ySize, 0xff000000);
        rect(1, 1, xSize - 1, ySize - 1, 0xff555555);
        rect(1, 1, xSize - 3, ySize - 3, 0xffeeeeee);
        rect(4, 4, xSize - 3, ySize - 3, 0xffc6c6c6);

        for (int i = 0; i < ContainerRocketPartsAssembler.INPUT_SLOT; i++) drawSlot(container.getSlot(i), 1);
        drawSlot(container.getSlot(ContainerRocketPartsAssembler.INPUT_SLOT), 1);
        drawSlot(container.getSlot(ContainerRocketPartsAssembler.OUTPUT_SLOT), 5);

        rect(74, 41, 91, 45, 0xff8b8b8b);
        for (int col = 0; col < 7; col++) {
            rect(90 + col, 36 + col, 91 + col, 50 - col, 0xff8b8b8b);
        }
    }

    @Override
    protected void drawGuiContainerForegroundLayer(int mouseX, int mouseY) {
        GuiTypography.draw(fontRenderer, I18n.format("tile.interstellar_travel.rocket_parts_assembler.name"),
                8, 6, 0x404040);
        GuiTypography.draw(fontRenderer, I18n.format("container.inventory"), 8, 73, 0x404040);
    }

    private void drawSlot(Slot slot, int border) {
        int x = slot.xPos - border;
        int y = slot.yPos - border;
        int size = 16 + border * 2;
        rect(x, y, x + size, y + size, 0xffeeeeee);
        rect(x, y, x + size - 1, y + size - 1, 0xff373737);
        rect(x + 1, y + 1, x + size - 1, y + size - 1, 0xff8b8b8b);
    }

    private void rect(int left, int top, int right, int bottom, int color) {
        drawRect(guiLeft + left, guiTop + top, guiLeft + right, guiTop + bottom, color);
    }
}
