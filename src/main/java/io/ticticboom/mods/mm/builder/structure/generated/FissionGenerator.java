package io.ticticboom.mods.mm.builder.structure.generated;

import net.minecraft.core.BlockPos;

import java.util.List;
import java.util.Map;

/**
 * Mekanism's Fission Reactor: fuel columns from the floor up to one below the ceiling, each capped by a Control Rod
 * Assembly, in a checkerboard, full or sparse (every other column both ways) pattern; four ports on the side walls and
 * an optional Logic Adapter on the back.
 */
public class FissionGenerator implements StructureGenerator {
    public static final int CHECKER = 0;
    public static final int FULL = 1;
    public static final int SPARSE = 2;
    private static final List<Param> PARAMS = List.of(
            Param.number("size", 3, 18, 7),
            Param.number("height", 4, 18, 8),
            Param.choice("pattern", List.of("mm.generated.pattern.checker", "mm.generated.pattern.full", "mm.generated.pattern.sparse"), CHECKER),
            Param.toggle("logic", false),
            Param.toggle("glass", true));

    @Override
    public List<Param> params() {
        return PARAMS;
    }

    private static boolean column(int pattern, int x, int z) {
        return switch (pattern) {
            case FULL -> true;
            case SPARSE -> x % 2 == 1 && z % 2 == 1;
            default -> (x + z) % 2 == 0;
        };
    }

    @Override
    public Map<BlockPos, Role> layout(Map<String, Integer> values) {
        int size = value(values, "size");
        int height = value(values, "height");
        int center = (size - 1) / 2;
        int pattern = value(values, "pattern");
        Map<BlockPos, Role> layout = StructureGenerator.shell(size, height, value(values, "glass") == 1);
        for (int x = 1; x < size - 1; x++) for (int z = 1; z < size - 1; z++) {
            if (!column(pattern, x, z)) continue;
            for (int y = 1; y < height - 2; y++) layout.put(new BlockPos(x, y, z), Role.FUEL);
            layout.put(new BlockPos(x, height - 2, z), Role.CONTROL_ROD);
        }
        layout.put(new BlockPos(0, 1, center), Role.PORT);
        layout.put(new BlockPos(size - 1, 1, center), Role.PORT);
        layout.put(new BlockPos(0, height - 2, center), Role.PORT);
        layout.put(new BlockPos(size - 1, height - 2, center), Role.PORT);
        if (value(values, "logic") == 1) layout.put(new BlockPos(center, 1, size - 1), Role.LOGIC);
        return layout;
    }
}
