package io.ticticboom.mods.mmtest.tool;

import io.ticticboom.mods.mm.client.tool.page.GalleryModel.Entry;
import io.ticticboom.mods.mm.client.tool.page.StructureFamilies;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

class StructureFamiliesTest {

    private static Entry builder(String path) {
        return new Entry(new ResourceLocation("mm", path), path, "mm", true, new Object());
    }

    /** Families keyed by folder only, so ordering and stepping are tested apart from the user's familyKey. */
    private static StructureFamilies byFolder(List<Entry> entries) {
        return new StructureFamilies(entries, e -> e.id().getPath().substring(0, Math.max(0, e.id().getPath().lastIndexOf('/'))));
    }

    // ---- familyKey (written by the user) ----

    @Test
    void voidMinerTiersShareAFamily() {
        String t3 = StructureFamilies.familyKey(builder("voidminer/voidminer_tier_3_citrinetine"));
        String t4 = StructureFamilies.familyKey(builder("voidminer/voidminer_tier_4_verdium"));
        assertNotNull(t3);
        assertEquals(t3, t4);
    }

    @Test
    void differentFoldersDoNotMix() {
        assertNotEquals(StructureFamilies.familyKey(builder("a/x_tier_1")), StructureFamilies.familyKey(builder("b/x_tier_1")));
    }

    // ---- ordering and stepping ----

    @Test
    void orderIsNumericNotAlphabetic() {
        Entry t2 = builder("f/x_tier_2");
        Entry t10 = builder("f/x_tier_10");
        Entry t9 = builder("f/x_tier_9");
        var families = byFolder(List.of(t2, t10, t9));
        assertEquals(new StructureFamilies.Position(1, 3), families.position(t2));
        assertEquals(new StructureFamilies.Position(2, 3), families.position(t9));
        assertEquals(new StructureFamilies.Position(3, 3), families.position(t10));
    }

    @Test
    void stepWrapsAround() {
        Entry t1 = builder("f/x_tier_1");
        Entry t2 = builder("f/x_tier_2");
        Entry t3 = builder("f/x_tier_3");
        var families = byFolder(List.of(t3, t1, t2));
        assertEquals(t2, families.step(t1, 1));
        assertEquals(t1, families.step(t3, 1));
        assertEquals(t3, families.step(t1, -1));
    }

    @Test
    void singleMemberHasNoNavigation() {
        Entry alone = builder("solo/thing_tier_1");
        Entry keyless = builder("no_folder");
        var families = new StructureFamilies(List.of(alone, keyless),
                e -> e == keyless ? null : "solo");
        assertNull(families.position(alone));
        assertNull(families.position(keyless));
        assertEquals(alone, families.step(alone, 1));
    }
}
