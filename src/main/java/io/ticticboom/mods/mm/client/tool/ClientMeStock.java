package io.ticticboom.mods.mm.client.tool;

import io.ticticboom.mods.mm.net.MMNetwork;
import io.ticticboom.mods.mm.net.packet.ToolMeStockPkt;
import io.ticticboom.mods.mm.net.packet.ToolMeStockRequestPkt;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The client's copy of the bound ME network's stock for the items the tool screen's material lists show. Refreshed by
 * asking the server ({@link ToolMeStockRequestPkt}) about once a second while a list is drawn; empty until the first
 * answer, and whenever the tool can't use a network.
 */
public final class ClientMeStock {
    private static final int REQUEST_TICKS = 20;
    private static Map<Item, Long> stock = Map.of();
    private static Set<Item> lastAsked = Set.of();
    private static long lastRequestTick = Long.MIN_VALUE;

    private ClientMeStock() {
    }

    public static Map<Item, Long> get() {
        return stock;
    }

    /** From {@link ToolMeStockPkt}. */
    public static void accept(Map<ResourceLocation, Long> received) {
        Map<Item, Long> next = new HashMap<>();
        received.forEach((id, count) -> {
            Item item = ForgeRegistries.ITEMS.getValue(id);
            if (item != null) next.put(item, count);
        });
        stock = Map.copyOf(next);
    }

    /** Asks for these items when the last request is a second old or asked about different items. */
    public static void requestIfDue(Collection<Item> items) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || items.isEmpty()) return;
        long now = mc.level.getGameTime();
        Set<Item> asked = new LinkedHashSet<>(items);
        if (asked.equals(lastAsked) && now - lastRequestTick < REQUEST_TICKS && now >= lastRequestTick) return;
        lastAsked = asked;
        lastRequestTick = now;
        List<ResourceLocation> ids = new ArrayList<>();
        for (Item item : asked) {
            ResourceLocation id = ForgeRegistries.ITEMS.getKey(item);
            if (id != null && ids.size() < ToolMeStockRequestPkt.MAX_ITEMS) ids.add(id);
        }
        MMNetwork.INSTANCE.sendToServer(new ToolMeStockRequestPkt(ids));
    }

    /** Hooks the reply packet up; called once from client setup. */
    public static void register() {
        ToolMeStockPkt.setClientHandler(ClientMeStock::accept);
    }
}
