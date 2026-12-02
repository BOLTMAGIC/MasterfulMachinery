package io.ticticboom.mods.mm.client.tool.page;

import io.ticticboom.mods.mm.client.tool.ToolMaterialsTab;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * One page of the Structure Builder's screen. The screen sets its area (absolute screen coordinates), draws it, and
 * hands it the input that lands on it; a handler returns true when it used the event.
 */
public interface ToolPage {
    void setBounds(int x, int y, int width, int height);

    void render(GuiGraphics gfx, int mouseX, int mouseY, float partialTick);

    @Nullable
    List<Component> tooltip(int mouseX, int mouseY);

    default boolean mouseClicked(double mouseX, double mouseY, int button) {
        return false;
    }

    default boolean mouseDragged(double mouseX, double mouseY, int button) {
        return false;
    }

    default boolean mouseReleased(double mouseX, double mouseY, int button) {
        return false;
    }

    default boolean mouseScrolled(double mouseX, double mouseY, double delta) {
        return false;
    }

    default boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        return false;
    }

    /** The material list drawn on this page, for JEI's recipe lookup; null when it has none. */
    @Nullable
    default ToolMaterialsTab materials() {
        return null;
    }

    default void onShown() {
    }

    default void onHidden() {
    }
}
