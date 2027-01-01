package dev.siliconics.client.terminal;

import dev.siliconics.Text;
import dev.siliconics.client.ui.SyncedScreen;
import dev.siliconics.client.ui.Theme;
import dev.siliconics.menu.Layout;
import dev.siliconics.terminal.Warnings;
import dev.siliconics.terminal.WarningsMenu;
import java.util.List;
import dev.siliconics.mc.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

/** The warning monitor's screen: one row for each thing that is wrong, the faults first. */
final class WarningsScreen extends SyncedScreen<WarningsMenu> {
    private static final int WIDTH = 230, LEFT = Layout.MARGIN, WIDE = WIDTH - 2 * LEFT, ROWS = 6, ROW = 24, STEP = ROW + Layout.SPLIT, NAME = LEFT + Layout.PAD + 6 + Layout.GAP;
    private int scroll;

    WarningsScreen(WarningsMenu menu, Inventory inventory, Component title) { super(menu, inventory, title, WIDTH, Layout.TOP + ROWS * STEP - Layout.SPLIT + Layout.MARGIN); }

    @Override protected void draw(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        List<Warnings.Row> rows = menu.rows();
        if (rows.isEmpty()) {
            status(g, LEFT, Layout.TOP, WIDE, menu.joined() ? Theme.Level.OK : Theme.Level.OFF, Text.of(menu.joined() ? "warning.none" : "terminal.down.no_network"), menu.joined() ? Theme.TEXT : Theme.DIM, null);
            return;
        }
        scroll = Math.max(0, Math.min(scroll, rows.size() - ROWS));
        for (int i = 0; i < ROWS && i + scroll < rows.size(); i++) {
            Warnings.Row row = rows.get(i + scroll);
            int y = Layout.TOP + i * STEP, room = LEFT + WIDE - Layout.PAD - NAME;
            Theme.row(g, LEFT, y, WIDE, ROW, row.bad() ? Theme.BAD : Theme.WARN, over(LEFT, y, WIDE, ROW));
            Theme.led(g, row.bad() ? Theme.Level.BAD : Theme.Level.WARN, LEFT + Layout.PAD, y + 4);
            Theme.text(g, font, Theme.fit(font, row.text(), room), NAME, y + 3, Theme.TEXT);
            Theme.text(g, font, Theme.fit(font, where(row), room), NAME, y + 13, Theme.DIM);
        }
    }

    private static Component where(Warnings.Row row) {
        return row.at() == null ? row.where() : Text.of("warning.at", row.where(), row.at().getX(), row.at().getY(), row.at().getZ());
    }

    @Override protected void drawOver(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        for (int i = 0; i < ROWS && i + scroll < menu.rows().size(); i++) {
            if (!over(LEFT, Layout.TOP + i * STEP, WIDE, ROW)) continue;
            Warnings.Row row = menu.rows().get(i + scroll);
            tip(g, List.of(row.text(), where(row)));
        }
    }

    @Override public boolean mouseScrolled(double x, double y, double scrollY) {
        double scrollX = 0;
        scroll = Math.max(0, scroll - (int) Math.signum(scrollY));
        return true;
    }
}
