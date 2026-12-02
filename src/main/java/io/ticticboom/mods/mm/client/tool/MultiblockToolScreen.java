package io.ticticboom.mods.mm.client.tool;

import io.ticticboom.mods.mm.Ref;
import io.ticticboom.mods.mm.builder.AssemblyPlanner;
import io.ticticboom.mods.mm.builder.TierPrefs;
import io.ticticboom.mods.mm.builder.structure.BuildableStructure;
import io.ticticboom.mods.mm.builder.structure.BuildableStructureRegistry;
import io.ticticboom.mods.mm.client.config.MMConfigScreen;
import io.ticticboom.mods.mm.client.tool.page.DetailPage;
import io.ticticboom.mods.mm.client.tool.page.GalleryModel;
import io.ticticboom.mods.mm.client.tool.page.StructureFamilies;
import io.ticticboom.mods.mm.client.tool.page.GalleryPage;
import io.ticticboom.mods.mm.client.tool.page.Selection;
import io.ticticboom.mods.mm.client.tool.page.StorePage;
import io.ticticboom.mods.mm.client.tool.page.ToolGui;
import io.ticticboom.mods.mm.client.structure.GuiStructureRenderer;
import io.ticticboom.mods.mm.client.util.CountFormat;
import io.ticticboom.mods.mm.client.util.TextRenderUtil;
import io.ticticboom.mods.mm.net.MMNetwork;
import io.ticticboom.mods.mm.net.packet.ToolSettingsPkt;
import io.ticticboom.mods.mm.net.packet.HelperSlotEditPkt;
import io.ticticboom.mods.mm.net.packet.StructureCategoryEditPkt;
import io.ticticboom.mods.mm.structure.HelperSlotOverrides;
import io.ticticboom.mods.mm.structure.layout.StructureKeyChar;
import io.ticticboom.mods.mm.structure.layout.StructureLayout;
import io.ticticboom.mods.mm.structure.layout.StructureLayoutPiece;
import io.ticticboom.mods.mm.structure.StructureManager;
import io.ticticboom.mods.mm.structure.StructureModel;
import io.ticticboom.mods.mm.tool.MultiblockToolMenu;
import io.ticticboom.mods.mm.tool.ToolData;
import io.ticticboom.mods.mm.tool.ToolSlot;
import io.ticticboom.mods.mm.tool.StructureCategories;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.renderer.Rect2i;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * The Multiblock Tool's screen, sized to the window like the controller's big screen, with its tabs on the right edge.
 * Structures: a gallery of cards ({@link GalleryPage}) or one structure's detail page ({@link DetailPage}). Settings:
 * preferred port tiers and the build options. Store: the tool's 54-slot store, its FE bar and the player inventory
 * ({@link StorePage}) - the only tab that shows slots. Config, and Admin for operators.
 */
public class MultiblockToolScreen extends AbstractContainerScreen<MultiblockToolMenu> {
    private static final int MIN_WIDTH = 378;
    private static final int MIN_HEIGHT = 240;
    private static final int MAX_WIDTH = 640;
    private static final int MAX_HEIGHT = 420;
    private static final int WINDOW_MARGIN = 12;
    // little room above and below: every pixel of height goes to the 3D preview
    private static final int WINDOW_MARGIN_Y = 4;
    private static final int FRAME = 6;
    private static final int FRAME_BOTTOM = 7;
    // content starts 2px inside the frame
    private static final int INSET = FRAME + 2;
    private static final int TOP = 17;
    // where a page's own header replaces the window title
    private static final int HEADER_TOP = 4;
    private static final int GAP = 4;
    private static final int TEXT = 0xE0E0E0;
    private static final int LABEL = 0x9A9A9A;
    private static final int ADJUSTED = 0xFFD84D;

    private static final int TAB = 22;
    private static final int TAB_STEP = 24;
    private static final int OFFSCREEN = -10000;

    private enum Tab {
        STRUCTURES("structures"), SETTINGS("settings"), STORE("store"), CONFIG("config"), ADMIN("admin");

        final ResourceLocation icon;

        Tab(String iconName) {
            this.icon = Ref.id("textures/gui/tool_tabs/" + iconName + ".png");
        }
    }

    // remembered while the game runs, like the controller's page
    private static Tab tab = Tab.STRUCTURES;
    // the Structures tab shows the gallery or one structure's detail page
    private static boolean showDetail;

    private final TierPrefs prefs;
    private final GalleryModel galleryModel;
    private final GalleryPage gallery;
    private final StorePage store;
    private final DetailPage detail;
    private final ToolSettingsTab settings;
    @Nullable
    private StructureModel selected;
    // or another mod's structure (at most one of the two is set), with its own preview renderer
    @Nullable
    private BuildableStructure selectedBuilder;
    @Nullable
    private GuiStructureRenderer builderRenderer;
    // selectedBuilder with the tool's variant picks applied (Void Miner modifiers…): what gets built and previewed
    @Nullable
    private BuildableStructure appliedBuilder;
    private EditBox search;
    private EditBox categoryNameBox;
    private String query = "";
    private String adminSelectedCategory = StructureCategories.DEFAULT;
    private int adminScroll;
    private int helperScroll;
    @Nullable
    private GalleryModel.Entry categoryPopupTarget;
    private int categoryPopupX;
    private int categoryPopupY;
    private int categoryPopupScroll;
    private int lastClickX;
    private int lastClickY;

    // set by init() from the screen size, GUI-relative
    private int bandBottom;

    public MultiblockToolScreen(MultiblockToolMenu menu, Inventory inv, Component title) {
        super(menu, inv, title);
        ItemStack tool = tool();
        this.prefs = ToolData.tiers(tool);
        var id = ToolData.structure(tool);
        this.selected = id == null ? null : StructureManager.STRUCTURES.get(id);
        var builderId = ToolData.builderStructure(tool);
        this.selectedBuilder = builderId == null ? null : baseBuilder(builderId);
        refreshApplied();
        // the screen's own font is only set in init()
        var font = Minecraft.getInstance().font;
        var entries = new ArrayList<GalleryModel.Entry>();
        for (StructureModel model : StructureManager.STRUCTURES.values()) {
            entries.add(GalleryModel.Entry.of(model));
        }
        for (BuildableStructure structure : BuildableStructureRegistry.CLIENT.all()) {
            entries.add(GalleryModel.Entry.of(structure));
        }
        // machines built to size from settings (Mekanism turbine, boiler, fission reactor), shown at their defaults
        for (var machine : io.ticticboom.mods.mm.builder.structure.generated.GeneratedStructures.available()) {
            entries.add(GalleryModel.Entry.of(machine.build(Map.of())));
        }
        this.galleryModel = new GalleryModel(entries,
                (structureId, builder) -> StructureCategories.clientSnapshot().category(structureId, builder));
        this.gallery = new GalleryPage(font, galleryModel, this::current, this::open, this::openCategoryPopup,
                this::canManageCategories);
        // the gallery when nothing is selected (or the selection is gone), else where the player left off
        if (!hasSelection()) showDetail = false;
        this.store = new StorePage(font, menu, prefs, this::tool, this::current);
        this.detail = new DetailPage(font, this::current, this::renderer, new StructureFamilies(galleryModel.all()),
                this::select, () -> showStructurePage(false), new ToolMaterialsTab(font, menu, prefs, false), prefs,
                this::setTier, this::tool, this::setVariant, this::setParam);
        this.settings = new ToolSettingsTab(font, prefs, this::setTier, ToolData.useMe(tool), ToolData.autoCraft(tool),
                ToolData.instantBuild(tool), () -> ToolData.network(tool()) != null, this::toggleUseMe,
                this::toggleAutoCraft, this::toggleInstantBuild, this::forgetNetwork);
        GuiStructureRenderer renderer = renderer();
        if (renderer != null) {
            renderer.resetTransforms();
        }
    }

    /** The selected structure's 3D preview, MM or another mod's; null when nothing is selected. */
    @Nullable
    private GuiStructureRenderer renderer() {
        return selected != null ? selected.getGuiRenderer() : builderRenderer;
    }

    /** The selected structure with its gallery entry; null when nothing is selected. */
    @Nullable
    private Selection current() {
        if (selected != null) return new Selection(GalleryModel.Entry.of(selected), selected, null);
        // the entry is the file's (so families and the gallery find it), the structure the one with variants applied
        if (selectedBuilder != null) return new Selection(GalleryModel.Entry.of(selectedBuilder), null,
                appliedBuilder != null ? appliedBuilder : selectedBuilder);
        return null;
    }

    private boolean hasSelection() {
        return selected != null || selectedBuilder != null;
    }

    private ItemStack tool() {
        return Minecraft.getInstance().player.getItemInHand(menu.getHand());
    }

    @Override
    protected void init() {
        if (tab == Tab.STORE) {
            // the store gets a compact window of its own size, like a chest, instead of a big empty one
            this.imageWidth = 2 * INSET + StorePage.preferredWidth();
            this.imageHeight = HEADER_TOP + StorePage.preferredHeight() + FRAME_BOTTOM + 1;
        } else {
            this.imageWidth = Mth.clamp(this.width - 2 * WINDOW_MARGIN - TAB, MIN_WIDTH, MAX_WIDTH);
            this.imageHeight = Mth.clamp(this.height - 2 * WINDOW_MARGIN_Y, MIN_HEIGHT, MAX_HEIGHT);
        }
        super.init();
        // centre the window together with the tabs hanging on its right edge
        this.leftPos = (this.width - this.imageWidth - TAB) / 2;

        // the store and inventory have a tab of their own: every page reaches down to the frame
        bandBottom = imageHeight - FRAME_BOTTOM - 1;
        // these two pages put their own header (back / name / tiers, or selection / missing) in the title row
        detail.setBounds(this.leftPos + INSET, this.topPos + HEADER_TOP, imageWidth - 2 * INSET, bandBottom - HEADER_TOP);
        store.setBounds(this.leftPos + INSET, this.topPos + HEADER_TOP, imageWidth - 2 * INSET, bandBottom - HEADER_TOP);
        placeSlots();

        gallery.setBounds(this.leftPos + INSET, this.topPos + TOP, imageWidth - 2 * INSET, bandBottom - TOP);
        Rect2i searchArea = gallery.searchArea();
        search = new EditBox(this.font, searchArea.getX(), searchArea.getY(), searchArea.getWidth(), searchArea.getHeight(),
                Component.translatable("gui.mm.tool.search"));
        search.setHint(Component.translatable("gui.mm.tool.search").withStyle(ChatFormatting.DARK_GRAY));
        search.setMaxLength(64);
        search.setValue(query);
        search.setResponder(text -> {
            query = text;
            gallery.setQuery(text);
        });
        search.setBordered(false);
        search.visible = searchVisible();
        addRenderableWidget(search);

        int adminX = this.leftPos + INSET + 4;
        int adminY = this.topPos + TOP + 27;
        categoryNameBox = new EditBox(this.font, adminX, adminY, Math.max(48, categoryWidth() - 152), 12,
                Component.translatable("gui.mm.tool.admin.name"));
        categoryNameBox.setHint(Component.translatable("gui.mm.tool.admin.name").withStyle(ChatFormatting.DARK_GRAY));
        categoryNameBox.setMaxLength(32);
        categoryNameBox.visible = tab == Tab.ADMIN && canManageCategories();
        addRenderableWidget(categoryNameBox);

        gallery.showSelected();
        settings.setBounds(this.leftPos + INSET, this.topPos + TOP, imageWidth - 2 * INSET, bandBottom - TOP);
    }

    /**
     * Slots only show on the Store tab. Elsewhere they stay in the menu (so the server's slot sync is untouched) but
     * sit far off screen, where they can't be hovered or clicked.
     */
    private void placeSlots() {
        if (tab == Tab.STORE) {
            store.placeSlots(this.leftPos, this.topPos);
            return;
        }
        for (int i = 0; i < menu.slots.size(); i++) {
            menu.moveSlot(i, OFFSCREEN, OFFSCREEN);
        }
    }

    // ---- selection and settings ----

    private void select(GalleryModel.Entry entry) {
        if (entry.structure() instanceof BuildableStructure builder) {
            if (selectedBuilder != null && selectedBuilder.id().equals(builder.id())) {
                return;
            }
            selected = null;
            selectedBuilder = builder;
            refreshApplied();
        } else {
            StructureModel structure = (StructureModel) entry.structure();
            if (selected != null && selected.id().equals(structure.id())) {
                return;
            }
            selected = structure;
            selectedBuilder = null;
            builderRenderer = null;
        }
        //noinspection DataFlowIssue - a structure was just selected
        renderer().resetTransforms();
        playClick();
        MMNetwork.INSTANCE.sendToServer(new ToolSettingsPkt(ToolSettingsPkt.Action.SELECT_STRUCTURE, entry.id().toString(),
                entry.builder() ? ToolSettingsPkt.BUILDER_STRUCTURE : 0));
    }

    /** A builder structure as listed in the gallery: its file, or a generated machine at its default settings. */
    @Nullable
    private static BuildableStructure baseBuilder(ResourceLocation id) {
        var machine = io.ticticboom.mods.mm.builder.structure.generated.GeneratedStructures.get(id);
        return machine != null ? machine.build(Map.of()) : BuildableStructureRegistry.CLIENT.get(id);
    }

    /** A setting of a generated machine: written to the held tool at once, then to the server's copy. */
    private void setParam(String key, int value) {
        if (selectedBuilder == null) return;
        ResourceLocation id = selectedBuilder.id();
        ToolData.setParam(tool(), id, key, value);
        MMNetwork.INSTANCE.sendToServer(new ToolSettingsPkt(ToolSettingsPkt.Action.SET_PARAM, id + "|" + key, value));
        refreshApplied();
    }

    /** Applies the tool's variant picks to the selected builder structure and makes its preview again. */
    private void refreshApplied() {
        if (selectedBuilder == null) {
            appliedBuilder = null;
            builderRenderer = null;
            return;
        }
        BuildableStructure resolved = io.ticticboom.mods.mm.builder.structure.BuilderStructures.resolve(selectedBuilder.id(), tool(),
                BuildableStructureRegistry.CLIENT, io.ticticboom.mods.mm.builder.structure.variant.VariantRules.CLIENT);
        appliedBuilder = resolved != null ? resolved : selectedBuilder;
        builderRenderer = GuiStructureRenderer.ofBlocks(appliedBuilder.blocks());
    }

    /** A pick on the Variants sub-tab: written to the held tool at once, then to the server's copy. */
    private void setVariant(String category, @Nullable ResourceLocation block, int count) {
        if (selectedBuilder == null) return;
        ResourceLocation id = selectedBuilder.id();
        ToolData.setVariant(tool(), id, category, block, count);
        MMNetwork.INSTANCE.sendToServer(new ToolSettingsPkt(ToolSettingsPkt.Action.SET_VARIANT,
                id + "|" + category + "|" + (block == null ? "" : block.toString()), count));
        refreshApplied();
    }

    /** A gallery card was clicked: select its structure and show its detail page. */
    private void open(GalleryModel.Entry entry) {
        select(entry);
        showStructurePage(true);
    }

    private void showStructurePage(boolean detail) {
        showDetail = detail && hasSelection();
        search.visible = searchVisible();
        if (!search.visible) unfocusSearch();
        if (!showDetail) gallery.showSelected();
    }

    /**
     * Drops a selection a datapack reload took away (the registry no longer holds that very structure), and falls back
     * to the gallery when the detail page has nothing left to show.
     */
    private void validateSelection() {
        if (selected != null && StructureManager.STRUCTURES.get(selected.id()) != selected) selected = null;
        if (selectedBuilder != null && io.ticticboom.mods.mm.builder.structure.generated.GeneratedStructures.get(selectedBuilder.id()) == null
                && BuildableStructureRegistry.CLIENT.get(selectedBuilder.id()) != selectedBuilder) {
            selectedBuilder = null;
            refreshApplied();
        }
        if (showDetail && !hasSelection()) showStructurePage(false);
    }

    private boolean searchVisible() {
        return tab == Tab.STRUCTURES && !showDetail;
    }

    private void setTier(String key, int tier) {
        playClick();
        MMNetwork.INSTANCE.sendToServer(new ToolSettingsPkt(ToolSettingsPkt.Action.SET_TIER, key, tier));
    }

    private void toggleUseMe(boolean value) {
        playClick();
        MMNetwork.INSTANCE.sendToServer(new ToolSettingsPkt(ToolSettingsPkt.Action.SET_USE_ME, "", value ? 1 : 0));
    }

    private void toggleAutoCraft(boolean value) {
        playClick();
        MMNetwork.INSTANCE.sendToServer(new ToolSettingsPkt(ToolSettingsPkt.Action.SET_AUTOCRAFT, "", value ? 1 : 0));
    }

    private void toggleInstantBuild(boolean value) {
        playClick();
        MMNetwork.INSTANCE.sendToServer(new ToolSettingsPkt(ToolSettingsPkt.Action.SET_INSTANT_BUILD, "", value ? 1 : 0));
    }

    private void forgetNetwork() {
        playClick();
        MMNetwork.INSTANCE.sendToServer(new ToolSettingsPkt(ToolSettingsPkt.Action.FORGET_NETWORK, "", 0));
    }

    private void playClick() {
        this.minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0f));
    }

    private void switchTab(Tab next) {
        if (next == Tab.ADMIN && !canManageCategories()) return;
        if (next == Tab.CONFIG) {
            this.minecraft.setScreen(new MMConfigScreen(null));
            return;
        }
        if (tab == next) {
            return;
        }
        categoryPopupTarget = null;
        boolean resize = (tab == Tab.STORE) != (next == Tab.STORE);
        tab = next;
        if (resize) {
            // the Store tab has its own window size: lay everything out again (the carried stack stays)
            this.init(this.minecraft, this.width, this.height);
            playClick();
            return;
        }
        placeSlots();
        search.visible = searchVisible();
        categoryNameBox.visible = tab == Tab.ADMIN;
        if (tab != Tab.ADMIN) unfocusCategoryName();
        if (!search.visible) {
            unfocusSearch();
        }
        playClick();
    }

    private void unfocusSearch() {
        search.setFocused(false);
        if (getFocused() == search) {
            setFocused(null);
        }
    }

    private void unfocusCategoryName() {
        categoryNameBox.setFocused(false);
        if (getFocused() == categoryNameBox) {
            setFocused(null);
        }
    }

    // ---- drawing ----

    @Override
    protected void renderBg(@NotNull GuiGraphics gfx, float partialTick, int mouseX, int mouseY) {
        if (tab == Tab.ADMIN && !canManageCategories()) switchTab(Tab.STRUCTURES);
        validateSelection();
        int x = this.leftPos;
        int y = this.topPos;
        ToolGui.drawWindow(gfx, x, y, imageWidth, imageHeight);
        drawTabs(gfx, mouseX, mouseY);

        if (tab == Tab.STRUCTURES && !showDetail) {
            gallery.render(gfx, mouseX, mouseY, partialTick);
        } else if (tab == Tab.STRUCTURES) {
            detail.render(gfx, mouseX, mouseY, partialTick);
        } else if (tab == Tab.STORE) {
            store.render(gfx, mouseX, mouseY, partialTick);
        } else if (tab == Tab.ADMIN) {
            drawPanel(gfx, x + INSET, y + TOP, imageWidth - 2 * INSET, bandBottom - TOP);
            drawCategoryAdmin(gfx, mouseX, mouseY);
        } else {
            // the Settings tab draws its own cards
            settings.render(gfx, mouseX, mouseY);
        }
        if (tab == Tab.STRUCTURES && categoryPopupTarget != null) drawCategoryPopup(gfx, mouseX, mouseY);
    }

    private static void drawPanel(GuiGraphics gfx, int x, int y, int width, int height) {
        ToolGui.drawPanel(gfx, x, y, width, height);
    }

    private boolean canManageCategories() {
        return this.minecraft != null && this.minecraft.player != null && this.minecraft.player.hasPermissions(2);
    }

    @Nullable
    private String selectedStructureKey() {
        if (selected != null) return StructureCategories.key(selected.id(), false);
        if (selectedBuilder != null) return StructureCategories.key(selectedBuilder.id(), true);
        return null;
    }

    private int adminX() { return leftPos + INSET + 4; }
    private int adminWidth() { return imageWidth - 2 * INSET - 8; }
    private int adminButtonY() { return topPos + TOP + 27; }
    private int adminListTop() { return topPos + TOP + 46; }
    private int adminListBottom() { return topPos + bandBottom - 4; }
    // the right column: which blocks an Input Gateway / Pattern Port may stand in for
    private int helperWidth() { return Mth.clamp(adminWidth() * 2 / 5, 130, 190); }
    private int helperX() { return adminX() + adminWidth() - helperWidth(); }
    private int categoryWidth() { return adminWidth() - helperWidth() - 8; }

    private void drawCategoryAdmin(GuiGraphics gfx, int mouseX, int mouseY) {
        drawHelperAdmin(gfx, mouseX, mouseY);
        gfx.fill(helperX() - 5, topPos + TOP + 3, helperX() - 4, adminListBottom(), 0xFF3A3A3A);
        int x = adminX();
        int width = categoryWidth();
        var snapshot = StructureCategories.clientSnapshot();
        if (!adminSelectedCategory.equals(StructureCategories.DEFAULT) &&
                !snapshot.categories().contains(adminSelectedCategory)) adminSelectedCategory = StructureCategories.DEFAULT;
        drawClipped(gfx, Component.translatable("gui.mm.tool.admin.title"), x, topPos + TOP + 4, width, TEXT);
        String key = selectedStructureKey();
        Component selection = key == null ? Component.translatable("gui.mm.tool.admin.select_structure")
                : Component.translatable("gui.mm.tool.admin.current", snapshot.assignments().getOrDefault(key, StructureCategories.DEFAULT));
        drawClipped(gfx, selection, x, topPos + TOP + 15, width, LABEL);
        drawAdminButton(gfx, x + width - 146, adminButtonY(), 42, "gui.mm.tool.admin.add", mouseX, mouseY);
        drawAdminButton(gfx, x + width - 100, adminButtonY(), 54, "gui.mm.tool.admin.rename", mouseX, mouseY);
        drawAdminButton(gfx, x + width - 42, adminButtonY(), 42, "gui.mm.tool.admin.delete", mouseX, mouseY);

        List<String> categories = adminCategories();
        int listTop = adminListTop();
        int listBottom = adminListBottom();
        int maxScroll = Math.max(0, categories.size() * 12 - (listBottom - listTop));
        adminScroll = Mth.clamp(adminScroll, 0, maxScroll);
        gfx.enableScissor(x, listTop, x + width, listBottom);
        for (int i = 0; i < categories.size(); i++) {
            int rowY = listTop + i * 12 - adminScroll;
            if (rowY + 12 <= listTop || rowY >= listBottom) continue;
            String category = categories.get(i);
            if (category.equals(adminSelectedCategory)) gfx.fill(x, rowY, x + width, rowY + 11, 0xFF3A4A6A);
            boolean assigned = key != null && snapshot.assignments().getOrDefault(key, StructureCategories.DEFAULT).equals(category);
            drawClipped(gfx, Component.literal((assigned ? "✓ " : "  ") + category), x + 3, rowY + 2, width - 6,
                    assigned ? 0xFF55D76A : TEXT);
        }
        gfx.disableScissor();
    }

    /** The selected MM structure's non-port keys, in key order: the blocks a helper could stand in for. */
    private List<Map.Entry<Character, StructureLayoutPiece>> helperPieces() {
        List<Map.Entry<Character, StructureLayoutPiece>> result = new ArrayList<>();
        if (selected == null) return result;
        for (Map.Entry<StructureKeyChar, StructureLayoutPiece> entry : selected.layout().getPieces().entrySet()) {
            if (!StructureLayout.isPortPiece(entry.getValue().piece())) {
                result.add(Map.entry(entry.getKey().character(), entry.getValue()));
            }
        }
        result.sort(Map.Entry.comparingByKey());
        return result;
    }

    private int helperButtonsX() { return helperX() + helperWidth() - 100; }

    private static final int HELPER_ROW = 18;

    /** What the column is for, wrapped to its width. */
    private List<net.minecraft.util.FormattedCharSequence> helperHelp() {
        return this.font.split(Component.translatable("gui.mm.tool.admin.helpers.help"), helperWidth());
    }

    private int helperStatusY() { return topPos + TOP + 15 + helperHelp().size() * 9 + 3; }
    private int helperButtonY() { return helperStatusY() + 12; }
    private int helperListTop() { return helperButtonY() + 16; }

    /** The block a key stands for, as the builder would place it; null for pieces without one. */
    @Nullable
    private Block helperBlock(StructureLayoutPiece piece) {
        return AssemblyPlanner.chooseBlock(piece.piece(), prefs, block -> true);
    }

    private void drawHelperAdmin(GuiGraphics gfx, int mouseX, int mouseY) {
        int x = helperX();
        int width = helperWidth();
        drawClipped(gfx, Component.translatable("gui.mm.tool.admin.helpers.title"), x, topPos + TOP + 4, width, ToolGui.ACCENT);
        int helpY = topPos + TOP + 15;
        for (var line : helperHelp()) {
            gfx.drawString(this.font, line, x, helpY, LABEL, false);
            helpY += 9;
        }
        if (selected == null) {
            drawClipped(gfx, Component.translatable("gui.mm.tool.admin.helpers.select"), x, helperStatusY(), width, TEXT);
            return;
        }
        boolean admin = HelperSlotOverrides.rule(selected.id(), true) != null;
        HelperSlotOverrides.Rule rule = HelperSlotOverrides.effective(selected, true);
        drawClipped(gfx, Component.translatable(admin ? "gui.mm.tool.admin.helpers.source.admin"
                : "gui.mm.tool.admin.helpers.source.structure"), x, helperStatusY(), width, admin ? ADJUSTED : LABEL);

        // Max: [-] n [+]  [Reset]
        int y = helperButtonY();
        Component max = rule.maxHelpers() < 0 ? Component.translatable("gui.mm.tool.admin.helpers.no_limit")
                : Component.literal(String.valueOf(rule.maxHelpers()));
        drawClipped(gfx, Component.translatable("gui.mm.tool.admin.helpers.max"), x, y + 2, width - 104, TEXT);
        int bx = helperButtonsX();
        drawSmallButton(gfx, bx, y, 12, Component.literal("-"), mouseX, mouseY);
        int textWidth = this.font.width(max);
        gfx.drawString(this.font, max, bx + 12 + (34 - textWidth) / 2, y + 2, TEXT, false);
        drawSmallButton(gfx, bx + 46, y, 12, Component.literal("+"), mouseX, mouseY);
        drawSmallButton(gfx, bx + 62, y, 38, Component.translatable("gui.mm.tool.admin.helpers.reset"), mouseX, mouseY);

        // one row per block: its icon and name, green when a helper may take its place
        List<Map.Entry<Character, StructureLayoutPiece>> pieces = helperPieces();
        int listTop = helperListTop();
        int listBottom = adminListBottom();
        helperScroll = Mth.clamp(helperScroll, 0, Math.max(0, pieces.size() * HELPER_ROW - (listBottom - listTop)));
        gfx.enableScissor(x, listTop, x + width, listBottom);
        for (int i = 0; i < pieces.size(); i++) {
            int rowY = listTop + i * HELPER_ROW - helperScroll;
            if (rowY + HELPER_ROW <= listTop || rowY >= listBottom) continue;
            char key = pieces.get(i).getKey();
            boolean allowed = rule.keys().contains(key);
            if (ToolGui.inside(mouseX, mouseY, x, rowY, width, HELPER_ROW)) {
                gfx.fill(x, rowY, x + width, rowY + HELPER_ROW, ToolGui.HOVER);
            }
            Block block = helperBlock(pieces.get(i).getValue());
            int textX = x + 3;
            gfx.drawString(this.font, allowed ? "✓" : "✗", textX, rowY + 5, allowed ? 0xFF55D76A : 0xFFFF5555, false);
            textX += 10;
            if (block != null && !block.asItem().getDefaultInstance().isEmpty()) {
                gfx.renderItem(block.asItem().getDefaultInstance(), textX, rowY + 1);
                textX += 19;
            }
            Component name = block != null ? block.getName() : pieces.get(i).getValue().piece().createDisplayComponent();
            drawClipped(gfx, name, textX, rowY + 5, x + width - textX - 3, allowed ? TEXT : LABEL);
        }
        gfx.disableScissor();
    }

    private void drawSmallButton(GuiGraphics gfx, int x, int y, int width, Component text, int mouseX, int mouseY) {
        ToolGui.drawButton(gfx, this.font, x, y, width, text, ToolGui.inside(mouseX, mouseY, x, y, width, 12), false);
    }

    private boolean helperMouseClicked(double mouseX, double mouseY) {
        int x = helperX();
        int width = helperWidth();
        if (mouseX < x || mouseX >= x + width) return false;
        if (selected == null) return true;
        HelperSlotOverrides.Rule rule = HelperSlotOverrides.effective(selected, true);
        int y = helperButtonY();
        if (mouseY >= y && mouseY < y + 12) {
            int bx = helperButtonsX();
            if (mouseX >= bx && mouseX < bx + 12) {
                // "no limit" sits below 0: ... 1, 0, no limit
                int next = rule.maxHelpers() <= 0 ? -1 : rule.maxHelpers() - 1;
                sendHelperEdit(HelperSlotOverrides.Action.SET_MAX, ' ', next);
            } else if (mouseX >= bx + 46 && mouseX < bx + 58) {
                int next = Math.min(HelperSlotOverrides.MAX_LIMIT, rule.maxHelpers() + 1);
                sendHelperEdit(HelperSlotOverrides.Action.SET_MAX, ' ', next);
            } else if (mouseX >= bx + 62 && mouseX < bx + 100) {
                sendHelperEdit(HelperSlotOverrides.Action.RESET, ' ', 0);
            }
            return true;
        }
        if (mouseY >= helperListTop() && mouseY < adminListBottom()) {
            int index = ((int) mouseY - helperListTop() + helperScroll) / HELPER_ROW;
            List<Map.Entry<Character, StructureLayoutPiece>> pieces = helperPieces();
            if (index >= 0 && index < pieces.size()) {
                sendHelperEdit(HelperSlotOverrides.Action.TOGGLE_KEY, pieces.get(index).getKey(), 0);
            }
            return true;
        }
        return true;
    }

    private void sendHelperEdit(HelperSlotOverrides.Action action, char key, int value) {
        if (selected == null) return;
        MMNetwork.INSTANCE.sendToServer(new HelperSlotEditPkt(action, selected.id(), key, value));
        playClick();
    }

    private List<String> adminCategories() {
        List<String> result = new ArrayList<>();
        result.add(StructureCategories.DEFAULT);
        result.addAll(StructureCategories.clientSnapshot().categories());
        return result;
    }

    private void openCategoryPopup(GalleryModel.Entry entry) {
        if (!canManageCategories()) return;
        categoryPopupTarget = entry;
        categoryPopupScroll = 0;
        int popupWidth = 140;
        int popupHeight = Math.min(8, adminCategories().size()) * 12 + 6;
        categoryPopupX = Mth.clamp(lastClickX + 5, leftPos + INSET, leftPos + imageWidth - INSET - popupWidth);
        categoryPopupY = Mth.clamp(lastClickY, topPos + TOP, topPos + bandBottom - popupHeight);
        playClick();
    }

    private int popupHeight() { return Math.min(8, adminCategories().size()) * 12 + 6; }

    private boolean isOnCategoryPopup(double mouseX, double mouseY) {
        return categoryPopupTarget != null && mouseX >= categoryPopupX && mouseX < categoryPopupX + 140
                && mouseY >= categoryPopupY && mouseY < categoryPopupY + popupHeight();
    }

    private void drawCategoryPopup(GuiGraphics gfx, int mouseX, int mouseY) {
        List<String> categories = adminCategories();
        int visible = Math.min(8, categories.size());
        int x = categoryPopupX;
        int y = categoryPopupY;
        drawPanel(gfx, x, y, 140, visible * 12 + 6);
        gfx.enableScissor(x + 3, y + 3, x + 137, y + 3 + visible * 12);
        for (int row = 0; row < visible; row++) {
            int index = row + categoryPopupScroll;
            if (index >= categories.size()) break;
            int rowY = y + 3 + row * 12;
            if (mouseX >= x + 3 && mouseX < x + 137 && mouseY >= rowY && mouseY < rowY + 12) {
                gfx.fill(x + 3, rowY, x + 137, rowY + 12, 0xFF3A4A6A);
            }
            drawClipped(gfx, Component.literal(categories.get(index)), x + 6, rowY + 2, 126, TEXT);
        }
        gfx.disableScissor();
        if (categories.size() > visible) {
            int trackHeight = visible * 12;
            int thumb = Math.max(8, trackHeight * visible / categories.size());
            int thumbY = y + 3 + (trackHeight - thumb) * categoryPopupScroll / (categories.size() - visible);
            gfx.fill(x + 135, y + 3, x + 137, y + 3 + trackHeight, 0xFF383838);
            gfx.fill(x + 135, thumbY, x + 137, thumbY + thumb, 0xFFB0B0B0);
        }
    }

    private void drawAdminButton(GuiGraphics gfx, int x, int y, int width, String key, int mouseX, int mouseY) {
        ToolGui.drawButton(gfx, this.font, x, y, width, Component.translatable(key),
                ToolGui.inside(mouseX, mouseY, x, y, width, 12), false);
    }

    private boolean adminMouseClicked(double mouseX, double mouseY, int button) {
        if (button != 0 || !canManageCategories()) return false;
        if (helperMouseClicked(mouseX, mouseY)) return true;
        int x = adminX();
        int width = categoryWidth();
        if (mouseY >= adminButtonY() && mouseY < adminButtonY() + 12) {
            String name = categoryNameBox.getValue().strip();
            if (mouseX >= x + width - 146 && mouseX < x + width - 104) {
                MMNetwork.INSTANCE.sendToServer(new StructureCategoryEditPkt(StructureCategories.Action.CREATE, "", name));
                return true;
            }
            if (mouseX >= x + width - 100 && mouseX < x + width - 46) {
                if (!adminSelectedCategory.equals(StructureCategories.DEFAULT)) {
                    MMNetwork.INSTANCE.sendToServer(new StructureCategoryEditPkt(StructureCategories.Action.RENAME, adminSelectedCategory, name));
                }
                return true;
            }
            if (mouseX >= x + width - 42 && mouseX < x + width) {
                if (!adminSelectedCategory.equals(StructureCategories.DEFAULT)) {
                    MMNetwork.INSTANCE.sendToServer(new StructureCategoryEditPkt(StructureCategories.Action.DELETE, adminSelectedCategory, ""));
                }
                return true;
            }
        }
        if (mouseX >= x && mouseX < x + width && mouseY >= adminListTop() && mouseY < adminListBottom()) {
            int index = ((int) mouseY - adminListTop() + adminScroll) / 12;
            List<String> categories = adminCategories();
            if (index < 0 || index >= categories.size()) return true;
            adminSelectedCategory = categories.get(index);
            categoryNameBox.setValue(adminSelectedCategory.equals(StructureCategories.DEFAULT) ? "" : adminSelectedCategory);
            String key = selectedStructureKey();
            if (key != null) MMNetwork.INSTANCE.sendToServer(new StructureCategoryEditPkt(
                    StructureCategories.Action.ASSIGN, key, adminSelectedCategory));
            return true;
        }
        return false;
    }

    private boolean adminMouseScrolled(double mouseX, double mouseY, double delta) {
        if (mouseX >= helperX() && mouseX < helperX() + helperWidth() && mouseY >= helperListTop() && mouseY < adminListBottom()) {
            int max = Math.max(0, helperPieces().size() * HELPER_ROW - (adminListBottom() - helperListTop()));
            helperScroll = Mth.clamp(helperScroll - (int) Math.signum(delta) * 24, 0, max);
            return true;
        }
        if (mouseX < adminX() || mouseX >= adminX() + categoryWidth() ||
                mouseY < adminListTop() || mouseY >= adminListBottom()) return false;
        int max = Math.max(0, adminCategories().size() * 12 - (adminListBottom() - adminListTop()));
        adminScroll = Mth.clamp(adminScroll - (int) Math.signum(delta) * 24, 0, max);
        return true;
    }

    private void drawTabs(GuiGraphics gfx, int mouseX, int mouseY) {
        for (Tab each : Tab.values()) {
            if (each == Tab.ADMIN && !canManageCategories()) continue;
            Rect2i area = tabArea(each);
            boolean active = each == tab;
            ToolGui.drawButton(gfx, this.font, area.getX(), area.getY(), area.getWidth(), area.getHeight(), Component.empty(),
                    area.contains(mouseX, mouseY), active);
            gfx.blit(each.icon, area.getX() + area.getWidth() - TAB + 3, area.getY() + 3,
                    0, 0, 16, 16, 16, 16);
        }
    }

    /** The active tab reaches a little further into the window, so it looks attached. */
    private Rect2i tabArea(Tab each) {
        int x = this.leftPos + imageWidth - (each == tab ? 3 : 1);
        int width = TAB + (each == tab ? 2 : 0);
        return new Rect2i(x, this.topPos + TOP + each.ordinal() * TAB_STEP, width, TAB);
    }

    /** For JEI: the tabs lie outside the window's own area. */
    public List<Rect2i> getTabAreas() {
        var areas = new ArrayList<Rect2i>();
        for (Tab each : Tab.values()) {
            if (each == Tab.ADMIN && !canManageCategories()) continue;
            areas.add(tabArea(each));
        }
        return areas;
    }

    /** The drawn material row under the pointer, for JEI recipe lookup and bookmarks. */
    @Nullable
    public ItemStack getJeiMaterialAt(double mouseX, double mouseY) {
        ToolMaterialsTab list = activeMaterialsAt(mouseX, mouseY);
        return list == null ? null : list.ingredientAt(mouseX, mouseY);
    }

    @Nullable
    public Rect2i getJeiMaterialAreaAt(double mouseX, double mouseY) {
        ToolMaterialsTab list = activeMaterialsAt(mouseX, mouseY);
        return list == null ? null : list.ingredientAreaAt(mouseX, mouseY);
    }

    @Nullable
    private ToolMaterialsTab activeMaterialsAt(double mouseX, double mouseY) {
        if (categoryPopupTarget != null && isOnCategoryPopup(mouseX, mouseY)) return null;
        if (tab == Tab.STORE) return store.materials();
        if (tab == Tab.STRUCTURES && showDetail) return detail.materials();
        return null;
    }

    @Nullable
    private Tab tabAt(double mouseX, double mouseY) {
        for (Tab each : Tab.values()) {
            if (each == Tab.ADMIN && !canManageCategories()) continue;
            if (tabArea(each).contains((int) mouseX, (int) mouseY)) {
                return each;
            }
        }
        return null;
    }

    private void drawClipped(GuiGraphics gfx, Component text, int x, int y, int maxWidth, int color) {
        TextRenderUtil.drawClipped(gfx, this.font, text, x, y, maxWidth, color);
    }

    @Override
    protected void renderLabels(@NotNull GuiGraphics gfx, int mouseX, int mouseY) {
        if (tab == Tab.STORE || (tab == Tab.STRUCTURES && showDetail)) return;
        drawClipped(gfx, this.title, INSET, 6, imageWidth - 2 * INSET, ToolGui.TITLE);
    }

    /** Store slots hold up to 512: counts above two digits are drawn compact, like the item port's screen. */
    @Override
    protected void renderSlot(@NotNull GuiGraphics gfx, @NotNull Slot slot) {
        ItemStack stack = slot.getItem();
        if (!(slot instanceof ToolSlot) || stack.getCount() < 100) {
            super.renderSlot(gfx, slot);
            return;
        }
        gfx.renderItem(stack, slot.x, slot.y, slot.x + slot.y * this.imageWidth);
        gfx.renderItemDecorations(this.font, stack, slot.x, slot.y, "");
        CountFormat.drawSlotCount(gfx, slot.x - 1, slot.y - 1, stack.getCount());
    }

    @Override
    public void render(@NotNull GuiGraphics gfx, int mouseX, int mouseY, float partialTick) {
        renderBackground(gfx);
        super.render(gfx, mouseX, mouseY, partialTick);
        renderTooltip(gfx, mouseX, mouseY);
        if (this.hoveredSlot != null && this.hoveredSlot.hasItem()) {
            return;
        }
        List<Component> tooltip = null;
        Tab hoveredTab = tabAt(mouseX, mouseY);
        if (categoryPopupTarget != null && isOnCategoryPopup(mouseX, mouseY)) return;
        if (this.hoveredSlot instanceof ToolSlot && this.menu.getCarried().isEmpty()) {
            // the store has no label on screen
            tooltip = List.of(Component.translatable("gui.mm.tool.store"));
        } else if (hoveredTab != null) {
            tooltip = List.of(Component.translatable(switch (hoveredTab) {
                case STRUCTURES -> "gui.mm.tool.tab.structures";
                case SETTINGS -> "gui.mm.tool.tab.settings";
                case STORE -> "gui.mm.tool.tab.store";
                case CONFIG -> "config.mm.title";
                case ADMIN -> "gui.mm.tool.tab.admin";
            }));
        } else if (tab == Tab.SETTINGS) {
            tooltip = settings.tooltip(mouseX, mouseY);
        } else if (tab == Tab.STORE) {
            tooltip = store.tooltip(mouseX, mouseY);
        } else if (tab == Tab.ADMIN) {
            tooltip = null;
        } else if (tab == Tab.STRUCTURES && showDetail) {
            tooltip = detail.tooltip(mouseX, mouseY);
        } else if (tab == Tab.STRUCTURES && !showDetail && !search.isMouseOver(mouseX, mouseY)) {
            tooltip = gallery.tooltip(mouseX, mouseY);
        }
        if (tooltip != null) {
            gfx.renderComponentTooltip(this.font, tooltip, mouseX, mouseY);
        }
    }

    // ---- input ----

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (categoryPopupTarget != null) {
            if (button == 0 && isOnCategoryPopup(mouseX, mouseY)
                    && mouseY >= categoryPopupY + 3 && mouseY < categoryPopupY + popupHeight() - 3) {
                int index = categoryPopupScroll + ((int) mouseY - categoryPopupY - 3) / 12;
                List<String> categories = adminCategories();
                if (index >= 0 && index < categories.size()) {
                    MMNetwork.INSTANCE.sendToServer(new StructureCategoryEditPkt(StructureCategories.Action.ASSIGN,
                            StructureCategories.key(categoryPopupTarget.id(), categoryPopupTarget.builder()), categories.get(index)));
                    playClick();
                }
            }
            categoryPopupTarget = null;
            return true;
        }
        if (!search.isMouseOver(mouseX, mouseY)) {
            unfocusSearch();
        }
        Tab clickedTab = tabAt(mouseX, mouseY);
        if (clickedTab != null) {
            switchTab(clickedTab);
            return true;
        }
        if (tab == Tab.SETTINGS) {
            if (settings.mouseClicked(mouseX, mouseY, button)) {
                return true;
            }
        } else if (tab == Tab.ADMIN) {
            if (categoryNameBox.isMouseOver(mouseX, mouseY)) return super.mouseClicked(mouseX, mouseY, button);
            unfocusCategoryName();
            if (adminMouseClicked(mouseX, mouseY, button)) return true;
        } else if (tab == Tab.STRUCTURES && !showDetail) {
            lastClickX = (int) mouseX;
            lastClickY = (int) mouseY;
            if (gallery.mouseClicked(mouseX, mouseY, button)) {
                return true;
            }
        } else if (tab == Tab.STRUCTURES) {
            if (detail.mouseClicked(mouseX, mouseY, button)) {
                playClick();
                return true;
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    protected boolean hasClickedOutside(double mouseX, double mouseY, int guiLeft, int guiTop, int mouseButton) {
        // the tabs are outside the window, but clicking them must not drop the carried stack
        return super.hasClickedOutside(mouseX, mouseY, guiLeft, guiTop, mouseButton) && tabAt(mouseX, mouseY) == null;
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double delta) {
        if (isOnCategoryPopup(mouseX, mouseY)) {
            int max = Math.max(0, adminCategories().size() - 8);
            categoryPopupScroll = Mth.clamp(categoryPopupScroll - (int) Math.signum(delta), 0, max);
            return true;
        }
        if (tab == Tab.SETTINGS) {
            if (settings.mouseScrolled(mouseX, mouseY, delta)) {
                return true;
            }
        } else if (tab == Tab.ADMIN) {
            if (adminMouseScrolled(mouseX, mouseY, delta)) return true;
        } else if (tab == Tab.STORE) {
            if (store.mouseScrolled(mouseX, mouseY, delta)) {
                return true;
            }
        } else if (!showDetail) {
            if (gallery.mouseScrolled(mouseX, mouseY, delta)) {
                return true;
            }
        } else if (detail.mouseScrolled(mouseX, mouseY, delta)) {
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, delta);
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        if (tab == Tab.STRUCTURES && showDetail && detail.mouseDragged(mouseX, mouseY, button)) return true;
        if (tab == Tab.STRUCTURES && !showDetail && gallery.mouseDragged(mouseX, mouseY, button)) return true;
        return super.mouseDragged(mouseX, mouseY, button, dragX, dragY);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        if (detail.mouseReleased(mouseX, mouseY, button)) return true;
        if (gallery.mouseReleased(mouseX, mouseY, button)) return true;
        return super.mouseReleased(mouseX, mouseY, button);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        // The inventory key (normally E) must type into the category name instead of closing the menu.
        if (categoryNameBox.visible && categoryNameBox.isFocused()) {
            if (keyCode == GLFW.GLFW_KEY_ESCAPE) {
                unfocusCategoryName();
                return true;
            }
            categoryNameBox.keyPressed(keyCode, scanCode, modifiers);
            return true;
        }
        // while typing a search, keys go to the search box (so E or number keys don't act on the inventory)
        if (search.visible && search.isFocused()) {
            if (keyCode == GLFW.GLFW_KEY_ESCAPE) {
                unfocusSearch();
                return true;
            }
            search.keyPressed(keyCode, scanCode, modifiers);
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }
}
