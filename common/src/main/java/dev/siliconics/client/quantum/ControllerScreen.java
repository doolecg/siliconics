package dev.siliconics.client.quantum;

import dev.siliconics.Text;
import dev.siliconics.client.ui.SyncedScreen;
import dev.siliconics.client.ui.Theme;
import dev.siliconics.menu.Layout;
import dev.siliconics.quantum.ControllerMenu;
import java.util.List;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

/** One gauge, one line about what is wrong, and a button that shows where. */
final class ControllerScreen extends SyncedScreen<ControllerMenu> {
    private static final int LEFT = Layout.MARGIN, WIDE = Layout.NINE, GAUGE_Y = Layout.TOP + 2, NOTE_Y = GAUGE_Y + 10 + Layout.GAP, BUTTON_Y = NOTE_Y + Layout.note(3) + Layout.GAP;

    ControllerScreen(ControllerMenu menu, Inventory inventory, Component title) { super(menu, inventory, title, 176, BUTTON_Y + Layout.BUTTON + Layout.MARGIN); }

    @Override protected boolean quantum() { return true; }

    @Override protected void build() {
        light(Text.of("light.clean"), this::level, this::figures);
        button(LEFT, BUTTON_Y, WIDE, Layout.BUTTON, Text.of("cleanroom.outline"), () -> menu.send(ControllerMenu.OUTLINE)).usable(() -> menu.fault != null);
    }

    private Theme.Level level() {
        if (menu.cleanliness >= menu.required) return Theme.Level.OK;
        return menu.fault != null || !menu.powered ? Theme.Level.BAD : Theme.Level.WARN;
    }

    private List<Component> figures() { return List.of(Text.of("cleanroom.level", menu.cleanliness), Text.of("cleanroom.needed", menu.required)); }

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
        note(g, LEFT, NOTE_Y, WIDE, 3, line(), menu.fault != null ? Theme.WARN : Theme.TEXT);
    }

    @Override protected void drawOver(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        if (over(LEFT, GAUGE_Y - 2, WIDE, 12)) tip(g, figures());
    }
}
