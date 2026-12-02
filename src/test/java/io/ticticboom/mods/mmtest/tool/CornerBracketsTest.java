package io.ticticboom.mods.mmtest.tool;

import io.ticticboom.mods.mm.client.tool.HologramShapes;
import net.minecraft.world.phys.AABB;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CornerBracketsTest {

    private static boolean isCorner(AABB box, float x, float y, float z) {
        return (x == (float) box.minX || x == (float) box.maxX)
                && (y == (float) box.minY || y == (float) box.maxY)
                && (z == (float) box.minZ || z == (float) box.maxZ);
    }

    private static float length(float[] s) {
        float dx = s[3] - s[0], dy = s[4] - s[1], dz = s[5] - s[2];
        return (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
    }

    @Test
    void twentyFourSegmentsTouchingCorners() {
        AABB box = new AABB(0, 0, 0, 10, 6, 8);
        List<float[]> segments = HologramShapes.cornerSegments(box);
        assertEquals(24, segments.size());
        for (float[] s : segments) {
            assertTrue(isCorner(box, s[0], s[1], s[2]), "each arm starts at a corner");
            assertEquals(1.0f, length(s), 1e-5f);
        }
    }

    @Test
    void armIsClampedOnThinBoxes() {
        List<float[]> segments = HologramShapes.cornerSegments(new AABB(0, 0, 0, 1, 1, 1));
        for (float[] s : segments) assertEquals(0.25f, length(s), 1e-5f);
    }

    @Test
    void ghostAlphaStaysVisibleButSeeThrough() {
        // whatever the clock says, a ghost is never invisible nor fully solid
        for (long millis = 0; millis < 10_000; millis += 37) {
            float alpha = HologramShapes.pulseAlpha(millis);
            assertTrue(alpha >= 0.3f && alpha <= 0.9f, "alpha " + alpha + " at " + millis + " ms");
        }
    }

    @Test
    void ghostAlphaPulsesBetweenHalfAndEightyPercent() {
        assertEquals(0.65f, HologramShapes.pulseAlpha(0), 1e-4f);
        assertEquals(0.80f, HologramShapes.pulseAlpha(500), 1e-4f);
        assertEquals(0.50f, HologramShapes.pulseAlpha(1500), 1e-4f);
        // the cycle repeats, so a long-running clock gives the same value
        assertEquals(HologramShapes.pulseAlpha(500), HologramShapes.pulseAlpha(500 + 2000L * 1_000_000), 1e-6f);
    }
}
