package com.interstellartravel.client.gui;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import com.interstellartravel.api.capability.IFuelStorage;
import com.interstellartravel.api.ship.IShip;
import com.interstellartravel.api.ship.ShipStatus;
import com.interstellartravel.core.registry.ModCapabilities;
import com.interstellartravel.core.ship.ShipRegistry;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.resources.I18n;
import net.minecraft.item.ItemStack;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * 11.8 飞船呼叫器 GUI（文档 7.4 / 7.5 / 10.6）。
 *
 * <pre>
 * ┌─────────────────────────────────────────────────────────────┐
 * │  📡 飞船呼叫器                                              │
 * ├─────────────────────────────────────────────────────────────┤
 * │  §6末影燃料: 3 点                                          │
 * │  §6可用飞船:                                               │
 * │  ┌─────────────────────────────────────────────────────┐   │
 * │  │  ☐  探险者号       │  停泊中    │  距离: 1.2 Au    │   │
 * │  │  ☐  星际漫游者     │  航行中    │  距离: 5.8 Au    │   │
 * │  └─────────────────────────────────────────────────────┘   │
 * │  选中: 探险者号                                             │
 * │  [📡 传送到飞船]  [➕ 添加燃料]  [🔄 刷新]  [◀ 返回]       │
 * └─────────────────────────────────────────────────────────────┘
 * </pre>
 *
 * <p><b>这是物品 GUI，因此用 {@link GuiScreen} 而不是 {@code GuiContainer}</b>：
 * 呼叫器不需要物品槽，服务端的 {@code IGuiHandler#getServerGuiElement} 对它返回 null。</p>
 *
 * <p>文档 7.4：1 末影珍珠 = 1 末影燃料；1 末影燃料 = 传送到飞船控制器前。
 * 「可用飞船」按文档 1.4 可见性判定过滤（公开，或本人是主人 / 组员）。</p>
 */
@SideOnly(Side.CLIENT)
public class GuiShipCaller extends GuiScreen {

    private static final int GUI_W = 300;
    private static final int GUI_H = 200;

    private static final int ROW_H = 12;
    private static final int MAX_ROWS = 6;

    private static final int BTN_TELEPORT = 1;
    private static final int BTN_ADD_FUEL = 2;
    private static final int BTN_REFRESH = 3;
    private static final int BTN_BACK = 4;

    /** 由 {@link #forHeldItem()} 缓存的当前手持物品。 */
    private static ItemStack heldCache = ItemStack.EMPTY;

    private final ItemStack caller;
    private final List<IShip> ships = new ArrayList<IShip>();
    private int selected = -1;
    private int scroll;
    private String message = "";

    private GuiShipCaller(ItemStack caller) {
        this.caller = caller == null ? ItemStack.EMPTY : caller;
    }

    /** 11.8：从玩家当前手持 / 主手物品创建界面。 */
    public static GuiShipCaller forHeldItem() {
        final Minecraft mc = Minecraft.getMinecraft();
        if (mc != null && mc.player != null) {
            heldCache = mc.player.getHeldItemMainhand();
        }
        return new GuiShipCaller(heldCache);
    }

    /* =====================================================================
     *  数据
     * ===================================================================== */

    private void rebuild() {
        this.ships.clear();
        final UUID playerId = Minecraft.getMinecraft().player == null
                ? null : Minecraft.getMinecraft().player.getUniqueID();
        try {
            for (IShip ship : ShipRegistry.INSTANCE.getVisibleTo(playerId)) {
                if (!ship.isDestroyed()) {
                    this.ships.add(ship);
                }
            }
        } catch (Throwable ignored) {
            // 注册表尚未就绪：留空
        }
        if (this.selected >= this.ships.size()) {
            this.selected = this.ships.isEmpty() ? -1 : 0;
        }
    }

    /** 末影燃料点数（文档 7.4 / 7.5）。 */
    private long enderFuel() {
        final IFuelStorage storage = this.caller.getCapability(ModCapabilities.FUEL_STORAGE, null);
        return storage == null ? 0L : storage.getFuel();
    }

    /** 到飞船的距离（Au）：玩家在星球上算到飞船，在太空里算到最近星球——由服务端权威计算。 */
    private double distanceTo(IShip ship) {
        final net.minecraft.entity.player.EntityPlayer player = Minecraft.getMinecraft().player;
        if (player == null || ship == null) {
            return 0.0D;
        }
        final double dx = ship.getX() - player.posX;
        final double dy = ship.getY() - player.posY;
        final double dz = ship.getZ() - player.posZ;
        return Math.sqrt(dx * dx + dy * dy + dz * dz);
    }

    /* =====================================================================
     *  初始化与绘制
     * ===================================================================== */

    @Override
    public void initGui() {
        this.buttonList.clear();
        rebuild();
        final int left = (this.width - GUI_W) / 2;
        final int top = (this.height - GUI_H) / 2;
        final int by = top + GUI_H - 26;
        this.buttonList.add(new ModGuiBase.ModButton(BTN_TELEPORT, left + 8, by, 96, 18,
                GuiController.label("teleport_to_ship", "传送到飞船")));
        this.buttonList.add(new ModGuiBase.ModButton(BTN_ADD_FUEL, left + 108, by, 72, 18,
                GuiController.label("add_fuel", "添加燃料")));
        this.buttonList.add(new ModGuiBase.ModButton(BTN_REFRESH, left + 184, by, 44, 18,
                GuiController.label("refresh", "刷新")));
        this.buttonList.add(new ModGuiBase.ModButton(BTN_BACK, left + 232, by, 60, 18,
                GuiController.label("back", "返回")));
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        drawDefaultBackground();
        final int left = (this.width - GUI_W) / 2;
        final int top = (this.height - GUI_H) / 2;

        drawRect(left, top, left + GUI_W, top + GUI_H, 0xC0101010);
        drawHorizontalLine(left + 1, left + GUI_W - 1, top + 20, 0xFF808080);

        GuiTypography.shadow(fontRenderer,
                "\u00a7l" + GuiController.label("caller.title", "飞船呼叫器"),
                left + 8, top + 6, 0xFFFFFF);

        // §6末影燃料: 3 点
        GuiTypography.shadow(fontRenderer,
                ModGuiBase.C_LABEL + GuiController.label("ender_fuel", "末影燃料") + ": "
                        + ModGuiBase.C_RESET + ModGuiBase.C_VALUE + enderFuel() + " "
                        + GuiController.label("points", "点"),
                left + 8, top + 26, 0xFFFFFF);

        // §6可用飞船:
        GuiTypography.shadow(fontRenderer,
                ModGuiBase.C_LABEL + GuiController.label("available_ships", "可用飞船") + ":",
                left + 8, top + 40, 0xFFFFFF);

        drawTable(left, top + 52);

        // 选中: 探险者号
        final String selectedName = this.selected >= 0 && this.selected < this.ships.size()
                ? nameOf(this.ships.get(this.selected)) : "-";
        GuiTypography.shadow(fontRenderer,
                GuiController.label("selected", "选中") + ": " + selectedName,
                left + 8, top + GUI_H - 40, 0xFFFFE080);

        if (!this.message.isEmpty()) {
            GuiTypography.shadow(fontRenderer, ModGuiBase.C_OK + this.message,
                    left + 8, top + GUI_H - 52, 0xFFFFFF);
        }

        super.drawScreen(mouseX, mouseY, partialTicks);
    }

    private void drawTable(int left, int tableTop) {
        final int tableLeft = left + 8;
        final int tableWidth = GUI_W - 16;
        final int visible = Math.min(MAX_ROWS, this.ships.size());
        final int tableBottom = tableTop + 4 + Math.max(1, visible) * ROW_H + 4;
        drawRect(tableLeft, tableTop, tableLeft + tableWidth, tableBottom, 0x40000000);

        if (this.ships.isEmpty()) {
            GuiTypography.shadow(fontRenderer, ModGuiBase.C_HINT
                    + GuiController.label("caller.no_ship", "（没有可见的飞船）"),
                    tableLeft + 6, tableTop + 6, 0xFFFFFF);
            return;
        }

        for (int i = 0; i < visible; i++) {
            final int index = i + this.scroll;
            if (index >= this.ships.size()) {
                break;
            }
            final IShip ship = this.ships.get(index);
            final int y = tableTop + 4 + i * ROW_H;
            if (index == this.selected) {
                drawRect(tableLeft + 1, y - 1, tableLeft + tableWidth - 1, y + ROW_H - 2,
                        0x80404080);
            }
            // 文档的 ☐ 单选标记
            GuiTypography.shadow(fontRenderer,
                    index == this.selected ? "\u00a7a\u2611" : "\u00a77\u2610",
                    tableLeft + 4, y, 0xFFFFFF);
            GuiTypography.shadow(fontRenderer, trim(nameOf(ship), 90),
                    tableLeft + 18, y, 0xFFFFFFFF);
            GuiTypography.shadow(fontRenderer, "\u2502 " + statusOf(ship),
                    tableLeft + 120, y, 0xFFC0C0FF);
            GuiTypography.shadow(fontRenderer, "\u2502 "
                    + GuiController.label("distance", "距离") + ": "
                    + ModGuiBase.fmt1(distanceTo(ship)) + " Au",
                    tableLeft + 190, y, 0xFFE0E0E0);
        }
    }

    private String trim(String text, int maxWidth) {
        if (text == null) {
            return "-";
        }
        return GuiTypography.width(fontRenderer, text) <= maxWidth
                ? text : this.fontRenderer.trimStringToWidth(text, maxWidth - 6) + "...";
    }

    private static String nameOf(IShip ship) {
        final String name = ship.getName();
        return name == null || name.isEmpty() ? ship.getUuid().toString().substring(0, 8) : name;
    }

    private static String statusOf(IShip ship) {
        final ShipStatus status = ship.getStatus();
        final String key = status.getTranslationKey();
        final String translated = I18n.format(key);
        return translated.equals(key) ? status.name() : translated;
    }

    /* =====================================================================
     *  交互
     * ===================================================================== */

    @Override
    protected void actionPerformed(GuiButton button) {
        final IShip ship = this.selected >= 0 && this.selected < this.ships.size()
                ? this.ships.get(this.selected) : null;
        final String uuid = ship == null ? "" : ship.getUuid().toString();
        switch (button.id) {
            case BTN_TELEPORT:
                // 文档 7.4：末影燃料 >= 1 才允许传送
                if (enderFuel() < 1L) {
                    this.message = GuiController.label("no_ender_fuel", "末影燃料不足");
                } else if (ship == null) {
                    this.message = GuiController.label("caller.no_ship", "（没有可见的飞船）");
                } else {
                    GuiPacketBridge.sendShipCallerAction(0, uuid);
                    this.message = "正在呼叫 " + nameOf(ship) + " ...";
                }
                break;
            case BTN_ADD_FUEL:
                // 文档 7.4：1 末影珍珠 = 1 末影燃料
                GuiPacketBridge.sendShipCallerAction(1, uuid);
                this.message = "已请求添加燃料（1 末影珍珠 = 1 末影燃料）";
                break;
            case BTN_REFRESH:
                GuiPacketBridge.sendShipCallerAction(2, uuid);
                rebuild();
                this.message = "";
                break;
            case BTN_BACK:
                this.mc.displayGuiScreen(null);
                break;
            default:
                break;
        }
    }

    @Override
    protected void mouseClicked(int mouseX, int mouseY, int mouseButton)
            throws java.io.IOException {
        super.mouseClicked(mouseX, mouseY, mouseButton);
        final int left = (this.width - GUI_W) / 2;
        final int top = (this.height - GUI_H) / 2;
        final int tableLeft = left + 8;
        final int tableTop = top + 52;
        final int visible = Math.min(MAX_ROWS, this.ships.size());
        if (mouseX >= tableLeft && mouseX <= tableLeft + GUI_W - 16
                && mouseY >= tableTop + 4 && mouseY < tableTop + 4 + visible * ROW_H) {
            final int index = (mouseY - (tableTop + 4)) / ROW_H + this.scroll;
            if (index >= 0 && index < this.ships.size()) {
                this.selected = index;
            }
        }
    }

    @Override
    public void handleMouseInput() throws java.io.IOException {
        super.handleMouseInput();
        final int wheel = org.lwjglx.input.Mouse.getEventDWheel();
        if (wheel == 0) {
            return;
        }
        final int max = Math.max(0, this.ships.size() - MAX_ROWS);
        this.scroll = wheel < 0 ? Math.min(max, this.scroll + 1) : Math.max(0, this.scroll - 1);
    }

    @Override
    public boolean doesGuiPauseGame() {
        return false;
    }
}
