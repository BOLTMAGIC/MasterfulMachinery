package io.ticticboom.mods.mmtest.tool;

import com.google.gson.JsonParser;
import io.ticticboom.mods.mm.builder.structure.variant.VariantRule;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class VariantRuleTest {
    private static final String JSON = """
            {
              "structures": ["mm:voidminer/voidminer_tier*"],
              "slot": "voidminers:null_modifier",
              "categories": [
                {"name": "Item", "blocks": ["voidminers:rubetine_item_modifier", "voidminers:aurantium_item_modifier"]},
                {"name": "Energy", "blocks": ["nomod:thing"]}
              ]
            }""";

    private static VariantRule rule() {
        return VariantRule.parse(JsonParser.parseString(JSON).getAsJsonObject());
    }

    @Test
    void parsesCategoriesInOrder() {
        VariantRule rule = rule();
        assertEquals(new ResourceLocation("voidminers", "null_modifier"), rule.slot());
        assertEquals(List.of("Item", "Energy"), rule.categories().stream().map(VariantRule.Category::name).toList());
        assertEquals(new ResourceLocation("voidminers", "aurantium_item_modifier"), rule.categories().get(0).blocks().get(1));
    }

    @Test
    void globMatchesTiers() {
        VariantRule rule = rule();
        assertTrue(rule.matches(new ResourceLocation("mm", "voidminer/voidminer_tier3_citrinetine")));
        assertFalse(rule.matches(new ResourceLocation("mm", "voidminer/solarpanel_tier_3_citrinetine")));
    }

    @Test
    void unknownIdsAreKept() {
        // parsing needs no registries; ids for missing mods are skipped later, when blocks are looked up
        assertEquals(new ResourceLocation("nomod", "thing"), rule().categories().get(1).blocks().get(0));
    }
}
