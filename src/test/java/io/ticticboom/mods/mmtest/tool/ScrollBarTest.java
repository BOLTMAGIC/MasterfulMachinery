package io.ticticboom.mods.mmtest.tool;

import io.ticticboom.mods.mm.client.tool.page.ScrollBar;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ScrollBarTest {

    @Test
    void thumbShrinksWithContentButNotBelowTen() {
        assertEquals(50, new ScrollBar(100, 100).thumb());
        assertEquals(10, new ScrollBar(100, 10_000).thumb());
    }

    @Test
    void thumbSpansTheTrackAtBothEnds() {
        var bar = new ScrollBar(100, 100);
        assertEquals(0, bar.thumbTop(0));
        assertEquals(50, bar.thumbTop(100));
    }

    @Test
    void draggingTheThumbMapsBackToScroll() {
        var bar = new ScrollBar(100, 100);
        assertEquals(0, bar.scrollFor(0));
        assertEquals(50, bar.scrollFor(25));
        assertEquals(100, bar.scrollFor(50));
    }

    @Test
    void draggingPastTheEndsIsClamped() {
        var bar = new ScrollBar(100, 100);
        assertEquals(0, bar.scrollFor(-30));
        assertEquals(100, bar.scrollFor(400));
    }

    @Test
    void nothingToScrollStaysAtZero() {
        assertEquals(0, new ScrollBar(100, 0).scrollFor(40));
    }
}
