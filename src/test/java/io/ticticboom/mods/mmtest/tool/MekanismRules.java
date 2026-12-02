package io.ticticboom.mods.mmtest.tool;

import io.ticticboom.mods.mm.builder.structure.generated.Role;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * Mekanism 1.20.x's multiblock checks (CuboidStructureValidator, TurbineValidator, BoilerValidator,
 * FissionReactorValidator), restated over a role layout so generators can be tested without a world. Each check
 * returns null when Mekanism would form the structure, else why not. Positions run 0..size-1 / 0..height-1; a missing
 * position is air.
 */
final class MekanismRules {
    private MekanismRules() {
    }

    private static int bounds(BlockPos p, int s, int h) {
        int n = 0;
        if (p.getX() == 0 || p.getX() == s - 1) n++;
        if (p.getY() == 0 || p.getY() == h - 1) n++;
        if (p.getZ() == 0 || p.getZ() == s - 1) n++;
        return n;
    }

    /** Frame edges, walls and inner blocks; null when they fit. */
    @Nullable
    private static String cuboid(Map<BlockPos, Role> m, int s, int h, Set<Role> wall, Set<Role> inner) {
        for (BlockPos p : m.keySet()) {
            if (p.getX() < 0 || p.getX() >= s || p.getY() < 0 || p.getY() >= h || p.getZ() < 0 || p.getZ() >= s) {
                return "outside the cuboid: " + p;
            }
        }
        for (int x = 0; x < s; x++) for (int y = 0; y < h; y++) for (int z = 0; z < s; z++) {
            BlockPos p = new BlockPos(x, y, z);
            Role role = m.get(p);
            int b = bounds(p, s, h);
            if (b >= 2 && role != Role.CASING) return "edge must be casing at " + p + ", got " + role;
            if (b == 1 && (role == null || !wall.contains(role))) return "bad wall at " + p + ": " + role;
            if (b == 0 && role != null && !inner.contains(role)) return "bad inner block at " + p + ": " + role;
        }
        return null;
    }

    private static Set<BlockPos> of(Map<BlockPos, Role> m, Role role) {
        Set<BlockPos> out = new HashSet<>();
        m.forEach((p, r) -> {
            if (r == role) out.add(p);
        });
        return out;
    }

    private static Set<BlockPos> explore(BlockPos start, Set<BlockPos> allowed) {
        Set<BlockPos> seen = new HashSet<>();
        ArrayDeque<BlockPos> queue = new ArrayDeque<>();
        if (!allowed.contains(start)) return seen;
        queue.add(start);
        seen.add(start);
        while (!queue.isEmpty()) {
            BlockPos p = queue.poll();
            for (Direction d : Direction.values()) {
                BlockPos n = p.relative(d);
                if (allowed.contains(n) && seen.add(n)) queue.add(n);
            }
        }
        return seen;
    }

    @Nullable
    static String turbine(Map<BlockPos, Role> m, int s, int h) {
        if (s < 3 || s > 17 || h < 3 || h > 18) return "size out of range";
        if (s % 2 != 1) return "even length";
        String frame = cuboid(m, s, h, Set.of(Role.CASING, Role.GLASS, Role.VALVE, Role.VENT),
                Set.of(Role.DISPERSER, Role.ROTOR, Role.COMPLEX, Role.COIL, Role.CONDENSER));
        if (frame != null) return frame;
        int c = (s - 1) / 2;
        Set<BlockPos> complexes = of(m, Role.COMPLEX);
        if (complexes.size() != 1) return "needs exactly one complex";
        BlockPos complex = complexes.iterator().next();
        if (complex.getX() != c || complex.getZ() != c) return "complex off centre";
        for (BlockPos rotor : of(m, Role.ROTOR)) {
            if (rotor.getX() != c || rotor.getZ() != c) return "rotor off centre";
        }
        int rotors = complex.getY() + 1;
        int innerRadius = (s - 3) / 2;
        if (innerRadius < rotors / 4) return "too narrow";
        Set<BlockPos> coils = of(m, Role.COIL);
        if (coils.isEmpty()) return "missing coils";
        Set<BlockPos> dispersers = of(m, Role.DISPERSER);
        for (int x = c - innerRadius; x <= c + innerRadius; x++) for (int z = c - innerRadius; z <= c + innerRadius; z++) {
            if (x == c && z == c) continue;
            if (!dispersers.remove(new BlockPos(x, complex.getY(), z))) return "missing disperser";
        }
        if (!dispersers.isEmpty()) return "malformed dispersers";
        for (BlockPos condenser : of(m, Role.CONDENSER)) if (condenser.getY() <= complex.getY()) return "condenser below complex";
        Set<BlockPos> rotorSet = of(m, Role.ROTOR);
        for (int y = complex.getY() - 1; y > 0; y--) {
            if (!rotorSet.remove(new BlockPos(c, y, c))) return "rotors not contiguous";
        }
        if (!rotorSet.isEmpty()) return "bad rotors";
        if (explore(complex.above(), coils).size() < coils.size()) return "malformed coils";
        for (BlockPos vent : of(m, Role.VENT)) if (vent.getY() < complex.getY()) return "vent below complex";
        return null;
    }

    @Nullable
    static String boiler(Map<BlockPos, Role> m, int s, int h) {
        if (s < 3 || s > 18 || h < 3 || h > 18) return "size out of range";
        String frame = cuboid(m, s, h, Set.of(Role.CASING, Role.GLASS, Role.VALVE), Set.of(Role.DISPERSER, Role.HEATER));
        if (frame != null) return frame;
        Set<BlockPos> dispersers = of(m, Role.DISPERSER);
        Set<BlockPos> heaters = of(m, Role.HEATER);
        if (dispersers.isEmpty()) return "no disperser";
        if (heaters.isEmpty()) return "no superheating";
        int dy = dispersers.iterator().next().getY();
        for (int x = 1; x < s - 1; x++) for (int z = 1; z < s - 1; z++) {
            if (!dispersers.remove(new BlockPos(x, dy, z))) return "missing disperser";
        }
        if (!dispersers.isEmpty()) return "extra disperser";
        Set<BlockPos> below = new HashSet<>();
        for (BlockPos p : heaters) if (p.getY() < dy) below.add(p);
        if (explore(heaters.iterator().next(), below).size() < heaters.size()) return "superheating not connected below disperser";
        // the water space under the disperser: every air block there must connect
        Set<BlockPos> air = new HashSet<>();
        for (int x = 1; x < s - 1; x++) for (int y = 1; y < dy; y++) for (int z = 1; z < s - 1; z++) {
            BlockPos p = new BlockPos(x, y, z);
            if (!m.containsKey(p)) air.add(p);
        }
        if (air.isEmpty()) return "no water space";
        if (explore(air.iterator().next(), air).size() < air.size()) return "air pockets";
        if (dy >= h - 2) return "no steam space";
        return null;
    }

    @Nullable
    static String fission(Map<BlockPos, Role> m, int s, int h) {
        if (s < 3 || s > 18 || h < 3 || h > 18) return "size out of range";
        String frame = cuboid(m, s, h, Set.of(Role.CASING, Role.GLASS, Role.PORT, Role.LOGIC),
                Set.of(Role.FUEL, Role.CONTROL_ROD));
        if (frame != null) return frame;
        Set<BlockPos> fuel = of(m, Role.FUEL);
        if (fuel.isEmpty()) return "missing fuel assembly";
        Set<BlockPos> rods = of(m, Role.CONTROL_ROD);
        Set<Long> columns = new HashSet<>();
        for (BlockPos f : fuel) columns.add(((long) f.getX() << 32) | (f.getZ() & 0xffffffffL));
        for (long column : columns) {
            int x = (int) (column >> 32), z = (int) column;
            int top = -1, count = 0, minY = Integer.MAX_VALUE;
            for (BlockPos f : fuel) if (f.getX() == x && f.getZ() == z) {
                top = Math.max(top, f.getY());
                minY = Math.min(minY, f.getY());
                count++;
            }
            if (top - minY + 1 != count) return "fuel column not contiguous";
            if (!rods.remove(new BlockPos(x, top + 1, z))) return "control rod not right above the fuel";
        }
        if (!rods.isEmpty()) return "control rod without fuel";
        return null;
    }
}
