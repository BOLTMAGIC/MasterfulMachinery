package io.ticticboom.mods.mmtest.tool;

import io.ticticboom.mods.mm.builder.structure.generated.BoilerGenerator;
import io.ticticboom.mods.mm.builder.structure.generated.FissionGenerator;
import io.ticticboom.mods.mm.builder.structure.generated.Param;
import io.ticticboom.mods.mm.builder.structure.generated.Role;
import io.ticticboom.mods.mm.builder.structure.generated.TurbineGenerator;
import net.minecraft.core.BlockPos;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GeneratorsTest {
    private static final int AUTO = Param.AUTO;

    private static Map<String, Integer> values(Object... pairs) {
        Map<String, Integer> map = new HashMap<>();
        for (int i = 0; i < pairs.length; i += 2) map.put((String) pairs[i], (Integer) pairs[i + 1]);
        return map;
    }

    @Test
    void turbineDefaultsForm() {
        var turbine = new TurbineGenerator();
        Map<BlockPos, Role> layout = turbine.layout(Map.of());
        assertNull(MekanismRules.turbine(layout, 9, 11));
    }

    @Test
    void turbineFormsAtEverySizeAndHeight() {
        var turbine = new TurbineGenerator();
        for (int size = 5; size <= 17; size += 2) {
            for (int height = 5; height <= 18; height++) {
                for (int glass = 0; glass <= 1; glass++) {
                    Map<BlockPos, Role> layout = turbine.layout(values("size", size, "height", height, "glass", glass));
                    assertNull(MekanismRules.turbine(layout, size, height), "size " + size + " height " + height + " glass " + glass);
                }
            }
        }
    }

    @Test
    void rotorIsClamped() {
        var turbine = new TurbineGenerator();
        // 5 wide: inner radius 1 allows at most 5 rotors; asking for 16 builds the most that forms
        Map<BlockPos, Role> layout = turbine.layout(values("size", 5, "height", 18, "rotor", 16));
        assertNull(MekanismRules.turbine(layout, 5, 18));
        assertEquals(5, layout.values().stream().filter(r -> r == Role.ROTOR).count());
        assertEquals(10, turbine.bladeCount(values("size", 5, "height", 18, "rotor", 16)));
    }

    @Test
    void coilsAreClamped() {
        var turbine = new TurbineGenerator();
        Map<BlockPos, Role> layout = turbine.layout(values("size", 5, "height", 6, "coils", 500, "condensers", 0));
        assertNull(MekanismRules.turbine(layout, 5, 6));
        long coils = layout.values().stream().filter(r -> r == Role.COIL).count();
        assertTrue(coils >= 1 && coils <= 9, "coils fit the upper chamber: " + coils);
    }

    @Test
    void turbineGlassOnlyOnSideWalls() {
        Map<BlockPos, Role> layout = new TurbineGenerator().layout(values("size", 7, "height", 8, "glass", 1));
        layout.forEach((p, r) -> {
            if (r == Role.GLASS) assertTrue(p.getY() > 0 && p.getY() < 7, "no glass on floor/ceiling: " + p);
        });
        assertTrue(layout.containsValue(Role.GLASS));
    }

    @Test
    void boilerFormsAtEverySizeAndHeight() {
        var boiler = new BoilerGenerator();
        assertNull(MekanismRules.boiler(boiler.layout(Map.of()), 7, 10));
        for (int size = 3; size <= 18; size++) {
            for (int height = 6; height <= 18; height++) {
                Map<BlockPos, Role> layout = boiler.layout(values("size", size, "height", height));
                assertNull(MekanismRules.boiler(layout, size, height), "size " + size + " height " + height);
            }
        }
    }

    @Test
    void boilerHeatersAreClamped() {
        var boiler = new BoilerGenerator();
        Map<BlockPos, Role> layout = boiler.layout(values("size", 5, "height", 6, "heaters", 10, "disperser", AUTO));
        assertNull(MekanismRules.boiler(layout, 5, 6));
    }

    @Test
    void fissionFormsForEveryPattern() {
        var fission = new FissionGenerator();
        assertNull(MekanismRules.fission(fission.layout(Map.of()), 7, 8));
        for (int pattern = 0; pattern < 3; pattern++) {
            for (int size = 3; size <= 18; size++) {
                for (int height = 4; height <= 18; height += 7) {
                    Map<BlockPos, Role> layout = fission.layout(values("size", size, "height", height, "pattern", pattern, "logic", 1));
                    assertNull(MekanismRules.fission(layout, size, height), "pattern " + pattern + " size " + size + " height " + height);
                }
            }
        }
    }
}
