package io.ticticboom.mods.mmtest.tool;

import io.ticticboom.mods.mm.client.tool.page.CardGrid;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class CardGridTest {

    @Test
    void narrowWidthGivesOneColumn() {
        assertEquals(1, new CardGrid(60, 200).columns());
    }

    @Test
    void columnsFillWidth() {
        // 4 cards of 90 with 3 gaps of 4 = 372 <= 380; 5 would need 466
        assertEquals(4, new CardGrid(380, 200).columns());
    }

    @Test
    void cardsShareTheSpareWidth() {
        var grid = new CardGrid(380, 200);
        // (380 - 3 * 4) / 4 = 92
        assertEquals(92, grid.cardWidth());
        assertEquals(96, grid.card(1, 0).getX());
        assertEquals(84, grid.card(4, 0).getY());
    }

    @Test
    void visibleRangeSkipsScrolledRows() {
        var grid = new CardGrid(380, 200);
        // one full row (80 + gap 4) scrolled away
        assertEquals(4, grid.firstVisible(84));
        assertEquals(-84, grid.card(0, 84).getY());
    }

    @Test
    void lastVisibleStopsAtTheBottomEdge() {
        var grid = new CardGrid(380, 200);
        // rows start at 0, 84, 168: the third row is partly visible, the fourth is not
        assertEquals(11, grid.lastVisible(0, 40));
        assertEquals(5, grid.lastVisible(0, 6));
    }

    @Test
    void maxScrollIsZeroWhenItFits() {
        var grid = new CardGrid(380, 200);
        assertEquals(0, grid.maxScroll(8));
        // 3 rows: 3 * 80 + 2 * 4 = 248, 48 more than the height
        assertEquals(48, grid.maxScroll(9));
    }
}
