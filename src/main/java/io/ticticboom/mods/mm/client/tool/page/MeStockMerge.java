package io.ticticboom.mods.mm.client.tool.page;

import java.util.Map;

/**
 * A material list's counts with the bound ME network's stock added to what the store and inventory hold. The ME map
 * may still hold items from an older list; only items asked about count.
 */
public final class MeStockMerge {
    private MeStockMerge() {
    }

    /** What the player can use of {@code item}: store and inventory plus the network. */
    public static <K> long total(K item, Map<K, Integer> owned, Map<K, Long> me) {
        return owned.getOrDefault(item, 0) + me.getOrDefault(item, 0L);
    }

    /** Whether the network holds some of {@code item}, so the row gets its "ME" mark. */
    public static <K> boolean fromMe(K item, Map<K, Integer> owned, Map<K, Long> me) {
        return me.getOrDefault(item, 0L) > 0;
    }

    /** How many kinds of material are short even with the network counted. */
    public static <K> int missing(Map<K, Integer> owned, Map<K, Long> me, Map<K, Integer> needed) {
        int missing = 0;
        for (Map.Entry<K, Integer> need : needed.entrySet()) {
            if (total(need.getKey(), owned, me) < need.getValue()) missing++;
        }
        return missing;
    }
}
