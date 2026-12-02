package io.ticticboom.mods.mm.builder.structure.variant;

import io.ticticboom.mods.mm.builder.structure.BuildableStructure;
import io.ticticboom.mods.mm.builder.structure.variant.VariantDistribution.Choice;
import io.ticticboom.mods.mm.tool.ToolData;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraftforge.registries.ForgeRegistries;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

/**
 * A builder structure with its variant slots filled from the tool's choices. The slots are the positions holding the
 * rule's slot block, in y, x, z order; see {@link VariantDistribution} for which pick goes where. Without a rule or
 * picks the structure comes back unchanged (the same object).
 */
public final class VariantApply {
    private static final Comparator<BlockPos> SLOT_ORDER =
            Comparator.<BlockPos>comparingInt(pos -> pos.getY()).thenComparingInt(pos -> pos.getX()).thenComparingInt(pos -> pos.getZ());

    private VariantApply() {
    }

    /** The structure as the tool would build it, with the rules on this side (server or client). */
    public static BuildableStructure forTool(BuildableStructure structure, ItemStack tool, VariantRules rules) {
        VariantRule rule = rules.ruleFor(structure.id());
        if (rule == null) return structure;
        return apply(structure, rule, ToolData.variants(tool, structure.id()));
    }

    /** A rule's category blocks that exist in this game, in tier order. */
    public static List<Block> blocks(VariantRule.Category category) {
        List<Block> blocks = new ArrayList<>();
        for (ResourceLocation id : category.blocks()) {
            Block block = resolve(id);
            if (block != null) blocks.add(block);
        }
        return blocks;
    }

    @Nullable
    public static Block resolve(ResourceLocation id) {
        Block block = ForgeRegistries.BLOCKS.getValue(id);
        return block == null || block == Blocks.AIR ? null : block;
    }

    /** How many variant slots the structure has: the positions holding the rule's slot block. */
    public static int slotCount(BuildableStructure structure, VariantRule rule) {
        Block slot = resolve(rule.slot());
        if (slot == null) return 0;
        int count = 0;
        for (BuildableStructure.Placement placement : structure.blocks()) {
            if (placement.state().is(slot)) count++;
        }
        return count;
    }

    /** The picks in category order, as blocks of this game; a pick of a block that doesn't exist counts as none. */
    public static List<Choice<Block>> choices(VariantRule rule, Map<String, Choice<ResourceLocation>> picked) {
        List<Choice<Block>> choices = new ArrayList<>();
        for (VariantRule.Category category : rule.categories()) {
            Choice<ResourceLocation> pick = picked.get(category.name());
            if (pick == null || pick.block() == null || !category.blocks().contains(pick.block())) continue;
            Block block = resolve(pick.block());
            if (block != null) choices.add(new Choice<>(block, pick.count()));
        }
        return choices;
    }

    public static BuildableStructure apply(BuildableStructure structure, VariantRule rule,
                                           Map<String, Choice<ResourceLocation>> picked) {
        Block slot = resolve(rule.slot());
        List<Choice<Block>> choices = choices(rule, picked);
        if (slot == null || choices.isEmpty()) return structure;
        List<BlockPos> slots = new ArrayList<>();
        for (BuildableStructure.Placement placement : structure.blocks()) {
            if (placement.state().is(slot)) slots.add(placement.pos());
        }
        if (slots.isEmpty()) return structure;
        slots.sort(SLOT_ORDER);
        List<@Nullable Block> filled = VariantDistribution.assign(slots.size(), choices).slots();
        Map<BlockPos, Block> replace = new java.util.HashMap<>();
        for (int i = 0; i < slots.size(); i++) {
            if (filled.get(i) != null) replace.put(slots.get(i), filled.get(i));
        }
        List<BuildableStructure.Placement> blocks = new ArrayList<>(structure.blockCount());
        for (BuildableStructure.Placement placement : structure.blocks()) {
            Block block = replace.get(placement.pos());
            blocks.add(block == null ? placement : new BuildableStructure.Placement(placement.pos(), block.defaultBlockState()));
        }
        return BuildableStructure.of(structure.id(), structure.size(), blocks);
    }
}
