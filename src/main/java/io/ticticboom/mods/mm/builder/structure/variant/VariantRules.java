package io.ticticboom.mods.mm.builder.structure.variant;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import io.ticticboom.mods.mm.Ref;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * The variant rules in effect: {@link #SERVER} from the datapacks, {@link #CLIENT} as the server last sent them. The raw
 * JSON is kept for the sync packet; the client parses the same text.
 */
public final class VariantRules {
    public static final VariantRules SERVER = new VariantRules();
    public static final VariantRules CLIENT = new VariantRules();

    private volatile List<VariantRule> rules = List.of();
    private volatile String json = "[]";

    private VariantRules() {
    }

    /** The first rule whose structure patterns match {@code structureId}, or null. */
    @Nullable
    public VariantRule ruleFor(ResourceLocation structureId) {
        for (VariantRule rule : rules) {
            if (rule.matches(structureId)) return rule;
        }
        return null;
    }

    public List<VariantRule> all() {
        return rules;
    }

    /** All rules as one JSON array, for the client. */
    public String json() {
        return json;
    }

    public void replace(JsonArray rawRules) {
        List<VariantRule> parsed = new ArrayList<>();
        JsonArray kept = new JsonArray();
        for (JsonElement element : rawRules) {
            try {
                parsed.add(VariantRule.parse(element.getAsJsonObject()));
                kept.add(element);
            } catch (Exception e) {
                Ref.LOG.warn("Skipping invalid structure builder variant rule {}: {}", element, e.toString());
            }
        }
        this.rules = List.copyOf(parsed);
        this.json = kept.toString();
    }

    /** From the sync packet. */
    public void replace(String rawJson) {
        try {
            replace(JsonParser.parseString(rawJson).getAsJsonArray());
        } catch (Exception e) {
            Ref.LOG.warn("Invalid structure builder variant rules from the server: {}", e.toString());
            replace(new JsonArray());
        }
    }
}
