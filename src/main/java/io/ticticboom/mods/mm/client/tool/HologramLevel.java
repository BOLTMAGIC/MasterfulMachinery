package io.ticticboom.mods.mm.client.tool;

import io.ticticboom.mods.mm.client.structure.GuiStructureLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.LightLayer;

/**
 * The placement ghosts as a tiny world for the block renderer. Neighbours let it cull faces between ghosts and join
 * connected textures. Light is always full, so ghosts show at night and underground. Each side gets vanilla's shading,
 * so ghosts look like 3D blocks rather than flat panes.
 */
final class HologramLevel extends GuiStructureLevel {
    @Override
    public float getShade(Direction direction, boolean shade) {
        if (!shade) return 1f;
        return switch (direction) {
            case DOWN -> 0.5f;
            case UP -> 1f;
            case NORTH, SOUTH -> 0.8f;
            case EAST, WEST -> 0.6f;
        };
    }

    @Override
    public int getBrightness(LightLayer layer, BlockPos pos) {
        return 15;
    }

    @Override
    public int getRawBrightness(BlockPos pos, int darkening) {
        return 15;
    }
}
