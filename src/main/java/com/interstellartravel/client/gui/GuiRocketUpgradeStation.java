package com.interstellartravel.client.gui;

import com.interstellartravel.api.rocket.RocketStat;
import com.interstellartravel.inventory.ContainerRocketUpgradeStation;
import com.interstellartravel.item.ItemPackedRocket;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.resources.I18n;
import net.minecraft.inventory.Slot;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import org.lwjglx.input.Mouse;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

@SideOnly(Side.CLIENT)
public class GuiRocketUpgradeStation extends ModGuiBase {
    private static final int INFO_X = 129;
    private static final int INFO_RIGHT = 243;
    private static final int ROWS_PER_PAGE = 3;
    private final ContainerRocketUpgradeStation container;
    private List<InfoLine> information = List.of();
    private int page;
    private GuiButton previous;
    private GuiButton next;

    private record InfoLine(String label, String value) {}

    public GuiRocketUpgradeStation(ContainerRocketUpgradeStation container) {
        super(container, null);
        this.container = container;
        xSize = 254;
        ySize = 202;
    }

    @Override
    public void initGui() {
        super.initGui();
        previous = new GuiButton(0, guiLeft + 135, guiTop + 84, 18, 16, "\u25b2");
        next = new GuiButton(1, guiLeft + 218, guiTop + 84, 18, 16, "\u25bc");
        buttonList.add(previous);
        buttonList.add(next);
        refreshInformation();
    }

    @Override
    public void updateScreen() {
        super.updateScreen();
        refreshInformation();
    }

    private void refreshInformation() {
        var rocket = container.displayedRocket();
        if (!ItemPackedRocket.isPackedRocket(rocket)) {
            information = List.of();
            setPage(0);
            return;
        }

        var data = rocket.getTagCompound().getCompoundTag(ItemPackedRocket.ROCKET_DATA);
        var stats = container.displayedStats(rocket);
        List<InfoLine> details = new ArrayList<>();
        details.add(new InfoLine(label("fuel"), fmt1(data.getDouble("Fuel")) + " mB"));
        details.add(new InfoLine(label("mass"), fmt2(data.getDouble("BodyMass")) + " t"));
        for (RocketStat stat : RocketStat.values()) {
            String value = stat.getKind() == RocketStat.Kind.LEVELED
                    ? romanLevel(stats.getLevel(stat)) + "  " + fmtPercent(stats.getValue(stat))
                    : fmt2(stat == RocketStat.ABLATION_LAYER && stats.ablationDurability() == 0.0D
                            ? data.getDouble("Ablation") : stats.getValue(stat));
            details.add(new InfoLine(I18n.format(stat.getTranslationKey()), value));
        }
        information = details;
        setPage(page);
    }

    private int pageCount() {
        return Math.max(1, (information.size() + ROWS_PER_PAGE - 1) / ROWS_PER_PAGE);
    }

    private void setPage(int requested) {
        page = Math.max(0, Math.min(pageCount() - 1, requested));
        previous.enabled = page > 0;
        next.enabled = page + 1 < pageCount();
    }

    @Override
    protected void actionPerformed(GuiButton button) {
        if (button == previous) setPage(page - 1);
        if (button == next) setPage(page + 1);
    }

    @Override
    public void handleMouseInput() throws IOException {
        super.handleMouseInput();
        int wheel = Mouse.getEventDWheel();
        if (wheel == 0) return;
        int x = Mouse.getEventX() * width / mc.displayWidth;
        int y = height - Mouse.getEventY() * height / mc.displayHeight - 1;
        if (isPointInRegion(INFO_X, 18, INFO_RIGHT - INFO_X, 85, x, y)) {
            setPage(page - Integer.signum(wheel));
        }
    }

    @Override
    protected void drawGuiContainerBackgroundLayer(float ticks, int mouseX, int mouseY) {
        rect(0, 0, xSize, ySize, 0xff000000);
        rect(1, 1, xSize - 1, ySize - 1, 0xff555555);
        rect(1, 1, xSize - 3, ySize - 3, 0xffeeeeee);
        rect(4, 4, xSize - 3, ySize - 3, 0xffc6c6c6);

        for (int i = 0; i < ContainerRocketUpgradeStation.PLAYER_SLOTS + 3; i++) {
            int border = i == ContainerRocketUpgradeStation.PLAYER_SLOTS + 2 ? 4 : 1;
            drawSlot(container.getSlot(i), border);
        }
        rect(76, 54, 87, 58, 0xff8b8b8b);
        for (int col = 0; col < 6; col++) rect(85 + col, 50 + col, 86 + col, 62 - col, 0xff8b8b8b);

        rect(INFO_X, 18, INFO_RIGHT, 104, 0xff828282);
        rect(INFO_X + 1, 19, INFO_RIGHT - 1, 103, 0xffdedede);
    }

    @Override
    protected void drawGuiContainerForegroundLayer(int mouseX, int mouseY) {
        GuiTypography.draw(fontRenderer, I18n.format("tile.interstellar_travel.rocket_upgrade_station.name"),
                8, 6, 0x404040);
        GuiTypography.draw(fontRenderer, I18n.format("container.inventory"), 47, 109, 0x404040);
        drawCentered(label("rocket"), 24, 72, 33);
        drawCentered(label("material"), 60, 72, 34);
        drawCentered(label("output"), 108, 72, 32);

        if (information.isEmpty()) {
            drawCentered(label("empty"), 186, 47, INFO_RIGHT - INFO_X - 12);
            return;
        }

        int start = page * ROWS_PER_PAGE;
        for (int row = 0; row < ROWS_PER_PAGE && start + row < information.size(); row++) {
            InfoLine line = information.get(start + row);
            int y = 23 + row * 19;
            GuiTypography.draw(fontRenderer, fontRenderer.trimStringToWidth(line.label(), 100), 136, y, 0x404040);
            GuiTypography.draw(fontRenderer, fontRenderer.trimStringToWidth(line.value(), 100), 136, y + 9, 0x202020);
        }
        drawCentered((page + 1) + " / " + pageCount(), 185, 88, 56);
    }

    private void drawCentered(String text, int x, int y, int width) {
        String clipped = fontRenderer.trimStringToWidth(text, width);
        GuiTypography.draw(fontRenderer, clipped, x - GuiTypography.width(fontRenderer, clipped) / 2, y, 0x404040);
    }

    private static String label(String key) {
        return I18n.format("gui.interstellar_travel.upgrade." + key);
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
