package com.interstellartravel.client.gui;

import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.renderer.GlStateManager;

/** Scale the glyphs only, keeping mouse targets and slot coordinates in native GUI units. */
final class GuiTypography {
    static final float SCALE = com.interstellartravel.inventory.MachineWidgets.TEXT_SCALE;

    private GuiTypography() {}

    static int width(FontRenderer font, String value) {
        return Math.round(font.getStringWidth(value) * SCALE);
    }

    static void shadow(FontRenderer font, String value, float x, float y, int color) {
        render(font, value, x, y, color, true);
    }

    static void draw(FontRenderer font, String value, float x, float y, int color) {
        render(font, value, x, y, color, false);
    }

    private static void render(FontRenderer font, String value, float x, float y, int color, boolean shadow) {
        GlStateManager.pushMatrix();
        try {
            GlStateManager.translate(x, y, 0);
            GlStateManager.scale(SCALE, SCALE, 1);
            font.drawString(value, 0, 0, color, shadow);
        } finally {
            GlStateManager.popMatrix();
        }
    }
}
