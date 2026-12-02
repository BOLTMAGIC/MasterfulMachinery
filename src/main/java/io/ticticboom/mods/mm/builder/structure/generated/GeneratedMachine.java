package io.ticticboom.mods.mm.builder.structure.generated;

import io.ticticboom.mods.mm.builder.structure.BuildableStructure;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Vec3i;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraftforge.registries.ForgeRegistries;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** A generated machine: its generator and which block each role is. Offered only when every block exists. */
public record GeneratedMachine(ResourceLocation id, StructureGenerator generator, Map<Role, ResourceLocation> blocks) {

    @Nullable
    private static Block block(ResourceLocation id) {
        Block block = ForgeRegistries.BLOCKS.getValue(id);
        return block == null || block == Blocks.AIR ? null : block;
    }

    public boolean available() {
        for (ResourceLocation block : blocks.values()) if (block(block) == null) return false;
        return true;
    }

    /** The machine built from these settings (missing settings take their defaults). */
    public BuildableStructure build(Map<String, Integer> values) {
        Map<BlockPos, Role> layout = generator.layout(values);
        List<BuildableStructure.Placement> placements = new ArrayList<>(layout.size());
        int maxX = 0, maxY = 0, maxZ = 0;
        for (Map.Entry<BlockPos, Role> entry : layout.entrySet()) {
            Block block = block(blocks.get(entry.getValue()));
            if (block == null) continue;
            BlockPos pos = entry.getKey();
            placements.add(new BuildableStructure.Placement(pos, block.defaultBlockState()));
            maxX = Math.max(maxX, pos.getX());
            maxY = Math.max(maxY, pos.getY());
            maxZ = Math.max(maxZ, pos.getZ());
        }
        return BuildableStructure.of(id, new Vec3i(maxX + 1, maxY + 1, maxZ + 1), placements);
    }
}
