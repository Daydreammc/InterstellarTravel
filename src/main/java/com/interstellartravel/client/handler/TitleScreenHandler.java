package com.interstellartravel.client.handler;

import java.util.List;

import com.interstellartravel.client.gui.GuiCustomBlockEditor;
import com.interstellartravel.client.gui.GuiStarSystemEditor;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiMainMenu;
import net.minecraft.client.gui.GuiScreen;
import net.minecraftforge.client.event.GuiScreenEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * 11.9 标题界面按钮。
 *
 * <pre>
 * ┌─────────────────────────────────────────────────────────────┐
 * │  Minecraft                                                  │
 * ├─────────────────────────────────────────────────────────────┤
 * │  [单人游戏]                                                │
 * │  [多人游戏]                                                │
 * │  [自定义方块编辑器]  ← 新增                                 │
 * │  [恒星系编辑器]      ← 新增                                 │
 * │  [选项]                                                    │
 * │  [退出游戏]                                                │
 * └─────────────────────────────────────────────────────────────┘
 * </pre>
 *
 * <p>注入方式：监听 {@code GuiScreenEvent.InitGuiEvent.Post}，只在
 * {@link GuiMainMenu} 上追加两个按钮（文档 11.9），按下时用
 * {@link Minecraft#displayGuiScreen(GuiScreen)} 打开 11.5 / 11.6 的编辑器。</p>
 *
 * <p>注册方式：{@code MinecraftForge.EVENT_BUS.register(new TitleScreenHandler())}
 * （见 {@code ClientProxy.init}）。</p>
 */
@SideOnly(Side.CLIENT)
public class TitleScreenHandler {

    /** 新增按钮的 id；用较大的值避免与原版按钮冲突。 */
    public static final int BUTTON_CUSTOM_BLOCK_EDITOR = 0x49540001;
    public static final int BUTTON_STAR_SYSTEM_EDITOR = 0x49540002;

    /** 按钮尺寸（与主菜单其它按钮一致）。 */
    private static final int BUTTON_WIDTH = 200;
    private static final int BUTTON_HEIGHT = 20;
    /** 两个新按钮插在「多人游戏」下面，因此基准 Y 为 24 + 2×24。 */
    private static final int BASE_Y = 24 + 2 * 24;

    public TitleScreenHandler() {}

    /* =====================================================================
     *  注入按钮
     * ===================================================================== */

    @SubscribeEvent
    public void onInitGui(GuiScreenEvent.InitGuiEvent.Post event) {
        if (!(event.getGui() instanceof GuiMainMenu)) {
            return;
        }
        final GuiMainMenu gui = (GuiMainMenu) event.getGui();
        final List<GuiButton> buttons = event.getButtonList();

        // 把原版按钮整体下移两格，给新按钮腾位置（保持文档 11.9 的顺序）
        for (GuiButton button : buttons) {
            if (button.y >= BASE_Y) {
                button.y += BUTTON_HEIGHT + 4;
            }
        }

        if (com.interstellartravel.config.Config.customBlockEditorEnabled) buttons.add(new GuiButton(BUTTON_CUSTOM_BLOCK_EDITOR,
                gui.width / 2 - BUTTON_WIDTH / 2, BASE_Y, BUTTON_WIDTH, BUTTON_HEIGHT,
                "自定义方块编辑器"));
        if (com.interstellartravel.config.Config.starSystemEditorEnabled) buttons.add(new GuiButton(BUTTON_STAR_SYSTEM_EDITOR,
                gui.width / 2 - BUTTON_WIDTH / 2, BASE_Y + BUTTON_HEIGHT + 4,
                BUTTON_WIDTH, BUTTON_HEIGHT, "恒星系编辑器"));
    }

    /* =====================================================================
     *  处理点击
     * ===================================================================== */

    @SubscribeEvent
    public void onActionPerformed(GuiScreenEvent.ActionPerformedEvent.Pre event) {
        if (!(event.getGui() instanceof GuiMainMenu)) {
            return;
        }
        final Minecraft mc = Minecraft.getMinecraft();
        switch (event.getButton().id) {
            case BUTTON_CUSTOM_BLOCK_EDITOR:
                // 11.5
                mc.displayGuiScreen(new GuiCustomBlockEditor(event.getGui()));
                event.setCanceled(true);
                break;
            case BUTTON_STAR_SYSTEM_EDITOR:
                // 11.6
                mc.displayGuiScreen(new GuiStarSystemEditor(event.getGui()));
                event.setCanceled(true);
                break;
            default:
                break;
        }
    }
}
