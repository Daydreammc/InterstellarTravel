package com.interstellartravel.client.gui;

import net.minecraft.util.math.Vec3d;
import com.interstellartravel.inventory.ContainerController;
import com.interstellartravel.core.ship.ThrustDirection;

import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiTextField;
import net.minecraft.client.resources.I18n;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/** Flight controls over the forward view. All telemetry uses panel-local coordinates. */
@SideOnly(Side.CLIENT)
public class GuiController extends ModGuiBase {

    /* 按钮 id */
    private static final int BTN_REFRESH = 10;
    private static final int BTN_STOP_NAVIGATION = 9;
    private static final int BTN_NAVIGATE = 1;
    private static final int BTN_ROUTE = 2;
    private static final int BTN_SETTINGS = 3;
    private static final int BTN_CLOSE = 4;
    private static final int BTN_VISIBILITY = 5;
    private static final int BTN_APPLY_NAME = 6;

    /** 最近一次打开过的控制器坐标：11.2 / 11.3 / 设置页都要用它找回同一个方块。 */
    private static BlockPos lastControllerPos;

    private final ContainerController container;
    private final BlockPos controllerPos;

    private GuiTextField nameField;
    private int visibilityFlag;

    public GuiController(ContainerController container, BlockPos controllerPos) {
        super(container, null);
        allowUserInput = false;
        this.container = container;
        this.controllerPos = controllerPos;

        lastControllerPos = controllerPos;
    }

    /** 最近打开的控制器坐标（11.2 / 11.3 / 设置页复用）。 */
    public BlockPos controllerPosition() { return controllerPos; }
    public boolean autopilotActive() { return container.telemetry(9)!=0; }
    public boolean isNameFocused() { return nameField!=null && nameField.isFocused(); }

    public static BlockPos lastControllerPos() {
        return lastControllerPos;
    }

    /* =====================================================================
     *  初始化
     * ===================================================================== */

    private int pageScroll;
    private boolean loaded, edited, draggingBar;
    // Only controls the projected background, never the player's camera.
    private boolean thirdPerson = true;
    private float lookYaw, lookPitch;
    private FlightSample previousFlight, currentFlight;
    private record FlightSample(java.util.UUID id, Vec3d position, Vec3d heading, Vec3d velocity) {}
    private int mouseStartX, mouseStartY;
    private boolean looking;
    private int rightColumn;
    private static final int TOP = 57, CONTENT = 210;
    private static final int DIRECTION_Y = 202, TAB_HEIGHT = 14;
    private static final ThrustDirection[] DIRECTIONS = ThrustDirection.values();
    private ThrustDirection selectedDirection = ThrustDirection.FORWARD;

    public boolean canPilot() { return container.ready() && container.telemetry(8) != 0 && !autopilotActive(); }
    public double throttle(int axis) { return container.throttle(axis); }
    private int available() { return Math.max(1, height - TOP - 5); }
    private int maxScroll() { return Math.max(0, CONTENT - available()); }
    private int thumb() { return Math.max(12, available() * available() / CONTENT); }
    private void scrollTo(int offset) { pageScroll = Math.max(0, Math.min(maxScroll(), offset)); }

    @Override public void handleMouseInput() throws java.io.IOException {
        super.handleMouseInput();
        int wheel = org.lwjglx.input.Mouse.getEventDWheel();
        if (wheel != 0) scrollTo(pageScroll - Integer.signum(wheel)*16);
    }

    @Override public void initGui() {
        xSize = width;
        ySize = height;
        super.initGui();
        guiLeft = guiTop = 0;
        rightColumn = width - COLUMN - 15;
        scrollTo(pageScroll);
        buttonList.clear();
        String draft = nameField == null ? "" : nameField.getText();
        nameField = new GuiTextField(0, fontRenderer, 55, 8, 98, 14);
        nameField.setMaxStringLength(32);
        nameField.setText(draft);
        nameField.setTextColor(READOUT);
        buttonList.add(new FlightButton(BTN_APPLY_NAME, 158, 6, 36, 18, "改名"));
        buttonList.add(new FlightButton(BTN_VISIBILITY, 8, 29, 69, 18, visibilityText()));
        buttonList.add(new FlightButton(BTN_REFRESH, 81, 29, 113, 18, "强制刷新飞船结构"));
        int x = width - 122;
        buttonList.add(new FlightButton(BTN_NAVIGATE, x, 6, 55, 18, "星际导航"));
        buttonList.add(new FlightButton(BTN_STOP_NAVIGATION, x, 6, 55, 18, "终止航行"));
        buttonList.add(new FlightButton(BTN_ROUTE, x+59, 6, 55, 18, "航行路线"));
        buttonList.add(new FlightButton(BTN_SETTINGS, x, 29, 55, 18, "设置"));
        buttonList.add(new FlightButton(BTN_CLOSE, x+59, 29, 55, 18, "关闭"));
        syncButtons();
    }

    private static final int READOUT = 0x91FFC0;
    private static final int GREEN = 0x50E994;
    private static final int LEFT = 10, COLUMN = 88;

    private static final class FlightButton extends ModButton {
        FlightButton(int id, int x, int y, int w, int h, String label) {
            super(id, x, y, w, h, label);
        }

        @Override
        protected int labelColor() {
            return !enabled ? 0x529774 : hovered ? 0xCAFFDB : READOUT;
        }
    }

    private void text(String value, int x, int y, int width, int color) {
        GuiTypography.shadow(fontRenderer, fontRenderer.trimStringToWidth(value,
                (int) (width / GuiTypography.SCALE)), x, y, color);
    }

    private void row(int x, int y, String key, String value) {
        int w = GuiTypography.width(fontRenderer, value);
        text(key, x, y, Math.max(0, COLUMN - w - 3), GREEN);
        text(value, x + Math.max(0, COLUMN - w), y, COLUMN, READOUT);
    }

    private String number(double value, String suffix) {
        String result = fmt2(value) + suffix;
        return GuiTypography.width(fontRenderer, result) <= COLUMN - 12 ? result
                : String.format(java.util.Locale.ROOT, "%.3g", value) + suffix;
    }

    @Override
    protected void drawGuiContainerForegroundLayer(int mouseX, int mouseY) {
        text("飞船名称", 8, 11, 44, GREEN);
        var resolution = new net.minecraft.client.gui.ScaledResolution(mc);
        int scale = resolution.getScaleFactor();
        org.lwjgl.opengl.GL11.glPushAttrib(org.lwjgl.opengl.GL11.GL_SCISSOR_BIT);
        org.lwjgl.opengl.GL11.glEnable(org.lwjgl.opengl.GL11.GL_SCISSOR_TEST);
        org.lwjgl.opengl.GL11.glScissor(0, mc.displayHeight - (TOP+available())*scale, mc.displayWidth, available()*scale);
        net.minecraft.client.renderer.GlStateManager.pushMatrix();
        try {
            net.minecraft.client.renderer.GlStateManager.translate(0, TOP - 78 - pageScroll, 0);
            drawReadouts();
        } finally {
            net.minecraft.client.renderer.GlStateManager.popMatrix();
            org.lwjgl.opengl.GL11.glPopAttrib();
        }
    }

    private void drawReadouts() {
        drawBar(LEFT, 211, COLUMN, 5, container.getFuelRatio());
        text(label("controller.control", "飞行控制"), LEFT, 81, COLUMN, GREEN);
        String mode = container.telemetry(8) == 0 ? label("controller.unformed", "未组装")
                : autopilotActive() ? label("controller.auto", "自动航行") : label("controller.manual", "手动驾驶");
        if (container.waitingForChunks()) mode = label("controller.waiting", "等待区块加载");
        text(mode, LEFT, 95, COLUMN, READOUT);
        row(LEFT, 115, label("controller.forward", "前后"), fmtSignedPercent(throttle(0)));
        row(LEFT, 129, label("controller.vertical", "升降"), fmtSignedPercent(throttle(1)));
        row(LEFT, 143, label("controller.strafe", "平移"), fmtSignedPercent(throttle(2)));
        row(LEFT, 157, label("controller.rotate", "转向"), fmtSignedPercent(throttle(3)));
        row(LEFT, 171, label("controller.adjust", "微调"), fmtSignedPercent(throttle(4)));
        row(LEFT, 185, label("controller.blocks", "方块数"), Integer.toString(container.structureSize()));
        row(LEFT, 199, label("controller.fuel", "燃料"), fmtPercent(container.getFuelRatio()));
        text(label("controller.remaining", "剩余量"), LEFT, 220, COLUMN, GREEN);
        text(fmtLong(container.getFuel()) + " mB", LEFT, 232, COLUMN, READOUT);
        text(label("controller.capacity", "总容量"), LEFT, 249, COLUMN, GREEN);
        text(fmtLong(container.getMaxFuel()) + " mB", LEFT, 261, COLUMN, READOUT);

        text(label("controller.speed", "航行速度"), rightColumn, 81, COLUMN, GREEN);
        text(number(readSpeed(), " Au/s"), rightColumn, 93, COLUMN, READOUT);
        text(label("controller.mass", "总质量"), rightColumn, 108, COLUMN, GREEN);
        text(number(readMass(), " t"), rightColumn, 120, COLUMN, READOUT);
        text(label("controller.position", "位置 (Au)"), rightColumn, 136, COLUMN, GREEN);
        row(rightColumn, 149, "X", number(readX(), ""));
        row(rightColumn, 161, "Y", number(readY(), ""));
        row(rightColumn, 173, "Z", number(readZ(), ""));
        row(rightColumn, 190, label("controller.limit", "单向每级上限"), Integer.toString(container.thrusterLimit()));
        for (ThrustDirection direction : DIRECTIONS) {
            int i = direction.ordinal();
            int x = rightColumn + i * COLUMN / DIRECTIONS.length;
            int end = rightColumn + (i + 1) * COLUMN / DIRECTIONS.length;
            boolean selected = direction == selectedDirection;
            drawRect(x, DIRECTION_Y, end - 1, DIRECTION_Y + TAB_HEIGHT, selected ? 0xff166547 : 0xff0a3025);
            if (selected) drawRect(x, DIRECTION_Y + TAB_HEIGHT - 1, end - 1, DIRECTION_Y + TAB_HEIGHT, 0xff91ffc0);
            String key = "controller.thrust." + direction.name().toLowerCase(java.util.Locale.ROOT);
            String caption = label(key, "前后左右上下".substring(i, i + 1));
            text(caption, x + (end - x - GuiTypography.width(fontRenderer, caption)) / 2,
                    DIRECTION_Y + 3, end - x - 1, selected ? READOUT : GREEN);
        }
        for (int tier = 0; tier < ThrustDirection.TIERS; ++tier) {
            int count = container.thrusterCount(selectedDirection, tier);
            String key = tier == ThrustDirection.HALL ? label("controller.hall", "霍尔") : "T" + (tier + 1);
            row(rightColumn, 220 + tier * 11, key, count + " / " + container.thrusterLimit());
        }
    }

    private Vec3d heading() {
        Vec3d forward = new Vec3d(container.telemetry(10), container.telemetry(11), container.telemetry(12));
        if (forward.lengthSquared() > 1e-18 || container.getTile() == null) return forward;
        var tile=container.getTile();
        var state=tile.getWorld().getBlockState(controllerPos);
        var facing=state.getPropertyKeys().contains(com.interstellartravel.block.BlockController.FACING)
                ? state.getValue(com.interstellartravel.block.BlockController.FACING) : net.minecraft.util.EnumFacing.NORTH;
        return new Vec3d(facing.getXOffset(),facing.getYOffset(),facing.getZOffset());
    }

    @Override
    protected void drawGuiContainerBackgroundLayer(float partialTicks, int mouseX, int mouseY) {
        if (currentFlight == null || !java.util.Objects.equals(currentFlight.id(), container.shipId())) sampleFlight();
        Vec3d view = interpolate(previousFlight.heading(), currentFlight.heading(), partialTicks);
        if (view.lengthSquared() < 1e-12) view = currentFlight.heading();
        SpaceViewport.drawFlight(mc, width, height, partialTicks,
                interpolate(previousFlight.position(), currentFlight.position(), partialTicks), view,
                interpolate(previousFlight.velocity(), currentFlight.velocity(), partialTicks),
                lookYaw, lookPitch, currentFlight.id(), thirdPerson);
        if (currentFlight.id() != null) {
            String hint = thirdPerson ? label("controller.third_person", "F4  第三人称  10 au")
                                      : label("controller.first_person", "F4  第一人称");
            int hintWidth = GuiTypography.width(fontRenderer, hint);
            if (width - 224 >= hintWidth) {
                int x = (width - hintWidth) / 2;
                drawRect(x-5, height-18, x+hintWidth+5, height-4, 0xb0031510);
                GuiTypography.shadow(fontRenderer, hint, x, height-15, READOUT);
            }
        }
        panel(0, 0, width, 52);
        panel(4, TOP, LEFT+COLUMN+5, Math.min(height-5, TOP+CONTENT));
        panel(rightColumn-6, TOP, width-9, Math.min(height-5, TOP+CONTENT));
        if (maxScroll() > 0) {
            int y = TOP + pageScroll * (available()-thumb()) / maxScroll();
            drawRect(width-7, TOP, width-2, height-5, 0xff153326);
            drawRect(width-7, y, width-2, y+thumb(), READOUT | 0xff000000);
        }
        nameField.drawTextBox();
    }

    private void panel(int x0, int y0, int x1, int y1) {
        drawRect(guiLeft + x0, guiTop + y0, guiLeft + x1, guiTop + y1, 0xAD031510);
        drawRect(guiLeft + x0, guiTop + y0, guiLeft + x1, guiTop + y0 + 1, 0xA539B879);
    }

    /* =====================================================================
     *  交互
     * ===================================================================== */

    @Override
    protected void actionPerformed(GuiButton button) {
        switch (button.id) {
            case BTN_REFRESH:
                mc.playerController.sendEnchantPacket(container.windowId, ContainerController.REFRESH_STRUCTURE);
                break;
            case BTN_STOP_NAVIGATION:
                com.interstellartravel.client.handler.KeyInputHandler.sendToServer(
                        new com.interstellartravel.network.ClientPackets.CancelAutopilot(controllerPos));
                break;

            case BTN_CLOSE:
                this.mc.displayGuiScreen(null);
                if (this.mc.currentScreen == null) {
                    this.mc.setIngameFocus();
                }
                break;
            case BTN_NAVIGATE:
                this.mc.displayGuiScreen(GuiStarMap.navigation(controllerPos));
                break;
            case BTN_ROUTE:
                // 文档 7.3：航线图必须放在控制器里；11.3 的 15 个槽位来自
                // IStarChartHolder 能力（ModCapabilities.STAR_CHART_HOLDER）。
                GuiPacketBridge.openControllerPage(controllerPos, true);
                break;
            case BTN_SETTINGS:
                this.mc.displayGuiScreen(new GuiControllerSettings(this.container.getTile(),
                        this.controllerPos));
                break;
            case BTN_VISIBILITY:
                this.visibilityFlag = this.visibilityFlag == 0 ? 1 : 0;
                ((ModButton) button).displayString = visibilityText();
                saveSettings();
                break;
            case BTN_APPLY_NAME:
                saveSettings();
                break;
            default:
                break;
        }
    }

    private String visibilityText() {
        return (this.visibilityFlag == 0 ? label("public", "公开") : label("private", "私有"))
                + " \u25bc";
    }

    /* =====================================================================
     *  数据读取：全部走 TileData 反射，对端字段名变了也不会崩
     * ===================================================================== */

    private void saveSettings() {
        if (loaded) GuiPacketBridge.sendControllerSettings(controllerPos, nameField.getText(), visibilityFlag == 0);
        edited = false;
    }

    @Override public void onGuiClosed() {
        if (edited) saveSettings();
        super.onGuiClosed();
    }

    private double readSpeed() { return container.telemetry(7);
    }

    private double readX() { return container.telemetry(0);
    }

    private double readY() { return container.telemetry(1);
    }

    private double readZ() { return container.telemetry(2);
    }

    private double readMass() { return container.telemetry(6);
    }

    /* =====================================================================
     *  辅助
     * ===================================================================== */

    /** 语言文件里的 GUI 文案；缺失时回落到文档里的中文原文。 */
    public static String label(String key, String fallback) {
        final String full = lang(key);
        final String translated = I18n.format(full);
        return translated.equals(full) ? fallback : translated;
    }

    private void sampleFlight() {
        FlightSample next = new FlightSample(container.shipId(), new Vec3d(readX(), readY(), readZ()), heading(),
                new Vec3d(container.telemetry(3), container.telemetry(4), container.telemetry(5)));
        previousFlight = currentFlight != null && java.util.Objects.equals(currentFlight.id(), next.id())
                ? currentFlight : next;
        currentFlight = next;
    }

    private static Vec3d interpolate(Vec3d before, Vec3d now, float partial) {
        return before.add(now.subtract(before).scale(partial));
    }

    @Override
    public void updateScreen() {
        sampleFlight();
        syncButtons();
        super.updateScreen();
        nameField.updateCursorCounter();
    }

    private void syncButtons() {
        if (!loaded && container.ready()) {
            loaded = true;
            nameField.setText(container.shipName());
            visibilityFlag = container.shipPublic() ? 0 : 1;
        }
        boolean active=autopilotActive();
        for (GuiButton button:buttonList) {
            if (button.id == BTN_REFRESH) {
                button.enabled = !container.scanning();
                button.displayString = container.scanning() ? label("controller.scanning", "正在刷新…")
                        : label("controller.refresh", "强制刷新飞船结构");
            }
            if(button.id==BTN_STOP_NAVIGATION) button.visible=active;
            if (button.id == BTN_NAVIGATE) {
                button.visible = !active;
                button.enabled = canPilot();
            }
            if (button.id == BTN_VISIBILITY) button.displayString = visibilityText();
            if (button.id == BTN_VISIBILITY || button.id == BTN_APPLY_NAME) button.enabled = loaded;
        }
    }

    static ThrustDirection directionAt(int localX, int contentY) {
        if (localX < 0 || localX >= COLUMN || contentY < DIRECTION_Y || contentY >= DIRECTION_Y + TAB_HEIGHT)
            return null;
        return DIRECTIONS[((localX + 1) * DIRECTIONS.length - 1) / COLUMN];
    }

    private void dragScroll(int y) {
        scrollTo((y - TOP - thumb()/2) * maxScroll() / Math.max(1, available()-thumb()));
    }

    @Override
    protected void mouseClicked(int mouseX, int mouseY, int mouseButton)
            throws java.io.IOException {
        if (mouseButton == 0 && mouseY >= TOP && mouseY < TOP + available()) {
            ThrustDirection hit = directionAt(mouseX - rightColumn, mouseY - TOP + 78 + pageScroll);
            if (hit != null) {
                selectedDirection = hit;
                return;
            }
        }
        draggingBar = mouseButton == 0 && mouseX >= width-9 && mouseY >= TOP && maxScroll() > 0;
        if (draggingBar) { dragScroll(mouseY); return; }
        looking = mouseButton == 0 && mouseY >= TOP && mouseX > LEFT+COLUMN+5 && mouseX < rightColumn-6;
        mouseStartX = mouseX;
        mouseStartY = mouseY;
        if (mouseButton == 1 && mouseY >= TOP) lookYaw = lookPitch = 0;
        super.mouseClicked(mouseX, mouseY, mouseButton);
        if (this.nameField != null) {
            this.nameField.mouseClicked(mouseX, mouseY, mouseButton);
        }
    }

    @Override
    protected void mouseClickMove(int x, int y, int button, long elapsed) {
        if (draggingBar) dragScroll(y);
        if (looking) {
            lookYaw += (x-mouseStartX)*.45f;
            lookPitch = FlightCamera.clampPitch(thirdPerson, lookPitch + (y-mouseStartY)*.45f);
            mouseStartX = x;
            mouseStartY = y;
        }
    }

    @Override protected void mouseReleased(int x, int y, int button) {
        draggingBar = looking = false;
        super.mouseReleased(x,y,button);
    }

    @Override
    protected void keyTyped(char typedChar, int keyCode) throws java.io.IOException {
        if (keyCode == org.lwjglx.input.Keyboard.KEY_F4) {
            if (!org.lwjglx.input.Keyboard.isRepeatEvent()) {
                thirdPerson = !thirdPerson;
                lookYaw = lookPitch = 0;
                looking = false;
            }
            return;
        }
        // 文本框聚焦时优先吃字符（GuiScreen 默认就会处理，这里显式写出来便于阅读）
        if (this.nameField != null && this.nameField.isFocused()
                && keyCode != org.lwjglx.input.Keyboard.KEY_ESCAPE) {
            if (keyCode == org.lwjglx.input.Keyboard.KEY_RETURN) {
                saveSettings();
                nameField.setFocused(false);
            } else if (loaded && nameField.textboxKeyTyped(typedChar, keyCode)) edited = true;
            return;
        }
        if (keyCode == org.lwjglx.input.Keyboard.KEY_E) return;
        super.keyTyped(typedChar, keyCode);
    }
}
