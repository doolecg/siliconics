package dev.siliconics.client.pocket;

import dev.siliconics.Text;
import dev.siliconics.client.ui.Diagram;
import dev.siliconics.client.ui.SyncedScreen;
import dev.siliconics.client.ui.Theme;
import dev.siliconics.pocket.LoaderMenu;
import dev.siliconics.pocket.Pocket;
import dev.siliconics.pocket.Pockets;
import dev.siliconics.pocket.WorldBay;
import java.util.List;
import java.util.Locale;
import dev.siliconics.mc.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.level.material.MapColor;

/** The energy and the disk at the left, and the pad seen from above at the right. */
final class LoaderScreen extends SyncedScreen<LoaderMenu> {
    private static final int WIDTH = 196, TANK_X = 10, TANK_Y = 26, TEXT_X = 56, MAP = 66, MAP_X = WIDTH - MAP - 9, MAP_Y = 25, BUTTON_Y = 74, LINE_Y = 97;

    LoaderScreen(LoaderMenu menu, Inventory inventory, Component title) { super(menu, inventory, title, WIDTH, 206); }

    private boolean world() { return menu.disk().is(Pockets.DISK.get()); }
    private boolean fills() { return !menu.disk().isEmpty() && !world(); }
    private Pocket held() { return menu.lost ? null : menu.disk().get(Pockets.WORLD.get()); }

    @Override protected void build() {
        button(TEXT_X + 32, 37, 12, 12, Component.literal("-"), () -> height(-1)).shown(() -> held() == null && !fills()).usable(() -> menu.height > 1);
        button(TEXT_X + 46, 37, 12, 12, Component.literal("+"), () -> height(1)).shown(() -> held() == null && !fills()).usable(() -> menu.height < Pockets.MAX_HEIGHT.get());
        button(LoaderMenu.SLOT_X - 1, BUTTON_Y, 83, 16, Text.of("loader.store"), () -> menu.send(LoaderMenu.STORE)).shown(() -> world() && held() == null)
                .usable(() -> menu.started && menu.width > 0 && menu.stored >= menu.cost).tip(() -> List.of(Text.of("loader.store.tip")));
        button(LoaderMenu.SLOT_X + 43, BUTTON_Y, 40, 16, Text.of("loader.load"), () -> menu.send(LoaderMenu.LOAD)).shown(() -> world() && held() != null)
                .usable(() -> menu.started && menu.width > 0 && menu.stored >= menu.cost).tip(() -> List.of(Text.of("loader.load.tip")));
        button(LoaderMenu.SLOT_X - 1, BUTTON_Y, 40, 16, Text.of("loader.send"), () -> menu.send(LoaderMenu.SEND)).shown(() -> world() && held() != null)
                .usable(() -> menu.computer).tip(() -> List.of(Text.of("loader.send.tip")));
        for (int i = 0; i < WorldBay.SLOTS; i++) {
            int slot = i;
            button(LoaderMenu.SLOT_X - 1 + i * 21, BUTTON_Y, 19, 16, Component.literal(Integer.toString(i + 1)), () -> menu.send(LoaderMenu.FETCH, buf -> buf.writeVarInt(slot)))
                    .shown(() -> menu.disk().isEmpty() && menu.computer).usable(() -> slot < menu.worlds.size() && !menu.worlds.get(slot).isEmpty()).tip(() -> fetched(slot));
        }
        button(LoaderMenu.SLOT_X - 1, BUTTON_Y, 40, 16, Component.empty(), () -> menu.send(LoaderMenu.TOGGLE)).label(() -> Text.of(menu.on ? "quantum.on" : "quantum.off")).on(() -> menu.on).shown(this::fills);
    }
    private List<Component> fetched(int slot) {
        Pocket p = slot < menu.worlds.size() ? menu.worlds.get(slot).get(Pockets.WORLD.get()) : null;
        return p == null ? List.of(Text.of("loader.fetch.none")) : List.of(Text.of("world.size", p.width(), p.depth(), p.height()), Text.of("loader.fetch.tip"));
    }
    private void height(int by) { menu.send(LoaderMenu.HEIGHT, buf -> buf.writeVarInt(Math.max(1, menu.height + by))); }

    private Component line() {
        if (menu.note != null) return menu.noteAt == null ? Text.of("loader." + menu.note) : Text.of("loader." + menu.note, menu.noteAt.getX(), menu.noteAt.getY(), menu.noteAt.getZ());
        if (!menu.computer) return Text.of("loader.no_computer");
        if (!menu.started) return Text.of("loader.computer_off");
        if (menu.disk().isEmpty()) return Text.of("loader.insert");
        if (!menu.fault.isEmpty()) return Text.of("loader." + menu.fault);
        if (menu.lost) return Text.of("loader.lost");
        if (fills()) return Text.of("loader.status." + menu.status.name().toLowerCase(Locale.ROOT));
        if (menu.stored < menu.cost) return Text.of("loader.no_energy");
        return Text.of(held() == null ? "loader.ready_store" : "loader.ready_load");
    }
    private boolean fine() {
        if (menu.note != null) return menu.good;
        return menu.started && menu.fault.isEmpty() && !menu.lost && (fills() ? menu.status.ordinal() <= 4 : menu.stored >= menu.cost);
    }

    @Override protected void draw(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        Diagram.TANK.draw(g, TANK_X, TANK_Y, menu.capacity <= 0 ? 0 : (double) menu.stored / menu.capacity);
        Pocket p = held();
        int wide = MAP_X - TEXT_X - 4;
        Theme.text(g, font, Theme.fit(font, p == null ? menu.width == 0 ? Text.of("loader.pad_none") : Text.of("loader.pad", menu.width, menu.depth) : Text.of("loader.world", p.width(), p.depth()), wide), TEXT_X, 27, Theme.TEXT);
        if (!fills()) Theme.text(g, font, Text.of("loader.height", p == null ? menu.height : p.height()), TEXT_X, 39, Theme.TEXT);
        if (menu.cost > 0 && world()) Theme.text(g, font, Theme.fit(font, Text.of("loader.cost", Text.brief(menu.cost)), wide + TEXT_X - LoaderMenu.SLOT_X), LoaderMenu.SLOT_X, 56, menu.stored >= menu.cost ? Theme.DIM : Theme.WARN);
        if (menu.disk().isEmpty() && menu.computer) Theme.text(g, font, Theme.fit(font, Text.of("loader.fetch"), wide + TEXT_X - LoaderMenu.SLOT_X), LoaderMenu.SLOT_X, 60, Theme.DIM);
        map(g);
        var lines = font.split(line(), WIDTH - 20);
        for (int i = 0; i < Math.min(2, lines.size()); i++) g.text(font, lines.get(i), TANK_X, LINE_Y + i * 10, fine() ? Theme.OK : Theme.WARN, false);
    }

    /** The pad seen from above, as large as it fits. */
    private void map(GuiGraphicsExtractor g) {
        g.fill(MAP_X, MAP_Y, MAP_X + MAP, MAP_Y + MAP, Theme.DARK);
        g.fill(MAP_X + 1, MAP_Y + 1, MAP_X + MAP - 1, MAP_Y + MAP - 1, Theme.SLOT);
        if (menu.width == 0 || menu.map.length != menu.width * menu.depth) return;
        int cell = (MAP - 2) / Math.max(4, Math.max(menu.width, menu.depth));
        int x0 = MAP_X + (MAP - cell * menu.width) / 2, y0 = MAP_Y + (MAP - cell * menu.depth) / 2;
        for (int i = 0; i < menu.map.length; i++) {
            int x = x0 + i % menu.width * cell, y = y0 + i / menu.width * cell;
            g.fill(x, y, x + cell, y + cell, Theme.PANEL);
            int colour = menu.map[i] == 0 ? 0xFF2B2A3A : argb(MapColor.byId(menu.map[i] & 63).calculateRGBColor(MapColor.Brightness.HIGH));
            int line = cell > 4 ? 1 : 0;
            g.fill(x + line, y + line, x + cell, y + cell, colour);
        }
    }

    @Override protected void drawOver(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        if (over(TANK_X, TANK_Y, 12, 54)) tip(g, List.of(Text.of("machine.energy", Text.count(menu.stored), Text.count(menu.capacity))));
    }

    /** The game gives map colours with red and blue the other way round, as its images keep them. */
    private static int argb(int abgr) { return abgr & 0xFF00FF00 | (abgr & 0xFF) << 16 | abgr >> 16 & 0xFF; }
}
