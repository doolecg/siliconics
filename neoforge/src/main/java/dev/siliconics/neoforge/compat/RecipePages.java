package dev.siliconics.neoforge.compat;

import dev.siliconics.Text;
import dev.siliconics.making.LithographyMenu;
import dev.siliconics.nas.RecoveryMenu;
import net.minecraft.Util;
import net.minecraft.client.renderer.Rect2i;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.AbstractContainerMenu;
import org.jspecify.annotations.Nullable;

/** What the pages of every recipe viewer share. It names no viewer, because each of them is used without the others. */
final class RecipePages {
    private RecipePages() {}

    static Component cost(long energy, int ticks) { return Component.translatable("jei.siliconics.cost", Text.count(energy), Text.number(ticks / 20.0)); }

    /** How far work that takes so many ticks has come, over and over, so a page shows the machine at its own speed. */
    static double progress(int ticks) {
        long whole = ticks * 50L;
        return (Util.getMillis() % whole + 1) / (double) whole;
    }

    /** The part of a machine's window that shows its recipes when clicked, counted from the corner of the window. Null for the rest. */
    static @Nullable Rect2i drawing(AbstractContainerMenu menu) {
        if (menu instanceof LithographyMenu) return new Rect2i(77, 42, 31, 34);
        if (menu instanceof RecoveryMenu) return new Rect2i(72, 23, 28, 28);
        return null;
    }
}
