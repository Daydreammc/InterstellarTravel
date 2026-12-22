package com.interstellartravel.client.gui;

import com.interstellartravel.api.celestial.CelestialType;
import com.interstellartravel.network.PacketStarEditor;
import com.interstellartravel.network.PacketStarEditor.Request;
import com.interstellartravel.api.celestial.TerrainPreset;
import com.interstellartravel.config.Config;
import com.interstellartravel.core.celestial.CelestialRegistry;
import com.interstellartravel.core.celestial.StarSystemDraft;
import com.interstellartravel.core.celestial.StarSystemDraft.Body;
import com.interstellartravel.core.celestial.StarSystemStore;
import com.interstellartravel.network.ClientPackets;
import java.io.IOException;
import java.util.*;
import java.util.function.Consumer;
import java.util.function.DoubleConsumer;
import net.minecraft.client.gui.*;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import org.lwjglx.input.Keyboard;
import org.lwjglx.input.Mouse;

@SideOnly(Side.CLIENT)
public final class GuiStarSystemEditor extends GuiScreen {
    private static final int ROW = 20;
    private static final CelestialType[] GROUPS = {CelestialType.PLANET, CelestialType.ASTEROID_FIELD,
            CelestialType.NEBULA, CelestialType.STAR};
    private final GuiScreen parent;
    private StarSystemDraft draft = StarSystemDraft.create();
    private Body owner;
    private Body terrainTarget;
    private boolean pickingTerrain;
    private int editorPage, targetPage;
    private int group, page, pages, rows, left, top, span, bottom;
    private boolean listing, dirty;
    private List<PacketStarEditor.Row> systems = List.of();
    private long requestToken;
    private boolean pending;
    private Runnable clicked;
    private String message = "";
    private final List<Runnable> actions = new ArrayList<>();
    private final List<Runnable> captions = new ArrayList<>();
    private final List<Input> inputs = new ArrayList<>();
    private record Input(GuiTextField field, Consumer<String> setter) {}

    public GuiStarSystemEditor(GuiScreen parent) { this.parent = parent; }

    @Override public void initGui() {
        if (!Config.starSystemEditorEnabled) { mc.displayGuiScreen(parent); return; }
        // Preserve unfinished text across resize / GUI scale changes.
        List<String> text = inputs.stream().map(i -> i.field.getText()).toList();
        int oldRows = rows;
        commit();
        rebuild();
        if (oldRows == rows && inputs.size() == text.size()) {
            for (int i = 0; i < text.size(); i++) inputs.get(i).field.setText(text.get(i));
        }
    }

    private void caption(String text, int x, int y, int width, int color) {
        captions.add(() -> GuiTypography.shadow(fontRenderer, fontRenderer.trimStringToWidth(text,
                Math.max(0, (int)(width / GuiTypography.SCALE))), left+x, top+y, color));
    }

    private GuiButton button(String title, int x, int y, int width, Runnable action) {
        GuiButton b = new ModGuiBase.ModButton(actions.size(), left+x, top+y, width, 17, title);
        buttonList.add(b);
        actions.add(action);
        return b;
    }

    private void field(String title, int x, int y, int width, String text, Consumer<String> setter) {
        int label = title.isEmpty() ? 0 : GuiTypography.width(fontRenderer, title) + 5;
        if (label > 0) caption(title, x, y+4, label, 0xffa8c9dc);
        var box = new GuiTextField(inputs.size(), fontRenderer, left+x+label, top+y, width-label, 15);
        box.setMaxStringLength(Math.max(256, text == null ? 0 : text.length()));
        box.setText(text == null ? "" : text);
        box.setCursorPositionZero();
        inputs.add(new Input(box, setter));
    }

    private void number(String title, int x, int y, int width, double value, DoubleConsumer setter) {
        String raw = value == (long)value ? Long.toString((long)value) : Double.toString(value);
        field(title, x,y,width,raw, s -> {
            double n = Double.parseDouble(s);
            if (!Double.isFinite(n)) throw new NumberFormatException();
            setter.accept(n);
        });
    }

    private boolean commit() {
        for (Input input : inputs) {
            try {
                input.setter.accept(input.field.getText().trim());
            } catch (IllegalArgumentException bad) {
                inputs.forEach(i -> i.field.setFocused(i == input));
                message = bad instanceof NumberFormatException ? "请为选中项输入有效数字" : bad.getMessage();
                return false;
            }
        }
        return true;
    }

    private static String optional(String s) { return s.isEmpty() ? null : s; }
    private static String kind(CelestialType type) {
        return switch (type) {
            case STAR -> "恒星";
            case PLANET -> "行星";
            case SATELLITE -> "卫星";
            case ASTEROID_FIELD -> "小行星带";
            case NEBULA -> "星云";
        };
    }

    private void rebuild() {
        buttonList.clear(); actions.clear(); captions.clear(); inputs.clear();
        pages = 1;
        span = Math.min(width - 20, 426);
        left = (width - span) / 2;
        int h = Math.min(height - 6, 340);
        top = (height - h) / 2;
        bottom = h - 23;
        if (pickingTerrain) {
            terrainMenu();
            return;
        }
        String title = listing ? "选择恒星系" : owner == null ? "恒星系编辑器" : "编辑" + kind(owner.type) + " · " + owner.name;
        boolean canPick = !listing && (owner == null || owner.type.hasSurface());
        caption(title, 0, 9, span - (canPick ? 220 : 139), 0xffe9f5ff);
        if (canPick) button("星球预设", span-216, 4, 76, () -> {
            editorPage = page;
            pickingTerrain = true;
            terrainTarget = owner;
            targetPage = page = 0;
            rebuild();
        });
        button(listing ? "返回编辑" : "恒星系列表", span-136, 4, 76, () -> {
            if (listing) { back(); return; }
            listing = true;
            page = 0;
            if (mc.world == null) {
                systems = PacketStarEditor.catalogue();
                rebuild();
            } else request(Request.LIST,"");
        });
        button("新建", span-56, 4, 56, () -> replace(StarSystemDraft.create()));
        if (listing) {
            systemList();
            return;
        }
        if (owner == null) systemFields();
        else bodyFields(owner);

        int unit = (span-9)/4;
        if (owner == null || owner.type == CelestialType.PLANET || owner.type == CelestialType.STAR) {
            CelestialType type = owner == null ? GROUPS[group] :
                    owner.type == CelestialType.PLANET ? CelestialType.SATELLITE : CelestialType.PLANET;
            String parentId = owner == null ? draft.primary : owner.id;
            var list = type == CelestialType.STAR ? draft.bodies.stream().filter(b -> b.type == type).toList()
                    : draft.children(parentId, type);
            table(type, list, owner == null ? 90 : 111);
            if (type != CelestialType.STAR)
                button("添加" + kind(type), 0, bottom, unit, () -> {
                    if (draft.bodies.size() >= 512) { message = "天体数量已达上限"; return; }
                    draft.add(parentId, type, kind(type));
                    dirty = true; page = list.size() / rows; rebuild();
                });
        } else {
            field("阶段", 0, 111, span, owner.stage, s -> owner.stage = optional(s));
        }
        button("预览地图", unit+3, bottom, unit, this::preview);
        button("保存星系", 2*(unit+3), bottom, unit, this::save);
        button(owner == null ? "返回" : "上一级", 3*(unit+3), bottom, unit, this::back);
    }

    private void terrainMenu() {
        button("返回",span-56,4,56,this::back);
        if (terrainTarget == null) {
            caption("星球预设 · 选择天体",0,9,span-60,0xffe9f5ff);
            var targets = draft.bodies.stream().filter(b -> b.type.hasSurface()).toList();
            paginate(52,targets.size());
            caption("天体类型 / 名称",0,32,span-160,0xffa8c9dc);
            caption("当前预设",span-155,32,60,0xffa8c9dc);
            pager(28);
            for (int i=page*rows;i<Math.min(targets.size(),(page+1)*rows);i++) {
                Body b = targets.get(i);
                int y = 52 + (i%rows)*ROW;
                Body parentBody = draft.find(b.parent);
                String parentName = parentBody == null ? "" : "  /  " + parentBody.name;
                button("选择",span-58,y,58,() -> {
                    targetPage = page;
                    terrainTarget = b;
                    page = 0;
                    rebuild();
                });
                caption(kind(b.type) + " · " + b.name + parentName,0,y+4,span-160,0xffe9f5ff);
                caption(b.terrainPreset.label,span-155,y+4,90,0xff9debc0);
            }
            return;
        }
        Body b = terrainTarget;
        caption("星球预设 · " + kind(b.type) + " · " + b.name,0,9,span-60,0xffe9f5ff);
        caption("当前预设  " + (b.terrainPreset == TerrainPreset.DEFAULT ? "默认 · 沿用原模组" : b.terrainPreset.label + " · 手动覆盖"),0,32,span-100,0xff9debc0);
        TerrainPreset[] presets = TerrainPreset.values();
        paginate(51,presets.length);
        if (pages > 1) pager(28);
        for (int i=page*rows;i<Math.min(presets.length,(page+1)*rows);i++) {
            TerrainPreset preset = presets[i];
            int y = 51 + (i%rows)*ROW;
            button(preset.label,0,y,76,() -> {
                b.terrainPreset = preset;
                dirty = true;
                back();
                message = b.name + " · " + preset.label + "，保存星系后生效";
            }).enabled = b.terrainPreset != preset;
            caption(preset.description,84,y+4,span-85,0xffd1e1ee);
        }
        Integer dim = com.interstellartravel.world.gen.PlanetTerrain.dimension(b.id,b.type,b.dimension);
        caption(dim == null ? "尚未关联地表维度，预设可先保存" :
                "地表维度  " + dim + (dim == 0 ? "  主世界" : ""),0,bottom+5,span,0xffa8c9dc);
    }

    private void systemFields() {
        int half = (span-6)/2, third = (span-12)/3;
        field("名称", 0, 29, half, draft.name, s -> draft.name = s);
        field("维度前缀", half+6, 29, half, draft.prefix, s -> draft.prefix = optional(s));
        number("X (Au)", 0, 49, third, draft.x, v -> draft.x = v);
        number("Y", third+6, 49, third, draft.y, v -> draft.y = v);
        number("Z", 2*(third+6), 49, third, draft.z, v -> draft.z = v);
        number("边界 (Au)", 0, 69, half, draft.boundary, v -> draft.boundary = v);
        button("中心恒星 · " + draft.find(draft.primary).name, half+6, 68, half, () -> open(draft.find(draft.primary)));
    }

    private void bodyFields(Body b) {
        int half = (span-6)/2, third = (span-12)/3;
        field("名称", 0,29,half,b.name,s -> b.name = s);
        field("维度", half+6,29,half,b.dimension,s -> b.dimension = optional(s));
        if (b.type.usesRadialParkingOrbit()) {
            number("范围 (Au)", 0,49,half,b.extent,v -> b.extent = v);
            number("偏移 X", half+6,49,half,b.offsetX,v -> b.offsetX = v);
            number("偏移 Y", 0,69,half,b.offsetY,v -> b.offsetY = v);
            number("偏移 Z", half+6,69,half,b.offsetZ,v -> b.offsetZ = v);
        } else {
            number("质量",0,49,third,b.mass,v -> b.mass = v);
            number("半径 (au)",third+6,49,third,b.radius,v -> b.radius = v);
            number("气压",2*(third+6),49,third,b.pressure,v -> b.pressure = v);
            if (b.type.hasParent()) {
                number("轨道 (Au)",0,69,third,b.orbit,v -> b.orbit = v);
                number("焦距",third+6,69,third,b.focus,v -> b.focus = v);
                number("相位 (rad)",2*(third+6),69,third,b.phase,v -> b.phase = v);
            } else field("阶段",0,69,span,b.stage,s -> b.stage = optional(s));
        }
        int end = span;
        if (b.type.hasParent()) {
            end -= 50;
            button(b.direction > 0 ? "顺行" : "逆行",end+3,88,47,() -> { b.direction *= -1; dirty = true; rebuild(); });
            end -= 65;
            button(b.corrosive ? "有腐蚀" : "无腐蚀",end+3,88,62,() -> { b.corrosive = !b.corrosive; dirty = true; rebuild(); });
        }
        field("贴图",0,89,end,b.texture,s -> b.texture = optional(s));
    }

    private void paginate(int y, int count) {
        rows = Math.max(1, (bottom-16-y)/ROW);
        pages = Math.max(1, (count+rows-1)/rows);
        page = Math.clamp(page, 0, pages-1);
    }

    private void pager(int y) {
        button("<",span-91,y,20,() -> { page--; rebuild(); }).enabled = page > 0;
        caption((page+1)+"/"+pages,span-66,y+5,44,0xffe0e0e0);
        button(">",span-20,y,20,() -> { page++; rebuild(); }).enabled = page+1 < pages;
    }

    private void table(CelestialType type, List<Body> list, int y) {
        int start = y+34;
        paginate(start, list.size());
        String text = kind(type) + "列表 (" + list.size() + ")";
        if (owner == null) {
            button(text + "  >",0,y,112,() -> { group = (group+1)%GROUPS.length; page = 0; rebuild(); });
            caption("点击切换类型",118,y+5,span-213,0xff9db3c4);
        } else caption(text,0,y+5,span-96,0xffb4dcff);
        pager(y);
        int action = span-87, col = (action-9)/4, name = action-3*col-10;
        boolean radial = type.usesRadialParkingOrbit();
        String[] labels = radial ? new String[]{"名称","范围 Au","偏移 X","偏移 Z"}
                : new String[]{"名称","质量","半径 au",type == CelestialType.STAR ? "气压" : "轨道 Au"};
        int[] pos = {0, name+3, name+col+6, name+2*col+9};
        for (int i=0;i<4;i++) caption(labels[i],pos[i],y+21,i==0 ? name : col,0xffa8c9dc);
        caption("操作",action+3,y+21,80,0xffa8c9dc);
        if (list.isEmpty()) caption("暂无" + kind(type),0,start+4,span,0xff9db3c4);
        for (int i=page*rows; i<Math.min(list.size(), (page+1)*rows); i++) {
            Body b = list.get(i);
            int line = start + (i%rows)*ROW;
            field("",0,line,name,b.name,s -> b.name = s);
            if (radial) {
                number("",pos[1],line,col,b.extent,v -> b.extent = v);
                number("",pos[2],line,col,b.offsetX,v -> b.offsetX = v);
                number("",pos[3],line,col,b.offsetZ,v -> b.offsetZ = v);
            } else {
                number("",pos[1],line,col,b.mass,v -> b.mass = v);
                number("",pos[2],line,col,b.radius,v -> b.radius = v);
                if (type == CelestialType.STAR) number("",pos[3],line,col,b.pressure,v -> b.pressure = v);
                else number("",pos[3],line,col,b.orbit,v -> b.orbit = v);
            }
            button(type == CelestialType.PLANET ? "编辑卫星" : "详情",action+3,line-1,50,() -> open(b));
            if (!b.id.equals(draft.primary)) button("删除",action+56,line-1,31,() ->
                    confirm("删除 " + b.name + " 及其下属天体？", () -> { draft.remove(b); dirty = true; }));
        }
    }

    private void systemList() {
        paginate(52,systems.size());
        caption("恒星系名称 / 注册编号",0,33,span-93,0xffa8c9dc);
        pager(28);
        int nameWidth = Math.min(148,span/2);
        for (int i=page*rows;i<Math.min(systems.size(),(page+1)*rows);i++) {
            var system = systems.get(i);
            int y = 52 + (i%rows)*ROW;
            button(system.name(),0,y,nameWidth,() -> {
                if (mc.world != null) request(Request.OPEN,system.id());
                else replace(StarSystemDraft.from(CelestialRegistry.INSTANCE.getStarSystem(system.id())));
            }).enabled = !pending;
            int limit = system.deletable() ? span-74 : span;
            caption(system.id(),nameWidth+5,y+5,limit-nameWidth-6,0xffb4dcff);
            if (system.deletable()) button("删除恒星系",span-70,y,70,() ->
                    confirm("删除「" + system.name() + "」及全部下属天体？", () -> delete(system.id())))
                    .enabled = !pending;
        }
        button("返回编辑",span-88,bottom,88,this::back).enabled = !pending;
        if (pending) for (GuiButton button : buttonList) button.enabled = false;
    }

    private void request(int action, String id) {
        pending = true;
        message = "等待服务器响应…";
        if (action == Request.LIST) systems = List.of();
        requestToken = java.util.concurrent.ThreadLocalRandom.current().nextLong();
        ClientPackets.sendToServer(new Request(requestToken,action,id));
        rebuild();
    }

    public static void receive(PacketStarEditor response) {
        if (!(net.minecraft.client.Minecraft.getMinecraft().currentScreen instanceof GuiStarSystemEditor gui)
                || !gui.listing || !gui.pending || response.token != gui.requestToken) return;
        gui.pending = false;
        gui.message = response.error;
        if (!response.definition.isEmpty()) {
            gui.rebuild();
            gui.replace(StarSystemDraft.parse(response.definition));
            return;
        }
        gui.systems = response.rows;
        if (!response.deleted.isEmpty()) gui.afterDelete(response.deleted);
        gui.rebuild();
    }

    private void delete(String id) {
        if (mc.world != null) { request(Request.DELETE,id); return; }
        try {
            StarSystemStore.delete(id);
            systems = PacketStarEditor.catalogue();
            afterDelete(id);
        } catch (IllegalArgumentException invalid) {
            message = invalid.getMessage();
        } catch (IOException | RuntimeException failure) {
            message = "删除失败，请检查恒星系配置";
        }
    }

    private void afterDelete(String id) {
        if (draft.id.equals(id)) {
            draft = StarSystemDraft.create();
            owner = null;
            dirty = false;
            group = 0;
        }
        message = "已删除恒星系及下属天体，已保留配置备份";
    }

    private void open(Body body) { owner = body; page = 0; rebuild(); }

    private void replace(StarSystemDraft next) {
        Runnable task = () -> {
            draft = next; listing = dirty = false; group = page = 0; owner = null; message = "";
        };
        if (dirty) confirm("放弃当前未保存的修改？",task);
        else { task.run(); rebuild(); }
    }

    private void confirm(String question, Runnable accepted) {
        mc.displayGuiScreen(new GuiYesNo((yes,id) -> {
            if (yes) accepted.run();
            inputs.clear();
            mc.displayGuiScreen(this);
        }, question, "", 0));
    }

    private void back() {
        if (pickingTerrain) {
            if (owner == null && terrainTarget != null) {
                terrainTarget = null;
                page = targetPage;
            } else {
                pickingTerrain = false;
                terrainTarget = null;
                page = editorPage;
            }
            rebuild();
            return;
        }
        if (listing) { listing = pending = false; page = 0; message = ""; rebuild(); }
        else if (owner != null) open(owner.type == CelestialType.SATELLITE ? draft.find(owner.parent) : null);
        else if (!dirty) mc.displayGuiScreen(parent);
        else mc.displayGuiScreen(new GuiYesNo((yes,id) -> mc.displayGuiScreen(yes ? parent : this),
                "放弃未保存的修改并返回？", "", 0));
    }

    private void preview() {
        var view = draft.preview().stream().map(b -> new SpaceViewport.Body(b.getX(),b.getY(),b.getZ(),
                b.getRadius(),b.getTexture(),b.getId(),b.getDisplayName(),b.getType().name())).toList();
        mc.displayGuiScreen(GuiStarMap.preview(this, view, owner == null ? null : owner.id));
    }

    private void save() {
        draft.preview();
        if (mc.world == null) {
            try {
                StarSystemStore.save(draft);
                dirty = false;
                message = "已保存 " + draft.name;
            } catch (IOException e) { message = "写入配置失败：" + e.getMessage(); }
        } else {
            String json = draft.json();
            if (json.getBytes(java.nio.charset.StandardCharsets.UTF_8).length > 1000000)
                throw new IllegalArgumentException("星系数据过大");
            ClientPackets.sendToServer(new ClientPackets.CreateStarSystemPacket(json));
            message = "已提交，请查看服务器反馈";
        }
    }

    @Override public void drawScreen(int x, int y, float partial) {
        drawDefaultBackground();
        drawRect(left-7,top,left+span+7,top+bottom+23,0xf0121922);
        drawRect(left-7,top+24,left+span+7,top+25,0xff405567);
        for (Runnable caption : captions) caption.run();
        for (Input i : inputs) i.field.drawTextBox();
        String hint = message.isEmpty() ? (pickingTerrain ? "手动选择会覆盖原地形，仅影响该维度新区块" : listing ? "点击名称选择恒星系" :
                (dirty ? "* 未保存   " : "") + "点击数值编辑   滚轮翻页   Tab 切换") : message;
        GuiTypography.shadow(fontRenderer, fontRenderer.trimStringToWidth(hint,span),left,top+bottom-13,0xfff1ce83);
        super.drawScreen(x,y,partial);
    }

    @Override public void updateScreen() { for (Input input : inputs) input.field.updateCursorCounter(); }

    @Override protected void actionPerformed(GuiButton button) {
        // GuiScreen iterates buttonList until mouseClicked returns. Defer page changes until then.
        if (button.id >= 0 && button.id < actions.size()) clicked = actions.get(button.id);
    }

    private void perform(Runnable action) {
        if (!commit()) return;
        message = "";
        try { action.run(); }
        catch (RuntimeException invalid) {
            message = invalid.getMessage() == null ? "请检查输入内容" : invalid.getMessage();
        }
    }

    @Override protected void mouseClicked(int x, int y, int mouse) throws IOException {
        for (Input i : inputs) i.field.mouseClicked(x,y,mouse);
        clicked = null;
        super.mouseClicked(x,y,mouse);
        Runnable action = clicked;
        clicked = null;
        if (action != null) perform(action);
    }

    @Override public void handleMouseInput() throws IOException {
        super.handleMouseInput();
        int wheel = Mouse.getEventDWheel();
        if (wheel == 0 || pages <= 1 || !commit()) return;
        int next = Math.clamp(page-Integer.signum(wheel),0,pages-1);
        if (next != page) { page = next; rebuild(); }
    }

    @Override protected void keyTyped(char c, int key) {
        if (key == Keyboard.KEY_ESCAPE) {
            if (owner == null && !listing) back();
            else if (commit()) back();
            else {
                message = "数字无效，已恢复上次有效值";
                rebuild();
            }
            return;
        }
        if (inputs.isEmpty()) return;
        for (int n=0;n<inputs.size();n++) {
            GuiTextField f = inputs.get(n).field;
            if (!f.isFocused()) continue;
            if (key == Keyboard.KEY_TAB || key == Keyboard.KEY_RETURN) {
                if (commit()) {
                    f.setFocused(false);
                    if (key == Keyboard.KEY_TAB)
                        inputs.get(Math.floorMod(n+(isShiftKeyDown() ? -1 : 1),inputs.size())).field.setFocused(true);
                }
            } else {
                String before = f.getText();
                f.textboxKeyTyped(c,key);
                if (!f.getText().equals(before)) { dirty = true; message = ""; }
            }
            return;
        }
        if (key == Keyboard.KEY_TAB) inputs.get(0).field.setFocused(true);
    }
}
