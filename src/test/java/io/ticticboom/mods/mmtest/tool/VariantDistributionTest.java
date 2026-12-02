package io.ticticboom.mods.mmtest.tool;

import io.ticticboom.mods.mm.builder.structure.variant.VariantDistribution;
import io.ticticboom.mods.mm.builder.structure.variant.VariantDistribution.Choice;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class VariantDistributionTest {
    private static final int AUTO = VariantDistribution.AUTO;

    @Test
    void autoSplitsEvenly() {
        var result = VariantDistribution.assign(4, List.of(new Choice<>("A", AUTO), new Choice<>("B", AUTO)));
        assertEquals(List.of("A", "A", "B", "B"), result.slots());
        assertFalse(result.overflow());
    }

    @Test
    void remainderGoesToTheFirst() {
        var result = VariantDistribution.assign(4, List.of(new Choice<>("A", AUTO), new Choice<>("B", AUTO), new Choice<>("C", AUTO)));
        assertEquals(List.of("A", "A", "B", "C"), result.slots());
    }

    @Test
    void explicitFirstThenAuto() {
        var result = VariantDistribution.assign(4, List.of(new Choice<>("A", 3), new Choice<>("B", AUTO)));
        assertEquals(List.of("A", "A", "A", "B"), result.slots());
    }

    @Test
    void noneLeavesNullSlots() {
        var result = VariantDistribution.assign(4, List.of(new Choice<String>(null, AUTO), new Choice<>("B", 1)));
        assertEquals(Arrays.asList("B", null, null, null), result.slots());
        assertFalse(result.overflow());
    }

    @Test
    void explicitCountsAreCappedAtSlots() {
        var result = VariantDistribution.assign(2, List.of(new Choice<>("A", 2), new Choice<>("B", 2)));
        assertEquals(List.of("A", "A"), result.slots());
        assertTrue(result.overflow());
    }

    @Test
    void autoWithNoRoomIsOverflow() {
        var result = VariantDistribution.assign(2, List.of(new Choice<>("A", 2), new Choice<>("B", AUTO)));
        assertEquals(List.of("A", "A"), result.slots());
        assertTrue(result.overflow());
    }
}
