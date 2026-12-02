package io.ticticboom.mods.mm.client.tool.page;

import net.minecraft.client.renderer.Rect2i;

/**
 * The gallery's card layout inside an area: as many columns as fit (at least one), cards sharing the spare width,
 * rows scrolled by a pixel offset. Card rectangles are relative to the area's top left.
 */
public class CardGrid {
    public static final int MIN_CARD_WIDTH = 90;
    public static final int CARD_HEIGHT = 80;
    public static final int GAP = 4;

    private final int height;
    private final int cardHeight;
    private final int gap;
    private final int columns;
    private final int cardWidth;

    public CardGrid(int width, int height) {
        this(width, height, MIN_CARD_WIDTH, CARD_HEIGHT, GAP);
    }

    public CardGrid(int width, int height, int minCardWidth, int cardHeight, int gap) {
        this.height = height;
        this.cardHeight = cardHeight;
        this.gap = gap;
        this.columns = Math.max(1, (width + gap) / (minCardWidth + gap));
        this.cardWidth = Math.max(1, (width - (columns - 1) * gap) / columns);
    }

    public int columns() {
        return columns;
    }

    public int cardWidth() {
        return cardWidth;
    }

    public int cardHeight() {
        return cardHeight;
    }

    private int rowStep() {
        return cardHeight + gap;
    }

    public Rect2i card(int index, int scroll) {
        int column = index % columns;
        int row = index / columns;
        return new Rect2i(column * (cardWidth + gap), row * rowStep() - scroll, cardWidth, cardHeight);
    }

    /** The first card of the top row that is at least partly in view. */
    public int firstVisible(int scroll) {
        return Math.max(0, scroll / rowStep()) * columns;
    }

    /** The last card (below {@code count}) of the bottom row that is at least partly in view; -1 when there are none. */
    public int lastVisible(int scroll, int count) {
        int lastRow = (scroll + height - 1) / rowStep();
        return Math.min(count, (lastRow + 1) * columns) - 1;
    }

    public int maxScroll(int count) {
        int rows = (count + columns - 1) / columns;
        int content = rows * cardHeight + Math.max(0, rows - 1) * gap;
        return Math.max(0, content - height);
    }
}
