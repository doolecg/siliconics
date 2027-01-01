package dev.siliconics.mc;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.inventory.Slot;

/** A container screen that draws some of its slots itself, which the game does not allow for in this version. A mixin of the loader asks it. */
public interface SlotPainter {
    /** Draws a slot. False leaves it to the game. */
    boolean paints(GuiGraphics gui, Slot slot);
}
