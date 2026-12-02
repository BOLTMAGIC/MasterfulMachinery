package io.ticticboom.mods.mmtest.tool;

import io.ticticboom.mods.mm.client.tool.page.MeStockMerge;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MeStockMergeTest {

    @Test
    void meCoversWhatInventoryLacks() {
        assertEquals(0, MeStockMerge.missing(Map.of("a", 2), Map.of("a", 5L), Map.of("a", 6)));
        assertEquals(7, MeStockMerge.total("a", Map.of("a", 2), Map.of("a", 5L)));
        assertTrue(MeStockMerge.fromMe("a", Map.of("a", 2), Map.of("a", 5L)));
    }

    @Test
    void withoutMeStillMissing() {
        assertEquals(1, MeStockMerge.missing(Map.of("a", 2), Map.of(), Map.of("a", 6)));
        assertFalse(MeStockMerge.fromMe("a", Map.of("a", 2), Map.of()));
    }

    @Test
    void staleItemsAreIgnored() {
        // a reply for an older list still holds b; only what is needed now counts
        assertEquals(1, MeStockMerge.missing(Map.of(), Map.of("b", 99L), Map.of("a", 1)));
        assertEquals(0, MeStockMerge.total("a", Map.of(), Map.of("b", 99L)));
    }

    @Test
    void longStockDoesNotOverflow() {
        assertTrue(MeStockMerge.total("a", Map.of("a", 1), Map.of("a", 5_000_000_000L)) > Integer.MAX_VALUE);
    }
}
