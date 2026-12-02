package io.ticticboom.mods.mm.client.tool;

import io.ticticboom.mods.mm.builder.PortTiers;
import io.ticticboom.mods.mm.builder.TierPrefs;
import io.ticticboom.mods.mm.builder.TierResolver;
import io.ticticboom.mods.mm.client.tool.page.ToolGui;
import io.ticticboom.mods.mm.client.util.TextRenderUtil;
import io.ticticboom.mods.mm.networklink.NetworkLink;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.NavigableMap;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.ObjIntConsumer;

/**
 * The tool screen's Settings tab, as cards. Left: the preferred port size per registered port type and direction
 * (types that come in more than one tier), each row with the chosen port's icon and {@code ◀ ▶}, and the note on how a
 * structure may overrule it. Right: switches for instant build &amp; dismantle and (with AE2 only) the ME network,
 * plus "Forget ME network" while bound. Bottom: the key shortcuts.
 */
public class ToolSettingsTab {
    private static final int GAP = 4;
    private static final int TITLE_HEIGHT = 16;
    private static final int ROW = 20;
    private static final int OPTION = 18;
    private static final int ARROW = 14;
    private static final int SWITCH_W = 24;
    private static final int SWITCH_H = 12;
    private static final int LINE = 10;
    private static final int VALUE = 0xFFD84D;
    private static final int DIVIDER = 0xFF1E2833;
    private static final int SWITCH_OFF = 0xFF3A4654;

    private final Font font;
    private final TierPrefs prefs;
    private final ObjIntConsumer<String> onChange;
    /** port type key -> tier -> block, from the registered ports */
    private final Map<String, NavigableMap<Integer, Block>> rows = PortTiers.registeredTiered();
    private final List<String> keys = List.copyOf(rows.keySet());

    // ---- tool build and ME network options ----
    private boolean useMe;
    private boolean autoCraft;
    private boolean instantBuild;
    /** Read fresh every frame from the tool's (server-synced) NBT. */
    private final BooleanSupplier bound;
    private final Consumer<Boolean> onToggleUseMe;
    private final Consumer<Boolean> onToggleAutoCraft;
    private final Consumer<Boolean> onToggleInstantBuild;
    private final Runnable onForgetNetwork;

    // ---- layout, set by setBounds ----
    private int x;
    private int y;
    private int width;
    private int scroll;
    private int columnsBottom;
    private int leftWidth;
    private int rightX;
    private int rightWidth;
    private List<FormattedCharSequence> note = List.of();
    private List<FormattedCharSequence> instantHint = List.of();
    private List<FormattedCharSequence> shortcuts = List.of();

    /** What a row of the right card does. */
    private enum Option { INSTANT, USE_ME, AUTO_CRAFT, FORGET }

    /** A right-card row and where it is. */
    private record OptionRow(Option option, int top, int height) {
    }

    /**
     * @param prefs             the tool's preferences; changed in place when a row is cycled
     * @param onChange          called with the key and the new tier after a change
     * @param useMe             the tool's current "use ME network" setting
     * @param autoCraft         the tool's current "auto-craft missing" setting
     * @param instantBuild      the tool's current instant build &amp; dismantle setting
     * @param bound             whether the tool is currently bound to a network (shows the forget button); polled
     *                          from the tool's own data so the row only reacts once the server confirms a change
     * @param onToggleUseMe     called with the new value after the "use ME network" switch is clicked
     * @param onToggleAutoCraft called with the new value after the "auto-craft missing" switch is clicked
     * @param onToggleInstantBuild called with the new value after the instant switch is clicked
     * @param onForgetNetwork   called after the "Forget ME network" button is clicked
     */
    public ToolSettingsTab(Font font, TierPrefs prefs, ObjIntConsumer<String> onChange, boolean useMe, boolean autoCraft,
                           boolean instantBuild, BooleanSupplier bound, Consumer<Boolean> onToggleUseMe,
                           Consumer<Boolean> onToggleAutoCraft, Consumer<Boolean> onToggleInstantBuild, Runnable onForgetNetwork) {
        this.font = font;
        this.prefs = prefs;
        this.onChange = onChange;
        this.useMe = useMe;
        this.autoCraft = autoCraft;
        this.instantBuild = instantBuild;
        this.bound = bound;
        this.onToggleUseMe = onToggleUseMe;
        this.onToggleAutoCraft = onToggleAutoCraft;
        this.onToggleInstantBuild = onToggleInstantBuild;
        this.onForgetNetwork = onForgetNetwork;
    }

    public void setBounds(int x, int y, int width, int height) {
        this.x = x;
        this.y = y;
        this.width = width;
        this.leftWidth = (width - GAP) * 56 / 100;
        this.rightX = x + leftWidth + GAP;
        this.rightWidth = x + width - rightX;
        List<FormattedCharSequence> keyLines = new ArrayList<>();
        keyLines.addAll(font.split(withKey("gui.mm.tool.settings.dismantle", ToolKeys.DISMANTLE.getTranslatedKeyMessage()), width - 12));
        keyLines.addAll(font.split(withKey("gui.mm.tool.settings.anchor", ToolKeys.ANCHOR.getTranslatedKeyMessage()), width - 12));
        this.shortcuts = keyLines;
        this.columnsBottom = y + height - shortcutsHeight() - GAP;
        this.note = font.split(Component.translatable("gui.mm.tool.settings.note"), leftWidth - 12);
        this.instantHint = font.split(Component.translatable("gui.mm.tool.settings.instant_build_hint"), rightWidth - 12);
        clampScroll();
    }

    /** The shortcut text with its key in light blue. */
    private static Component withKey(String langKey, Component key) {
        return Component.translatable(langKey, key.copy().withStyle(Style.EMPTY.withColor(ToolGui.ACCENT & 0xFFFFFF)));
    }

    private int shortcutsHeight() {
        return TITLE_HEIGHT + shortcuts.size() * LINE + 4;
    }

    // ---- left card: port sizes ----

    private int rowsTop() {
        return y + TITLE_HEIGHT + 2;
    }

    private int rowsBottom() {
        return columnsBottom - 4 - note.size() * LINE - 2;
    }

    private int maxScroll() {
        return Math.max(0, rows.size() * ROW - (rowsBottom() - rowsTop()));
    }

    private void clampScroll() {
        scroll = Mth.clamp(scroll, 0, maxScroll());
    }

    private int labelWidth() {
        int widest = 0;
        for (var entry : rows.entrySet()) widest = Math.max(widest, font.width(rowName(entry.getKey(), entry.getValue())));
        return Math.min(widest + 8, (leftWidth - 12) / 2);
    }

    // a row: label | ◀ | icon value | ▶
    private int leftArrowX() {
        return x + 6 + labelWidth();
    }

    private int rightArrowX() {
        return x + leftWidth - 6 - ARROW;
    }

    // ---- right card: options ----

    private static boolean hasMeSection() {
        return NetworkLink.AVAILABLE;
    }

    private int meTitleTop() {
        return y + TITLE_HEIGHT + OPTION + instantHint.size() * LINE + 8;
    }

    /** The right card's rows, top to bottom; the forget button only while the tool is bound. */
    private List<OptionRow> optionRows() {
        List<OptionRow> result = new ArrayList<>();
        // only the name-and-switch line reacts to the mouse; the description under it does not
        result.add(new OptionRow(Option.INSTANT, y + TITLE_HEIGHT, OPTION));
        if (hasMeSection()) {
            int top = meTitleTop() + TITLE_HEIGHT;
            result.add(new OptionRow(Option.USE_ME, top, OPTION));
            result.add(new OptionRow(Option.AUTO_CRAFT, top + OPTION, OPTION));
            if (bound.getAsBoolean()) result.add(new OptionRow(Option.FORGET, top + 2 * OPTION + 4, 14));
        }
        return result;
    }

    @Nullable
    private OptionRow optionAt(double mouseX, double mouseY) {
        if (mouseX < rightX + 2 || mouseX >= rightX + rightWidth - 2) return null;
        for (OptionRow row : optionRows()) {
            if (mouseY >= row.top() && mouseY < row.top() + row.height()) return row;
        }
        return null;
    }

    // ---- drawing ----

    public void render(GuiGraphics gfx, int mouseX, int mouseY) {
        drawPortsCard(gfx, mouseX, mouseY);
        drawOptionsCard(gfx, mouseX, mouseY);
        drawShortcuts(gfx);
    }

    private void drawTitle(GuiGraphics gfx, Component title, int tx, int ty, int maxWidth) {
        TextRenderUtil.drawClipped(gfx, font, title, tx + 6, ty + 4, maxWidth - 12, ToolGui.ACCENT);
        gfx.fill(tx + 4, ty + TITLE_HEIGHT - 2, tx + maxWidth - 4, ty + TITLE_HEIGHT - 1, DIVIDER);
    }

    private void drawPortsCard(GuiGraphics gfx, int mouseX, int mouseY) {
        ToolGui.drawPanel(gfx, x, y, leftWidth, columnsBottom - y);
        drawTitle(gfx, Component.translatable("gui.mm.tool.settings.title"), x, y, leftWidth);
        int top = rowsTop();
        int bottom = rowsBottom();
        if (rows.isEmpty()) {
            TextRenderUtil.drawClipped(gfx, font, Component.translatable("gui.mm.tool.settings.none"), x + 6, top + 4,
                    leftWidth - 12, ToolGui.TEXT);
        }
        gfx.enableScissor(x + 1, top, x + leftWidth - 1, bottom);
        int rowY = top - scroll;
        for (var entry : rows.entrySet()) {
            if (rowY + ROW > top && rowY < bottom) drawPortRow(gfx, entry.getKey(), entry.getValue(), rowY, mouseX, mouseY);
            rowY += ROW;
        }
        gfx.disableScissor();
        drawScrollBar(gfx, top, bottom);
        int noteY = bottom + 4;
        for (FormattedCharSequence line : note) {
            gfx.drawString(font, line, x + 6, noteY, ToolGui.LABEL, false);
            noteY += LINE;
        }
    }

    private void drawPortRow(GuiGraphics gfx, String key, NavigableMap<Integer, Block> tiers, int rowY, int mouseX, int mouseY) {
        boolean hovered = ToolGui.inside(mouseX, mouseY, x + 2, rowY, leftWidth - 4, ROW)
                && mouseY >= rowsTop() && mouseY < rowsBottom();
        if (hovered) gfx.fill(x + 2, rowY, x + leftWidth - 2, rowY + ROW, ToolGui.HOVER);
        gfx.fill(x + 4, rowY + ROW - 1, x + leftWidth - 4, rowY + ROW, DIVIDER);
        TextRenderUtil.drawClipped(gfx, font, rowName(key, tiers), x + 6, rowY + 6, labelWidth() - 6, ToolGui.TEXT);
        int arrowY = rowY + (ROW - ARROW) / 2;
        drawArrow(gfx, leftArrowX(), arrowY, "◀", mouseX, mouseY);
        drawArrow(gfx, rightArrowX(), arrowY, "▶", mouseX, mouseY);
        int preferred = prefs.get(key);
        Block block = preferred == TierResolver.LOWEST ? tiers.firstEntry().getValue() : tiers.get(preferred);
        int valueX = leftArrowX() + ARROW + 4;
        if (block != null) {
            ItemStack icon = block.asItem().getDefaultInstance();
            if (!icon.isEmpty()) {
                gfx.renderItem(icon, valueX, rowY + 2);
                valueX += 19;
            }
        }
        TextRenderUtil.drawClipped(gfx, font, valueText(preferred, tiers), valueX, rowY + 6, rightArrowX() - 4 - valueX, VALUE);
    }

    private void drawArrow(GuiGraphics gfx, int bx, int by, String arrow, int mouseX, int mouseY) {
        boolean hovered = ToolGui.inside(mouseX, mouseY, bx, by, ARROW, ARROW) && mouseY >= rowsTop() && mouseY < rowsBottom();
        ToolGui.drawButton(gfx, font, bx, by, ARROW, ARROW, Component.literal(arrow), hovered, false);
    }

    /** A thin bar at the card's right edge when the rows don't all fit. */
    private void drawScrollBar(GuiGraphics gfx, int top, int bottom) {
        int max = maxScroll();
        if (max <= 0) return;
        int visible = bottom - top;
        int barHeight = Math.max(8, visible * visible / (rows.size() * ROW));
        int barY = top + (visible - barHeight) * scroll / max;
        int barX = x + leftWidth - 4;
        gfx.fill(barX, top, barX + 2, bottom, 0xFF2A3440);
        gfx.fill(barX, barY, barX + 2, barY + barHeight, 0xFF8A96A3);
    }

    private void drawOptionsCard(GuiGraphics gfx, int mouseX, int mouseY) {
        ToolGui.drawPanel(gfx, rightX, y, rightWidth, columnsBottom - y);
        drawTitle(gfx, Component.translatable("gui.mm.tool.settings.section.build"), rightX, y, rightWidth);
        if (hasMeSection()) {
            drawTitle(gfx, Component.translatable("gui.mm.tool.settings.section.me"), rightX, meTitleTop(), rightWidth);
        }
        OptionRow hoveredRow = optionAt(mouseX, mouseY);
        for (OptionRow row : optionRows()) {
            boolean hovered = hoveredRow != null && hoveredRow.option() == row.option();
            switch (row.option()) {
                case INSTANT -> {
                    drawSwitchRow(gfx, row, Component.translatable("gui.mm.tool.settings.instant_build"), instantBuild, hovered);
                    int hintY = row.top() + OPTION - 2;
                    for (FormattedCharSequence line : instantHint) {
                        gfx.drawString(font, line, rightX + 6, hintY, ToolGui.LABEL, false);
                        hintY += LINE;
                    }
                }
                case USE_ME -> drawSwitchRow(gfx, row, Component.translatable("gui.mm.tool.settings.use_me"), useMe, hovered);
                case AUTO_CRAFT -> drawSwitchRow(gfx, row, Component.translatable("gui.mm.tool.settings.autocraft"), autoCraft, hovered);
                case FORGET -> ToolGui.drawButton(gfx, font, rightX + 6, row.top(), rightWidth - 12, row.height(),
                        Component.translatable("gui.mm.tool.settings.forget_network"), hovered, false);
            }
        }
    }

    /** The option's name on the left, an on/off switch on the right. */
    private void drawSwitchRow(GuiGraphics gfx, OptionRow row, Component label, boolean on, boolean hovered) {
        if (hovered) gfx.fill(rightX + 2, row.top(), rightX + rightWidth - 2, row.top() + OPTION, ToolGui.HOVER);
        int switchX = rightX + rightWidth - 8 - SWITCH_W;
        TextRenderUtil.drawClipped(gfx, font, label, rightX + 6, row.top() + 5, switchX - rightX - 10, ToolGui.TEXT);
        int sy = row.top() + (OPTION - SWITCH_H) / 2;
        gfx.fill(switchX, sy, switchX + SWITCH_W, sy + SWITCH_H, on ? ToolGui.GREEN : SWITCH_OFF);
        int knobX = on ? switchX + SWITCH_W - SWITCH_H + 1 : switchX + 1;
        gfx.fill(knobX, sy + 1, knobX + SWITCH_H - 2, sy + SWITCH_H - 1, 0xFFF0F0F0);
    }

    private void drawShortcuts(GuiGraphics gfx) {
        int top = columnsBottom + GAP;
        ToolGui.drawPanel(gfx, x, top, width, shortcutsHeight());
        drawTitle(gfx, Component.translatable("gui.mm.tool.settings.section.keys"), x, top, width);
        int lineY = top + TITLE_HEIGHT + 1;
        for (FormattedCharSequence line : shortcuts) {
            gfx.drawString(font, line, x + 6, lineY, ToolGui.TEXT, false);
            lineY += LINE;
        }
    }

    // ---- names ----

    /** "Item Input": the port type's name and the direction. */
    public static Component rowName(String key, NavigableMap<Integer, Block> tiers) {
        int slash = key.lastIndexOf('/');
        boolean input = key.endsWith("/input");
        ResourceLocation type = ResourceLocation.tryParse(slash < 0 ? key : key.substring(0, slash));
        Component typeName;
        String langKey = type == null ? "" : "tooltip." + type.getNamespace() + ".port_type." + type.getPath().replace('/', '_');
        if (Language.getInstance().has(langKey)) {
            typeName = Component.translatable(langKey);
        } else {
            // no name for the type: its smallest port says what it is
            typeName = tiers.firstEntry().getValue().getName();
        }
        return Component.translatable(input ? "gui.mm.tool.settings.input" : "gui.mm.tool.settings.output", typeName);
    }

    /** "Lowest: Small Item Input" or "T2 · Medium Item Input". */
    static Component valueText(int preferred, NavigableMap<Integer, Block> tiers) {
        if (preferred == TierResolver.LOWEST) {
            return Component.translatable("gui.mm.assemble.lowest", tiers.firstEntry().getValue().getName());
        }
        Block block = tiers.get(preferred);
        Component name = block == null ? Component.literal("?") : block.getName();
        return Component.translatable("gui.mm.tool.settings.tier", preferred, name);
    }

    // ---- input ----

    @Nullable
    private String rowAt(double mouseX, double mouseY) {
        if (mouseX < x || mouseX >= x + leftWidth || mouseY < rowsTop() || mouseY >= rowsBottom()) return null;
        int index = (int) ((mouseY - rowsTop() + scroll) / ROW);
        return index >= 0 && index < keys.size() ? keys.get(index) : null;
    }

    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button != 0) return false;
        OptionRow option = optionAt(mouseX, mouseY);
        if (option != null) {
            switch (option.option()) {
                case INSTANT -> {
                    instantBuild = !instantBuild;
                    onToggleInstantBuild.accept(instantBuild);
                }
                case USE_ME -> {
                    useMe = !useMe;
                    onToggleUseMe.accept(useMe);
                }
                case AUTO_CRAFT -> {
                    autoCraft = !autoCraft;
                    onToggleAutoCraft.accept(autoCraft);
                }
                // no local flip: the button disappears once the server-confirmed tool data says "not bound"
                case FORGET -> onForgetNetwork.run();
            }
            return true;
        }
        String key = rowAt(mouseX, mouseY);
        if (key == null) return false;
        int step;
        if (mouseX >= leftArrowX() && mouseX < leftArrowX() + ARROW) {
            step = -1;
        } else if (mouseX >= rightArrowX() && mouseX < rightArrowX() + ARROW) {
            step = 1;
        } else {
            return false;
        }
        // "lowest" followed by every registered tier
        int next = TierPrefs.cycle(prefs.get(key), rows.get(key).keySet(), step);
        prefs.set(key, next);
        onChange.accept(key, next);
        return true;
    }

    public boolean mouseScrolled(double mouseX, double mouseY, double delta) {
        if (mouseX < x || mouseX >= x + leftWidth || mouseY < rowsTop() || mouseY >= rowsBottom()) return false;
        scroll -= (int) Math.round(delta * ROW);
        clampScroll();
        return true;
    }

    /** The full row label and value, for rows cut short; the note for the card's title. */
    @Nullable
    public List<Component> tooltip(double mouseX, double mouseY) {
        if (ToolGui.inside(mouseX, mouseY, x, y, leftWidth, TITLE_HEIGHT)) {
            return List.of(Component.translatable("gui.mm.tool.settings.note"));
        }
        String key = rowAt(mouseX, mouseY);
        if (key == null || mouseX >= leftArrowX()) return null;
        var tiers = rows.get(key);
        return List.of(rowName(key, tiers), valueText(prefs.get(key), tiers).copy().withStyle(s -> s.withColor(VALUE)));
    }
}
