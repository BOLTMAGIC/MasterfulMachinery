package io.ticticboom.mods.mmtest;

import com.google.gson.JsonParser;
import io.ticticboom.mods.mm.builder.structure.BuildableStructure;
import io.ticticboom.mods.mm.builder.structure.variant.VariantApply;
import io.ticticboom.mods.mm.builder.structure.variant.VariantDistribution;
import io.ticticboom.mods.mm.builder.structure.variant.VariantDistribution.Choice;
import io.ticticboom.mods.mm.builder.structure.variant.VariantRule;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Vec3i;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Variant slots (e.g. Void Miner modifiers) filled from the tool's picks. */
@GameTestHolder("mmtest")
@PrefixGameTestTemplate(false)
public class VariantGameTests {
    private static final String TEMPLATE = "empty";
    private static final ResourceLocation ID = new ResourceLocation("mmtest", "variant_test");
    private static final int AUTO = VariantDistribution.AUTO;

    private static VariantRule rule(String extraCategory) {
        return VariantRule.parse(JsonParser.parseString("""
                {"structures": ["mmtest:variant_*"], "slot": "minecraft:glass", "categories": [
                  {"name": "A", "blocks": ["minecraft:stone", "minecraft:dirt"]},
                  {"name": "B", "blocks": ["minecraft:sand"]}%s
                ]}""".formatted(extraCategory)).getAsJsonObject());
    }

    /** A frame of bricks with glass at four slot positions (y, x, z order: (0,0,0) (2,0,0) (0,1,0) (2,1,0)). */
    private static BuildableStructure structure() {
        List<BuildableStructure.Placement> blocks = new ArrayList<>();
        blocks.add(new BuildableStructure.Placement(new BlockPos(1, 0, 0), Blocks.BRICKS.defaultBlockState()));
        for (BlockPos slot : List.of(new BlockPos(2, 1, 0), new BlockPos(0, 0, 0), new BlockPos(2, 0, 0), new BlockPos(0, 1, 0))) {
            blocks.add(new BuildableStructure.Placement(slot, Blocks.GLASS.defaultBlockState()));
        }
        return BuildableStructure.of(ID, new Vec3i(3, 2, 1), blocks);
    }

    private static Block at(BuildableStructure structure, BlockPos pos) {
        for (BuildableStructure.Placement placement : structure.blocks()) {
            if (placement.pos().equals(pos)) return placement.state().getBlock();
        }
        return Blocks.AIR;
    }

    @GameTest(template = TEMPLATE)
    public static void choicesReplaceSlots(GameTestHelper helper) {
        var picks = Map.of(
                "A", new Choice<>(new ResourceLocation("minecraft", "stone"), AUTO),
                "B", new Choice<>(new ResourceLocation("minecraft", "sand"), AUTO));
        BuildableStructure built = VariantApply.apply(structure(), rule(""), picks);
        check(helper, VariantApply.slotCount(structure(), rule("")) == 4, "expected 4 slots");
        // 4 slots shared by A and B, filled in y, x, z order
        check(helper, at(built, new BlockPos(0, 0, 0)) == Blocks.STONE, "slot 1 should be stone");
        check(helper, at(built, new BlockPos(2, 0, 0)) == Blocks.STONE, "slot 2 should be stone");
        check(helper, at(built, new BlockPos(0, 1, 0)) == Blocks.SAND, "slot 3 should be sand");
        check(helper, at(built, new BlockPos(2, 1, 0)) == Blocks.SAND, "slot 4 should be sand");
        check(helper, at(built, new BlockPos(1, 0, 0)) == Blocks.BRICKS, "other blocks stay");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void noChoiceKeepsTheFile(GameTestHelper helper) {
        BuildableStructure file = structure();
        check(helper, VariantApply.apply(file, rule(""), Map.of()) == file, "no picks: the same structure");
        var none = Map.of("A", new Choice<ResourceLocation>(null, AUTO));
        check(helper, VariantApply.apply(file, rule(""), none) == file, "only 'none' picks: the same structure");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void unknownBlocksAreSkipped(GameTestHelper helper) {
        BuildableStructure file = structure();
        VariantRule rule = rule(", {\"name\": \"C\", \"blocks\": [\"nomod:thing\"]}");
        var picks = Map.of("C", new Choice<>(new ResourceLocation("nomod", "thing"), 2));
        check(helper, VariantApply.apply(file, rule, picks) == file, "a block of a missing mod changes nothing");
        check(helper, VariantApply.blocks(rule.categories().get(2)).isEmpty(), "the category offers nothing");
        helper.succeed();
    }

    private static void check(GameTestHelper helper, boolean condition, String message) {
        if (!condition) helper.fail(message);
    }
}
