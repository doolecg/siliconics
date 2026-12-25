package dev.siliconics.client.energy;

import dev.siliconics.Text;
import dev.siliconics.client.ui.Diagram;
import dev.siliconics.client.ui.SyncedScreen;
import dev.siliconics.client.ui.Theme;
import dev.siliconics.energy.StoreMenu;
import dev.siliconics.menu.Layout;
import java.util.List;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

/** The store as a tank, what runs in and out of it, and a bar for all the stores that touch. */
final class StoreScreen extends SyncedScreen<StoreMenu> {
    private static final int WIDTH = 200, TANK_X = Layout.MARGIN, TOP = Layout.TOP, LEFT = TANK_X + 12 + 2 * Layout.GAP, WIDE = WIDTH - 2 * Layout.MARGIN,
            NOTE_Y = TOP + Layout.GAUGE + Layout.GAP, BAR_Y = NOTE_Y + Layout.LINE;

    StoreScreen(StoreMenu menu, Inventory inventory, Component title) { super(menu, inventory, title, WIDTH, BAR_Y + 8 + Layout.MARGIN); }

    private static double share(long part, long whole) { return whole <= 0 ? 0 : (double) part / whole; }
    private static Component energy(long stored, long capacity) { return Text.of("machine.energy", Text.count(stored), Text.count(capacity)); }

    @Override protected void build() {
        light(Text.of("light.power"), () -> menu.stored <= 0 ? Theme.Level.OFF : menu.out > menu.in ? Theme.Level.WARN : Theme.Level.OK, () -> List.of(energy(menu.stored, menu.capacity)));
    }

    /** How long until all the stores together are full or empty at this rate. The figures are those of this one, which shares evenly enough. */
    private Component time() {
        long net = menu.in - menu.out;
        if (net == 0) return Text.of(menu.stored >= menu.capacity ? "energy.full" : menu.stored <= 0 ? "energy.empty" : "energy.steady");
        long ticks = (net > 0 ? menu.capacity - menu.stored : menu.stored) / Math.abs(net), seconds = ticks / 20;
        String unit = seconds < 120 ? "seconds" : seconds < 7_200 ? "minutes" : "hours";
        return Text.of(net > 0 ? "energy.full_in" : "energy.empty_in", Text.of("energy." + unit, Text.count(seconds < 120 ? seconds : seconds < 7_200 ? seconds / 60 : seconds / 3_600)));
    }

    /** The five lines beside the gauge, from its top to its foot. */
    private static int line(int i) { return TOP + 1 + i * Layout.LINE; }

    @Override protected void draw(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        Diagram.TANK.draw(g, TANK_X, TOP, share(menu.stored, menu.capacity));
        Theme.text(g, font, Text.of("energy.stored", Text.count(menu.stored)), LEFT, line(0), Theme.TEXT);
        Theme.text(g, font, Text.of("energy.capacity", Text.count(menu.capacity)), LEFT, line(1), Theme.DIM);
        Theme.text(g, font, Text.of("energy.in", Text.count(menu.in)), LEFT, line(2), menu.in > 0 ? Theme.OK : Theme.DIM);
        Theme.text(g, font, Text.of("energy.out", Text.count(menu.out)), LEFT, line(3), menu.out > 0 ? Theme.WARN : Theme.DIM);
        Theme.text(g, font, time(), LEFT, line(4), Theme.TEXT);
        if (menu.units > 1) {
            Theme.text(g, font, Theme.fit(font, Text.of("energy.shared", Text.count(menu.units)), WIDE - 2), Layout.WORDS, NOTE_Y, Theme.DIM);
            Theme.meter(g, share(menu.allStored, menu.allCapacity), Theme.Level.OK, TANK_X, BAR_Y, WIDE);
        } else words(g, Layout.WORDS, NOTE_Y, WIDE - 2, 2, Text.of("energy.alone"), Theme.DIM);
    }

    @Override protected void drawOver(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        if (menu.units > 1 && over(TANK_X, BAR_Y, WIDE, 8)) tip(g, List.of(energy(menu.allStored, menu.allCapacity)));
    }
}
