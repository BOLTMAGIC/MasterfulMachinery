package io.ticticboom.mods.mm.builder.structure.variant;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/**
 * One {@code structure_builder/variants/*.json} file: for the builder structures whose ids match {@code structures}
 * ({@code *} is a wildcard), the positions holding {@code slot} are variant slots, and {@code categories} (in order)
 * offer the blocks that may go there (in tier order). Ids are kept as written: blocks of mods that aren't loaded are
 * skipped when the rule is used, not here.
 */
public record VariantRule(List<String> structures, ResourceLocation slot, List<Category> categories) {

    public record Category(String name, List<ResourceLocation> blocks) {
    }

    public static VariantRule parse(JsonObject json) {
        List<String> structures = new ArrayList<>();
        JsonElement ids = json.get("structures");
        if (ids != null && ids.isJsonArray()) {
            for (JsonElement id : ids.getAsJsonArray()) structures.add(id.getAsString());
        } else if (ids != null) {
            structures.add(ids.getAsString());
        }
        ResourceLocation slot = ResourceLocation.tryParse(json.get("slot").getAsString());
        if (slot == null) throw new IllegalArgumentException("Invalid slot block: " + json.get("slot"));
        List<Category> categories = new ArrayList<>();
        for (JsonElement element : json.getAsJsonArray("categories")) {
            JsonObject category = element.getAsJsonObject();
            List<ResourceLocation> blocks = new ArrayList<>();
            for (JsonElement block : category.getAsJsonArray("blocks")) {
                ResourceLocation id = ResourceLocation.tryParse(block.getAsString());
                if (id != null) blocks.add(id);
            }
            categories.add(new Category(category.get("name").getAsString(), List.copyOf(blocks)));
        }
        return new VariantRule(List.copyOf(structures), slot, List.copyOf(categories));
    }

    /** Whether one of {@code structures} matches this structure id ({@code *} matches anything). */
    public boolean matches(ResourceLocation structureId) {
        String id = structureId.toString();
        for (String glob : structures) {
            StringBuilder regex = new StringBuilder();
            for (String part : glob.split("\\*", -1)) {
                if (!regex.isEmpty()) regex.append(".*");
                regex.append(Pattern.quote(part));
            }
            if (id.matches(regex.toString())) return true;
        }
        return false;
    }
}
