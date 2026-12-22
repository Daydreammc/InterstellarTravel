package com.interstellartravel.inventory;

import com.cleanroommc.modularui.api.drawable.IKey;
import com.cleanroommc.modularui.screen.ModularPanel;
import com.cleanroommc.modularui.value.sync.IntSyncValue;
import com.cleanroommc.modularui.value.sync.PanelSyncManager;
import com.cleanroommc.modularui.widgets.TextWidget;
import com.cleanroommc.modularui.widgets.slot.ItemSlot;
import com.cleanroommc.modularui.widgets.slot.ModularSlot;
import com.cleanroommc.modularui.widgets.slot.SlotGroup;
import java.util.function.IntSupplier;
import net.minecraftforge.items.IItemHandler;

public final class MachineWidgets {
    public static final float TEXT_SCALE = 0.90F;

    private MachineWidgets() {}

    public static ModularPanel panel(String id, int width, int height, String title) {
        return ModularPanel.defaultPanel(id, width, height).bindPlayerInventory()
                .child(label(IKey.lang(title), 8, 6, width - 16));
    }

    public static TextWidget<?> label(IKey text, int x, int y, int width) {
        return new TextWidget<>(text).color(0x404040).shadow(false).scale(TEXT_SCALE).pos(x, y).size(width, 10);
    }

    public static ItemSlot slot(PanelSyncManager sync, IItemHandler inventory,
                                String name, int index, int x, int y, boolean acceptsInput) {
        if (acceptsInput) sync.registerSlotGroup(SlotGroup.singleton(name, SlotGroup.STORAGE_SLOT_PRIO));
        ModularSlot slot = new ModularSlot(inventory, index).canPut(acceptsInput);
        if (acceptsInput) slot.slotGroup(name);
        return new ItemSlot().slot(slot).pos(x, y);
    }

    public static com.cleanroommc.modularui.widget.Widget<?> gauge(IntSyncValue amount, int capacity,
            int x, int y, int width, int height, int color, boolean vertical) {
        var frame = new com.cleanroommc.modularui.drawable.Rectangle().color(0xff454545);
        var fill = new com.cleanroommc.modularui.drawable.Rectangle().color(color);
        com.cleanroommc.modularui.api.drawable.IDrawable bar = (ctx, left, top, w, h, theme) -> {
            frame.draw(ctx, left, top, w, h, theme);
            double fraction = Math.max(0, Math.min(1, amount.getIntValue() / (double) capacity));
            int filled = (int) Math.round((vertical ? h - 2 : w - 2) * fraction);
            if (filled == 0) return;
            if (vertical) fill.draw(ctx, left + 1, top + h - 1 - filled, w - 2, filled, theme);
            else fill.draw(ctx, left + 1, top + 1, filled, h - 2, theme);
        };
        return new com.cleanroommc.modularui.widget.Widget<>().background(bar).pos(x, y).size(width, height);
    }

    public static com.cleanroommc.modularui.widget.Widget<?> arrow(int x, int y, int width, int height) {
        var texture = com.cleanroommc.modularui.drawable.GuiTextures.PROGRESS_ARROW;
        var arrow = width == height ? texture.getSubArea(0, 0, 1, .5f) : texture.getSubArea(0, .05f, 1, .425f);
        return new com.cleanroommc.modularui.widget.Widget<>().background(arrow).pos(x, y).size(width, height);
    }

    public static IntSyncValue number(PanelSyncManager sync, String key, IntSupplier getter) {
        IntSyncValue value = new IntSyncValue(getter);
        sync.syncValue(key, 0, value);
        return value;
    }
}
