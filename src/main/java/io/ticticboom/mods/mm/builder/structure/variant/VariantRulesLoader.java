package io.ticticboom.mods.mm.builder.structure.variant;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;
import org.jetbrains.annotations.NotNull;

import java.util.Map;
import java.util.TreeMap;

/** Loads {@code data/<ns>/structure_builder/variants/*.json} into {@link VariantRules#SERVER}, in id order. */
public class VariantRulesLoader extends SimpleJsonResourceReloadListener {
    public VariantRulesLoader() {
        super(new Gson(), "structure_builder/variants");
    }

    @Override
    protected void apply(@NotNull Map<ResourceLocation, JsonElement> files, @NotNull ResourceManager resourceManager,
                         @NotNull ProfilerFiller profiler) {
        JsonArray rules = new JsonArray();
        new TreeMap<>(files).values().forEach(rules::add);
        VariantRules.SERVER.replace(rules);
    }
}
