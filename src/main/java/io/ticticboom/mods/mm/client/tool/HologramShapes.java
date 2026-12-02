package io.ticticboom.mods.mm.client.tool;

import net.minecraft.world.phys.AABB;

import java.util.ArrayList;
import java.util.List;

/** Line shapes for the tool's placement hologram, apart from the rendering so they can be tested. */
public final class HologramShapes {
    private static final float MAX_ARM = 1.0f;
    private static final float ARM_SHARE = 0.25f;

    private static final long PULSE_MILLIS = 2000;
    private static final double PULSE_MID = 0.65;
    private static final double PULSE_SWING = 0.15;

    private HologramShapes() {
    }

    /**
     * How see-through the placement ghosts are at the given time (0 = invisible, 1 = solid). Ghosts are drawn over
     * everything with their real textures. Too low and pale blocks vanish against the sky. Too high and the ghost
     * hides the blocks you have already placed inside it.
     *
     * @param millis a steadily rising clock ({@code Util.getMillis()}), so a pulse runs at the same speed at any FPS
     */
    public static float pulseAlpha(long millis) {
        // a slow breath between 0.5 and 0.8 like mbtool's, but clock-based: one full cycle every PULSE_MILLIS at any FPS
        double phase = (millis % PULSE_MILLIS) / (double) PULSE_MILLIS * 2 * Math.PI;
        return (float) (PULSE_MID + PULSE_SWING * Math.sin(phase));
    }

    /**
     * Corner brackets around a box: at each of the 8 corners, one arm along each axis pointing inwards. Each segment
     * is {@code {x1, y1, z1, x2, y2, z2}} with the first point on the corner. Arms are a quarter of the shortest edge,
     * at most one block.
     */
    public static List<float[]> cornerSegments(AABB box) {
        float minX = (float) box.minX, minY = (float) box.minY, minZ = (float) box.minZ;
        float maxX = (float) box.maxX, maxY = (float) box.maxY, maxZ = (float) box.maxZ;
        float shortest = Math.min(maxX - minX, Math.min(maxY - minY, maxZ - minZ));
        float arm = Math.min(MAX_ARM, ARM_SHARE * shortest);
        List<float[]> segments = new ArrayList<>(24);
        for (float x : new float[]{minX, maxX}) {
            float dx = x == minX ? arm : -arm;
            for (float y : new float[]{minY, maxY}) {
                float dy = y == minY ? arm : -arm;
                for (float z : new float[]{minZ, maxZ}) {
                    float dz = z == minZ ? arm : -arm;
                    segments.add(new float[]{x, y, z, x + dx, y, z});
                    segments.add(new float[]{x, y, z, x, y + dy, z});
                    segments.add(new float[]{x, y, z, x, y, z + dz});
                }
            }
        }
        return segments;
    }
}
