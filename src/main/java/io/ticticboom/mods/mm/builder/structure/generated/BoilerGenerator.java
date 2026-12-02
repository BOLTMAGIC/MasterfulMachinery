package io.ticticboom.mods.mm.builder.structure.generated;

import net.minecraft.core.BlockPos;

import java.util.List;
import java.util.Map;

/**
 * Mekanism's Thermoelectric Boiler: full layers of Superheating Elements on the floor, open water space above them, a
 * full Pressure Disperser plane, steam space up to the ceiling; water valves low and steam valves high on the front and
 * back walls.
 */
public class BoilerGenerator implements StructureGenerator {
    private static final List<Param> PARAMS = List.of(
            Param.number("size", 3, 18, 7),
            Param.number("height", 6, 18, 10),
            Param.autoNumber("heaters", 1, 13),
            Param.autoNumber("disperser", 3, 15),
            Param.toggle("glass", true));

    @Override
    public List<Param> params() {
        return PARAMS;
    }

    @Override
    public Map<BlockPos, Role> layout(Map<String, Integer> values) {
        int size = value(values, "size");
        int height = value(values, "height");
        int center = (size - 1) / 2;
        // heaters leave at least a water layer, the disperser and a steam layer
        int heaters = value(values, "heaters");
        heaters = heaters == Param.AUTO ? 1 : Math.min(heaters, height - 5);
        int disperser = value(values, "disperser");
        int lowest = heaters + 2;
        int highest = height - 3;
        disperser = disperser == Param.AUTO ? Math.max(lowest, Math.min(highest, (height - 1) / 2))
                : Math.max(lowest, Math.min(highest, disperser));
        Map<BlockPos, Role> layout = StructureGenerator.shell(size, height, value(values, "glass") == 1);
        for (int x = 1; x < size - 1; x++) for (int z = 1; z < size - 1; z++) {
            for (int y = 1; y <= heaters; y++) layout.put(new BlockPos(x, y, z), Role.HEATER);
            layout.put(new BlockPos(x, disperser, z), Role.DISPERSER);
        }
        layout.put(new BlockPos(center, 1, 0), Role.VALVE);
        layout.put(new BlockPos(center, 1, size - 1), Role.VALVE);
        layout.put(new BlockPos(center, height - 2, 0), Role.VALVE);
        layout.put(new BlockPos(center, height - 2, size - 1), Role.VALVE);
        return layout;
    }
}
