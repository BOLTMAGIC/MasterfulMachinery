package io.ticticboom.mods.mm.builder.structure.generated;

import net.minecraft.core.BlockPos;

import java.util.ArrayDeque;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Mekanism's Industrial Turbine: an odd square, a rotor column in the middle with the Rotational Complex on top, a full
 * Pressure Disperser plane at the complex, coils as one cluster growing from right above the complex, condensers in
 * the rest of the upper chamber, vents on the side walls from the complex up, two valves low on the front and back.
 */
public class TurbineGenerator implements StructureGenerator {
    private static final List<Param> PARAMS = List.of(
            Param.number("size", 5, 17, 9),
            Param.number("height", 5, 18, 11),
            Param.autoNumber("rotor", 1, 14),
            Param.autoNumber("coils", 1, 64),
            Param.toggle("condensers", true),
            Param.toggle("glass", true));

    @Override
    public List<Param> params() {
        return PARAMS;
    }

    private static int size(int value) {
        return value % 2 == 0 ? value - 1 : value;
    }

    /** Rotors: as many as the width allows (rotors + 2 ≤ 4·inner radius + 3) with a layer left for coils. */
    private int rotors(Map<String, Integer> values) {
        int size = size(value(values, "size"));
        int height = value(values, "height");
        int innerRadius = (size - 3) / 2;
        int max = Math.max(1, Math.min(height - 4, 4 * innerRadius + 1));
        int asked = value(values, "rotor");
        return asked == Param.AUTO ? max : Math.min(asked, max);
    }

    /** Blades go on the rotors by hand: two per rotor. */
    public int bladeCount(Map<String, Integer> values) {
        return 2 * rotors(values);
    }

    @Override
    public Map<BlockPos, Role> layout(Map<String, Integer> values) {
        int size = size(value(values, "size"));
        int height = value(values, "height");
        int center = (size - 1) / 2;
        int rotors = rotors(values);
        int complexY = rotors + 1;
        Map<BlockPos, Role> layout = StructureGenerator.shell(size, height, value(values, "glass") == 1);
        for (int y = 1; y <= rotors; y++) layout.put(new BlockPos(center, y, center), Role.ROTOR);
        for (int x = 1; x < size - 1; x++) for (int z = 1; z < size - 1; z++) {
            layout.put(new BlockPos(x, complexY, z), x == center && z == center ? Role.COMPLEX : Role.DISPERSER);
        }
        // the upper chamber: coils first, spreading from right above the complex, then condensers
        Set<BlockPos> upper = new LinkedHashSet<>();
        for (int y = complexY + 1; y < height - 1; y++) for (int x = 1; x < size - 1; x++) for (int z = 1; z < size - 1; z++) {
            upper.add(new BlockPos(x, y, z));
        }
        int coils = value(values, "coils");
        if (coils == Param.AUTO) coils = Math.max(1, (bladeCount(values) + 3) / 4);
        for (BlockPos coil : cluster(new BlockPos(center, complexY + 1, center), upper, Math.min(coils, upper.size()))) {
            layout.put(coil, Role.COIL);
            upper.remove(coil);
        }
        if (value(values, "condensers") == 1) for (BlockPos pos : upper) layout.put(pos, Role.CONDENSER);
        for (BlockPos pos : List.copyOf(layout.keySet())) {
            if (StructureGenerator.sideWall(pos, size, height) && pos.getY() >= complexY) layout.put(pos, Role.VENT);
        }
        layout.put(new BlockPos(center, 1, 0), Role.VALVE);
        layout.put(new BlockPos(center, 1, size - 1), Role.VALVE);
        return layout;
    }

    /** {@code count} positions of {@code allowed} connected to {@code start}, nearest first (same layer before up). */
    static List<BlockPos> cluster(BlockPos start, Set<BlockPos> allowed, int count) {
        List<BlockPos> out = new java.util.ArrayList<>();
        Set<BlockPos> seen = new java.util.HashSet<>();
        ArrayDeque<BlockPos> queue = new ArrayDeque<>();
        if (!allowed.contains(start)) return out;
        queue.add(start);
        seen.add(start);
        while (!queue.isEmpty() && out.size() < count) {
            BlockPos pos = queue.poll();
            out.add(pos);
            for (BlockPos next : List.of(pos.north(), pos.south(), pos.west(), pos.east(), pos.above())) {
                if (allowed.contains(next) && seen.add(next)) queue.add(next);
            }
        }
        return out;
    }
}
