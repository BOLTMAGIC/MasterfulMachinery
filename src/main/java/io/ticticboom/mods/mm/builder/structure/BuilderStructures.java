package io.ticticboom.mods.mm.builder.structure;

import io.ticticboom.mods.mm.builder.structure.generated.GeneratedMachine;
import io.ticticboom.mods.mm.builder.structure.generated.GeneratedStructures;
import io.ticticboom.mods.mm.builder.structure.variant.VariantApply;
import io.ticticboom.mods.mm.builder.structure.variant.VariantRules;
import io.ticticboom.mods.mm.tool.ToolData;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

/**
 * The one place a non-MM structure is looked up for the tool: a generated machine built from the tool's settings, or
 * a structure file; then the tool's variant picks. Build, hologram and screen all go through here so they agree.
 */
public final class BuilderStructures {
    private BuilderStructures() {
    }

    public static boolean exists(ResourceLocation id, BuildableStructureRegistry registry) {
        return GeneratedStructures.get(id) != null || registry.get(id) != null;
    }

    @Nullable
    public static BuildableStructure resolve(ResourceLocation id, ItemStack tool, BuildableStructureRegistry registry, VariantRules rules) {
        GeneratedMachine machine = GeneratedStructures.get(id);
        BuildableStructure base = machine != null ? machine.build(ToolData.params(tool, id)) : registry.get(id);
        return base == null ? null : VariantApply.forTool(base, tool, rules);
    }
}
