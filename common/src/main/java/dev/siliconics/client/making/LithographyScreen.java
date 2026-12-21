package dev.siliconics.client.making;

import dev.siliconics.Text;
import dev.siliconics.client.ui.Diagram;
import dev.siliconics.client.ui.SyncedScreen;
import dev.siliconics.client.ui.Theme;
import dev.siliconics.making.Lithography;
import dev.siliconics.making.LithographyMenu;
import java.util.List;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

/** Wafer and material on the left, light falling through the mask in the middle, the result on the right. */
final class LithographyScreen extends SyncedScreen<LithographyMenu> {
    private static final int X = 46, TOP = 22, TANK_X = 8;
    private static final String[] SLOTS = {"slot.wafer", "slot.material", "slot.mask", "slot.result"};

    LithographyScreen(LithographyMenu menu, Inventory inventory, Component title) { super(menu, inventory, title, 176, 166); }

    @Override protected void build() {
        light(Text.of("light.power"), this::level, () -> List.of(energy()));
        ejector(0, () -> menu.eject, () -> menu.send(LithographyMenu.EJECT));
    }

    private Component energy() { return Text.of("machine.energy", Text.count(menu.stored), Text.count(menu.capacity)); }

    private Theme.Level level() {
        return switch (menu.state) {
            case WORKING -> Theme.Level.OK;
            case NO_POWER -> Theme.Level.BAD;
            case NOT_CLEAN, OUTPUT_FULL -> Theme.Level.WARN;
            case IDLE -> Theme.Level.OFF;
        };
    }

    @Override protected void draw(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        Diagram.LITHOGRAPHY.draw(g, X, TOP, menu.progress);
        Diagram.TANK.draw(g, TANK_X, TOP, menu.capacity <= 0 ? 0 : (double) menu.stored / menu.capacity);
        String problem = menu.state == Lithography.State.NOT_CLEAN ? "machine.needs_clean_room" : menu.state == Lithography.State.OUTPUT_FULL ? "machine.output_full" : null;
        if (problem != null) g.textWithWordWrap(font, Text.of(problem), 110, 25, 60, Theme.WARN, false);
    }

    @Override protected void drawOver(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        if (over(X + 31, TOP + 18, 31, 36)) tip(g, List.of(Component.literal(Text.percent(menu.progress))));
        if (over(TANK_X, TOP, 12, 54)) tip(g, List.of(energy()));
        for (int i = 0; i < SLOTS.length; i++) {
            if (!menu.getSlot(i).hasItem() && over(LithographyMenu.AT[i][0], LithographyMenu.AT[i][1], 16, 16)) tip(g, List.of(Text.of(SLOTS[i])));
        }
    }
}
