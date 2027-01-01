package dev.siliconics.client.ui;

import dev.siliconics.menu.Fits;
import java.util.List;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import net.minecraft.world.item.ItemStack;

/** Draws {@link Fits}: a short list has the names beside the items, a long one is a grid of items only. */
public record FitsPicture(Fits fits) implements ClientTooltipComponent {
    private static final int CELL = 18, NAMED = 12, COLUMNS = 9, NAME_X = CELL + 2, TOP = 2;

    private List<ItemStack> items() { return fits.items(); }
    private int columns() { return items().size() <= NAMED ? 1 : COLUMNS; }

    @Override public int getHeight(Font font) { return (items().size() + columns() - 1) / columns() * CELL + TOP + 2; }
    @Override public int getWidth(Font font) {
        return columns() > 1 ? COLUMNS * CELL : NAME_X + items().stream().mapToInt(s -> font.width(s.getHoverName())).max().orElse(0);
    }
    @Override public void extractImage(Font font, int x, int y, int w, int h, GuiGraphicsExtractor g) {
        for (int i = 0; i < items().size(); i++) {
            int left = x + i % columns() * CELL, top = y + TOP + i / columns() * CELL;
            g.item(items().get(i), left, top);
            if (columns() == 1) g.text(font, items().get(i).getHoverName(), x + NAME_X, top + 4, Theme.TEXT, true);
        }
    }
}
