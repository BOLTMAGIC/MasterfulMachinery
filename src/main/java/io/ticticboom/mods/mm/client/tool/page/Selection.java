package io.ticticboom.mods.mm.client.tool.page;

import io.ticticboom.mods.mm.builder.structure.BuildableStructure;
import io.ticticboom.mods.mm.structure.StructureModel;
import net.minecraft.network.chat.Component;
import org.jetbrains.annotations.Nullable;

/** The tool's selected structure: an MM structure ({@code model}) or another mod's ({@code builder}), never both. */
public record Selection(GalleryModel.Entry entry, @Nullable StructureModel model, @Nullable BuildableStructure builder) {

    public static Selection of(GalleryModel.Entry entry) {
        if (entry.structure() instanceof BuildableStructure structure) return new Selection(entry, null, structure);
        return new Selection(entry, (StructureModel) entry.structure(), null);
    }

    public Component name() {
        return builder != null ? builder.displayName() : Component.literal(entry.name());
    }
}
