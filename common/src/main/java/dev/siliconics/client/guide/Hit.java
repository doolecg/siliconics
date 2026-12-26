package dev.siliconics.client.guide;

import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

/** A place on the screen, as last drawn, that answers to the pointer. {@code tip} is the item whose tooltip it shows. */
record Hit(int x, int y, int w, int h, @Nullable Runnable press, @Nullable ItemStack tip) {
    boolean contains(double px, double py) { return px >= x && px < x + w && py >= y && py < y + h; }

    /** Where the pointer was when the screen being drawn was asked to draw. */
    private static int pointerX, pointerY;
    static void point(int x, int y) { pointerX = x; pointerY = y; }
    static boolean over(int x, int y, int w, int h) { return pointerX >= x && pointerX < x + w && pointerY >= y && pointerY < y + h; }
}
