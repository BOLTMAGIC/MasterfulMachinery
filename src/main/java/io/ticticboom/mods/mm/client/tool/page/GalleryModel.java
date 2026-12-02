package io.ticticboom.mods.mm.client.tool.page;

import io.ticticboom.mods.mm.builder.structure.BuildableStructure;
import io.ticticboom.mods.mm.structure.StructureModel;
import io.ticticboom.mods.mm.tool.StructureCategories;
import io.ticticboom.mods.mm.util.TextMatch;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.BiFunction;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The tool screen's structures, independent of how they are drawn: which ones are listed, their categories with
 * counts, and what a filter and search leave visible.
 */
public class GalleryModel {
    /** The filter that shows every category. */
    public static final String ALL = "";

    private static final Pattern STRUCTURE_SUFFIX = Pattern.compile("(.+?)_structure([0-9._]*)$");
    private static final Pattern TIER_SUFFIX = Pattern.compile("(.+?)_tier_?([0-9._]+)$");
    private static final Pattern NUMBER_SUFFIX = Pattern.compile("(.+?)_([0-9]+)$");
    private static final Comparator<Entry> BY_NAME =
            Comparator.comparing((Entry e) -> e.name().toLowerCase(Locale.ROOT)).thenComparing(e -> e.id().toString());

    /**
     * One structure: an MM {@link StructureModel} ({@code builder} false) or another mod's {@link BuildableStructure}
     * ({@code builder} true).
     */
    public record Entry(ResourceLocation id, String name, String namespace, boolean builder, Object structure) {
        public static Entry of(StructureModel model) {
            return new Entry(model.id(), model.name(), model.id().getNamespace(), false, model);
        }

        public static Entry of(BuildableStructure structure) {
            return new Entry(structure.id(), structure.displayName().getString(), structure.group(), true, structure);
        }

        public boolean is(@Nullable ResourceLocation otherId, boolean otherBuilder) {
            return id.equals(otherId) && builder == otherBuilder;
        }
    }

    /** A filter row: a category (or {@link #ALL}) and how many structures it holds. */
    public record CategoryCount(String category, int count) {
    }

    private final List<Entry> entries;
    private final BiFunction<ResourceLocation, Boolean, String> categoryOf;
    private Map<String, List<Entry>> byCategory = Map.of();
    private List<CategoryCount> categories = List.of();

    /** @param categoryOf a structure's category in the world's settings, by id and builder flag */
    public GalleryModel(Collection<Entry> all, BiFunction<ResourceLocation, Boolean, String> categoryOf) {
        this.categoryOf = categoryOf;
        // A pack may also ship NBT copies of its MM machines (custom_multiblocks/). Prefer the live MM
        // structure, whose ports and tier choices stay in sync with the machine definition.
        Set<String> mmMachines = new HashSet<>();
        for (Entry entry : all) {
            if (!entry.builder()) mmMachines.add(machineKey(entry.id()));
        }
        List<Entry> kept = new ArrayList<>();
        for (Entry entry : all) {
            if (!entry.builder() || !entry.id().getPath().startsWith("custom_multiblocks/")
                    || !mmMachines.contains(machineKey(entry.id()))) {
                kept.add(entry);
            }
        }
        kept.sort(BY_NAME);
        this.entries = List.copyOf(kept);
        regroup();
    }

    /** Reads every structure's category again; call when the world's category settings change. */
    public void regroup() {
        Map<String, List<Entry>> grouped = new LinkedHashMap<>();
        for (Entry entry : entries) {
            grouped.computeIfAbsent(categoryOf.apply(entry.id(), entry.builder()), k -> new ArrayList<>()).add(entry);
        }
        List<String> names = new ArrayList<>(grouped.keySet());
        names.sort(Comparator.comparing((String c) -> c.equals(StructureCategories.DEFAULT))
                .thenComparing(c -> c.toLowerCase(Locale.ROOT)));
        List<CategoryCount> counts = new ArrayList<>();
        counts.add(new CategoryCount(ALL, entries.size()));
        for (String name : names) counts.add(new CategoryCount(name, grouped.get(name).size()));
        this.byCategory = grouped;
        this.categories = List.copyOf(counts);
    }

    /** {@link #ALL} first with the total, then each category; the default category last. */
    public List<CategoryCount> categories() {
        return categories;
    }

    public List<Entry> all() {
        return entries;
    }

    /** The structures in {@code category} (or every one for {@link #ALL}) whose name or id contains {@code query}. */
    public List<Entry> visible(String category, String query) {
        List<Entry> pool = category.equals(ALL) ? entries : byCategory.getOrDefault(category, List.of());
        String needle = query.strip();
        if (needle.isEmpty()) return pool;
        List<Entry> result = new ArrayList<>();
        for (Entry entry : pool) {
            if (TextMatch.containsIgnoreCase(entry.name(), needle) || TextMatch.containsIgnoreCase(entry.id().toString(), needle)) {
                result.add(entry);
            }
        }
        return result;
    }

    /** "custom_multiblocks/crusher_tier_2" -> "crusher:2": a machine's name and version, without folder and suffixes. */
    public static String machineKey(ResourceLocation id) {
        String path = id.getPath();
        String name = path.substring(path.lastIndexOf('/') + 1).toLowerCase(Locale.ROOT);
        String version = "";
        Matcher structure = STRUCTURE_SUFFIX.matcher(name);
        Matcher tier = TIER_SUFFIX.matcher(name);
        Matcher numbered = NUMBER_SUFFIX.matcher(name);
        if (structure.matches()) {
            name = structure.group(1);
            version = structure.group(2);
        } else if (tier.matches()) {
            name = tier.group(1);
            version = tier.group(2);
        } else if (numbered.matches()) {
            name = numbered.group(1);
            version = numbered.group(2);
        }
        Matcher tierBeforeStructure = TIER_SUFFIX.matcher(name);
        if (tierBeforeStructure.matches()) {
            name = tierBeforeStructure.group(1);
            version = tierBeforeStructure.group(2);
        }
        String normalizedVersion = version.replaceAll("[^0-9]", ".").replaceAll("^\\.+|\\.+$", "");
        return name.replaceAll("[^a-z0-9]", "") + ":" + (normalizedVersion.isEmpty() ? "1" : normalizedVersion);
    }
}
