package io.ticticboom.mods.mm.net.packet;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.network.NetworkEvent;
import org.jetbrains.annotations.Nullable;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Supplier;

/** Server -> multiblock tool screen: the bound ME network's stock of the items a {@link ToolMeStockRequestPkt} asked for. */
public record ToolMeStockPkt(Map<ResourceLocation, Long> stock) {
    @Nullable
    private static Consumer<Map<ResourceLocation, Long>> clientHandler;

    /** Set by the client side; common code never touches client classes. */
    public static void setClientHandler(Consumer<Map<ResourceLocation, Long>> handler) {
        clientHandler = handler;
    }

    public static void encode(ToolMeStockPkt pkt, FriendlyByteBuf buf) {
        int count = Math.min(ToolMeStockRequestPkt.MAX_ITEMS, pkt.stock.size());
        buf.writeVarInt(count);
        int written = 0;
        for (Map.Entry<ResourceLocation, Long> entry : pkt.stock.entrySet()) {
            if (written++ >= count) break;
            buf.writeResourceLocation(entry.getKey());
            buf.writeVarLong(entry.getValue());
        }
    }

    public static ToolMeStockPkt decode(FriendlyByteBuf buf) {
        int count = Math.min(ToolMeStockRequestPkt.MAX_ITEMS, buf.readVarInt());
        Map<ResourceLocation, Long> stock = new LinkedHashMap<>();
        for (int i = 0; i < count; i++) stock.put(buf.readResourceLocation(), buf.readVarLong());
        return new ToolMeStockPkt(stock);
    }

    public static void handle(ToolMeStockPkt pkt, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> {
            if (clientHandler != null) clientHandler.accept(pkt.stock);
        });
        ctx.get().setPacketHandled(true);
    }
}
