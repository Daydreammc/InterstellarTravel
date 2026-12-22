package com.interstellartravel.client.handler;

import com.interstellartravel.Tags;

import net.minecraft.client.settings.KeyBinding;
import net.minecraftforge.fml.client.registry.ClientRegistry;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * 十四、按键绑定。
 *
 * <table summary="按键表">
 * <tr><th>按键</th><th>功能</th><th>油门</th></tr>
 * <tr><td>W</td><td>向前加速</td><td>渐变（每 2 tick ±1%）</td></tr>
 * <tr><td>S</td><td>向后减速</td><td>渐变</td></tr>
 * <tr><td>A</td><td>向左移动</td><td>固定为 1</td></tr>
 * <tr><td>D</td><td>向右移动</td><td>固定为 1</td></tr>
 * <tr><td>↑</td><td>向上移动</td><td>渐变</td></tr>
 * <tr><td>↓</td><td>向下移动</td><td>渐变</td></tr>
 * <tr><td>Q</td><td>向左转弯</td><td>渐变</td></tr>
 * <tr><td>E</td><td>向右转弯</td><td>渐变</td></tr>
 * <tr><td>空格</td><td>向上调整方向</td><td>渐变</td></tr>
 * <tr><td>Alt</td><td>向下调整方向</td><td>渐变</td></tr>
 * <tr><td>O</td><td>打开星图</td><td>-</td></tr>
 * <tr><td>P</td><td>打开控制器设置</td><td>-</td></tr>
 * <tr><td>Tab</td><td>自动停泊</td><td>-</td></tr>
 * </table>
 *
 * <p>冲突处理（文档 14「按键冲突」）：同时按 W + S 时油门相互抵消，净推力 0；
 * 这一点在 {@link KeyInputHandler.ShipControl#tick} 里统一处理。</p>
 */
@SideOnly(Side.CLIENT)
public final class KeyBindings {

    private KeyBindings() {}

    /** 语言文件 / 按键设置里的分类名。 */
    public static final String CATEGORY = "key.categories." + Tags.MODID;

    public static KeyBinding forward;
    public static KeyBinding backward;
    public static KeyBinding strafeLeft;
    public static KeyBinding strafeRight;
    public static KeyBinding up;
    public static KeyBinding down;
    public static KeyBinding turnLeft;
    public static KeyBinding turnRight;
    /** 文档 14：空格 = 向上调整方向（同时也是自动停泊的触发键）。 */
    public static KeyBinding adjustUp;
    /** 文档 14：Alt = 向下调整方向（左右 Alt 都接受）。 */
    public static KeyBinding adjustDown;
    public static KeyBinding adjustDownAlt;
    public static KeyBinding openStarMap;
    public static KeyBinding openControllerSettings;
    public static KeyBinding autoDock;

    /** 由 {@code ClientProxy.preInit} 调用。 */
    public static void register() {
        // 文档 14 的按键表，顺序与表格一致
        forward = new KeyBinding("key." + Tags.MODID + ".forward",
                org.lwjglx.input.Keyboard.KEY_W, CATEGORY);
        backward = new KeyBinding("key." + Tags.MODID + ".backward",
                org.lwjglx.input.Keyboard.KEY_S, CATEGORY);
        strafeLeft = new KeyBinding("key." + Tags.MODID + ".strafe_left",
                org.lwjglx.input.Keyboard.KEY_A, CATEGORY);
        strafeRight = new KeyBinding("key." + Tags.MODID + ".strafe_right",
                org.lwjglx.input.Keyboard.KEY_D, CATEGORY);
        up = new KeyBinding("key." + Tags.MODID + ".up",
                org.lwjglx.input.Keyboard.KEY_UP, CATEGORY);
        down = new KeyBinding("key." + Tags.MODID + ".down",
                org.lwjglx.input.Keyboard.KEY_DOWN, CATEGORY);
        turnLeft = new KeyBinding("key." + Tags.MODID + ".turn_left",
                org.lwjglx.input.Keyboard.KEY_Q, CATEGORY);
        turnRight = new KeyBinding("key." + Tags.MODID + ".turn_right",
                org.lwjglx.input.Keyboard.KEY_E, CATEGORY);
        adjustUp = new KeyBinding("key." + Tags.MODID + ".adjust_up",
                org.lwjglx.input.Keyboard.KEY_SPACE, CATEGORY);
        adjustDown = new KeyBinding("key." + Tags.MODID + ".adjust_down",
                org.lwjglx.input.Keyboard.KEY_LMENU, CATEGORY);
        adjustDownAlt = new KeyBinding("key." + Tags.MODID + ".adjust_down_alt",
                org.lwjglx.input.Keyboard.KEY_RMENU, CATEGORY);
        openStarMap = new KeyBinding("key." + Tags.MODID + ".open_star_map",
                org.lwjglx.input.Keyboard.KEY_O, CATEGORY);
        openControllerSettings = new KeyBinding("key." + Tags.MODID + ".open_controller_settings",
                org.lwjglx.input.Keyboard.KEY_P, CATEGORY);
        autoDock = new KeyBinding("key." + Tags.MODID + ".auto_dock",
                org.lwjglx.input.Keyboard.KEY_TAB, CATEGORY);

        ClientRegistry.registerKeyBinding(forward);
        ClientRegistry.registerKeyBinding(backward);
        ClientRegistry.registerKeyBinding(strafeLeft);
        ClientRegistry.registerKeyBinding(strafeRight);
        ClientRegistry.registerKeyBinding(up);
        ClientRegistry.registerKeyBinding(down);
        ClientRegistry.registerKeyBinding(turnLeft);
        ClientRegistry.registerKeyBinding(turnRight);
        ClientRegistry.registerKeyBinding(adjustUp);
        ClientRegistry.registerKeyBinding(adjustDown);
        ClientRegistry.registerKeyBinding(adjustDownAlt);
        ClientRegistry.registerKeyBinding(openStarMap);
        ClientRegistry.registerKeyBinding(openControllerSettings);
        ClientRegistry.registerKeyBinding(autoDock);

        // 网络包（十一 / 十四 的 GUI 与按键都会用到）

    }

    /** Alt（左或右）是否按下。 */
    public static boolean isAdjustDownDown() {
        return KeyInputHandler.bindingDown(adjustDown) || KeyInputHandler.bindingDown(adjustDownAlt);
    }
}
