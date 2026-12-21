package dev.siliconics.client.quantum;

import dev.siliconics.Text;
import dev.siliconics.client.ui.SyncedScreen;
import dev.siliconics.client.ui.Theme;
import dev.siliconics.quantum.ControllerMenu;
import java.util.List;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

/** One gauge, one line about what is wrong, and a button that shows where. */
final class ControllerScreen extends SyncedScreen<ControllerMenu> {
    private static final int LEFT = 8, GAUGE_Y = 28, LINE_Y = 42, WIDE = 160;

    ControllerScreen(ControllerMenu menu, Inventory inventory, Component title) { super(menu, inventory, title, 176, 92); }

    @Override protected void build() {
        button(LEFT, 70, WIDE, 16, Text.of("cleanroom.outline"), () -> menu.send(ControllerMenu.OUTLINE)).usable(() -> menu.fault != null);
    }

    private Theme.Level level() {
        if (menu.cleanliness >= menu.required) return Theme.Level.OK;
        return menu.fault != null || !menu.powered ? Theme.Level.BAD : Theme.Level.WARN;
    }

    private Component line() {
        if (!menu.checked) return Text.of("cleanroom.checking");
        if (menu.fault != null) return Component.translatable(menu.fault.key(), menu.at.getX(), menu.at.getY(), menu.at.getZ());
        if (!menu.powered) return Text.of("cleanroom.no_power");
        if (menu.unsuited > 0) return Text.of("cleanroom.unsuited", menu.unsuited);
        return Text.of(menu.cleanliness >= menu.required ? "cleanroom.clean" : "cleanroom.cleaning");
    }

    @Override protected void draw(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        Theme.meter(g, menu.cleanliness / 100.0, level(), LEFT, GAUGE_Y, WIDE);
        // The mark the gauge has to reach before quantum work runs.
        int mark = LEFT + 1 + (WIDE - 2) * menu.required / 100;
        g.fill(mark, GAUGE_Y - 2, mark + 1, GAUGE_Y + 10, Theme.TEXT);
        g.textWithWordWrap(font, line(), LEFT, LINE_Y, WIDE, menu.fault != null ? Theme.WARN : Theme.TEXT, false);
    }

    @Override protected void drawOver(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        if (over(LEFT, GAUGE_Y - 2, WIDE, 12)) tip(g, List.of(Text.of("cleanroom.level", menu.cleanliness), Text.of("cleanroom.needed", menu.required)));
    }
}
