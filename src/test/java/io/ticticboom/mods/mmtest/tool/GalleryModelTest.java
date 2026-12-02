package io.ticticboom.mods.mmtest.tool;

import io.ticticboom.mods.mm.client.tool.page.GalleryModel;
import io.ticticboom.mods.mm.client.tool.page.GalleryModel.CategoryCount;
import io.ticticboom.mods.mm.client.tool.page.GalleryModel.Entry;
import io.ticticboom.mods.mm.tool.StructureCategories;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GalleryModelTest {

    private static Entry entry(String path, String name, boolean builder) {
        return new Entry(new ResourceLocation("mm", path), name, "mm", builder, new Object());
    }

    private static GalleryModel model(List<Entry> entries, Map<String, String> categories) {
        return new GalleryModel(entries, (id, builder) -> categories.getOrDefault(id.getPath(), StructureCategories.DEFAULT));
    }

    @Test
    void allComesFirstWithTotal() {
        var model = model(List.of(entry("a", "A", true), entry("b", "B", true), entry("c", "C", true)),
                Map.of("a", "Miners", "b", "Reactors", "c", "Miners"));
        List<CategoryCount> categories = model.categories();
        assertEquals(new CategoryCount(GalleryModel.ALL, 3), categories.get(0));
        assertEquals(List.of(new CategoryCount("Miners", 2), new CategoryCount("Reactors", 1)), categories.subList(1, 3));
    }

    @Test
    void defaultCategoryIsLast() {
        var model = model(List.of(entry("a", "A", true), entry("z", "Z", true)), Map.of("z", "Zeta"));
        List<CategoryCount> categories = model.categories();
        assertEquals(new CategoryCount("Zeta", 1), categories.get(1));
        assertEquals(new CategoryCount(StructureCategories.DEFAULT, 1), categories.get(2));
    }

    @Test
    void customMultiblockCopyIsHidden() {
        Entry live = entry("crusher", "Crusher", false);
        Entry copy = entry("custom_multiblocks/crusher", "Crusher", true);
        Entry other = entry("custom_multiblocks/smelter", "Smelter", true);
        var model = model(List.of(live, copy, other), new HashMap<>());
        assertEquals(List.of(live, other), model.visible(GalleryModel.ALL, ""));
    }

    @Test
    void searchMatchesNameOrId() {
        Entry miner = entry("voidminer/voidminer_tier_4", "Verdium Miner", true);
        Entry turbine = entry("nc/turbine", "Industrial Turbine", true);
        var model = model(List.of(miner, turbine), new HashMap<>());
        assertEquals(List.of(miner), model.visible(GalleryModel.ALL, "verdium"));
        assertEquals(List.of(turbine), model.visible(GalleryModel.ALL, "nc/tur"));
    }

    @Test
    void filterKeepsOneCategory() {
        Entry a = entry("a", "A", true);
        Entry b = entry("b", "B", true);
        var model = model(List.of(a, b), Map.of("a", "Miners"));
        assertEquals(List.of(a), model.visible("Miners", ""));
    }

    @Test
    void regroupPicksUpNewCategories() {
        Map<String, String> categories = new HashMap<>();
        Entry a = entry("a", "A", true);
        var model = model(List.of(a), categories);
        categories.put("a", "Miners");
        model.regroup();
        assertEquals(new CategoryCount("Miners", 1), model.categories().get(1));
    }

    @Test
    void emptyModelHasOnlyAllCategory() {
        var model = model(List.of(), new HashMap<>());
        assertEquals(List.of(new CategoryCount(GalleryModel.ALL, 0)), model.categories());
        assertTrue(model.visible(GalleryModel.ALL, "").isEmpty());
    }
}
