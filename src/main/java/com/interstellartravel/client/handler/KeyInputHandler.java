package com.interstellartravel.client.handler;

import com.interstellartravel.client.gui.GuiController;
import com.interstellartravel.network.ClientPackets;
import com.interstellartravel.network.PacketHandler;

import net.minecraft.client.Minecraft;
import net.minecraft.client.settings.KeyBinding;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import org.lwjgl.glfw.GLFW;
import org.lwjglx.input.KeyCodes;
import org.lwjglx.opengl.Display;

/** Reads five independent axes only while piloting an assembled ship. */
@SideOnly(Side.CLIENT)
public final class KeyInputHandler {

    private KeyInputHandler() {}

    public static long inputWindow() {
        long window = GLFW.glfwGetCurrentContext();
        return window != 0L ? window : Display.getWindow();
    }

    public static boolean keyDown(long window, int glfwKey) {
        return window != 0L && glfwKey >= GLFW.GLFW_KEY_SPACE && glfwKey <= GLFW.GLFW_KEY_LAST
                && GLFW.glfwGetKey(window, glfwKey) == GLFW.GLFW_PRESS;
    }

    static boolean bindingDown(KeyBinding binding) {
        if (binding == null) return false;
        int code = binding.getKeyCode();
        long window = inputWindow();
        if (window == 0L || code == 0) return false;
        if (code < 0) {
            int button = code + 100;
            return button >= 0 && button <= GLFW.GLFW_MOUSE_BUTTON_LAST
                    && GLFW.glfwGetMouseButton(window, button) == GLFW.GLFW_PRESS;
        }
        return keyDown(window, KeyCodes.toGlfwKey(code));
    }

    /** 油门轴编号（供 GUI 滑条 / 按钮复用）。 */
    public static final int AXIS_FORWARD = 0;
    public static final int AXIS_VERTICAL = 1;
    public static final int AXIS_STRAFE = 2;
    public static final int AXIS_ANGULAR = 3;
    public static final int AXIS_ADJUST = 4;

    // 20 ticks per second, 40 percentage points per second.
    public static final double THROTTLE_STEP = .02D;

    public static final class ShipControl {

        /** 前进 / 后退油门，-1 ~ 1（正 = 前进）。 */
        public static double forward;
        /** 上下油门，-1 ~ 1（正 = 上升）。 */
        public static double vertical;
        /** 左右平移（A = -1，D = +1）。 */
        public static double strafe;
        /** 左右转弯（Q = 左，E = 右）。 */
        public static double angular;
        /** 方向上下调整（空格 / Alt）。 */
        public static double adjust;
        /** 是否请求自动停泊（Tab）。 */
        public static boolean docking;
        /** 目标控制器坐标。 */
        public static BlockPos controllerPos;

        private ShipControl() {}

        /** 每个客户端 tick 读取一次按键。 */
        public static void tick() {
            forward = axis(forward, isDown(KeyBindings.forward), isDown(KeyBindings.backward));
            vertical = axis(vertical, isDown(KeyBindings.up), isDown(KeyBindings.down));
            strafe = axis(strafe, isDown(KeyBindings.strafeRight), isDown(KeyBindings.strafeLeft));
            angular = axis(angular, isDown(KeyBindings.turnRight), isDown(KeyBindings.turnLeft));
            adjust = axis(adjust, isDown(KeyBindings.adjustUp), KeyBindings.isAdjustDownDown());
            docking = isDown(KeyBindings.autoDock);

            if (controllerPos == null) {
                controllerPos = GuiController.lastControllerPos();
            }
        }

        /** 全零（切换维度 / 关闭界面时调用）。 */
        public static void reset() {
            forward = 0.0D;
            vertical = 0.0D;
            strafe = 0.0D;
            angular = 0.0D;
            adjust = 0.0D;
            docking = false;
        }

        private static boolean isDown(KeyBinding binding) {
            return bindingDown(binding);
        }

        static double axis(double value, boolean positive, boolean negative) {
            if (positive && negative) return 0;
            if (!positive && !negative) return value;
            // Keep neutral exact when reversing a previous command.
            return clamp(Math.round((value + (positive ? THROTTLE_STEP : -THROTTLE_STEP))*100) / 100.0);
        }

        private static double clamp(double value) {
            return value < -1.0D ? -1.0D : (value > 1.0D ? 1.0D : value);
        }
    }

    /* =====================================================================
     *  每 tick 上报
     * ===================================================================== */

    private static double lastForward;
    private static double lastVertical;
    private static double lastStrafe;
    private static double lastAngular;
    private static double lastAdjust;
    private static boolean lastDocking;
    private static GuiController current;

    public static void tick(Minecraft mc) {
        if (!(mc.currentScreen instanceof GuiController screen) || !screen.canPilot()) {
            current = null;
            ShipControl.controllerPos = null;
            ShipControl.reset();
            return;
        }
        if (current != screen) {
            current = screen;
            ShipControl.controllerPos = screen.controllerPosition();
            lastForward = ShipControl.forward = screen.throttle(0);
            lastVertical = ShipControl.vertical = screen.throttle(1);
            lastStrafe = ShipControl.strafe = screen.throttle(2);
            lastAngular = ShipControl.angular = screen.throttle(3);
            lastAdjust = ShipControl.adjust = screen.throttle(4);
            lastDocking = ShipControl.docking = false;
        }
        if (lastDocking && !bindingDown(KeyBindings.autoDock)) {
            current = null;
            lastDocking = false;
            return;
        }
        if (screen.isNameFocused()) return;
        ShipControl.tick();
        if (changed()) sendThrottleSnapshot();
    }

    private static boolean changed() {
        return Math.abs(ShipControl.forward - lastForward) > 1.0E-6D
                || Math.abs(ShipControl.vertical - lastVertical) > 1.0E-6D
                || Math.abs(ShipControl.strafe - lastStrafe) > 1.0E-6D
                || Math.abs(ShipControl.angular - lastAngular) > 1.0E-6D
                || Math.abs(ShipControl.adjust - lastAdjust) > 1.0E-6D
                || ShipControl.docking != lastDocking;
    }

    private static void sendThrottleSnapshot() {
        lastForward = ShipControl.forward;
        lastVertical = ShipControl.vertical;
        lastStrafe = ShipControl.strafe;
        lastAngular = ShipControl.angular;
        lastAdjust = ShipControl.adjust;
        lastDocking = ShipControl.docking;
        sendToServer(new ClientPackets.ControlPacket(ShipControl.controllerPos,
                ShipControl.forward, ShipControl.vertical, ShipControl.strafe,
                ShipControl.angular, ShipControl.adjust, ShipControl.docking));
    }

    /* =====================================================================
     *  由 GUI / 按键调用的发送方法（见 client.gui.GuiPacketBridge）
     * ===================================================================== */

    public static void sendControllerSettings(BlockPos pos, String name, boolean isPublic) {
        sendToServer(new ClientPackets.ControllerSettingsPacket(pos, name, isPublic));
    }

    public static void sendHallThrusterLimit(BlockPos pos, long maxRfPerTick) {
        sendToServer(new ClientPackets.HallThrusterLimitPacket(pos, maxRfPerTick));
    }

    /** 直接设定某个轴的油门并立刻上报（GUI 滑条用）。 */
    public static void sendThrottle(BlockPos pos, int axis, double value) {
        switch (axis) {
            case AXIS_FORWARD:
                ShipControl.forward = value;
                break;
            case AXIS_VERTICAL:
                ShipControl.vertical = value;
                break;
            case AXIS_STRAFE:
                ShipControl.strafe = value;
                break;
            case AXIS_ANGULAR:
                ShipControl.angular = value;
                break;
            case AXIS_ADJUST:
                ShipControl.adjust = value;
                break;
            default:
                break;
        }
        if (pos != null) {
            ShipControl.controllerPos = pos;
        }
        sendThrottleSnapshot();
    }

    public static void sendShipCallerAction(int action, String shipUuid) {
        sendToServer(new ClientPackets.ShipCallerActionPacket(action, shipUuid));
    }

    public static void sendCreateCustomBlock(String name, String registryName, double hardness,
                                             int luminance, String material, boolean transparent,
                                             String texture) {
        sendToServer(new ClientPackets.CreateCustomBlockPacket(name, registryName, hardness,
                luminance, material, transparent, texture));
    }

    public static void sendNavigate(String celestialBodyId) {
        sendToServer(new ClientPackets.NavigatePacket(celestialBodyId,
                GuiController.lastControllerPos()));
    }

    /**
     * 统一的发送出口。
     *
     * <p>走 {@code ClientPackets} 自建的 GUI 通道（见
     * {@code ClientPackets.registerPackets()}）。对端的
     * {@code PacketHandler.sendToServer(Object)} 也保留着，
     * 但它的判别号只认识 {@code PacketBase} 的四条包，因此不用于本层的包。</p>
     */
    public static void sendToServer(Object message) {
        if (message instanceof net.minecraftforge.fml.common.network.simpleimpl.IMessage) {
            ClientPackets.sendToServer(
                    (net.minecraftforge.fml.common.network.simpleimpl.IMessage) message);
        }
    }
}
