package com.interstellartravel.client.gui;

import java.text.DecimalFormat;

import com.interstellartravel.Tags;
import com.interstellartravel.math.Constants;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiTextField;
import net.minecraft.client.gui.inventory.GuiContainer;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.inventory.Container;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * 本模组所有 GUI 的公共基类（文档 11.1 ~ 11.9）。
 *
 * <p>集中处理三件事：</p>
 * <ol>
 *   <li><b>纹理常量</b>：每个 GUI 期望的 png 文件名都写成 {@code public static final String}
 *       常量，命名遵循文档的约定 {@code interstellar_travel:textures/gui/&lt;name&gt;.png}。
 *       纹理缺失时原版会画紫黑格，但不会崩溃。</li>
 *   <li><b>数字格式化</b>：速度 / 燃料 / 质量统一走 {@link DecimalFormat} 与 {@code String.format}，
 *       保证界面文字与文档 11.x 的稿子一致。</li>
 *   <li><b>控件</b>：{@link ModButton}（不随文字自动撑大，避免中文标签溢出）与
 *       {@link NumberField}（数字输入框，用于油门 / 硬度 / 亮度 / RF 消耗等）。</li>
 * </ol>
 *
 * <p>配色代码沿用文档稿子里的 {@code §6}（金色标签）、{@code §7}（灰色提示）、
 * {@code §a}（绿色成功）、{@code §c}（红色警告）。</p>
 */
@SideOnly(Side.CLIENT)
public class ModGuiBase extends GuiContainer {

    /* =====================================================================
     *  纹理常量（tools/TextureGenerator.java 生成的同名占位图）
     * ===================================================================== */

    /** 11.1 飞船控制器。 */
    public static final String TEX_CONTROLLER = "controller";
    /** 11.2 星际导航。 */
    public static final String TEX_NAVIGATION = "navigation";
    /** 11.3 航行路线。 */
    public static final String TEX_STAR_CHART_ROUTE = "star_chart_route";
    /** 11.4 霍尔推进器。 */
    public static final String TEX_HALL_THRUSTER = "hall_thruster";
    /** 9.13 火箭强化台。 */
    public static final String TEX_ROCKET_UPGRADE_STATION = "rocket_upgrade_station";
    /** 9.8 火箭组装器。 */
    public static final String TEX_ROCKET_ASSEMBLER = "rocket_assembler";
    /** 9.9 / 9.10 氧气机器。 */
    public static final String TEX_OXYGEN_MACHINE = "oxygen_machine";
    /** 9.11 空间站核心。 */
    public static final String TEX_SPACE_STATION_CORE = "space_station_core";
    /** 11.8 飞船呼叫器。 */
    public static final String TEX_SHIP_CALLER = "ship_caller";
    /** 11.5 自定义方块编辑器。 */
    public static final String TEX_CUSTOM_BLOCK_EDITOR = "custom_block_editor";
    /** 11.6 恒星系编辑器。 */
    public static final String TEX_STAR_SYSTEM_EDITOR = "star_system_editor";
    /** 11.7 / 13.3 三维星空地图。 */
    public static final String TEX_STAR_MAP = "star_map";
    /** 控制器设置页（按键 P，文档 4.12 / 15.11）。 */
    public static final String TEX_CONTROLLER_SETTINGS = "controller_settings";
    /** 通用底板。 */
    public static final String TEX_GENERIC = "generic";

    /** 13.3：星空地图背景使用末地传送门纹理。 */
    public static final ResourceLocation TEX_END_PORTAL =
            new ResourceLocation("textures/entity/end_portal.png");

    /* =====================================================================
     *  配色（文档稿子里的字体颜色代码）
     * ===================================================================== */

    /** 金色：字段标签。 */
    public static final String C_LABEL = "\u00a76";
    /** 灰色：提示。 */
    public static final String C_HINT = "\u00a77";
    /** 白色：数值。 */
    public static final String C_VALUE = "\u00a7f";
    /** 绿色：成功 / 已解锁。 */
    public static final String C_OK = "\u00a7a";
    /** 红色：警告 / 未解锁。 */
    public static final String C_WARN = "\u00a7c";
    /** 青色：强调。 */
    public static final String C_KEY = "\u00a7b";
    /** 加粗。 */
    public static final String C_BOLD = "\u00a7l";
    /** 重置。 */
    public static final String C_RESET = "\u00a7r";

    /* =====================================================================
     *  通用尺寸（原版底板 176×166；本模组的宽界面自行加大）
     * ===================================================================== */

    /** 玩家背包 3×9 的起始位置。 */
    public static final int PLAYER_INV_Y = 84;
    /** 快捷栏的起始位置。 */
    public static final int PLAYER_HOTBAR_Y = 142;

    /* =====================================================================
     *  构造
     * ===================================================================== */

    /** 用于宽界面（>176）的底板纹理名；为 {@code null} 表示不画底板。 */
    private final String backgroundTexture;

    public ModGuiBase(Container container) {
        this(container, TEX_GENERIC);
    }

    public ModGuiBase(Container container, String backgroundTexture) {
        super(container);
        this.backgroundTexture = backgroundTexture;
    }

    /* =====================================================================
     *  绘制
     * ===================================================================== */

    @Override
    protected void drawGuiContainerBackgroundLayer(float partialTicks, int mouseX, int mouseY) {
        if (backgroundTexture == null) {
            return;
        }
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
        this.mc.getTextureManager().bindTexture(tex(backgroundTexture));
        // 底板占位图是 176×166；宽界面按 tile 方式铺满，避免出现未绘制区域
        final int w = this.xSize;
        final int h = this.ySize;
        for (int dx = 0; dx < w; dx += 176) {
            for (int dy = 0; dy < h; dy += 166) {
                final int cw = Math.min(176, w - dx);
                final int ch = Math.min(166, h - dy);
                drawTexturedModalRect(this.guiLeft + dx, this.guiTop + dy, 0, 0, cw, ch);
            }
        }
    }

    /** 标题栏（文档稿子第一行）。 */
    protected void drawTitle(String title) {
        GuiTypography.shadow(fontRenderer, title, 8, 6, 0xFFFFFF);
        drawHorizontalLine(7, this.xSize - 8, 18, 0xFF404040);
    }

    /** 画一条水平分隔线（坐标为界面内相对坐标，内部已叠加 guiLeft/guiTop）。 */
    protected void separator(int y) {
        drawHorizontalLine(8, this.xSize - 8, y, 0xFF404040);
    }

    /**
     * 进度条（文档 11.1「████████░░ +65%」式的实心条）。
     *
     * @param x      左上角 X（GUI 坐标，不含 guiLeft）
     * @param y      左上角 Y（GUI 坐标，不含 guiTop）
     * @param width  总宽
     * @param height 高度
     * @param ratio  0~1 的填充比例，可为负（负值表示反向）
     */
    protected void drawBar(int x, int y, int width, int height, double ratio) {
        drawRect(this.guiLeft + x, this.guiTop + y,
                this.guiLeft + x + width, this.guiTop + y + height, 0xFF202020);
        final double clamped = ratio < 0.0D ? 0.0D : (ratio > 1.0D ? 1.0D : ratio);
        final int filled = (int) Math.round(width * clamped);
        if (filled > 0) {
            drawRect(this.guiLeft + x, this.guiTop + y,
                    this.guiLeft + x + filled, this.guiTop + y + height, 0xFF55CC55);
        }
        drawRect(this.guiLeft + x, this.guiTop + y,
                this.guiLeft + x + width, this.guiTop + y + 1, 0xFF000000);
        drawRect(this.guiLeft + x, this.guiTop + y + height - 1,
                this.guiLeft + x + width, this.guiTop + y + height, 0xFF000000);
    }

    /** 居中显示一行文字。 */
    protected void drawCentered(String text, int y) {
        GuiTypography.shadow(fontRenderer, text,
                this.xSize / 2 - GuiTypography.width(fontRenderer, text) / 2, y, 0xFFFFFF);
    }

    /** 带项目本地化前缀的画字。 */
    protected void draw(String text, int x, int y) {
        GuiTypography.shadow(fontRenderer, text, x, y, 0xFFFFFF);
    }

    /* =====================================================================
     *  工具
     * ===================================================================== */

    /** 生成 {@code interstellar_travel:textures/gui/<name>.png}。 */
    public static ResourceLocation tex(String name) {
        return new ResourceLocation(Tags.MODID, "textures/gui/" + name + ".png");
    }

    /** 由 id 取语言文件键（{@code gui.interstellar_travel.<key>}）。 */
    public static String lang(String key) {
        return "gui." + Tags.MODID + "." + key;
    }

    /* =====================================================================
     *  数字格式化（文档 11.x 的文字风格）
     * ===================================================================== */

    /** 坐标 / 速度：保留 1 位小数，例如 {@code 12.3}。 */
    public static String fmt1(double value) {
        return new DecimalFormat("#,##0.0").format(value);
    }

    /** 大数值：保留 2 位小数，例如 {@code 1.20}。 */
    public static String fmt2(double value) {
        return new DecimalFormat("#,##0.00").format(value);
    }

    /** 整数千分位，例如 {@code 5,000,000}。 */
    public static String fmtLong(long value) {
        return new DecimalFormat("#,##0").format(value);
    }

    /** 质量：吨 + 千分位，例如 {@code 5,000 t}。 */
    public static String fmtMass(double tonnes) {
        return new DecimalFormat("#,##0.######").format(tonnes) + " t";
    }

    /** 百分比：{@code +65%} / {@code -20%} / {@code 0%}。 */
    public static String fmtSignedPercent(double ratio) {
        return String.format("%+d%%", Math.round(ratio * 100.0D));
    }

    /** 百分比：{@code 78%}。 */
    public static String fmtPercent(double ratio) {
        return String.format("%d%%", Math.round(ratio * 100.0D));
    }

    /** 速度上限：无限制时返回「无」（文档 11.4「当前速度上限: 无」）。 */
    public static String fmtSpeedLimit(double limitAuPerSecond) {
        if (Double.isInfinite(limitAuPerSecond) || limitAuPerSecond <= 0.0D) {
            return "无";
        }
        return fmt1(limitAuPerSecond) + " Au/s";
    }

    /** 坐标三元组：{@code (1.2, 0.5, 3.8) Au}。 */
    public static String fmtPosition(double x, double y, double z) {
        return "(" + fmt1(x) + ", " + fmt1(y) + ", " + fmt1(z) + ") Au";
    }

    /** 进度条文字（跟文档一样用 █ / ░ 拼）。 */
    public static String barText(double ratio, int cells) {
        final int filled = (int) Math.round(cells * Math.max(0.0D, Math.min(1.0D, ratio)));
        final StringBuilder sb = new StringBuilder(cells);
        for (int i = 0; i < cells; i++) {
            sb.append(i < filled ? '\u2588' : '\u2591');
        }
        return sb.toString();
    }

    /** 把 0~1 的等级值转成罗马数字（用于耐高温 I / II / III，文档 10.11 ~ 10.16）。 */
    public static String romanLevel(int level) {
        switch (level) {
            case 1: return "I";
            case 2: return "II";
            case 3: return "III";
            case 4: return "IV";
            case 5: return "V";
            default: return level <= 0 ? "无" : String.valueOf(level);
        }
    }

    /** 断言 / 兜底：避免除零。 */
    public static double safeRatio(double value, double max) {
        if (max <= 0.0D) {
            return 0.0D;
        }
        return Math.max(0.0D, Math.min(1.0D, value / max));
    }

    /** 判定速度滑条的取值范围（文档 4.12 / 15.11）。 */
    public static int clampDetectionSpeed(int value) {
        return Math.max(Constants.shipDetectionMinRange,
                Math.min(Constants.shipDetectionMaxRange, value));
    }

    /* =====================================================================
     *  控件
     * ===================================================================== */

    /**
     * 固定尺寸的文字按钮。
     *
     * <p>原版 {@link GuiButton} 会根据文字宽度自动撑大按钮，中文标签会溢出底板，
     * 因此这里传空串给父类，再自己居中绘制文字。</p>
     */
    public static class ModButton extends GuiButton {

        /** 显示文字（可以是语言键，也可以是原文）。 */

        public ModButton(int buttonId, int x, int y, int width, int height, String label) {
            super(buttonId, x, y, width, height, "");
            this.displayString = label == null ? "" : label;
        }

        @Override
        public void drawButton(Minecraft mc, int mouseX, int mouseY, float partialTicks) {
            if (!this.visible) {
                return;
            }
            final FontRenderer fr = mc.fontRenderer;
            this.hovered = mouseX >= this.x && mouseY >= this.y
                    && mouseX < this.x + this.width && mouseY < this.y + this.height;
            final int state = !this.enabled ? 0 : (this.hovered ? 2 : 1);
            GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
            mc.getTextureManager().bindTexture(BUTTON_TEXTURES);
            drawTexturedModalRect(this.x, this.y, 0, 46 + state * 20, this.width / 2, this.height);
            drawTexturedModalRect(this.x + this.width / 2, this.y,
                    200 - this.width / 2, 46 + state * 20, this.width / 2, this.height);
            this.mouseDragged(mc, mouseX, mouseY);
            String caption = fr.trimStringToWidth(displayString, (int) ((width - 2) / GuiTypography.SCALE));
            GuiTypography.shadow(fr, caption, x + (width - GuiTypography.width(fr, caption)) / 2,
                    y + (height - 8) / 2, labelColor());
        }

        protected int labelColor() {
            return !enabled ? 0xA0A0A0 : hovered ? 0xFFFFA0 : 0xE0E0E0;
        }

        /** 供外部改文字（例如「已保存」提示）。 */
        public String getLabel() {
            return displayString;
        }
    }

    /**
     * 只接受合法数字的输入框（油门 / RF 消耗 / 硬度 / 亮度 / 坐标）。
     *
     * <p>{@code allowNegative} 与 {@code allowDecimal} 决定接受范围；
     * 输入非法字符时直接丢弃按键，不会污染内容。</p>
     */
    public static class NumberField extends GuiTextField {

        private final boolean allowNegative;
        private final boolean allowDecimal;
        /** 0 表示不限制长度。 */
        private int maxLength;

        public NumberField(int componentId, FontRenderer fontRenderer, int x, int y,
                           int width, int height, boolean allowNegative, boolean allowDecimal) {
            super(componentId, fontRenderer, x, y, width, height);
            this.allowNegative = allowNegative;
            this.allowDecimal = allowDecimal;
        }

        public NumberField maxLength(int length) {
            this.maxLength = length;
            return this;
        }

        @Override
        public void writeText(String text) {
            final StringBuilder filtered = new StringBuilder();
            for (int i = 0; i < text.length(); i++) {
                final char c = text.charAt(i);
                if (c >= '0' && c <= '9') {
                    filtered.append(c);
                } else if (c == '.' && this.allowDecimal) {
                    filtered.append(c);
                } else if (c == '-' && this.allowNegative
                        && filtered.length() == 0 && getText().isEmpty()) {
                    filtered.append(c);
                } else if (c == ',' && this.allowDecimal) {
                    // 允许用户输入千分位，落库时去掉
                    continue;
                }
            }
            super.writeText(filtered.toString());
            if (this.maxLength > 0 && getText().length() > this.maxLength) {
                setText(getText().substring(0, this.maxLength));
            }
        }

        /** 解析为 long；空串返回 {@code fallback}（文档 11.4「0 或留空表示无上限」）。 */
        public long getLong(long fallback) {
            final String text = getText().trim();
            if (text.isEmpty() || "-".equals(text)) {
                return fallback;
            }
            try {
                return Long.parseLong(text);
            } catch (NumberFormatException e) {
                return fallback;
            }
        }

        /** 解析为 double；空串或非法返回 {@code fallback}。 */
        public double getDouble(double fallback) {
            final String text = getText().trim();
            if (text.isEmpty() || "-".equals(text) || ".".equals(text)) {
                return fallback;
            }
            try {
                return Double.parseDouble(text);
            } catch (NumberFormatException e) {
                return fallback;
            }
        }

        /** 解析为 int。 */
        public int getInt(int fallback) {
            return (int) getLong(fallback);
        }

        /** 是否为空（用于「留空表示无上限」的展示）。 */
        public boolean isBlank() {
            return getText().trim().isEmpty();
        }
    }

    /* ------------------------------------------------------------------ */

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        this.drawDefaultBackground();
        super.drawScreen(mouseX, mouseY, partialTicks);
        this.renderHoveredToolTip(mouseX, mouseY);
    }
}
