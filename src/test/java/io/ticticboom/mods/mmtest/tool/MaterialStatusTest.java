package io.ticticboom.mods.mmtest.tool;

import io.ticticboom.mods.mm.client.tool.page.MaterialStatus;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

class MaterialStatusTest {

    @Test
    void missingCountsRowsBelowNeed() {
        assertEquals(2, MaterialStatus.missing(Map.of("a", 5, "b", 0), Map.of("a", 5, "b", 2, "c", 1)));
    }

    @Test
    void surplusIsNotMissing() {
        assertEquals(0, MaterialStatus.missing(Map.of("a", 9), Map.of("a", 5)));
    }

    @Test
    void nothingNeededIsNothingMissing() {
        assertEquals(0, MaterialStatus.missing(Map.of("a", 1), Map.of()));
    }
}
