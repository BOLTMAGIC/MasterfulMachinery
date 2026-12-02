package io.ticticboom.mods.mm.client.tool.page;

import io.ticticboom.mods.mm.builder.TierPrefs;
import io.ticticboom.mods.mm.client.tool.ToolMaterialsTab;
import io.ticticboom.mods.mm.client.util.CountFormat;
import io.ticticboom.mods.mm.client.util.TextRenderUtil;
import io.ticticboom.mods.mm.config.MMConfigSetup;
import io.ticticboom.mods.mm.networklink.NetworkLink;
import io.ticticboom.mods.mm.tool.MultiblockToolMenu;
import io.ticticboom.mods.mm.tool.ToolData;
import io.ticticboom.mods.mm.tool.ToolEnergy;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.function.Supplier;

/**
 * The Store tab, in a compact window of its own size, like a chest: on the left the tool's 54-slot store with its FE
 * bar, the ME line and the player inventory under it (the off hand beside the hotbar); on the right, as tall as that
 * column, what the selected structure still lacks. The header ("Selected: ... · Missing: n") sits in the window's
 * title row. The only page that shows slots; on every other page they are moved off screen.
 */
public class StorePage implements ToolPage {
    public static final int SLOT = 18;
    private static final int COLUMNS = 9;
    private static final int GRID_WIDTH = COLUMNS * SLOT;
    private static final int STORE_HEIGHT = MultiblockToolMenu.STORE_SLOTS / COLUMNS * SLOT;
    private static final int INVENTORY_HEIGHT = 76;
    private static final int FE_WIDTH = 10;
    private static final int GAP = 4;
    private static final int HEADER = 12;
    private static final int ME_HEIGHT = 11;
    private static final int MATERIALS_WIDTH = 196;

    private final Font font;
    private final MultiblockToolMenu menu;
    private final Supplier<ItemStack> tool;
    private final Supplier<@Nullable Selection> selection;
    private final ToolMaterialsTab materials;

    private int x;
    private int y;
    private int width;
    private int height;
    private int storeY;
    private int feX;
    private int materialsX;
    private int inventoryX;
    private int inventoryY;

    public StorePage(Font font, MultiblockToolMenu menu, TierPrefs prefs, Supplier<ItemStack> tool,
                     Supplier<@Nullable Selection> selection) {
        this.font = font;
        this.menu = menu;
        this.tool = tool;
        this.selection = selection;
        this.materials = new ToolMaterialsTab(font, menu, prefs, true);
    }

    /** The page's own width: the store column with its FE bar, then the materials list. */
    public static int preferredWidth() {
        return GRID_WIDTH + GAP + FE_WIDTH + 6 + MATERIALS_WIDTH;
    }

    /** The page's own height: header, store, the ME line and the inventory. */
    public static int preferredHeight() {
        return HEADER + STORE_HEIGHT + GAP + ME_HEIGHT + 2 + INVENTORY_HEIGHT;
    }

    @Override
    public void setBounds(int x, int y, int width, int height) {
        this.x = x;
        this.y = y;
        this.width = width;
        this.height = height;
        this.storeY = y + HEADER;
        this.feX = x + GRID_WIDTH + GAP;
        this.inventoryX = x;
        // the inventory under the store, the ME line between them
        this.inventoryY = storeY + STORE_HEIGHT + GAP + ME_HEIGHT + 2;
        this.materialsX = feX + FE_WIDTH + 6;
        materials.setBounds(materialsX + 2, storeY + 2, x + width - materialsX - 4, y + height - storeY - 4);
    }

    /** Puts the store, the inventory and (when the tool is held there) the off hand in place; GUI-relative. */
    public void placeSlots(int leftPos, int topPos) {
        int store = MultiblockToolMenu.STORE_SLOTS;
        for (int i = 0; i < store; i++) {
            menu.moveSlot(i, x - leftPos + 1 + (i % COLUMNS) * SLOT, storeY - topPos + 1 + (i / COLUMNS) * SLOT);
        }
        for (int i = 0; i < 36; i++) {
            int slotX = inventoryX - leftPos + 1 + (i % COLUMNS) * SLOT;
            int slotY = inventoryY - topPos + (i < 27 ? 1 + (i / COLUMNS) * SLOT : 59);
            menu.moveSlot(store + i, slotX, slotY);
        }
        if (hasOffhand()) menu.moveSlot(store + 36, offhandX() - leftPos + 1, inventoryY - topPos + 59);
    }

    private boolean hasOffhand() {
        return menu.slots.size() > MultiblockToolMenu.STORE_SLOTS + 36;
    }

    // beside the hotbar, under the FE bar
    private int offhandX() {
        return feX;
    }

    @Override
    public ToolMaterialsTab materials() {
        return materials;
    }

    @Override
    public void render(GuiGraphics gfx, int mouseX, int mouseY, float partialTick) {
        Selection current = selection.get();
        materials.refresh(current == null ? null : current.model(), current == null ? null : current.builder());
        int missing = materials.missingCount();
        Component count = Component.literal(String.valueOf(missing))
                .withStyle(Style.EMPTY.withColor((missing > 0 ? ToolGui.RED : ToolGui.DARK_GREEN) & 0xFFFFFF));
        Component header = current == null ? Component.translatable("tooltip.mm.structure_builder.no_structure")
                : Component.translatable("gui.mm.tool.store.header", current.name(), count);
        TextRenderUtil.drawClipped(gfx, font, header, x, y + 2, width, ToolGui.TITLE);

        for (int i = 0; i < MultiblockToolMenu.STORE_SLOTS; i++) {
            ToolGui.drawSlot(gfx, x + (i % COLUMNS) * SLOT, storeY + (i / COLUMNS) * SLOT);
        }
        drawEnergy(gfx);
        ToolGui.drawPanel(gfx, materialsX, storeY, x + width - materialsX, y + height - storeY);
        materials.render(gfx, current == null ? null : current.model(), current == null ? null : current.builder());
        if (NetworkLink.AVAILABLE) {
            TextRenderUtil.drawClipped(gfx, font, meStatus(), inventoryX, meY() + 1, GRID_WIDTH, ToolGui.LABEL);
        }
        // the player inventory: three rows, then the hotbar a little apart
        for (int i = 0; i < 36; i++) {
            int row = i / COLUMNS;
            ToolGui.drawSlot(gfx, inventoryX + (i % COLUMNS) * SLOT, inventoryY + (row < 3 ? row * SLOT : 58));
        }
        if (hasOffhand()) ToolGui.drawSlot(gfx, offhandX(), inventoryY + 58);
    }

    private int meY() {
        return inventoryY - 2 - ME_HEIGHT;
    }

    private int energyStored() {
        return new ToolEnergy(tool.get(), MMConfigSetup.COMMON.toolEnergyCapacity.get()).getEnergyStored();
    }

    private void drawEnergy(GuiGraphics gfx) {
        gfx.fill(feX, storeY, feX + FE_WIDTH, storeY + STORE_HEIGHT, 0xFF373737);
        gfx.fill(feX + 1, storeY + 1, feX + FE_WIDTH - 1, storeY + STORE_HEIGHT - 1, ToolGui.PANEL);
        int capacity = MMConfigSetup.COMMON.toolEnergyCapacity.get();
        int inner = STORE_HEIGHT - 2;
        int filled = capacity <= 0 ? 0 : (int) Math.round((double) inner * energyStored() / capacity);
        if (filled > 0) {
            gfx.fillGradient(feX + 1, storeY + 1 + inner - filled, feX + FE_WIDTH - 1, storeY + STORE_HEIGHT - 1,
                    0xFFFF5555, 0xFFAA0000);
        }
    }

    /** The tool's bound ME network, or that it isn't bound. */
    private Component meStatus() {
        var network = ToolData.network(tool.get());
        return network == null ? Component.translatable("gui.mm.tool.me.not_bound")
                : Component.translatable("gui.mm.tool.me.bound", network.pos().toShortString(),
                network.dimension().location().getPath());
    }

    @Nullable
    @Override
    public List<Component> tooltip(int mouseX, int mouseY) {
        if (ToolGui.inside(mouseX, mouseY, feX, storeY, FE_WIDTH, STORE_HEIGHT)) {
            return List.of(Component.translatable("tooltip.mm.structure_builder.energy",
                    CountFormat.grouped(energyStored()), CountFormat.grouped(MMConfigSetup.COMMON.toolEnergyCapacity.get())));
        }
        if (NetworkLink.AVAILABLE && ToolGui.inside(mouseX, mouseY, inventoryX, meY(), GRID_WIDTH, ME_HEIGHT)) {
            return List.of(meStatus());
        }
        return materials.tooltip(mouseX, mouseY);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double delta) {
        return materials.mouseScrolled(mouseX, mouseY, delta);
    }
}
