package dev.siliconics.client.nas;

import dev.siliconics.Text;
import dev.siliconics.client.ui.SyncedScreen;
import dev.siliconics.client.ui.Theme;
import dev.siliconics.menu.Layout;
import dev.siliconics.nas.TapeMenu;
import java.util.List;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

/** The tapes in a library and how full they are. */
final class TapeScreen extends SyncedScreen<TapeMenu> {
    private static final int X = Layout.playerX(TapeMenu.WIDTH) - 1;

    TapeScreen(TapeMenu menu, Inventory inventory, Component title) { super(menu, inventory, title, TapeMenu.WIDTH, Layout.height(TapeMenu.PLAYER_Y)); }

    private Theme.Level level() { return menu.running ? Theme.Level.OK : Theme.Level.BAD; }
    private Component capacity() { return Text.of("tape.capacity", Text.size(menu.usedKb), Text.size(menu.capacityKb)); }

    @Override protected void build() { light(Text.of("light.power"), this::level, () -> List.of(capacity())); }

    @Override protected void draw(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        status(g, X, TapeMenu.STATUS_Y, Layout.NINE, level(), menu.running ? Text.of("tape.backups", menu.backups) : Text.of("tape.off"), menu.running ? Theme.TEXT : Theme.BAD,
                Component.literal(Text.percent(menu.capacityKb <= 0 ? 0 : menu.usedKb / menu.capacityKb)));
        Theme.meter(g, menu.capacityKb <= 0 ? 0 : menu.usedKb / menu.capacityKb, Theme.Level.OK, X, TapeMenu.BAR_Y, Layout.NINE);
    }

    @Override protected void drawOver(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        if (over(X, TapeMenu.BAR_Y, Layout.NINE, 8)) tip(g, List.of(capacity()));
    }
}
