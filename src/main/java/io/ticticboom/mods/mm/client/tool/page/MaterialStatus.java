package io.ticticboom.mods.mm.client.tool.page;

import java.util.Map;

/** How a structure's material list compares with what the player has. */
public final class MaterialStatus {
    private MaterialStatus() {
    }

    /** How many kinds of material the player has fewer of than {@code needed} asks for. */
    public static <K> int missing(Map<K, Integer> owned, Map<K, Integer> needed) {
        int missing = 0;
        for (Map.Entry<K, Integer> need : needed.entrySet()) {
            if (owned.getOrDefault(need.getKey(), 0) < need.getValue()) missing++;
        }
        return missing;
    }
}
