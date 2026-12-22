package com.interstellartravel.client.gui;

import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.GuiTextField;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * 11.5 自定义方块编辑器 GUI（文档 9.12 / 11.5）。
 *
 * <pre>
 * ┌─────────────────────────────────────────────────────────────┐
 * │  §l自定义方块编辑器                                        │
 * ├─────────────────────────────────────────────────────────────┤
 * │  名称: [ 外星岩石          ]                               │
 * │  注册名: [ custom_block    ]                               │
 * │  硬度 (0.1-50): [ 2.0      ]                               │
 * │  亮度 (0-15): [ 0          ]                               │
 * │  材质: [ STONE ▼ ]                                         │
 * │  透明: [ 否 ▼ ]                                            │
 * │  ┌─────────────┐                                           │
 * │  │   预览      │  ← 点击切换纹理                          │
 * │  └─────────────┘                                           │
 * │  [✅ 创建方块]  [◀ 返回]                                    │
 * └─────────────────────────────────────────────────────────────┘
 * </pre>
 *
 * <p>「材质」下拉按文档给出的 {@code STONE} 起点，循环切换一组原版材质名；
 * 「透明」下拉在 是 / 否 之间切换；预览框点击即可切换纹理。</p>
 *
 * <p>创建时把整份定义发给服务端（{@code GuiPacketBridge.sendCreateCustomBlock}），
 * 由服务端真正注册方块（文档 9.12：注册名 {@code interstellar_travel:custom_*}）。</p>
 */
@SideOnly(Side.CLIENT)
public class GuiCustomBlockEditor extends GuiScreen {

    private static final int GUI_W = 240;
    private static final int GUI_H = 240;

    private static final int BTN_MATERIAL = 1;
    private static final int BTN_TRANSPARENT = 2;
    private static final int BTN_PREVIEW = 3;
    private static final int BTN_CREATE = 4;
    private static final int BTN_BACK = 5;

    /** 文档 11.5 的下拉候选（原版材质名）。 */
    private static final String[] MATERIALS = {
            "STONE", "WOOD", "METAL", "GLASS", "ROCK", "SAND", "CLOTH", "IRON"
    };

    /** 预览框可切换的纹理候选（文档 11.5「点击切换纹理」）。 */
    private static final String[] PREVIEW_TEXTURES = {
            "custom_default", "controller_block", "thruster_block", "space_station_core"
    };

    private final GuiScreen parent;

    private GuiTextField nameField;
    private GuiTextField registryField;
    private ModGuiBase.NumberField hardnessField;
    private ModGuiBase.NumberField luminanceField;

    private int materialIndex;
    private boolean transparent;
    private int previewIndex;
    private String message = "";

    public GuiCustomBlockEditor(GuiScreen parent) {
        this.parent = parent;
    }

    /* =====================================================================
     *  初始化
     * ===================================================================== */

    private int pageScroll;

    @Override
    public void handleMouseInput() throws java.io.IOException {
        super.handleMouseInput();
        int wheel=org.lwjglx.input.Mouse.getEventDWheel();
        if(wheel==0) return;
        int next=Math.max(0,Math.min(Math.max(0,GUI_H-height),pageScroll-Integer.signum(wheel)*20));
        int delta=pageScroll-next;
        if(delta==0) return;
        pageScroll=next;
        for(GuiButton button:buttonList) button.y+=delta;
        if (nameField!=null) nameField.y+=delta;
        if (registryField!=null) registryField.y+=delta;
        if (hardnessField!=null) hardnessField.y+=delta;
        if (luminanceField!=null) luminanceField.y+=delta;
    }

    @Override
    public void initGui() {
        if (!com.interstellartravel.config.Config.customBlockEditorEnabled) { mc.displayGuiScreen(parent); return; }
        pageScroll=Math.min(pageScroll,Math.max(0,GUI_H-height));
        this.buttonList.clear();
        final int left = (this.width - GUI_W) / 2;
        final int top = (Math.max(0,this.height-GUI_H)/2-pageScroll);

        // 名称 / 注册名允许任意字符，因此使用原版 GuiTextField
        this.nameField = new GuiTextField(0, this.fontRenderer, left + 70, top + 28, 150, 16);
        this.registryField = new GuiTextField(1, this.fontRenderer, left + 70, top + 48, 150, 16);
        this.hardnessField = new ModGuiBase.NumberField(2, this.fontRenderer,
                left + 96, top + 68, 60, 16, false, true);
        this.luminanceField = new ModGuiBase.NumberField(3, this.fontRenderer,
                left + 96, top + 88, 60, 16, false, false);

        this.nameField.setText("外星岩石");
        this.registryField.setText("custom_block");
        this.hardnessField.setText("2.0");
        this.luminanceField.setText("0");
        this.hardnessField.setMaxStringLength(6);
        this.luminanceField.setMaxStringLength(2);

        this.buttonList.add(new ModGuiBase.ModButton(BTN_MATERIAL, left + 70, top + 108,
                150, 16, materialText()));
        this.buttonList.add(new ModGuiBase.ModButton(BTN_TRANSPARENT, left + 70, top + 128,
                150, 16, transparentText()));
        this.buttonList.add(new ModGuiBase.ModButton(BTN_PREVIEW, left + 70, top + 155,
                144, 18, "切换预览"));
        this.buttonList.add(new ModGuiBase.ModButton(BTN_CREATE, left + 8, top + GUI_H - 26,
                110, 18, "\u2705 " + GuiController.label("editor.create", "创建方块")));
        this.buttonList.add(new ModGuiBase.ModButton(BTN_BACK, left + 124, top + GUI_H - 26,
                108, 18, "\u25c0 " + GuiController.label("back", "返回")));
    }

    private String materialText() {
        return MATERIALS[this.materialIndex] + " \u25bc";
    }

    private String transparentText() {
        return (this.transparent ? GuiController.label("yes", "是")
                : GuiController.label("no", "否")) + " \u25bc";
    }

    /* =====================================================================
     *  绘制
     * ===================================================================== */

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        drawDefaultBackground();
        final int left = (this.width - GUI_W) / 2;
        final int top = (Math.max(0,this.height-GUI_H)/2-pageScroll);
        drawRect(left, top, left + GUI_W, top + GUI_H, 0xC0101010);
        drawHorizontalLine(left + 1, left + GUI_W - 1, top + 20, 0xFF808080);

        GuiTypography.shadow(fontRenderer,
                GuiController.label("custom_block.title", "自定义方块编辑器"),
                left + 8, top + 6, 0xFFFFFF);

        // 文档 11.5 的六行字段
        label("名称", left + 8, top + 32);
        label("\u6ce8\u518c\u540d", left + 8, top + 52);
        label("硬度 (0.1-50)", left + 8, top + 72);
        label("亮度 (0-15)", left + 8, top + 92);
        label("材质", left + 8, top + 112);
        label("透明", left + 8, top + 132);

        this.nameField.drawTextBox();
        this.registryField.drawTextBox();
        this.hardnessField.drawTextBox();
        this.luminanceField.drawTextBox();

        // 预览框（文档 11.5 的方框）
        final int previewLeft = left + 8;
        final int previewTop = top + 148;
        drawRect(previewLeft, previewTop, previewLeft + 48, previewTop + 32, 0xFF303030);
        // 用颜色块表示纹理（不加载真实 png，避免缺图崩溃）
        mc.getTextureManager().bindTexture(new net.minecraft.util.ResourceLocation(
                "interstellar_travel:textures/blocks/"+PREVIEW_TEXTURES[previewIndex]+".png"));
        net.minecraft.client.renderer.GlStateManager.color(1,1,1,1);
        drawModalRectWithCustomSizedTexture(previewLeft+9,previewTop+1,0,0,30,30,30,30);
        drawRect(previewLeft, previewTop, previewLeft + 48, previewTop + 1, 0xFF808080);
        drawRect(previewLeft, previewTop + 31, previewLeft + 48, previewTop + 32, 0xFF808080);

        GuiTypography.shadow(fontRenderer, ModGuiBase.C_HINT
                + GuiController.label("editor.preview_hint", "点击切换纹理"),
                left + 8, top + 185, 0xFFFFFF);

        if (!this.message.isEmpty()) {
            GuiTypography.shadow(fontRenderer, ModGuiBase.C_OK + this.message,
                    left + 8, top + GUI_H - 38, 0xFFFFFF);
        }

        super.drawScreen(mouseX, mouseY, partialTicks);
    }

    private void label(String text, int x, int y) {
        GuiTypography.shadow(fontRenderer, ModGuiBase.C_LABEL + text + ":",
                x, y, 0xFFFFFF);
    }

    private int previewColor() {
        switch (this.previewIndex) {
            case 1: return 0xFF3B4A6B;
            case 2: return 0xFF8A8F98;
            case 3: return 0xFF2F2F3A;
            default: return 0xFF707070;
        }
    }

    /* =====================================================================
     *  交互
     * ===================================================================== */

    @Override
    protected void actionPerformed(GuiButton button) {
        switch (button.id) {
            case BTN_MATERIAL:
                this.materialIndex = (this.materialIndex + 1) % MATERIALS.length;
                button.displayString = materialText();
                break;
            case BTN_TRANSPARENT:
                this.transparent = !this.transparent;
                button.displayString = transparentText();
                break;
            case BTN_PREVIEW:
                this.previewIndex = (this.previewIndex + 1) % PREVIEW_TEXTURES.length;
                break;
            case BTN_CREATE:
                create();
                break;
            case BTN_BACK:
                this.mc.displayGuiScreen(this.parent);
                break;
            default:
                break;
        }
    }

    private void create() {
        final String name = this.nameField.getText().trim();
        String registry = this.registryField.getText().trim();
        if (name.isEmpty()) {
            this.message = ModGuiBase.C_WARN + GuiController.label("editor.need_name",
                    "请填写名称");
            return;
        }
        if (registry.isEmpty()) {
            registry = "custom_block";
        }
        // 文档 9.12：注册名形如 interstellar_travel:custom_*
        registry = registry.toLowerCase(java.util.Locale.ROOT)
                .replaceAll("[^a-z0-9_]", "_");
        if (!registry.startsWith("custom_")) {
            registry = "custom_" + registry;
        }

        double hardness = this.hardnessField.getDouble(2.0D);
        hardness = Math.max(0.1D, Math.min(50.0D, hardness));
        int luminance = Math.max(0, Math.min(15, this.luminanceField.getInt(0)));

        if (mc.player==null) {
            com.interstellartravel.core.registry.ModBlocks.saveCustomBlockDefinition(registry,name,hardness,luminance,
                    MATERIALS[this.materialIndex],transparent,PREVIEW_TEXTURES[previewIndex]);
            message="已保存，重启后加载";
            return;
        }
        GuiPacketBridge.sendCreateCustomBlock(name, registry, hardness, luminance,
                MATERIALS[this.materialIndex], this.transparent,
                PREVIEW_TEXTURES[this.previewIndex]);
        this.message = "已发送创建请求: " + registry;
    }

    /* ------------------------------------------------------------------ */

    @Override
    public void updateScreen() {
        super.updateScreen();
        this.nameField.updateCursorCounter();
        this.registryField.updateCursorCounter();
        this.hardnessField.updateCursorCounter();
        this.luminanceField.updateCursorCounter();
    }

    @Override
    protected void mouseClicked(int mouseX, int mouseY, int mouseButton)
            throws java.io.IOException {
        super.mouseClicked(mouseX, mouseY, mouseButton);
        this.nameField.mouseClicked(mouseX, mouseY, mouseButton);
        this.registryField.mouseClicked(mouseX, mouseY, mouseButton);
        this.hardnessField.mouseClicked(mouseX, mouseY, mouseButton);
        this.luminanceField.mouseClicked(mouseX, mouseY, mouseButton);
    }

    @Override
    protected void keyTyped(char typedChar, int keyCode) throws java.io.IOException {
        if (this.nameField.isFocused() || this.registryField.isFocused()
                || this.hardnessField.isFocused() || this.luminanceField.isFocused()) {
            if (keyCode == org.lwjglx.input.Keyboard.KEY_ESCAPE) {
                super.keyTyped(typedChar, keyCode);
                return;
            }
            if (this.nameField.isFocused()) {
                this.nameField.textboxKeyTyped(typedChar, keyCode);
            } else if (this.registryField.isFocused()) {
                this.registryField.textboxKeyTyped(typedChar, keyCode);
            } else if (this.hardnessField.isFocused()) {
                this.hardnessField.textboxKeyTyped(typedChar, keyCode);
            } else {
                this.luminanceField.textboxKeyTyped(typedChar, keyCode);
            }
            return;
        }
        super.keyTyped(typedChar, keyCode);
    }
}
