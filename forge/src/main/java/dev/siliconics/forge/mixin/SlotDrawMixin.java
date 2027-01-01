package dev.siliconics.forge.mixin;

import dev.siliconics.mc.SlotPainter;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.inventory.Slot;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The game draws every slot of a screen, with no way for one of ours to draw some in its place. */
@Mixin(AbstractContainerScreen.class)
abstract class SlotDrawMixin {
    @Inject(method = "renderSlot", at = @At("HEAD"), cancellable = true)
    private void siliconics$paint(GuiGraphics gui, Slot slot, CallbackInfo info) {
        if (this instanceof SlotPainter screen && screen.paints(gui, slot)) info.cancel();
    }
}
