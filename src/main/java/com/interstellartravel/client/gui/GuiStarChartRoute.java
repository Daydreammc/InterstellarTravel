package com.interstellartravel.client.gui;

import java.io.IOException;

import com.interstellartravel.inventory.ContainerController;
import com.interstellartravel.math.Constants;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.resources.I18n;
import net.minecraft.inventory.Slot;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import org.lwjglx.input.Mouse;

import static com.interstellartravel.inventory.ContainerController.*;

@SideOnly(Side.CLIENT)
public class GuiStarChartRoute extends ModGuiBase {
    private static final int BTN_BACK = 1;
    private static final int TRACK_X = CHART_X + COLUMNS * PITCH + 3;
    private static final int TRACK_Y = CHART_Y - 1;
    private static final int TRACK_W = 12;
    private static final int TRACK_H = VISIBLE_ROWS * PITCH;
    private static final int FACE = 0xffc6c6c6;
    private final ContainerController container;
    private final BlockPos controllerPos;
    private int grabOffset = -1;

    public GuiStarChartRoute(ContainerController container, BlockPos controllerPos) {
        super(container, null);
        this.container = container;
        this.controllerPos = controllerPos;
        xSize = 194;
        ySize = 198;
    }

    @Override public void initGui() {
        super.initGui();
        grabOffset = -1;
        buttonList.clear();
        buttonList.add(new ModButton(BTN_BACK, guiLeft + xSize - 52, guiTop + 4,
                46, 16, GuiController.label("back", "返回")));
    }

    private int thumbHeight() {
        return Math.max(12, TRACK_H * VISIBLE_ROWS / (VISIBLE_ROWS + container.maxChartRow()));
    }

    private int thumbTop() {
        return TRACK_Y + Math.round((TRACK_H - thumbHeight()) * (float) container.firstChartRow()
                / Math.max(1, container.maxChartRow()));
    }

    private void dragTo(int localY) {
        int travel = TRACK_H - thumbHeight();
        if (travel > 0) {
            container.setFirstChartRow(Math.round((localY - TRACK_Y - grabOffset)
                    * (float) container.maxChartRow() / travel));
        }
    }

    @Override public void handleMouseInput() throws IOException {
        super.handleMouseInput();
        int wheel = Mouse.getEventDWheel();
        if (wheel == 0 || grabOffset >= 0 || container.maxChartRow() == 0) return;
        int x = Mouse.getEventX() * width / mc.displayWidth - guiLeft;
        int y = height - Mouse.getEventY() * height / mc.displayHeight - 1 - guiTop;
        if (x >= CHART_X - 1 && x < TRACK_X + TRACK_W && y >= TRACK_Y && y < TRACK_Y + TRACK_H) {
            container.setFirstChartRow(container.firstChartRow() - Integer.signum(wheel));
        }
    }

    @Override protected void mouseClicked(int mouseX, int mouseY, int button) throws IOException {
        int x = mouseX - guiLeft, y = mouseY - guiTop;
        if (button == 0 && container.maxChartRow() > 0 && x >= TRACK_X && x < TRACK_X + TRACK_W
                && y >= TRACK_Y && y < TRACK_Y + TRACK_H) {
            int offset = y - thumbTop();
            grabOffset = offset >= 0 && offset < thumbHeight() ? offset : thumbHeight() / 2;
            dragTo(y);
            return;
        }
        super.mouseClicked(mouseX, mouseY, button);
    }

    @Override protected void mouseClickMove(int x, int y, int button, long elapsed) {
        if (grabOffset >= 0) dragTo(y - guiTop);
        else super.mouseClickMove(x, y, button, elapsed);
    }

    @Override protected void mouseReleased(int x, int y, int button) {
        if (grabOffset >= 0 && button == 0) {
            dragTo(y - guiTop);
            grabOffset = -1;
            return;
        }
        super.mouseReleased(x, y, button);
    }

    private static void bevel(int x, int y, int w, int h, int fill, boolean raised) {
        drawRect(x, y, x + w, y + h, raised ? 0xff555555 : 0xffffffff);
        drawRect(x, y, x + w - 1, y + h - 1, raised ? 0xffffffff : 0xff373737);
        drawRect(x + 1, y + 1, x + w - 1, y + h - 1, fill);
    }

    @Override protected void drawGuiContainerBackgroundLayer(float partialTicks, int mouseX, int mouseY) {
        drawRect(guiLeft, guiTop, guiLeft + xSize, guiTop + ySize, 0xff000000);
        bevel(guiLeft + 1, guiTop + 1, xSize - 2, ySize - 2, FACE, true);
        for (Slot slot : container.inventorySlots) {
            if (slot.isEnabled()) {
                bevel(guiLeft + slot.xPos - 1, guiTop + slot.yPos - 1, PITCH, PITCH, 0xff8b8b8b, false);
            }
        }
        if (container.maxChartRow() > 0) {
            int x = guiLeft + TRACK_X, y = guiTop + thumbTop();
            bevel(x, guiTop + TRACK_Y, TRACK_W, TRACK_H, 0xff737373, false);
            bevel(x, y, TRACK_W, thumbHeight(), grabOffset >= 0 ? 0xffdadada : FACE, true);
            int center = y + thumbHeight() / 2;
            for (int i = -2; i <= 2; i += 2) {
                drawRect(x + 3, center + i, x + TRACK_W - 3, center + i + 1, 0xff727272);
            }
        }
    }

    @Override protected void drawGuiContainerForegroundLayer(int mouseX, int mouseY) {
        int count = container.getPlacedChartCount();
        fontRenderer.drawString(GuiController.label("starchart.title", "航行路线"), 8, 8, 0x404040);
        fontRenderer.drawString(I18n.format("container.inventory"), PLAYER_X - 1, PLAYER_Y - 12, 0x404040);
        String status = count + " / " + container.unlockedChartSlots();
        boolean warning = !Constants.starChartEnabled || (Constants.starChartRequired && count == 0);
        if (!Constants.starChartEnabled) status = GuiController.label("starchart_disabled", "航线图已禁用");
        else if (warning) status = GuiController.label("need_star_chart", "需要航线图");
        fontRenderer.drawString(status, xSize - 8 - fontRenderer.getStringWidth(status),
                PLAYER_Y - 12, warning ? 0x992020 : 0x404040);
    }

    @Override protected void actionPerformed(GuiButton button) {
        if (button.id == BTN_BACK) GuiPacketBridge.openControllerPage(controllerPos, false);
    }
}
