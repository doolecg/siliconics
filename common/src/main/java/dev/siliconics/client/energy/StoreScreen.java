package dev.siliconics.client.energy;

import dev.siliconics.Text;
import dev.siliconics.client.ui.Diagram;
import dev.siliconics.client.ui.SyncedScreen;
import dev.siliconics.client.ui.Theme;
import dev.siliconics.energy.StoreMenu;
import java.util.List;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

/** The store as a tank, what runs in and out of it, and a bar for all the stores that touch. */
final class StoreScreen extends SyncedScreen<StoreMenu> {
    private static final int TANK_X = 10, TOP = 25, LEFT = 32, WIDE = 160;

    StoreScreen(StoreMenu menu, Inventory inventory, Component title) { super(menu, inventory, title, 200, 114); }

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

    @Override protected void draw(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        Diagram.TANK.draw(g, TANK_X, TOP, share(menu.stored, menu.capacity));
        Theme.text(g, font, Text.of("energy.stored", Text.count(menu.stored)), LEFT, TOP, Theme.TEXT);
        Theme.text(g, font, Text.of("energy.capacity", Text.count(menu.capacity)), LEFT, TOP + 11, Theme.DIM);
        Theme.text(g, font, Text.of("energy.in", Text.count(menu.in)), LEFT, TOP + 24, menu.in > 0 ? Theme.OK : Theme.DIM);
        Theme.text(g, font, Text.of("energy.out", Text.count(menu.out)), LEFT, TOP + 35, menu.out > 0 ? Theme.WARN : Theme.DIM);
        Theme.text(g, font, time(), LEFT, TOP + 46, Theme.TEXT);
        if (menu.units > 1) {
            Theme.text(g, font, Theme.fit(font, Text.of("energy.shared", Text.count(menu.units)), WIDE + 20), TANK_X, TOP + 63, Theme.DIM);
            Theme.meter(g, share(menu.allStored, menu.allCapacity), Theme.Level.OK, TANK_X, TOP + 74, 180);
        } else Theme.text(g, font, Theme.fit(font, Text.of("energy.alone"), WIDE + 20), TANK_X, TOP + 68, Theme.DIM);
    }

    @Override protected void drawOver(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        if (menu.units > 1 && over(TANK_X, TOP + 74, 180, 8)) tip(g, List.of(energy(menu.allStored, menu.allCapacity)));
    }
}
