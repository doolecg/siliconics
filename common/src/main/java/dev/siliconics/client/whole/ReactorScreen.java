package dev.siliconics.client.whole;

import dev.siliconics.Text;
import dev.siliconics.client.ui.Diagram;
import dev.siliconics.client.ui.SyncedScreen;
import dev.siliconics.client.ui.Theme;
import dev.siliconics.menu.Layout;
import dev.siliconics.whole.ReactorEntity.Status;
import dev.siliconics.whole.ReactorMenu;
import java.util.List;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

/** The energy that is ready, the cell and what is left of it, and how long that lasts. */
final class ReactorScreen extends SyncedScreen<ReactorMenu> {
    private static final int TANK_X = Layout.MARGIN, TOP = Layout.TOP, TEXT_X = ReactorMenu.CELL_X + Layout.SLOT + Layout.GAP, LINES_Y = TOP + Layout.SLOT + Layout.GAP, LIFE_Y = TOP + Layout.GAUGE - 8,
            LEFT = ReactorMenu.CELL_X - 1, WIDE = ReactorMenu.WIDTH - Layout.MARGIN - LEFT;

    ReactorScreen(ReactorMenu menu, Inventory inventory, Component title) { super(menu, inventory, title, ReactorMenu.WIDTH, Layout.height(ReactorMenu.PLAYER_Y)); }

    private double share() { return menu.whole <= 0 ? 0 : (double) menu.left / menu.whole; }
    private Theme.Level level() {
        return switch (menu.status) { case RUNNING, IDLE -> Theme.Level.OK; case LOW -> Theme.Level.WARN; case NO_CELL, FULL -> Theme.Level.BAD; };
    }
    private Component energy() { return Text.of("machine.energy", Text.count(menu.stored), Text.count(menu.capacity)); }
    private Component lasts() {
        if (menu.left <= 0) return Component.empty();
        // While nothing is drawn, what counts is how long it would last at the most it can give.
        long seconds = menu.left / Math.max(1, menu.out > 0 ? menu.out : menu.most) / 20;
        long each = seconds < 120 ? 1 : seconds < 7_200 ? 60 : 3_600;
        String unit = each == 1 ? "seconds" : each == 60 ? "minutes" : "hours";
        return Text.of(menu.out > 0 ? "reactor.lasts" : "reactor.lasts_full", Text.of("energy." + unit, Text.count(Math.round((double) seconds / each))));
    }

    @Override protected void build() {
        light(Text.of("light.power"), this::level, () -> List.of(menu.status.text(), Text.of("reactor.output", Text.count(menu.out), Text.count(menu.most)), energy()));
    }

    @Override protected void draw(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        Diagram.TANK.draw(g, TANK_X, TOP, menu.capacity <= 0 ? 0 : (double) menu.stored / menu.capacity);
        Theme.text(g, font, Text.of("reactor.cell", Text.percent(share())), TEXT_X, TOP + 5, menu.left > 0 ? Theme.TEXT : Theme.DIM);
        Theme.text(g, font, Text.of("reactor.output", Text.count(menu.out), Text.count(menu.most)), LEFT + 1, LINES_Y, Theme.TEXT);
        Theme.meter(g, share(), level(), LEFT, LIFE_Y, WIDE);
        Theme.text(g, font, lasts(), LEFT + 1, LINES_Y + Layout.LINE, Theme.DIM);
        status(g, Layout.MARGIN, ReactorMenu.STATUS_Y, ReactorMenu.WIDTH - 2 * Layout.MARGIN, level(), menu.status.text(), Theme.colour(level()), null);
    }

    @Override protected void drawOver(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        if (over(TANK_X, TOP, 12, Layout.GAUGE)) tip(g, List.of(energy()));
        if (over(LEFT, LIFE_Y, WIDE, 8)) tip(g, List.of(Text.of("reactor.cell_left", Text.percent(share()), Text.brief(menu.left))));
        if (!menu.getSlot(0).hasItem() && over(ReactorMenu.CELL_X, ReactorMenu.SLOT_Y, 16, 16)) tip(g, List.of(Text.of("reactor.slot.cell")));
        if (!menu.getSlot(1).hasItem() && over(ReactorMenu.SPENT_X, ReactorMenu.SLOT_Y, 16, 16)) tip(g, List.of(Text.of("reactor.slot.spent")));
    }
}
