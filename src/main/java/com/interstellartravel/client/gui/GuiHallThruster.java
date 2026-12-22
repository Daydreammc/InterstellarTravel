package com.interstellartravel.client.gui;

import com.interstellartravel.inventory.ContainerHallThruster;
import com.interstellartravel.math.Constants;
import com.interstellartravel.math.HallThrustFormula;
import com.interstellartravel.math.ThrusterMath;

import net.minecraft.client.gui.GuiButton;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * 11.4 霍尔推进器 GUI（文档 9.4 / 4.4）。
 *
 * <pre>
 * ┌─────────────────────────────────────────────┐
 * │  霍尔推进器                                 │
 * ├─────────────────────────────────────────────┤
 * │  能量存储: ████████████░░░░ 78%           │
 * │  当前RF: 7,800,000 / Long.MAX_VALUE        │
 * │  最大RF消耗: [ 10000      ] RF/tick        │
 * │  §7(0 或留空表示无上限)                    │
 * │  当前推力: 4,000 N                         │
 * │  当前速度上限: 无                           │
 * │  [保存]  [重置]                            │
 * └─────────────────────────────────────────────┘
 * </pre>
 *
 * <p>「最大 RF 消耗」允许留空或填 0，两者都表示<b>无上限</b>（文档 4.4）。</p>
 */
@SideOnly(Side.CLIENT)
public class GuiHallThruster extends ModGuiBase {

    private static final int GUI_W = 240;
    private static final int GUI_H = 190;

    private static final int BTN_SAVE = 1;
    private static final int BTN_RESET = 2;

    private final ContainerHallThruster container;

    private NumberField rfField;
    private String status = "";

    public GuiHallThruster(ContainerHallThruster container) {
        super(container, TEX_HALL_THRUSTER);
        this.container = container;
        this.xSize = GUI_W;
        this.ySize = GUI_H;
    }

    @Override
    public void initGui() {
        super.initGui();
        this.buttonList.clear();

        // 最大 RF 消耗输入框（文档 11.4）
        this.rfField = new NumberField(0, this.fontRenderer, this.guiLeft + 96, this.guiTop + 60,
                90, 16, false, false);
        final long configured = this.container.getMaxRfPerTick();
        this.rfField.setText(configured > 0L ? Long.toString(configured) : "");
        this.rfField.maxLength(18);

        this.buttonList.add(new ModButton(BTN_SAVE, this.guiLeft + 8, this.guiTop + GUI_H - 26,
                80, 18, GuiController.label("save", "保存")));
        this.buttonList.add(new ModButton(BTN_RESET, this.guiLeft + 92, this.guiTop + GUI_H - 26,
                80, 18, GuiController.label("reset", "重置")));
    }

    @Override
    protected void drawGuiContainerForegroundLayer(int mouseX, int mouseY) {
        drawTitle(GuiController.label("hall.title", "霍尔推进器"));

        final long stored = this.container.getStoredRf();
        final long consumed = this.container.getConsumedRfPerTick();
        final long configured = this.container.getMaxRfPerTick();
        final double ratio = this.container.getEnergyRatio();

        // 能量存储（文档第一行）
        draw(C_LABEL + GuiController.label("energy_storage", "能量存储") + ": " + C_RESET
                + C_OK + barText(ratio, 16) + C_RESET + " " + C_VALUE + fmtPercent(ratio),
                8, 32);

        // 当前RF: 7,800,000 / Long.MAX_VALUE
        draw(C_LABEL + GuiController.label("current_rf", "当前RF") + ": " + C_RESET
                + C_VALUE + fmtLong(stored) + " / " + "Long.MAX_VALUE", 8, 46);

        // 最大RF消耗: [ ... ] RF/tick
        draw(C_LABEL + GuiController.label("max_rf_per_tick", "最大RF消耗") + ": " + C_RESET,
                8, 64);
        this.rfField.drawTextBox();
        draw(C_VALUE + "RF/tick", 190, 64);

        // §7(0 或留空表示无上限)
        draw(C_HINT + GuiController.label("rf_unlimited_hint", "(0 或留空表示无上限)"),
                8, 84);

        // 当前推力
        final double thrust = container.getCurrentThrust();
        draw(C_LABEL + GuiController.label("current_thrust", "当前推力") + ": " + C_RESET
                + C_VALUE + fmtLong(Math.round(thrust)) + " N", 8, 100);

        // 当前速度上限：霍尔永远无限制（文档 4.4）
        draw(C_LABEL + GuiController.label("current_speed_cap", "当前速度上限") + ": " + C_RESET
                + C_OK + fmtSpeedLimit(Double.POSITIVE_INFINITY), 8, 114);

        final HallThrustFormula formula = ThrusterMath.hallFormula();
        draw(C_HINT + fontRenderer.trimStringToWidth("F = " + formula.expression(), GUI_W - 16), 8, 130);
        draw(C_HINT + (formula == HallThrustFormula.DEFAULT ? "默认平方根" : "自定义公式")
                + "  推力系数 " + fmt1(Constants.hallThrustCoefficient), 8, 142);

        if (!this.status.isEmpty()) {
            draw(C_OK + this.status, 8, 158);
        }
    }

    @Override
    protected void actionPerformed(GuiButton button) {
        switch (button.id) {
            case BTN_SAVE:
                final long value = this.rfField.getLong(0L);
                GuiPacketBridge.sendHallThrusterLimit(tilePos(), value);
                this.status = value > 0L
                        ? "已保存: " + fmtLong(value) + " RF/tick"
                        : "已保存: 无上限";
                break;
            case BTN_RESET:
                this.rfField.setText(Constants.hallThrusterDefaultMaxRF > 0L
                        ? Long.toString(Constants.hallThrusterDefaultMaxRF) : "");
                this.status = "已重置为默认值";
                break;
            default:
                break;
        }
    }

    private BlockPos tilePos() {
        return this.container.getTile() == null ? null : this.container.getTile().getPos();
    }

    /* ------------------------------------------------------------------ */

    @Override
    public void updateScreen() {
        super.updateScreen();
        if (this.rfField != null) {
            this.rfField.updateCursorCounter();
        }
    }

    @Override
    protected void mouseClicked(int mouseX, int mouseY, int mouseButton)
            throws java.io.IOException {
        super.mouseClicked(mouseX, mouseY, mouseButton);
        if (this.rfField != null) {
            this.rfField.mouseClicked(mouseX, mouseY, mouseButton);
        }
    }

    @Override
    protected void keyTyped(char typedChar, int keyCode) throws java.io.IOException {
        if (this.rfField != null && this.rfField.isFocused()
                && keyCode != org.lwjglx.input.Keyboard.KEY_ESCAPE) {
            this.rfField.textboxKeyTyped(typedChar, keyCode);
            return;
        }
        super.keyTyped(typedChar, keyCode);
    }
}
