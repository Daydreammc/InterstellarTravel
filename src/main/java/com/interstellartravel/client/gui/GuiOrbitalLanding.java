package com.interstellartravel.client.gui;

import com.interstellartravel.network.PacketHandler;
import com.interstellartravel.network.PacketLandingAction;
import com.interstellartravel.network.PacketLandingMenu;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.world.World;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import org.lwjglx.input.Keyboard;
import org.lwjglx.input.Mouse;
import java.io.IOException;

@SideOnly(Side.CLIENT)
public final class GuiOrbitalLanding extends GuiScreen {
    private static final int ROW = 19, LAND = 1;
    private static GuiOrbitalLanding active;
    private final World source;
    private PacketLandingMenu menu;
    private int left, right, top, bottom, rows, first, selected = -1;
    private GuiButton land, create, previous, next;
    private boolean waiting;

    private GuiOrbitalLanding(World source, PacketLandingMenu menu) {
        this.source = source;
        this.menu = menu;
    }

    public static void receive(PacketLandingMenu update) {
        Minecraft game = Minecraft.getMinecraft();
        if (update.closed) {
            if (active != null && active.menu.token == update.token) {
                boolean visible = game.currentScreen == active;
                active = null;
                if (visible) game.displayGuiScreen(null);
            }
            return;
        }
        if (game.player == null || game.world == null) return;
        if (active != null && active.source == game.world && game.currentScreen == active) {
            active.menu = update;
            active.first = 0;
            active.selected = -1;
            active.waiting = false;
            active.initGui();
        } else {
            active = new GuiOrbitalLanding(game.world, update);
            game.displayGuiScreen(active);
        }
    }

    public static boolean choosing(Minecraft game) {
        if (active != null && (game.player == null || game.world != active.source || game.player.isDead))
            active = null;
        return active != null;
    }

    public static void tick(Minecraft game) {
        if (choosing(game) && game.currentScreen == null) game.displayGuiScreen(active);
    }

    @Override public void initGui() {
        buttonList.clear();
        int w = Math.min(width - 12, 424);
        rows = Math.max(1, Math.min(PacketLandingMenu.MAX_ROWS, (height - 108) / ROW));
        int h = rows * ROW + 96;
        left = (width - w) / 2;
        right = left + w;
        top = (height - h) / 2;
        bottom = top + h;
        scroll(0);
        previous = button(PacketLandingAction.PREVIOUS, left + 90, top + 7, 20, "<");
        next = button(PacketLandingAction.NEXT, right - 119, top + 7, 20, ">");
        create = menu.fromShip ? null : button(PacketLandingAction.CREATE, right - 93, top + 7, 85, "创建空间站");
        int y = bottom - 26;
        button(PacketLandingAction.RETURN, left + 8, y, 79, menu.fromShip ? "返回发射飞船" : "返回发射星球");
        if (menu.original) button(PacketLandingAction.ORIGINAL, left + 90, y, 79, "返回原空间站");
        button(PacketLandingAction.REFRESH, right - 118, y, 46, "刷新");
        land = button(LAND, right - 69, y, 61, "着陆");
        enableButtons();
    }

    private GuiButton button(int id, int x, int y, int w, String text) {
        var button = new GuiButton(id, x, y, w, 18, text);
        buttonList.add(button);
        return button;
    }

    private void enableButtons() {
        for (GuiButton b : buttonList) b.enabled = !waiting;
        land.enabled = !waiting && selected >= 0 && selected < menu.rows.size();
        if (create != null) create.enabled = !waiting && menu.canCreate;
        previous.enabled = !waiting && menu.page > 0;
        next.enabled = !waiting && menu.page + 1 < menu.pages;
    }

    @Override protected void actionPerformed(GuiButton button) {
        if (waiting || !button.enabled) return;
        waiting = true;
        enableButtons();
        PacketHandler.sendToServer(new PacketLandingAction(menu.token, button == land ? selected : button.id));
    }

    @Override public boolean doesGuiPauseGame() { return false; }

    private void scroll(int delta) {
        first = Math.max(0, Math.min(first + delta, menu.rows.size() - rows));
    }

    private int rowAt(int x, int y) {
        int offset = y - (top + 44);
        if (x < left + 9 || x >= right - 14 || offset < 0 || offset >= rows * ROW) return -1;
        int row = first + offset / ROW;
        return row < menu.rows.size() ? row : -1;
    }

    @Override public void handleMouseInput() throws IOException {
        super.handleMouseInput();
        int delta = -Integer.signum(Mouse.getEventDWheel());
        if (waiting || delta == 0) return;
        if (delta < 0 && first == 0) actionPerformed(previous);
        else if (delta > 0 && first + rows >= menu.rows.size()) actionPerformed(next);
        else scroll(delta);
    }

    @Override protected void mouseClicked(int x, int y, int mouseButton) throws IOException {
        if (waiting) return;
        int index = rowAt(x, y);
        if (mouseButton == 0 && index >= 0) {
            selected = index;
            enableButtons();
            return;
        }
        super.mouseClicked(x, y, mouseButton);
    }

    @Override protected void keyTyped(char c, int key) {
        if (waiting) return;
        if (key == Keyboard.KEY_PRIOR || key == Keyboard.KEY_LEFT) actionPerformed(previous);
        if (key == Keyboard.KEY_NEXT || key == Keyboard.KEY_RIGHT) actionPerformed(next);
        if (key == Keyboard.KEY_RETURN || key == Keyboard.KEY_NUMPADENTER) actionPerformed(land);
        if (key == Keyboard.KEY_UP || key == Keyboard.KEY_DOWN) {
            if (menu.rows.isEmpty()) return;
            selected = Math.max(0, Math.min(menu.rows.size() - 1, selected + (key == Keyboard.KEY_UP ? -1 : 1)));
            first = Math.max(selected - rows + 1, Math.min(selected, first));
            enableButtons();
        }
        // GC holds the player in orbit until a destination is confirmed. Use the return button to leave.
    }

    @Override public void drawScreen(int x, int y, float partialTicks) {
        drawDefaultBackground();
        drawRect(left, top, right, bottom, 0xff101620);
        drawRect(left, top, right, top+2, 0xff5ed9db);
        drawString(fontRenderer, "选择着陆目标", left+10, top+12, 0xfff1fbff);
        drawCenteredString(fontRenderer, (menu.page+1) + " / " + menu.pages,
                (previous.x + previous.width + next.x) / 2, top+12, 0xfff1fbff);
        String title = (menu.fromShip ? "环绕星球  " : "发射星球  ") + menu.home;
        drawString(fontRenderer, fontRenderer.trimStringToWidth(title, right-left-122), left+10, top+30, 0xff8bced9);
        int count = menu.rows.size();
        String range = "本页 " + count + " 个目标";
        drawString(fontRenderer, range, right-10-fontRenderer.getStringWidth(range), top+30, 0xffafc5d5);
        int start = top + 44;
        drawRect(left+7, start-2, right-7, start+rows*ROW+1, 0xff060b12);
        int hover = rowAt(x, y);
        for (int i = first; i < Math.min(first + rows, count); i++) {
            int rowY = start + (i-first)*ROW;
            var row = menu.rows.get(i);
            boolean picked = i == selected;
            drawRect(left+9, rowY, right-14, rowY+ROW-1, picked ? 0xff17495c : hover == i ? 0xff243747 : 0xff151f2b);
            if (picked) drawRect(left+9, rowY, left+11, rowY+ROW-1, 0xff62e8eb);
            String label = (menu.page*PacketLandingMenu.MAX_ROWS+i+1) + "   " + row.name();
            drawString(fontRenderer, fontRenderer.trimStringToWidth(label, right-left-100), left+16, rowY+5, 0xffeff7fa);
            if (menu.planetFirst && i == 0)
                drawString(fontRenderer, "星球表面", right-62, rowY+5, 0xff8bced9);
            else drawString(fontRenderer, row.shared() ? "公开飞船" : "私有飞船", right-62, rowY+5,
                    row.shared() ? 0xff87dcb6 : 0xffefc77b);
        }
        if (count == 0) drawCenteredString(fontRenderer, "当前没有可着陆的目标", width/2, start + rows*ROW/2-4, 0xffadbed1);
        if (count > rows) {
            int size = Math.max(6, rows*ROW*rows/count);
            int pos = start + (rows*ROW-size)*first/(count-rows);
            drawRect(right-12, pos, right-9, pos+size, 0xff71c6d5);
        }
        String status = waiting ? "正在处理…" : !menu.notice.isEmpty() ? menu.notice
                : selected >= 0 ? "已选择  " + menu.rows.get(selected).name()
                : menu.original ? "可返回尚未安装控制器的原空间站" : "选择目标后点击着陆，滚轮或左右键翻页";
        drawString(fontRenderer, fontRenderer.trimStringToWidth(status, right-left-20), left+10, bottom-43,
                menu.notice.isEmpty() ? 0xffadc7d9 : 0xffffb071);
        super.drawScreen(x, y, partialTicks);
        if (create != null && create.isMouseOver()) drawHoveringText(menu.canCreate ? "按星系规则创建空间站并着陆" : menu.createHint, x, y);
        else if (hover >= 0 && fontRenderer.getStringWidth(menu.rows.get(hover).name()) > right-left-128)
            drawHoveringText(menu.rows.get(hover).name(), x, y);
    }
}
