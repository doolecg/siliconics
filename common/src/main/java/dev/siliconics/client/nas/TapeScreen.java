package dev.siliconics.client.nas;

import dev.siliconics.Text;
import dev.siliconics.client.ui.SyncedScreen;
import dev.siliconics.client.ui.Theme;
import dev.siliconics.nas.TapeMenu;
import java.util.List;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

/** The tapes in a library and how full they are. */
final class TapeScreen extends SyncedScreen<TapeMenu> {
    private static final int WIDTH = 186, INNER = WIDTH - 2 * TapeMenu.LEFT, BAR = TapeMenu.TOP + 40;

    TapeScreen(TapeMenu menu, Inventory inventory, Component title) { super(menu, inventory, title, WIDTH, 176); }

    @Override protected void draw(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        Component line = menu.running ? Text.of("tape.backups", menu.backups) : Text.of("tape.off");
        g.textWithWordWrap(font, line, TapeMenu.LEFT, TapeMenu.TOP + 24, INNER, menu.running ? Theme.TEXT : Theme.WARN, false);
        Theme.meter(g, menu.capacityKb <= 0 ? 0 : menu.usedKb / menu.capacityKb, Theme.Level.OK, TapeMenu.LEFT, BAR, INNER);
    }

    @Override protected void drawOver(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        if (over(TapeMenu.LEFT, BAR, INNER, 8)) tip(g, List.of(Text.of("tape.capacity", Text.size(menu.usedKb), Text.size(menu.capacityKb))));
    }
}
