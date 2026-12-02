package io.ticticboom.mods.mmtest;

import io.ticticboom.mods.mm.builder.structure.BuildableStructure;
import io.ticticboom.mods.mm.builder.structure.BuildableStructureRegistry;
import io.ticticboom.mods.mm.builder.structure.BuilderStructures;
import io.ticticboom.mods.mm.builder.structure.generated.GeneratedStructures;
import io.ticticboom.mods.mm.builder.structure.variant.VariantRules;
import io.ticticboom.mods.mm.setup.MMRegisters;
import io.ticticboom.mods.mm.tool.ToolData;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraftforge.registries.ForgeRegistries;

/** Generated (resizable) structures resolved from the tool's settings, as the server builds them. */
@GameTestHolder("mmtest")
@PrefixGameTestTemplate(false)
public class GeneratedStructureGameTests {

    @GameTest(template = "empty")
    public static void toolSettingsSizeTheBoiler(GameTestHelper helper) {
        // the boiler only needs Mekanism itself, which the test run has
        var id = GeneratedStructures.BOILER;
        check(helper, GeneratedStructures.get(id) != null, "the boiler should be offered with Mekanism loaded");
        ItemStack tool = MMRegisters.MULTIBLOCK_TOOL.get().getDefaultInstance();
        ToolData.setParam(tool, id, "size", 5);
        ToolData.setParam(tool, id, "height", 8);
        BuildableStructure built = BuilderStructures.resolve(id, tool, BuildableStructureRegistry.SERVER, VariantRules.SERVER);
        check(helper, built != null, "the boiler should resolve");
        check(helper, built.size().getX() == 5 && built.size().getY() == 8 && built.size().getZ() == 5, "expected 5x8x5, got " + built.size());
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void turbineNeedsMekanismGenerators(GameTestHelper helper) {
        boolean generators = ForgeRegistries.BLOCKS.containsKey(new net.minecraft.resources.ResourceLocation("mekanismgenerators", "turbine_casing"));
        check(helper, (GeneratedStructures.get(GeneratedStructures.TURBINE) != null) == generators,
                "the turbine is offered exactly when Mekanism Generators is loaded");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void fileStructuresStillResolve(GameTestHelper helper) {
        ItemStack tool = MMRegisters.MULTIBLOCK_TOOL.get().getDefaultInstance();
        var any = BuildableStructureRegistry.SERVER.all().stream().findFirst();
        check(helper, any.isPresent(), "the test pack ships builder structures");
        check(helper, BuilderStructures.resolve(any.get().id(), tool, BuildableStructureRegistry.SERVER, VariantRules.SERVER) == any.get(),
                "a file structure without variants comes back as it is");
        helper.succeed();
    }

    private static void check(GameTestHelper helper, boolean condition, String message) {
        if (!condition) helper.fail(message);
    }
}
