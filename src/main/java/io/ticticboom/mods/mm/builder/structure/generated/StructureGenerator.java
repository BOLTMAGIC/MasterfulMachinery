package io.ticticboom.mods.mm.builder.structure.generated;

import net.minecraft.core.BlockPos;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Builds a machine's layout from its settings; positions run from 0 to size - 1 (height - 1 upwards). */
public interface StructureGenerator {
    List<Param> params();

    Map<BlockPos, Role> layout(Map<String, Integer> values);

    default int value(Map<String, Integer> values, String key) {
        for (Param param : params()) if (param.key().equals(key)) return param.value(values);
        throw new IllegalArgumentException("Unknown setting " + key);
    }

    /**
     * A square cuboid's shell: edges, floor and ceiling of casing; the side walls glass when {@code glass}, else casing.
     */
    static Map<BlockPos, Role> shell(int size, int height, boolean glass) {
        Map<BlockPos, Role> layout = new HashMap<>();
        for (int x = 0; x < size; x++) for (int y = 0; y < height; y++) for (int z = 0; z < size; z++) {
            int bounds = (x == 0 || x == size - 1 ? 1 : 0) + (y == 0 || y == height - 1 ? 1 : 0) + (z == 0 || z == size - 1 ? 1 : 0);
            if (bounds == 0) continue;
            boolean sideWall = bounds == 1 && y != 0 && y != height - 1;
            layout.put(new BlockPos(x, y, z), sideWall && glass ? Role.GLASS : Role.CASING);
        }
        return layout;
    }

    /** Whether the position is on a side wall (not an edge, floor or ceiling). */
    static boolean sideWall(BlockPos pos, int size, int height) {
        if (pos.getY() <= 0 || pos.getY() >= height - 1) return false;
        boolean onX = pos.getX() == 0 || pos.getX() == size - 1;
        boolean onZ = pos.getZ() == 0 || pos.getZ() == size - 1;
        return onX != onZ;
    }
}
