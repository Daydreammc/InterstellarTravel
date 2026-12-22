package com.interstellartravel.client.gui;

import com.interstellartravel.client.handler.KeyInputHandler;
import com.interstellartravel.network.ClientPackets;
import com.interstellartravel.network.PacketCelestialSync.ClientCelestialCache;
import java.io.IOException;
import java.util.*;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import org.lwjgl.glfw.GLFW;
import org.lwjglx.input.Keyboard;
import org.lwjglx.input.Mouse;

@SideOnly(Side.CLIENT)
public final class GuiStarMap extends GuiScreen {
    public static final int MODE_OBSERVE = 0, MODE_EDITOR = 1;
    private final GuiScreen parent;
    private final int mode;
    private BlockPos controller;
    private String selected;
    private List<SpaceViewport.Body> draft;
    private List<SpaceViewport.Body> bodies = List.of();
    private List<SpaceViewport.Disc> discs = List.of();
    private final StarMapCamera camera = new StarMapCamera();
    private boolean initialized, capture;
    private long captureWindow, lastFrame;
    private final double[] cursorX = new double[1], cursorY = new double[1];
    private double previousX, previousY;
    private int left, top, w, h, mapY, mapH;
    private GuiButton start, prev, next;

    public GuiStarMap(GuiScreen parent, int mode) {
        this.parent = parent;
        this.mode = mode;
    }

    public static GuiStarMap navigation(BlockPos controller) {
        GuiStarMap map = new GuiStarMap(null, MODE_OBSERVE);
        map.controller = controller;
        return map;
    }

    static GuiStarMap preview(GuiStarSystemEditor editor, List<SpaceViewport.Body> draft, String focus) {
        GuiStarMap map = new GuiStarMap(editor, MODE_EDITOR);
        map.draft = List.copyOf(draft);
        map.selected = focus;
        return map;
    }

    @Override public void initGui() {
        buttonList.clear();
        w = Math.min(640,width-8);
        h = Math.min(410,height-8);
        left = (width-w)/2;
        top = (height-h)/2;
        mapY = top+23;
        mapH = h-88;
        int y = top+h-22;
        buttonList.add(new ModGuiBase.ModButton(1,left+5,y,66,18,"重置视角"));
        buttonList.add(new ModGuiBase.ModButton(2,left+75,y,50,18,"返回"));
        prev = new ModGuiBase.ModButton(3,left+129,y,30,18,"<");
        next = new ModGuiBase.ModButton(4,left+163,y,30,18,">");
        buttonList.add(prev);
        buttonList.add(next);
        start = new ModGuiBase.ModButton(5,left+w-104,y,99,18,controller == null ? "定位所选" : "开始导航");
        buttonList.add(start);
        initialized = false;
    }

    private List<SpaceViewport.Body> targets() {
        return bodies.stream().filter(SpaceViewport.Body::target)
                .sorted(Comparator.comparing(SpaceViewport.Body::id)).toList();
    }

    private SpaceViewport.Body selectedBody() {
        if (selected == null) return null;
        for (var b : bodies) if (selected.equals(b.id())) return b;
        return null;
    }

    private void cycle(int step) {
        var choices = targets();
        if (choices.isEmpty()) return;
        int index = step > 0 ? 0 : choices.size()-1;
        for (int i=0; i<choices.size(); i++) if (choices.get(i).id().equals(selected)) {
            index = Math.floorMod(i+step,choices.size());
            break;
        }
        var b = choices.get(index);
        selected = b.id();
        camera.focus(b);
    }

    private static int key(long window, int code) {
        return KeyInputHandler.keyDown(window,code) ? 1 : 0;
    }

    private void updateCamera() {
        long window = KeyInputHandler.inputWindow();
        if (window == 0L || GLFW.glfwGetWindowAttrib(window, GLFW.GLFW_FOCUSED) != GLFW.GLFW_TRUE) {
            releaseCursor(window);
            lastFrame = 0;
            return;
        }
        boolean alt = key(window,GLFW.GLFW_KEY_LEFT_ALT) + key(window,GLFW.GLFW_KEY_RIGHT_ALT) != 0;
        if (alt) releaseCursor(window);
        boolean entering = !alt && (!capture || captureWindow != window);
        if (entering) {
            GLFW.glfwSetInputMode(window,GLFW.GLFW_CURSOR,GLFW.GLFW_CURSOR_DISABLED);
            capture = true;
            captureWindow = window;
        }
        long now = System.nanoTime();
        double seconds = lastFrame == 0 ? 0 : Math.min(.1,(now-lastFrame)/1e9);
        lastFrame = now;
        if (capture) {
            GLFW.glfwGetCursorPos(window,cursorX,cursorY);
            if (!entering) camera.rotate(cursorX[0]-previousX,cursorY[0]-previousY);
            previousX = cursorX[0];
            previousY = cursorY[0];
        }
        boolean ctrl = key(window,GLFW.GLFW_KEY_LEFT_CONTROL) + key(window,GLFW.GLFW_KEY_RIGHT_CONTROL) != 0;
        camera.move(seconds,ctrl,key(window,GLFW.GLFW_KEY_W)-key(window,GLFW.GLFW_KEY_S),
                key(window,GLFW.GLFW_KEY_D)-key(window,GLFW.GLFW_KEY_A),
                key(window,GLFW.GLFW_KEY_SPACE)-Math.max(key(window,GLFW.GLFW_KEY_LEFT_SHIFT),
                        key(window,GLFW.GLFW_KEY_RIGHT_SHIFT)));
    }

    private void releaseCursor(long window) {
        if (capture && window != 0L && window == captureWindow)
            GLFW.glfwSetInputMode(window,GLFW.GLFW_CURSOR,GLFW.GLFW_CURSOR_NORMAL);
        capture = false;
        captureWindow = 0;
    }

    @Override public void onGuiClosed() {
        releaseCursor(KeyInputHandler.inputWindow());
        lastFrame = 0;
        super.onGuiClosed();
    }

    private static String coords(Vec3d point) {
        return String.format(Locale.ROOT,"X %.6g   Y %.6g   Z %.6g  Au",point.x,point.y,point.z);
    }

    private void text(String s,int x,int y,int room,int color) {
        GuiTypography.shadow(fontRenderer,fontRenderer.trimStringToWidth(s,
                (int)(room/GuiTypography.SCALE)),x,y,color);
    }

    @Override public void drawScreen(int mouseX,int mouseY,float partial) {
        drawDefaultBackground();
        drawRect(left,top,left+w,top+h,0xff101924);
        bodies = draft == null ? SpaceViewport.bodies() : draft;
        var target = selectedBody();
        if (!initialized && !bodies.isEmpty()) {
            camera.frame(bodies,w-8,mapH,mc.gameSettings.fovSetting);
            if (target != null) camera.focus(target);
            initialized = true;
        }
        updateCamera();
        int count = (int)bodies.stream().filter(SpaceViewport.Body::target).count();
        String title = controller != null ? "星际导航" : mode == MODE_EDITOR ? "星系预览" : "星际地图";
        text(title+"   行星与卫星 "+count, left+6,top+7,w-130,0xffcde9ff);
        text("按住 Alt 操作鼠标",left+w-114,top+7,108,0xff9edbb7);
        discs = SpaceViewport.draw(mc,left+4,mapY,w-8,mapH,camera.view(),bodies);
        int px = capture ? left+w/2 : mouseX, py = capture ? mapY+mapH/2 : mouseY;
        var hover = pick(px,py);
        drawLabels(hover);
        if (capture) {
            drawRect(px-3,py,px+4,py+1,0xaac0eafa);
            drawRect(px,py-3,px+1,py+4,0xaac0eafa);
        }
        int info = mapY+mapH+4;
        text("相机  "+coords(camera.position),left+6,info,w-12,0xffd2e1ee);
        var subject = hover != null ? hover : target;
        var frame = mc.world == null ? null : ClientCelestialCache.INSTANCE.stationFrame(mc.world);
        if (subject != null) {
            text(subject.name(),left+6,info+12,74,0xffffd884);
            text(coords(StarMapCamera.point(subject)),left+84,info+12,w-90,0xffffd884);
        } else if (com.interstellartravel.config.Config.renderShipPosition
                && frame != null && frame.shipId() != null && draft == null) {
            text("飞船  "+coords(frame.observer()),left+6,info+12,w-12,0xff9edbb7);
        } else {
            text(bodies.isEmpty() ? "暂无天体数据" : "按住 Alt 点击天体，或用 < > 逐颗定位",left+6,info+12,w-12,0xff9edbb7);
        }
        text("WASD 移动   空格 / Shift 升降   Ctrl 原速   滚轮调速",left+6,info+24,w-12,0xffa7bdd0);
        prev.enabled = next.enabled = count > 0;
        start.enabled = target != null && (controller == null || target.target());
        if (controller != null) start.displayString = target == null ? "开始导航" : "导航至 " + target.name();
        if (capture) for (GuiButton b : buttonList) b.drawButton(mc,-1,-1,partial);
        else super.drawScreen(mouseX,mouseY,partial);
    }

    private void drawLabels(SpaceViewport.Body hover) {
        List<SpaceViewport.Disc> order = new ArrayList<>(discs);
        order.sort(Comparator.comparingInt(d -> d.body() == hover ? 0 :
                d.body().id().equals(selected) ? 1 : d.body().target() ? 2 : 3));
        List<int[]> labels = new ArrayList<>();
        // Keep even distant, sub-pixel planets visible beside the text labels.
        for (var d : order) {
            if (!inMap(d.x(),d.y()) || !d.body().target()) continue;
            boolean active = d.body() == hover || d.body().id().equals(selected);
            if (d.radius() <= 3 && d.x() >= left+6 && d.x() < left+w-6
                    && d.y() >= mapY+2 && d.y() < mapY+mapH-2) {
                int color = active ? 0xffffda73 : "SATELLITE".equals(d.body().type()) ? 0xffc9d0de : 0xff72cbff;
                drawRect(d.x()-2,d.y()-1,d.x()+3,d.y()+2,color);
                drawRect(d.x()-1,d.y()-2,d.x()+2,d.y()+3,color);
            }
            labels.add(new int[]{d.x()-3,d.y()-4,d.x()+4});
        }
        for (var d : order) {
            var b = d.body();
            if (!inMap(d.x(),d.y()) || b.name() == null || b.name().isBlank()) continue;
            boolean active = b == hover || b.id().equals(selected);
            int color = active ? 0xffffda73 : b.target() ? 0xff9fdcff : 0xffe6edf5;
            int size = Math.min(88,GuiTypography.width(fontRenderer,b.name())+4);
            int dx = Math.min(d.radius()+4,26);
            int x = d.x()+dx+size <= left+w-5 ? d.x()+dx : d.x()-dx-size;
            if (x < left+5) continue;
            for (int offset : new int[]{-4,-15,7,-26,18}) {
                int y = d.y()+offset;
                if (y < mapY+1 || y+10 > mapY+mapH) continue;
                boolean overlaps = false;
                for (int[] label : labels) if (x < label[2] && x+size > label[0] && Math.abs(y-label[1]) < 11) {
                    overlaps = true; break;
                }
                if (overlaps) continue;
                labels.add(new int[]{x,y,x+size});
                drawRect(x,y-1,x+size,y+9,0xa0040a12);
                text(b.name(),x+2,y,size-4,color);
                break;
            }
        }
    }

    private boolean inMap(int x, int y) {
        return x >= left+4 && x < left+w-4 && y >= mapY && y < mapY+mapH;
    }

    private SpaceViewport.Body pick(int x,int y) {
        if (!inMap(x,y)) return null;
        SpaceViewport.Body hit = null;
        double best = Double.POSITIVE_INFINITY;
        for (var d : discs) {
            if (controller != null && !d.body().target()) continue;
            double distance = Math.hypot(x-d.x(),y-d.y());
            if (distance <= Math.max(5,d.radius()) && distance <= best) {
                best = distance; hit = d.body();
            }
        }
        return hit;
    }

    @Override protected void mouseClicked(int x,int y,int button) throws IOException {
        if (capture) return;
        if (button == 0 && inMap(x,y)) {
            var b = pick(x,y);
            if (b != null) selected = b.id();
            return;
        }
        super.mouseClicked(x,y,button);
    }

    @Override public void handleMouseInput() throws IOException {
        super.handleMouseInput();
        int wheel = Mouse.getEventDWheel();
        if (wheel != 0) camera.zoom = Math.clamp(camera.zoom * (wheel > 0 ? 1.15 : 1/1.15),.05,20);
    }

    private void back() {
        if (controller != null) GuiPacketBridge.openControllerPage(controller,false);
        else mc.displayGuiScreen(parent);
    }

    @Override protected void keyTyped(char c,int key) throws IOException {
        if (key == Keyboard.KEY_ESCAPE) back();
        else super.keyTyped(c,key);
    }

    @Override protected void actionPerformed(GuiButton button) {
        switch (button.id) {
            case 1 -> { initialized = false; selected = null; }
            case 2 -> back();
            case 3 -> cycle(-1);
            case 4 -> cycle(1);
            case 5 -> {
                var target = selectedBody();
                if (target == null) return;
                if (controller == null) camera.focus(target);
                else if (target.target()) {
                    KeyInputHandler.sendToServer(new ClientPackets.NavigatePacket(selected,controller));
                    back();
                }
            }
        }
    }

    @Override public boolean doesGuiPauseGame() { return false; }
}
