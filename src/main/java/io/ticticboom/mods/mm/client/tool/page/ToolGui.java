package io.ticticboom.mods.mm.client.tool.page;

import io.ticticboom.mods.mm.client.util.TextRenderUtil;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

/**
 * Colours and small drawing helpers the Structure Builder's pages share: a dark navy theme (after Ivy's builder) with
 * flat panels, teal buttons and light blue for what is selected.
 */
public final class ToolGui {
    /** The window behind everything. */
    public static final int WINDOW = 0xFF0D1218;
    public static final int WINDOW_BORDER = 0xFF2C3846;
    public static final int PANEL = 0xFF121922;
    public static final int PANEL_BORDER = 0xFF263240;
    public static final int TEXT = 0xE0E0E0;
    public static final int LABEL = 0x8A96A3;
    public static final int ADJUSTED = 0xFFD84D;
    public static final int GREEN = 0xFF55D76A;
    public static final int RED = 0xFFFF5555;
    /** Ivy's light blue, for what is selected or active. */
    public static final int ACCENT = 0xFF55CCFF;
    public static final int HOVER = 0x30FFFFFF;
    /** Text straight on the window (titles, headers). */
    public static final int TITLE = TEXT;
    public static final int DARK_GREEN = GREEN;
    public static final int ACCENT_ON_GREY = ACCENT;
    private static final int BUTTON = 0xFF1F3B48;
    private static final int BUTTON_HOVER = 0xFF2B5466;
    private static final int BUTTON_ACTIVE = 0xFF2E6478;
    private static final int BUTTON_BORDER = 0xFF33586A;
    private static final int SLOT = 0xFF18212C;
    private static final int SLOT_BORDER = 0xFF2E3B4A;

    private ToolGui() {
    }

    /** The whole window: dark fill with a one-pixel border. */
    public static void drawWindow(GuiGraphics gfx, int x, int y, int width, int height) {
        gfx.fill(x, y, x + width, y + height, WINDOW);
        drawOutline(gfx, x, y, width, height, WINDOW_BORDER);
    }

    /** A panel inside the window. */
    public static void drawPanel(GuiGraphics gfx, int x, int y, int width, int height) {
        gfx.fill(x, y, x + width, y + height, PANEL);
        drawOutline(gfx, x, y, width, height, PANEL_BORDER);
    }

    /** An 18px item slot's background, for slots placed at {@code x + 1, y + 1}. */
    public static void drawSlot(GuiGraphics gfx, int x, int y) {
        gfx.fill(x, y, x + 18, y + 18, SLOT);
        drawOutline(gfx, x, y, 18, 18, SLOT_BORDER);
    }

    /** A one-pixel frame, e.g. around the selected card. */
    public static void drawOutline(GuiGraphics gfx, int x, int y, int width, int height, int color) {
        gfx.fill(x, y, x + width, y + 1, color);
        gfx.fill(x, y + height - 1, x + width, y + height, color);
        gfx.fill(x, y, x + 1, y + height, color);
        gfx.fill(x + width - 1, y, x + width, y + height, color);
    }

    /** A flat 12px high teal button; lighter when hovered, light blue framed when {@code active}. */
    public static void drawButton(GuiGraphics gfx, Font font, int x, int y, int width, Component text, boolean hovered,
                                  boolean active) {
        drawButton(gfx, font, x, y, width, 12, text, hovered, active);
    }

    public static void drawButton(GuiGraphics gfx, Font font, int x, int y, int width, int height, Component text,
                                  boolean hovered, boolean active) {
        gfx.fill(x, y, x + width, y + height, active ? BUTTON_ACTIVE : hovered ? BUTTON_HOVER : BUTTON);
        drawOutline(gfx, x, y, width, height, active ? ACCENT : BUTTON_BORDER);
        int textWidth = Math.min(font.width(text), width - 4);
        TextRenderUtil.drawClipped(gfx, font, text, x + (width - textWidth) / 2, y + (height - 8) / 2, width - 4, TEXT);
    }

    public static boolean inside(double mouseX, double mouseY, int x, int y, int width, int height) {
        return mouseX >= x && mouseX < x + width && mouseY >= y && mouseY < y + height;
    }
}
