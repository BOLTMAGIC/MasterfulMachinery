package io.ticticboom.mods.mm.mixin.jei;

import appeng.integration.modules.jei.JEIPlugin;
import appeng.integration.modules.jeirei.TransferHelper;
import mezz.jei.api.gui.builder.ITooltipBuilder;
import mezz.jei.api.gui.ingredient.IRecipeSlotView;
import mezz.jei.api.recipe.transfer.IRecipeTransferError;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraftforge.fml.ModList;
import org.apache.maven.artifact.versioning.DefaultArtifactVersion;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import java.util.List;

/**
 * AE2's "+" button for encoding a pattern from a JEI recipe (shown on MM recipe pages too) draws its
 * own "Encode pattern" tooltip from {@code showError}, at the mouse. From JEI 15.74.0.234 on, JEI gives
 * that button a tooltip of its own (the "craft one / craft many" shortcuts) at the same spot, so the
 * two boxes end up on top of each other. With such a JEI, AE2's lines go into JEI's tooltip instead,
 * so there is a single box. Older JEI shows nothing there, so AE2 is left as it is.
 * <p>
 * {@link Pseudo}: AE2 is optional; without it (or without JEI) the class never loads and this mixin is skipped.
 */
@Pseudo
@Mixin(targets = "appeng.integration.modules.jei.transfer.EncodePatternTransferHandler$ErrorRenderer", remap = false)
public abstract class EncodePatternErrorTooltipMixin implements IRecipeTransferError {

    private static final boolean JEI_HAS_BUTTON_TOOLTIP = mm$jeiAtLeast("15.74.0.234");

    @Shadow
    @Final
    private List<IRecipeSlotView> craftableSlots;

    @Redirect(method = "showError", require = 0, at = @At(value = "INVOKE",
            target = "Lappeng/integration/modules/jei/JEIPlugin;drawHoveringText(Lnet/minecraft/client/gui/GuiGraphics;Ljava/util/List;II)V"))
    private void mm$leaveTooltipToJei(GuiGraphics guiGraphics, List<Component> lines, int mouseX, int mouseY) {
        if (!JEI_HAS_BUTTON_TOOLTIP) {
            JEIPlugin.drawHoveringText(guiGraphics, lines, mouseX, mouseY);
        }
    }

    @Override
    public void getTooltip(ITooltipBuilder tooltip) {
        if (JEI_HAS_BUTTON_TOOLTIP) {
            tooltip.addAll(TransferHelper.createEncodingTooltip(!craftableSlots.isEmpty()));
        }
    }

    private static boolean mm$jeiAtLeast(String version) {
        return ModList.get().getModContainerById("jei")
                .map(jei -> jei.getModInfo().getVersion().compareTo(new DefaultArtifactVersion(version)) >= 0)
                .orElse(false);
    }
}
