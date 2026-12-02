package io.ticticboom.mods.mm.client.tool.page;

import io.ticticboom.mods.mm.builder.structure.BuildableStructure;
import io.ticticboom.mods.mm.client.gui.util.GuiPos;
import io.ticticboom.mods.mm.client.structure.GuiStructureRenderer;
import io.ticticboom.mods.mm.client.tool.page.GalleryModel.CategoryCount;
import io.ticticboom.mods.mm.client.tool.page.GalleryModel.Entry;
import io.ticticboom.mods.mm.client.util.TextRenderUtil;
import io.ticticboom.mods.mm.structure.StructureModel;
import io.ticticboom.mods.mm.tool.StructureCategories;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.Rect2i;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraftforge.fml.ModList;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * The Structures tab's gallery: the categories on the left with their counts (a filter), the search box above
 * (owned by the screen, placed at {@link #searchArea()}), and the structures as cards with a 3D picture on the right.
 * Clicking a card opens it; an operator's right click moves it to another category.
 */
public class GalleryPage implements ToolPage {
    private static final int ROW = 12;
    private static final int GAP = 4;
    private static final int SEARCH_HEIGHT = 16;
    // two lines for the name (tiers differ at its end), one for the mod
    private static final int NAME_AREA = 31;
    // big cards, the picture filling their top (after mbtool's gallery)
    private static final int CARD_WIDTH = 110;
    private static final int CARD_HEIGHT = 100;
    private static final int CARD = 0xFF18212C;
    private static final int SELECTED_ROW = 0xFF2A3A4E;
    private static final int SCROLL_STEP = 24;
    private static final int BAR_WIDTH = 4;
    // the bar and a gap before it
    private static final int BAR_ROOM = BAR_WIDTH + 3;
    // the filter, remembered while the game runs like the tab
    private static String filter = GalleryModel.ALL;

    private final Font font;
    private final GalleryModel model;
    private final Supplier<@Nullable Selection> selection;
    private final Consumer<Entry> onOpen;
    private final Consumer<Entry> onCategorize;
    private final BooleanSupplier canCategorize;
    // card pictures of other mods' structures, made when a card first shows (MM structures have their own)
    private final Map<Entry, GuiStructureRenderer> thumbnails = new HashMap<>();
    private long categoryRevision;
    private String query = "";
    private List<Entry> shown = List.of();
    private int scroll;
    private int sidebarScroll;
    // while the card scroll bar's thumb is held: where in the thumb it was grabbed, else -1
    private double grabOffset = -1;

    private int x;
    private int y;
    private int width;
    private int height;
    private int sidebarWidth;
    private CardGrid grid = new CardGrid(1, 1);

    public GalleryPage(Font font, GalleryModel model, Supplier<@Nullable Selection> selection, Consumer<Entry> onOpen,
                       Consumer<Entry> onCategorize, BooleanSupplier canCategorize) {
        this.font = font;
        this.model = model;
        this.selection = selection;
        this.onOpen = onOpen;
        this.onCategorize = onCategorize;
        this.canCategorize = canCategorize;
        this.categoryRevision = StructureCategories.clientSnapshot().revision();
        refresh();
    }

    @Override
    public void setBounds(int x, int y, int width, int height) {
        this.x = x;
        this.y = y;
        this.width = width;
        this.height = height;
        this.sidebarWidth = Mth.clamp(width * 22 / 100, 90, 130);
        // the cards leave room at the right for the scroll bar
        this.grid = new CardGrid(gridWidth() - 4 - BAR_ROOM, gridHeight() - 4, CARD_WIDTH, CARD_HEIGHT, CardGrid.GAP);
        clampScroll();
    }

    /** Where the screen puts its search box: above the cards, left of the count. */
    public Rect2i searchArea() {
        return new Rect2i(gridX() + 4, y + 4, gridWidth() - 12 - countWidth(), SEARCH_HEIGHT - 6);
    }

    /** "12 / 96 structures" */
    private Component countText() {
        return Component.translatable("gui.mm.tool.gallery.count", shown.size(), model.all().size());
    }

    private int countWidth() {
        // as wide as it can get, so the search box doesn't move while typing
        return font.width(Component.translatable("gui.mm.tool.gallery.count", model.all().size(), model.all().size()));
    }

    private int gridX() {
        return x + sidebarWidth + GAP;
    }

    private int gridY() {
        return y + SEARCH_HEIGHT + GAP;
    }

    private int gridWidth() {
        return x + width - gridX();
    }

    private int gridHeight() {
        return y + height - gridY();
    }

    public void setQuery(String text) {
        String normalized = text.strip();
        if (normalized.equals(query)) return;
        query = normalized;
        scroll = 0;
        refresh();
    }

    private void refresh() {
        boolean known = false;
        for (CategoryCount category : model.categories()) known |= category.category().equals(filter);
        if (!known) filter = GalleryModel.ALL;
        shown = model.visible(filter, query);
        clampScroll();
    }

    private void refreshCategoriesIfNeeded() {
        long revision = StructureCategories.clientSnapshot().revision();
        if (revision == categoryRevision) return;
        categoryRevision = revision;
        model.regroup();
        refresh();
    }

    private void clampScroll() {
        scroll = Mth.clamp(scroll, 0, grid.maxScroll(shown.size()));
        sidebarScroll = Mth.clamp(sidebarScroll, 0, Math.max(0, model.categories().size() * ROW - (height - 4)));
    }

    /** Scrolls so the selected structure's card is in view. */
    public void showSelected() {
        Selection current = selection.get();
        if (current == null) return;
        int index = shown.indexOf(current.entry());
        if (index < 0) return;
        Rect2i card = grid.card(index, 0);
        if (card.getY() < scroll || card.getY() + card.getHeight() > scroll + gridHeight() - 4) {
            scroll = card.getY() - (gridHeight() - card.getHeight()) / 2;
            clampScroll();
        }
    }

    // ---- drawing ----

    @Override
    public void render(GuiGraphics gfx, int mouseX, int mouseY, float partialTick) {
        refreshCategoriesIfNeeded();
        ToolGui.drawPanel(gfx, x, y, sidebarWidth, height);
        drawSidebar(gfx, mouseX, mouseY);
        ToolGui.drawPanel(gfx, gridX(), y, gridWidth(), SEARCH_HEIGHT);
        Component count = countText();
        gfx.drawString(font, count, gridX() + gridWidth() - 4 - font.width(count), y + 4, ToolGui.LABEL, false);
        ToolGui.drawPanel(gfx, gridX(), gridY(), gridWidth(), gridHeight());
        drawCards(gfx, mouseX, mouseY);
    }

    private Component categoryLabel(CategoryCount category) {
        String name = category.category().equals(GalleryModel.ALL)
                ? Component.translatable("gui.mm.tool.gallery.all").getString() : category.category();
        return Component.literal(name + " (" + category.count() + ")");
    }

    private void drawSidebar(GuiGraphics gfx, int mouseX, int mouseY) {
        List<CategoryCount> categories = model.categories();
        int top = y + 2;
        int bottom = y + height - 2;
        gfx.enableScissor(x + 2, top, x + sidebarWidth - 2, bottom);
        for (int i = 0; i < categories.size(); i++) {
            int rowY = top + i * ROW - sidebarScroll;
            if (rowY + ROW <= top || rowY >= bottom) continue;
            CategoryCount category = categories.get(i);
            boolean active = category.category().equals(filter);
            if (active) {
                gfx.fill(x + 2, rowY, x + sidebarWidth - 2, rowY + ROW, SELECTED_ROW);
                ToolGui.drawOutline(gfx, x + 2, rowY, sidebarWidth - 4, ROW, ToolGui.ACCENT);
            } else if (ToolGui.inside(mouseX, mouseY, x + 2, rowY, sidebarWidth - 4, ROW)) {
                gfx.fill(x + 2, rowY, x + sidebarWidth - 2, rowY + ROW, ToolGui.HOVER);
            }
            TextRenderUtil.drawClipped(gfx, font, categoryLabel(category), x + 5, rowY + 2, sidebarWidth - 10,
                    active ? 0xFFFFFF : ToolGui.TEXT);
        }
        gfx.disableScissor();
    }

    private void drawCards(GuiGraphics gfx, int mouseX, int mouseY) {
        int areaX = gridX() + 2;
        int areaY = gridY() + 2;
        int areaBottom = gridY() + gridHeight() - 2;
        if (shown.isEmpty()) {
            Component empty = Component.translatable("gui.mm.tool.gallery.empty");
            gfx.drawString(font, empty, areaX + (gridWidth() - 4 - font.width(empty)) / 2, areaY + (gridHeight() - 4) / 2 - 4,
                    ToolGui.LABEL, false);
            return;
        }
        Selection current = selection.get();
        int last = grid.lastVisible(scroll, shown.size());
        gfx.enableScissor(areaX, areaY, gridX() + gridWidth() - 2, areaBottom);
        for (int i = grid.firstVisible(scroll); i <= last; i++) {
            Entry entry = shown.get(i);
            Rect2i card = grid.card(i, scroll);
            int cx = areaX + card.getX();
            int cy = areaY + card.getY();
            boolean hovered = ToolGui.inside(mouseX, mouseY, cx, cy, card.getWidth(), card.getHeight())
                    && mouseY >= areaY && mouseY < areaBottom;
            gfx.fill(cx, cy, cx + card.getWidth(), cy + card.getHeight(), CARD);
            if (hovered) gfx.fill(cx, cy, cx + card.getWidth(), cy + card.getHeight(), ToolGui.HOVER);
            boolean selected = current != null && current.entry().equals(entry);
            ToolGui.drawOutline(gfx, cx, cy, card.getWidth(), card.getHeight(), selected ? ToolGui.ACCENT : 0xFF2C2F36);
            int nameY = cy + card.getHeight() - NAME_AREA;
            drawName(gfx, entry.name(), cx + 4, nameY + 1, card.getWidth() - 8);
            TextRenderUtil.drawClipped(gfx, font, Component.literal(groupName(entry)), cx + 4, nameY + 21,
                    card.getWidth() - 8, ToolGui.LABEL);
        }
        // The 3D pictures only move the GL viewport; the scissor still clips them, so cards cut by the top or bottom
        // edge show the visible part of their picture too.
        for (int i = grid.firstVisible(scroll); i <= last; i++) {
            Rect2i card = grid.card(i, scroll);
            drawThumbnail(gfx, shown.get(i), areaX + card.getX(), areaY + card.getY(), card.getWidth(), mouseX, mouseY);
        }
        gfx.disableScissor();
        drawScrollbar(gfx, areaY, areaBottom);
    }

    /** The name on up to two lines, broken at a space where one fits; the second line is cut short if needed. */
    private void drawName(GuiGraphics gfx, String name, int nx, int ny, int maxWidth) {
        String first = font.plainSubstrByWidth(name, maxWidth);
        String rest = "";
        if (first.length() < name.length()) {
            int space = first.lastIndexOf(' ');
            if (space > 0) first = first.substring(0, space);
            rest = name.substring(first.length()).strip();
        }
        gfx.drawString(font, first, nx, ny, ToolGui.TEXT, false);
        if (!rest.isEmpty()) TextRenderUtil.drawClipped(gfx, font, Component.literal(rest), nx, ny + 10, maxWidth, ToolGui.TEXT);
    }

    private void drawThumbnail(GuiGraphics gfx, Entry entry, int cx, int cy, int cardWidth, int mouseX, int mouseY) {
        GuiStructureRenderer renderer = thumbnail(entry);
        if (renderer == null) return;
        gfx.pose().pushPose();
        gfx.pose().setIdentity();
        renderer.setViewport(GuiPos.of(cx + 2, cy + 2, cardWidth - 4, grid.cardHeight() - NAME_AREA - 2));
        renderer.init();
        renderer.render(gfx, mouseX, mouseY, false);
        gfx.pose().popPose();
    }

    /**
     * The card's own picture, made the first time the card shows: never the MM structure's shared renderer, so the
     * cards' zoom doesn't follow it to the detail page.
     */
    @Nullable
    private GuiStructureRenderer thumbnail(Entry entry) {
        GuiStructureRenderer existing = thumbnails.get(entry);
        if (existing != null) return existing;
        GuiStructureRenderer made;
        if (entry.structure() instanceof StructureModel model) {
            made = new GuiStructureRenderer(model);
        } else if (entry.structure() instanceof BuildableStructure structure) {
            made = GuiStructureRenderer.ofBlocks(structure.blocks());
        } else {
            return null;
        }
        thumbnails.put(entry, made);
        return made;
    }

    private static String groupName(Entry entry) {
        if (entry.structure() instanceof BuildableStructure structure) return structure.groupName();
        return ModList.get().getModContainerById(entry.id().getNamespace())
                .map(container -> container.getModInfo().getDisplayName())
                .orElse(entry.id().getNamespace());
    }

    private int barX() {
        return gridX() + gridWidth() - 2 - BAR_WIDTH;
    }

    private int barTop() {
        return gridY() + 2;
    }

    private ScrollBar bar() {
        return new ScrollBar(gridHeight() - 4, grid.maxScroll(shown.size()));
    }

    private void drawScrollbar(GuiGraphics gfx, int top, int bottom) {
        ScrollBar bar = bar();
        if (bar.max() <= 0) return;
        int thumbY = top + bar.thumbTop(scroll);
        int barX = barX();
        gfx.fill(barX, top, barX + BAR_WIDTH, bottom, 0xFF26303C);
        gfx.fill(barX, thumbY, barX + BAR_WIDTH, thumbY + bar.thumb(), grabOffset >= 0 ? ToolGui.ACCENT : 0xFF8A96A3);
    }

    /** A click on the bar: on the thumb it grabs it there, elsewhere on the track it jumps so the thumb centres there. */
    private boolean barClicked(double mouseX, double mouseY) {
        ScrollBar bar = bar();
        if (bar.max() <= 0 || !ToolGui.inside(mouseX, mouseY, barX() - 1, barTop(), BAR_WIDTH + 2, bar.track())) return false;
        double inTrack = mouseY - barTop();
        int thumbTop = bar.thumbTop(scroll);
        if (inTrack >= thumbTop && inTrack < thumbTop + bar.thumb()) {
            grabOffset = inTrack - thumbTop;
        } else {
            grabOffset = bar.thumb() / 2.0;
            scroll = bar.scrollFor(inTrack - grabOffset);
        }
        return true;
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button) {
        if (grabOffset < 0) return false;
        scroll = bar().scrollFor(mouseY - barTop() - grabOffset);
        return true;
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        if (grabOffset < 0) return false;
        grabOffset = -1;
        return true;
    }

    // ---- input ----

    @Nullable
    private Entry cardAt(double mouseX, double mouseY) {
        int areaX = gridX() + 2;
        int areaY = gridY() + 2;
        if (!ToolGui.inside(mouseX, mouseY, areaX, areaY, gridWidth() - 4 - BAR_ROOM, gridHeight() - 4)) return null;
        int last = grid.lastVisible(scroll, shown.size());
        for (int i = grid.firstVisible(scroll); i <= last; i++) {
            Rect2i card = grid.card(i, scroll);
            if (ToolGui.inside(mouseX, mouseY, areaX + card.getX(), areaY + card.getY(), card.getWidth(), card.getHeight())) {
                return shown.get(i);
            }
        }
        return null;
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button == 0 && barClicked(mouseX, mouseY)) return true;
        if (ToolGui.inside(mouseX, mouseY, x + 2, y + 2, sidebarWidth - 4, height - 4)) {
            int index = ((int) mouseY - y - 2 + sidebarScroll) / ROW;
            List<CategoryCount> categories = model.categories();
            if (button == 0 && index >= 0 && index < categories.size()) {
                filter = categories.get(index).category();
                scroll = 0;
                refresh();
            }
            return true;
        }
        Entry entry = cardAt(mouseX, mouseY);
        if (entry == null) return false;
        if (button == 0) {
            onOpen.accept(entry);
            return true;
        }
        if (button == 1 && canCategorize.getAsBoolean()) {
            onCategorize.accept(entry);
            return true;
        }
        return false;
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double delta) {
        if (ToolGui.inside(mouseX, mouseY, x, y, sidebarWidth, height)) {
            sidebarScroll -= (int) Math.signum(delta) * ROW;
            clampScroll();
            return true;
        }
        if (ToolGui.inside(mouseX, mouseY, gridX(), gridY(), gridWidth(), gridHeight())) {
            scroll -= (int) Math.signum(delta) * SCROLL_STEP;
            clampScroll();
            return true;
        }
        return false;
    }

    @Nullable
    @Override
    public List<Component> tooltip(int mouseX, int mouseY) {
        Entry entry = cardAt(mouseX, mouseY);
        if (entry == null) return null;
        List<Component> lines = new ArrayList<>();
        lines.add(Component.literal(entry.name()));
        lines.add(Component.literal(entry.id().toString()).withStyle(ChatFormatting.DARK_GRAY));
        if (canCategorize.getAsBoolean()) {
            lines.add(Component.translatable("gui.mm.tool.admin.right_click").withStyle(ChatFormatting.GRAY));
        }
        return lines;
    }
}
