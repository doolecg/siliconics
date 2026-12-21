package dev.siliconics.client.guide;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

/** A place on the screen, as last drawn, that answers to the pointer. {@code tip} is the item whose tooltip it shows. */
record Hit(int x, int y, int w, int h, @Nullable Runnable press, @Nullable ItemStack tip) {
    boolean contains(double px, double py) { return px >= x && px < x + w && py >= y && py < y + h; }

    static boolean over(GuiGraphicsExtractor g, int x, int y, int w, int h) { return g.mouseX() >= x && g.mouseX() < x + w && g.mouseY() >= y && g.mouseY() < y + h; }
}
