package io.ticticboom.mods.mm.client.tool.page;

import io.ticticboom.mods.mm.client.tool.page.GalleryModel.Entry;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Structures that are tiers of one machine (Void Miner tier 1..9 and the like), for the detail page's
 * {@code ◀ n / N ▶}. A family is every structure with the same {@link #familyKey}; members are ordered by the last
 * number in their file name.
 */
public class StructureFamilies {
    private static final Pattern LAST_NUMBER = Pattern.compile("(\\d+)(?!.*\\d)");
    // "voidminer_tier_4_verdium" -> "voidminer"; "tiered_casing" has no tier number and does not match
    private static final Pattern TIER_IN_NAME = Pattern.compile("^(.+?)_?tier_?\\d+.*$");

    /** Where a structure stands in its family: {@code index} from 1 to {@code size}. */
    public record Position(int index, int size) {
    }

    /**
     * The family a structure belongs to, or null when it has none (it then gets no arrows).
     * Two structures are tiers of the same machine exactly when this returns the same string for both.
     */
    @Nullable
    public static String familyKey(Entry entry) {
        // namespace + folder + the file name up to its tier: "mm:voidminer/voidminer" for every Void Miner tier.
        // MM's own structures follow the same rule; a structure alone in its family gets no arrows anyway.
        String path = entry.id().getPath();
        int slash = path.lastIndexOf('/');
        String folder = slash < 0 ? "" : path.substring(0, slash);
        String file = path.substring(slash + 1).toLowerCase(Locale.ROOT);
        Matcher tier = TIER_IN_NAME.matcher(file);
        // no "tier N" in the name: the "_N" / "_structureN" endings decide, as for custom_multiblocks copies
        String base = tier.matches() ? tier.group(1) : GalleryModel.machineKey(entry.id()).split(":", 2)[0];
        return entry.id().getNamespace() + ":" + folder + "/" + base;
    }

    private final Map<Entry, List<Entry>> familyOf = new HashMap<>();

    public StructureFamilies(Collection<Entry> all) {
        this(all, StructureFamilies::familyKey);
    }

    /** With another family key; for tests. */
    public StructureFamilies(Collection<Entry> all, Function<Entry, @Nullable String> keyOf) {
        Map<String, List<Entry>> byKey = new HashMap<>();
        for (Entry entry : all) {
            String key = keyOf.apply(entry);
            if (key != null) byKey.computeIfAbsent(key, k -> new ArrayList<>()).add(entry);
        }
        Comparator<Entry> order = Comparator.comparingLong(StructureFamilies::lastNumber)
                .thenComparing(entry -> entry.id().toString());
        for (List<Entry> members : byKey.values()) {
            if (members.size() < 2) continue;
            members.sort(order);
            List<Entry> family = List.copyOf(members);
            for (Entry member : family) familyOf.put(member, family);
        }
    }

    /** The last run of digits in the id's file name, or -1 when it has none (those sort first). */
    private static long lastNumber(Entry entry) {
        String path = entry.id().getPath();
        Matcher matcher = LAST_NUMBER.matcher(path.substring(path.lastIndexOf('/') + 1));
        if (!matcher.find()) return -1;
        try {
            return Long.parseLong(matcher.group(1));
        } catch (NumberFormatException tooLong) {
            return Long.MAX_VALUE;
        }
    }

    /** Null when the structure has no family of two or more. */
    @Nullable
    public Position position(Entry entry) {
        List<Entry> family = familyOf.get(entry);
        return family == null ? null : new Position(family.indexOf(entry) + 1, family.size());
    }

    /** The next ({@code +1}) or previous ({@code -1}) member, wrapping around; the entry itself when it has no family. */
    public Entry step(Entry entry, int direction) {
        List<Entry> family = familyOf.get(entry);
        if (family == null) return entry;
        return family.get(Math.floorMod(family.indexOf(entry) + direction, family.size()));
    }
}
