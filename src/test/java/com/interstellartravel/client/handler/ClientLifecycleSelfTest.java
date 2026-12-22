package com.interstellartravel.client.handler;

import com.interstellartravel.client.gui.GuiController;
import net.minecraft.client.Minecraft;
import net.minecraft.client.settings.GameSettings;
import net.minecraft.util.math.BlockPos;
import org.lwjgl.glfw.GLFW;
import org.lwjglx.input.Keyboard;

/** Run without a window or GLFW context, just like the earliest client ticks. */
public final class ClientLifecycleSelfTest {
    private static final class Screen extends GuiController {
        Screen(Minecraft client) {
            super(null, BlockPos.ORIGIN);
            mc = client;
        }
        void toggle() throws java.io.IOException {
            keyTyped((char) 0, Keyboard.KEY_F4);
        }
    }

    public static void main(String[] args) throws Exception {
        ClientEventHandler events = new ClientEventHandler();
        events.pollLaunch(null);
        assert !KeyInputHandler.keyDown(0L, GLFW.GLFW_KEY_SPACE);

        // Skip the real client's constructor, which starts the graphics subsystem.
        Class<?> type = Class.forName("sun.misc.Unsafe");
        var field = type.getDeclaredField("theUnsafe");
        field.setAccessible(true);
        var allocate = type.getMethod("allocateInstance", Class.class);
        Object allocator = field.get(null);
        Minecraft game = (Minecraft) allocate.invoke(allocator, Minecraft.class);
        events.pollLaunch(game);
        game.gameSettings = (GameSettings) allocate.invoke(allocator, GameSettings.class);
        var mode = GuiController.class.getDeclaredField("thirdPerson");
        mode.setAccessible(true);
        for (int perspective = 0; perspective < 3; perspective++) {
            game.gameSettings.thirdPersonView = perspective;
            Screen screen = new Screen(game);
            game.currentScreen = screen;
            assert !screen.allowUserInput;
            assert mode.getBoolean(screen);
            screen.toggle();
            assert !mode.getBoolean(screen);
            assert game.gameSettings.thirdPersonView == perspective;
            assert mode.getBoolean(new Screen(game));
            screen.toggle();
            assert mode.getBoolean(screen);
            assert game.gameSettings.thirdPersonView == perspective;
        }
        System.out.println("Windowless startup and GUI-only perspective checks passed.");
    }
}
