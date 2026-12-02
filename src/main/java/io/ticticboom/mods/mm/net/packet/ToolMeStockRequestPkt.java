package io.ticticboom.mods.mm.net.packet;

import io.ticticboom.mods.mm.builder.me.MeAccess;
import io.ticticboom.mods.mm.builder.me.MeAccessFactory;
import io.ticticboom.mods.mm.net.MMNetwork;
import io.ticticboom.mods.mm.tool.MultiblockToolMenu;
import io.ticticboom.mods.mm.tool.ToolData;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

/**
 * Multiblock tool screen -> server: how much of these items the tool's bound ME network holds, for the material lists.
 * Answered with a {@link ToolMeStockPkt}; empty when the tool's screen isn't open, "Use ME network" is off, or the
 * network can't be reached.
 */
public record ToolMeStockRequestPkt(List<ResourceLocation> items) {
    public static final int MAX_ITEMS = 128;

    public static void encode(ToolMeStockRequestPkt pkt, FriendlyByteBuf buf) {
        int count = Math.min(MAX_ITEMS, pkt.items.size());
        buf.writeVarInt(count);
        for (int i = 0; i < count; i++) buf.writeResourceLocation(pkt.items.get(i));
    }

    public static ToolMeStockRequestPkt decode(FriendlyByteBuf buf) {
        int count = Math.min(MAX_ITEMS, buf.readVarInt());
        List<ResourceLocation> items = new ArrayList<>(count);
        for (int i = 0; i < count; i++) items.add(buf.readResourceLocation());
        return new ToolMeStockRequestPkt(items);
    }

    public static void handle(ToolMeStockRequestPkt pkt, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> {
            ServerPlayer sender = ctx.get().getSender();
            if (sender == null || !(sender.containerMenu instanceof MultiblockToolMenu menu)) return;
            ItemStack tool = sender.getItemInHand(menu.getHand());
            MMNetwork.INSTANCE.send(PacketDistributor.PLAYER.with(() -> sender), new ToolMeStockPkt(stock(sender, tool, pkt.items)));
        });
        ctx.get().setPacketHandled(true);
    }

    private static Map<ResourceLocation, Long> stock(ServerPlayer player, ItemStack tool, List<ResourceLocation> items) {
        Map<ResourceLocation, Long> result = new LinkedHashMap<>();
        if (!ToolData.useMe(tool) || ToolData.network(tool) == null || !MeAccessFactory.supported()) return result;
        MeAccess me = MeAccessFactory.forTool(player, tool);
        if (me == null || !me.reachable()) return result;
        me.refresh();
        for (ResourceLocation id : items) {
            Item item = ForgeRegistries.ITEMS.getValue(id);
            if (item == null || item == Items.AIR) continue;
            long count = me.stock(item);
            if (count > 0) result.put(id, count);
        }
        return result;
    }
}
