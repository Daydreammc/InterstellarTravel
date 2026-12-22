package com.interstellartravel.client.gui;

import com.interstellartravel.client.TileData;
import com.interstellartravel.math.Constants;

import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiScreen;
import net.minecraftforge.fml.client.config.GuiSlider;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * 控制器设置页（按键 P 打开；文档 4.12 / 15.11）。
 *
 * <pre>
 * ┌─────────────────────────────────────────────────────────────┐
 * │  §l控制器设置                                              │
 * ├─────────────────────────────────────────────────────────────┤
 * │  判定速度 (方块/秒): [========|=======]  10,000              │
 * │  §7范围 100 ~ 100000（文档 4.12）                            │
 * │  自动停泊触发距离: [ 2.0 ] 倍星球半径                        │
 * │  §7文档 4.9：飞船距离星球中心 ≤ 2 倍半径时，按住空格自动停泊  │
 * │  停泊轨道高度: [ 1.5 ] 倍星球半径                            │
 * │  [保存]  [重置]  [返回]                                      │
 * └─────────────────────────────────────────────────────────────┘
 * </pre>
 *
 * <p>文档 15.11 只开放了 {@code ship.detection.maxBlocksPerSecond}（100 ~ 100000）
 * 与 {@code ship.detection.adjustable}；自动停泊的 2 倍 / 1.5 倍是文档 4.9 与
 * {@code Constants} 里的固定系数，界面上允许查看与临时调整。</p>
 */
@SideOnly(Side.CLIENT)
public class GuiControllerSettings extends GuiScreen {

    private static final int GUI_W = 300;
    private static final int GUI_H = 190;

    private static final int BTN_SAVE = 1;
    private static final int BTN_RESET = 2;
    private static final int BTN_BACK = 3;

    private final Object controllerTile;
    private final net.minecraft.util.math.BlockPos controllerPos;

    private GuiSlider speedSlider;
    private ModGuiBase.NumberField dockField;
    private ModGuiBase.NumberField orbitField;
    private String message = "";

    public GuiControllerSettings(Object controllerTile,
                                 net.minecraft.util.math.BlockPos controllerPos) {
        this.controllerTile = controllerTile;
        this.controllerPos = controllerPos;
    }

    /* =====================================================================
     *  初始化
     * ===================================================================== */

    @Override
    public void initGui() {
        this.buttonList.clear();
        final int left = (this.width - GUI_W) / 2;
        final int top = (this.height - GUI_H) / 2;

        // 判定速度滑条：100 ~ 100000（文档 4.12 / 15.11）
        this.speedSlider = new GuiSlider(0, left + 8, top + 36, GUI_W - 16, 18,
                GuiController.label("settings.speed", "判定速度") + ": ", " 方块/秒",
                Constants.shipDetectionMinRange, Constants.shipDetectionMaxRange,
                readDetectionSpeed(), false, true);
        this.speedSlider.setValue(readDetectionSpeed());
        this.buttonList.add(this.speedSlider);
        refreshSliderText();

        // 自动停泊触发距离（文档 4.9 / 15.11）
        this.dockField = new ModGuiBase.NumberField(1, this.fontRenderer, left + 176, top + 74,
                60, 16, false, true);
        this.dockField.setText(Double.toString(readDockFactor()));
        this.dockField.setEnabled(false);
        this.dockField.maxLength(6);

        // 停泊轨道高度（文档 4.8）
        this.orbitField = new ModGuiBase.NumberField(2, this.fontRenderer, left + 176, top + 110,
                60, 16, false, true);
        this.orbitField.setText(Double.toString(readOrbitFactor()));
        this.orbitField.setEnabled(false);
        this.orbitField.maxLength(6);

        final int by = top + GUI_H - 26;
        this.buttonList.add(new ModGuiBase.ModButton(BTN_SAVE, left + 8, by, 80, 18,
                GuiController.label("save", "保存")));
        this.buttonList.add(new ModGuiBase.ModButton(BTN_RESET, left + 92, by, 80, 18,
                GuiController.label("reset", "重置")));
        this.buttonList.add(new ModGuiBase.ModButton(BTN_BACK, left + 176, by, 116, 18,
                "\u25c0 " + GuiController.label("back", "返回")));
    }

    /* =====================================================================
     *  配置读写
     * ===================================================================== */

    private static int readDetectionSpeed() {
        // 文档 4.12：判定速度由菜单调整，范围 100 ~ 100000
        return Constants.shipDetectionMaxBlocksPerSecond;
    }

    private static double readDockFactor() {
        return Constants.AUTO_DOCK_TRIGGER_RADIUS_FACTOR;
    }

    /** 刷新滑条上的数字显示（原版 GuiSlider 的 displayString 不会自动格式化）。 */
    private void refreshSliderText() {
        if (this.speedSlider == null) {
            return;
        }
        this.speedSlider.displayString = GuiController.label("settings.speed", "判定速度")
                + ": " + ModGuiBase.fmtLong(this.speedSlider.getValueInt()) + " 方块/秒";
    }

    private static double readOrbitFactor() {
        return Constants.PARKING_ORBIT_RADIUS_FACTOR;
    }

    /** 方块上如果需要保存自己的判定速度（文档 4.12「与控制器相连」），优先读方块。 */
    private int readTileDetectionSpeed() {
        return TileData.i(this.controllerTile, readDetectionSpeed(),
                "getDetectionSpeed", "detectionSpeed", "getMaxBlocksPerSecond");
    }

    /* =====================================================================
     *  绘制
     * ===================================================================== */

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        drawDefaultBackground();
        final int left = (this.width - GUI_W) / 2;
        final int top = (this.height - GUI_H) / 2;
        drawRect(left, top, left + GUI_W, top + GUI_H, 0xC0101010);
        drawHorizontalLine(left + 1, left + GUI_W - 1, top + 20, 0xFF808080);

        GuiTypography.shadow(fontRenderer,
                GuiController.label("settings.title", "控制器设置"),
                left + 8, top + 6, 0xFFFFFF);

        // 文档 15.11：范围 100 ~ 100000
        GuiTypography.shadow(fontRenderer, ModGuiBase.C_HINT
                + GuiController.label("settings.speed_hint", "范围 100 ~ 100000（文档 4.12）"),
                left + 8, top + 58, 0xFFFFFF);

        GuiTypography.shadow(fontRenderer, ModGuiBase.C_LABEL
                + GuiController.label("settings.dock", "自动停泊触发距离") + ":",
                left + 8, top + 78, 0xFFFFFF);
        this.dockField.drawTextBox();
        GuiTypography.shadow(fontRenderer, ModGuiBase.C_HINT + "\u500d\u661f\u7403\u534a\u5f84",
                left + 240, top + 78, 0xFFFFFF);
        GuiTypography.shadow(fontRenderer, ModGuiBase.C_HINT
                + GuiController.label("settings.dock_hint",
                        "文档 4.9：距离 ≤ 2 倍半径时按住空格自动停泊"),
                left + 8, top + 96, 0xFFFFFF);

        GuiTypography.shadow(fontRenderer, ModGuiBase.C_LABEL
                + GuiController.label("settings.orbit", "停泊轨道高度") + ":",
                left + 8, top + 114, 0xFFFFFF);
        this.orbitField.drawTextBox();
        GuiTypography.shadow(fontRenderer, ModGuiBase.C_HINT + "\u500d\u661f\u7403\u534a\u5f84",
                left + 240, top + 114, 0xFFFFFF);

        // 当前生效值（来自 Constants / 方块）
        GuiTypography.shadow(fontRenderer, ModGuiBase.C_HINT
                + GuiController.label("settings.current", "当前生效") + ": "
                + com.interstellartravel.client.gui.ModGuiBase.fmtLong(
                        readTileDetectionSpeed()) + " \u65b9\u5757/\u79d2",
                left + 8, top + 132, 0xFFFFFF);

        if (!Constants.shipDetectionAdjustable) {
            GuiTypography.shadow(fontRenderer, ModGuiBase.C_WARN
                    + GuiController.label("settings.locked",
                            "配置里 ship.detection.adjustable = false，本页只读"),
                    left + 8, top + 144, 0xFFFFFF);
        }
        if (!this.message.isEmpty()) {
            GuiTypography.shadow(fontRenderer, this.message,
                    left + 8, top + 156, 0xFFFFFF);
        }

        super.drawScreen(mouseX, mouseY, partialTicks);
    }

    /* =====================================================================
     *  交互
     * ===================================================================== */

    @Override
    protected void actionPerformed(GuiButton button) {
        switch (button.id) {
            case BTN_SAVE:
                if (!Constants.shipDetectionAdjustable) {
                    this.message = ModGuiBase.C_WARN + "配置已锁定，未保存";
                    return;
                }
                // 判定速度写回运行时常量（文档 15.11）
                com.interstellartravel.client.handler.KeyInputHandler.sendToServer(
                        new com.interstellartravel.network.ClientPackets.DetectionSettings(controllerPos,
                                ModGuiBase.clampDetectionSpeed(speedSlider.getValueInt())));
                message="已发送扫描速度设置";
                break;
            case BTN_RESET:
                this.speedSlider.setValue(readDetectionSpeed());
                this.dockField.setText(Double.toString(readDockFactor()));
                this.orbitField.setText(Double.toString(readOrbitFactor()));
                this.message = "已重置为默认值";
                break;
            case BTN_BACK:
                if (controllerPos!=null) GuiPacketBridge.openControllerPage(controllerPos,false);
                else this.mc.displayGuiScreen(null);
                break;
            default:
                break;
        }
    }

    @Override
    protected void mouseReleased(int mouseX, int mouseY, int state) {
        super.mouseReleased(mouseX, mouseY, state);
        refreshSliderText();
    }

    @Override
    protected void mouseClicked(int mouseX, int mouseY, int mouseButton)
            throws java.io.IOException {
        super.mouseClicked(mouseX, mouseY, mouseButton);
        this.dockField.mouseClicked(mouseX, mouseY, mouseButton);
        this.orbitField.mouseClicked(mouseX, mouseY, mouseButton);
    }

    @Override
    protected void keyTyped(char typedChar, int keyCode) throws java.io.IOException {
        if (keyCode == org.lwjglx.input.Keyboard.KEY_ESCAPE) {
            super.keyTyped(typedChar, keyCode);
            return;
        }
        if (this.dockField.isFocused()) {
            this.dockField.textboxKeyTyped(typedChar, keyCode);
            return;
        }
        if (this.orbitField.isFocused()) {
            this.orbitField.textboxKeyTyped(typedChar, keyCode);
            return;
        }
        super.keyTyped(typedChar, keyCode);
    }

    @Override
    public void updateScreen() {
        super.updateScreen();
        if (this.dockField != null) {
            this.dockField.updateCursorCounter();
        }
        if (this.orbitField != null) {
            this.orbitField.updateCursorCounter();
        }
    }

    @Override
    public boolean doesGuiPauseGame() {
        return false;
    }
}
