package dev.siliconics.client.terminal;

import dev.siliconics.Text;
import dev.siliconics.client.ui.SyncedScreen;
import dev.siliconics.client.ui.Theme;
import dev.siliconics.terminal.Warnings;
import dev.siliconics.terminal.WarningsMenu;
import java.util.List;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

/** The warning monitor's screen: one row for each thing that is wrong, the faults first. */
final class WarningsScreen extends SyncedScreen<WarningsMenu> {
    private static final int ROW = 22, TOP = 24;
    private int scroll;

    WarningsScreen(WarningsMenu menu, Inventory inventory, Component title) { super(menu, inventory, title, 230, 186); }

    private int fit() { return (imageHeight - TOP - 6) / ROW; }

    @Override protected void draw(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        List<Warnings.Row> rows = menu.rows();
        if (rows.isEmpty()) {
            Theme.led(g, menu.joined() ? Theme.Level.OK : Theme.Level.OFF, 9, TOP + 4);
            Theme.text(g, font, Text.of(menu.joined() ? "warning.none" : "terminal.down.no_network"), 20, TOP + 3, menu.joined() ? Theme.TEXT : Theme.DIM);
            return;
        }
        scroll = Math.max(0, Math.min(scroll, rows.size() - fit()));
        for (int i = 0; i < fit() && i + scroll < rows.size(); i++) {
            Warnings.Row row = rows.get(i + scroll);
            int y = TOP + i * ROW;
            Theme.led(g, row.bad() ? Theme.Level.BAD : Theme.Level.WARN, 9, y + 2);
            Theme.text(g, font, Theme.fit(font, row.text(), imageWidth - 28), 20, y, Theme.TEXT);
            Theme.text(g, font, Theme.fit(font, where(row), imageWidth - 28), 20, y + 10, Theme.DIM);
        }
    }

    private static Component where(Warnings.Row row) {
        return row.at() == null ? row.where() : Text.of("warning.at", row.where(), row.at().getX(), row.at().getY(), row.at().getZ());
    }

    @Override protected void drawOver(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        for (int i = 0; i < fit() && i + scroll < menu.rows().size(); i++) {
            if (!over(8, TOP + i * ROW, imageWidth - 16, ROW - 2)) continue;
            Warnings.Row row = menu.rows().get(i + scroll);
            tip(g, List.of(row.text(), where(row)));
        }
    }

    @Override public boolean mouseScrolled(double x, double y, double scrollX, double scrollY) {
        scroll = Math.max(0, scroll - (int) Math.signum(scrollY));
        return true;
    }
}
