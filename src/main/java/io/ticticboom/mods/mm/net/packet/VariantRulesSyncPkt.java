package io.ticticboom.mods.mm.net.packet;

import io.ticticboom.mods.mm.builder.structure.variant.VariantRules;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/** Server -> client: the structure builder variant rules, as the JSON array the server loaded. */
public record VariantRulesSyncPkt(String json) {
    public static final int MAX_CHARS = 262_144;

    public static void encode(VariantRulesSyncPkt pkt, FriendlyByteBuf buf) {
        buf.writeUtf(pkt.json.length() > MAX_CHARS ? "[]" : pkt.json, MAX_CHARS);
    }

    public static VariantRulesSyncPkt decode(FriendlyByteBuf buf) {
        return new VariantRulesSyncPkt(buf.readUtf(MAX_CHARS));
    }

    public static void handle(VariantRulesSyncPkt pkt, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> VariantRules.CLIENT.replace(pkt.json));
        ctx.get().setPacketHandled(true);
    }
}
