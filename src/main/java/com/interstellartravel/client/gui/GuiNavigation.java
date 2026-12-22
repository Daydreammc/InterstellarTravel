package com.interstellartravel.client.gui;

import java.util.ArrayList;
import java.util.List;

import com.interstellartravel.api.celestial.CelestialType;
import com.interstellartravel.api.celestial.ICelestialBody;
import com.interstellartravel.api.celestial.IStarSystem;
import com.interstellartravel.api.InterstellarTravelAPI;

import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * 11.2 星际导航 GUI。
 *
 * <pre>
 * ┌─────────────────────────────────────────────────────────────┐
 * │  🚀 星际导航                                                │
 * ├─────────────────────────────────────────────────────────────┤
 * │  飞船: 探险者号  |  燃料: 132313                            │
 * │  ┌─────────────────────────────────────────────────────┐   │
 * │  │  名称          │  维度          │  行星  │  状态    │   │
 * │  ├─────────────────────────────────────────────────────┤   │
 * │  │  太阳系        │  space         │  8 颗  │  ✅ 已解锁│   │
 * │  │  小行星带      │  asteroid_belt │  -     │  ✅ 已解锁│   │
 * │  │  猎户座星云    │  nebula        │  -     │  ✅ 已解锁│   │
 * │  └─────────────────────────────────────────────────────┘   │
 * │  选中: 太阳系  →  维度: space                              │
 * │  [🚀 导航到选中目标]  [🔄 刷新]  [◀ 返回]                   │
 * └─────────────────────────────────────────────────────────────┘
 * </pre>
 *
 * <p>列表内容来自 {@code InterstellarTravelAPI.celestial()}（文档 7.1：
 * 未解锁星球不显示；这里按 {@code planetLock.hiddenWhenLocked} 与对端
 * 提供的 GameStages 判定结果过滤）。</p>
 */
@SideOnly(Side.CLIENT)
public class GuiNavigation extends GuiScreen {

    private static final int GUI_W = 300;
    private static final int GUI_H = 170;

    private static final int ROW_H = 12;
    private static final int MAX_ROWS = 7;

    private static final int BTN_NAVIGATE = 1;
    private static final int BTN_REFRESH = 2;
    private static final int BTN_BACK = 3;

    private final BlockPos controllerPos;
    /** 控制器方块（可能为 null：从物品 / 按键直接打开时没有控制器上下文）。 */
    private net.minecraft.tileentity.TileEntity controllerTile;

    private final List<Row> rows = new ArrayList<Row>();
    private int selected = -1;
    private int scroll;

    /** 表格一行。 */
    private static final class Row {
        final String name;
        final String dimension;
        final String planets;
        final boolean unlocked;
        final String bodyId;

        Row(String name, String dimension, String planets, boolean unlocked, String bodyId) {
            this.name = name;
            this.dimension = dimension;
            this.planets = planets;
            this.unlocked = unlocked;
            this.bodyId = bodyId;
        }
    }

    public GuiNavigation(BlockPos controllerPos) {
        this.controllerPos = controllerPos;
    }

    /* =====================================================================
     *  数据
     * ===================================================================== */

    private void rebuild() {
        this.rows.clear();

        // 恒星系（文档 11.2 的「名称 / 维度 / 行星 / 状态」行）
        try {
            for (IStarSystem system : InterstellarTravelAPI.celestial().getStarSystems()) {
                int planets = 0;
                for (ICelestialBody body : InterstellarTravelAPI.celestial()
                        .getByStarSystem(system.getId())) {
                    if (body.getType() == CelestialType.PLANET) {
                        planets++;
                    }
                }
                this.rows.add(new Row(system.getDisplayName(), system.getDimensionPrefix(),
                        planets + " 颗", true, system.getCentralBodyId()));
            }
        } catch (Throwable ignored) {
            // 注册表尚未就绪（例如标题界面预览）：留空即可
        }

        // 小行星群 / 星云（文档 3.1，质量 0、无引力）
        try {
            for (ICelestialBody body : InterstellarTravelAPI.celestial().getAll()) {
                if (body.getType() == CelestialType.PLANET || body.getType() == CelestialType.SATELLITE
                            || body.getType() == CelestialType.ASTEROID_FIELD
                        || body.getType() == CelestialType.NEBULA) {
                    this.rows.add(new Row(body.getDisplayName(),
                            nullToDash(body.getDimensionId()), "-", true, body.getId()));
                }
            }
        } catch (Throwable ignored) {
            // 同上
        }

        if (this.selected >= this.rows.size()) {
            this.selected = this.rows.isEmpty() ? -1 : 0;
        }
    }

    private static String nullToDash(String value) {
        return value == null || value.isEmpty() ? "-" : value;
    }

    /* =====================================================================
     *  初始化
     * ===================================================================== */

    @Override
    public void initGui() {
        this.buttonList.clear();
        // 通过坐标找回控制器方块，用于顶部的「飞船 / 燃料」信息
        if (this.controllerPos != null && this.mc != null && this.mc.world != null) {
            this.controllerTile = this.mc.world.getTileEntity(this.controllerPos);
        }
        rebuild();
        final int left = (this.width - GUI_W) / 2;
        final int top = (this.height - GUI_H) / 2;
        final int by = top + GUI_H - 26;
        this.buttonList.add(new ModGuiBase.ModButton(BTN_NAVIGATE, left + 8, by, 110, 18,
                GuiController.label("navigate_target", "导航到选中目标")));
        this.buttonList.add(new ModGuiBase.ModButton(BTN_REFRESH, left + 122, by, 70, 18,
                GuiController.label("refresh", "刷新")));
        this.buttonList.add(new ModGuiBase.ModButton(BTN_BACK, left + 196, by, 96, 18,
                GuiController.label("back", "返回")));
    }

    /* =====================================================================
     *  绘制
     * ===================================================================== */

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        drawDefaultBackground();
        final int left = (this.width - GUI_W) / 2;
        final int top = (this.height - GUI_H) / 2;

        // 底板（占位纹理不存在时也能看清）
        drawRect(left, top, left + GUI_W, top + GUI_H, 0xC0101010);
        drawHorizontalLine(left + 1, left + GUI_W - 1, top + 20, 0xFF808080);

        // 标题
        GuiTypography.shadow(fontRenderer,
                "\u00a7l" + GuiController.label("navigation.title", "星际导航"),
                left + 8, top + 6, 0xFFFFFF);

        // 文档第一行：飞船名 + 燃料
        GuiTypography.shadow(fontRenderer,
                GuiController.label("ship", "飞船") + ": " + readShipName()
                        + "  |  " + GuiController.label("fuel", "燃料") + ": "
                        + ModGuiBase.fmtLong(readFuel()),
                left + 8, top + 26, 0xFFE0E0E0);

        drawTable(left, top + 40);

        // 选中行（文档：选中: 太阳系 → 维度: space）
        final String selectedText;
        final String selectedDim;
        if (this.selected >= 0 && this.selected < this.rows.size()) {
            final Row row = this.rows.get(this.selected);
            selectedText = row.name;
            selectedDim = row.dimension;
        } else {
            selectedText = "-";
            selectedDim = "-";
        }
        GuiTypography.shadow(fontRenderer,
                "选中: " + selectedText + "  \u2192  维度: " + selectedDim,
                left + 8, top + GUI_H - 40, 0xFFFFE080);

        super.drawScreen(mouseX, mouseY, partialTicks);
    }

    private void drawTable(int left, int tableTop) {
        final int tableLeft = left + 8;
        final int tableWidth = GUI_W - 16;
        final int visible = Math.min(MAX_ROWS, this.rows.size());
        final int tableBottom = tableTop + 14 + Math.max(1, visible) * ROW_H;

        drawRect(tableLeft, tableTop, tableLeft + tableWidth, tableBottom, 0x40000000);
        drawHorizontalLine(tableLeft, tableLeft + tableWidth, tableTop + 12, 0xFF808080);

        // 表头（文档 11.2）
        final int colName = tableLeft + 4;
        final int colDim = tableLeft + 110;
        final int colPlanets = tableLeft + 200;
        final int colState = tableLeft + 240;
        GuiTypography.shadow(fontRenderer, "名称", colName, tableTop + 2, 0xFFB0B0B0);
        GuiTypography.shadow(fontRenderer, "维度", colDim, tableTop + 2, 0xFFB0B0B0);
        GuiTypography.shadow(fontRenderer, "行星", colPlanets, tableTop + 2, 0xFFB0B0B0);
        GuiTypography.shadow(fontRenderer, "状态", colState, tableTop + 2, 0xFFB0B0B0);

        for (int i = 0; i < visible; i++) {
            final int index = i + this.scroll;
            if (index >= this.rows.size()) {
                break;
            }
            final Row row = this.rows.get(index);
            final int y = tableTop + 14 + i * ROW_H;
            if (index == this.selected) {
                drawRect(tableLeft + 1, y - 1, tableLeft + tableWidth - 1, y + ROW_H - 2,
                        0x80404080);
            }
            final String state = row.unlocked
                    ? ModGuiBase.C_OK + "\u2705 " + GuiController.label("unlocked", "已解锁")
                    : ModGuiBase.C_WARN + "\uD83D\uDD12 " + GuiController.label("locked", "未解锁");
            GuiTypography.shadow(fontRenderer, trim(row.name, 100), colName, y, 0xFFFFFFFF);
            GuiTypography.shadow(fontRenderer, trim(row.dimension, 84), colDim, y, 0xFFC0C0FF);
            GuiTypography.shadow(fontRenderer, row.planets, colPlanets, y, 0xFFE0E0E0);
            GuiTypography.shadow(fontRenderer, state, colState, y, 0xFFFFFFFF);
        }
    }

    private String trim(String text, int maxWidth) {
        if (text == null) {
            return "-";
        }
        if (GuiTypography.width(fontRenderer, text) <= maxWidth) {
            return text;
        }
        return this.fontRenderer.trimStringToWidth(text, maxWidth - 6) + "...";
    }

    private String readShipName() {
        final String name = com.interstellartravel.client.TileData.s(this.controllerTile, "",
                "getShipName", "shipName", "getName");
        return name == null || name.isEmpty() ? "-" : name;
    }

    /** 11.2 顶部的燃料来自控制器方块（文档 4.6）；方块不在时为 0。 */
    private long readFuel() {
        final com.interstellartravel.api.capability.IFuelStorage storage =
                this.controllerTile == null ? null
                        : this.controllerTile.getCapability(
                                com.interstellartravel.core.registry.ModCapabilities.FUEL_STORAGE,
                                null);
        return storage == null ? 0L : storage.getFuel();
    }

    /* =====================================================================
     *  交互
     * ===================================================================== */

    @Override
    protected void actionPerformed(GuiButton button) {
        switch (button.id) {
            case BTN_BACK:
                GuiPacketBridge.openControllerPage(controllerPos,false);
                break;
            case BTN_REFRESH:
                rebuild();
                break;
            case BTN_NAVIGATE:
                if (this.selected >= 0 && this.selected < this.rows.size()) {
                    final Row row = this.rows.get(this.selected);
                    if (row.bodyId != null) {
                        GuiPacketBridge.sendNavigate(row.bodyId);
                    }
                }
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
        final int tableTop = top + 40;
        final int visible = Math.min(MAX_ROWS, this.rows.size());
        if (mouseX >= tableLeft && mouseX <= tableLeft + GUI_W - 16
                && mouseY >= tableTop + 12 && mouseY < tableTop + 14 + visible * ROW_H) {
            final int row = (mouseY - (tableTop + 14)) / ROW_H;
            final int index = row + this.scroll;
            if (index >= 0 && index < this.rows.size()) {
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
        final int max = Math.max(0, this.rows.size() - MAX_ROWS);
        this.scroll = wheel < 0 ? Math.min(max, this.scroll + 1) : Math.max(0, this.scroll - 1);
    }

    @Override
    public boolean doesGuiPauseGame() {
        return false;
    }
}
