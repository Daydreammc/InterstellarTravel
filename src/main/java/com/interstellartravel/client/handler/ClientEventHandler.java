package com.interstellartravel.client.handler;

import com.interstellartravel.client.gui.GuiController;
import com.interstellartravel.client.gui.GuiOrbitalLanding;
import com.interstellartravel.client.gui.GuiControllerSettings;
import com.interstellartravel.client.gui.GuiStarMap;
import com.interstellartravel.client.render.RenderCelestialBodies;
import com.interstellartravel.client.render.SkyBoxRenderer;
import com.interstellartravel.core.GuiIds;
import com.interstellartravel.entity.EntityRocket;
import com.interstellartravel.network.ClientPackets;
import net.minecraft.client.resources.I18n;
import org.lwjgl.glfw.GLFW;
import org.lwjglx.input.Keyboard;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraftforge.client.event.RenderGameOverlayEvent;
import net.minecraftforge.client.event.RenderWorldLastEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * 客户端事件监听：天空盒、天体渲染、HUD、按键 tick、GUI 打开请求。
 *
 * <p>注册方式：{@code MinecraftForge.EVENT_BUS.register(new ClientEventHandler())}
 * （见 {@code ClientProxy.init}），因此本类需要公开无参构造。</p>
 *
 * <h2>覆盖的文档章节</h2>
 * <ul>
 *   <li>8.4 / 8.5 天空盒 —— {@link RenderWorldLastEvent}；</li>
 *   <li>13.1 天体渲染 —— 同上；</li>
 *   <li>十四 按键 —— {@link TickEvent.ClientTickEvent}；</li>
 *   <li>11.1 / 11.4 HUD 提示 —— {@link RenderGameOverlayEvent.Post}；</li>
 *   <li>11.7 星图 / 设置页的按键打开 —— 同上 tick 事件。</li>
 * </ul>
 */
@SideOnly(Side.CLIENT)
public class ClientEventHandler {

    /** HUD 文本的显示计时（tick）。 */
    private int hudMessageTicks;
    private String hudMessage = "";

    /** 上一帧的维度 id，用于识别维度切换并重置油门（文档 14）。 */

    @SubscribeEvent
    public void filterGalacticraftMap(net.minecraftforge.client.event.GuiOpenEvent event) {
        if (event.getGui() == null) return;
        if (com.interstellartravel.config.Config.galacticraftStarMapEnabled
                && !GuiOrbitalLanding.choosing(Minecraft.getMinecraft())) return;
        for(Class<?> type=event.getGui().getClass();type!=null;type=type.getSuperclass()) {
            if(type.getName().equals("micdoodle8.mods.galacticraft.core.client.gui.screen.GuiCelestialSelection")) {
                event.setCanceled(true);
                return;
            }
        }
    }

    public ClientEventHandler() {}

    private int beforeBoarding = -1;
    private void rocketCamera(Minecraft mc) {
        boolean riding = mc.player != null && mc.player.getRidingEntity()
                instanceof com.interstellartravel.entity.EntityRocket;
        if (riding && beforeBoarding == -1) {
            beforeBoarding = mc.gameSettings.thirdPersonView;
            mc.gameSettings.thirdPersonView = 1;
        } else if (!riding && beforeBoarding != -1) {
            mc.gameSettings.thirdPersonView = beforeBoarding;
            beforeBoarding = -1;
        }
    }

    /* =====================================================================
     *  8.4 / 8.5 天空盒 + 13.1 天体渲染
     * ===================================================================== */

    @SubscribeEvent
    public void onRenderWorldLast(RenderWorldLastEvent event) {
        final Minecraft mc = Minecraft.getMinecraft();
        if (mc == null || mc.world == null || !com.interstellartravel.world.ModDimensions.isStationWorld(mc.world)) {
            return;
        }
        // 每个维度识别一次「这里住着哪个天体」，据此选择天空盒（文档 8.4 / 8.5）
        updateSkyBoxContext(mc);
        SkyBoxRenderer.render(event.getPartialTicks());
    }

    /**
     * 识别当前维度对应的天体。
     *
     * <p>识别顺序：</p>
     * <ol>
     *   <li>玩家身上由对端写入的标记（{@code getCelestialBodyId}）；</li>
     *   <li>维度 id 与天体 {@code getDimensionId()} 的字符串匹配。</li>
     * </ol>
     */
    private void updateSkyBoxContext(Minecraft mc) {
        final int dimension = mc.world.provider.getDimension();
        String bodyId = SkyBoxRenderer.detectBodyIdFromPlayer(mc.player);
        if (bodyId == null) {
            final String dimensionName = String.valueOf(dimension);
            try {
                for (com.interstellartravel.api.celestial.ICelestialBody body
                        : com.interstellartravel.api.InterstellarTravelAPI.celestial().getAll()) {
                    final String bodyDimension = body.getDimensionId();
                    if (bodyDimension != null && bodyDimension.endsWith(dimensionName)) {
                        bodyId = body.getId();
                        break;
                    }
                }
            } catch (Throwable ignored) {
                // 注册表未就绪：保持 null
            }
        }
        SkyBoxRenderer.updateContext(dimension, bodyId);
    }

    /* =====================================================================
     *  十四 按键 tick
     * ===================================================================== */

    @SubscribeEvent
    public void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        final Minecraft mc = Minecraft.getMinecraft();
        if (mc == null) return;
        GuiOrbitalLanding.tick(mc);
        rocketCamera(mc);
        pollLaunch(mc);
        if (mc.world == null || mc.player == null || GuiOrbitalLanding.choosing(mc)) {
            return;
        }

        // 按键 -> 油门 -> 网络包
        KeyInputHandler.tick(mc);

        // 十一、按键打开 GUI：O 打开星图，P 打开控制器设置
        while (KeyBindings.openStarMap != null && KeyBindings.openStarMap.isPressed()) {
            mc.displayGuiScreen(new GuiStarMap(mc.currentScreen, GuiStarMap.MODE_OBSERVE));
        }
        while (KeyBindings.openControllerSettings != null
                && KeyBindings.openControllerSettings.isPressed()) {
            mc.displayGuiScreen(new GuiControllerSettings(
                    controllerTile(mc), GuiController.lastControllerPos()));
        }

        // HUD 消息倒计时
        if (this.hudMessageTicks > 0) {
            this.hudMessageTicks--;
        }
    }

    /** 客户端找回控制器方块（可能为 null）。 */
    private static Object controllerTile(Minecraft mc) {
        final net.minecraft.util.math.BlockPos pos = GuiController.lastControllerPos();
        return pos == null || mc.world == null ? null : mc.world.getTileEntity(pos);
    }

    /* =====================================================================
     *  HUD
     * ===================================================================== */

    @SubscribeEvent
    public void onRenderOverlay(RenderGameOverlayEvent.Post event) {
        if (event.getType() != RenderGameOverlayEvent.ElementType.ALL) {
            return;
        }
        final Minecraft mc = Minecraft.getMinecraft();
        if (mc == null || mc.player == null || mc.currentScreen != null) {
            return;
        }

        final ScaledResolution resolution = event.getResolution();
        final int width = resolution.getScaledWidth();
        if (mc.player.getRidingEntity() instanceof EntityRocket rocket && rocket.launchSecondsRemaining() > 0) {
            int seconds = rocket.launchSecondsRemaining();
            String label = I18n.format("message.interstellar_travel.launch.countdown", seconds);
            mc.fontRenderer.drawStringWithShadow(label, (width - mc.fontRenderer.getStringWidth(label)) / 2,
                    resolution.getScaledHeight() / 4, seconds <= 3 ? 0xFF9933 : 0xFFFFFF);
        }
        int y = 4;

        // 飞船控制器在手 -> 提示快捷键（文档 11.1 / 14）
        if (this.hudMessageTicks > 0 && !this.hudMessage.isEmpty()) {
            draw(mc, width, y, this.hudMessage);
        }
    }

    private static void draw(Minecraft mc, int width, int y, String text) {
        final int x = width - mc.fontRenderer.getStringWidth(text) - 4;
        mc.fontRenderer.drawStringWithShadow(text, x, y, 0xFFFFFF);
    }

    private static String pct(double value) {
        return String.format("%+d%%", Math.round(value * 100.0D));
    }

    /* =====================================================================
     *  GUI 打开请求
     * ===================================================================== */

    /**
     * 由对端在需要时调用：客户端直接打开某个 GUI（不经过服务端）。
     *
     * <p>11.5 / 11.6 / 11.7 是纯客户端界面（{@link com.interstellartravel.core.GuiIds}
     * 里同样没有服务端元素），因此标题界面按钮与按键都走这里。</p>
     */
    public static void openClientGui(int guiId) {
        final Minecraft mc = Minecraft.getMinecraft();
        if (mc == null) {
            return;
        }
        switch (guiId) {
            case GuiIds.STAR_MAP:
                mc.displayGuiScreen(new GuiStarMap(mc.currentScreen, GuiStarMap.MODE_OBSERVE));
                break;
            case GuiIds.CONTROLLER_SETTINGS:
                mc.displayGuiScreen(new GuiControllerSettings(controllerTile(mc),
                        GuiController.lastControllerPos()));
                break;
            case GuiIds.CUSTOM_BLOCK_EDITOR:
                mc.displayGuiScreen(new com.interstellartravel.client.gui.GuiCustomBlockEditor(
                        mc.currentScreen));
                break;
            case GuiIds.STAR_SYSTEM_EDITOR:
                mc.displayGuiScreen(new com.interstellartravel.client.gui.GuiStarSystemEditor(
                        mc.currentScreen));
                break;
            case GuiIds.SHIP_CALLER:
                mc.displayGuiScreen(com.interstellartravel.client.gui.GuiShipCaller.forHeldItem());
                break;
            default:
                break;
        }
    }

    /** 在 HUD 上挂一条短消息（例如「需要航线图」，文档 7.3）。 */
    public void showHudMessage(String message, int ticks) {
        this.hudMessage = message == null ? "" : message;
        this.hudMessageTicks = Math.max(1, ticks);
    }

    /** 天体渲染表的条目数（调试用）。 */
    public static int celestialCount() {
        return RenderCelestialBodies.size();
    }
    private boolean launchKeyDown = true;

    // Rising edge fallback for clients where the native key event is consumed by another handler.
    void pollLaunch(Minecraft game) {
        // Both tick and key events can arrive before a usable GLFW window exists.
        if (game == null || game.world == null || game.player == null || game.currentScreen != null
                || !(game.player.getRidingEntity() instanceof EntityRocket rocket)) {
            launchKeyDown = true; // Ignore space held while boarding or using a GUI.
            return;
        }
        long window = KeyInputHandler.inputWindow();
        if (window == 0L) {
            launchKeyDown = true;
            return;
        }
        boolean pressed = KeyInputHandler.keyDown(window, GLFW.GLFW_KEY_SPACE);
        boolean rising = pressed && !launchKeyDown;
        launchKeyDown = pressed;
        if (rising) {
            if (!ClientPackets.isReady()) EntityRocket.launchMessage(game.player, "network");
            else ClientPackets.sendToServer(new ClientPackets.LaunchRocket(rocket.getEntityId()));
        }
    }

    @SubscribeEvent
    public void launchKey(net.minecraftforge.fml.common.gameevent.InputEvent.KeyInputEvent event) {
        if (Keyboard.getEventKey() == Keyboard.KEY_SPACE) pollLaunch(Minecraft.getMinecraft());
    }
}
