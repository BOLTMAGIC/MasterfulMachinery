package io.ticticboom.mods.mm.client.tool.page;

import io.ticticboom.mods.mm.builder.TierPrefs;
import io.ticticboom.mods.mm.builder.structure.BuildableStructure;
import io.ticticboom.mods.mm.builder.structure.BuildableStructureRegistry;
import io.ticticboom.mods.mm.builder.structure.generated.GeneratedMachine;
import io.ticticboom.mods.mm.builder.structure.generated.GeneratedStructures;
import io.ticticboom.mods.mm.builder.structure.generated.Param;
import io.ticticboom.mods.mm.builder.structure.generated.TurbineGenerator;
import io.ticticboom.mods.mm.builder.structure.variant.VariantApply;
import io.ticticboom.mods.mm.builder.structure.variant.VariantDistribution;
import io.ticticboom.mods.mm.builder.structure.variant.VariantDistribution.Choice;
import io.ticticboom.mods.mm.builder.structure.variant.VariantRule;
import io.ticticboom.mods.mm.builder.structure.variant.VariantRules;
import net.minecraft.resources.ResourceLocation;
import java.util.Map;
import io.ticticboom.mods.mm.client.builder.StructureTierRows;
import io.ticticboom.mods.mm.client.gui.util.GuiPos;
import io.ticticboom.mods.mm.client.structure.GuiStructureRenderer;
import io.ticticboom.mods.mm.client.tool.ToolMaterialsTab;
import io.ticticboom.mods.mm.client.tool.ToolSettingsTab;
import io.ticticboom.mods.mm.client.tool.page.GalleryModel.Entry;
import io.ticticboom.mods.mm.client.util.TextRenderUtil;
import io.ticticboom.mods.mm.networklink.NetworkLink;
import io.ticticboom.mods.mm.tool.ToolData;
import net.minecraft.Util;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.NavigableMap;
import java.util.function.Consumer;
import java.util.function.ObjIntConsumer;
import java.util.function.Supplier;

/**
 * One structure, opened from the gallery. Header: back, the name, and {@code ◀ n / N ▶} through its tiers. Left: the
 * 3D preview with rotate / reset / spin buttons, the block count, a layer slider on the right edge and a controls
 * hint. Right: the Materials (with a red count of what is short) and Ports sub-tabs.
 */
public class DetailPage implements ToolPage {
    private static final int GAP = 4;
    private static final int HEADER = 14;
    private static final int BUTTON = 12;
    private static final int SLIDER = 8;
    private static final int HINT = 11;
    private static final int PORT_ROW = 14;
    private static final double ROTATE_STEP = 45;
    private static final double SPIN_PER_SECOND = 30;
    // the sub-tab, remembered while the game runs
    private enum SubTab { MATERIALS, SETTINGS, PORTS, VARIANTS }

    /** Where the Settings sub-tab sends a change: setting key and its new value. */
    public interface ParamSink {
        void set(String key, int value);
    }

    /** Where the Variants sub-tab sends a pick: category, block (null = none), count (-1 = share the slots). */
    public interface VariantSink {
        void set(String category, @Nullable ResourceLocation block, int count);
    }

    // the sub-tab, remembered while the game runs; falls back to Materials where it doesn't exist
    private static SubTab subTab = SubTab.MATERIALS;
    private static final int VARIANT_ROW = 20;
    private static final int COUNT_WIDTH = 30;

    private final Font font;
    private final Supplier<@Nullable Selection> selection;
    private final Supplier<@Nullable GuiStructureRenderer> renderer;
    private final StructureFamilies families;
    private final Consumer<Entry> onStep;
    private final Runnable onBack;
    private final ToolMaterialsTab materials;
    private final TierPrefs prefs;
    private final ObjIntConsumer<String> setTier;
    private final Supplier<ItemStack> tool;
    private final VariantSink onVariant;
    private final ParamSink onParam;

    @Nullable
    private Selection last;
    private StructureTierRows tierRows = new StructureTierRows(null);
    // -1: all layers, else a layer from the bottom
    private int layer = -1;
    private boolean spinning;
    private long lastFrame;
    private boolean draggingSlider;
    private int portScroll;

    private int x;
    private int y;
    private int width;
    private int height;
    private int previewWidth;
    private int sideX;

    public DetailPage(Font font, Supplier<@Nullable Selection> selection, Supplier<@Nullable GuiStructureRenderer> renderer,
                      StructureFamilies families, Consumer<Entry> onStep, Runnable onBack, ToolMaterialsTab materials,
                      TierPrefs prefs, ObjIntConsumer<String> setTier, Supplier<ItemStack> tool, VariantSink onVariant,
                      ParamSink onParam) {
        this.font = font;
        this.selection = selection;
        this.renderer = renderer;
        this.families = families;
        this.onStep = onStep;
        this.onBack = onBack;
        this.materials = materials;
        this.prefs = prefs;
        this.setTier = setTier;
        this.tool = tool;
        this.onVariant = onVariant;
        this.onParam = onParam;
        materials.setTitled(false);
    }

    @Override
    public void setBounds(int x, int y, int width, int height) {
        this.x = x;
        this.y = y;
        this.width = width;
        this.height = height;
        this.previewWidth = (width - GAP) * 64 / 100;
        this.sideX = x + previewWidth + GAP;
        materials.setBounds(sideX + 2, listTop(), x + width - sideX - 4, y + height - 2 - listTop());
    }

    @Override
    public ToolMaterialsTab materials() {
        Selection current = selection.get();
        return current == null || activeTab(current) == SubTab.MATERIALS ? materials : null;
    }

    // ---- areas ----

    private int bodyY() {
        return y + HEADER + 2;
    }

    private int bodyHeight() {
        return y + height - bodyY();
    }

    /** The 3D view: inside the preview panel, left of the layer slider, above the hint line. */
    private GuiPos viewport() {
        return GuiPos.of(x + 2, bodyY() + 2, previewWidth - 4 - SLIDER - 2, bodyHeight() - 4 - HINT);
    }

    private int sliderX() {
        return x + previewWidth - 2 - SLIDER;
    }

    private int sliderTop() {
        return bodyY() + 4;
    }

    private int sliderBottom() {
        return bodyY() + bodyHeight() - 2 - HINT - 10;
    }

    private int subTabWidth() {
        Selection current = selection.get();
        int count = current == null ? 1 : tabs(current).size();
        return (x + width - sideX - 4) / count;
    }

    /** The sub-tabs this structure has: Materials always, Ports for MM structures, Variants where a rule matches. */
    private List<SubTab> tabs(Selection current) {
        List<SubTab> tabs = new java.util.ArrayList<>();
        tabs.add(SubTab.MATERIALS);
        if (GeneratedStructures.get(current.entry().id()) != null) tabs.add(SubTab.SETTINGS);
        if (current.model() != null) tabs.add(SubTab.PORTS);
        if (variantRule(current) != null) tabs.add(SubTab.VARIANTS);
        return tabs;
    }

    private SubTab activeTab(Selection current) {
        return tabs(current).contains(subTab) ? subTab : SubTab.MATERIALS;
    }

    /** The variant rule for this builder structure, when it has slots for it. */
    @Nullable
    private VariantRule variantRule(Selection current) {
        if (current.builder() == null) return null;
        VariantRule rule = VariantRules.CLIENT.ruleFor(current.entry().id());
        BuildableStructure file = BuildableStructureRegistry.CLIENT.get(current.entry().id());
        return rule == null || file == null || VariantApply.slotCount(file, rule) == 0 ? null : rule;
    }

    private int meY() {
        return bodyY() + 2 + BUTTON + 2;
    }

    private int listTop() {
        return meY() + (NetworkLink.AVAILABLE ? 11 : 0);
    }

    /** "Tier 3 / 9" */
    private static String tierText(StructureFamilies.Position position) {
        return Component.translatable("gui.mm.tool.detail.tier", position.index(), position.size()).getString();
    }

    private int backWidth() {
        return font.width(Component.translatable("gui.mm.tool.detail.back")) + 10;
    }

    // ---- state ----

    /** A new structure starts from the whole view, all layers and no spin. */
    private void syncSelection(@Nullable Selection current) {
        if (current == null ? last == null : last != null && current.entry().equals(last.entry())) return;
        last = current;
        layer = -1;
        spinning = false;
        portScroll = 0;
        tierRows = new StructureTierRows(current == null ? null : current.model());
    }

    private int layerCount() {
        GuiStructureRenderer view = renderer.get();
        if (view == null) return 0;
        view.init();
        return view.getStructureSize().y + 1;
    }

    private int blockCount(Selection current) {
        if (current.builder() != null) return current.builder().blockCount();
        // positioned pieces plus the controller
        return current.model() == null ? 0 : current.model().layout().getPositionedPieces().size() + 1;
    }

    // ---- drawing ----

    @Override
    public void render(GuiGraphics gfx, int mouseX, int mouseY, float partialTick) {
        Selection current = selection.get();
        syncSelection(current);
        if (current == null) {
            onBack.run();
            return;
        }
        drawHeader(gfx, current, mouseX, mouseY);
        ToolGui.drawPanel(gfx, x, bodyY(), previewWidth, bodyHeight());
        drawPreview(gfx, current, mouseX, mouseY);
        ToolGui.drawPanel(gfx, sideX, bodyY(), x + width - sideX, bodyHeight());
        drawSide(gfx, current, mouseX, mouseY);
    }

    private void drawHeader(GuiGraphics gfx, Selection current, int mouseX, int mouseY) {
        int back = backWidth();
        ToolGui.drawButton(gfx, font, x, y, back, Component.translatable("gui.mm.tool.detail.back"),
                ToolGui.inside(mouseX, mouseY, x, y, back, BUTTON), false);
        int nameRight = x + width;
        StructureFamilies.Position position = families.position(current.entry());
        if (position != null) {
            String count = tierText(position);
            int countWidth = font.width(count);
            int right = x + width - BUTTON;
            int left = right - countWidth - 8 - BUTTON;
            ToolGui.drawButton(gfx, font, left, y, BUTTON, Component.literal("◀"),
                    ToolGui.inside(mouseX, mouseY, left, y, BUTTON, BUTTON), false);
            gfx.drawString(font, count, left + BUTTON + 4, y + 2, ToolGui.ACCENT_ON_GREY, false);
            ToolGui.drawButton(gfx, font, right, y, BUTTON, Component.literal("▶"),
                    ToolGui.inside(mouseX, mouseY, right, y, BUTTON, BUTTON), false);
            nameRight = left - 6;
        }
        TextRenderUtil.drawClipped(gfx, font, current.name(), x + back + 6, y + 2, nameRight - x - back - 6, ToolGui.TITLE);
    }

    private void drawPreview(GuiGraphics gfx, Selection current, int mouseX, int mouseY) {
        GuiPos view = viewport();
        GuiStructureRenderer structure = renderer.get();
        if (structure != null) {
            long now = Util.getMillis();
            if (spinning && lastFrame > 0) structure.rotate(SPIN_PER_SECOND * (now - lastFrame) / 1000.0);
            lastFrame = now;
            gfx.pose().pushPose();
            gfx.pose().setIdentity();
            structure.setViewport(view);
            structure.init();
            structure.setYSlice(layer >= 0, structure.getMinBound().y() + layer);
            structure.render(gfx, mouseX, mouseY, isOnView(mouseX, mouseY));
            gfx.pose().popPose();
        }
        drawViewButtons(gfx, mouseX, mouseY);
        String blocks = Component.translatable("gui.mm.tool.detail.blocks", blockCount(current)).getString();
        gfx.drawString(font, blocks, view.x() + view.w() - font.width(blocks) - 3, view.y() + 3, ToolGui.LABEL, false);
        drawSlider(gfx, mouseX, mouseY);
        int hintY = bodyY() + bodyHeight() - 2 - HINT + 2;
        if (current.builder() != null && !current.builder().buildable()) {
            //noinspection DataFlowIssue - not buildable means there is an unbuildable block
            TextRenderUtil.drawClipped(gfx, font, Component.translatable("gui.mm.tool.unbuildable",
                    current.builder().unbuildableBlock().getName()), x + 4, hintY, previewWidth - 8, ToolGui.ADJUSTED);
        } else {
            TextRenderUtil.drawClipped(gfx, font, Component.translatable("gui.mm.tool.detail.hint"), x + 4, hintY,
                    previewWidth - 8, ToolGui.LABEL);
        }
    }

    /** ↺ ↻ Reset Spin, over the view's top left; returns their x positions through {@link #viewButtonX}. */
    private void drawViewButtons(GuiGraphics gfx, int mouseX, int mouseY) {
        int by = viewport().y() + 2;
        for (int i = 0; i < 4; i++) {
            int bx = viewButtonX(i);
            int bw = viewButtonWidth(i);
            ToolGui.drawButton(gfx, font, bx, by, bw, viewButtonLabel(i), ToolGui.inside(mouseX, mouseY, bx, by, bw, BUTTON),
                    i == 3 && spinning);
            if (i < 2) drawRotateIcon(gfx, bx + (bw - 7) / 2, by + 2, i == 1);
        }
    }

    // a 7x8 circular arrow, its head at the top right (clockwise); mirrored for counter-clockwise
    private static final String[] ROTATE_ICON = {
            "..XXXX.",
            ".X..XX.",
            "X...X.X",
            "X......",
            "X.....X",
            "X.....X",
            ".X...X.",
            "..XXX.."};

    private static void drawRotateIcon(GuiGraphics gfx, int ix, int iy, boolean clockwise) {
        for (int row = 0; row < ROTATE_ICON.length; row++) {
            String line = ROTATE_ICON[row];
            for (int col = 0; col < line.length(); col++) {
                if (line.charAt(col) != 'X') continue;
                int px = ix + (clockwise ? col : line.length() - 1 - col);
                gfx.fill(px, iy + row, px + 1, iy + row + 1, 0xFFE0E0E0);
            }
        }
    }

    private Component viewButtonLabel(int index) {
        return switch (index) {
            case 0, 1 -> Component.empty();
            case 2 -> Component.translatable("gui.mm.tool.detail.reset");
            default -> Component.translatable("gui.mm.tool.detail.spin");
        };
    }

    private int viewButtonWidth(int index) {
        return index < 2 ? BUTTON + 3 : font.width(viewButtonLabel(index)) + 10;
    }

    private int viewButtonX(int index) {
        int bx = viewport().x() + 2;
        for (int i = 0; i < index; i++) bx += viewButtonWidth(i) + 2;
        return bx;
    }

    private int viewButtonAt(double mouseX, double mouseY) {
        int by = viewport().y() + 2;
        for (int i = 0; i < 4; i++) {
            if (ToolGui.inside(mouseX, mouseY, viewButtonX(i), by, viewButtonWidth(i), BUTTON)) return i;
        }
        return -1;
    }

    private boolean isOnView(double mouseX, double mouseY) {
        GuiPos view = viewport();
        return ToolGui.inside(mouseX, mouseY, view.x(), view.y(), view.w(), view.h()) && viewButtonAt(mouseX, mouseY) < 0;
    }

    /**
     * Layer slider stops from the top: the top layer ... the bottom layer, then "all" at the bottom end.
     * Stop {@code s} is layer {@code count - 1 - s}; stop {@code count} is all layers.
     */
    private int stop() {
        int count = layerCount();
        return layer < 0 ? count : count - 1 - layer;
    }

    private void setStop(int stop) {
        int count = layerCount();
        int clamped = Mth.clamp(stop, 0, count);
        layer = clamped == count ? -1 : count - 1 - clamped;
    }

    private void drawSlider(GuiGraphics gfx, int mouseX, int mouseY) {
        int count = layerCount();
        if (count < 2) return;
        int sx = sliderX();
        int top = sliderTop();
        int bottom = sliderBottom();
        gfx.fill(sx + 3, top, sx + 5, bottom, 0xFF383838);
        int thumbY = top + (bottom - top - 6) * stop() / count;
        boolean hovered = draggingSlider || ToolGui.inside(mouseX, mouseY, sx, top, SLIDER, bottom - top);
        gfx.fill(sx, thumbY, sx + SLIDER, thumbY + 6, hovered ? 0xFFFFFFFF : ToolGui.ACCENT);
        String label = layer < 0 ? Component.translatable("gui.mm.tool.detail.all_layers").getString()
                : String.valueOf(layer + 1);
        gfx.drawString(font, label, sx + SLIDER - font.width(label), bottom + 2, ToolGui.LABEL, false);
    }

    private void sliderTo(double mouseY) {
        int count = layerCount();
        int top = sliderTop();
        int bottom = sliderBottom();
        double t = (mouseY - top) / Math.max(1, bottom - top);
        setStop((int) Math.round(t * count));
    }

    private void drawSide(GuiGraphics gfx, Selection current, int mouseX, int mouseY) {
        int tabY = bodyY() + 2;
        int tabWidth = subTabWidth();
        materials.refresh(current.model(), current.builder());
        int missing = materials.missingCount();
        MutableComponent materialsLabel = Component.translatable("gui.mm.tool.detail.tab.materials").copy();
        if (missing > 0) {
            materialsLabel.append(Component.literal(" " + missing).withStyle(Style.EMPTY.withColor(ToolGui.RED & 0xFFFFFF)));
        }
        List<SubTab> tabs = tabs(current);
        SubTab active = activeTab(current);
        for (int i = 0; i < tabs.size(); i++) {
            int tabX = sideX + 2 + i * tabWidth;
            Component label = switch (tabs.get(i)) {
                case MATERIALS -> materialsLabel;
                case SETTINGS -> Component.translatable("gui.mm.tool.detail.tab.settings");
                case PORTS -> Component.translatable("gui.mm.tool.detail.tab.ports");
                case VARIANTS -> Component.translatable("gui.mm.tool.detail.tab.variants");
            };
            ToolGui.drawButton(gfx, font, tabX, tabY, tabWidth, label, ToolGui.inside(mouseX, mouseY, tabX, tabY, tabWidth, BUTTON),
                    tabs.get(i) == active);
        }
        if (active == SubTab.PORTS) {
            drawPorts(gfx, mouseX, mouseY);
            return;
        }
        if (active == SubTab.VARIANTS) {
            drawVariants(gfx, current, mouseX, mouseY);
            return;
        }
        if (active == SubTab.SETTINGS) {
            drawSettings(gfx, current, mouseX, mouseY);
            return;
        }
        if (NetworkLink.AVAILABLE) {
            boolean bound = ToolData.network(tool.get()) != null;
            TextRenderUtil.drawClipped(gfx, font, Component.translatable(bound ? "gui.mm.tool.detail.me.on" : "gui.mm.tool.detail.me.off"),
                    sideX + 4, meY() + 1, x + width - sideX - 8, bound ? ToolGui.GREEN : ToolGui.LABEL);
        }
        materials.render(gfx, current.model(), current.builder());
    }

    private int portsTop() {
        return meY();
    }

    private int portsBottom() {
        return y + height - 2;
    }

    private List<String> portKeys() {
        return List.copyOf(tierRows.rows().keySet());
    }

    private int portArrowLeft() {
        int labels = 0;
        for (String key : portKeys()) {
            labels = Math.max(labels, font.width(ToolSettingsTab.rowName(key, tierRows.rows().get(key))));
        }
        // at most half the panel for the labels; the block names get the rest
        return sideX + 4 + Math.min(labels + 6, (x + width - sideX) / 2);
    }

    private int portValueWidth() {
        return x + width - 4 - BUTTON - 2 - (portArrowLeft() + BUTTON + 2);
    }

    private void drawPorts(GuiGraphics gfx, int mouseX, int mouseY) {
        int top = portsTop();
        int bottom = portsBottom();
        int left = sideX + 4;
        if (tierRows.isEmpty()) {
            TextRenderUtil.drawClipped(gfx, font, Component.translatable("gui.mm.tool.ports.fixed"), left, top + 3,
                    x + width - sideX - 8, ToolGui.LABEL);
            return;
        }
        List<String> keys = portKeys();
        portScroll = Mth.clamp(portScroll, 0, Math.max(0, keys.size() * PORT_ROW - (bottom - top)));
        int arrowLeft = portArrowLeft();
        int valueX = arrowLeft + BUTTON + 2;
        int arrowRight = valueX + portValueWidth();
        gfx.enableScissor(sideX + 2, top, x + width - 2, bottom);
        for (int i = 0; i < keys.size(); i++) {
            int rowY = top + i * PORT_ROW - portScroll;
            if (rowY + PORT_ROW <= top || rowY >= bottom) continue;
            String key = keys.get(i);
            NavigableMap<Integer, Block> tiers = tierRows.rows().get(key);
            TextRenderUtil.drawClipped(gfx, font, ToolSettingsTab.rowName(key, tiers), left, rowY + 3, arrowLeft - left - 4,
                    ToolGui.LABEL);
            int preferred = prefs.get(key);
            Block block = tierRows.chosenBlock(key, preferred);
            boolean adjusted = tierRows.adjusted(key, preferred);
            Component value = Component.literal((block == null ? "?" : block.getName().getString()) + (adjusted ? "*" : ""));
            ToolGui.drawButton(gfx, font, arrowLeft, rowY + 1, BUTTON, Component.literal("◀"),
                    ToolGui.inside(mouseX, mouseY, arrowLeft, rowY + 1, BUTTON, BUTTON), false);
            TextRenderUtil.drawClipped(gfx, font, value, valueX + 2, rowY + 3, portValueWidth() - 4,
                    adjusted ? ToolGui.ADJUSTED : ToolGui.TEXT);
            ToolGui.drawButton(gfx, font, arrowRight, rowY + 1, BUTTON, Component.literal("▶"),
                    ToolGui.inside(mouseX, mouseY, arrowRight, rowY + 1, BUTTON, BUTTON), false);
        }
        gfx.disableScissor();
    }

    // ---- settings (generated machines) ----

    private static final int SETTING_ROW = 18;
    private static final int SWITCH_W = 24;

    private int settingsTop() {
        return meY();
    }

    private int settingValueWidth() {
        return Math.min(90, (x + width - sideX) / 2);
    }

    private int settingLeftArrow() {
        return x + width - 4 - BUTTON * 2 - 4 - settingValueWidth();
    }

    private Component settingValue(Param param, int value) {
        return switch (param.kind()) {
            case AUTO_NUMBER -> value == Param.AUTO ? Component.translatable("gui.mm.tool.variants.auto") : Component.literal(String.valueOf(value));
            case CHOICE -> Component.translatable(param.choices().get(value));
            default -> Component.literal(String.valueOf(value));
        };
    }

    private void drawSettings(GuiGraphics gfx, Selection current, int mouseX, int mouseY) {
        GeneratedMachine machine = GeneratedStructures.get(current.entry().id());
        if (machine == null) return;
        Map<String, Integer> values = ToolData.params(tool.get(), machine.id());
        int rowY = settingsTop();
        int leftArrow = settingLeftArrow();
        int rightArrow = x + width - 4 - BUTTON;
        for (Param param : machine.generator().params()) {
            int value = param.value(values);
            if (ToolGui.inside(mouseX, mouseY, sideX + 2, rowY, x + width - sideX - 4, SETTING_ROW)) {
                gfx.fill(sideX + 2, rowY, x + width - 2, rowY + SETTING_ROW, ToolGui.HOVER);
            }
            TextRenderUtil.drawClipped(gfx, font, Component.translatable("mm.generated.param." + param.key()), sideX + 6, rowY + 5,
                    leftArrow - sideX - 10, ToolGui.TEXT);
            int controlY = rowY + (SETTING_ROW - BUTTON) / 2;
            if (param.kind() == Param.Kind.TOGGLE) {
                int switchX = rightArrow + BUTTON - SWITCH_W;
                gfx.fill(switchX, controlY, switchX + SWITCH_W, controlY + BUTTON, value == 1 ? ToolGui.GREEN : 0xFF3A4654);
                int knobX = value == 1 ? switchX + SWITCH_W - BUTTON + 1 : switchX + 1;
                gfx.fill(knobX, controlY + 1, knobX + BUTTON - 2, controlY + BUTTON - 1, 0xFFF0F0F0);
            } else {
                ToolGui.drawButton(gfx, font, leftArrow, controlY, BUTTON, Component.literal("◀"),
                        ToolGui.inside(mouseX, mouseY, leftArrow, controlY, BUTTON, BUTTON), false);
                Component text = settingValue(param, value);
                int textX = leftArrow + BUTTON + 2 + (settingValueWidth() - font.width(text)) / 2;
                TextRenderUtil.drawClipped(gfx, font, text, textX, rowY + 5, settingValueWidth(), ToolGui.ACCENT);
                ToolGui.drawButton(gfx, font, rightArrow, controlY, BUTTON, Component.literal("▶"),
                        ToolGui.inside(mouseX, mouseY, rightArrow, controlY, BUTTON, BUTTON), false);
            }
            rowY += SETTING_ROW;
        }
        if (machine.generator() instanceof TurbineGenerator turbine) {
            // blades are items: the tool places the rotors, the player fits the blades
            TextRenderUtil.drawClipped(gfx, font, Component.translatable("gui.mm.tool.generated.blades", turbine.bladeCount(values)),
                    sideX + 6, rowY + 6, x + width - sideX - 12, ToolGui.ADJUSTED);
        }
    }

    private boolean settingsClicked(Selection current, double mouseX, double mouseY) {
        GeneratedMachine machine = GeneratedStructures.get(current.entry().id());
        if (machine == null || mouseY < settingsTop()) return false;
        List<Param> params = machine.generator().params();
        int index = ((int) mouseY - settingsTop()) / SETTING_ROW;
        if (index < 0 || index >= params.size()) return false;
        Param param = params.get(index);
        int value = param.value(ToolData.params(tool.get(), machine.id()));
        if (param.kind() == Param.Kind.TOGGLE) {
            onParam.set(param.key(), 1 - value);
            return true;
        }
        int leftArrow = settingLeftArrow();
        int rightArrow = x + width - 4 - BUTTON;
        if (mouseX >= leftArrow && mouseX < leftArrow + BUTTON) {
            onParam.set(param.key(), param.step(value, -1));
            return true;
        }
        if (mouseX >= rightArrow && mouseX < rightArrow + BUTTON) {
            onParam.set(param.key(), param.step(value, 1));
            return true;
        }
        return false;
    }

    // ---- variants ----

    private int variantRowsTop() {
        return meY() + 12;
    }

    private int variantLabelWidth(VariantRule rule) {
        int widest = 0;
        for (VariantRule.Category category : rule.categories()) widest = Math.max(widest, font.width(categoryName(category)));
        return Math.min(widest + 6, (x + width - sideX) / 3);
    }

    private static Component categoryName(VariantRule.Category category) {
        return Component.translatableWithFallback(category.name(), category.name());
    }

    /** Categories that offer at least one block of this game. */
    private static List<VariantRule.Category> offered(VariantRule rule) {
        return rule.categories().stream().filter(category -> !VariantApply.blocks(category).isEmpty()).toList();
    }

    private int variantArrowLeft(VariantRule rule) {
        return sideX + 4 + variantLabelWidth(rule);
    }

    private int variantCountX() {
        return x + width - 4 - COUNT_WIDTH;
    }

    private int variantArrowRight() {
        return variantCountX() - 4 - BUTTON;
    }

    private void drawVariants(GuiGraphics gfx, Selection current, int mouseX, int mouseY) {
        VariantRule rule = variantRule(current);
        BuildableStructure file = BuildableStructureRegistry.CLIENT.get(current.entry().id());
        if (rule == null || file == null) return;
        int slots = VariantApply.slotCount(file, rule);
        Map<String, Choice<ResourceLocation>> picks = ToolData.variants(tool.get(), current.entry().id());
        TextRenderUtil.drawClipped(gfx, font, Component.translatable("gui.mm.tool.variants.slots", slots), sideX + 4, meY() + 1,
                x + width - sideX - 8, ToolGui.LABEL);
        int rowY = variantRowsTop();
        int arrowLeft = variantArrowLeft(rule);
        int arrowRight = variantArrowRight();
        int countX = variantCountX();
        for (VariantRule.Category category : offered(rule)) {
            Choice<ResourceLocation> pick = picks.get(category.name());
            Block block = pick == null || pick.block() == null ? null : VariantApply.resolve(pick.block());
            boolean hovered = ToolGui.inside(mouseX, mouseY, sideX + 2, rowY, x + width - sideX - 4, VARIANT_ROW);
            if (hovered) gfx.fill(sideX + 2, rowY, x + width - 2, rowY + VARIANT_ROW, ToolGui.HOVER);
            TextRenderUtil.drawClipped(gfx, font, categoryName(category), sideX + 6, rowY + 6, arrowLeft - sideX - 8, ToolGui.TEXT);
            int arrowY = rowY + (VARIANT_ROW - BUTTON) / 2;
            ToolGui.drawButton(gfx, font, arrowLeft, arrowY, BUTTON, Component.literal("◀"),
                    ToolGui.inside(mouseX, mouseY, arrowLeft, arrowY, BUTTON, BUTTON), false);
            ToolGui.drawButton(gfx, font, arrowRight, arrowY, BUTTON, Component.literal("▶"),
                    ToolGui.inside(mouseX, mouseY, arrowRight, arrowY, BUTTON, BUTTON), false);
            int valueX = arrowLeft + BUTTON + 3;
            if (block != null) {
                gfx.renderItem(block.asItem().getDefaultInstance(), valueX, rowY + 2);
                TextRenderUtil.drawClipped(gfx, font, block.getName(), valueX + 19, rowY + 6, arrowRight - valueX - 22, ToolGui.TEXT);
                int count = pick.count();
                Component countText = count == VariantDistribution.AUTO ? Component.translatable("gui.mm.tool.variants.auto")
                        : Component.literal(String.valueOf(count));
                ToolGui.drawButton(gfx, font, countX, arrowY, COUNT_WIDTH, countText,
                        ToolGui.inside(mouseX, mouseY, countX, arrowY, COUNT_WIDTH, BUTTON), false);
            } else {
                TextRenderUtil.drawClipped(gfx, font, Component.translatable("gui.mm.tool.variants.none"), valueX + 2, rowY + 6,
                        arrowRight - valueX - 4, ToolGui.LABEL);
            }
            rowY += VARIANT_ROW;
        }
        // what goes where: "Item 2 · Speed 2 · empty 0"
        List<Choice<Block>> choices = VariantApply.choices(rule, picks);
        VariantDistribution.Result<Block> result = VariantDistribution.assign(slots, choices);
        MutableComponent summary = Component.empty();
        for (VariantRule.Category category : offered(rule)) {
            Choice<ResourceLocation> pick = picks.get(category.name());
            Block block = pick == null || pick.block() == null ? null : VariantApply.resolve(pick.block());
            if (block == null) continue;
            long count = result.slots().stream().filter(b -> b == block).count();
            if (!summary.getString().isEmpty()) summary.append(" · ");
            summary.append(categoryName(category).copy()).append(" " + count);
        }
        long empty = result.slots().stream().filter(java.util.Objects::isNull).count();
        if (!summary.getString().isEmpty()) summary.append(" · ");
        summary.append(Component.translatable("gui.mm.tool.variants.empty", empty));
        TextRenderUtil.drawClipped(gfx, font, summary, sideX + 6, rowY + 4, x + width - sideX - 12, ToolGui.LABEL);
        if (result.overflow()) {
            TextRenderUtil.drawClipped(gfx, font, Component.translatable("gui.mm.tool.variants.overflow"), sideX + 6, rowY + 15,
                    x + width - sideX - 12, ToolGui.ADJUSTED);
        }
    }

    private boolean variantsClicked(Selection current, double mouseX, double mouseY) {
        VariantRule rule = variantRule(current);
        BuildableStructure file = BuildableStructureRegistry.CLIENT.get(current.entry().id());
        if (rule == null || file == null || mouseY < variantRowsTop()) return false;
        List<VariantRule.Category> categories = offered(rule);
        int index = ((int) mouseY - variantRowsTop()) / VARIANT_ROW;
        if (index < 0 || index >= categories.size()) return false;
        VariantRule.Category category = categories.get(index);
        Choice<ResourceLocation> pick = ToolData.variants(tool.get(), current.entry().id()).get(category.name());
        ResourceLocation picked = pick == null ? null : pick.block();
        int count = pick == null ? VariantDistribution.AUTO : pick.count();
        int arrowLeft = variantArrowLeft(rule);
        int arrowRight = variantArrowRight();
        int countX = variantCountX();
        if (mouseX >= arrowLeft && mouseX < arrowLeft + BUTTON || mouseX >= arrowRight && mouseX < arrowRight + BUTTON) {
            // none, then the category's blocks in tier order
            List<ResourceLocation> options = new java.util.ArrayList<>();
            options.add(null);
            for (Block block : VariantApply.blocks(category)) options.add(net.minecraftforge.registries.ForgeRegistries.BLOCKS.getKey(block));
            int step = mouseX < arrowLeft + BUTTON ? -1 : 1;
            int at = Math.max(0, options.indexOf(picked));
            onVariant.set(category.name(), options.get(Math.floorMod(at + step, options.size())), count);
            return true;
        }
        if (picked != null && mouseX >= countX && mouseX < countX + COUNT_WIDTH) {
            // Auto, 1, 2 ... slots, Auto
            int slots = VariantApply.slotCount(file, rule);
            int next = count == VariantDistribution.AUTO ? 1 : count >= slots ? VariantDistribution.AUTO : count + 1;
            onVariant.set(category.name(), picked, next);
            return true;
        }
        return false;
    }

    // ---- input ----

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        Selection current = selection.get();
        if (current == null || button != 0) return false;
        if (ToolGui.inside(mouseX, mouseY, x, y, backWidth(), BUTTON)) {
            onBack.run();
            return true;
        }
        if (families.position(current.entry()) != null && mouseY >= y && mouseY < y + BUTTON) {
            String count = tierText(families.position(current.entry()));
            int right = x + width - BUTTON;
            int left = right - font.width(count) - 8 - BUTTON;
            if (ToolGui.inside(mouseX, mouseY, left, y, BUTTON, BUTTON)) {
                onStep.accept(families.step(current.entry(), -1));
                return true;
            }
            if (ToolGui.inside(mouseX, mouseY, right, y, BUTTON, BUTTON)) {
                onStep.accept(families.step(current.entry(), 1));
                return true;
            }
        }
        int viewButton = viewButtonAt(mouseX, mouseY);
        GuiStructureRenderer structure = renderer.get();
        if (viewButton >= 0 && structure != null) {
            switch (viewButton) {
                case 0 -> structure.rotate(-ROTATE_STEP);
                case 1 -> structure.rotate(ROTATE_STEP);
                case 2 -> {
                    structure.resetTransforms();
                    spinning = false;
                }
                default -> spinning = !spinning;
            }
            return true;
        }
        if (layerCount() >= 2 && ToolGui.inside(mouseX, mouseY, sliderX(), sliderTop() - 3, SLIDER, sliderBottom() - sliderTop() + 6)) {
            draggingSlider = true;
            sliderTo(mouseY);
            return true;
        }
        int tabY = bodyY() + 2;
        int tabWidth = subTabWidth();
        List<SubTab> tabs = tabs(current);
        if (ToolGui.inside(mouseX, mouseY, sideX + 2, tabY, tabWidth * tabs.size(), BUTTON)) {
            subTab = tabs.get(Math.min(tabs.size() - 1, ((int) mouseX - sideX - 2) / tabWidth));
            return true;
        }
        if (activeTab(current) == SubTab.PORTS) return portsClicked(mouseX, mouseY);
        if (activeTab(current) == SubTab.VARIANTS) return variantsClicked(current, mouseX, mouseY);
        if (activeTab(current) == SubTab.SETTINGS) return settingsClicked(current, mouseX, mouseY);
        return false;
    }

    private boolean portsClicked(double mouseX, double mouseY) {
        if (mouseY < portsTop() || mouseY >= portsBottom()) return false;
        int index = ((int) mouseY - portsTop() + portScroll) / PORT_ROW;
        List<String> keys = portKeys();
        if (index < 0 || index >= keys.size()) return false;
        int arrowLeft = portArrowLeft();
        int arrowRight = arrowLeft + BUTTON + 2 + portValueWidth();
        int step;
        if (mouseX >= arrowLeft && mouseX < arrowLeft + BUTTON) {
            step = -1;
        } else if (mouseX >= arrowRight && mouseX < arrowRight + BUTTON) {
            step = 1;
        } else {
            return false;
        }
        String key = keys.get(index);
        int next = TierPrefs.cycle(prefs.get(key), tierRows.rows().get(key).keySet(), step);
        prefs.set(key, next);
        setTier.accept(key, next);
        return true;
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button) {
        if (!draggingSlider) return false;
        sliderTo(mouseY);
        return true;
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        if (!draggingSlider) return false;
        draggingSlider = false;
        return true;
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double delta) {
        if (layerCount() >= 2 && ToolGui.inside(mouseX, mouseY, sliderX() - 2, sliderTop(), SLIDER + 4, sliderBottom() - sliderTop())) {
            // scrolling up moves up the structure: towards the top stop
            setStop(stop() - (delta > 0 ? 1 : -1));
            return true;
        }
        GuiStructureRenderer structure = renderer.get();
        if (structure != null && isOnView(mouseX, mouseY)) {
            structure.zoom(delta);
            return true;
        }
        Selection scrolled = selection.get();
        if (mouseX >= sideX && mouseX < x + width && scrolled != null) {
            if (activeTab(scrolled) == SubTab.VARIANTS || activeTab(scrolled) == SubTab.SETTINGS) return false;
            if (activeTab(scrolled) == SubTab.PORTS) {
                portScroll -= (int) Math.signum(delta) * PORT_ROW;
                return true;
            }
            return materials.mouseScrolled(mouseX, mouseY, delta);
        }
        return false;
    }

    @Nullable
    @Override
    public List<Component> tooltip(int mouseX, int mouseY) {
        if (layerCount() >= 2 && ToolGui.inside(mouseX, mouseY, sliderX(), sliderTop(), SLIDER, sliderBottom() - sliderTop())) {
            return List.of(Component.translatable("jei.mm.structure.layer.hint"));
        }
        Selection current = selection.get();
        if (current == null || activeTab(current) == SubTab.VARIANTS || activeTab(current) == SubTab.SETTINGS) return null;
        if (activeTab(current) == SubTab.MATERIALS) return materials.tooltip(mouseX, mouseY);
        if (mouseX >= sideX + 4 && mouseX < portArrowLeft() && mouseY >= portsTop() && mouseY < portsBottom()) {
            int index = (mouseY - portsTop() + portScroll) / PORT_ROW;
            List<String> keys = portKeys();
            if (index >= 0 && index < keys.size()) {
                return List.of(ToolSettingsTab.rowName(keys.get(index), tierRows.rows().get(keys.get(index))));
            }
        }
        return null;
    }
}
