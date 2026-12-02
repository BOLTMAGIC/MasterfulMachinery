package io.ticticboom.mods.mm.net.packet;

import io.ticticboom.mods.mm.builder.PortTiers;
import io.ticticboom.mods.mm.builder.TierPrefs;
import io.ticticboom.mods.mm.builder.me.CraftTracker;
import io.ticticboom.mods.mm.builder.structure.BuildableStructureRegistry;
import io.ticticboom.mods.mm.structure.StructureManager;
import io.ticticboom.mods.mm.tool.MultiblockToolItem;
import io.ticticboom.mods.mm.tool.MultiblockToolMenu;
import io.ticticboom.mods.mm.tool.ToolData;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.network.NetworkEvent;
import org.jetbrains.annotations.Nullable;

import java.util.Map;
import java.util.function.Predicate;
import java.util.function.Supplier;

/**
 * Multiblock tool screen -> server: select a structure ({@code key} = its id), set a preferred port tier
 * ({@code key} = a {@link PortTiers#key}, {@code value} = the tier), toggle the ME network options
 * and instant-build options ({@code value} nonzero = on), or forget the bound network, on the held tool.
 */
public record ToolSettingsPkt(Action action, String key, int value) {
    public enum Action { SELECT_STRUCTURE, SET_TIER, SET_USE_ME, SET_AUTOCRAFT, FORGET_NETWORK, SET_INSTANT_BUILD, SET_VARIANT, SET_PARAM }

    /** {@link Action#SELECT_STRUCTURE} value for another mod's structure; 0 selects an MM structure. */
    public static final int BUILDER_STRUCTURE = 1;

    public static void encode(ToolSettingsPkt pkt, FriendlyByteBuf buf) {
        buf.writeEnum(pkt.action);
        buf.writeUtf(pkt.key, 256);
        buf.writeVarInt(pkt.value);
    }

    public static ToolSettingsPkt decode(FriendlyByteBuf buf) {
        return new ToolSettingsPkt(buf.readEnum(Action.class), buf.readUtf(256), buf.readVarInt());
    }

    public static void handle(ToolSettingsPkt pkt, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> {
            ServerPlayer sender = ctx.get().getSender();
            if (sender == null) {
                return;
            }
            // the tool whose screen is open, else whichever tool is held
            ItemStack tool = sender.containerMenu instanceof MultiblockToolMenu menu
                    ? sender.getItemInHand(menu.getHand()) : ToolRotatePkt.heldTool(sender);
            apply(sender, tool, pkt.action, pkt.key, pkt.value);
        });
        ctx.get().setPacketHandled(true);
    }

    /**
     * {@link #apply(ItemStack, Action, String, int, Predicate, Map)} for player's tool, against the loaded structures and
     * registered tiers. Forgetting the network or turning auto-craft off also forgets player's tracked crafts (and hides
     * the HUD): the way out of a craft stuck on a network that is gone for good.
     */
    public static boolean apply(ServerPlayer player, @Nullable ItemStack tool, Action action, String key, int value) {
        if (!apply(tool, action, key, value, StructureManager.STRUCTURES::containsKey,
                id -> io.ticticboom.mods.mm.builder.structure.BuilderStructures.exists(id, BuildableStructureRegistry.SERVER),
                PortTiers.registeredMaxTiers())) {
            return false;
        }
        if (action == Action.FORGET_NETWORK || (action == Action.SET_AUTOCRAFT && value == 0)) {
            CraftTracker.clear(player);
        }
        return true;
    }

    /**
     * Checks a request and writes it to the tool.
     *
     * @param structureExists which structure ids may be selected
     * @param maxTierByKey    the tier keys that may be set, with the highest tier each has
     * @return true when the request was valid and stored
     */
    public static boolean apply(@Nullable ItemStack tool, Action action, String key, int value,
                                Predicate<ResourceLocation> structureExists, Map<String, Integer> maxTierByKey) {
        return apply(tool, action, key, value, structureExists, id -> false, maxTierByKey);
    }

    /**
     * As above; for {@link Action#SELECT_STRUCTURE} a {@code value} of {@link #BUILDER_STRUCTURE} selects another mod's
     * structure (checked with {@code builderStructureExists}) instead of an MM one.
     */
    public static boolean apply(@Nullable ItemStack tool, Action action, String key, int value,
                                Predicate<ResourceLocation> structureExists, Predicate<ResourceLocation> builderStructureExists,
                                Map<String, Integer> maxTierByKey) {
        if (tool == null || !(tool.getItem() instanceof MultiblockToolItem)) {
            return false;
        }
        switch (action) {
            case SELECT_STRUCTURE -> {
                ResourceLocation id = ResourceLocation.tryParse(key);
                if (id == null) {
                    return false;
                }
                if (value == BUILDER_STRUCTURE) {
                    if (!builderStructureExists.test(id)) {
                        return false;
                    }
                    ToolData.setBuilderStructure(tool, id);
                    return true;
                }
                if (!structureExists.test(id)) {
                    return false;
                }
                ToolData.setStructure(tool, id);
                return true;
            }
            case SET_TIER -> {
                int tier = TierPrefs.validate(maxTierByKey, key, value);
                if (tier == TierPrefs.REJECTED) {
                    return false;
                }
                TierPrefs prefs = ToolData.tiers(tool);
                prefs.set(key, tier);
                ToolData.setTiers(tool, prefs);
                return true;
            }
            case SET_USE_ME -> {
                ToolData.setUseMe(tool, value != 0);
                return true;
            }
            case SET_AUTOCRAFT -> {
                ToolData.setAutoCraft(tool, value != 0);
                return true;
            }
            case SET_INSTANT_BUILD -> {
                ToolData.setInstantBuild(tool, value != 0);
                return true;
            }
            case FORGET_NETWORK -> {
                ToolData.setNetwork(tool, null);
                return true;
            }
            case SET_PARAM -> {
                // key = "structure|setting", value = the setting's value (checked against the machine's setting)
                String[] parts = key.split("\\|", -1);
                if (parts.length != 2) return false;
                ResourceLocation structure = ResourceLocation.tryParse(parts[0]);
                var machine = structure == null ? null : io.ticticboom.mods.mm.builder.structure.generated.GeneratedStructures.get(structure);
                if (machine == null) return false;
                for (var param : machine.generator().params()) {
                    if (!param.key().equals(parts[1])) continue;
                    if (param.value(java.util.Map.of(parts[1], value)) != value) return false;
                    ToolData.setParam(tool, structure, parts[1], value);
                    return true;
                }
                return false;
            }
            case SET_VARIANT -> {
                // key = "structure|category|block" (block empty = none), value = count (-1 = share the slots)
                String[] parts = key.split("\\|", -1);
                if (parts.length != 3 || parts[1].isEmpty() || parts[1].length() > 64) return false;
                ResourceLocation structure = ResourceLocation.tryParse(parts[0]);
                ResourceLocation block = parts[2].isEmpty() ? null : ResourceLocation.tryParse(parts[2]);
                if (structure == null || (!parts[2].isEmpty() && block == null)) return false;
                if (value < io.ticticboom.mods.mm.builder.structure.variant.VariantDistribution.AUTO || value > 64) return false;
                ToolData.setVariant(tool, structure, parts[1], block, value);
                return true;
            }
        }
        return false;
    }
}
